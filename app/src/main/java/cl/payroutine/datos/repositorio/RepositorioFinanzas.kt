package cl.payroutine.datos.repositorio

import androidx.room.withTransaction
import cl.payroutine.datos.local.BaseDatosPayRoutine
import cl.payroutine.datos.local.consejosPredefinidos
import cl.payroutine.datos.local.repartirPesos
import cl.payroutine.datos.local.entidad.Categoria
import cl.payroutine.datos.local.entidad.IconoCategoria
import cl.payroutine.datos.local.entidad.AvisoEmitido
import cl.payroutine.datos.local.entidad.Movimiento
import cl.payroutine.datos.local.entidad.ObligacionPago
import cl.payroutine.datos.local.entidad.PagoPendiente
import cl.payroutine.datos.local.entidad.ConfiguracionAvisoPago
import cl.payroutine.datos.local.entidad.OpcionesAvisoPago
import cl.payroutine.datos.local.entidad.claveAvisoPago
import cl.payroutine.datos.local.entidad.RecordatorioPago
import cl.payroutine.datos.local.entidad.aLaHora
import cl.payroutine.datos.local.entidad.proximoAviso
import cl.payroutine.datos.local.entidad.Presupuesto
import cl.payroutine.datos.local.entidad.RecordatorioMovimiento
import cl.payroutine.datos.local.entidad.TipoMovimiento
import cl.payroutine.datos.local.entidad.ModalidadPresupuesto
import cl.payroutine.datos.local.entidad.PreferenciasPresupuesto
import cl.payroutine.datos.local.entidad.PresupuestoMensual
import cl.payroutine.datos.local.entidad.indice
import cl.payroutine.datos.local.entidad.mesDesdeIndice
import cl.payroutine.datos.local.normalizarNombreCategoria
import java.time.LocalDate
import java.time.ZoneId
import java.time.YearMonth
import java.time.ZonedDateTime
import java.math.RoundingMode
import java.util.Date
import kotlinx.coroutines.flow.map

class RepositorioFinanzas(private val baseDatos: BaseDatosPayRoutine) {
    private val categoriaDao = baseDatos.categoriaDao()
    private val movimientoDao = baseDatos.movimientoDao()
    private val presupuestoDao = baseDatos.presupuestoDao()
    private val pagoPendienteDao = baseDatos.pagoPendienteDao()
    private val obligacionPagoDao = baseDatos.obligacionPagoDao()
    private val usuarioDao = baseDatos.usuarioDao()
    private val recordatorioDao = baseDatos.recordatorioMovimientoDao()
    private val avisoPagoDao = baseDatos.recordatorioPagoDao()
    private val mensualDao = baseDatos.presupuestoMensualDao()

    fun observarUsuario() = usuarioDao.observar()
    internal fun observarHistorialAvisos(usuarioId: String) = baseDatos.avisoEmitidoDao().observar(usuarioId)
    internal suspend fun guardarAviso(aviso: AvisoEmitido) {
        baseDatos.withTransaction {
            if (usuarioDao.idActual() == aviso.usuarioId) baseDatos.avisoEmitidoDao().guardar(aviso)
        }
    }
    internal suspend fun marcarAvisosLeidos(usuarioId: String, ids: List<String>) = baseDatos.withTransaction {
        ids.chunked(400).forEach { baseDatos.avisoEmitidoDao().marcarLeidos(usuarioId, it) }
    }
    internal suspend fun eliminarAviso(usuarioId: String, id: String) = baseDatos.avisoEmitidoDao().eliminar(usuarioId, id)
    internal suspend fun eliminarHistorialAvisos(usuarioId: String) = baseDatos.avisoEmitidoDao().eliminarTodos(usuarioId)
    fun observarConsejos() = baseDatos.consejoAhorroDao().observar()
    suspend fun prepararConsejos() = baseDatos.consejoAhorroDao().guardar(consejosPredefinidos)

    fun observarRecordatorio(usuarioId: String) = recordatorioDao.observar(usuarioId)
    suspend fun obtenerRecordatorio() = recordatorioDao.obtener()
    suspend fun guardarRecordatorio(recordatorio: RecordatorioMovimiento) = recordatorioDao.guardar(recordatorio)

    suspend fun registrarUsuario(nombreCompleto: String, apodo: String) {
        require(nombreCompleto.isNotBlank() && apodo.isNotBlank())
        baseDatos.withTransaction {
            prepararCategoriasIniciales()
            prepararConsejos()
            val nuevoUsuario = !usuarioDao.existe()
            usuarioDao.registrarSiFalta(nombreCompleto.trim(), apodo.trim())
            if (nuevoUsuario) {
                mensualDao.guardarPreferencias(
                    PreferenciasPresupuesto(requireNotNull(usuarioDao.idActual()), configuracionPendiente = true,
                        configurarNotificaciones = true),
                )
            }
        }
    }

    suspend fun actualizarDatosUsuario(id: String, nombreCompleto: String, apodo: String): Int {
        require(nombreCompleto.isNotBlank() && apodo.isNotBlank())
        return usuarioDao.actualizarDatos(id, nombreCompleto.trim(), apodo.trim())
    }

    fun observarCategorias() = categoriaDao.observarTodos()
    fun observarCategoriasConUso(mes: YearMonth = YearMonth.now(), zona: ZoneId = ZoneId.systemDefault()) =
        categoriaDao.observarConUso(
            mes.atDay(1).atStartOfDay(zona).toInstant().toEpochMilli(),
            mes.plusMonths(1).atDay(1).atStartOfDay(zona).toInstant().toEpochMilli(),
        )

    suspend fun prepararCategoriasIniciales() = categoriaDao.prepararIniciales()

    /** Devuelve false si el nombre ya está en uso en este tipo de categoría. */
    suspend fun crearCategoriaPersonalizada(nombre: String, tipo: TipoMovimiento): Boolean = baseDatos.withTransaction {
        require(nombre.isNotBlank())
        prepararCategoriasIniciales()
        if (nombreCategoriaEnUso(nombre, tipo)) return@withTransaction false
        categoriaDao.insertar(Categoria(nombre = nombre.trim(), tipo = tipo, esPredefinida = false))
        true
    }

    internal suspend fun editarCategoria(
        id: Int,
        nombre: String,
        tipo: TipoMovimiento,
        icono: IconoCategoria?,
        destinoId: Int?,
    ): Boolean = baseDatos.withTransaction {
        require(nombre.isNotBlank())
        val categoria = buscarCategoriaParaModificar(id)
        val cambiaTipo = tipo != categoria.tipo
        val cambiaNombre = normalizarNombreCategoria(nombre) != normalizarNombreCategoria(categoria.nombre)
        if ((cambiaTipo || cambiaNombre) && nombreCategoriaEnUso(nombre, tipo, id)) return@withTransaction false
        if (cambiaTipo) reasignarUsosCategoria(categoria, destinoId)
        categoriaDao.actualizar(categoria.copy(nombre = nombre.trim(), tipo = tipo, icono = icono))
        true
    }

    internal suspend fun eliminarCategoria(id: Int, destinoId: Int?) = baseDatos.withTransaction {
        val categoria = buscarCategoriaParaModificar(id)
        reasignarUsosCategoria(categoria, destinoId)
        categoriaDao.eliminar(categoria)
    }

    private suspend fun buscarCategoriaParaModificar(id: Int): Categoria =
        requireNotNull(categoriaDao.buscarPorId(id)) { "La categoría ya no está disponible." }

    private suspend fun nombreCategoriaEnUso(nombre: String, tipo: TipoMovimiento, exceptuarId: Int? = null): Boolean {
        val clave = normalizarNombreCategoria(nombre)
        return categoriaDao.obtenerTodos().any {
            it.id != exceptuarId && it.tipo == tipo && normalizarNombreCategoria(it.nombre) == clave
        }
    }

    private suspend fun reasignarUsosCategoria(categoria: Categoria, destinoId: Int?) {
        require(
            destinoId == null ||
                (destinoId != categoria.id && categoriaDao.buscarPorId(destinoId)?.tipo == categoria.tipo),
        ) { "Elige una categoría disponible del mismo tipo." }
        movimientoDao.reasignarCategoria(categoria.id, destinoId, categoria.tipo)
        obligacionPagoDao.reasignarCategoria(categoria.id, destinoId.takeIf { categoria.tipo == TipoMovimiento.Gasto })
        presupuestoDao.desvincularCategoria(categoria.id)
    }

    fun observarMovimientos() = movimientoDao.observarTodos()
    fun observarMovimientosConCategoria() = movimientoDao.observarConCategoria()
    fun observarPresupuestos() = presupuestoDao.observarTodos()
    fun observarPagos() = pagoPendienteDao.observarTodos()
    fun observarPagosConCategoria() = pagoPendienteDao.observarConCategoria()
    fun observarPagosPendientes() = observarPagosConCategoria().map { pagos -> pagos.filterNot { it.pago.pagado } }

    internal fun observarConfiguracionesAvisosPago(usuarioId: String): kotlinx.coroutines.flow.Flow<List<cl.payroutine.datos.local.dao.ConfiguracionConProgramacion>> =
        avisoPagoDao.observarConfiguraciones(usuarioId)

    internal suspend fun guardarConfiguracionAvisoPago(usuarioId: String, pagoId: Int, opciones: OpcionesAvisoPago?) =
        baseDatos.withTransaction {
            if (usuarioDao.idActual() != usuarioId) return@withTransaction
            configurarAvisoPago(usuarioId, pagoId, opciones)
        }

    private suspend fun configurarAvisoPago(usuarioId: String, pagoId: Int, opciones: OpcionesAvisoPago?) {
        val pago = pagoPendienteDao.buscarPorId(pagoId) ?: return
        val obligacion = pago.obligacionId
        if (obligacion?.let { obligacionPagoDao.buscarPorId(it)?.eliminada } == true) return
        val clave = claveAvisoPago(obligacion, pago.id)
        val cuotas = obligacion?.let { pagoPendienteDao.obtenerCuotas(it) } ?: listOf(pago)
        val ids = cuotas.map { it.id }
        if (opciones == null) {
            ids.chunked(400).forEach { avisoPagoDao.deseleccionar(it) }
            avisoPagoDao.eliminarConfiguracion(clave)
            return
        }
        val anterior = avisoPagoDao.configuracion(clave)
        val nueva = ConfiguracionAvisoPago(clave, usuarioId, obligacion, pago.id.takeIf { obligacion == null }, true, opciones)
        avisoPagoDao.guardarPreferencias(nueva)
        if (anterior == null) avisoPagoDao.seleccionar(cuotas.filterNot { it.pagado }.map { RecordatorioPago(it.id) })
        else if (anterior.opciones != opciones || !anterior.activo) {
            ids.chunked(400).forEach { avisoPagoDao.invalidarProgramaciones(it) }
        }
    }

    internal suspend fun planificarAvisosPago(
        ahora: ZonedDateTime,
        entregar: Boolean,
        conservarHoraTranscurrida: Boolean,
        recuperar: Boolean = false,
    ): PlanAvisosPago = baseDatos.withTransaction {
        val usuarioId = usuarioDao.idActual() ?: return@withTransaction PlanAvisosPago()
        val hoy = ahora.toLocalDate()
        val entregarAhora = mutableListOf<PagoPendiente>()
        var siguiente: ZonedDateTime? = null
        val filas = avisoPagoDao.pendientesSeleccionados()
        val recuperados = mutableMapOf<String, PagoPendiente>()
        for ((pago, guardado, configuracion) in filas) {
            val opciones = configuracion.opciones
            val local = pago.fechaVencimiento.toInstant().atZone(ahora.zone).toLocalDate()
            val marca = pago.fechaVencimiento.time
            val anterior = if (guardado.vencimientoProgramado != null && guardado.vencimientoProgramado != marca) {
                RecordatorioPago(pago.id)
            } else guardado
            val diaProgramado = anterior.diaProgramado
            val listo = anterior.diaVencimientoProgramado == local.toEpochDay() &&
                diaProgramado != null && diaProgramado <= hoy.toEpochDay() &&
                anterior.ultimoAviso != hoy.toEpochDay() &&
                !ahora.isBefore(opciones.aLaHora(LocalDate.ofEpochDay(diaProgramado), ahora))
            val actualizado = if (listo && (entregar || recuperar)) {
                if (recuperar) {
                    val elegido = recuperados[configuracion.clave]
                    if (elegido == null || compareValuesBy(pago, elegido, { it.fechaVencimiento }, { it.id }) < 0) {
                        recuperados[configuracion.clave] = pago
                    }
                } else entregarAhora.add(pago)
                anterior.copy(diaProgramado = null, ultimoAviso = hoy.toEpochDay())
            } else anterior
            val proximo = opciones.proximoAviso(actualizado, local, ahora, conservarHoraTranscurrida)
            val nuevo = actualizado.copy(
                vencimientoProgramado = marca,
                diaVencimientoProgramado = local.toEpochDay(),
                diaProgramado = proximo?.toEpochDay(),
            )
            if (nuevo != guardado) {
                avisoPagoDao.actualizarPrograma(pago.id, marca, local.toEpochDay(), nuevo.diaProgramado, nuevo.ultimoAviso)
            }
            proximo?.let {
                val turno = opciones.aLaHora(it, ahora)
                if (siguiente == null || turno.isBefore(siguiente)) siguiente = turno
            }
        }
        entregarAhora.addAll(recuperados.values)
        PlanAvisosPago(usuarioId, filas.map { it.pago }, entregarAhora, siguiente)
    }

    suspend fun registrarPagoUnico(datos: NuevoPagoUnico): Long = baseDatos.withTransaction {
        require(datos.monto in 1..MONTO_MAXIMO_EXACTO) { "El monto debe ser un número positivo de pesos enteros" }
        val nombre = datos.nombre.trim()
        val vencimiento = Date.from(datos.vencimiento.atStartOfDay(ZoneId.systemDefault()).toInstant())
        val obligacionId = registrarObligacion(nombre, datos.categoriaId)
        val id = pagoPendienteDao.insertar(
            PagoPendiente(
                descripcion = nombre,
                monto = datos.monto,
                fechaVencimiento = vencimiento,
                esCuota = false,
                pagado = false,
                obligacionId = obligacionId,
            ),
        )
        datos.recordatorio?.let { configurarAvisoPago(requireNotNull(usuarioDao.idActual()), id.toInt(), it) }
        usuarioDao.marcarRegistroDePago()
        id
    }

    internal suspend fun registrarDeuda(datos: NuevaDeudaEnCuotas): Long = baseDatos.withTransaction {
        validarCronogramaCuotas(datos)
        val nombre = datos.nombre.trim()
        val obligacionId = registrarObligacion(nombre, datos.categoriaId)
        val zona = ZoneId.systemDefault()
        val cantidad = datos.cronograma.size
        val vencimientos = datos.cronograma.mapIndexed { indice, cuota ->
            val numero = indice + 1
            PagoPendiente(
                descripcion = "$nombre · Cuota $numero de $cantidad",
                monto = cuota.monto,
                fechaVencimiento = Date.from(cuota.vencimiento.atStartOfDay(zona).toInstant()),
                esCuota = true,
                cuotaActual = numero,
                totalCuotas = cantidad,
                pagado = numero <= datos.cuotasPagadas,
                obligacionId = obligacionId,
            )
        }
        val id = pagoPendienteDao.insertarTodas(vencimientos).first()
        datos.recordatorio?.let { configurarAvisoPago(requireNotNull(usuarioDao.idActual()), id.toInt(), it) }
        usuarioDao.marcarRegistroDePago()
        id
    }

    private suspend fun validarObligacion(nombre: String, categoriaId: Int?) {
        require(nombre.isNotBlank()) { "El nombre del pago es obligatorio" }
        require(categoriaId == null || categoriaDao.buscarPorId(categoriaId)?.tipo == TipoMovimiento.Gasto) {
            "La categoría del pago debe ser de gasto"
        }
    }

    private suspend fun registrarObligacion(nombre: String, categoriaId: Int?): Int {
        validarObligacion(nombre, categoriaId)
        return obligacionPagoDao.insertar(ObligacionPago(nombre = nombre, categoriaId = categoriaId)).toInt()
    }

    internal suspend fun editarVencimiento(anterior: PagoPendiente, datos: NuevoPagoUnico, zona: ZoneId) =
        baseDatos.withTransaction {
            val actual = pagoPendienteDao.buscarPorId(anterior.id)
            require(actual == anterior && !anterior.pagado) {
                "El pago cambió. Vuelve a abrirlo para editarlo."
            }
            require(datos.monto in 1..MONTO_MAXIMO_EXACTO && datos.vencimiento.year in aniosCronograma) {
                "Revisa el monto y la fecha de vencimiento."
            }
            val nombre = datos.nombre.trim()
            validarObligacion(nombre, datos.categoriaId)
            val obligacion = anterior.obligacionId?.let { obligacionPagoDao.buscarPorId(it) }
            require(obligacion?.eliminada != true) { "Este pago fue eliminado." }
            require(obligacion == null || pagoPendienteDao.obtenerCuotas(obligacion.id).size == 1) {
                "Edita las cuotas desde el detalle de la deuda."
            }
            val obligacionId = if (obligacion != null) {
                obligacionPagoDao.actualizar(obligacion.copy(nombre = nombre, categoriaId = datos.categoriaId))
                obligacion.id
            } else obligacionPagoDao.insertar(ObligacionPago(nombre = nombre, categoriaId = datos.categoriaId)).toInt()
            val vencimiento = anterior.conservarOActualizarVencimiento(datos.vencimiento, zona)
            pagoPendienteDao.actualizar(anterior.copy(
                descripcion = nombre, monto = datos.monto, fechaVencimiento = vencimiento, obligacionId = obligacionId,
            ))
            if (obligacion == null) {
                val claveAnterior = claveAvisoPago(null, anterior.id)
                avisoPagoDao.configuracion(claveAnterior)?.let {
                    avisoPagoDao.eliminarConfiguracion(claveAnterior)
                    avisoPagoDao.guardarPreferencias(it.copy(
                        clave = claveAvisoPago(obligacionId, anterior.id), obligacionId = obligacionId, pagoAnteriorId = null,
                    ))
                }
            }
            if (vencimiento != anterior.fechaVencimiento) avisoPagoDao.reiniciarVencimiento(anterior.id)
        }

    internal suspend fun editarDeuda(plan: EdicionDeuda, zona: ZoneId) = baseDatos.withTransaction {
        validarObligacion(plan.nombre, plan.categoriaId)
        val inicial = plan.originales.first()
        val obligacion = requireNotNull(inicial.pago.obligacionId?.let { obligacionPagoDao.buscarPorId(it) }) {
            "La deuda ya no está disponible."
        }
        val actuales = pagoPendienteDao.obtenerCuotas(obligacion.id)
        require(!obligacion.eliminada && obligacion.nombre == inicial.nombreObligacion &&
            obligacion.categoriaId == inicial.categoriaId && actuales == plan.originales.map { it.pago }.sortedBy { it.id }) {
            "La deuda cambió. Vuelve a revisar los cambios antes de guardarlos."
        }
        val idsConservados = plan.cuotas.mapNotNull { it.original?.pago?.id }.toSet()
        actuales.filterNot { it.id in idsConservados }.forEach { pagoPendienteDao.eliminar(it) }
        obligacionPagoDao.actualizar(obligacion.copy(nombre = plan.nombre, categoriaId = plan.categoriaId))
        val configurarAvisos = avisoPagoDao.configuracion(claveAvisoPago(obligacion.id, inicial.pago.id))?.activo == true
        val nuevosAvisos = mutableListOf<RecordatorioPago>()
        for (cuota in plan.cuotas) {
            val original = cuota.original?.pago
            val fecha = original?.conservarOActualizarVencimiento(cuota.vencimiento, zona)
                ?: Date.from(cuota.vencimiento.atStartOfDay(zona).toInstant())
            val actualizada = PagoPendiente(
                id = original?.id ?: 0, descripcion = "${plan.nombre} · Cuota ${cuota.numero} de ${plan.cuotas.size}",
                monto = cuota.monto, fechaVencimiento = fecha, esCuota = true, cuotaActual = cuota.numero,
                totalCuotas = plan.cuotas.size, pagado = cuota.pagada, obligacionId = obligacion.id,
                movimientoId = original?.movimientoId,
            )
            if (original == null) {
                val id = pagoPendienteDao.insertar(actualizada).toInt()
                if (configurarAvisos) nuevosAvisos.add(RecordatorioPago(id))
            } else if (actualizada != original) {
                if (original.movimientoId != null && cuota.monto != original.monto) {
                    val movimiento = movimientoDao.buscarPorId(original.movimientoId)
                    require(movimiento != null && movimiento.fecha == cuota.original.fechaPago && movimiento.monto == original.monto) {
                        "Un gasto cambió. Vuelve a revisar la vista previa antes de guardar."
                    }
                    movimientoDao.actualizar(movimiento.copy(monto = cuota.monto))
                }
                pagoPendienteDao.actualizar(actualizada)
                if (fecha != original.fechaVencimiento) avisoPagoDao.reiniciarVencimiento(original.id)
            }
        }
        if (nuevosAvisos.isNotEmpty()) avisoPagoDao.seleccionar(nuevosAvisos)
    }

    private fun PagoPendiente.conservarOActualizarVencimiento(vencimiento: LocalDate, zona: ZoneId): Date =
        if (fechaVencimiento.toInstant().atZone(zona).toLocalDate() == vencimiento) fechaVencimiento
        else Date.from(vencimiento.atStartOfDay(zona).toInstant())

    internal suspend fun eliminarPago(id: Int, decision: EliminacionPago) = baseDatos.withTransaction {
        val pago = requireNotNull(pagoPendienteDao.buscarPorId(id)) { "El pago ya no está disponible." }
        val obligacion = pago.obligacionId?.let { obligacionPagoDao.buscarPorId(it) }
        require(obligacion?.eliminada != true) { "Este pago fue eliminado." }
        val vencimientos = obligacion?.let { pagoPendienteDao.obtenerCuotas(it.id) } ?: listOf(pago)
        require(vencimientos.size > 1 || !pago.pagado) { "Deshaz el pago antes de eliminarlo." }
        require((decision != EliminacionPago.SinPagos) == vencimientos.any { it.pagado }) {
            "Los pagos realizados cambiaron. Vuelve a abrir la confirmación."
        }
        val conservar = decision == EliminacionPago.ConservarPagos
        val clave = claveAvisoPago(obligacion?.id, pago.id)
        vencimientos.map { it.id }.chunked(400).forEach { avisoPagoDao.deseleccionar(it) }
        avisoPagoDao.eliminarConfiguracion(clave)
        for (vencimiento in vencimientos) {
            if (conservar && vencimiento.pagado) continue
            pagoPendienteDao.eliminar(vencimiento)
            vencimiento.movimientoId?.let { movimientoDao.eliminarPorId(it) }
        }
        if (obligacion != null) {
            if (conservar) obligacionPagoDao.actualizar(obligacion.copy(eliminada = true))
            else obligacionPagoDao.eliminarPorId(obligacion.id)
        }
    }

    internal suspend fun pagarVencimientos(
        ids: List<Int>,
        fecha: LocalDate,
        nota: String,
        obligacionOrdenada: Int? = null,
    ) = baseDatos.withTransaction {
        require(ids.isNotEmpty()) { "Selecciona al menos un vencimiento." }
        val fechaEfectiva = fechaMovimiento(fecha)
        val vencimientos = ids.distinct().map { id ->
            requireNotNull(pagoPendienteDao.buscarPorId(id)) { "Un vencimiento ya no está disponible." }
        }
        if (vencimientos.all { it.pagado && it.movimientoId != null }) return@withTransaction
        require(vencimientos.none { it.pagado }) { "La selección cambió. Vuelve a elegir los vencimientos pendientes." }
        if (obligacionOrdenada != null) {
            val primerasPendientes = pagoPendienteDao.obtenerCuotas(obligacionOrdenada)
                .filter { it.esCuota && !it.pagado }.sortedBy { it.cuotaActual }
                .take(vencimientos.size).map { it.id }
            require(primerasPendientes == vencimientos.map { it.id }) {
                "Selecciona las primeras cuotas pendientes en orden."
            }
        }

        for (pago in vencimientos) {
            val categoriaId = pago.obligacionId?.let { obligacionPagoDao.obtenerCategoria(it) }
            require(categoriaId == null || categoriaDao.buscarPorId(categoriaId)?.tipo == TipoMovimiento.Gasto) {
                "La categoría de «${pago.descripcion}» ya no está disponible."
            }
            require(pago.monto >= 0) { "El monto de «${pago.descripcion}» debe ser positivo." }
            val movimientoId = movimientoDao.insertar(
                Movimiento(
                    nombre = pago.descripcion, tipo = TipoMovimiento.Gasto, monto = pago.monto,
                    fecha = fechaEfectiva, categoriaId = categoriaId, nota = nota.trim().takeIf { it.isNotEmpty() },
                ),
            )
            require(pagoPendienteDao.marcarPagado(pago.id, Math.toIntExact(movimientoId)) == 1) {
                "La selección cambió. Vuelve a elegir los vencimientos pendientes."
            }
            avisoPagoDao.reiniciarVencimiento(pago.id)
        }
        usuarioDao.marcarRegistroDeMovimiento()
    }

    internal suspend fun deshacerPago(id: Int, movimientoId: Int) = baseDatos.withTransaction {
        val pago = pagoPendienteDao.buscarPorId(id)
        require(pago?.obligacionId?.let { obligacionPagoDao.buscarPorId(it)?.eliminada } != true) {
            "El pago original fue eliminado."
        }
        retirarPago(id, movimientoId)
    }

    internal suspend fun deshacerCuotas(obligacionId: Int, pagos: List<Pair<Int, Int>>) = baseDatos.withTransaction {
        require(pagos.isNotEmpty()) { "Selecciona al menos una cuota pagada." }
        require(obligacionPagoDao.buscarPorId(obligacionId)?.eliminada == false) { "La deuda ya no está disponible." }
        val cuotas = pagoPendienteDao.obtenerCuotas(obligacionId).associateBy { it.id }
        val seleccion = pagos.distinct()
        require(seleccion.all { (id, movimientoId) ->
            cuotas[id]?.let { it.esCuota && it.pagado && it.movimientoId == movimientoId } == true
        }) { "Las cuotas pagadas cambiaron. Vuelve a seleccionar los pagos." }
        for ((id, movimientoId) in seleccion) {
            check(retirarPago(id, movimientoId))
        }
    }

    private suspend fun retirarPago(id: Int, movimientoId: Int): Boolean {
        if (pagoPendienteDao.deshacerPago(id, movimientoId) != 1) return false
        check(movimientoDao.eliminarPorId(movimientoId) == 1)
        return true
    }

    internal fun observarPresupuestosMensuales() = mensualDao.observar()
    internal fun observarPreferenciasPresupuesto(usuarioId: String) = mensualDao.observarPreferencias(usuarioId)
    internal suspend fun preferenciasPresupuesto() = mensualDao.preferenciasActuales()
    internal suspend fun existePresupuesto(mes: YearMonth) = mensualDao.obtener(mes.year, mes.monthValue) != null

    internal suspend fun actualizarPreferenciasPresupuesto(
        usuarioId: String,
        cambiar: (PreferenciasPresupuesto) -> PreferenciasPresupuesto,
    ) = baseDatos.withTransaction {
        if (usuarioDao.idActual() != usuarioId) return@withTransaction
        val anteriores = mensualDao.preferencias(usuarioId) ?: PreferenciasPresupuesto(usuarioId)
        mensualDao.guardarPreferencias(cambiar(anteriores))
    }

    internal suspend fun guardarPresupuestoMensual(
        usuarioId: String,
        mes: YearMonth,
        limiteGeneral: Long?,
        limites: Map<Int, Long>,
    ) = baseDatos.withTransaction {
        check(usuarioDao.idActual() == usuarioId)
        require((limiteGeneral != null) xor limites.isNotEmpty())
        require((limiteGeneral?.let(::listOf) ?: limites.values).all { it > 0 })
        val categorias = categoriaDao.obtenerTodos().filter { it.tipo == TipoMovimiento.Gasto }.map { it.id }.toSet()
        require(categorias.containsAll(limites.keys))
        val anterior = mensualDao.obtener(mes.year, mes.monthValue)
        guardarPeriodo(mes, limiteGeneral, limites, anterior?.ingresoReferencia)
        val preferencias = mensualDao.preferencias(usuarioId) ?: PreferenciasPresupuesto(usuarioId)
        if (preferencias.configuracionPendiente) {
            mensualDao.guardarPreferencias(preferencias.copy(configuracionPendiente = false))
        }
    }

    internal suspend fun configurarAutomatico(
        usuarioId: String,
        activar: Boolean,
        usarMesAnterior: Boolean,
        actual: YearMonth,
        zona: ZoneId,
    ) = baseDatos.withTransaction {
        if (usuarioDao.idActual() != usuarioId) return@withTransaction
        val anteriores = mensualDao.preferencias(usuarioId) ?: PreferenciasPresupuesto(usuarioId)
        val primerMes = if (activar) anteriores.primerMesAutomatico ?: actual.plusMonths(1).indice() else null
        mensualDao.guardarPreferencias(anteriores.copy(configuracionPendiente = false, primerMesAutomatico = primerMes))
        if (activar && usarMesAnterior && !existePresupuesto(actual)) {
            generarDesde(actual, listOf(movimientosDelMes(actual.minusMonths(1), zona)))
        }
    }

    internal suspend fun generarPresupuestoAutomatico(actual: YearMonth, zona: ZoneId) = baseDatos.withTransaction {
        val primerMes = mensualDao.preferenciasActuales()?.primerMesAutomatico?.let(::mesDesdeIndice)
            ?: return@withTransaction
        if (actual <= primerMes || existePresupuesto(actual)) return@withTransaction
        val referencia = mutableListOf<List<Movimiento>>()
        var mes = actual.minusMonths(1)
        while (mes >= primerMes && referencia.size < 3) {
            val registros = movimientosDelMes(mes, zona)
            if (registros.isNotEmpty()) referencia.add(registros)
            mes = mes.minusMonths(1)
        }
        generarDesde(actual, referencia)
    }

    private suspend fun movimientosDelMes(mes: YearMonth, zona: ZoneId): List<Movimiento> =
        movimientoDao.obtenerEntre(
            mes.atDay(1).atStartOfDay(zona).toInstant().toEpochMilli(),
            mes.plusMonths(1).atDay(1).atStartOfDay(zona).toInstant().toEpochMilli(),
        )

    private suspend fun generarDesde(mes: YearMonth, referencia: List<List<Movimiento>>) {
        if (referencia.isEmpty()) return
        val movimientos = referencia.flatten()
        val grupos = movimientos.filter { it.tipo == TipoMovimiento.Gasto }.groupBy { it.categoriaId }
        val orden = grupos.keys.sortedWith(compareBy(nullsLast<Int>(naturalOrder())) { it })
        val promedios = orden.map { id ->
            grupos.getValue(id).sumOf { it.monto.toBigDecimal() }
                .divide(referencia.size.toBigDecimal(), java.math.MathContext.DECIMAL128)
        }
        val limites = orden.zip(repartirPesos(promedios)).toMap().filterValues { it > 0 }
        if (limites.isEmpty()) return
        val ingresos = promedio(movimientos.filter { it.tipo == TipoMovimiento.Ingreso }, referencia.size)
        guardarPeriodo(mes, null, limites, ingresos, generado = true)
    }

    private fun promedio(movimientos: List<Movimiento>, meses: Int): Long =
        movimientos.sumOf { it.monto.toBigDecimal() }
            .divide(meses.toBigDecimal(), 0, RoundingMode.HALF_UP).longValueExact()

    private suspend fun guardarPeriodo(
        mes: YearMonth,
        limiteGeneral: Long?,
        limites: Map<out Int?, Long>,
        ingresos: Long?,
        generado: Boolean = false,
    ) {
        val modalidad = if (limiteGeneral == null) ModalidadPresupuesto.Categorias else ModalidadPresupuesto.General
        val sinCategoria = if (limiteGeneral == null && !generado) presupuestoDao.sinCategoria(mes.year, mes.monthValue) else emptyList()
        mensualDao.guardar(PresupuestoMensual(mes.year, mes.monthValue, modalidad, limiteGeneral, generado, ingresos))
        presupuestoDao.eliminarPeriodo(mes.year, mes.monthValue)
        presupuestoDao.insertarTodos(limites.map { (id, monto) ->
            Presupuesto(categoriaId = id, montoPresupuestado = monto, mes = mes.monthValue, anio = mes.year)
        } + sinCategoria)
    }

    suspend fun eliminarTodosLosDatos() = baseDatos.withTransaction {
        pagoPendienteDao.eliminarTodos()
        obligacionPagoDao.eliminarTodas()
        movimientoDao.eliminarTodos()
        presupuestoDao.eliminarTodos()
        mensualDao.eliminarTodos()
        categoriaDao.restaurarIniciales()
        prepararConsejos()
        usuarioDao.eliminarTodos()
    }

    suspend fun registrarMovimiento(datos: NuevoMovimiento): Long = baseDatos.withTransaction {
        insertarMovimiento(prepararMovimiento(datos))
    }

    suspend fun editarMovimiento(id: Int, datos: NuevoMovimiento): Boolean = baseDatos.withTransaction {
        val anterior = movimientoDao.buscarPorId(id) ?: return@withTransaction false
        require(datos.tipo == anterior.tipo) { "No se puede cambiar el tipo de movimiento" }
        val movimiento = if (pagoPendienteDao.buscarIdPorMovimiento(id) == null) {
            prepararMovimiento(datos, anterior)
        } else {
            anterior.copy(
                fecha = fechaMovimiento(datos.fecha, anterior.fecha),
                nota = datos.nota.trim().takeIf { it.isNotEmpty() },
            )
        }
        movimientoDao.actualizar(movimiento) == 1
    }

    suspend fun eliminarMovimiento(id: Int): Int = movimientoDao.eliminarPorId(id)

    private suspend fun prepararMovimiento(datos: NuevoMovimiento, anterior: Movimiento? = null): Movimiento {
        require(datos.nombre.isNotBlank()) { "El nombre del movimiento es obligatorio" }
        require(datos.monto in 1..MONTO_MAXIMO_EXACTO) { "El monto debe ser un número positivo de pesos enteros" }
        require(datos.categoriaId == null || categoriaDao.buscarPorId(datos.categoriaId)?.tipo == datos.tipo) {
            "La categoría no corresponde al tipo de movimiento"
        }
        return Movimiento(
            id = anterior?.id ?: 0,
            nombre = datos.nombre.trim(),
            tipo = datos.tipo,
            monto = datos.monto,
            fecha = fechaMovimiento(datos.fecha, anterior?.fecha),
            categoriaId = datos.categoriaId,
            nota = datos.nota.trim().takeIf { it.isNotEmpty() },
        )
    }

    private fun fechaMovimiento(fecha: LocalDate, anterior: Date? = null): Date {
        val zona = ZoneId.systemDefault()
        require(fecha <= LocalDate.now(zona)) { "La fecha no puede ser futura" }
        return anterior?.takeIf { it.toInstant().atZone(zona).toLocalDate() == fecha }
            ?: Date.from(fecha.atStartOfDay(zona).toInstant())
    }

    suspend fun insertar(categoria: Categoria) = categoriaDao.insertar(categoria)
    suspend fun insertar(movimiento: Movimiento) = baseDatos.withTransaction { insertarMovimiento(movimiento) }
    suspend fun insertar(presupuesto: Presupuesto) = presupuestoDao.insertar(presupuesto)
    suspend fun insertar(pago: PagoPendiente) = baseDatos.withTransaction {
        val id = pagoPendienteDao.insertar(pago)
        usuarioDao.marcarRegistroDePago()
        id
    }

    private suspend fun insertarMovimiento(movimiento: Movimiento): Long {
        val id = movimientoDao.insertar(movimiento)
        usuarioDao.marcarRegistroDeMovimiento()
        return id
    }

    suspend fun actualizar(categoria: Categoria) = categoriaDao.actualizar(categoria)
    suspend fun actualizar(movimiento: Movimiento) = movimientoDao.actualizar(movimiento)
    suspend fun actualizar(presupuesto: Presupuesto) = presupuestoDao.actualizar(presupuesto)
    suspend fun actualizar(pago: PagoPendiente) = pagoPendienteDao.actualizar(pago)

    suspend fun eliminar(categoria: Categoria) = categoriaDao.eliminar(categoria)
    suspend fun eliminar(movimiento: Movimiento) = movimientoDao.eliminar(movimiento)
    suspend fun eliminar(presupuesto: Presupuesto) = presupuestoDao.eliminar(presupuesto)
    suspend fun eliminar(pago: PagoPendiente) = pagoPendienteDao.eliminar(pago)
}

internal data class PlanAvisosPago(
    val usuarioId: String? = null,
    val pendientes: List<PagoPendiente> = emptyList(),
    val entregar: List<PagoPendiente> = emptyList(),
    val siguiente: ZonedDateTime? = null,
)
