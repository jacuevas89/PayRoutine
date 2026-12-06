package cl.payroutine

import cl.payroutine.datos.local.EstadoConsejoInicio
import cl.payroutine.datos.local.franjaConsejo

import cl.payroutine.datos.local.entidad.ConsejoAhorro
import cl.payroutine.datos.local.entidad.PreferenciasPresupuesto
import cl.payroutine.datos.local.entidad.ULTIMO_DIA_ENTRE_SEMANA
import cl.payroutine.datos.local.entidad.ULTIMO_DIA_MES
import cl.payroutine.datos.local.entidad.fechaAviso
import cl.payroutine.datos.local.entidad.siguienteAviso
import cl.payroutine.ui.pantallas.consejoDeLaFranja
import java.time.LocalDate
import java.time.YearMonth
import java.time.ZonedDateTime
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Test

class AvisosMensualesYConsejosTest {
    private val tarde = ZonedDateTime.parse("2026-12-04T18:00-03:00[America/Santiago]")
    private val preferencias = PreferenciasPresupuesto("perfil", diaAviso = 4, minutoAviso = 15 * 60)

    @Test
    fun avisoHoySiLaHoraNoPasoYMananaSiTodaviaCorrespondeAlMes() {
        assertEquals(tarde.withHour(15), preferencias.siguienteAviso(tarde.withHour(12), false))
        assertEquals(tarde.plusDays(1).withHour(15), preferencias.siguienteAviso(tarde, false))
        assertEquals(LocalDate.of(2027, 1, 4), preferencias.siguienteAviso(tarde.plusDays(1), false).toLocalDate())
        assertEquals(LocalDate.of(2027, 1, 4), preferencias.siguienteAviso(tarde.withHour(12), true).toLocalDate())
        val reprogramado = preferencias.copy(diaProgramadoAviso = tarde.plusDays(1).toLocalDate().toEpochDay())
        assertEquals(tarde.plusDays(1).withHour(15), reprogramado.siguienteAviso(tarde.plusDays(1).withHour(10), false))
    }

    @Test
    fun respetaDiasValidosFebreroYLunesAViernes() {
        val bisiesto = YearMonth.of(2028, 2)
        val comun = YearMonth.of(2027, 2)
        for (dia in listOf(4, 28, 29, 30, 31)) {
            assertEquals(minOf(dia, 29), preferencias.copy(diaAviso = dia).fechaAviso(bisiesto, tarde).dayOfMonth)
            assertEquals(minOf(dia, 28), preferencias.copy(diaAviso = dia).fechaAviso(comun, tarde).dayOfMonth)
        }
        assertEquals(28, preferencias.copy(diaAviso = ULTIMO_DIA_MES).fechaAviso(comun, tarde).dayOfMonth)
        assertEquals(26, preferencias.copy(diaAviso = ULTIMO_DIA_ENTRE_SEMANA).fechaAviso(comun, tarde).dayOfMonth)
        assertEquals(29, preferencias.copy(diaAviso = ULTIMO_DIA_ENTRE_SEMANA).fechaAviso(bisiesto, tarde).dayOfMonth)
    }

    @Test
    fun consejoEsEstableHastaElMediodiaYLaMedianoche() {
        val consejos = (1..4).map { ConsejoAhorro(it.toString(), "Consejo $it", "Detalle", it) }
        val manana = tarde.withHour(0)
        val primero = consejoDeLaFranja(consejos, manana)
        assertEquals(primero, consejoDeLaFranja(consejos, manana.withHour(11).withMinute(59)))
        val segundo = consejoDeLaFranja(consejos, manana.withHour(12))
        assertNotEquals(primero, segundo)
        assertEquals(segundo, consejoDeLaFranja(consejos, manana.withHour(23).withMinute(59)))
        assertNotEquals(segundo, consejoDeLaFranja(consejos, manana.plusDays(1)))
    }

    @Test
    fun reabrirCambiaElConsejoDescartadoYConservaLaRotacion() {
        val consejos = (1..4).map { ConsejoAhorro(it.toString(), "Consejo $it", "Detalle", it) }
        val manana = tarde.withHour(10)
        val anterior = requireNotNull(consejoDeLaFranja(consejos, manana))
        val estado = EstadoConsejoInicio(anterior.id, franjaConsejo(manana))
        val reemplazo = consejoDeLaFranja(consejos, manana, estado)
        assertNotEquals(anterior, reemplazo)
        assertEquals(reemplazo, consejoDeLaFranja(consejos, manana.plusHours(1), estado))
        val mediodia = manana.withHour(12)
        assertNotEquals(reemplazo, consejoDeLaFranja(consejos, mediodia, estado))
        assertEquals(consejoDeLaFranja(consejos, mediodia), consejoDeLaFranja(consejos, mediodia, estado))
    }
}
