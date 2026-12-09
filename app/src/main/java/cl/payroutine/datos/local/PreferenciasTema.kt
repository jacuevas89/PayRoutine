package cl.payroutine.datos.local

import android.content.Context
import androidx.core.content.edit
import java.time.LocalDate
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow

internal enum class TemaVisual { Claro, Oscuro }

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
    @Synchronized
    fun registrarPresentacionDeConsejo(fecha: LocalDate): Boolean {
        val dia = fecha.toEpochDay()
        if (!estadoConsejos.value || preferencias.getLong(CLAVE_DIA_CONSEJO, Long.MIN_VALUE) == dia) return false
        preferencias.edit { putLong(CLAVE_DIA_CONSEJO, dia) }
        return true
    }

    fun mostrarConsejos(mostrar: Boolean) {
        preferencias.edit { putBoolean(CLAVE_CONSEJOS, mostrar) }
        estadoConsejos.value = mostrar
    }

    fun seleccionarApariencia(tema: TemaVisual, patron: PatronFondoInicio) {
        preferencias.edit {
            putString(CLAVE_TEMA, tema.name)
            putString(CLAVE_PATRON, patron.name)
        }
        estado.value = tema
        estadoPatron.value = patron
    }

    fun restablecer() {
        preferencias.edit {
            remove(CLAVE_TEMA)
            remove(CLAVE_PATRON)
            remove(CLAVE_CONSEJOS)
            remove(CLAVE_DIA_CONSEJO)
        }
        estado.value = TemaVisual.Claro
        estadoPatron.value = PatronFondoInicio.predeterminado
        estadoConsejos.value = true
    }

    private companion object {
        const val CLAVE_TEMA = "tema"
        const val CLAVE_PATRON = "patron_fondo_inicio"
        const val CLAVE_CONSEJOS = "mostrar_consejos_inicio"
        const val CLAVE_DIA_CONSEJO = "consejo_inicio_dia_mostrado"
    }
}
