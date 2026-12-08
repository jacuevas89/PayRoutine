package cl.payroutine.ui.pantallas

import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.Alignment
import androidx.compose.ui.composed
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import cl.payroutine.ui.theme.RojoGasto
import cl.payroutine.ui.theme.VerdeMarca
import kotlin.math.abs

internal fun Modifier.deslizarHorizontal(
    avanzar: (() -> Unit)?,
    regresar: (() -> Unit)?,
    protegerBordes: Boolean = false,
): Modifier {
    if (avanzar == null && regresar == null) return this
    return composed {
        val avanzarActual by rememberUpdatedState(avanzar)
        val regresarActual by rememberUpdatedState(regresar)
        pointerInput(avanzar != null, regresar != null, protegerBordes) {
        awaitEachGesture {
            val inicio = awaitFirstDown(requireUnconsumed = false)
            val borde = 24.dp.toPx()
            if (protegerBordes && (inicio.position.x < borde || inicio.position.x > size.width - borde)) {
                return@awaitEachGesture
            }
            var accion: (() -> Unit)? = null
            var distancia = 0f
            var izquierda = false
            do {
                val evento = awaitPointerEvent()
                if (evento.changes.count { it.pressed } > 1) return@awaitEachGesture
                val cambio = evento.changes.firstOrNull { it.id == inicio.id } ?: return@awaitEachGesture
                if (cambio.isConsumed) return@awaitEachGesture
                val delta = cambio.position - inicio.position
                if (accion == null) {
                    val umbral = viewConfiguration.touchSlop
                    if (abs(delta.y) >= umbral && abs(delta.y) >= abs(delta.x)) return@awaitEachGesture
                    if (abs(delta.x) < umbral) continue
                    izquierda = delta.x < 0
                    accion = (if (izquierda) avanzarActual else regresarActual) ?: return@awaitEachGesture
                }
                cambio.consume()
                distancia = if (izquierda) -delta.x else delta.x
            } while (cambio.pressed)
            if (distancia >= 40.dp.toPx()) accion?.invoke()
        }
        }
    }
}

@Composable
internal fun TarjetaConAcciones(
    editar: (() -> Unit)?,
    eliminar: (() -> Unit)?,
    accionesJuntas: Boolean = false,
    contenido: @Composable () -> Unit,
) {
    if (editar == null && eliminar == null) {
        contenido()
        return
    }
    var lado by rememberSaveable { mutableIntStateOf(0) }
    val editarActual by rememberUpdatedState(editar)
    val eliminarActual by rememberUpdatedState(eliminar)
    val mostrarIzquierda by rememberUpdatedState<() -> Unit>({ lado = if (lado == 1) 0 else -1 })
    val mostrarDerecha by rememberUpdatedState<() -> Unit>({ lado = if (lado == -1) 0 else 1 })
    val juntas = accionesJuntas && editar != null && eliminar != null
    val anchoAccion = 104.dp
    val espacio = if (juntas) anchoAccion * 2 else anchoAccion
    val accionesAccesibles = if (juntas) Modifier.semantics {
        customActions = listOf(
            CustomAccessibilityAction("Eliminar") { lado = 0; eliminarActual?.invoke(); true },
            CustomAccessibilityAction("Editar") { lado = 0; editarActual?.invoke(); true },
        )
    } else Modifier
    Box(
        Modifier.fillMaxWidth().deslizarHorizontal(
            avanzar = mostrarIzquierda.takeIf { lado == 1 || (!juntas && eliminar != null) },
            regresar = mostrarDerecha.takeIf { editar != null || lado == -1 },
        ).clipToBounds().then(accionesAccesibles),
    ) {
        if (lado != 0) {
            Row(Modifier.align(if (lado == 1) Alignment.CenterStart else Alignment.CenterEnd)) {
                if (eliminar != null && (juntas || lado == -1)) {
                    TextButton(onClick = { lado = 0; eliminarActual?.invoke() }, modifier = Modifier.width(anchoAccion)) {
                        Icon(Icons.Default.Delete, null, tint = RojoGasto)
                        Text("Eliminar", color = RojoGasto)
                    }
                }
                if (editar != null && lado == 1) {
                    TextButton(onClick = { lado = 0; editarActual?.invoke() }, modifier = Modifier.width(anchoAccion)) {
                        Icon(Icons.Default.Edit, null, tint = VerdeMarca)
                        Text("Editar", color = VerdeMarca)
                    }
                }
            }
        }
        Box(Modifier.fillMaxWidth().offset(x = espacio * lado)) { contenido() }
    }
}
