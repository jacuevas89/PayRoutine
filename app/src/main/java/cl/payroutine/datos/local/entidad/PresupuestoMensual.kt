package cl.payroutine.datos.local.entidad

import androidx.room.Entity
import androidx.room.ColumnInfo
import androidx.room.ForeignKey
import androidx.room.PrimaryKey
import java.time.YearMonth
import java.time.ZonedDateTime
import java.time.DayOfWeek
import java.time.LocalDate

enum class ModalidadPresupuesto { General, Categorias }

@Entity(primaryKeys = ["anio", "mes"])
data class PresupuestoMensual(
    val anio: Int,
    val mes: Int,
    val modalidad: ModalidadPresupuesto,
    val limiteGeneral: Long? = null,
    val generado: Boolean = false,
    val ingresoReferencia: Long? = null,
)

@Entity(foreignKeys = [
    ForeignKey(entity = Usuario::class, parentColumns = ["id"], childColumns = ["usuarioId"], onDelete = ForeignKey.CASCADE),
])
data class PreferenciasPresupuesto(
    @PrimaryKey val usuarioId: String,
    val configuracionPendiente: Boolean = false,
    val primerMesAutomatico: Int? = null,
    val avisoActivo: Boolean = false,
    val diaAviso: Int = 1,
    val minutoAviso: Int = 20 * 60,
    val ultimoMesAvisado: Int? = null,
    val diaProgramadoAviso: Long? = null,
    @ColumnInfo(defaultValue = "0") val configurarNotificaciones: Boolean = false,
)

internal const val ULTIMO_DIA_MES = 32
internal const val ULTIMO_DIA_ENTRE_SEMANA = 33

internal fun YearMonth.indice(): Int = year * 12 + monthValue - 1

internal fun mesDesdeIndice(indice: Int): YearMonth =
    YearMonth.of(Math.floorDiv(indice, 12), Math.floorMod(indice, 12) + 1)

internal fun PreferenciasPresupuesto.fechaAviso(mes: YearMonth, ahora: ZonedDateTime): ZonedDateTime =
    when (diaAviso) {
        ULTIMO_DIA_MES -> mes.atEndOfMonth()
        ULTIMO_DIA_ENTRE_SEMANA -> mes.atEndOfMonth().let {
            when (it.dayOfWeek) {
                DayOfWeek.SATURDAY -> it.minusDays(1)
                DayOfWeek.SUNDAY -> it.minusDays(2)
                else -> it
            }
        }
        else -> mes.atDay(diaAviso.coerceIn(1, mes.lengthOfMonth()))
    }
        .atTime(minutoAviso / 60, minutoAviso % 60).atZone(ahora.zone)

internal fun PreferenciasPresupuesto.siguienteAviso(
    ahora: ZonedDateTime,
    presupuestoActual: Boolean,
): ZonedDateTime {
    val mes = YearMonth.from(ahora)
    if (presupuestoActual || ultimoMesAvisado == mes.indice()) return fechaAviso(mes.plusMonths(1), ahora)
    val previsto = diaProgramadoAviso?.let(LocalDate::ofEpochDay)
        ?.takeIf { YearMonth.from(it) == mes }
        ?.atTime(minutoAviso / 60, minutoAviso % 60)?.atZone(ahora.zone)
        ?: fechaAviso(mes, ahora)
    val hoy = ahora.toLocalDate()
    return when {
        previsto.isAfter(ahora) -> previsto
        previsto.toLocalDate() == hoy && hoy < mes.atEndOfMonth() -> previsto.plusDays(1)
        else -> fechaAviso(mes.plusMonths(1), ahora)
    }
}
