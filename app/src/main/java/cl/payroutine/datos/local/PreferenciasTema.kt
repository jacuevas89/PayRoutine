package cl.payroutine.datos.local

import android.content.Context
import androidx.core.content.edit
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow

internal enum class TemaVisual { Claro, Oscuro }

internal class PreferenciasTema(contexto: Context, nombre: String = "apariencia_payroutine") {
    private val preferencias = contexto.getSharedPreferences(nombre, Context.MODE_PRIVATE)
    private val temaGuardado = preferencias.getString(CLAVE_TEMA, null)
    private val estado = MutableStateFlow(TemaVisual.entries.firstOrNull { it.name == temaGuardado } ?: TemaVisual.Claro)
    val tema = estado.asStateFlow()

    fun seleccionar(tema: TemaVisual) {
        preferencias.edit { putString(CLAVE_TEMA, tema.name) }
        estado.value = tema
    }

    fun restablecer() {
        preferencias.edit { remove(CLAVE_TEMA) }
        estado.value = TemaVisual.Claro
    }

    private companion object {
        const val CLAVE_TEMA = "tema"
    }
}
