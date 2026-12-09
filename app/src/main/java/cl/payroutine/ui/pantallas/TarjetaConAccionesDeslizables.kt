package cl.payroutine.ui.pantallas

import androidx.compose.animation.core.animate
import androidx.compose.animation.core.tween
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.awaitHorizontalTouchSlopOrCancellation
import androidx.compose.foundation.gestures.horizontalDrag
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.absoluteOffset
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.AbsoluteAlignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChange
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import cl.payroutine.R
import cl.payroutine.ui.theme.RojoGasto
import cl.payroutine.ui.theme.VerdeMarca
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlin.math.roundToInt

internal enum class TipoAccionDeslizable(val descripcion: String) {
    Eliminar("Eliminar"),
    DeshacerPago("Deshacer pago"),
    Editar("Editar"),
}

internal data class AccionDeslizable(val tipo: TipoAccionDeslizable, val ejecutar: () -> Unit)

@Composable
internal fun TarjetaConAccionesDeslizables(
    acciones: List<AccionDeslizable>,
    contenido: @Composable () -> Unit,
) {
    if (acciones.isEmpty()) {
        contenido()
        return
    }
    val tamanoAccion = 48.dp
    val apertura = with(LocalDensity.current) { acciones.size * tamanoAccion.roundToPx().toFloat() }
    var abierta by rememberSaveable { mutableStateOf(false) }
    var desplazamiento by remember(apertura) { mutableFloatStateOf(if (abierta) apertura else 0f) }
    val mostrarAcciones by remember(apertura) { derivedStateOf { desplazamiento > 0f } }
    val accionesHabilitadas by remember(apertura) { derivedStateOf { desplazamiento >= apertura - 0.5f } }
    var animacion by remember { mutableStateOf<Job?>(null) }
    val alcance = rememberCoroutineScope()

    fun ajustar(abrir: Boolean) {
        abierta = abrir
        animacion?.cancel()
        animacion = alcance.launch {
            animate(desplazamiento, if (abrir) apertura else 0f, animationSpec = tween(durationMillis = 180)) { valor, _ ->
                desplazamiento = valor
            }
        }
    }

    fun ejecutar(accion: AccionDeslizable) {
        ajustar(false)
        accion.ejecutar()
    }

    Box(
        Modifier.fillMaxWidth().clipToBounds().pointerInput(apertura) {
            awaitEachGesture {
                val inicio = awaitFirstDown(requireUnconsumed = false)
                val paso = awaitHorizontalTouchSlopOrCancellation(inicio.id) { cambio, exceso ->
                    if (exceso > 0f || desplazamiento > 0f) {
                        animacion?.cancel()
                        desplazamiento = (desplazamiento + cambio.position.x - inicio.position.x).coerceIn(0f, apertura)
                        cambio.consume()
                    }
                } ?: return@awaitEachGesture
                val termino = horizontalDrag(paso.id) { cambio ->
                    desplazamiento = (desplazamiento + cambio.positionChange().x).coerceIn(0f, apertura)
                    cambio.consume()
                }
                ajustar(if (termino) desplazamiento >= apertura / 2f else abierta)
            }
        }.semantics {
            customActions = acciones.map { accion ->
                CustomAccessibilityAction(accion.tipo.descripcion) {
                    ejecutar(accion)
                    true
                }
            }
        },
    ) {
        if (mostrarAcciones) {
            acciones.forEachIndexed { indice, accion ->
                IconButton(
                    onClick = { ejecutar(accion) },
                    modifier = Modifier.align(AbsoluteAlignment.CenterLeft)
                        .absoluteOffset(x = tamanoAccion * indice).size(tamanoAccion),
                    enabled = accionesHabilitadas,
                ) {
                    when (accion.tipo) {
                        TipoAccionDeslizable.Eliminar -> Icon(Icons.Default.Delete, accion.tipo.descripcion, tint = RojoGasto)
                        TipoAccionDeslizable.DeshacerPago -> Icon(
                            painterResource(R.drawable.icono_deshacer), accion.tipo.descripcion, tint = RojoGasto,
                        )
                        TipoAccionDeslizable.Editar -> Icon(Icons.Default.Edit, accion.tipo.descripcion, tint = VerdeMarca)
                    }
                }
            }
        }
        Box(Modifier.fillMaxWidth().absoluteOffset { IntOffset(desplazamiento.roundToInt(), 0) }) { contenido() }
    }
}
