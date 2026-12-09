package cl.payroutine.ui.pantallas

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import cl.payroutine.datos.local.dao.PagoConCategoria
import cl.payroutine.datos.local.entidad.PagoPendiente
import cl.payroutine.datos.local.entidad.TipoMovimiento
import cl.payroutine.datos.repositorio.EdicionDeuda
import cl.payroutine.datos.repositorio.NuevoPagoUnico
import cl.payroutine.datos.repositorio.PeriodicidadCuotas
import cl.payroutine.datos.repositorio.ReprogramacionCuotas
import cl.payroutine.datos.repositorio.prepararEdicionDeuda
import cl.payroutine.datos.repositorio.validarMontoMovimiento
import cl.payroutine.ui.theme.RojoGasto
import cl.payroutine.viewmodel.EstadoCategorias
import cl.payroutine.viewmodel.EstadoOperacionPago
import cl.payroutine.viewmodel.EstadoPagos
import cl.payroutine.viewmodel.FechaLocal
import java.time.LocalDate

@Composable
internal fun PantallaEditarPago(
    estadoPagos: EstadoPagos,
    id: Int,
    estadoCategorias: EstadoCategorias,
    reintentarCategorias: () -> Unit,
    fecha: FechaLocal,
    operacion: EstadoOperacionPago,
    editarPago: (PagoPendiente, NuevoPagoUnico) -> Unit,
    editarDeuda: (EdicionDeuda) -> Unit,
    limpiarOperacion: () -> Unit,
    volver: () -> Unit,
) {
    val fila = estadoPagos.pagos.firstOrNull { it.pago.id == id && !it.obligacionEliminada }
    val cuotas = estadoPagos.cuotasPorObligacion[fila?.pago?.obligacionId].orEmpty()
    BackHandler(enabled = operacion.guardando) {}
    if (fila == null || (cuotas.isEmpty() && fila.pago.pagado)) {
        Column(Modifier.fillMaxSize()) {
            Cabecera("Editar pago", volver)
            Cuerpo(Modifier.weight(1f)) {
                Etiqueta(if (estadoPagos.cargando) "Cargando pago…" else "Este pago ya no está disponible para editar.")
            }
        }
        return
    }
    FormularioEditarPago(
        fila, cuotas, estadoCategorias, reintentarCategorias, fecha, operacion, editarPago,
        editarDeuda, limpiarOperacion, volver,
    )
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun FormularioEditarPago(
    fila: PagoConCategoria,
    cuotas: List<PagoConCategoria>,
    estadoCategorias: EstadoCategorias,
    reintentarCategorias: () -> Unit,
    fecha: FechaLocal,
    operacion: EstadoOperacionPago,
    editarPago: (PagoPendiente, NuevoPagoUnico) -> Unit,
    editarDeuda: (EdicionDeuda) -> Unit,
    limpiarOperacion: () -> Unit,
    volver: () -> Unit,
) {
    val esDeuda = cuotas.isNotEmpty()
    val totalOriginal = if (esDeuda) cuotas.sumOf { it.pago.monto.toBigInteger() } else fila.pago.monto.toBigInteger()
    val pagadas = cuotas.count { it.pago.pagado }
    val primerPendiente = cuotas.filterNot { it.pago.pagado }.minByOrNull { it.pago.cuotaActual ?: 0 }
    var nombre by rememberSaveable { mutableStateOf(fila.nombreObligacion ?: fila.pago.descripcion) }
    var monto by rememberSaveable { mutableStateOf(totalOriginal.toString()) }
    var categoriaId by rememberSaveable { mutableStateOf(fila.categoriaId) }
    var cantidadTexto by rememberSaveable { mutableStateOf(cuotas.size.toString()) }
    var fechaDia by rememberSaveable {
        mutableStateOf((if (esDeuda) primerPendiente?.diaVencimiento(fecha) ?: fecha.hoy else fila.diaVencimiento(fecha)).toEpochDay())
    }
    var reprogramar by rememberSaveable { mutableStateOf(false) }
    var periodicidad by rememberSaveable { mutableStateOf(PeriodicidadCuotas.Mensual) }
    var retroactiva by rememberSaveable { mutableStateOf(false) }
    var calendario by rememberSaveable { mutableStateOf(false) }
    var error by rememberSaveable { mutableStateOf<String?>(null) }
    var vistaPrevia by remember { mutableStateOf<EdicionDeuda?>(null) }
    val montoValidado = validarMontoMovimiento(monto)
    val montoTotal = montoValidado.valor
    val permiteRetroactividad = pagadas > 0 && montoTotal != null && montoTotal.toBigInteger() != totalOriginal
    val vencimiento = LocalDate.ofEpochDay(fechaDia)
    val categorias = estadoCategorias.categorias.map { it.categoria }.filter { it.tipo == TipoMovimiento.Gasto }
    val bloqueado = operacion.guardando || operacion.completada

    fun cerrarVistaPrevia() {
        if (bloqueado) return
        vistaPrevia = null
        limpiarOperacion()
    }
    vistaPrevia?.let { plan ->
        BackHandler { cerrarVistaPrevia() }
        VistaPreviaDeuda(plan, operacion, ::cerrarVistaPrevia) { editarDeuda(plan) }
        return
    }
    Column(Modifier.fillMaxSize().imePadding()) {
        Cabecera(if (esDeuda) "Editar deuda" else "Editar pago", volver = { if (!bloqueado) volver() })
        Cuerpo(Modifier.weight(1f), espacio = 14) {
            OutlinedTextField(
                value = nombre, onValueChange = { nombre = it }, enabled = !bloqueado,
                modifier = Modifier.fillMaxWidth(), singleLine = true, label = { Text("Nombre del pago") },
            )
            CampoMonto(
                value = monto, onValueChange = { monto = it }, enabled = !bloqueado,
                modifier = Modifier.fillMaxWidth(), singleLine = true, prefix = { Text("$ ") },
                label = { Text(if (esDeuda) "Monto total" else "Monto") },
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
            )
            if (esDeuda) {
                if (permiteRetroactividad) {
                    Etiqueta("¿Cómo quieres ajustar el monto?")
                    Segmentos(listOf("Conservar pagadas", "Recalcular pagadas"), if (retroactiva) 1 else 0) {
                        if (!bloqueado) retroactiva = it == 1
                    }
                    val explicacion = if (retroactiva) "Los gastos vinculados cambiarán en los meses en que se registraron."
                        else "El total abonado se conserva y el saldo se reparte entre las cuotas pendientes."
                    Etiqueta(explicacion)
                }
                if (primerPendiente != null) {
                    Etiqueta("Cronograma de cuotas pendientes")
                    Segmentos(listOf("Conservar fechas", "Reprogramar"), if (reprogramar) 1 else 0) {
                        if (!bloqueado) reprogramar = it == 1
                    }
                }
                if (reprogramar) {
                    OutlinedTextField(
                        value = cantidadTexto, onValueChange = { cantidadTexto = it }, enabled = !bloqueado,
                        modifier = Modifier.fillMaxWidth(), singleLine = true, label = { Text("Cantidad total de cuotas") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    )
                    Etiqueta("Periodicidad")
                    FlowRow(Modifier.selectableGroup(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        PeriodicidadCuotas.entries.forEach { opcion ->
                            Pildora(opcion.etiqueta, activa = opcion == periodicidad, habilitada = !bloqueado) { periodicidad = opcion }
                        }
                    }
                }
            }
            if (!esDeuda || reprogramar) {
                CampoVencimientoPago(
                    etiqueta = if (esDeuda) "Primer vencimiento pendiente" else "Fecha de vencimiento",
                    descripcion = "Seleccionar fecha de vencimiento", fecha = vencimiento,
                    alPulsar = if (bloqueado) null else ({ calendario = true }),
                )
            }
            Etiqueta("Categoría de gasto (opcional)")
            when {
                estadoCategorias.cargando -> Etiqueta("Cargando categorías…")
                estadoCategorias.errorCarga -> BotonPrincipal("Reintentar categorías", alPulsar = reintentarCategorias)
                categorias.isEmpty() -> Etiqueta("Sin categoría")
                else -> FlowRow(
                    Modifier.selectableGroup(), horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    categorias.forEach { categoria ->
                        Pildora(categoria.nombre, activa = categoriaId == categoria.id, habilitada = !bloqueado) {
                            categoriaId = categoria.id.takeUnless { it == categoriaId }
                        }
                    }
                }
            }
            (error ?: operacion.error)?.let { Etiqueta(it, RojoGasto) }
        }
        BotonPrincipal(
            if (operacion.guardando) "Guardando…" else if (esDeuda) "Revisar cambios" else "Guardar cambios",
            modifier = Modifier.padding(16.dp), habilitado = !bloqueado,
        ) {
            limpiarOperacion()
            error = when {
                nombre.isBlank() -> "Ingresa el nombre del pago."
                montoTotal == null -> montoValidado.error
                else -> null
            }
            if (error != null || montoTotal == null) return@BotonPrincipal
            if (esDeuda) {
                try {
                    val reprogramacion = if (reprogramar) {
                        val cantidad = requireNotNull(cantidadTexto.toIntOrNull()) { "Ingresa una cantidad válida de cuotas." }
                        ReprogramacionCuotas(cantidad, vencimiento, periodicidad)
                    } else null
                    vistaPrevia = prepararEdicionDeuda(
                        cuotas, nombre, categoriaId, montoTotal, permiteRetroactividad && retroactiva, reprogramacion, fecha.zona,
                    )
                } catch (invalido: IllegalArgumentException) {
                    error = invalido.message
                }
            } else editarPago(fila.pago, NuevoPagoUnico(nombre, montoTotal, vencimiento, categoriaId))
        }
    }
    if (calendario && !bloqueado) {
        SelectorVencimientoPago(vencimiento, cerrar = { calendario = false }) {
            fechaDia = it.toEpochDay()
            calendario = false
        }
    }
}

@Composable
private fun VistaPreviaDeuda(
    plan: EdicionDeuda,
    operacion: EstadoOperacionPago,
    volver: () -> Unit,
    guardar: () -> Unit,
) {
    val bloqueado = operacion.guardando || operacion.completada
    Column(Modifier.fillMaxSize()) {
        Cabecera("Revisar cambios", volver)
        LazyColumn(
            Modifier.weight(1f).fillMaxWidth(),
            contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            item {
                Tarjeta(Modifier.fillMaxWidth()) {
                    Destacado(plan.nombre)
                    Etiqueta("Monto total · ${montoEnPantalla(plan.abonado + plan.saldo)}")
                    Etiqueta("Total abonado · ${montoEnPantalla(plan.abonado)}")
                    Etiqueta("Saldo pendiente · ${montoEnPantalla(plan.saldo)}")
                }
            }
            if (plan.cambiosPorMes.isNotEmpty()) {
                item {
                    Tarjeta(Modifier.fillMaxWidth()) {
                        Destacado("Cambios en gastos por mes")
                        plan.cambiosPorMes.forEach { (mes, diferencia) ->
                            val monto = when {
                                diferencia > 0 -> "+${montoEnPantalla(diferencia)}"
                                diferencia < 0 -> "−${montoEnPantalla(-diferencia)}"
                                else -> montoEnPantalla(0)
                            }
                            Etiqueta("${mesEnPantalla(mes.atDay(1))} · $monto")
                        }
                    }
                }
            }
            if (plan.cuotas.any { it.pagada && it.original?.pago?.movimientoId == null && it.original?.pago?.monto != it.monto }) {
                item { Etiqueta("Las cuotas registradas como pagadas sin movimiento solo ajustan el total abonado.") }
            }
            item { Destacado("Cronograma de cuotas") }
            items(plan.cuotas, key = { it.numero }) { cuota ->
                Tarjeta(Modifier.fillMaxWidth()) {
                    Destacado("Cuota ${cuota.numero} de ${plan.cuotas.size} · ${if (cuota.pagada) "Pagada" else "Pendiente"}")
                    Etiqueta("Vence el ${fechaEnPantalla(cuota.vencimiento)}")
                    val anterior = cuota.original?.pago?.monto
                    Etiqueta(if (anterior != null && anterior != cuota.monto) {
                        "${montoEnPantalla(anterior)} → ${montoEnPantalla(cuota.monto)}"
                    } else montoEnPantalla(cuota.monto))
                }
            }
        }
        operacion.error?.let { Etiqueta(it, RojoGasto, Modifier.padding(horizontal = 16.dp)) }
        BotonPrincipal(
            if (operacion.guardando) "Guardando…" else "Guardar cambios",
            modifier = Modifier.padding(16.dp), habilitado = !bloqueado, alPulsar = guardar,
        )
    }
}
