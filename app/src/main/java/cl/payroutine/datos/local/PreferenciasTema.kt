package cl.payroutine.datos.local

import android.content.Context
import androidx.core.content.edit
import java.time.ZonedDateTime
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow

internal enum class TemaVisual { Claro, Oscuro }

internal data class EstadoConsejoInicio(
    val descartado: String? = null,
    val franjaReapertura: Long? = null,
) {
    val oculto get() = descartado != null && franjaReapertura == null
}

internal fun franjaConsejo(ahora: ZonedDateTime): Long =
    ahora.toLocalDate().toEpochDay() * 2 + if (ahora.hour < 12) 0 else 1

internal enum class PatronFondoInicio {
    Puntos, Figuras, Curvas;

    companion object {
        val predeterminado = Curvas
    }
}

internal class PreferenciasTema(contexto: Context, nombre: String = "apariencia_payroutine") {
    private val preferencias = contexto.getSharedPreferences(nombre, Context.MODE_PRIVATE)
    private val temaGuardado = preferencias.getString(CLAVE_TEMA, null)
    private val estado = MutableStateFlow(TemaVisual.entries.firstOrNull { it.name == temaGuardado } ?: TemaVisual.Claro)
    val tema = estado.asStateFlow()

    private val patronGuardado = preferencias.getString(CLAVE_PATRON, null)
    private val estadoPatron = MutableStateFlow(
        PatronFondoInicio.entries.firstOrNull { it.name == patronGuardado } ?: PatronFondoInicio.predeterminado,
    )
    val patronFondo = estadoPatron.asStateFlow()
    private val estadoConsejos = MutableStateFlow(preferencias.getBoolean(CLAVE_CONSEJOS, true))
    val mostrarConsejos = estadoConsejos.asStateFlow()
    private val estadoTarjeta = MutableStateFlow(
        EstadoConsejoInicio(
            preferencias.getString(CLAVE_CONSEJO_DESCARTADO, null),
            preferencias.getLong(CLAVE_REAPERTURA_CONSEJO, Long.MIN_VALUE).takeUnless { it == Long.MIN_VALUE },
        ),
    )
    val tarjetaConsejo = estadoTarjeta.asStateFlow()

    fun descartarConsejo(id: String) {
        preferencias.edit {
            putString(CLAVE_CONSEJO_DESCARTADO, id)
            remove(CLAVE_REAPERTURA_CONSEJO)
        }
        estadoTarjeta.value = EstadoConsejoInicio(descartado = id)
    }

    fun reabrirConsejo(ahora: ZonedDateTime = ZonedDateTime.now()) {
        val estado = estadoTarjeta.value
        if (!estado.oculto) return
        val franja = franjaConsejo(ahora)
        preferencias.edit { putLong(CLAVE_REAPERTURA_CONSEJO, franja) }
        estadoTarjeta.value = estado.copy(franjaReapertura = franja)
    }

    fun mostrarConsejos(mostrar: Boolean) {
        preferencias.edit { putBoolean(CLAVE_CONSEJOS, mostrar) }
        estadoConsejos.value = mostrar
    }

    fun seleccionar(tema: TemaVisual) {
        preferencias.edit { putString(CLAVE_TEMA, tema.name) }
        estado.value = tema
    }

    fun seleccionarPatron(patron: PatronFondoInicio) {
        preferencias.edit { putString(CLAVE_PATRON, patron.name) }
        estadoPatron.value = patron
    }

    fun restablecer() {
        preferencias.edit {
            remove(CLAVE_TEMA)
            remove(CLAVE_PATRON)
            remove(CLAVE_CONSEJOS)
            remove(CLAVE_CONSEJO_DESCARTADO)
            remove(CLAVE_REAPERTURA_CONSEJO)
        }
        estado.value = TemaVisual.Claro
        estadoPatron.value = PatronFondoInicio.predeterminado
        estadoConsejos.value = true
        estadoTarjeta.value = EstadoConsejoInicio()
    }

    private companion object {
        const val CLAVE_TEMA = "tema"
        const val CLAVE_PATRON = "patron_fondo_inicio"
        const val CLAVE_CONSEJOS = "mostrar_consejos_inicio"
        const val CLAVE_CONSEJO_DESCARTADO = "consejo_inicio_descartado"
        const val CLAVE_REAPERTURA_CONSEJO = "consejo_inicio_franja_reapertura"
    }
}
