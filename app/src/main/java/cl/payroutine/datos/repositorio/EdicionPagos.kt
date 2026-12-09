package cl.payroutine.datos.repositorio

import cl.payroutine.datos.local.dao.PagoConCategoria
import java.time.LocalDate
import java.time.YearMonth
import java.time.ZoneId

internal enum class EliminacionPago { SinPagos, ConservarPagos, DeshacerPagos }

internal data class ReprogramacionCuotas(
    val cantidadTotal: Int,
    val primerVencimiento: LocalDate,
    val periodicidad: PeriodicidadCuotas,
)

internal data class CuotaEditada(
    val numero: Int,
    val original: PagoConCategoria?,
    val monto: Long,
    val vencimiento: LocalDate,
) {
    val pagada: Boolean get() = original?.pago?.pagado == true
}

internal data class EdicionDeuda(
    val nombre: String,
    val categoriaId: Int?,
    val originales: List<PagoConCategoria>,
    val cuotas: List<CuotaEditada>,
    val cambiosPorMes: Map<YearMonth, Long>,
) {
    val abonado: Long get() = cuotas.filter { it.pagada }.sumOf { it.monto }
    val saldo: Long get() = cuotas.filterNot { it.pagada }.sumOf { it.monto }
}

internal fun prepararEdicionDeuda(
    originales: List<PagoConCategoria>,
    nombre: String,
    categoriaId: Int?,
    montoTotal: Long,
    retroactiva: Boolean,
    reprogramacion: ReprogramacionCuotas?,
    zona: ZoneId,
): EdicionDeuda {
    require(nombre.isNotBlank()) { "Ingresa el nombre del pago." }
    require(montoTotal in 1..MONTO_MAXIMO_EXACTO) { "Ingresa un monto total válido." }
    val porNumero = originales.associateBy { it.pago.cuotaActual }
    val numerosOriginales = 1..originales.size
    require(originales.size >= 2 && porNumero.keys == numerosOriginales.toSet() &&
        originales.all { it.pago.esCuota && !it.obligacionEliminada }) {
        "El cronograma de esta deuda ya no está disponible."
    }

    val pagadas = originales.filter { it.pago.pagado }
    val cantidad = reprogramacion?.cantidadTotal ?: originales.size
    require(cantidad >= 2 && cantidad >= (pagadas.maxOfOrNull { requireNotNull(it.pago.cuotaActual) } ?: 0)) {
        "La cantidad total debe incluir al menos dos cuotas y conservar la numeración de las cuotas pagadas."
    }
    val cantidadPendientes = cantidad - pagadas.size
    if (reprogramacion != null && cantidadPendientes > 0) {
        require(reprogramacion.primerVencimiento.year in aniosCronograma &&
            reprogramacion.periodicidad.vencimiento(reprogramacion.primerVencimiento, cantidadPendientes - 1).year in aniosCronograma) {
            "El cronograma debe quedar entre ${aniosCronograma.first} y ${aniosCronograma.last}."
        }
    }
    val montoCambio = originales.sumOf { it.pago.monto.toBigInteger() } != montoTotal.toBigInteger()
    val recalcular = montoCambio || cantidad != originales.size || retroactiva
    val abonadoOriginal = pagadas.sumOf { it.pago.monto.toBigInteger() }
    val porRepartir = if (retroactiva) montoTotal.toBigInteger() else montoTotal.toBigInteger() - abonadoOriginal
    val cantidadReparto = if (retroactiva) cantidad else cantidadPendientes
    val montoRepartible = if (recalcular) {
        require(cantidadReparto > 0 || porRepartir.signum() == 0) {
            "Para cambiar el monto de una deuda saldada, elige recalcular las cuotas pagadas."
        }
        require(porRepartir in cantidadReparto.toBigInteger()..MONTO_MAXIMO_EXACTO.toBigInteger()) {
            "El total debe cubrir los pagos realizados y al menos $1 por cada cuota pendiente."
        }
        porRepartir.toLong()
    } else 0L

    var indicePendiente = 0
    var indiceReparto = 0
    val cuotas = (1..cantidad).map { numero ->
        val original = porNumero[numero]
        val pagada = original?.pago?.pagado == true
        val fechaOriginal = original?.pago?.fechaVencimiento?.toInstant()?.atZone(zona)?.toLocalDate()
        val vencimiento = if (reprogramacion != null && !pagada) {
            reprogramacion.periodicidad.vencimiento(reprogramacion.primerVencimiento, indicePendiente++)
        } else requireNotNull(fechaOriginal)
        val monto = if (recalcular && (retroactiva || !pagada)) {
            indiceReparto++
            montoRepartible / cantidadReparto + if (indiceReparto == cantidadReparto) montoRepartible % cantidadReparto else 0L
        } else requireNotNull(original).pago.monto
        CuotaEditada(numero, original, monto, vencimiento)
    }
    if (reprogramacion != null) {
        require(cuotas.zipWithNext().all { (a, b) -> a.vencimiento <= b.vencimiento }) {
            "Ajusta las fechas pendientes para mantener el cronograma en orden con las cuotas ya pagadas."
        }
    }
    val cambios = sortedMapOf<YearMonth, Long>()
    for (cuota in cuotas) {
        val original = cuota.original ?: continue
        val fechaPago = original.fechaPago ?: continue
        if (!cuota.pagada || cuota.monto == original.pago.monto) continue
        val mes = YearMonth.from(fechaPago.toInstant().atZone(zona))
        cambios[mes] = cambios.getOrDefault(mes, 0L) + cuota.monto - original.pago.monto
    }
    return EdicionDeuda(nombre.trim(), categoriaId, originales, cuotas, cambios)
}
