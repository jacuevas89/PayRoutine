package cl.payroutine

import cl.payroutine.datos.local.dao.PagoConCategoria
import cl.payroutine.datos.local.entidad.PagoPendiente
import cl.payroutine.viewmodel.EstadoPagos
import cl.payroutine.viewmodel.FechaLocal
import cl.payroutine.viewmodel.PeriodoPagos
import cl.payroutine.viewmodel.enPeriodo
import java.time.LocalDate
import java.time.YearMonth
import java.time.ZoneOffset
import java.util.Date
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class FiltroPagosTest {
    private val fecha = FechaLocal(LocalDate.of(2027, 1, 10), ZoneOffset.UTC)
    private val enero = YearMonth.from(fecha.hoy)
    private val cuotas = listOf(
        fila(1, enero.atDay(5), realizada = enero.minusMonths(1).atEndOfMonth(), deuda = 9, numero = 1),
        fila(2, enero.atDay(14), deuda = 9, numero = 2),
    )
    private val archivado = fila(5, enero.minusMonths(1).atDay(20), realizada = enero.atDay(3), eliminada = true)
    private val filas = listOf(fila(4, enero.minusMonths(1).atDay(18)), archivado, cuotas[1], fila(3, enero.plusMonths(1).atDay(1)), cuotas[0])
    private val estado = EstadoPagos(cargando = false, pagos = filas)

    @Test
    fun utilizaVencimientoParaPendientesYFechaEfectivaParaElHistorial() {
        val pagosDeEnero = estado.enPeriodo(PeriodoPagos.Mes(enero), fecha)
        assertEquals(listOf(2), pagosDeEnero.pendientes.map { it.pago.id })
        assertEquals(listOf(5), pagosDeEnero.pagados.map { it.fila.pago.id })
        assertEquals(listOf(1), pagosDeEnero.obligaciones.map { it.principal.pago.id })
        val pagosDe2026 = estado.enPeriodo(PeriodoPagos.Anio(2026), fecha)
        assertEquals(listOf(4), pagosDe2026.pendientes.map { it.pago.id })
        assertEquals(listOf(1), pagosDe2026.pagados.map { it.fila.pago.id })
        assertEquals(listOf(1, 4), pagosDe2026.obligaciones.map { it.principal.pago.id })
    }

    @Test
    fun agrupaLasDeudasEnOrdenDeCreacionYFiltraLosProximosVencimientos() {
        val todos = estado.enPeriodo(PeriodoPagos.Todos, fecha)
        assertEquals(listOf(1, 3, 4), todos.obligaciones.map { it.principal.pago.id })
        assertEquals(setOf(1, 2), todos.obligaciones.first().vencimientos.map { it.pago.id }.toSet())
        assertEquals(listOf(5, 1), todos.pagados.map { it.fila.pago.id })
        val futuros = estado.enPeriodo(PeriodoPagos.Futuros, fecha)
        assertEquals(listOf(2, 3), futuros.pendientes.map { it.pago.id })
        assertEquals(listOf(1, 3), futuros.obligaciones.map { it.principal.pago.id })
        assertTrue(futuros.pagados.isEmpty())
    }

    private fun fila(id: Int, vence: LocalDate, realizada: LocalDate? = null, deuda: Int? = null, numero: Int? = null,
        eliminada: Boolean = false): PagoConCategoria = PagoConCategoria(
        PagoPendiente(
            id = id, descripcion = "Pago $id", monto = 1000L, fechaVencimiento = aFecha(vence),
            esCuota = deuda != null, cuotaActual = numero, totalCuotas = 2.takeIf { deuda != null },
            pagado = realizada != null, obligacionId = deuda, movimientoId = (id + 100).takeIf { realizada != null },
        ), null, fechaPago = realizada?.let(::aFecha), obligacionEliminada = eliminada,
    )

    private fun aFecha(dia: LocalDate): Date = Date.from(dia.atStartOfDay(fecha.zona).toInstant())
}
