package cl.payroutine.ui.pantallas

import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.ui.Modifier
import cl.payroutine.ui.theme.FondoIngreso
import cl.payroutine.ui.theme.VerdeIngreso
import cl.payroutine.viewmodel.PagoRealizado
import cl.payroutine.viewmodel.PeriodoPagos

internal fun LazyListScope.historialPagos(
    pagos: List<PagoRealizado>,
    periodo: PeriodoPagos,
    verGasto: (Int) -> Unit,
) {
    item {
        Tarjeta(Modifier.fillMaxWidth()) {
            Etiqueta("Total pagado")
            Cifra(montoEnPantalla(pagos.sumOf { it.fila.pago.monto.toBigDecimal() }), VerdeIngreso, 24)
            val cantidad = pagos.size
            Etiqueta(if (cantidad == 1) "1 pago realizado" else "$cantidad pagos realizados")
        }
    }
    if (pagos.isEmpty()) item { Etiqueta("No hay pagos registrados en este período.") }
    itemsPorMes(pagos, periodo, fechaDe = { it.fechaPago }, id = { it.movimientoId }) { realizado ->
        FilaTarjeta(
            nombre = realizado.descripcion,
            detalle = "Pagado el ${fechaEnPantalla(realizado.fechaPago)}" +
                if (realizado.categoria == null) " · Sin categoría" else "",
            monto = montoEnPantalla(realizado.fila.pago.monto),
            icono = "check", colorIcono = VerdeIngreso, fondoIcono = FondoIngreso,
        ) { verGasto(realizado.movimientoId) }
    }
}
