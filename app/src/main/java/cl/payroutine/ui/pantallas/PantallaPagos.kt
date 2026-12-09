package cl.payroutine.ui.pantallas

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.DialogProperties
import cl.payroutine.datos.local.dao.PagoConCategoria
import cl.payroutine.datos.local.entidad.PagoPendiente
import cl.payroutine.datos.repositorio.EliminacionPago
import cl.payroutine.ui.theme.*
import cl.payroutine.viewmodel.EstadoOperacionPago
import cl.payroutine.viewmodel.EstadoPagos
import cl.payroutine.viewmodel.FechaLocal
import cl.payroutine.viewmodel.ObligacionEnPagos
import cl.payroutine.viewmodel.PeriodoPagos
import cl.payroutine.viewmodel.diaDelRegistro
import cl.payroutine.viewmodel.diaVencimiento
import cl.payroutine.viewmodel.enPeriodo
import java.time.LocalDate
import java.time.YearMonth
import java.time.temporal.ChronoUnit

private enum class PestanaPagos(val etiqueta: String, val titulo: String) {
    Pendientes("Pendientes", "Pagos pendientes"),
    Pagados("Pagados", "Historial de pagos"),
    Todos("Otros", "Todos los pagos"),
}

private fun ObligacionEnPagos.tieneAccionesDeslizables(): Boolean =
    esDeuda || !principal.pago.pagado || principal.pago.movimientoId != null

@OptIn(ExperimentalFoundationApi::class)
@Composable
internal fun PantallaPagos(
    estado: EstadoPagos,
    fecha: FechaLocal,
    reintentar: () -> Unit,
    verCalendario: () -> Unit,
    verPago: (Int) -> Unit,
    verGasto: (Int) -> Unit = {},
    editarPago: (Int) -> Unit = {},
    editarGasto: (Int) -> Unit = {},
    operacion: EstadoOperacionPago = EstadoOperacionPago(),
    pagar: (List<Int>, LocalDate, String) -> Unit = { _, _, _ -> },
    deshacer: (Int, Int) -> Unit = { _, _ -> },
    eliminar: (Int, EliminacionPago) -> Unit = { _, _ -> },
    limpiarOperacion: () -> Unit = {},
    registrarGuia: (() -> Boolean)? = null,
) {
    val mesActual = YearMonth.from(fecha.hoy)
    var pestana by rememberSaveable { mutableStateOf(PestanaPagos.Pendientes) }
    var periodoElegido by rememberSaveable { mutableStateOf<PeriodoPagos?>(null) }
    val periodo = periodoElegido ?: PeriodoPagos.Mes(mesActual)
    var mostrarSelector by rememberSaveable { mutableStateOf(false) }
    var seleccionando by rememberSaveable { mutableStateOf(false) }
    var elegidos by rememberSaveable { mutableStateOf(intArrayOf()) }
    var porConfirmar by rememberSaveable { mutableStateOf(intArrayOf()) }
    var porEliminar by rememberSaveable { mutableStateOf<Int?>(null) }
    var movimientoPorDeshacer by rememberSaveable { mutableStateOf<Int?>(null) }
    val datos = remember(estado, periodo, fecha) { estado.enPeriodo(periodo, fecha) }
    val indiceGuia = if (pestana == PestanaPagos.Todos && registrarGuia != null && !estado.cargando && !estado.errorCarga) {
        datos.obligaciones.indexOfFirst { it.tieneAccionesDeslizables() }
    } else -1
    val guia = recordarGuiaTarjetaDeslizable(datos.obligaciones.getOrNull(indiceGuia)?.principal?.pago?.id, registrarGuia)
    val seleccion = datos.pendientes.filter { it.pago.id in elegidos }
    fun cancelarSeleccion() {
        seleccionando = false
        elegidos = intArrayOf()
    }
    fun cambiarPestana(nueva: PestanaPagos) {
        cancelarSeleccion()
        pestana = nueva
    }
    fun cambiarPeriodo(nuevo: PeriodoPagos) {
        cancelarSeleccion()
        periodoElegido = nuevo
        mostrarSelector = false
    }
    fun confirmar(vencimientos: IntArray) {
        limpiarOperacion()
        porConfirmar = vencimientos
    }
    fun cerrarOperacion() {
        porConfirmar = intArrayOf()
        porEliminar = null
        movimientoPorDeshacer = null
        limpiarOperacion()
    }
    BackHandler(enabled = seleccionando && porConfirmar.isEmpty()) { cancelarSeleccion() }
    LaunchedEffect(operacion.completada) {
        if (operacion.completada) {
            cancelarSeleccion()
            cerrarOperacion()
        }
    }
    val avanzar = PestanaPagos.entries.getOrNull(pestana.ordinal + 1)?.let { siguiente -> { cambiarPestana(siguiente) } }
    val regresar = PestanaPagos.entries.getOrNull(pestana.ordinal - 1)?.let { anterior -> { cambiarPestana(anterior) } }

    Column(Modifier.fillMaxSize().deslizarHorizontal(
        avanzar = avanzar.takeUnless { seleccionando },
        regresar = regresar.takeUnless { seleccionando },
        protegerBordes = true,
    )) {
        Cabecera(pestana.titulo, accion = "Calendario", alAccionar = verCalendario)
        Column(
            Modifier.padding(start = 16.dp, top = 12.dp, end = 16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            val mostrado = periodo
            val etiqueta = when (mostrado) {
                PeriodoPagos.Todos -> "Todos los períodos"
                PeriodoPagos.Futuros -> "Próximos vencimientos"
                is PeriodoPagos.Anio -> mostrado.valor.toString()
                is PeriodoPagos.Mes -> mesEnPantalla(mostrado.valor.atDay(1))
            }
            val navegarPeriodo: ((Int) -> Unit)? = when (mostrado) {
                is PeriodoPagos.Mes -> ({ paso -> cambiarPeriodo(PeriodoPagos.Mes(mostrado.valor.plusMonths(paso.toLong()))) })
                is PeriodoPagos.Anio -> ({ paso -> cambiarPeriodo(PeriodoPagos.Anio(mostrado.valor + paso)) })
                else -> null
            }
            SelectorMes(
                mes = etiqueta,
                anterior = navegarPeriodo?.let { { it(-1) } },
                siguiente = navegarPeriodo?.let { { it(1) } },
                paso = if (mostrado is PeriodoPagos.Anio) "Año" else "Mes",
                descripcion = "Elegir período de pagos",
                elegir = { mostrarSelector = true },
            )
            Segmentos(PestanaPagos.entries.map { it.etiqueta }, pestana.ordinal, pesos = listOf(2f, 2f, 1f)) {
                cambiarPestana(PestanaPagos.entries[it])
            }
        }
        key(pestana, periodo) {
            val lista = rememberLazyListState()
            LaunchedEffect(indiceGuia, guia?.id) {
                if (guia != null && lista.layoutInfo.visibleItemsInfo.none { it.key == guia.id }) {
                    lista.scrollToItem(indiceGuia)
                }
            }
            LazyColumn(
                state = lista,
                modifier = Modifier.fillMaxWidth().weight(1f),
                contentPadding = PaddingValues(start = 16.dp, top = 12.dp, end = 16.dp, bottom = 72.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                when {
                    estado.cargando -> item { Etiqueta("Cargando pagos…") }
                    estado.errorCarga -> item {
                        Etiqueta("No se pudieron cargar los pagos.")
                        BotonPrincipal("Reintentar", alPulsar = reintentar)
                    }
                    pestana == PestanaPagos.Pendientes -> {
                        item {
                            val hastaFinDeMes = periodo == PeriodoPagos.Todos
                            val filas = if (hastaFinDeMes) datos.pendientes.filter { it.diaVencimiento(fecha) <= mesActual.atEndOfMonth() }
                                else datos.pendientes
                            Tarjeta(Modifier.fillMaxWidth(), color = AzulNoche) {
                                Etiqueta(if (hastaFinDeMes) "Por pagar hasta fin de mes" else "Total pendiente", TextoSobreAzul)
                                Cifra(montoEnPantalla(filas.sumOf { it.pago.monto.toBigDecimal() }), TextoSobreAcento)
                            }
                        }
                        if (seleccionando || datos.pendientes.isNotEmpty()) {
                            stickyHeader(key = "seleccion-pagos") {
                                Row(
                                    Modifier.fillMaxWidth().background(Fondo).padding(vertical = 2.dp),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    if (seleccionando) {
                                        Pildora("Cancelar", rol = Role.Button, alPulsar = ::cancelarSeleccion)
                                        Pildora(
                                            "Revisar pagos (${seleccion.size})",
                                            activa = seleccion.isNotEmpty(), habilitada = seleccion.isNotEmpty(), rol = Role.Button,
                                        ) { confirmar(seleccion.map { it.pago.id }.toIntArray()) }
                                    } else {
                                        Pildora("Selección múltiple", rol = Role.Button) { seleccionando = true }
                                    }
                                }
                            }
                        }
                        if (datos.pendientes.isEmpty()) item { Etiqueta("No hay pagos pendientes en este período.") }
                        itemsPorMes(datos.pendientes, periodo, fechaDe = { it.diaVencimiento(fecha) }, id = { it.pago.id }) { fila ->
                            val id = fila.pago.id
                            TarjetaPendiente(
                                fila, fecha, seleccionando, id in elegidos,
                                marcar = { marcar ->
                                    elegidos = if (marcar) elegidos + id else elegidos.filterNot { it == id }.toIntArray()
                                },
                                verPago = { verPago(id) },
                                pagar = { confirmar(intArrayOf(id)) },
                            )
                        }
                    }
                    pestana == PestanaPagos.Pagados -> historialPagos(datos.pagados, periodo, verGasto)
                    else -> {
                        if (datos.obligaciones.isEmpty()) item { Etiqueta("No hay pagos en este período.") }
                        items(datos.obligaciones, key = { it.principal.pago.id }) { obligacion ->
                            val pago = obligacion.principal.pago
                            val gasto = pago.movimientoId?.takeUnless { obligacion.esDeuda }
                            val primeraAccion = when {
                                gasto != null -> AccionDeslizable(TipoAccionDeslizable.DeshacerPago) {
                                    limpiarOperacion()
                                    movimientoPorDeshacer = gasto
                                }
                                obligacion.tieneAccionesDeslizables() -> AccionDeslizable(TipoAccionDeslizable.Eliminar) {
                                    limpiarOperacion()
                                    porEliminar = pago.id
                                }
                                else -> null
                            }
                            val edicion = when {
                                gasto != null -> AccionDeslizable(TipoAccionDeslizable.Editar) { editarGasto(gasto) }
                                obligacion.tieneAccionesDeslizables() -> AccionDeslizable(TipoAccionDeslizable.Editar) { editarPago(pago.id) }
                                else -> null
                            }
                            TarjetaConAccionesDeslizables(listOfNotNull(primeraAccion, edicion), guia?.takeIf { it.id == pago.id }) {
                                TarjetaObligacion(obligacion, periodo, fecha) {
                                    if (gasto != null) verGasto(gasto) else verPago(pago.id)
                                }
                            }
                        }
                    }
                }
            }
        }
    }
    if (mostrarSelector) SelectorPeriodoPagos(periodo, mesActual, cerrar = { mostrarSelector = false }, elegir = ::cambiarPeriodo)
    if (porConfirmar.isNotEmpty()) {
        val vencimientos = estado.pagos.filter { it.pago.id in porConfirmar }
        DialogoConfirmarPagos(vencimientos, fecha, operacion, ::cerrarOperacion, pagar, cantidadEsperada = porConfirmar.size)
    }
    estado.obligaciones.firstOrNull { it.principal.pago.id == porEliminar }?.let { obligacion ->
        DialogoEliminarPago(obligacion.nombre, obligacion.esDeuda, obligacion.realizadas > 0, operacion, ::cerrarOperacion) {
            eliminar(obligacion.principal.pago.id, it)
        }
    }
    estado.pagos.firstOrNull { movimientoPorDeshacer != null && it.pago.movimientoId == movimientoPorDeshacer }?.let { fila ->
        val movimientoId = requireNotNull(movimientoPorDeshacer)
        DialogoDeshacerPago(fila, operacion, ::cerrarOperacion) { deshacer(fila.pago.id, movimientoId) }
    }
}

@Composable
private fun TarjetaPendiente(
    fila: PagoConCategoria,
    fecha: FechaLocal,
    seleccionando: Boolean,
    marcado: Boolean,
    marcar: (Boolean) -> Unit,
    verPago: () -> Unit,
    pagar: () -> Unit,
) {
    val vencimiento = fila.diaVencimiento(fecha)
    val modificador = Modifier.fillMaxWidth()
    val conSeleccion = if (seleccionando) modificador.toggleable(marcado, role = Role.Checkbox, onValueChange = marcar) else modificador
    Tarjeta(
        conSeleccion, color = if (seleccionando && marcado) FondoMarca else Superficie,
        relleno = 13, espacio = 10, alPulsar = verPago.takeUnless { seleccionando },
    ) {
        FilaDato(
            fila.pago.descripcion, "Vence el ${fechaEnPantalla(vencimiento)}", montoEnPantalla(fila.pago.monto),
            "calendar", AzulNoche, FondoSelector,
        )
        if (fila.nombreCategoria == null) Etiqueta("Sin categoría")
        Row(
            Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(Modifier.weight(1f)) { EstadoVencimiento(vencimiento, fecha.hoy) }
            if (seleccionando) {
                IndicadorSeleccion(marcado)
            } else {
                OutlinedButton(
                    onClick = pagar,
                    shape = RoundedCornerShape(10.dp), border = BorderStroke(1.dp, VerdeMarca),
                    colors = ButtonDefaults.outlinedButtonColors(contentColor = VerdeMarca),
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                ) { Text("Marcar pagado") }
            }
        }
    }
}

@Composable
private fun IndicadorSeleccion(marcado: Boolean) {
    Box(
        Modifier.size(24.dp)
            .background(if (marcado) VerdeMarca else Color.Transparent, CircleShape)
            .border(1.5.dp, if (marcado) VerdeMarca else TextoSecundario, CircleShape),
        contentAlignment = Alignment.Center,
    ) {
        if (marcado) Icono("check", TextoSobreAcento, Modifier.size(14.dp))
    }
}

@Composable
private fun TarjetaObligacion(obligacion: ObligacionEnPagos, periodo: PeriodoPagos, fecha: FechaLocal, abrir: () -> Unit) {
    val principal = obligacion.principal
    val pendiente = obligacion.pendiente
    val detalle = when {
        obligacion.esDeuda -> "${obligacion.realizadas} de ${obligacion.vencimientos.size} cuotas pagadas"
        pendiente != null -> "Vence el ${fechaEnPantalla(pendiente.diaVencimiento(fecha))}"
        principal.fechaPago != null -> "Pagado el ${fechaEnPantalla(principal.fechaPago.toInstant().atZone(fecha.zona).toLocalDate())}"
        else -> "Registrado como pagado"
    }
    Tarjeta(Modifier.fillMaxWidth(), alPulsar = abrir, relleno = 13, espacio = 8) {
        FilaDato(
            obligacion.nombre, detalle, montoEnPantalla(obligacion.montoTotal),
            if (pendiente == null) "check" else "calendar",
            if (pendiente == null) VerdeIngreso else AzulNoche,
            if (pendiente == null) FondoIngreso else FondoSelector,
        )
        if (obligacion.esDeuda && pendiente != null) {
            Etiqueta("Próxima cuota el ${fechaEnPantalla(pendiente.diaVencimiento(fecha))}")
        }
        if (periodo is PeriodoPagos.Anio) {
            val meses = obligacion.vencimientos.map { it.diaDelRegistro(fecha.zona) }
                .filter { it.year == periodo.valor }.map { it.month }.distinct().sorted()
            Etiqueta(meses.joinToString(" · ", transform = ::nombreMesEnPantalla))
        }
    }
}

internal fun <T> LazyListScope.itemsPorMes(
    filas: List<T>,
    periodo: PeriodoPagos,
    fechaDe: (T) -> LocalDate,
    id: (T) -> Int,
    dibujar: @Composable (T) -> Unit,
) {
    itemsIndexed(filas, key = { _, fila -> id(fila) }) { indice, fila ->
        val dia = fechaDe(fila)
        val nuevoMes = indice == 0 || YearMonth.from(fechaDe(filas[indice - 1])) != YearMonth.from(dia)
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            if (periodo !is PeriodoPagos.Mes && nuevoMes) {
                Destacado(mesEnPantalla(dia), TextoSecundario, Modifier.padding(start = 2.dp).semantics { heading() })
            }
            dibujar(fila)
        }
    }
}

@Composable
internal fun PantallaDetallePago(
    estado: EstadoPagos,
    id: Int,
    fecha: FechaLocal,
    reintentar: () -> Unit,
    operacion: EstadoOperacionPago,
    pagar: (List<Int>, LocalDate, String) -> Unit,
    deshacer: (Int, Int) -> Unit,
    limpiarOperacion: () -> Unit,
    editar: (Int) -> Unit,
    eliminar: (Int, EliminacionPago) -> Unit,
    pagarCuotasEnOrden: (Int, List<Int>, LocalDate, String) -> Unit = { _, _, _, _ -> },
    deshacerCuotas: (Int, List<Pair<Int, Int>>) -> Unit = { _, _ -> },
    verGasto: (Int) -> Unit = {},
    verCuotaHistorica: (Int) -> Unit = {},
    volver: () -> Unit,
) {
    val directa = estado.pagos.firstOrNull { it.pago.id == id && !it.obligacionEliminada }
    var obligacionVisitada by rememberSaveable(id) { mutableStateOf<Int?>(null) }
    LaunchedEffect(directa) {
        if (directa?.pago?.esCuota == true) obligacionVisitada = directa.pago.obligacionId
    }
    val cuotas = estado.cuotasPorObligacion[directa?.pago?.obligacionId ?: obligacionVisitada].orEmpty()
    val fila = directa ?: cuotas.firstOrNull()
    val esDeuda = cuotas.isNotEmpty()
    val idEdicion = if (esDeuda) cuotas.minBy { it.pago.cuotaActual ?: 0 }.pago.id else fila?.pago?.id
    var porPagar by rememberSaveable { mutableStateOf(intArrayOf()) }
    var porDeshacer by rememberSaveable { mutableStateOf(arrayListOf<Pair<Int, Int>>()) }
    var movimientoConfirmado by rememberSaveable { mutableStateOf<Int?>(null) }
    var pagoEnOrden by rememberSaveable { mutableStateOf(false) }
    var confirmarEliminacion by rememberSaveable { mutableStateOf(false) }
    BackHandler(enabled = operacion.guardando) {}
    fun confirmarPago(ids: List<Int>, enOrden: Boolean) {
        limpiarOperacion()
        pagoEnOrden = enOrden
        porPagar = ids.toIntArray()
    }
    fun cerrarOperacion() {
        porPagar = intArrayOf()
        porDeshacer = arrayListOf()
        movimientoConfirmado = null
        limpiarOperacion()
    }
    LaunchedEffect(operacion.completada) {
        if (operacion.completada) {
            if (confirmarEliminacion) volver() else cerrarOperacion()
        }
    }
    val editarActual = { idEdicion?.let(editar); Unit }
    val solicitarEliminacion = {
        limpiarOperacion()
        confirmarEliminacion = true
    }
    if (confirmarEliminacion && fila != null && idEdicion != null) {
        DialogoEliminarPago(
            nombre = fila.nombreObligacion ?: fila.pago.descripcion,
            esDeuda = esDeuda,
            tienePagadas = cuotas.any { it.pago.pagado },
            operacion = operacion,
            cerrar = { confirmarEliminacion = false; limpiarOperacion() },
            confirmar = { eliminar(idEdicion, it) },
        )
    }
    if (porPagar.isNotEmpty()) {
        val porId = estado.pagos.associateBy { it.pago.id }
        val vencimientos = porPagar.map { porId[it] }.filterNotNull()
        DialogoConfirmarPagos(vencimientos, fecha, operacion, ::cerrarOperacion, cantidadEsperada = porPagar.size,
            pagar = { ids, dia, nota ->
                if (pagoEnOrden) pagarCuotasEnOrden(requireNotNull(fila?.pago?.obligacionId), ids, dia, nota)
                else pagar(ids, dia, nota)
            },
        )
    }
    if (porDeshacer.isNotEmpty()) {
        val porId = porDeshacer.toMap()
        val seleccionadas = cuotas.filter { it.pago.movimientoId != null && it.pago.movimientoId == porId[it.pago.id] }
        DialogoDeshacerCuotas(seleccionadas, porDeshacer.size, operacion, ::cerrarOperacion) {
            deshacerCuotas(requireNotNull(fila?.pago?.obligacionId), porDeshacer)
        }
    }
    if (fila != null) {
        movimientoConfirmado?.let { movimientoId ->
            DialogoDeshacerPago(fila, operacion, ::cerrarOperacion) {
                deshacer(fila.pago.id, movimientoId)
            }
        }
    }

    if (fila != null && esDeuda) {
        DetalleDeuda(
            fila, cuotas.sortedBy { it.pago.cuotaActual }, fecha,
            pagar = ::confirmarPago,
            verPagada = { cuota -> cuota.pago.movimientoId?.let(verGasto) ?: verCuotaHistorica(cuota.pago.id) },
            deshacer = { seleccion ->
                limpiarOperacion()
                porDeshacer = ArrayList(seleccion.map { it.pago.id to requireNotNull(it.pago.movimientoId) })
            },
            editar = editarActual, eliminar = solicitarEliminacion, volver = volver,
        )
        return
    }
    Column(Modifier.fillMaxSize()) {
        Cabecera("Detalle del pago", volver)
        Cuerpo(Modifier.weight(1f), espacio = 14) {
            when {
                estado.cargando -> Etiqueta("Cargando pago…")
                estado.errorCarga -> {
                    Etiqueta("No se pudo cargar el pago.")
                    BotonPrincipal("Reintentar", alPulsar = reintentar)
                }
                fila == null -> Etiqueta("El pago ya no está disponible.")
                else -> {
                    val pago = fila.pago
                    val vencimiento = fila.diaVencimiento(fecha)
                    Tarjeta(Modifier.fillMaxWidth(), AzulNoche) {
                        Etiqueta(if (pago.esCuota) pago.etiquetaCuota() else "Pago único", TextoSobreAzul)
                        Destacado(pago.descripcion, TextoSobreAcento)
                        Cifra(montoEnPantalla(pago.monto), TextoSobreAcento)
                    }
                    Tarjeta(Modifier.fillMaxWidth()) {
                        Etiqueta("Fecha de vencimiento")
                        Destacado(fechaEnPantalla(vencimiento))
                        EstadoVencimiento(vencimiento, fecha.hoy, pago.pagado)
                        Etiqueta("Categoría de gasto")
                        Destacado(fila.nombreCategoria ?: "Sin categoría")
                    }
                    AccionVencimiento(fila) {
                        val movimientoId = pago.movimientoId
                        if (movimientoId != null) {
                            limpiarOperacion()
                            movimientoConfirmado = movimientoId
                        } else confirmarPago(listOf(pago.id), false)
                    }
                    pago.movimientoId?.let { movimientoId ->
                        OutlinedButton(onClick = { verGasto(movimientoId) }, modifier = Modifier.fillMaxWidth()) {
                            Text("Ver pago realizado")
                        }
                    }
                    if (!pago.pagado) {
                        AccionesEditarYEliminar("pago", editarActual, solicitarEliminacion)
                    }
                }
            }
        }
    }
}

@Composable
private fun DetalleDeuda(
    fila: PagoConCategoria,
    cuotas: List<PagoConCategoria>,
    fecha: FechaLocal,
    pagar: (List<Int>, Boolean) -> Unit,
    verPagada: (PagoConCategoria) -> Unit,
    deshacer: (List<PagoConCategoria>) -> Unit,
    editar: () -> Unit,
    eliminar: () -> Unit,
    volver: () -> Unit,
) {
    val (pagadas, pendientes) = cuotas.partition { it.pago.pagado }
    val abonado = pagadas.sumOf { it.pago.monto.toBigDecimal() }
    val saldo = pendientes.sumOf { it.pago.monto.toBigDecimal() }
    var cuotaElegida by rememberSaveable { mutableStateOf<Int?>(null) }
    var selector by rememberSaveable { mutableStateOf<SelectorCuotas?>(null) }
    var mostrarPagadas by rememberSaveable { mutableStateOf(false) }
    var seleccionarPagadas by rememberSaveable { mutableStateOf(false) }
    var pagadasElegidas by rememberSaveable { mutableStateOf(intArrayOf()) }
    val seleccionadas = pagadas.filter { it.pago.movimientoId != null && it.pago.id in pagadasElegidas }
    val pendiente = pendientes.firstOrNull { it.pago.id == cuotaElegida } ?: pendientes.firstOrNull()

    fun limpiarSeleccion() {
        seleccionarPagadas = false
        pagadasElegidas = intArrayOf()
    }
    Column(Modifier.fillMaxSize()) {
        Cabecera("Detalle de la deuda", volver)
        LazyColumn(
            modifier = Modifier.fillMaxWidth().weight(1f),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            item {
                Tarjeta(Modifier.fillMaxWidth(), AzulNoche) {
                    Destacado(fila.nombreObligacion ?: fila.pago.descripcion, TextoSobreAcento)
                    Cifra(montoEnPantalla(abonado + saldo), TextoSobreAcento)
                    Etiqueta("${pagadas.size} de ${cuotas.size} cuotas pagadas", TextoSobreAzul)
                    Progreso(pagadas.size * 100 / cuotas.size, VerdeMarca)
                    Etiqueta(fila.nombreCategoria ?: "Sin categoría", TextoSobreAzul)
                }
            }
            item {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Tarjeta(Modifier.weight(1f)) {
                        Etiqueta("Total abonado")
                        Cifra(montoEnPantalla(abonado), VerdeIngreso, 18)
                    }
                    Tarjeta(Modifier.weight(1f)) {
                        Etiqueta("Saldo de la deuda")
                        Cifra(montoEnPantalla(saldo), tamano = 18)
                    }
                }
            }
            item { AccionesEditarYEliminar("deuda", editar, eliminar) }
            item {
                Tarjeta(Modifier.fillMaxWidth()) {
                    Destacado("Cuotas pendientes")
                    if (pendiente == null) {
                        Etiqueta("Deuda saldada")
                    } else {
                        Etiqueta("${pendientes.size} de ${cuotas.size} pendientes")
                        val vencimiento = pendiente.diaVencimiento(fecha)
                        FilaDato(
                            pendiente.pago.etiquetaCuota(), "Vence el ${fechaEnPantalla(vencimiento)}",
                            montoEnPantalla(pendiente.pago.monto), "calendar", AzulNoche, FondoSelector,
                        )
                        EstadoVencimiento(vencimiento, fecha.hoy)
                        if (pendientes.size > 1) {
                            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                TextButton(onClick = { selector = SelectorCuotas.Elegir }) { Text("Elegir cuota") }
                                TextButton(onClick = { selector = SelectorCuotas.PagarEnOrden }) { Text("Mostrar todas") }
                            }
                        }
                        BotonPrincipal("Pagar cuota") { pagar(listOf(pendiente.pago.id), false) }
                    }
                }
            }
            item {
                Tarjeta(
                    Modifier.fillMaxWidth(),
                    alPulsar = {
                        mostrarPagadas = !mostrarPagadas
                        if (!mostrarPagadas) limpiarSeleccion()
                    },
                ) {
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Destacado("Cuotas pagadas")
                        Etiqueta("${pagadas.size} de ${cuotas.size}")
                    }
                    Etiqueta(if (mostrarPagadas) "Ocultar cuotas pagadas" else "Mostrar cuotas pagadas")
                }
            }
            if (mostrarPagadas) {
                if (pagadas.isEmpty()) item { Etiqueta("Todavía no hay cuotas pagadas.") }
                if (pagadas.any { it.pago.movimientoId != null }) item {
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        if (seleccionarPagadas) {
                            Pildora("Cancelar selección", rol = Role.Button, alPulsar = ::limpiarSeleccion)
                            Pildora("Deshacer pagos", habilitada = seleccionadas.isNotEmpty(), rol = Role.Button) {
                                deshacer(seleccionadas)
                            }
                        } else {
                            Pildora("Seleccionar pagos", rol = Role.Button) { seleccionarPagadas = true }
                        }
                    }
                }
                items(pagadas, key = { it.pago.id }) { cuota ->
                    val id = cuota.pago.id
                    val elegible = cuota.pago.movimientoId != null
                    TarjetaCuotaPagada(
                        cuota, fecha, seleccionarPagadas, id in pagadasElegidas,
                        abrir = { verPagada(cuota) },
                        marcar = { marcada ->
                            if (elegible) pagadasElegidas = if (marcada) pagadasElegidas + id
                                else pagadasElegidas.filterNot { it == id }.toIntArray()
                        },
                    )
                }
            }
        }
    }
    selector?.let { modo ->
        DialogoSeleccionCuotas(pendientes, fecha, modo, cerrar = { selector = null }) { ids ->
            selector = null
            if (modo == SelectorCuotas.Elegir) cuotaElegida = ids.single() else pagar(ids, true)
        }
    }
}

@Composable
private fun AccionesEditarYEliminar(tipo: String, editar: () -> Unit, eliminar: () -> Unit) {
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        OutlinedButton(onClick = editar, modifier = Modifier.weight(1f)) { Text("Editar $tipo") }
        TextButton(
            onClick = eliminar, modifier = Modifier.weight(1f),
            colors = ButtonDefaults.textButtonColors(contentColor = RojoGasto),
        ) { Text("Eliminar $tipo") }
    }
}

@Composable
private fun DialogoEliminarPago(
    nombre: String,
    esDeuda: Boolean,
    tienePagadas: Boolean,
    operacion: EstadoOperacionPago,
    cerrar: () -> Unit,
    confirmar: (EliminacionPago) -> Unit,
) {
    var decision by rememberSaveable(tienePagadas) {
        mutableStateOf(if (tienePagadas) EliminacionPago.ConservarPagos else EliminacionPago.SinPagos)
    }
    val bloqueado = operacion.guardando || operacion.completada
    AlertDialog(
        onDismissRequest = { if (!bloqueado) cerrar() },
        title = { Text(if (esDeuda) "¿Eliminar deuda?" else "¿Eliminar pago?") },
        text = {
            Column(Modifier.selectableGroup(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(if (esDeuda) "Se eliminará «$nombre» junto con sus cuotas pendientes y recordatorios."
                    else "Se eliminará «$nombre» junto con su recordatorio.")
                if (tienePagadas) {
                    val opciones = listOf(
                        EliminacionPago.ConservarPagos to "Conservar los pagos realizados",
                        EliminacionPago.DeshacerPagos to "Deshacer los pagos y eliminar sus gastos del historial",
                    )
                    opciones.forEach { (opcion, etiqueta) ->
                        Row(
                            Modifier.fillMaxWidth().selectable(
                                selected = decision == opcion, enabled = !bloqueado, role = Role.RadioButton,
                                onClick = { decision = opcion },
                            ).padding(vertical = 8.dp),
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            RadioButton(selected = decision == opcion, onClick = null, enabled = !bloqueado)
                            Text(etiqueta)
                        }
                    }
                }
                operacion.error?.let { Text(it, color = RojoGasto) }
            }
        },
        confirmButton = {
            TextButton(
                onClick = { confirmar(decision) }, enabled = !bloqueado,
                colors = ButtonDefaults.textButtonColors(contentColor = RojoGasto),
            ) { Text(if (operacion.guardando) "Eliminando…" else "Eliminar") }
        },
        dismissButton = { TextButton(onClick = cerrar, enabled = !bloqueado) { Text("Cancelar") } },
        properties = DialogProperties(dismissOnBackPress = !bloqueado, dismissOnClickOutside = !bloqueado),
    )
}

@Composable
private fun AccionVencimiento(fila: PagoConCategoria, operar: () -> Unit) {
    when {
        fila.pago.movimientoId != null -> TextButton(onClick = operar) { Text("Deshacer pago", color = RojoGasto) }
        fila.pago.pagado -> Unit
        else -> BotonPrincipal(if (fila.pago.esCuota) "Pagar cuota" else "Pagar", alPulsar = operar)
    }
}

internal fun PagoConCategoria.diaVencimiento(fecha: FechaLocal): LocalDate =
    diaVencimiento(fecha.zona)

internal fun PagoPendiente.etiquetaCuota(): String =
    if (cuotaActual != null && totalCuotas != null) "Cuota $cuotaActual de $totalCuotas" else "Cuota"

@Composable
private fun EstadoVencimiento(vencimiento: LocalDate, hoy: LocalDate, pagado: Boolean = false) {
    val dias = ChronoUnit.DAYS.between(hoy, vencimiento)
    val (texto, color, fondo) = when {
        pagado -> Triple("Pagada", VerdeIngreso, FondoIngreso)
        dias < 0 -> Triple("Vencido", RojoGasto, FondoGasto)
        dias == 0L -> Triple("Vence hoy", NaranjaAlerta, FondoAlerta)
        dias == 1L -> Triple("Vence mañana", NaranjaAlerta, FondoAlerta)
        dias <= 4 -> Triple("Vence en $dias días", NaranjaAlerta, FondoAlerta)
        dias <= 7 -> Triple("Vence en $dias días", AzulNoche, FondoSelector)
        dias <= 14 -> Triple("Vence en 2 semanas", AzulNoche, FondoSelector)
        else -> Triple("Pendiente", AzulNoche, FondoSelector)
    }
    Surface(color = fondo, shape = RoundedCornerShape(12.dp)) {
        Etiqueta(texto, color, Modifier.padding(horizontal = 10.dp, vertical = 3.dp))
    }
}
