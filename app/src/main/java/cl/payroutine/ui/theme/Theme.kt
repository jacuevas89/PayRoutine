package cl.payroutine.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.ui.graphics.Color
import cl.payroutine.datos.local.PatronFondoInicio
import cl.payroutine.datos.local.TemaVisual

private val ColoresClaros = lightColorScheme(
    primary = PaletaClara.verdeMarca,
    onPrimary = Color.White,
    secondary = PaletaClara.azulNoche,
    onSecondary = Color.White,
    background = PaletaClara.fondo,
    onBackground = PaletaClara.texto,
    surface = Color.White,
    onSurface = PaletaClara.texto,
    onSurfaceVariant = PaletaClara.textoSecundario,
    outline = PaletaClara.borde,
    error = PaletaClara.rojoGasto,
)

private val ColoresOscuros = with(PaletaOscura) {
    darkColorScheme(
        primary = verdeMarca,
        onPrimary = fondo,
        primaryContainer = fondoMarca,
        onPrimaryContainer = verdeMarca,
        inversePrimary = textoSobreAzul,
        secondary = azulNoche,
        onSecondary = fondo,
        secondaryContainer = textoSobreAzul,
        onSecondaryContainer = texto,
        tertiary = naranjaAlerta,
        onTertiary = fondo,
        tertiaryContainer = fondoAlerta,
        onTertiaryContainer = naranjaAlerta,
        background = fondo,
        onBackground = texto,
        surface = superficie,
        onSurface = texto,
        surfaceTint = superficie,
        surfaceVariant = fondoSelector,
        onSurfaceVariant = textoSecundario,
        inverseSurface = texto,
        inverseOnSurface = fondo,
        error = rojoGasto,
        onError = fondo,
        errorContainer = fondoGasto,
        onErrorContainer = rojoGasto,
        outline = textoSecundario,
        outlineVariant = borde,
        scrim = fondo,
        surfaceBright = superficie,
        surfaceDim = fondo,
        surfaceContainer = superficie,
        surfaceContainerLow = superficie,
        surfaceContainerLowest = fondo,
        surfaceContainerHigh = superficie,
        surfaceContainerHighest = superficie,
        primaryFixed = verdeMarca,
        primaryFixedDim = verdeMarca,
        onPrimaryFixed = fondo,
        onPrimaryFixedVariant = fondo,
        secondaryFixed = azulNoche,
        secondaryFixedDim = azulNoche,
        onSecondaryFixed = fondo,
        onSecondaryFixedVariant = fondo,
        tertiaryFixed = naranjaAlerta,
        tertiaryFixedDim = naranjaAlerta,
        onTertiaryFixed = fondo,
        onTertiaryFixedVariant = fondo,
    )
}

internal val LocalPatronFondoInicio = compositionLocalOf { PatronFondoInicio.predeterminado }

@Composable
internal fun PayRoutineTheme(
    tema: TemaVisual = TemaVisual.Claro,
    patronFondoInicio: PatronFondoInicio = PatronFondoInicio.predeterminado,
    content: @Composable () -> Unit,
) {
    val oscuro = tema == TemaVisual.Oscuro
    CompositionLocalProvider(
        LocalPaleta provides if (oscuro) PaletaOscura else PaletaClara,
        LocalPatronFondoInicio provides patronFondoInicio,
    ) {
        MaterialTheme(
            colorScheme = if (oscuro) ColoresOscuros else ColoresClaros,
            typography = Typography,
            content = content,
        )
    }
}
