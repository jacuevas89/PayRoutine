package cl.payroutine.ui.pantallas

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.content.res.Configuration
import android.net.Uri
import android.os.Build
import android.provider.Settings
import android.view.ContextThemeWrapper
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics

import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import cl.payroutine.datos.local.entidad.RecordatorioMovimiento
import cl.payroutine.datos.local.entidad.RecurrenciaRecordatorio
import cl.payroutine.datos.local.entidad.PreferenciasPresupuesto
import cl.payroutine.datos.local.dao.ConfiguracionConProgramacion
import cl.payroutine.datos.local.entidad.OpcionesAvisoPago
import cl.payroutine.datos.local.entidad.claveAvisoPago
import cl.payroutine.datos.local.entidad.FrecuenciaAvisoPago
import cl.payroutine.recordatorios.CANAL_MOVIMIENTOS
import cl.payroutine.recordatorios.CANAL_PAGOS
import cl.payroutine.recordatorios.CANAL_PRESUPUESTO
import cl.payroutine.datos.local.entidad.ULTIMO_DIA_MES
import cl.payroutine.datos.local.entidad.ULTIMO_DIA_ENTRE_SEMANA
import cl.payroutine.viewmodel.RecordatoriosViewModel
import cl.payroutine.ui.theme.RojoGasto
import cl.payroutine.viewmodel.EstadoPagos
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneOffset
import java.time.ZonedDateTime
import java.time.YearMonth
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlinx.coroutines.delay

internal val idiomaSelectores = Locale.forLanguageTag("es-CL-u-fw-mon")
private val formatoHora = DateTimeFormatter.ofPattern("HH:mm", idiomaSelectores)
private val formatoDia = DateTimeFormatter.ofPattern("EEEE", idiomaSelectores)
private val formatoProximo = DateTimeFormatter.ofPattern("d 'de' MMMM, HH:mm", idiomaSelectores)
private val formatoProximoAnio = DateTimeFormatter.ofPattern("d 'de' MMMM 'de' uuuu, HH:mm", idiomaSelectores)
private enum class HorarioRecordatorio { Movimientos, Presupuesto }

private enum class TipoAviso(val titulo: String, val canal: String) {
    Pagos("Recordatorios de pagos", CANAL_PAGOS),
    Movimientos("Recordatorio de ingresos y gastos", CANAL_MOVIMIENTOS),
    Presupuesto("Recordatorio mensual de presupuesto", CANAL_PRESUPUESTO),
}

private fun ZonedDateTime.textoProximo(hoy: LocalDate): String = when (toLocalDate()) {
    hoy -> "Hoy, ${format(formatoHora)}"
    hoy.plusDays(1) -> "Mañana, ${format(formatoHora)}"
    else -> format(if (year == hoy.year) formatoProximo else formatoProximoAnio)
}

private fun textoDiaPresupuesto(dia: Int): String = when (dia) {
    ULTIMO_DIA_MES -> "Último día de cada mes"
    ULTIMO_DIA_ENTRE_SEMANA -> "Último día de lunes a viernes"
    else -> dia.toString()
}

@OptIn(ExperimentalLayoutApi::class, ExperimentalMaterial3Api::class)
@Composable
internal fun PantallaRecordatorios(
    configuracion: RecordatorioMovimiento,
    error: Boolean,
    recordatorios: RecordatoriosViewModel?,
    actualizar: ((RecordatorioMovimiento) -> RecordatorioMovimiento) -> Unit,
    presupuesto: PreferenciasPresupuesto,
    actualizarPresupuesto: ((PreferenciasPresupuesto) -> PreferenciasPresupuesto) -> Unit,
    avisosPagos: List<ConfiguracionConProgramacion>,
    pagos: EstadoPagos,
    configurarPago: (Int, OpcionesAvisoPago?) -> Unit,
    volver: () -> Unit,
) {
    var elegirHora by rememberSaveable { mutableStateOf<HorarioRecordatorio?>(null) }
    var elegirDia by rememberSaveable { mutableStateOf(false) }
    var repetirDesdeFecha by rememberSaveable { mutableStateOf<RecurrenciaRecordatorio?>(null) }
    var tipo by rememberSaveable { mutableStateOf<TipoAviso?>(null) }
    var solicitarCanal by rememberSaveable { mutableStateOf<String?>(null) }
    androidx.activity.compose.BackHandler(tipo != null) { tipo = null }
    val prueba = recordatorios?.prueba?.collectAsState()?.value
    val ahora by produceState(initialValue = ZonedDateTime.now()) {
        while (true) {
            val actual = ZonedDateTime.now()
            value = actual
            delay((60 - actual.second) * 1_000L - actual.nano / 1_000_000)
        }
    }
    fun conPermiso(canal: String, accion: () -> Unit) {
        if (recordatorios?.permiteConfigurar(canal) != false) accion() else solicitarCanal = canal
    }
    val fecha = configuracion.fechaInicial?.let(LocalDate::ofEpochDay)
    val siguiente = if (configuracion.activo) configuracion.diaProgramado?.let(LocalDate::ofEpochDay)
        ?.atTime(configuracion.hora)?.atZone(ahora.zone) else null
    Column(Modifier.fillMaxSize()) {
        Cabecera(tipo?.titulo ?: "Recordatorios", volver = { if (tipo == null) volver() else tipo = null })
        key(tipo) { Cuerpo(Modifier.weight(1f)) {
            val seleccion = tipo
            if (recordatorios != null) {
                PermisosRecordatorios(recordatorios, seleccion?.let { listOf(it.canal) } ?: TipoAviso.entries.map { it.canal })
                BotonPrincipal("Enviar notificación de prueba") {
                    recordatorios.enviarPrueba(configuracion.usuarioId, seleccion?.canal ?: CANAL_MOVIMIENTOS)
                }
                prueba?.let { Etiqueta(if (it) "Android publicó la notificación de prueba."
                else "Android no publicó la prueba. Revisa los permisos y los ajustes del canal.") }
            }
            if (seleccion == null) TipoAviso.entries.forEach { destino ->
                Tarjeta(Modifier.fillMaxWidth()) { Enlace(destino.titulo) { tipo = destino } }
            }
            if (seleccion == TipoAviso.Movimientos) Tarjeta(Modifier.fillMaxWidth(), espacio = 12) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    Column(Modifier.weight(1f)) {
                        Destacado("Activar recordatorios")
                        Etiqueta("Recibe un aviso para anotar los ingresos y gastos que tuviste desde la última vez que abriste PayRoutine.")
                    }
                    Switch(
                        checked = configuracion.activo,
                        modifier = Modifier.semantics { contentDescription = "Activar recordatorios" },
                        onCheckedChange = { activo ->
                            if (activo) conPermiso(CANAL_MOVIMIENTOS) { actualizar { it.copy(activo = true) } }
                            else actualizar { it.copy(activo = false) }
                        },
                    )
                }
                FilaConfiguracion("Horario", configuracion.hora.format(formatoHora)) {
                    conPermiso(CANAL_MOVIMIENTOS) { elegirHora = HorarioRecordatorio.Movimientos }
                }
                Destacado("Repetir")
                FlowRow(
                    Modifier.selectableGroup(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Pildora("Cada día", configuracion.recurrencia == RecurrenciaRecordatorio.Diaria) {
                        conPermiso(CANAL_MOVIMIENTOS) {
                            actualizar { it.copy(recurrencia = RecurrenciaRecordatorio.Diaria, fechaInicial = null) }
                        }
                    }
                    Pildora("Cada semana", configuracion.recurrencia == RecurrenciaRecordatorio.Semanal) {
                        conPermiso(CANAL_MOVIMIENTOS) { repetirDesdeFecha = RecurrenciaRecordatorio.Semanal }
                    }
                    Pildora("Cada mes", configuracion.recurrencia == RecurrenciaRecordatorio.Mensual) {
                        conPermiso(CANAL_MOVIMIENTOS) { repetirDesdeFecha = RecurrenciaRecordatorio.Mensual }
                    }
                    Pildora("Fin de mes", configuracion.recurrencia == RecurrenciaRecordatorio.FinDeMes) {
                        conPermiso(CANAL_MOVIMIENTOS) {
                            actualizar { it.copy(recurrencia = RecurrenciaRecordatorio.FinDeMes, fechaInicial = null) }
                        }
                    }
                }
                val repeticion = configuracion.recurrencia
                if (repeticion == RecurrenciaRecordatorio.Semanal || repeticion == RecurrenciaRecordatorio.Mensual) {
                    val dia = fecha ?: LocalDate.ofEpochDay(configuracion.fechaReferencia)
                    val valor = if (repeticion == RecurrenciaRecordatorio.Semanal) dia.format(formatoDia) else "Día ${dia.dayOfMonth}"
                    FilaConfiguracion("Día de repetición", valor) {
                        conPermiso(CANAL_MOVIMIENTOS) { repetirDesdeFecha = repeticion }
                    }
                }
                if (siguiente != null) Etiqueta("Próximo aviso: ${siguiente.textoProximo(ahora.toLocalDate())}")
            }
            if (seleccion == TipoAviso.Presupuesto) Tarjeta(Modifier.fillMaxWidth(), espacio = 12) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    Column(Modifier.weight(1f)) {
                        Destacado("Aviso mensual de presupuesto")
                        Etiqueta("Recibe un aviso si todavía no tienes un presupuesto para el mes.")
                    }
                    Switch(
                        checked = presupuesto.avisoActivo,
                        modifier = Modifier.semantics { contentDescription = "Activar aviso de presupuesto" },
                        onCheckedChange = { activo ->
                            if (activo) conPermiso(CANAL_PRESUPUESTO) { actualizarPresupuesto { it.copy(avisoActivo = true) } }
                            else actualizarPresupuesto { it.copy(avisoActivo = false) }
                        },
                    )
                }
                FilaConfiguracion("Día del mes", textoDiaPresupuesto(presupuesto.diaAviso)) {
                    conPermiso(CANAL_PRESUPUESTO) { elegirDia = true }
                }
                val hora = LocalTime.of(presupuesto.minutoAviso / 60, presupuesto.minutoAviso % 60)
                FilaConfiguracion("Horario del aviso", hora.format(formatoHora)) {
                    conPermiso(CANAL_PRESUPUESTO) { elegirHora = HorarioRecordatorio.Presupuesto }
                }
                if (presupuesto.avisoActivo) presupuesto.diaProgramadoAviso?.let(LocalDate::ofEpochDay)?.let { dia ->
                    Etiqueta("Próximo aviso: ${dia.atTime(hora).atZone(ahora.zone).textoProximo(ahora.toLocalDate())}")
                    val mes = YearMonth.from(dia)
                    if (presupuesto.diaAviso in 1..31 && presupuesto.diaAviso > mes.lengthOfMonth()) {
                        Etiqueta("Ese día no existe en ${nombreMesEnPantalla(mes.month)}. El aviso se ajustó al último día.")
                    }
                }
            }
            if (error) Etiqueta("No se pudo actualizar el aviso. Vuelve a intentarlo.", RojoGasto)
            if (seleccion == TipoAviso.Pagos) ConfiguracionAvisosPagos(avisosPagos, pagos, configurarPago, ahora) {
                conPermiso(CANAL_PAGOS, it)
            }
        } }
    }

    elegirHora?.let { tipo -> SelectoresEnEspanol {
        val minuto = when (tipo) {
            HorarioRecordatorio.Movimientos -> configuracion.minutoDelDia
            HorarioRecordatorio.Presupuesto -> presupuesto.minutoAviso
        }
        val reloj = rememberTimePickerState(minuto / 60, minuto % 60, is24Hour = true)
        AlertDialog(
            onDismissRequest = { elegirHora = null },
            title = { Text("Elegir horario") },
            text = { SelectoresEnEspanol { TimeInput(reloj) } },
            confirmButton = {
                TextButton(onClick = {
                    val nuevoMinuto = reloj.hour * 60 + reloj.minute
                    when (tipo) {
                        HorarioRecordatorio.Movimientos -> conPermiso(CANAL_MOVIMIENTOS) {
                            actualizar { it.copy(minutoDelDia = nuevoMinuto) }
                        }
                        HorarioRecordatorio.Presupuesto -> conPermiso(CANAL_PRESUPUESTO) {
                            actualizarPresupuesto { it.copy(minutoAviso = nuevoMinuto) }
                        }
                    }
                    elegirHora = null
                }) { Text("Guardar") }
            },
            dismissButton = { TextButton(onClick = { elegirHora = null }) { Text("Cancelar") } },
        )
    } }

    if (elegirDia) AlertDialog(
        onDismissRequest = { elegirDia = false },
        title = { Text("Elegir día del mes") },
        text = {
            FlowRow(
                Modifier.heightIn(max = 320.dp).verticalScroll(rememberScrollState()).selectableGroup(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                (1..ULTIMO_DIA_ENTRE_SEMANA).forEach { dia ->
                    Pildora(textoDiaPresupuesto(dia), presupuesto.diaAviso == dia) {
                        conPermiso(CANAL_PRESUPUESTO) { actualizarPresupuesto { it.copy(diaAviso = dia) } }
                        elegirDia = false
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = { elegirDia = false }) { Text("Cancelar") } },
    )

    repetirDesdeFecha?.let { repeticion -> SelectoresEnEspanol {
        val hoy = LocalDate.now()
        val hoyUtc = hoy.atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli()
        val primera = if (repeticion == configuracion.recurrencia && fecha != null) maxOf(fecha, hoy) else hoy
        val calendario = rememberDatePickerState(
            initialSelectedDateMillis = primera.atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli(),
            selectableDates = remember(hoyUtc) {
                object : SelectableDates {
                    override fun isSelectableDate(utcTimeMillis: Long) = utcTimeMillis >= hoyUtc
                    override fun isSelectableYear(year: Int) = year >= hoy.year
                }
            },
        )
        DatePickerDialog(
            onDismissRequest = { repetirDesdeFecha = null },
            confirmButton = {
                TextButton(
                    onClick = {
                        calendario.selectedDateMillis?.let { ms ->
                            val dia = Instant.ofEpochMilli(ms).atZone(ZoneOffset.UTC).toLocalDate().toEpochDay()
                            conPermiso(CANAL_MOVIMIENTOS) { actualizar { it.copy(fechaInicial = dia, recurrencia = repeticion) } }
                        }
                        repetirDesdeFecha = null
                    },
                    enabled = calendario.selectedDateMillis != null,
                ) { Text("Guardar") }
            },
            dismissButton = { TextButton(onClick = { repetirDesdeFecha = null }) { Text("Cancelar") } },
        ) {
            SelectoresEnEspanol {
                DatePicker(
                    state = calendario,
                    title = { Text("Primer aviso", Modifier.padding(start = 24.dp, top = 16.dp)) },
                    showModeToggle = false,
                )
            }
        }
    } }
    if (recordatorios != null) solicitarCanal?.let { canal ->
        DialogoPermisosRecordatorios(recordatorios, canal) { solicitarCanal = null }
    }
}

@OptIn(ExperimentalLayoutApi::class, ExperimentalMaterial3Api::class)
@Composable
internal fun EditorAvisoPago(
    inicial: OpcionesAvisoPago,
    cerrar: () -> Unit,
    guardar: (OpcionesAvisoPago) -> Unit,
) {
    var dias by rememberSaveable { mutableIntStateOf(inicial.anticipacion) }
    var frecuencia by rememberSaveable { mutableStateOf(inicial.frecuencia) }
    val reloj = rememberTimePickerState(inicial.minuto / 60, inicial.minuto % 60, is24Hour = true)
    AlertDialog(
        onDismissRequest = cerrar,
        title = { Text("Configurar recordatorio") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Destacado("Hora")
                SelectoresEnEspanol { TimeInput(reloj) }
                Destacado("Anticipación")
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    for (dia in listOf(0, 1, 3, 7)) Pildora(textoAnticipacion(dia), dias == dia) { dias = dia }
                }
                Destacado("Repetir")
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    for (opcion in FrecuenciaAvisoPago.entries) Pildora(textoFrecuencia(opcion), frecuencia == opcion) {
                        frecuencia = opcion
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = { guardar(OpcionesAvisoPago(dias, reloj.hour * 60 + reloj.minute, frecuencia)) }) {
                Text("Guardar recordatorio")
            }
        },
        dismissButton = { TextButton(onClick = cerrar) { Text("Cancelar") } },
    )
}

@Composable
private fun ConfiguracionAvisosPagos(
    avisos: List<ConfiguracionConProgramacion>,
    estado: EstadoPagos,
    configurar: (Int, OpcionesAvisoPago?) -> Unit,
    ahora: ZonedDateTime,
    conPermiso: (() -> Unit) -> Unit,
) {
    var idEditor by rememberSaveable { mutableStateOf<Int?>(null) }
    var idEliminar by rememberSaveable { mutableStateOf<Int?>(null) }
    var opciones by rememberSaveable { mutableStateOf(OpcionesAvisoPago()) }
    val configuraciones = avisos.associateBy { it.configuracion.clave }
    val grupos = estado.pagos.groupBy { claveAvisoPago(it.pago.obligacionId, it.pago.id) }
        .filter { (clave, filas) -> clave in configuraciones || filas.any { !it.pago.pagado } }
    Tarjeta(Modifier.fillMaxWidth(), espacio = 12) {
        Destacado("Avisos de pagos")
        Etiqueta("Cada recordatorio se aplica a los vencimientos pendientes de su obligación.")
        when {
            estado.cargando -> Etiqueta("Cargando obligaciones…")
            estado.errorCarga -> Etiqueta("No se pudieron cargar las obligaciones.", RojoGasto)
            grupos.isEmpty() -> Etiqueta("No tienes pagos pendientes.")
            else -> grupos.forEach { (clave, filas) ->
                val fila = filas.firstOrNull { !it.pago.pagado } ?: filas.first()
                val programacion = configuraciones[clave]
                val aviso = programacion?.configuracion
                val editar = {
                    conPermiso {
                        opciones = aviso?.opciones ?: OpcionesAvisoPago()
                        idEditor = fila.pago.id
                    }
                }
                val eliminar = { idEliminar = fila.pago.id }
                key(clave) {
                    TarjetaConAcciones(editar.takeIf { aviso != null }, eliminar.takeIf { aviso != null }) {
                        Tarjeta(Modifier.fillMaxWidth(), relleno = 12) {
                            Destacado(fila.nombreObligacion ?: fila.pago.descripcion)
                            if (aviso?.activo == true) {
                                val config = aviso.opciones
                                val hora = LocalTime.of(config.minuto / 60, config.minuto % 60)
                                Etiqueta("${textoAnticipacion(config.anticipacion)} · ${hora.format(formatoHora)} · ${textoFrecuencia(config.frecuencia)}")
                                val proximo = programacion.proximoDia?.let(LocalDate::ofEpochDay)
                                    ?.atTime(hora)?.atZone(ahora.zone)
                                Etiqueta(if (proximo == null) "Sin próximos avisos programados."
                                else "Próximo aviso: ${proximo.textoProximo(ahora.toLocalDate())}")
                            } else Etiqueta("Sin aviso activo")
                            Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                                Enlace(if (aviso == null) "Configurar" else "Editar aviso", editar)
                                if (aviso != null) Enlace("Eliminar aviso", eliminar)
                            }
                        }
                    }
                }
            }
        }
    }
    idEditor?.let { id ->
        EditorAvisoPago(opciones, { idEditor = null }) {
            conPermiso { configurar(id, it) }
            idEditor = null
        }
    }
    idEliminar?.let { id ->
        AlertDialog(
            onDismissRequest = { idEliminar = null },
            title = { Text("¿Eliminar el recordatorio?") },
            confirmButton = { TextButton(onClick = { configurar(id, null); idEliminar = null }) { Text("Eliminar aviso") } },
            dismissButton = { TextButton(onClick = { idEliminar = null }) { Text("Cancelar") } },
        )
    }
}

private fun textoAnticipacion(dias: Int) = when (dias) {
    0 -> "El mismo día"
    1 -> "1 día antes"
    else -> "$dias días antes"
}

private fun textoFrecuencia(frecuencia: FrecuenciaAvisoPago) = when (frecuencia) {
    FrecuenciaAvisoPago.UnaVez -> "Una vez"
    FrecuenciaAvisoPago.Diaria -> "Cada día"
    FrecuenciaAvisoPago.CadaTresDias -> "Cada 3 días"
    FrecuenciaAvisoPago.Semanal -> "Cada semana"
}


@Composable
internal fun PantallaPermisosIniciales(
    recordatorios: RecordatoriosViewModel,
    continuar: () -> Unit,
) {
    val lista = TipoAviso.entries.map { it.canal }
    var habilitado by remember { mutableStateOf(lista.all(recordatorios::permiteConfigurar)) }
    val error by recordatorios.error.collectAsState()
    Column(Modifier.fillMaxSize()) {
        Cabecera("Notificaciones y recordatorios")
        Cuerpo(Modifier.weight(1f)) {
            Destacado("Recibe avisos de PayRoutine")
            Etiqueta("Puedes recibir avisos de pagos, de ingresos y gastos, y del presupuesto mensual. También puedes activarlos más adelante desde Ajustes.")
            PermisosRecordatorios(recordatorios, lista) { habilitado = it }
            if (error) Etiqueta("No se pudo guardar este paso. Vuelve a intentarlo.", RojoGasto)
            if (habilitado) BotonPrincipal("Continuar", alPulsar = continuar)
            else Enlace("Ahora no", continuar)
        }
    }
}

@Composable
internal fun DialogoPermisosRecordatorios(
    recordatorios: RecordatoriosViewModel,
    canal: String,
    cerrar: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = cerrar,
        title = { Text("Permisos para recordatorios") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Etiqueta("Para configurar este aviso, habilita las notificaciones y las alarmas exactas que solicite Android.")
                PermisosRecordatorios(recordatorios, listOf(canal))
            }
        },
        confirmButton = { TextButton(onClick = cerrar) { Text("Volver") } },
    )
}

@Composable
private fun PermisosRecordatorios(
    recordatorios: RecordatoriosViewModel,
    canales: List<String>,
    alCambiar: (Boolean) -> Unit = {},
) {
    val contexto = LocalContext.current
    val ciclo = LocalLifecycleOwner.current.lifecycle
    val fase by ciclo.currentStateFlow.collectAsState()
    var revision by remember { mutableIntStateOf(0) }
    var continuarConAlarmas by rememberSaveable { mutableStateOf(false) }
    var seSolicito by rememberSaveable { mutableStateOf(false) }
    val bloqueados = remember(recordatorios, canales, fase, revision) {
        canales.filterNot(recordatorios::notificacionesHabilitadas)
    }
    val exactas = remember(recordatorios, fase, revision) { recordatorios.alarmasExactasHabilitadas() }
    val canalesConRestricciones = remember(recordatorios, canales, fase, revision) {
        canales.filter { recordatorios.canalSilenciado(it) || recordatorios.vibracionDesactivada(it) }
    }
    val noMolestar = remember(recordatorios, fase, revision) { recordatorios.noMolestarActivo() }
    val informar by rememberUpdatedState(alCambiar)
    LaunchedEffect(bloqueados, exactas) { informar(bloqueados.isEmpty() && exactas) }
    fun ajustesNotificaciones(canal: String? = null) = Intent(
        if (canal == null) Settings.ACTION_APP_NOTIFICATION_SETTINGS else Settings.ACTION_CHANNEL_NOTIFICATION_SETTINGS,
    ).putExtra(Settings.EXTRA_APP_PACKAGE, contexto.packageName).apply {
        canal?.let { putExtra(Settings.EXTRA_CHANNEL_ID, it) }
    }

    val solicitud = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { concedido ->
        revision++
        seSolicito = true
        if (concedido && canales.all(recordatorios::notificacionesHabilitadas)) continuarConAlarmas = true
    }
    val ajustes = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) {
        revision++
        if (canales.all(recordatorios::notificacionesHabilitadas)) continuarConAlarmas = true
    }
    val ajustesAlarmas = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { revision++ }
    LaunchedEffect(continuarConAlarmas, fase) {
        if (!continuarConAlarmas || fase != Lifecycle.State.RESUMED) return@LaunchedEffect
        delay(250)
        continuarConAlarmas = false
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S && !recordatorios.alarmasExactasHabilitadas()) {
            ajustesAlarmas.launch(Intent(Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM,
                Uri.fromParts("package", contexto.packageName, null)))
        }
    }

    Tarjeta(Modifier.fillMaxWidth(), espacio = 8) {
        Destacado(if (bloqueados.isEmpty() && exactas) "Permisos habilitados" else "Permisos pendientes")
        if (bloqueados.isNotEmpty()) {
            Etiqueta("Notificaciones bloqueadas. En Ajustes de Android, permite los avisos de PayRoutine.", RojoGasto)
        }
        if (!exactas) {
            Etiqueta("Alarmas exactas desactivadas. Tus configuraciones se conservan, pero los avisos están bloqueados hasta que habilites este permiso.", RojoGasto)
        }
        if (noMolestar) Etiqueta("No molestar está activo. Android puede silenciar los avisos.")
        if (recordatorios.actividadRestringida()) Etiqueta("Android restringe la actividad en segundo plano de PayRoutine.")
        canalesConRestricciones.filterNot { it in bloqueados }.forEach { canal ->
            val nombre = TipoAviso.entries.first { it.canal == canal }.titulo
            if (recordatorios.canalSilenciado(canal)) Etiqueta("Android tiene silenciado este canal: $nombre.")
            if (recordatorios.vibracionDesactivada(canal)) Etiqueta("Vibración desactivada: $nombre.")
            Enlace("Ajustes de sonido · $nombre") { ajustes.launch(ajustesNotificaciones(canal)) }
        }
        if (bloqueados.isNotEmpty() || !exactas) BotonPrincipal("Habilitar avisos paso a paso") {
            if (bloqueados.isNotEmpty()) {
                if (Build.VERSION.SDK_INT >= 33 && !seSolicito &&
                    ContextCompat.checkSelfPermission(contexto, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
                ) solicitud.launch(Manifest.permission.POST_NOTIFICATIONS)
                else ajustes.launch(ajustesNotificaciones(bloqueados.singleOrNull()))
            } else continuarConAlarmas = true
        }
        Enlace("Ajustes de notificaciones de Android") { ajustes.launch(ajustesNotificaciones()) }
    }
}


@Composable
internal fun SelectoresEnEspanol(contenido: @Composable () -> Unit) {
    val contexto = LocalContext.current
    val configuracion = LocalConfiguration.current
    val configuracionEnEspanol = remember(configuracion) {
        Configuration(configuracion).apply { setLocale(idiomaSelectores) }
    }
    val contextoEnEspanol = remember(contexto, configuracionEnEspanol) {
        ContextThemeWrapper(contexto, contexto.theme).apply { applyOverrideConfiguration(configuracionEnEspanol) }
    }
    CompositionLocalProvider(
        LocalContext provides contextoEnEspanol,
        LocalConfiguration provides configuracionEnEspanol,
        content = contenido,
    )
}

@Composable
internal fun FilaConfiguracion(etiqueta: String, valor: String, abrir: () -> Unit) {
    Row(
        Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Etiqueta(etiqueta)
        Enlace(valor, abrir)
    }
}
