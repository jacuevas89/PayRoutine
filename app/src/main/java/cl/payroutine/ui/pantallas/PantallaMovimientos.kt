package cl.payroutine.ui.pantallas

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import cl.payroutine.datos.local.dao.MovimientoConCategoria
import cl.payroutine.datos.local.entidad.Categoria
import cl.payroutine.datos.local.entidad.TipoMovimiento
import cl.payroutine.datos.repositorio.aniosCronograma
import cl.payroutine.ui.theme.*
import cl.payroutine.viewmodel.DatosInicio
import cl.payroutine.viewmodel.EstadoCategorias
import cl.payroutine.viewmodel.EstadoFiltrosMovimientos
import cl.payroutine.viewmodel.FiltroMovimientos
import cl.payroutine.viewmodel.PeriodoMovimientos
import java.time.Instant
import java.time.LocalDate
import java.time.YearMonth
import java.time.ZoneId
import java.time.ZoneOffset

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun PantallaMovimientos(
    datos: DatosInicio?,
    estadoCategorias: EstadoCategorias,
    filtros: EstadoFiltrosMovimientos,
    cambiarFiltros: (EstadoFiltrosMovimientos) -> Unit,
    editarMovimiento: ((Int) -> Unit)? = null,
    eliminarMovimiento: ((Int) -> Unit)? = null,
    guia: GuiaTarjetaDeslizable? = null,
    verMovimiento: (Int) -> Unit,
) {
    var mostrarCalendario by rememberSaveable { mutableStateOf(false) }
    var mostrarMes by rememberSaveable { mutableStateOf(false) }
    val tipo = filtros.tipo
    val categoriaId = filtros.categoriaId
    val mesActual = YearMonth.from(datos?.fecha?.hoy ?: LocalDate.now())
    val rango = filtros.periodo.rango(mesActual)
    val rangoVisible = rangoEnPantalla(rango.desde, rango.hasta)
    val primerMes = YearMonth.from(rango.desde)
    val ultimoMes = YearMonth.from(rango.hasta)
    val rangoPersonalizado = filtros.periodo is PeriodoMovimientos.Rango
    val categorias = remember(estadoCategorias.categorias, tipo) {
        estadoCategorias.categorias.map { it.categoria }.filter { tipo == null || it.tipo == tipo }
    }
    val categoria = categorias.find { it.id == categoriaId }
    val categoriaAplicada = if (estadoCategorias.cargando || estadoCategorias.errorCarga) categoriaId else categoria?.id
    val filtro = FiltroMovimientos(tipo, categoriaAplicada, rango.desde, rango.hasta)
    val filas = remember(datos?.movimientos, datos?.fecha?.zona, filtro) {
        datos?.let { filtro.aplicar(it.movimientos, it.fecha.zona) }
            .orEmpty().sortedWith(compareByDescending<MovimientoConCategoria> { it.movimiento.fecha.time }
                .thenByDescending { it.movimiento.id })
    }
    val estadoPagina = key(tipo?.name, categoriaAplicada, rango.desde, rango.hasta) {
        rememberSaveable { mutableIntStateOf(0) }
    }
    var pagina by estadoPagina
    val ultimaPagina = ((filas.size - 1).coerceAtLeast(0)) / MOVIMIENTOS_POR_PAGINA
    val paginaVisible = pagina.coerceAtMost(ultimaPagina)
    val grupos = remember(filas, paginaVisible, datos?.fecha?.zona) {
        filas.drop(paginaVisible * MOVIMIENTOS_POR_PAGINA).take(MOVIMIENTOS_POR_PAGINA).groupBy {
            YearMonth.from(it.movimiento.fecha.toInstant().atZone(requireNotNull(datos).fecha.zona))
        }
    }
    val lista = rememberLazyListState()
    LaunchedEffect(categoriaId, categoriaAplicada) {
        if (categoriaId != categoriaAplicada) cambiarFiltros(filtros.copy(categoriaId = categoriaAplicada))
    }
    LaunchedEffect(ultimaPagina, datos != null) { if (datos != null && pagina != paginaVisible) pagina = paginaVisible }
    LaunchedEffect(filtro, paginaVisible) { lista.scrollToItem(0) }
    val movimientoGuia = guia?.let { objetivo -> datos?.movimientos?.firstOrNull { it.movimiento.id == objetivo.id } }
    LaunchedEffect(movimientoGuia, filtros, filas, paginaVisible) {
        val destino = movimientoGuia ?: return@LaunchedEffect
        val mes = YearMonth.from(destino.movimiento.fecha.toInstant().atZone(requireNotNull(datos).fecha.zona))
        val indice = filas.indexOfFirst { it.movimiento.id == destino.movimiento.id }
        if (indice < 0) {
            val periodo = if (mes == mesActual) PeriodoMovimientos.Actual else PeriodoMovimientos.Mes(mes)
            cambiarFiltros(EstadoFiltrosMovimientos(periodo = periodo))
        } else if (paginaVisible != indice / MOVIMIENTOS_POR_PAGINA) {
            pagina = indice / MOVIMIENTOS_POR_PAGINA
        } else if (lista.layoutInfo.visibleItemsInfo.none { it.key == destino.movimiento.id }) {
            val encabezados = if (primerMes != ultimoMes) grupos.keys.indexOf(mes) + 1 else 0
            lista.scrollToItem(1 + indice % MOVIMIENTOS_POR_PAGINA + encabezados)
        }
    }

    fun seleccionarTipo(nuevoTipo: TipoMovimiento?) {
        val id = categoriaId.takeIf { nuevoTipo == null || categoria?.tipo == nuevoTipo }
        cambiarFiltros(filtros.copy(tipo = nuevoTipo, categoriaId = id))
    }

    fun elegirMes(mes: YearMonth) {
        val periodo = if (mes == mesActual) PeriodoMovimientos.Actual else PeriodoMovimientos.Mes(mes)
        cambiarFiltros(filtros.copy(periodo = periodo))
    }

    Column {
        Cabecera("Movimientos")
        LazyColumn(
            state = lista,
            modifier = Modifier.fillMaxWidth(),
            contentPadding = PaddingValues(start = 16.dp, top = 16.dp, end = 16.dp, bottom = 72.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            item {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    SelectorMes(
                        mes = if (rangoPersonalizado) rangoVisible else mesEnPantalla(rango.desde),
                        anterior = { elegirMes(primerMes.minusMonths(1)) },
                        siguiente = { elegirMes(ultimoMes.plusMonths(1)) },
                        elegir = { mostrarMes = true },
                    )
                    FlowRow(Modifier.selectableGroup(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Pildora("Todos", activa = tipo == null) { seleccionarTipo(null) }
                        Pildora("Ingresos", activa = tipo == TipoMovimiento.Ingreso) { seleccionarTipo(TipoMovimiento.Ingreso) }
                        Pildora("Gastos", activa = tipo == TipoMovimiento.Gasto) { seleccionarTipo(TipoMovimiento.Gasto) }
                    }
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        FiltroCategoriaMovimientos(categorias, categoria, categoriaId != null, Modifier.weight(0.4f)) { id ->
                            cambiarFiltros(filtros.copy(categoriaId = id))
                        }
                        Pildora(
                            texto = rangoVisible,
                            activa = rangoPersonalizado,
                            modifier = Modifier.weight(0.6f).semantics { contentDescription = "Rango de fechas" },
                            rol = Role.Button,
                        ) { mostrarCalendario = true }
                    }
                    if (filtros != EstadoFiltrosMovimientos()) {
                        TextButton(onClick = { cambiarFiltros(EstadoFiltrosMovimientos()) }) { Text("Limpiar filtros") }
                    }
                }
            }
            when {
                datos == null -> item { Etiqueta("Cargando movimientos…") }
                datos.movimientos.isEmpty() -> item { Etiqueta("Todavía no tienes movimientos registrados.") }
                filas.isEmpty() -> item { Etiqueta("No hay movimientos que coincidan con los filtros.") }
                else -> grupos.forEach { (mes, movimientos) ->
                    if (primerMes != ultimoMes) {
                        item(key = mes.toString()) { Destacado(mesEnPantalla(mes.atDay(1))) }
                    }
                    items(movimientos, key = { it.movimiento.id }) { fila ->
                        TarjetaMovimiento(
                            fila, datos.fecha.zona, editarMovimiento, eliminarMovimiento,
                            guia = guia?.takeIf { it.id == fila.movimiento.id },
                        ) {
                            verMovimiento(fila.movimiento.id)
                        }
                    }
                }
            }
            if (ultimaPagina > 0) item {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically) {
                    TextButton(onClick = { pagina = paginaVisible - 1 }, enabled = paginaVisible > 0) { Text("Anterior") }
                    Etiqueta("Página ${paginaVisible + 1} de ${ultimaPagina + 1}")
                    TextButton(onClick = { pagina = paginaVisible + 1 }, enabled = paginaVisible < ultimaPagina) { Text("Siguiente") }
                }
            }
        }
    }

    if (mostrarMes) {
        SelectorPeriodo(primerMes, cerrar = { mostrarMes = false }) {
            elegirMes(it)
            mostrarMes = false
        }
    }
    if (mostrarCalendario) {
        SelectorRangoMovimientos(
            rango = rango,
            cerrar = { mostrarCalendario = false },
            volverAlMesActual = if (filtros.periodo == PeriodoMovimientos.Actual) null else ({
                elegirMes(mesActual)
                mostrarCalendario = false
            }),
        ) {
            cambiarFiltros(filtros.copy(periodo = it))
            mostrarCalendario = false
        }
    }
}

private const val MOVIMIENTOS_POR_PAGINA = 20

@Composable
private fun FiltroCategoriaMovimientos(
    categorias: List<Categoria>,
    categoria: Categoria?,
    activa: Boolean,
    modifier: Modifier,
    elegir: (Int?) -> Unit,
) {
    var abierto by remember { mutableStateOf(false) }
    val grupos = remember(categorias) { categorias.groupBy { it.tipo }.toSortedMap() }
    Box(modifier) {
        Pildora(
            texto = categoria?.nombre ?: "Categoría",
            activa = activa,
            modifier = Modifier.fillMaxWidth(),
            unaLinea = true,
            rol = Role.Button,
            habilitada = categorias.isNotEmpty() || activa,
        ) { abierto = true }
        DropdownMenu(
            expanded = abierto,
            onDismissRequest = { abierto = false },
            modifier = Modifier.heightIn(max = 320.dp),
        ) {
            fun seleccionar(id: Int?) {
                abierto = false
                elegir(id)
            }

            DropdownMenuItem(text = { Text("Todas las categorías") }, onClick = { seleccionar(null) })
            for ((tipo, opciones) in grupos) {
                if (grupos.size > 1) {
                    Etiqueta(
                        if (tipo == TipoMovimiento.Gasto) "Categorías de gasto" else "Categorías de ingreso",
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 4.dp),
                    )
                }
                opciones.forEach { opcion ->
                    DropdownMenuItem(text = { Text(opcion.nombre) }, onClick = { seleccionar(opcion.id) })
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun SelectorRangoMovimientos(
    rango: PeriodoMovimientos.Rango,
    cerrar: () -> Unit,
    volverAlMesActual: (() -> Unit)?,
    aplicar: (PeriodoMovimientos.Rango) -> Unit,
) {
    val calendario = rememberDateRangePickerState(
        initialSelectedStartDateMillis = rango.desde.milisegundosDelCalendario(),
        initialSelectedEndDateMillis = rango.hasta.milisegundosDelCalendario(),
        yearRange = minOf(rango.desde.year, aniosCronograma.first)..maxOf(rango.hasta.year, aniosCronograma.last),
    )
    Dialog(onDismissRequest = cerrar, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Surface(Modifier.fillMaxSize()) {
            Column(Modifier.fillMaxSize().safeDrawingPadding().imePadding()) {
                Cabecera(titulo = "Rango de fechas", volver = cerrar)
                DateRangePicker(state = calendario, modifier = Modifier.weight(1f), title = null)
                HorizontalDivider()
                Row(
                    Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.End,
                ) {
                    if (volverAlMesActual != null) TextButton(onClick = volverAlMesActual) { Text("Mes actual") }
                    TextButton(
                        enabled = calendario.selectedStartDateMillis != null && calendario.selectedEndDateMillis != null,
                        onClick = {
                            val desde = calendario.selectedStartDateMillis ?: return@TextButton
                            val hasta = calendario.selectedEndDateMillis ?: return@TextButton
                            aplicar(PeriodoMovimientos.Rango(diaDelCalendario(desde), diaDelCalendario(hasta)))
                        },
                    ) { Text("Aplicar rango") }
                }
            }
        }
    }
}

private fun diaDelCalendario(utcMillis: Long): LocalDate =
    Instant.ofEpochMilli(utcMillis).atZone(ZoneOffset.UTC).toLocalDate()

private fun LocalDate.milisegundosDelCalendario(): Long =
    atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli()

@Composable
internal fun TarjetaMovimiento(
    fila: MovimientoConCategoria,
    zona: ZoneId,
    editar: ((Int) -> Unit)? = null,
    eliminar: ((Int) -> Unit)? = null,
    guia: GuiaTarjetaDeslizable? = null,
    alPulsar: () -> Unit,
) {
    val ingreso = fila.esIngreso()
    val color = if (ingreso) VerdeIngreso else RojoGasto
    val fondo = if (ingreso) FondoIngreso else FondoGasto
    val id = fila.movimiento.id
    val tipoEliminacion = if (fila.pagoId == null) TipoAccionDeslizable.Eliminar else TipoAccionDeslizable.DeshacerPago
    val acciones = listOfNotNull(
        eliminar?.takeUnless { fila.pagoEliminado }?.let { AccionDeslizable(tipoEliminacion) { it(id) } },
        editar?.let { AccionDeslizable(TipoAccionDeslizable.Editar) { it(id) } },
    )
    TarjetaConAccionesDeslizables(acciones, guia) {
        FilaTarjeta(fila.titulo(), "${fila.categoria} · ${fila.fechaEnPantalla(zona)}", fila.montoConSigno(),
            if (ingreso) "down" else "up", color, fondo, color, alPulsar)
    }
}
