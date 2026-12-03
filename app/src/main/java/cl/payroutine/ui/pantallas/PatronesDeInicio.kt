package cl.payroutine.ui.pantallas

import androidx.compose.runtime.Composable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.unit.dp
import cl.payroutine.datos.local.PatronFondoInicio
import cl.payroutine.datos.local.TemaVisual
import cl.payroutine.ui.theme.AzulNoche
import cl.payroutine.ui.theme.TemaActual

internal val TintePatronInicio: Color
    @Composable @ReadOnlyComposable get() = AzulNoche.copy(
        alpha = if (TemaActual == TemaVisual.Oscuro) 0.68f else 0.34f,
    )

internal fun Modifier.patronDeInicio(patron: PatronFondoInicio, tinte: Color): Modifier = drawWithCache {
    val ancho = minOf(size.width, 560.dp.toPx())
    val alto = minOf(size.height, ancho * 0.66f)
    val base = size.height
    val trazo = Stroke(width = maxOf(0.55.dp.toPx(), ancho * 0.0018f))
    val curvas = if (patron == PatronFondoInicio.Curvas) {
        List(11) { indice -> curvaDeInicio(ancho, alto, base, 0.22f + 0.078f * indice) }
    } else emptyList()
    val tintaCurvas = Brush.linearGradient(
        colors = listOf(tinte.copy(alpha = tinte.alpha * 0.62f), tinte.copy(alpha = 0f)),
        start = Offset(ancho * 0.08f, base - alto * 0.12f),
        end = Offset(ancho * 0.98f, base - alto * 0.92f),
    )

    onDrawBehind {
        clipRect {
            when (patron) {
                PatronFondoInicio.Puntos -> dibujarPuntos(ancho, alto, base, tinte)
                PatronFondoInicio.Figuras -> dibujarFiguras(ancho, alto, base, tinte, trazo)
                PatronFondoInicio.Curvas -> curvas.forEach { drawPath(it, tintaCurvas, style = trazo) }
            }
        }
    }
}

private fun DrawScope.dibujarPuntos(ancho: Float, alto: Float, base: Float, tinte: Color) {
    for (fila in 0..7) {
        val intensidadVertical = 1f - fila / 8f
        for (columna in 0..13) {
            val intensidad = intensidadVertical * (1f - columna / 14f)
            drawCircle(
                color = tinte.copy(alpha = tinte.alpha * 0.86f * intensidad),
                radius = ancho * (0.0036f + 0.0034f * intensidad),
                center = Offset(ancho * (0.04f + columna * 0.055f), base - alto * (0.08f + fila * 0.087f)),
            )
        }
    }
}

private fun DrawScope.dibujarFiguras(ancho: Float, alto: Float, base: Float, tinte: Color, trazo: Stroke) {
    val circuloIzquierdo = Offset(-ancho * 0.045f, base - alto * 0.44f)
    val relleno = tinte.copy(alpha = tinte.alpha * 0.16f)
    val contorno = tinte.copy(alpha = tinte.alpha * 0.40f)
    drawCircle(relleno, ancho * 0.36f, circuloIzquierdo)
    drawCircle(contorno, ancho * 0.36f, circuloIzquierdo, style = trazo)
    drawCircle(tinte.copy(alpha = tinte.alpha * 0.24f), ancho * 0.30f, Offset(ancho * 0.35f, base - alto * 0.10f))

    val capsula = Size(ancho * 0.52f, alto * 0.25f)
    val centro = Offset(ancho * 0.74f, base - alto * 0.42f)
    val esquina = CornerRadius(capsula.height / 2)
    val posicion = Offset(centro.x - capsula.width / 2, centro.y - capsula.height / 2)
    rotate(-43f, pivot = centro) {
        drawRoundRect(relleno, posicion, capsula, esquina)
        drawRoundRect(contorno, posicion, capsula, esquina, style = trazo)
    }
}

private fun curvaDeInicio(ancho: Float, alto: Float, base: Float, escala: Float): Path {
    val x = ancho * escala
    val y = alto * escala
    return Path().apply {
        moveTo(-0.12f * x, base - 0.80f * y)
        cubicTo(0.12f * x, base - 1.04f * y, 0.26f * x, base - 0.98f * y, 0.32f * x, base - 0.69f * y)
        cubicTo(0.40f * x, base - 0.38f * y, 0.55f * x, base - 0.68f * y, 0.69f * x, base - 0.60f * y)
        cubicTo(0.95f * x, base - 0.48f * y, 0.97f * x, base - 0.20f * y, 0.73f * x, base + 0.08f * y)
    }
}
