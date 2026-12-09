package cl.payroutine

import android.app.Application
import androidx.activity.ComponentActivity
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.StateRestorationTester
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.ViewModelStore
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import androidx.room.Room
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import cl.payroutine.datos.local.BaseDatosPayRoutine
import cl.payroutine.datos.local.PreferenciasTema
import cl.payroutine.datos.local.entidad.IconoCategoria
import cl.payroutine.datos.local.entidad.Movimiento
import cl.payroutine.datos.local.entidad.TipoMovimiento
import cl.payroutine.datos.local.entidad.Usuario
import cl.payroutine.datos.repositorio.RepositorioFinanzas
import cl.payroutine.ui.navegacion.NavegacionPayRoutine
import cl.payroutine.ui.pantallas.PantallaNuevoMovimiento
import cl.payroutine.ui.pantallas.rangoEnPantalla
import cl.payroutine.ui.theme.PayRoutineTheme
import cl.payroutine.viewmodel.CategoriasViewModel
import cl.payroutine.viewmodel.EstadoCategorias
import cl.payroutine.viewmodel.EstadoPerfil
import cl.payroutine.viewmodel.FechaLocal
import cl.payroutine.viewmodel.calcularInicio
import cl.payroutine.viewmodel.observarInicio
import java.time.LocalDate
import java.time.YearMonth
import java.time.ZoneId
import java.time.ZoneOffset
import java.util.Date
import java.util.UUID
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.*
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class CategoriasPantallasTest {
    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()

    private lateinit var base: BaseDatosPayRoutine
    private lateinit var repositorio: RepositorioFinanzas
    private val almacen = ViewModelStore()

    @Before
    fun preparar() = runBlocking {
        val contexto = InstrumentationRegistry.getInstrumentation().targetContext
        base = Room.inMemoryDatabaseBuilder(contexto, BaseDatosPayRoutine::class.java).build()
        repositorio = RepositorioFinanzas(base)
        repositorio.prepararCategoriasIniciales()
    }

    @After
    fun cerrar() {
        almacen.clear()
        base.close()
    }

    @Test
    fun ajustesMuestraCategoriasPorTipoYActualizaContadoresDesdeRoom() {
        val estados = observarEstados()
        val usuario = Usuario("rf41-prueba", "María Pérez", "Mari")
        val inicio = calcularInicio(FechaLocal(LocalDate.of(2026, 11, 20), ZoneOffset.UTC), emptyList(), emptyList())
        compose.setContent {
            val estado by estados.collectAsState(EstadoCategorias())
            PayRoutineTheme {
                NavegacionPayRoutine(
                    EstadoPerfil(cargando = false, usuario = usuario), inicio, {},
                    categorias = estado, registrar = { _, _ -> },
                )
            }
        }
        compose.onNodeWithContentDescription("Ajustes").performClick()
        compose.onNodeWithText("Categorías").performClick()
        esperarTexto("Alimentación")
        compose.onAllNodesWithText("0 movimientos").assertCountEquals(10)
        compose.onNodeWithText("Sueldo").assertDoesNotExist()
        compose.onNodeWithText("Mascotas").performScrollTo().assertIsDisplayed()
        compose.onNodeWithText("Vestuario").assertExists()
        compose.onNodeWithText("Educación").assertExists()

        val gasto = runBlocking {
            val alimentacion = repositorio.observarCategorias().first().single { it.nombre == "Alimentación" }
            val historico = Movimiento(tipo = TipoMovimiento.Gasto, monto = 5000L, fecha = Date(0), categoriaId = alimentacion.id)
            repositorio.insertar(historico)
            val esteMes = historico.copy(fecha = Date.from(LocalDate.of(2026, 11, 20).atStartOfDay(ZoneOffset.UTC).toInstant()))
            esteMes.copy(id = repositorio.insertar(esteMes).toInt())
        }
        esperarTexto("1 movimiento")
        compose.onAllNodesWithText("0 movimientos").assertCountEquals(9)
        runBlocking { repositorio.eliminar(gasto) }
        compose.waitUntil(10000) { compose.onAllNodesWithText("0 movimientos").fetchSemanticsNodes().size == 10 }

        compose.onNodeWithText("Ingresos").performScrollTo().performClick()
        compose.onAllNodesWithText("0 movimientos").assertCountEquals(6)
        compose.onNodeWithText("Sueldo").performScrollTo().assertIsDisplayed()
        compose.onNodeWithText("Alimentación").assertDoesNotExist()
        val ingresos = listOf("Arriendos", "Freelance", "Otros ingresos", "Pensiones", "Sueldo", "Ventas")
        ingresos.forEach { compose.onAllNodesWithText(it).assertCountEquals(1) }
        runBlocking { repositorio.crearCategoriaPersonalizada("Más", TipoMovimiento.Ingreso) }
        esperarTexto("Más")
        compose.onNodeWithContentDescription("Volver").performClick()
        compose.onNodeWithText("Categorías").performClick()
        compose.onNodeWithText("Ingresos").performScrollTo().performClick()
        (ingresos + "Más").forEach { compose.onAllNodesWithText(it).assertCountEquals(1) }
        compose.onNodeWithContentDescription("Volver").performClick()
        compose.onNodeWithText("Mari").assertIsDisplayed()
    }

    @Test
    fun formularioFiltraCategoriasYConservaLaSeleccionPorTipoAlRestaurarse() {
        val estados = observarEstados()
        val restauracion = StateRestorationTester(compose)
        restauracion.setContent {
            val estado by estados.collectAsState(EstadoCategorias())
            PayRoutineTheme { PantallaNuevoMovimiento(estado, {}) {} }
        }
        compose.waitUntil(10000) { compose.onAllNodesWithContentDescription("Elegir categoría").fetchSemanticsNodes().isNotEmpty() }
        val selector = compose.onNodeWithContentDescription("Elegir categoría")
        val enSelector = hasAnyAncestor(isPopup())
        selector.assertTextContains("Sin categoría").performScrollTo().performClick()
        compose.onNode(hasText("Sueldo") and enSelector).assertDoesNotExist()
        compose.onNode(hasText("Mascotas") and enSelector).performScrollTo().performClick()
        selector.assertTextContains("Mascotas")
        compose.onNodeWithText("Ingreso").performScrollTo().performClick()
        compose.onNodeWithText("Mascotas").assertDoesNotExist()
        selector.performScrollTo().performClick()
        compose.onNode(hasText("Mascotas") and enSelector).assertDoesNotExist()
        compose.onNode(hasText("Sueldo") and enSelector).performScrollTo().performClick()
        selector.assertTextContains("Sueldo").performClick()
        compose.onNode(hasText("Sin categoría") and enSelector).performScrollTo().performClick()
        restauracion.emulateSavedInstanceStateRestore()
        selector.assertTextContains("Sin categoría")
        compose.onNodeWithText("Gasto").performScrollTo().performClick()
        selector.assertTextContains("Mascotas")
        compose.onNodeWithText("Sueldo").assertDoesNotExist()
    }

    @Test
    fun alVisitarCategoriasSoloLaPrimeraTarjetaMuestraElMenu() {
        val contexto = compose.activity.applicationContext
        val nombrePreferencias = "guia-prueba-${UUID.randomUUID()}"
        val preferencias = PreferenciasTema(contexto, nombrePreferencias)
        val categorias = ViewModelProvider(almacen, viewModelFactory {
            initializer { CategoriasViewModel(contexto as Application, repositorio) }
        })[CategoriasViewModel::class.java]
        val nombres = runBlocking {
            repositorio.observarCategoriasConUso().first().filter { it.categoria.tipo == TipoMovimiento.Gasto }
                .take(2).map { it.categoria.nombre }
        }
        try {
            compose.setContent {
                val estado by categorias.estado.collectAsState()
                PayRoutineTheme {
                    NavegacionPayRoutine(
                        EstadoPerfil(cargando = false, usuario = Usuario("guia-prueba", "Perfil de prueba", "Prueba")),
                        null, {}, categorias = estado,
                        aplicarCambioCategoria = categorias::aplicar,
                        limpiarOperacionCategoria = categorias::limpiarOperacion,
                        preferenciasGuia = preferencias,
                        registrar = { _, _ -> },
                    )
                }
            }
            compose.onNodeWithContentDescription("Ajustes").performClick()
            esperarTexto("Categorías")
            compose.mainClock.autoAdvance = false
            compose.onNodeWithText("Categorías").performClick()

            compose.waitUntil(10_000) {
                compose.mainClock.advanceTimeByFrame()
                compose.onAllNodesWithContentDescription("Editar").fetchSemanticsNodes().isNotEmpty()
            }
            compose.onAllNodesWithContentDescription("Editar").assertCountEquals(1)
            val primera = compose.onNodeWithText(nombres[0]).getUnclippedBoundsInRoot()
            val segunda = compose.onNodeWithText(nombres[1]).getUnclippedBoundsInRoot()
            assertTrue(primera.left > segunda.left)
            compose.onNodeWithContentDescription("Eliminar").assertIsNotEnabled()
            assertFalse(PreferenciasTema(contexto, nombrePreferencias).guiaDeslizamientoCategoriasPendiente)
            assertTrue(preferencias.guiaDeslizamientoPendiente)

            compose.mainClock.advanceTimeBy(2_000)
            compose.onNodeWithContentDescription("Editar").assertDoesNotExist()
            compose.mainClock.autoAdvance = true
            compose.onNodeWithContentDescription("Volver").performClick()
            esperarTexto("Editar perfil")
            compose.mainClock.autoAdvance = false
            compose.onNodeWithText("Categorías").performClick()
            compose.mainClock.advanceTimeBy(1_000)
            compose.onNodeWithContentDescription("Editar").assertDoesNotExist()
        } finally {
            compose.mainClock.autoAdvance = true
            contexto.deleteSharedPreferences(nombrePreferencias)
        }
    }

    @Test
    fun deslizarMuestraLasAccionesEnOrdenYPermiteEditarYEliminar() {
        val alimentacion = runBlocking {
            val categoria = repositorio.observarCategorias().first().single { it.nombre == "Alimentación" }
            repositorio.insertar(Movimiento(tipo = TipoMovimiento.Gasto, monto = 5000L, fecha = Date(),
                categoriaId = categoria.id, nombre = "Compra QA"))
            categoria
        }
        val categorias = ViewModelProvider(almacen, viewModelFactory {
            initializer { CategoriasViewModel(compose.activity.applicationContext as Application, repositorio) }
        })[CategoriasViewModel::class.java]
        val usuario = Usuario("categorias-prueba", "María Pérez", "Mari")
        val datos = repositorio.observarInicio(flowOf(FechaLocal(LocalDate.now(), ZoneId.systemDefault())))
        compose.setContent {
            val estado by categorias.estado.collectAsState()
            val inicio by datos.collectAsState(null)
            PayRoutineTheme {
                NavegacionPayRoutine(
                    EstadoPerfil(cargando = false, usuario = usuario), inicio, {},
                    categorias = estado,
                    aplicarCambioCategoria = categorias::aplicar,
                    limpiarOperacionCategoria = categorias::limpiarOperacion,
                    registrar = { _, _ -> },
                )
            }
        }
        compose.onNodeWithText("Movimientos").performClick()
        esperarTexto("Compra QA")
        compose.onNodeWithText("Categoría").performClick()
        compose.onNodeWithText("Alimentación").performClick()
        esperarTexto("Compra QA")
        compose.onNodeWithText("Inicio").performClick()
        compose.onNodeWithContentDescription("Ajustes").performClick()
        compose.onNodeWithText("Categorías").performClick()
        esperarTexto("Alimentación")

        val tarjeta = compose.onNodeWithText("Alimentación").performScrollTo()
        val posicionInicial = tarjeta.getUnclippedBoundsInRoot().left
        tarjeta.performTouchInput {
            down(centerLeft)
            moveBy(Offset(32.dp.toPx(), 0f))
        }
        assertTrue(tarjeta.getUnclippedBoundsInRoot().left > posicionInicial)
        tarjeta.performTouchInput { up() }
        assertEquals(posicionInicial, tarjeta.getUnclippedBoundsInRoot().left)

        tarjeta.performTouchInput { swipeRight() }
        val editar = compose.onNodeWithContentDescription("Editar").assertIsDisplayed()
        val eliminar = compose.onNodeWithContentDescription("Eliminar").assertIsDisplayed()
        compose.onNodeWithText("Editar").assertDoesNotExist()
        compose.onNodeWithText("Eliminar").assertDoesNotExist()
        assertTrue(eliminar.getUnclippedBoundsInRoot().left < editar.getUnclippedBoundsInRoot().left)
        editar.performClick()
        compose.onNodeWithText("Icono · Automático").performClick()
        compose.onNodeWithText("Etiqueta").performClick()
        compose.onNode(hasSetTextAction() and hasText("Nombre de la categoría")).performTextReplacement("Despensa QA")
        compose.onNodeWithText("Guardar categoría").performClick()
        compose.waitUntil(10000) { compose.onAllNodesWithText("Editar categoría").fetchSemanticsNodes().isEmpty() }
        esperarTexto("Despensa QA")
        assertEquals(alimentacion.copy(nombre = "Despensa QA", icono = IconoCategoria.Etiqueta),
            runBlocking { repositorio.observarCategorias().first().single { it.id == alimentacion.id } })

        val despensa = compose.onNodeWithText("Despensa QA")
        despensa.performScrollTo().performTouchInput { swipeRight() }
        eliminar.performClick()
        compose.onNodeWithText("Eliminar categoría").assertIsDisplayed()
        compose.onNodeWithText("Sin categoría").assertIsDisplayed()
        compose.onNodeWithText("Cancelar").performClick()
        despensa.assertExists()
        assertEquals(alimentacion.id, runBlocking { repositorio.observarMovimientos().first().single().categoriaId })

        despensa.performTouchInput { swipeRight() }
        eliminar.performClick()
        compose.onNodeWithText("Eliminar").performClick()
        compose.waitUntil(10000) { compose.onAllNodesWithText("Eliminar categoría").fetchSemanticsNodes().isEmpty() }
        despensa.assertDoesNotExist()
        assertNull(runBlocking { repositorio.observarMovimientos().first().single().categoriaId })

        compose.onNodeWithContentDescription("Volver").performClick()
        compose.onNodeWithContentDescription("Volver").performClick()
        compose.onNodeWithText("Movimientos").performClick()
        esperarTexto("Compra QA")
        compose.onNodeWithText("Categoría").assertExists()
        compose.onNodeWithText("Sin categoría ·", substring = true).assertExists()
    }

    @Test
    fun tocarCategoriaAbreMovimientosDelMesActualYFiltraPorId() {
        val fecha = FechaLocal(LocalDate.of(2026, 11, 20), ZoneOffset.UTC)
        val mes = YearMonth.from(fecha.hoy)
        runBlocking {
            repositorio.crearCategoriaPersonalizada("Alimentación", TipoMovimiento.Ingreso)
            val categorias = repositorio.observarCategorias().first()
            val gasto = categorias.single { it.nombre == "Alimentación" && it.tipo == TipoMovimiento.Gasto }
            val ingreso = categorias.single { it.nombre == "Alimentación" && it.tipo == TipoMovimiento.Ingreso }
            val transporte = categorias.single { it.nombre == "Transporte" }
            for ((categoria, fechaMovimiento, nombre) in listOf(
                Triple(gasto, mes.atDay(1), "Compra del mes"),
                Triple(gasto, mes.minusMonths(1).atEndOfMonth(), "Compra del mes anterior"),
                Triple(ingreso, fecha.hoy, "Ingreso con categoría homónima"),
                Triple(transporte, fecha.hoy, "Gasto de otra categoría"),
            )) {
                repositorio.insertar(Movimiento(
                    tipo = categoria.tipo, monto = 5000L, categoriaId = categoria.id, nombre = nombre,
                    fecha = Date.from(fechaMovimiento.atStartOfDay(fecha.zona).toInstant()),
                ))
            }
        }
        val usuario = Usuario("categorias-periodo-prueba", "María Pérez", "Mari")
        val estados = observarEstados()
        val datos = repositorio.observarInicio(flowOf(fecha))
        compose.setContent {
            val estado by estados.collectAsState(EstadoCategorias())
            val inicio by datos.collectAsState(null)
            PayRoutineTheme {
                NavegacionPayRoutine(
                    EstadoPerfil(cargando = false, usuario = usuario), inicio, {},
                    categorias = estado, registrar = { _, _ -> },
                )
            }
        }

        compose.onNodeWithText("Movimientos").performClick()
        esperarTexto("Ingreso con categoría homónima")
        compose.onNodeWithText("Ingresos").performClick()
        compose.onNodeWithText("Categoría").performClick()
        compose.onNodeWithText("Alimentación").performClick()
        compose.onNodeWithContentDescription("Mes anterior").performClick()
        compose.onNodeWithText("Octubre 2026").assertIsDisplayed()
        compose.onNodeWithText("Inicio").performClick()
        compose.onNodeWithContentDescription("Ajustes").performClick()
        compose.onNodeWithText("Categorías").performClick()
        compose.onNode(hasText("Alimentación") and hasClickAction()).performClick()

        esperarTexto("Compra del mes")
        compose.onNodeWithText("Todos").assertIsSelected()
        compose.onNodeWithText("Noviembre 2026").assertIsDisplayed()
        compose.onNodeWithText(rangoEnPantalla(mes.atDay(1), mes.atEndOfMonth())).assertIsDisplayed()
        compose.onNodeWithText("Alimentación").assertExists()
        compose.onNodeWithText("Compra del mes anterior").assertDoesNotExist()
        compose.onNodeWithText("Ingreso con categoría homónima").assertDoesNotExist()
        compose.onNodeWithText("Gasto de otra categoría").assertDoesNotExist()

        compose.onNodeWithText("Alimentación").performClick()
        compose.onNodeWithText("Categorías de gasto").assertExists()
        compose.onNodeWithText("Categorías de ingreso").assertExists()
        compose.onNodeWithText("Alimentación · Gasto").assertDoesNotExist()
        compose.onNodeWithText("Alimentación · Ingreso").assertDoesNotExist()
    }

    private fun observarEstados() = repositorio.observarCategoriasConUso(YearMonth.of(2026, 11), ZoneOffset.UTC).map {
        EstadoCategorias(cargando = false, categorias = it)
    }

    private fun esperarTexto(texto: String) = compose.waitUntil(10000) {
        compose.onAllNodesWithText(texto).fetchSemanticsNodes().isNotEmpty()
    }
}
