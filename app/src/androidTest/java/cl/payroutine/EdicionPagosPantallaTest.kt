package cl.payroutine

import androidx.activity.ComponentActivity
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.test.ext.junit.runners.AndroidJUnit4
import cl.payroutine.datos.local.dao.PagoConCategoria
import cl.payroutine.datos.local.entidad.PagoPendiente
import cl.payroutine.datos.repositorio.EdicionDeuda
import cl.payroutine.datos.repositorio.EliminacionPago
import cl.payroutine.ui.pantallas.PantallaDetallePago
import cl.payroutine.ui.pantallas.PantallaEditarPago
import cl.payroutine.ui.pantallas.montoEnPantalla
import cl.payroutine.ui.theme.PayRoutineTheme
import cl.payroutine.viewmodel.EstadoCategorias
import cl.payroutine.viewmodel.EstadoOperacionPago
import cl.payroutine.viewmodel.EstadoPagos
import cl.payroutine.viewmodel.FechaLocal
import java.time.LocalDate
import java.time.YearMonth
import java.time.ZoneOffset
import java.util.Date
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class EdicionPagosPantallaTest {
    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()

    private val fecha = FechaLocal(LocalDate.of(2026, 12, 8), ZoneOffset.UTC)
    private val estado = EstadoPagos(cargando = false, pagos = (1..5).map { numero ->
        PagoConCategoria(
            PagoPendiente(
                id = numero, descripcion = "Equipo · Cuota $numero de 5", monto = 10000,
                fechaVencimiento = fecha.hoy.plusMonths(numero.toLong()).aFecha(), esCuota = true,
                cuotaActual = numero, totalCuotas = 5, pagado = numero <= 2, obligacionId = 1,
                movimientoId = (100 + numero).takeIf { numero <= 2 },
            ),
            nombreCategoria = null, nombreObligacion = "Equipo",
            fechaPago = fecha.hoy.minusMonths(numero.toLong()).aFecha().takeIf { numero <= 2 },
        )
    })

    @Test
    fun previsualizaElSaldoConservadoYLosCambiosRetroactivosEnLosMesesOriginales() {
        var planGuardado: EdicionDeuda? = null
        compose.setContent {
            PayRoutineTheme {
                PantallaEditarPago(estado, 1, EstadoCategorias(cargando = false), {}, fecha, EstadoOperacionPago(),
                    editarPago = { _, _ -> }, editarDeuda = { planGuardado = it }, limpiarOperacion = {}, volver = {})
            }
        }
        compose.onNodeWithText("Monto total").performTextReplacement("80000")
        compose.onNodeWithText("Conservar pagadas").performScrollTo().assertIsSelected()
        compose.onNodeWithText("Revisar cambios").performClick()
        compose.onNodeWithText("Saldo pendiente · ${montoEnPantalla(60000)}").assertIsDisplayed()
        compose.onNodeWithText("Cambios en gastos por mes").assertDoesNotExist()
        compose.activityRule.scenario.onActivity { it.onBackPressedDispatcher.onBackPressed() }
        compose.onNodeWithText("Recalcular pagadas").performScrollTo().performClick()
        compose.onNodeWithText("Revisar cambios").performClick()
        compose.onNodeWithText("Cambios en gastos por mes").assertIsDisplayed()
        compose.onNodeWithText("Octubre 2026 · +${montoEnPantalla(6000)}").assertIsDisplayed()
        compose.onNodeWithText("Noviembre 2026 · +${montoEnPantalla(6000)}").assertIsDisplayed()
        compose.onNodeWithText("Guardar cambios").performClick()
        assertEquals(mapOf(YearMonth.of(2026, 10) to 6000L, YearMonth.of(2026, 11) to 6000L), planGuardado?.cambiosPorMes)
    }

    @Test
    fun eliminarDeudaConservaElHistorialPorDefectoYPermiteElegirDeshacer() {
        var decision: EliminacionPago? = null
        compose.setContent {
            PayRoutineTheme {
                PantallaDetallePago(estado, 3, fecha, {}, EstadoOperacionPago(),
                    pagar = { _, _, _ -> }, deshacer = { _, _ -> }, limpiarOperacion = {}, editar = {},
                    eliminar = { _, opcion -> decision = opcion }, volver = {})
            }
        }
        compose.onNodeWithText("Eliminar deuda").performClick()
        compose.onNodeWithText("Conservar los pagos realizados").assertIsSelected()
        compose.onNodeWithText("Deshacer los pagos y eliminar sus gastos del historial").performClick()
        compose.onNodeWithText("Eliminar", substring = false).performClick()
        assertEquals(EliminacionPago.DeshacerPagos, decision)
    }

    @Test
    fun permiteElegirUnaCuotaOPagarElTramoInicialDeLasPendientes() {
        var individual = emptyList<Int>()
        var lote = emptyList<Int>()
        compose.setContent {
            PayRoutineTheme {
                PantallaDetallePago(estado, 4, fecha, {}, EstadoOperacionPago(),
                    pagar = { ids, _, _ -> individual = ids }, deshacer = { _, _ -> }, limpiarOperacion = {}, editar = {},
                    eliminar = { _, _ -> }, pagarCuotasEnOrden = { _, ids, _, _ -> lote = ids }, volver = {})
            }
        }
        val lista = compose.onNode(hasScrollToIndexAction())
        lista.performScrollToNode(hasText("Cuota 3 de 5"))
        compose.onNodeWithText("Cuota 3 de 5").assertIsDisplayed()
        compose.onNodeWithText("Elegir cuota").performClick()
        compose.onNodeWithText("Cuota 4 de 5").performClick()
        compose.onNodeWithText("Pagar cuota").performClick()
        compose.onNodeWithText("Confirmar").performClick()
        assertEquals(listOf(4), individual)
        compose.onNodeWithText("Cancelar").performClick()

        compose.onNodeWithText("Mostrar todas").performClick()
        compose.onNodeWithText("Cuota 5 de 5").performClick()
        compose.onNodeWithText("Cuota 3 de 5").assertIsOn()
        compose.onNodeWithText("Cuota 5 de 5").performClick().assertIsOff()
        compose.onNodeWithText("Pagar cuotas").performClick()
        compose.onNodeWithText("Confirmar pagos").assertIsDisplayed()
        compose.onNodeWithText("Confirmar").performClick()
        assertEquals(listOf(3, 4), lote)
    }

    @Test
    fun despliegaCuotasPagadasAbreElGastoYConfirmaElDeshacerMultiple() {
        var gasto: Int? = null
        var deshechas = emptyList<Pair<Int, Int>>()
        compose.setContent {
            PayRoutineTheme {
                PantallaDetallePago(estado, 3, fecha, {}, EstadoOperacionPago(),
                    pagar = { _, _, _ -> }, deshacer = { _, _ -> }, limpiarOperacion = {}, editar = {},
                    eliminar = { _, _ -> }, verGasto = { gasto = it }, deshacerCuotas = { _, pagos -> deshechas = pagos },
                    volver = {})
            }
        }
        val lista = compose.onNode(hasScrollToIndexAction())
        lista.performScrollToNode(hasText("Cuotas pagadas"))
        compose.onNodeWithText("Cuota 1 de 5").assertDoesNotExist()
        compose.onNodeWithText("Mostrar cuotas pagadas").performClick()
        lista.performScrollToNode(hasText("Cuota 1 de 5"))
        compose.onNodeWithText("Cuota 1 de 5").performClick()
        assertEquals(101, gasto)
        lista.performScrollToNode(hasText("Seleccionar pagos"))
        compose.onNodeWithText("Seleccionar pagos").performClick()
        compose.onNodeWithText("Deshacer pagos").assertIsNotEnabled()
        for (numero in 1..2) {
            lista.performScrollToNode(hasText("Cuota $numero de 5"))
            compose.onNodeWithText("Cuota $numero de 5").performClick().assertIsOn()
        }
        lista.performScrollToNode(hasText("Deshacer pagos"))
        compose.onNodeWithText("Deshacer pagos").performClick()
        compose.onNodeWithText("¿Deshacer pagos?").assertIsDisplayed()
        assertEquals(emptyList<Pair<Int, Int>>(), deshechas)
        compose.onNode(hasText("Deshacer pagos") and hasAnyAncestor(isDialog())).performClick()
        assertEquals(listOf(1 to 101, 2 to 102), deshechas)
    }

    private fun LocalDate.aFecha(): Date = Date.from(atStartOfDay(fecha.zona).toInstant())
}
