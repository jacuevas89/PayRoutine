package cl.payroutine.ui.theme

import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import cl.payroutine.datos.local.TemaVisual

@Immutable
internal data class PaletaPayRoutine(
    val tema: TemaVisual,
    val azulNoche: Color,
    val verdeMarca: Color,
    val fondo: Color,
    val texto: Color,
    val textoSecundario: Color,
    val borde: Color,
    val fondoSelector: Color,
    val verdeIngreso: Color,
    val fondoIngreso: Color,
    val rojoGasto: Color,
    val fondoGasto: Color,
    val naranjaAlerta: Color,
    val fondoAlerta: Color,
    val fondoMarca: Color,
    val textoSobreAzul: Color,
) {
    val superficie: Color get() = if (tema == TemaVisual.Oscuro) fondoSelector else Color.White
    val textoSobreAcento: Color get() = if (tema == TemaVisual.Oscuro) fondo else Color.White
}

internal val PaletaClara = PaletaPayRoutine(
    tema = TemaVisual.Claro,
    azulNoche = Color(0xFF1B2A4A),
    verdeMarca = Color(0xFF0F9D8A),
    fondo = Color(0xFFF4F6FA),
    texto = Color(0xFF111827),
    textoSecundario = Color(0xFF6B7280),
    borde = Color(0xFFE3E7EE),
    fondoSelector = Color(0xFFE8ECF5),
    verdeIngreso = Color(0xFF16A34A),
    fondoIngreso = Color(0xFFDCF5E4),
    rojoGasto = Color(0xFFC8102E),
    fondoGasto = Color(0xFFFBE3E7),
    naranjaAlerta = Color(0xFFD97706),
    fondoAlerta = Color(0xFFFDF0D9),
    fondoMarca = Color(0xFFE0F5F1),
    textoSobreAzul = Color(0xFFCCD3E1),
)

internal val PaletaOscura = PaletaPayRoutine(
    tema = TemaVisual.Oscuro,
    azulNoche = Color(0xFF9C90C1),
    verdeMarca = Color(0xFFD5B3D3),
    fondo = Color(0xFF171717),
    texto = Color(0xFFF3F1F7),
    textoSecundario = Color(0xFFB8B6C5),
    borde = Color(0xFF4B4954),
    fondoSelector = Color(0xFF2E2E2E),
    verdeIngreso = Color(0xFF79DF9D),
    fondoIngreso = Color(0xFF18392C),
    rojoGasto = Color(0xFFFF8FA0),
    fondoGasto = Color(0xFF45232C),
    naranjaAlerta = Color(0xFFFFD84D),
    fondoAlerta = Color(0xFF3D3213),
    fondoMarca = Color(0xFF17383A),
    textoSobreAzul = Color(0xFF3D3158),
)

internal val LocalPaleta = staticCompositionLocalOf { PaletaClara }

internal val TemaActual: TemaVisual
    @Composable @ReadOnlyComposable get() = LocalPaleta.current.tema
internal val Superficie: Color
    @Composable @ReadOnlyComposable get() = LocalPaleta.current.superficie
internal val TextoSobreAcento: Color
    @Composable @ReadOnlyComposable get() = LocalPaleta.current.textoSobreAcento

internal val AzulNoche: Color
    @Composable @ReadOnlyComposable get() = LocalPaleta.current.azulNoche
internal val VerdeMarca: Color
    @Composable @ReadOnlyComposable get() = LocalPaleta.current.verdeMarca
internal val Fondo: Color
    @Composable @ReadOnlyComposable get() = LocalPaleta.current.fondo
internal val Texto: Color
    @Composable @ReadOnlyComposable get() = LocalPaleta.current.texto
internal val TextoSecundario: Color
    @Composable @ReadOnlyComposable get() = LocalPaleta.current.textoSecundario
internal val Borde: Color
    @Composable @ReadOnlyComposable get() = LocalPaleta.current.borde
internal val FondoSelector: Color
    @Composable @ReadOnlyComposable get() = LocalPaleta.current.fondoSelector
internal val VerdeIngreso: Color
    @Composable @ReadOnlyComposable get() = LocalPaleta.current.verdeIngreso
internal val FondoIngreso: Color
    @Composable @ReadOnlyComposable get() = LocalPaleta.current.fondoIngreso
internal val RojoGasto: Color
    @Composable @ReadOnlyComposable get() = LocalPaleta.current.rojoGasto
internal val FondoGasto: Color
    @Composable @ReadOnlyComposable get() = LocalPaleta.current.fondoGasto
internal val NaranjaAlerta: Color
    @Composable @ReadOnlyComposable get() = LocalPaleta.current.naranjaAlerta
internal val FondoAlerta: Color
    @Composable @ReadOnlyComposable get() = LocalPaleta.current.fondoAlerta
internal val FondoMarca: Color
    @Composable @ReadOnlyComposable get() = LocalPaleta.current.fondoMarca

// El texto pequeño sobre el lavanda necesita el contraste del gris carbón.
internal val TextoSobreAzul: Color
    @Composable @ReadOnlyComposable get() = LocalPaleta.current.let {
        if (it.tema == TemaVisual.Oscuro) it.textoSobreAcento else it.textoSobreAzul
    }
