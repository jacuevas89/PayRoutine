package cl.payroutine.recordatorios

import android.Manifest
import android.app.AlarmManager
import android.app.ActivityManager
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.database.sqlite.SQLiteException
import android.media.AudioAttributes
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import android.util.Log
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import cl.payroutine.MainActivity
import cl.payroutine.R
import cl.payroutine.datos.local.entidad.RecordatorioMovimiento
import cl.payroutine.datos.local.entidad.PreferenciasPresupuesto
import cl.payroutine.datos.local.entidad.OpcionesAvisoPago
import cl.payroutine.datos.local.entidad.AvisoEmitido
import cl.payroutine.datos.local.entidad.PagoPendiente
import cl.payroutine.datos.local.entidad.indice
import cl.payroutine.datos.local.entidad.siguienteAviso
import cl.payroutine.datos.repositorio.RepositorioFinanzas
import cl.payroutine.ui.pantallas.fechaEnPantalla
import cl.payroutine.ui.pantallas.montoEnPantalla
import java.time.LocalDate
import java.time.YearMonth
import java.time.ZonedDateTime
import java.util.UUID
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay

internal const val ABRIR_NUEVO_MOVIMIENTO = "cl.payroutine.recordatorios.ABRIR_NUEVO_MOVIMIENTO"
internal const val ABRIR_PRESUPUESTO = "cl.payroutine.recordatorios.ABRIR_PRESUPUESTO"
internal const val ABRIR_PAGO = "cl.payroutine.recordatorios.ABRIR_PAGO"
internal const val EXTRA_USUARIO = "usuario"
internal const val EXTRA_VENCIMIENTO = "vencimiento"
internal const val AVISO_MOVIMIENTO = "cl.payroutine.recordatorios.AVISO_MOVIMIENTO"
internal const val AVISO_PRESUPUESTO = "cl.payroutine.recordatorios.AVISO_PRESUPUESTO"
internal const val GENERAR_PRESUPUESTO = "cl.payroutine.recordatorios.GENERAR_PRESUPUESTO"
internal const val AVISO_PAGOS = "cl.payroutine.recordatorios.AVISO_PAGOS"
internal const val EXTRA_PROGRAMACION = "programacion"
internal const val EXTRA_DIA = "dia"
internal const val CANAL_MOVIMIENTOS = "recordatorio_movimientos"
internal const val CANAL_PRESUPUESTO = "recordatorio_presupuesto"
internal const val CANAL_PAGOS = "recordatorios_pagos"
private const val ID_AVISO = 91
private const val ID_AVISO_PRESUPUESTO = 92
private const val ID_GENERAR_PRESUPUESTO = 93
private const val ID_ALARMA_PAGOS = 94
private const val ID_AVISO_PRUEBA = 95
private const val EXTRA_PUBLICACION = "cl.payroutine.recordatorios.publicacion"
private const val FLAGS_ALARMA = PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_ONE_SHOT

internal class RecordatoriosMovimientos(
    private val contexto: Context,
    private val repositorio: RepositorioFinanzas,
) {
    private val alarmas = requireNotNull(contexto.getSystemService(AlarmManager::class.java))
    private val notificaciones = requireNotNull(contexto.getSystemService(NotificationManager::class.java))
    private val mutex = Mutex()

    init {
        prepararCanal(CANAL_MOVIMIENTOS, "Recordatorio de movimientos")
        prepararCanal(CANAL_PAGOS, "Vencimientos de pagos")
        prepararCanal(CANAL_PRESUPUESTO, "Presupuesto mensual")
    }

    fun observar(usuarioId: String) = repositorio.observarRecordatorio(usuarioId)
    fun observarConfiguracionesPagos(usuarioId: String): kotlinx.coroutines.flow.Flow<List<cl.payroutine.datos.local.dao.ConfiguracionConProgramacion>> =
        repositorio.observarConfiguracionesAvisosPago(usuarioId)

    fun alarmasExactasHabilitadas(): Boolean =
        Build.VERSION.SDK_INT < Build.VERSION_CODES.S || alarmas.canScheduleExactAlarms()

    fun canalSilenciado(canal: String = CANAL_MOVIMIENTOS): Boolean = notificaciones.getNotificationChannel(canal)
        ?.let { it.importance < NotificationManager.IMPORTANCE_DEFAULT || it.sound == null } ?: false

    fun vibracionDesactivada(canal: String): Boolean =
        notificaciones.getNotificationChannel(canal)?.shouldVibrate() == false

    fun actividadRestringida(): Boolean = Build.VERSION.SDK_INT >= Build.VERSION_CODES.P &&
        contexto.getSystemService(ActivityManager::class.java)?.isBackgroundRestricted == true

    fun notificacionesHabilitadas(canal: String): Boolean {
        if (Build.VERSION.SDK_INT >= 33 &&
            ContextCompat.checkSelfPermission(contexto, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) return false
        return NotificationManagerCompat.from(contexto).areNotificationsEnabled() &&
            notificaciones.getNotificationChannel(canal)?.importance != NotificationManager.IMPORTANCE_NONE
    }

    suspend fun actualizar(usuarioId: String, cambiar: (RecordatorioMovimiento) -> RecordatorioMovimiento) = mutex.withLock {
        val anterior = repositorio.obtenerRecordatorio()?.takeIf { it.usuarioId == usuarioId }
            ?: RecordatorioMovimiento(usuarioId)
        val ahora = ZonedDateTime.now()
        val nuevo = cambiar(anterior)
        if (nuevo == anterior) return@withLock
        val referencia = if (nuevo.activo) ahora.toLocalDate().toEpochDay() else anterior.fechaReferencia
        val guardado = nuevo.copy(fechaReferencia = referencia, programacionId = UUID.randomUUID().toString())
        repositorio.guardarRecordatorio(guardado)
        programar(guardado, ahora)
        if (!guardado.activo) notificaciones.cancel(ID_AVISO)
    }

    suspend fun restaurar(siFalta: Boolean = false, ahora: ZonedDateTime = ZonedDateTime.now()) = mutex.withLock {
        if (!siFalta || alarmaExistente() == null) programar(repositorio.obtenerRecordatorio(), ahora)
        val presupuestoPendiente = alarmaExistente(AVISO_PRESUPUESTO, ID_AVISO_PRESUPUESTO) != null
        if (!siFalta || !presupuestoPendiente) prepararPresupuesto(ahora, recuperar = !presupuestoPendiente)
        val pagosPendientes = alarmaExistente(AVISO_PAGOS, ID_ALARMA_PAGOS) != null
        prepararAvisosPagos(ahora, conservarHora = pagosPendientes, recuperar = !pagosPendientes)
    }

    suspend fun configurarPago(usuarioId: String, pagoId: Int, opciones: OpcionesAvisoPago?) =
        mutex.withLock {
            repositorio.guardarConfiguracionAvisoPago(usuarioId, pagoId, opciones)
            prepararAvisosPagos(ZonedDateTime.now())
        }

    suspend fun restaurarPagos() = mutex.withLock {
        val programada = alarmaExistente(AVISO_PAGOS, ID_ALARMA_PAGOS) != null
        prepararAvisosPagos(ZonedDateTime.now(), conservarHora = programada, recuperar = !programada)
    }

    suspend fun recibirAvisosPagos(instante: Long, ahora: ZonedDateTime = ZonedDateTime.now()) = mutex.withLock {
        if (instante == Long.MAX_VALUE) return@withLock
        Log.i("Recordatorios", "Android ejecutó la alarma de pagos prevista para $instante")
        prepararAvisosPagos(ahora, entregar = ahora.toInstant().toEpochMilli() >= instante)
    }

    private suspend fun prepararAvisosPagos(
        ahora: ZonedDateTime,
        entregar: Boolean = false,
        conservarHora: Boolean = false,
        recuperar: Boolean = false,
    ) {
        val plan = repositorio.planificarAvisosPago(ahora, entregar, conservarHora, recuperar)
        val pendientes = plan.pendientes.associateBy { it.id }
        notificaciones.activeNotifications.filter { it.tag == CANAL_PAGOS }.forEach { aviso ->
            val pago = pendientes[aviso.id]
            if (pago == null || aviso.notification.extras.getCharSequence(android.app.Notification.EXTRA_TITLE)?.toString() != pago.descripcion ||
                aviso.notification.extras.getCharSequence(android.app.Notification.EXTRA_TEXT)?.toString() != textoPago(pago, ahora)
            ) notificaciones.cancel(CANAL_PAGOS, aviso.id)
        }
        val siguiente = plan.siguiente
        if (siguiente == null) cancelarAlarma(AVISO_PAGOS, ID_ALARMA_PAGOS)
        else {
            val intent = intencionAlarma(AVISO_PAGOS).putExtra(EXTRA_DIA, siguiente.toInstant().toEpochMilli())
            agendar(generarAlarma(AVISO_PAGOS, ID_ALARMA_PAGOS, intent), siguiente)
            Log.i("Recordatorios", "Alarma de pagos programada para $siguiente; hora exacta: ${alarmasExactasHabilitadas()}")
        }
        val usuarioId = plan.usuarioId ?: return
        coroutineScope {
            plan.entregar.map { pago ->
                async {
                    publicar(
                        usuarioId, pago.id, CANAL_PAGOS, "Vencimientos de pagos",
                        ABRIR_PAGO, pago.descripcion, textoPago(pago, ahora), pago.id, ahora,
                    )
                }
            }.awaitAll()
        }
    }

    private fun textoPago(pago: PagoPendiente, ahora: ZonedDateTime): String {
        val fecha = pago.fechaVencimiento.toInstant().atZone(ahora.zone).toLocalDate()
        return "${montoEnPantalla(pago.monto)} · Vence el ${fechaEnPantalla(fecha)}"
    }

    suspend fun restaurarPresupuesto() = mutex.withLock { prepararPresupuesto(ZonedDateTime.now()) }

    suspend fun actualizarAvisoPresupuesto(
        usuarioId: String,
        ahora: ZonedDateTime = ZonedDateTime.now(),
        cambiar: (PreferenciasPresupuesto) -> PreferenciasPresupuesto,
    ) =
        mutex.withLock {
            var cambio = false
            repositorio.actualizarPreferenciasPresupuesto(usuarioId) { anterior ->
                val nueva = cambiar(anterior)
                cambio = nueva != anterior
                if (cambio) nueva.copy(diaProgramadoAviso = null) else anterior
            }
            if (cambio) prepararPresupuesto(ahora)
        }

    suspend fun recibirAvisoPresupuesto(dia: Long, ahora: ZonedDateTime = ZonedDateTime.now()) = mutex.withLock {
        prepararPresupuesto(ahora, diaRecibido = dia)
    }

    private suspend fun prepararPresupuesto(
        ahora: ZonedDateTime,
        recuperar: Boolean = false,
        diaRecibido: Long? = null,
    ) {
        val mes = YearMonth.from(ahora)
        repositorio.generarPresupuestoAutomatico(mes, ahora.zone)
        val preferencias = repositorio.preferenciasPresupuesto()
        val existe = repositorio.existePresupuesto(mes)
        if (preferencias?.primerMesAutomatico != null) {
            val comienzo = mes.plusMonths(1).atDay(1).atTime(0, 5).atZone(ahora.zone)
            agendar(generarAlarma(accion = GENERAR_PRESUPUESTO, id = ID_GENERAR_PRESUPUESTO), comienzo)
        } else cancelarAlarma(GENERAR_PRESUPUESTO, ID_GENERAR_PRESUPUESTO)
        if (preferencias?.avisoActivo != true) {
            cancelarAlarma(AVISO_PRESUPUESTO, ID_AVISO_PRESUPUESTO)
            notificaciones.cancel(ID_AVISO_PRESUPUESTO)
            return
        }
        if (existe) notificaciones.cancel(ID_AVISO_PRESUPUESTO)
        val programado = preferencias.diaProgramadoAviso
        val fechaProgramada = programado?.let(LocalDate::ofEpochDay)
        val debeEntregar = !existe && preferencias.ultimoMesAvisado != mes.indice() &&
            fechaProgramada != null && YearMonth.from(fechaProgramada) == mes &&
            !ahora.isBefore(fechaProgramada.atTime(preferencias.minutoAviso / 60, preferencias.minutoAviso % 60).atZone(ahora.zone)) &&
            (recuperar || diaRecibido == programado)
        val actualizadas = if (debeEntregar) {
            publicar(
                preferencias.usuarioId, ID_AVISO_PRESUPUESTO, CANAL_PRESUPUESTO, "Presupuesto mensual",
                ABRIR_PRESUPUESTO, "Configura tu presupuesto",
                "Crea el presupuesto de este mes o copia los límites del mes anterior.", ahora = ahora,
            )
            preferencias.copy(ultimoMesAvisado = mes.indice())
        } else preferencias
        val siguiente = actualizadas.siguienteAviso(ahora, existe)
        val dia = siguiente.toLocalDate().toEpochDay()
        if (actualizadas.ultimoMesAvisado != preferencias.ultimoMesAvisado || programado != dia) {
            repositorio.actualizarPreferenciasPresupuesto(preferencias.usuarioId) {
                it.copy(ultimoMesAvisado = actualizadas.ultimoMesAvisado, diaProgramadoAviso = dia)
            }
        }
        val intencion = intencionAlarma(AVISO_PRESUPUESTO).putExtra(EXTRA_DIA, dia)
        agendar(generarAlarma(AVISO_PRESUPUESTO, ID_AVISO_PRESUPUESTO, intencion), siguiente)
    }

    suspend fun recibirAviso(idProgramacion: String?, dia: Long) = mutex.withLock {
        val configuracion = repositorio.obtenerRecordatorio() ?: return@withLock
        if (!configuracion.activo || configuracion.programacionId != idProgramacion) return@withLock
        val ahora = ZonedDateTime.now()
        val hoy = ahora.toLocalDate()
        val diaActual = hoy.toEpochDay()
        if (dia in (diaActual - 1)..diaActual &&
            (configuracion.ultimoAviso == null || configuracion.ultimoAviso < diaActual) &&
            !ahora.isBefore(LocalDate.ofEpochDay(dia).atTime(configuracion.hora).atZone(ahora.zone))
        ) {
            val actualizado = configuracion.copy(ultimoAviso = diaActual)
            try {
                publicar(actualizado.usuarioId)
                repositorio.guardarRecordatorio(actualizado)
            } finally {
                programar(actualizado, ahora)
            }
        } else {
            programar(configuracion, ahora)
        }
    }

    suspend fun eliminarDatosLocales() = mutex.withLock {
        cancelarAlarma()
        cancelarAlarma(AVISO_PRESUPUESTO, ID_AVISO_PRESUPUESTO)
        cancelarAlarma(GENERAR_PRESUPUESTO, ID_GENERAR_PRESUPUESTO)
        cancelarAlarma(AVISO_PAGOS, ID_ALARMA_PAGOS)
        notificaciones.cancelAll()
        try {
            repositorio.eliminarTodosLosDatos()
        } catch (error: SQLiteException) {
            programar(repositorio.obtenerRecordatorio(), ZonedDateTime.now())
            prepararPresupuesto(ZonedDateTime.now())
            prepararAvisosPagos(ZonedDateTime.now())
            throw error
        }
    }

    private fun intencionAlarma(accion: String = AVISO_MOVIMIENTO) =
        Intent(contexto, ReceptorRecordatorios::class.java).setAction(accion)

    private fun alarmaExistente(accion: String = AVISO_MOVIMIENTO, id: Int = ID_AVISO): PendingIntent? =
        PendingIntent.getBroadcast(contexto, id, intencionAlarma(accion), FLAGS_ALARMA or PendingIntent.FLAG_NO_CREATE)

    private fun cancelarAlarma(accion: String = AVISO_MOVIMIENTO, id: Int = ID_AVISO) {
        alarmaExistente(accion, id)?.let {
            alarmas.cancel(it)
            it.cancel()
        }
    }

    private suspend fun programar(configuracion: RecordatorioMovimiento?, ahora: ZonedDateTime) {
        if (configuracion?.activo != true) {
            cancelarAlarma()
            if (configuracion?.diaProgramado != null) {
                repositorio.guardarRecordatorio(configuracion.copy(diaProgramado = null))
            }
            return
        }
        val siguiente = configuracion.siguienteAviso(ahora)
        val dia = siguiente.toLocalDate().toEpochDay()
        val intent = intencionAlarma()
            .putExtra(EXTRA_PROGRAMACION, configuracion.programacionId)
            .putExtra(EXTRA_DIA, dia)
        agendar(generarAlarma(AVISO_MOVIMIENTO, ID_AVISO, intent), siguiente)
        if (configuracion.diaProgramado != dia) {
            repositorio.guardarRecordatorio(configuracion.copy(diaProgramado = dia))
        }
    }

    private fun generarAlarma(accion: String, id: Int, intent: Intent = intencionAlarma(accion)): PendingIntent =
        PendingIntent.getBroadcast(contexto, id, intent, FLAGS_ALARMA or PendingIntent.FLAG_UPDATE_CURRENT)

    private fun agendar(alarma: PendingIntent, siguiente: ZonedDateTime) {
        val instante = siguiente.toInstant().toEpochMilli()
        if (alarmasExactasHabilitadas()) {
            try {
                alarmas.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, instante, alarma)
                return
            } catch (_: SecurityException) {
                // El permiso puede cambiar entre la consulta y la programación.
            }
        }
        try {
            alarmas.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, instante, alarma)
        } catch (error: SecurityException) {
            alarma.cancel()
            throw error
        }
    }

    private suspend fun publicar(
        usuarioId: String,
        id: Int = ID_AVISO,
        canal: String = CANAL_MOVIMIENTOS,
        nombreCanal: String = "Recordatorio de movimientos",
        destino: String = ABRIR_NUEVO_MOVIMIENTO,
        titulo: String = "Registra tus movimientos",
        mensaje: String = "Toca para anotar un gasto o un ingreso en PayRoutine.",
        vencimientoId: Int? = null,
        ahora: ZonedDateTime = ZonedDateTime.now(),
    ) {
        val habilitado = notificacionesHabilitadas(canal)
        val exactas = alarmasExactasHabilitadas()
        val mostrado = habilitado && exactas &&
            intentarPublicar(usuarioId, id, canal, nombreCanal, destino, titulo, mensaje, vencimientoId)
        val motivo = when {
            mostrado -> null
            !habilitado || !notificacionesHabilitadas(canal) -> "notificaciones bloqueadas"
            !exactas -> "alarmas exactas bloqueadas"
            else -> "Android no confirmó la publicación"
        }
        repositorio.guardarAviso(AvisoEmitido(
            "$usuarioId:$destino:$id:${ahora.toLocalDate().toEpochDay()}",
            usuarioId, titulo, mensaje, ahora.toInstant().toEpochMilli(), mostrado,
            motivoNoPublicado = motivo,
        ))
        Log.i("Recordatorios", if (mostrado) "Aviso publicado en Android" else "Aviso registrado con publicación bloqueada")
    }

    fun noMolestarActivo(): Boolean = notificaciones.currentInterruptionFilter in setOf(
        NotificationManager.INTERRUPTION_FILTER_NONE, NotificationManager.INTERRUPTION_FILTER_PRIORITY,
        NotificationManager.INTERRUPTION_FILTER_ALARMS,
    )

    suspend fun enviarPrueba(usuarioId: String, canal: String): Boolean {
        val nombreCanal = when (canal) {
            CANAL_PAGOS -> "Vencimientos de pagos"
            CANAL_PRESUPUESTO -> "Presupuesto mensual"
            else -> "Recordatorio de movimientos"
        }
        return intentarPublicar(usuarioId, ID_AVISO_PRUEBA, canal, nombreCanal, "cl.payroutine.recordatorios.PRUEBA",
            "Notificación de prueba", "PayRoutine pudo enviar este aviso de prueba.", null)
    }

    private fun prepararCanal(canal: String, nombre: String) {
        if (notificaciones.getNotificationChannel(canal) != null) return
        notificaciones.createNotificationChannel(
            NotificationChannel(canal, nombre, NotificationManager.IMPORTANCE_DEFAULT).apply {
                enableVibration(true)
                setSound(
                    Settings.System.DEFAULT_NOTIFICATION_URI,
                    AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_NOTIFICATION).build(),
                )
            },
        )
    }

    private suspend fun intentarPublicar(
        usuarioId: String, id: Int, canal: String, nombreCanal: String, destino: String,
        titulo: String, mensaje: String, vencimientoId: Int?,
    ): Boolean {
        prepararCanal(canal, nombreCanal)
        if (!notificacionesHabilitadas(canal)) return false
        val identificador = UUID.randomUUID().toString()
        val intent = Intent(contexto, MainActivity::class.java)
            .setAction(destino)
            .addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP)
            .putExtra(EXTRA_USUARIO, usuarioId)
        vencimientoId?.let { intent.putExtra(EXTRA_VENCIMIENTO, it) }
        val abrir = PendingIntent.getActivity(
            contexto, id, intent, PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_CANCEL_CURRENT,
        )
        val notificacion = NotificationCompat.Builder(contexto, canal)
            .setSmallIcon(R.drawable.icono_notificacion_payroutine)
            .setContentTitle(titulo)
            .setContentText(mensaje)
            .setStyle(NotificationCompat.BigTextStyle().bigText(mensaje))
            .setContentIntent(abrir)
            .setAutoCancel(true)
            .addExtras(Bundle().apply { putString(EXTRA_PUBLICACION, identificador) })
            .build()
        try {
            if (vencimientoId == null) notificaciones.notify(id, notificacion)
            else notificaciones.notify(CANAL_PAGOS, id, notificacion)
            repeat(24) {
                if (notificaciones.activeNotifications.any {
                    it.id == id && it.notification.extras.getString(EXTRA_PUBLICACION) == identificador
                }) return true
                delay(85)
            }
        } catch (error: SecurityException) {
            Log.w("Recordatorios", "Android impidió publicar el aviso", error)
        }
        return false
    }
}
