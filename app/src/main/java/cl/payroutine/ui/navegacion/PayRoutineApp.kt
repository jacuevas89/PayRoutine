package cl.payroutine.ui.navegacion

import android.app.Application
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.navigation.NavBackStackEntry
import androidx.navigation.NavType
import androidx.navigation.navArgument
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import cl.payroutine.datos.local.entidad.TipoMovimiento
import cl.payroutine.datos.local.entidad.RecordatorioMovimiento
import cl.payroutine.datos.local.entidad.Usuario
import cl.payroutine.datos.local.PatronFondoInicio
import cl.payroutine.datos.local.TemaVisual
import cl.payroutine.datos.local.entidad.PreferenciasPresupuesto
import cl.payroutine.datos.local.dao.MovimientoConCategoria
import cl.payroutine.datos.local.entidad.ModalidadPresupuesto
import cl.payroutine.datos.local.entidad.ConsejoAhorro
import cl.payroutine.ui.pantallas.*
import cl.payroutine.ui.theme.*
import cl.payroutine.viewmodel.DatosInicio
import cl.payroutine.viewmodel.CategoriasViewModel
import cl.payroutine.viewmodel.CambioCategoria
import cl.payroutine.viewmodel.EliminarMovimientoViewModel
import cl.payroutine.viewmodel.EstadoCategorias
import cl.payroutine.viewmodel.EstadoBorrado
import cl.payroutine.viewmodel.EstadoEdicionPerfil
import cl.payroutine.viewmodel.EstadoEliminacionMovimiento
import cl.payroutine.viewmodel.EstadoFiltrosMovimientos
import cl.payroutine.viewmodel.EstadoPagos
import cl.payroutine.viewmodel.EstadoPerfil
import cl.payroutine.viewmodel.FechaLocal
import cl.payroutine.viewmodel.FinanzasViewModel
import cl.payroutine.viewmodel.OperacionPagoViewModel
import cl.payroutine.viewmodel.PerfilViewModel
import cl.payroutine.viewmodel.RegistroMovimientoViewModel
import cl.payroutine.viewmodel.RegistroPagoViewModel
import java.time.LocalDate
import cl.payroutine.datos.local.PreferenciasTema
import cl.payroutine.viewmodel.RecordatoriosViewModel
import cl.payroutine.viewmodel.PresupuestoViewModel
import cl.payroutine.viewmodel.OperacionPresupuesto
import java.time.YearMonth
import java.time.ZoneId

private const val NUEVO_MOVIMIENTO = "nuevo-movimiento"
private const val NUEVO_PAGO = "nuevo-pago"
private const val EDITAR_PRESUPUESTO = "editar-presupuesto"
private const val PRESUPUESTO_EXCEDIDO = "presupuesto-excedido"
private const val AJUSTES = "ajustes"
private const val EDITAR_PERFIL = "editar-perfil"
private const val DATOS_Y_PRIVACIDAD = "datos-y-privacidad"
private const val INFORMACION_PRIVACIDAD = "informacion-privacidad"
private const val CATEGORIAS = "categorias"
private const val CONSEJOS_AHORRO = "consejos-ahorro"
private const val RECORDATORIOS = "recordatorios"
private const val NOTIFICACIONES = "notificaciones"
private const val CALENDARIO = "calendario"
private const val DETALLE_PAGO = "detalle-pago"
private const val DETALLE_CUOTA_HISTORICA = "detalle-cuota-historica"
private const val EDITAR_PAGO = "editar-pago"
private const val DETALLE_MOVIMIENTO = "detalle-movimiento"
private const val EDITAR_MOVIMIENTO = "editar-movimiento"

private enum class Seccion(val ruta: String, val titulo: String, val icono: String) {
    Inicio("inicio", "Inicio", "home"),
    Movimientos("movimientos", "Movimientos", "list"),
    Presupuesto("presupuesto", "Presupuesto", "pie"),
    Pagos("pagos", "Pagos", "calendar"),
    Resumen("resumen", "Resumen", "chart"),
}

@Composable
internal fun PayRoutineApp(
    perfil: PerfilViewModel,
    finanzas: FinanzasViewModel,
    categorias: CategoriasViewModel,
    recordatorios: RecordatoriosViewModel,
    presupuesto: PresupuestoViewModel,
    usuarioDelAviso: String?,
    avisoDePresupuesto: Boolean,
    vencimientoDelAviso: Int?,
    cambiarApariencia: (TemaVisual, PatronFondoInicio) -> Unit,
    mostrarConsejos: Boolean,
    cambiarVisibilidadConsejos: (Boolean) -> Unit,
    registrarPresentacionDeConsejo: (LocalDate) -> Boolean,
    preferenciasGuia: PreferenciasTema,
    consumirAviso: () -> Unit,
) {
    val estado by perfil.estado.collectAsState()
    val estadoCategorias by categorias.estado.collectAsState()
    val consejos by finanzas.consejos.collectAsState()
    val perfilActivo = estado.usuario != null && !estado.errorCarga
    val inicio = if (perfilActivo) finanzas.inicio.collectAsState().value else null
    val estadoPagos = if (perfilActivo) finanzas.estadoPagos.collectAsState().value else EstadoPagos()
    NavegacionPayRoutine(
        estado = estado,
        consejos = consejos,
        inicio = inicio,
        reintentarCarga = perfil::reintentarCarga,
        categorias = estadoCategorias,
        reintentarCategorias = categorias::reintentarCarga,
        aplicarCambioCategoria = categorias::aplicar,
        limpiarOperacionCategoria = categorias::limpiarOperacion,
        prepararEdicion = perfil::prepararEdicion,
        guardarEdicion = perfil::guardarEdicion,
        eliminarDatos = perfil::eliminarTodosLosDatos,
        limpiarErrorBorrado = perfil::limpiarErrorBorrado,
        estadoPagos = estadoPagos,
        reintentarPagos = finanzas::reintentarPagos,
        recordatorios = recordatorios,
        presupuesto = presupuesto,
        usuarioDelAviso = usuarioDelAviso,
        avisoDePresupuesto = avisoDePresupuesto,
        vencimientoDelAviso = vencimientoDelAviso,
        cambiarApariencia = cambiarApariencia,
        mostrarConsejos = mostrarConsejos,
        cambiarVisibilidadConsejos = cambiarVisibilidadConsejos,
        registrarPresentacionDeConsejo = registrarPresentacionDeConsejo,
        preferenciasGuia = preferenciasGuia,
        consumirAviso = consumirAviso,
        registrar = perfil::registrar,
    )
}

@Composable
internal fun NavegacionPayRoutine(
    estado: EstadoPerfil,
    inicio: DatosInicio?,
    reintentarCarga: () -> Unit,
    consejos: List<ConsejoAhorro> = emptyList(),
    categorias: EstadoCategorias = EstadoCategorias(),
    reintentarCategorias: () -> Unit = {},
    prepararEdicion: () -> Unit = {},
    guardarEdicion: (String, String) -> Unit = { _, _ -> },
    eliminarDatos: () -> Unit = {},
    limpiarErrorBorrado: () -> Unit = {},
    aplicarCambioCategoria: (CambioCategoria) -> Unit = {},
    limpiarOperacionCategoria: () -> Unit = {},
    estadoPagos: EstadoPagos = EstadoPagos(),
    reintentarPagos: () -> Unit = {},
    recordatorios: RecordatoriosViewModel? = null,
    presupuesto: PresupuestoViewModel? = null,
    usuarioDelAviso: String? = null,
    avisoDePresupuesto: Boolean = false,
    vencimientoDelAviso: Int? = null,
    cambiarApariencia: (TemaVisual, PatronFondoInicio) -> Unit = { _, _ -> },
    mostrarConsejos: Boolean = true,
    cambiarVisibilidadConsejos: (Boolean) -> Unit = {},
    registrarPresentacionDeConsejo: (LocalDate) -> Boolean = { false },
    preferenciasGuia: PreferenciasTema? = null,
    consumirAviso: () -> Unit = {},
    registrar: (String, String) -> Unit,
) {
    val usuario = estado.usuario
    if (estado.cargando || estado.errorCarga || usuario == null) {
        PrimerUso(estado, reintentarCarga, registrar)
        return
    }

    key(usuario.id) {
        val preferenciasFlujo = remember(presupuesto, usuario.id) { presupuesto?.preferencias(usuario.id) }
        val preferencias = preferenciasFlujo?.collectAsState(initial = null)?.value
        if (presupuesto != null && preferencias == null) {
            AjustarBarraDeEstado(Superficie)
            Box(Modifier.fillMaxSize().background(Superficie), contentAlignment = Alignment.Center) { CircularProgressIndicator() }
        } else if (recordatorios != null && preferencias?.configuracionPendiente == true && preferencias.configurarNotificaciones) {
            AjustarBarraDeEstado(Fondo, Fondo)
            Scaffold(containerColor = Fondo) { espacio ->
                Box(Modifier.fillMaxSize().padding(espacio).consumeWindowInsets(espacio)) {
                    PantallaPermisosIniciales(recordatorios) { recordatorios.finalizarConfiguracionInicial(usuario.id) }
                }
            }
        } else if (presupuesto != null && preferencias?.configuracionPendiente == true) {
            val actual = inicio?.fecha?.let { YearMonth.from(it.hoy) } ?: YearMonth.now()
            var periodo by rememberSaveable { mutableStateOf(actual.toString()) }
            val mes = YearMonth.parse(periodo)
            val estadoOperacion by presupuesto.estadoOperacion.collectAsState()
            AjustarBarraDeEstado(Fondo, Fondo)
            Scaffold(containerColor = Fondo) { espacio ->
                Box(Modifier.fillMaxSize().padding(espacio).consumeWindowInsets(espacio)) {
                    PantallaConfigurarPresupuesto(
                        mes = mes,
                        categorias = categorias.categorias.map { it.categoria }.filter { it.tipo == TipoMovimiento.Gasto },
                        gastos = movimientosDelPeriodo(inicio, mes).filterNot { it.esIngreso() },
                        movimientosCargados = inicio != null,
                        hayMovimientosAnteriores = movimientosDelPeriodo(inicio, actual.minusMonths(1)).isNotEmpty(),
                        estado = estadoOperacion,
                        elegirPeriodo = { periodo = it.toString() },
                        guardar = { general, limites -> presupuesto.guardar(usuario.id, mes, general, limites) {} },
                        automatico = { presupuesto.automatico(usuario.id, true, it) },
                        omitir = { presupuesto.omitir(usuario.id) },
                    )
                }
            }
        } else {
            NavegacionPrincipal(
                usuario, inicio, consejos, estado.edicion, estado.borrado,
                prepararEdicion, guardarEdicion, eliminarDatos, limpiarErrorBorrado,
                categorias, reintentarCategorias, aplicarCambioCategoria, limpiarOperacionCategoria,
                estadoPagos, reintentarPagos,
                recordatorios, presupuesto, preferencias, usuarioDelAviso, avisoDePresupuesto,
                vencimientoDelAviso = vencimientoDelAviso,
                cambiarApariencia = cambiarApariencia,
                mostrarConsejos = mostrarConsejos,
                cambiarVisibilidadConsejos = cambiarVisibilidadConsejos,
                registrarPresentacionDeConsejo = registrarPresentacionDeConsejo,
                preferenciasGuia = preferenciasGuia,
                consumirAviso = consumirAviso,
            )
        }
    }
}

@Composable
private fun NavegacionPrincipal(
    usuario: Usuario,
    inicio: DatosInicio?,
    consejos: List<ConsejoAhorro>,
    edicion: EstadoEdicionPerfil,
    borrado: EstadoBorrado,
    prepararEdicion: () -> Unit,
    guardarEdicion: (String, String) -> Unit,
    eliminarDatos: () -> Unit,
    limpiarErrorBorrado: () -> Unit,
    categorias: EstadoCategorias,
    reintentarCategorias: () -> Unit,
    aplicarCambioCategoria: (CambioCategoria) -> Unit,
    limpiarOperacionCategoria: () -> Unit,
    estadoPagos: EstadoPagos,
    reintentarPagos: () -> Unit,
    recordatorios: RecordatoriosViewModel?,
    presupuesto: PresupuestoViewModel?,
    preferenciasPresupuesto: PreferenciasPresupuesto?,
    usuarioDelAviso: String?,
    avisoDePresupuesto: Boolean,
    vencimientoDelAviso: Int?,
    cambiarApariencia: (TemaVisual, PatronFondoInicio) -> Unit,
    mostrarConsejos: Boolean,
    cambiarVisibilidadConsejos: (Boolean) -> Unit,
    registrarPresentacionDeConsejo: (LocalDate) -> Boolean,
    preferenciasGuia: PreferenciasTema?,
    consumirAviso: () -> Unit,
) {
    val navegador = rememberNavController()
    val entradaActual = navegador.currentBackStackEntryAsState().value
    val usuarioActual by rememberUpdatedState(usuario)
    val edicionActual by rememberUpdatedState(edicion)
    val borradoActual by rememberUpdatedState(borrado)
    val datosActuales by rememberUpdatedState(inicio)
    val consejosActuales by rememberUpdatedState(consejos)
    val mostrarConsejosActual by rememberUpdatedState(mostrarConsejos)
    val historial = remember(recordatorios, usuario.id) { recordatorios?.historial(usuario.id) }
        ?.collectAsState(initial = null)?.value
    val historialActual by rememberUpdatedState(historial)
    val categoriasActuales by rememberUpdatedState(categorias)
    val pagosActuales by rememberUpdatedState(estadoPagos)
    val fechaPagos by rememberUpdatedState(inicio?.fecha ?: FechaLocal(LocalDate.now(), ZoneId.systemDefault()))
    val preferenciasActuales by rememberUpdatedState(preferenciasPresupuesto)
    val presupuestos = presupuesto?.presupuestos?.collectAsState()?.value
    val presupuestosActuales by rememberUpdatedState(presupuestos)
    var periodoPresupuesto by rememberSaveable { mutableStateOf(YearMonth.now().toString()) }
    var filtrosMovimientos by rememberSaveable(usuario.id) { mutableStateOf(EstadoFiltrosMovimientos()) }
    var movimientoParaGuia by rememberSaveable(usuario.id) { mutableStateOf<Int?>(null) }
    val filtrosMovimientosActuales by rememberUpdatedState(filtrosMovimientos)
    val rutaActual = entradaActual?.destination?.route ?: Seccion.Inicio.ruta
    val seccionActual = Seccion.entries.firstOrNull { it.ruta == rutaActual }
    val fondoSuperior = if (seccionActual == Seccion.Inicio) AzulNoche else Superficie

    // Los destinos salientes pueden seguir visibles durante la transición.
    fun abrir(origen: NavBackStackEntry?, ruta: String) {
        if (origen == null || navegador.currentBackStackEntry !== origen) return
        navegador.navigate(ruta) { launchSingleTop = true }
    }

    fun volver(origen: NavBackStackEntry) {
        if (navegador.currentBackStackEntry === origen) navegador.popBackStack()
    }

    fun guiaMovimiento(origen: NavBackStackEntry): GuiaTarjetaDeslizable? {
        val objetivo = movimientoParaGuia ?: return null
        return GuiaTarjetaDeslizable(
            objetivo,
            iniciar = {
                navegador.currentBackStackEntry === origen && preferenciasGuia?.registrarGuiaDeslizamiento() == true
            },
            finalizar = { if (movimientoParaGuia == objetivo) movimientoParaGuia = null },
        )
    }

    fun irAlPagoOriginal(origen: NavBackStackEntry, pagoId: Int) {
        val anterior = navegador.previousBackStackEntry
        val anteriorId = anterior?.arguments?.getInt("id").takeIf { anterior?.destination?.route == "$DETALLE_PAGO/{id}" }
        val obligacion = pagosActuales.pagos.firstOrNull { it.pago.id == pagoId }?.pago?.obligacionId
        val mismaDeuda = obligacion != null && pagosActuales.cuotasPorObligacion[obligacion]
            ?.any { it.pago.id == anteriorId } == true
        if (anteriorId == pagoId || mismaDeuda) volver(origen)
        else abrir(origen, "$DETALLE_PAGO/$pagoId")
    }

    fun irA(origen: NavBackStackEntry?, seccion: Seccion) {
        if (origen == null || navegador.currentBackStackEntry !== origen || origen.destination.route == seccion.ruta) return
        navegador.navigate(seccion.ruta) {
            popUpTo(Seccion.Inicio.ruta) {
                saveState = true
            }
            restoreState = true
            launchSingleTop = true
        }
    }

    LaunchedEffect(movimientoParaGuia, inicio, entradaActual) {
        val nuevo = movimientoParaGuia ?: return@LaunchedEffect
        if (entradaActual?.destination?.route == Seccion.Inicio.ruta &&
            inicio?.movimientos?.any { it.movimiento.id == nuevo } == true &&
            (inicio.mostrarBienvenidaMovimientos || inicio.recientes.none { it.movimiento.id == nuevo })
        ) irA(entradaActual, Seccion.Movimientos)
    }

    LaunchedEffect(usuarioDelAviso, avisoDePresupuesto, vencimientoDelAviso, entradaActual) {
        if (usuarioDelAviso != null && entradaActual != null) {
            if (usuarioDelAviso == usuario.id) {
                if (vencimientoDelAviso != null) {
                    if (entradaActual.destination.route != "$DETALLE_PAGO/{id}" ||
                        entradaActual.arguments?.getInt("id") != vencimientoDelAviso
                    ) abrir(entradaActual, "$DETALLE_PAGO/$vencimientoDelAviso")
                } else if (avisoDePresupuesto) {
                    periodoPresupuesto = YearMonth.now().toString()
                    irA(entradaActual, Seccion.Presupuesto)
                } else if (entradaActual.destination.route != NUEVO_MOVIMIENTO) {
                    abrir(entradaActual, NUEVO_MOVIMIENTO)
                }
            }
            consumirAviso()
        }
    }

    AjustarBarraDeEstado(fondoSuperior, if (seccionActual == null) Fondo else Superficie)

    Column(Modifier.fillMaxSize().background(fondoSuperior)) {
        Spacer(Modifier.windowInsetsTopHeight(WindowInsets.statusBars))
        Scaffold(
            modifier = Modifier.weight(1f),
            containerColor = Fondo,
            contentWindowInsets = WindowInsets.safeDrawing.only(WindowInsetsSides.Horizontal + WindowInsetsSides.Bottom),
            bottomBar = {
                if (seccionActual != null) BarraInferior(seccionActual) { irA(entradaActual, it) }
            },
            floatingActionButton = {
                val destino = when (Seccion.entries.firstOrNull { it.ruta == rutaActual }) {
                    Seccion.Inicio, Seccion.Movimientos -> NUEVO_MOVIMIENTO
                    Seccion.Pagos -> NUEVO_PAGO
                    else -> null
                }
                if (destino != null) {
                    FloatingActionButton(
                        onClick = { abrir(entradaActual, destino) },
                        shape = CircleShape,
                        containerColor = VerdeMarca,
                        contentColor = TextoSobreAcento,
                    ) {
                        Icono("plus", TextoSobreAcento, descripcion = if (destino == NUEVO_PAGO) "Nuevo pago pendiente" else "Nuevo movimiento")
                    }
                }
            },
        ) { espacioInterior ->
            NavHost(
                navController = navegador,
                startDestination = Seccion.Inicio.ruta,
                modifier = Modifier.fillMaxSize().padding(espacioInterior).consumeWindowInsets(espacioInterior)
                    .deslizarHorizontal(
                        avanzar = seccionActual?.let { Seccion.entries.getOrNull(it.ordinal + 1) }
                            ?.let { destino -> { irA(entradaActual, destino) } },
                        regresar = seccionActual?.let { Seccion.entries.getOrNull(it.ordinal - 1) }
                            ?.let { destino -> { irA(entradaActual, destino) } },
                        protegerBordes = true,
                    ),
            ) {
                composable(Seccion.Inicio.ruta) { origen ->
                    PantallaInicio(
                        apodo = usuarioActual.apodo,
                        datos = datosActuales,
                        verMovimientos = { irA(origen, Seccion.Movimientos) },
                        verPagos = { irA(origen, Seccion.Pagos) },
                        verPago = { abrir(origen, "$DETALLE_PAGO/$it") },
                        verNotificaciones = { abrir(origen, NOTIFICACIONES) },
                        avisosNoLeidos = historialActual.orEmpty().count { !it.leido },
                        verAjustes = { abrir(origen, AJUSTES) },
                        verMovimiento = { abrir(origen, "$DETALLE_MOVIMIENTO/$it") },
                        consejos = if (mostrarConsejosActual) consejosActuales else emptyList(),
                        registrarPresentacionDeConsejo = registrarPresentacionDeConsejo,
                        verConsejos = { abrir(origen, CONSEJOS_AHORRO) },
                        editarMovimiento = { abrir(origen, "$EDITAR_MOVIMIENTO/$it") },
                        eliminarMovimiento = { abrir(origen, "$DETALLE_MOVIMIENTO/$it?eliminar=true") },
                        guia = guiaMovimiento(origen),
                    )
                }
                composable(Seccion.Movimientos.ruta) { origen ->
                    PantallaMovimientos(
                        datosActuales, categoriasActuales,
                        filtros = filtrosMovimientosActuales,
                        cambiarFiltros = { if (navegador.currentBackStackEntry === origen) filtrosMovimientos = it },
                        editarMovimiento = { abrir(origen, "$EDITAR_MOVIMIENTO/$it") },
                        eliminarMovimiento = { abrir(origen, "$DETALLE_MOVIMIENTO/$it?eliminar=true") },
                        guia = guiaMovimiento(origen),
                    ) { abrir(origen, "$DETALLE_MOVIMIENTO/$it") }
                }
                composable(Seccion.Presupuesto.ruta) { origen ->
                    val mes = YearMonth.parse(periodoPresupuesto)
                    val actual = YearMonth.now()
                    val automatico = preferenciasActuales?.primerMesAutomatico != null
                    val operacion = presupuesto?.estadoOperacion?.collectAsState()?.value ?: OperacionPresupuesto.Disponible
                    var confirmarAutomatico by rememberSaveable { mutableStateOf(false) }
                    PantallaPresupuesto(
                        mes = mes,
                        cargando = presupuesto != null && presupuestosActuales == null,
                        presupuesto = presupuestosActuales?.get(mes),
                        anterior = presupuestosActuales?.get(mes.minusMonths(1)),
                        categorias = categoriasActuales.categorias.map { it.categoria }.filter { it.tipo == TipoMovimiento.Gasto },
                        gastos = movimientosDelPeriodo(datosActuales, mes).filterNot { it.esIngreso() },
                        automatico = automatico,
                        elegirPeriodo = { periodoPresupuesto = it.toString() },
                        editar = {
                            presupuesto?.limpiarError()
                            abrir(origen, "$EDITAR_PRESUPUESTO/$mes/false")
                        },
                        copiar = {
                            presupuesto?.limpiarError()
                            abrir(origen, "$EDITAR_PRESUPUESTO/$mes/true")
                        },
                        cambiarAutomatico = {
                            if (operacion != OperacionPresupuesto.Guardando && datosActuales != null) {
                                if (automatico) presupuesto?.automatico(usuario.id, false, false)
                                else confirmarAutomatico = true
                            }
                        },
                        estado = operacion,
                        cambiarModalidad = {
                            presupuesto?.limpiarError()
                            abrir(origen, "$EDITAR_PRESUPUESTO/$mes/false?modalidad=${it.name}")
                        },
                        verDetalle = { abrir(origen, "$PRESUPUESTO_EXCEDIDO/$mes/$it") },
                    )
                    if (confirmarAutomatico) ConfirmarPresupuestoAutomatico(
                        actual,
                        movimientosDelPeriodo(datosActuales, actual.minusMonths(1)).isNotEmpty(),
                        cerrar = { confirmarAutomatico = false },
                    ) {
                        confirmarAutomatico = false
                        presupuesto?.automatico(usuario.id, true, it)
                    }
                }
                composable(Seccion.Pagos.ruta) { origen ->
                    val operacion = viewModelDelDestino<OperacionPagoViewModel>(origen)
                    val estadoOperacion by operacion.estado.collectAsState()
                    val registrarGuiaPagos = remember(origen, preferenciasGuia) {
                        preferenciasGuia?.takeIf { it.guiaDeslizamientoPagosPendiente }?.let { preferencias ->
                            { navegador.currentBackStackEntry === origen && preferencias.registrarGuiaDeslizamientoPagos() }
                        }
                    }
                    PantallaPagos(
                        estado = pagosActuales,
                        fecha = fechaPagos,
                        reintentar = reintentarPagos,
                        verCalendario = { abrir(origen, CALENDARIO) },
                        verPago = { abrir(origen, "$DETALLE_PAGO/$it") },
                        verGasto = { abrir(origen, "$DETALLE_MOVIMIENTO/$it") },
                        editarPago = { abrir(origen, "$EDITAR_PAGO/$it") },
                        editarGasto = { abrir(origen, "$EDITAR_MOVIMIENTO/$it") },
                        operacion = estadoOperacion,
                        pagar = operacion::pagar,
                        deshacer = operacion::deshacer,
                        eliminar = operacion::eliminar,
                        limpiarOperacion = operacion::limpiar,
                        registrarGuia = registrarGuiaPagos,
                    )
                }
                composable(Seccion.Resumen.ruta) { PantallaResumen(datosActuales) }
                composable(NUEVO_MOVIMIENTO) { origen ->
                    val registro = viewModelDelDestino<RegistroMovimientoViewModel>(origen)
                    val estadoRegistro by registro.estado.collectAsState()
                    LaunchedEffect(estadoRegistro.idGuardado) {
                        estadoRegistro.idGuardado?.let { id ->
                            if (navegador.currentBackStackEntry === origen && preferenciasGuia?.guiaDeslizamientoPendiente == true) {
                                movimientoParaGuia = id.toInt()
                            }
                            volver(origen)
                        }
                    }
                    PantallaNuevoMovimiento(
                        categoriasActuales, reintentarCategorias, estadoRegistro, registro::guardar,
                    ) { volver(origen) }
                }
                composable(
                    "$EDITAR_MOVIMIENTO/{id}",
                    arguments = listOf(navArgument("id") { type = NavType.IntType }),
                ) { origen ->
                    val id = requireNotNull(origen.arguments).getInt("id")
                    val datos = datosActuales
                    val fila = datos?.movimientos?.find { it.movimiento.id == id }
                    if (fila == null) {
                        Column(Modifier.fillMaxSize()) {
                            Cabecera("Editar movimiento", volver = { volver(origen) })
                            Cuerpo(Modifier.weight(1f)) {
                                Etiqueta(if (datos == null) "Cargando movimiento…" else "El movimiento ya no está disponible.")
                            }
                        }
                    } else {
                        val registro = viewModelDelDestino<RegistroMovimientoViewModel>(origen)
                        val estadoRegistro by registro.estado.collectAsState()
                        LaunchedEffect(estadoRegistro.idGuardado) {
                            if (estadoRegistro.idGuardado != null) volver(origen)
                        }
                        FormularioMovimiento(
                            estadoCategorias = categoriasActuales,
                            reintentarCategorias = reintentarCategorias,
                            estadoRegistro = estadoRegistro,
                            guardar = { registro.editar(id, it) },
                            movimientoInicial = fila.movimiento,
                            soloFechaYNota = fila.pagoId != null,
                        ) { volver(origen) }
                    }
                }
                composable(NUEVO_PAGO) { origen ->
                    val registro = viewModelDelDestino<RegistroPagoViewModel>(origen)
                    val estadoRegistro by registro.estado.collectAsState()
                    LaunchedEffect(estadoRegistro.idGuardado) {
                        if (estadoRegistro.idGuardado != null) volver(origen)
                    }
                    PantallaNuevoPago(
                        categoriasActuales, reintentarCategorias, estadoRegistro, registro::guardar, registro::guardarDeuda,
                        recordatorios = recordatorios,
                    ) { volver(origen) }
                }
                composable(
                    "$PRESUPUESTO_EXCEDIDO/{periodo}/{categoria}",
                    arguments = listOf(navArgument("periodo") { type = NavType.StringType }, navArgument("categoria") { type = NavType.IntType }),
                ) { origen ->
                    val mes = YearMonth.parse(requireNotNull(origen.arguments?.getString("periodo")))
                    val id = requireNotNull(origen.arguments).getInt("categoria")
                    val periodo = presupuestosActuales?.get(mes)
                    val gastos = movimientosDelPeriodo(datosActuales, mes).filterNot { it.esIngreso() }
                    val (presupuestados, sinPresupuesto) =
                        periodo?.separarGastos(gastos) ?: (emptyList<MovimientoConCategoria>() to gastos)
                    val limite = when (id) {
                        0 -> periodo?.total
                        -1 -> periodo?.sinCategoria
                        else -> periodo?.limites?.get(id)?.toBigDecimal()
                    }
                    PantallaDetallePresupuesto(
                        mes,
                        if (id == -1) "Sin categoría" else categoriasActuales.categorias.find { it.categoria.id == id }
                            ?.categoria?.nombre ?: "Detalle del presupuesto",
                        limite,
                        if (id == 0) presupuestados else presupuestados.filter {
                            it.movimiento.categoriaId == id.takeIf { categoria -> categoria != -1 }
                        },
                        if (id == 0) sinPresupuesto else emptyList(),
                        datosActuales?.fecha?.zona ?: ZoneId.systemDefault(),
                        volver = { volver(origen) },
                        editar = { abrir(origen, "$EDITAR_PRESUPUESTO/$mes/false") },
                    )
                }
                composable(
                    "$EDITAR_PRESUPUESTO/{periodo}/{copiar}?modalidad={modalidad}",
                    arguments = listOf(navArgument("periodo") { type = NavType.StringType },
                        navArgument("copiar") { type = NavType.BoolType },
                        navArgument("modalidad") { type = NavType.StringType; nullable = true; defaultValue = null }),
                ) { origen ->
                    val mes = YearMonth.parse(requireNotNull(origen.arguments?.getString("periodo")))
                    val copiar = requireNotNull(origen.arguments).getBoolean("copiar")
                    val operacion = presupuesto?.estadoOperacion?.collectAsState()?.value ?: OperacionPresupuesto.Disponible
                    if (presupuesto == null || presupuestosActuales != null) PantallaEditarPresupuesto(
                        mes = mes,
                        origen = presupuestosActuales?.get(if (copiar) mes.minusMonths(1) else mes),
                        modalidadInicial = origen.arguments?.getString("modalidad")?.let(ModalidadPresupuesto::valueOf),
                        categorias = categoriasActuales.categorias.map { it.categoria }.filter { it.tipo == TipoMovimiento.Gasto },
                        gastos = movimientosDelPeriodo(datosActuales, mes).filterNot { it.esIngreso() },
                        estado = operacion,
                        volver = { volver(origen) },
                        guardar = { general, limites ->
                            presupuesto?.guardar(usuario.id, mes, general, limites) { volver(origen) }
                        },
                        copiado = copiar,
                    )
                }
                composable(AJUSTES) { origen ->
                    PantallaAjustes(
                        apodo = usuarioActual.apodo,
                        nombreCompleto = usuarioActual.nombreCompleto,
                        volver = { volver(origen) },
                        editarPerfil = {
                            if (navegador.currentBackStackEntry === origen) {
                                prepararEdicion()
                                abrir(origen, EDITAR_PERFIL)
                            }
                        },
                        verCategorias = { abrir(origen, CATEGORIAS) },
                        verRecordatorios = { abrir(origen, RECORDATORIOS) },
                        verConsejos = { abrir(origen, CONSEJOS_AHORRO) },
                        verDatosYPrivacidad = { abrir(origen, DATOS_Y_PRIVACIDAD) },
                        cambiarApariencia = cambiarApariencia,
                        mostrarConsejos = mostrarConsejosActual,
                        cambiarVisibilidadConsejos = cambiarVisibilidadConsejos,
                    )
                }
                composable(DATOS_Y_PRIVACIDAD) { origen ->
                    PantallaDatosYPrivacidad(
                        estado = borradoActual,
                        volver = { volver(origen) },
                        verInformacion = { abrir(origen, INFORMACION_PRIVACIDAD) },
                        eliminarDatos = eliminarDatos,
                        limpiarError = limpiarErrorBorrado,
                    )
                }
                composable(INFORMACION_PRIVACIDAD) { origen ->
                    PantallaInformacionPrivacidad { volver(origen) }
                }
                composable(EDITAR_PERFIL) { origen ->
                    val estadoEdicion = edicionActual
                    val guardando = estadoEdicion == EstadoEdicionPerfil.Guardando
                    BackHandler(enabled = guardando) {}
                    LaunchedEffect(estadoEdicion) {
                        if (estadoEdicion == EstadoEdicionPerfil.Guardada) volver(origen)
                    }
                    FormularioPerfil(
                        titulo = "Editar perfil",
                        accionGuardar = "Guardar cambios",
                        guardando = guardando,
                        errorGuardado = estadoEdicion == EstadoEdicionPerfil.Error,
                        volver = { if (!guardando) volver(origen) },
                        nombreInicial = usuarioActual.nombreCompleto,
                        apodoInicial = usuarioActual.apodo,
                        mostrarCancelar = true,
                        guardar = guardarEdicion,
                    )
                }
                composable(CATEGORIAS) { origen ->
                    val registrarGuiaCategorias = remember(origen, preferenciasGuia) {
                        preferenciasGuia?.takeIf { it.guiaDeslizamientoCategoriasPendiente }?.let { preferencias ->
                            { navegador.currentBackStackEntry === origen && preferencias.registrarGuiaDeslizamientoCategorias() }
                        }
                    }
                    PantallaCategorias(
                        categoriasActuales, reintentarCategorias, aplicarCambioCategoria, limpiarOperacionCategoria,
                        registrarGuia = registrarGuiaCategorias,
                        verMovimientos = { id ->
                            if (navegador.currentBackStackEntry === origen) {
                                filtrosMovimientos = EstadoFiltrosMovimientos(categoriaId = id)
                                irA(origen, Seccion.Movimientos)
                            }
                        },
                    ) { volver(origen) }
                }
                composable(CONSEJOS_AHORRO) { origen -> PantallaConsejosAhorro(consejosActuales) { volver(origen) } }
                composable(NOTIFICACIONES) { origen ->
                    PantallaNotificaciones(
                        historial = if (recordatorios == null) emptyList() else historialActual,
                        marcarLeidos = { recordatorios?.marcarLeidos(usuario.id, it) },
                        eliminar = { recordatorios?.eliminarAviso(usuario.id, it) },
                        eliminarTodos = { recordatorios?.eliminarHistorial(usuario.id) },
                    ) { volver(origen) }
                }
                composable(RECORDATORIOS) { origen ->
                    val configuraciones = remember(recordatorios, usuario.id) { recordatorios?.observar(usuario.id) }
                    val configuracion = configuraciones?.collectAsState(initial = null)?.value
                    val error = recordatorios?.error?.collectAsState()?.value ?: false
                    val avisosPagos = remember(recordatorios, usuario.id) { recordatorios?.observarAvisosPagos(usuario.id) }
                        ?.collectAsState(initial = emptyList())?.value.orEmpty()
                    PantallaRecordatorios(
                        configuracion = configuracion ?: RecordatorioMovimiento(usuario.id),
                        error = error,
                        recordatorios = recordatorios,
                        actualizar = { recordatorios?.actualizar(usuario.id, it) },
                        presupuesto = preferenciasActuales ?: PreferenciasPresupuesto(usuario.id),
                        actualizarPresupuesto = { recordatorios?.actualizarPresupuesto(usuario.id, it) },
                        avisosPagos = avisosPagos,
                        pagos = pagosActuales,
                        configurarPago = { id, opciones -> recordatorios?.configurarPago(usuario.id, id, opciones) },
                    ) { volver(origen) }
                }
                composable(CALENDARIO) { origen ->
                    PantallaCalendario(
                        estado = pagosActuales,
                        fecha = fechaPagos,
                        reintentar = reintentarPagos,
                        verPago = { abrir(origen, "$DETALLE_PAGO/$it") },
                        verGasto = { abrir(origen, "$DETALLE_MOVIMIENTO/$it") },
                    ) { volver(origen) }
                }
                composable(
                    "$DETALLE_PAGO/{id}",
                    arguments = listOf(navArgument("id") { type = NavType.IntType }),
                ) { origen ->
                    val id = requireNotNull(origen.arguments).getInt("id")
                    val operacion = viewModelDelDestino<OperacionPagoViewModel>(origen)
                    val estadoOperacion by operacion.estado.collectAsState()
                    PantallaDetallePago(
                        pagosActuales, id, fechaPagos, reintentarPagos,
                        estadoOperacion, operacion::pagar, operacion::deshacer, operacion::limpiar,
                        editar = { abrir(origen, "$EDITAR_PAGO/$it") },
                        eliminar = operacion::eliminar,
                        pagarCuotasEnOrden = operacion::pagarCuotasEnOrden,
                        deshacerCuotas = operacion::deshacerCuotas,
                        verGasto = { abrir(origen, "$DETALLE_MOVIMIENTO/$it") },
                        verCuotaHistorica = { abrir(origen, "$DETALLE_CUOTA_HISTORICA/$it") },
                    ) { volver(origen) }
                }
                composable(
                    "$DETALLE_CUOTA_HISTORICA/{id}",
                    arguments = listOf(navArgument("id") { type = NavType.IntType }),
                ) { origen ->
                    val id = requireNotNull(origen.arguments).getInt("id")
                    val fila = pagosActuales.pagos.firstOrNull { it.pago.id == id && it.pago.pagado && it.pago.movimientoId == null }
                    PantallaCuotaHistorica(fila, fechaPagos, pagosActuales.cargando,
                        irAPago = { irAlPagoOriginal(origen, id) }, volver = { volver(origen) },
                    )
                }
                composable(
                    "$EDITAR_PAGO/{id}",
                    arguments = listOf(navArgument("id") { type = NavType.IntType }),
                ) { origen ->
                    val id = requireNotNull(origen.arguments).getInt("id")
                    val operacion = viewModelDelDestino<OperacionPagoViewModel>(origen)
                    val estadoOperacion by operacion.estado.collectAsState()
                    LaunchedEffect(estadoOperacion.completada) {
                        if (estadoOperacion.completada) volver(origen)
                    }
                    PantallaEditarPago(
                        pagosActuales, id, categoriasActuales, reintentarCategorias, fechaPagos, estadoOperacion,
                        editarPago = { anterior, datos -> operacion.editarPago(anterior, datos, fechaPagos.zona) },
                        editarDeuda = { operacion.editarDeuda(it, fechaPagos.zona) },
                        limpiarOperacion = operacion::limpiar,
                    ) { volver(origen) }
                }
                composable(
                    "$DETALLE_MOVIMIENTO/{id}?eliminar={eliminar}",
                    arguments = listOf(navArgument("id") { type = NavType.IntType },
                        navArgument("eliminar") { type = NavType.BoolType; defaultValue = false }),
                ) { entrada ->
                    val id = requireNotNull(entrada.arguments).getInt("id")
                    val datos = datosActuales
                    val fila = datos?.movimientos?.find { it.movimiento.id == id }
                    val eliminacion = viewModelDelDestino<EliminarMovimientoViewModel>(entrada)
                    val estadoEliminacion by eliminacion.estado.collectAsState()
                    LaunchedEffect(estadoEliminacion) {
                        if (estadoEliminacion == EstadoEliminacionMovimiento.Eliminado) volver(entrada)
                    }
                    PantallaDetalleMovimiento(
                        fila = fila,
                        zona = datos?.fecha?.zona,
                        estadoEliminacion = estadoEliminacion,
                        editar = { abrir(entrada, "$EDITAR_MOVIMIENTO/$id") },
                        eliminar = { eliminacion.eliminar(id, fila?.pagoId) },
                        limpiarError = eliminacion::limpiarError,
                        confirmarAlAbrir = entrada.arguments?.getBoolean("eliminar") == true,
                        irAPago = fila?.pagoId?.takeUnless { fila.pagoEliminado }?.let { pagoId ->
                            { irAlPagoOriginal(entrada, pagoId) }
                        },
                    ) { volver(entrada) }
                }
            }
        }
    }
}

@Composable
private inline fun <reified VM : AndroidViewModel> viewModelDelDestino(entrada: NavBackStackEntry): VM {
    val aplicacion = LocalContext.current.applicationContext as Application
    return remember(entrada) {
        ViewModelProvider(entrada, ViewModelProvider.AndroidViewModelFactory.getInstance(aplicacion))[VM::class.java]
    }
}

@Composable
private fun BarraInferior(actual: Seccion, seleccionar: (Seccion) -> Unit) {
    Surface(color = Superficie) {
        Column(Modifier.navigationBarsPadding()) {
            HorizontalDivider(color = Borde)
            Row(Modifier.fillMaxWidth().selectableGroup(), verticalAlignment = Alignment.CenterVertically) {
                Seccion.entries.forEach { seccion ->
                    val elegida = seccion == actual
                    val color = if (elegida) VerdeMarca else TextoSecundario
                    Column(
                        Modifier.weight(1f).heightIn(min = 55.dp)
                            .selectable(elegida, role = Role.Tab, onClick = { seleccionar(seccion) })
                            .padding(vertical = 8.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(2.dp, Alignment.CenterVertically),
                    ) {
                        Icono(seccion.icono, color)
                        Text(seccion.titulo, color = color, fontSize = 10.sp, lineHeight = 12.sp,
                            fontWeight = if (elegida) FontWeight.SemiBold else FontWeight.Normal, maxLines = 1)
                    }
                }
            }
        }
    }
}
