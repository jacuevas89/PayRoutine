package cl.payroutine.viewmodel

import cl.payroutine.datos.local.dao.PagoConCategoria
import java.io.Serializable
import java.time.LocalDate
import java.time.YearMonth
import java.time.ZoneId

internal sealed interface PeriodoPagos : Serializable {
    data object Todos : PeriodoPagos
    data object Futuros : PeriodoPagos
    data class Mes(val valor: YearMonth) : PeriodoPagos
    data class Anio(val valor: Int) : PeriodoPagos

    fun incluye(dia: LocalDate, hoy: LocalDate): Boolean = when (this) {
        Todos -> true
        Futuros -> dia >= hoy
        is Mes -> YearMonth.from(dia) == valor
        is Anio -> dia.year == valor
    }
}

internal data class ObligacionEnPagos(
    val principal: PagoConCategoria,
    val vencimientos: List<PagoConCategoria>,
) {
    val esDeuda = vencimientos.size > 1
    val nombre = principal.nombreObligacion ?: principal.pago.descripcion
    val realizadas = vencimientos.count { it.pago.pagado }
    val pendiente = vencimientos.filterNot { it.pago.pagado }
        .minWithOrNull(compareBy({ it.pago.fechaVencimiento }, { it.pago.id }))
    val montoTotal = vencimientos.sumOf { it.pago.monto.toBigDecimal() }
}

internal data class PagosDelPeriodo(
    val pendientes: List<PagoConCategoria>,
    val pagados: List<PagoRealizado>,
    val obligaciones: List<ObligacionEnPagos>,
)

internal fun EstadoPagos.enPeriodo(periodo: PeriodoPagos, fecha: FechaLocal): PagosDelPeriodo {
    fun incluye(fila: PagoConCategoria) = periodo.incluye(fila.diaDelRegistro(fecha.zona), fecha.hoy)
    return PagosDelPeriodo(
        pendientes.filter { incluye(it) }.sortedWith(compareBy({ it.pago.fechaVencimiento }, { it.pago.id })),
        realizados(fecha.zona).filter { periodo.incluye(it.fechaPago, fecha.hoy) },
        obligaciones.filter { obligacion -> obligacion.vencimientos.any { incluye(it) } },
    )
}

internal fun PagoConCategoria.diaDelRegistro(zona: ZoneId): LocalDate =
    fechaPago?.toInstant()?.atZone(zona)?.toLocalDate() ?: diaVencimiento(zona)

internal fun PagoConCategoria.diaVencimiento(zona: ZoneId): LocalDate =
    pago.fechaVencimiento.toInstant().atZone(zona).toLocalDate()
