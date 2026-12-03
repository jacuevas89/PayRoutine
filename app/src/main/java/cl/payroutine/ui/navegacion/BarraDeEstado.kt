package cl.payroutine.ui.navegacion

import android.app.Activity
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.platform.LocalContext
import androidx.core.view.WindowCompat
import cl.payroutine.ui.theme.Superficie

@Composable
internal fun AjustarBarraDeEstado(fondo: Color, fondoNavegacion: Color = Superficie) {
    val actividad = LocalContext.current as? Activity
    SideEffect {
        actividad?.window?.let { ventana ->
            val barras = WindowCompat.getInsetsController(ventana, ventana.decorView)
            barras.isAppearanceLightStatusBars = fondo.luminance() > 0.179f
            barras.isAppearanceLightNavigationBars = fondoNavegacion.luminance() > 0.179f
        }
    }
}
