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

    private fun LocalDate.aFecha(): Date = Date.from(atStartOfDay(fecha.zona).toInstant())
}
