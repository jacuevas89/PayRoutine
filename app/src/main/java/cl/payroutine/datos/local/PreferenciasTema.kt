package cl.payroutine.datos.local

import android.content.Context
import androidx.core.content.edit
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
        }
        estado.value = TemaVisual.Claro
        estadoPatron.value = PatronFondoInicio.predeterminado
    }

    private companion object {
        const val CLAVE_TEMA = "tema"
        const val CLAVE_PATRON = "patron_fondo_inicio"
    }
}
