package cl.payroutine.ui.pantallas

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.disabled
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import cl.payroutine.datos.local.PatronFondoInicio
import cl.payroutine.datos.local.TemaVisual
import cl.payroutine.ui.theme.*

@Composable
internal fun PantallaAjustes(
    apodo: String,
    nombreCompleto: String,
    volver: () -> Unit,
    editarPerfil: () -> Unit,
    verCategorias: () -> Unit,
    verRecordatorios: () -> Unit,
    verConsejos: () -> Unit,
    verDatosYPrivacidad: () -> Unit,
    cambiarApariencia: (TemaVisual, PatronFondoInicio) -> Unit,
    mostrarConsejos: Boolean,
    cambiarVisibilidadConsejos: (Boolean) -> Unit,
) {
    var elegirTema by rememberSaveable { mutableStateOf(false) }
    val temaActual = TemaActual
    val patronActual = LocalPatronFondoInicio.current
    Column(Modifier.fillMaxSize()) {
        Cabecera("Ajustes", volver)
        Cuerpo(Modifier.weight(1f), espacio = 10) {
            Tarjeta(Modifier.fillMaxWidth()) {
                Row(horizontalArrangement = Arrangement.spacedBy(14.dp), verticalAlignment = Alignment.CenterVertically) {
                    Box(Modifier.size(56.dp).background(VerdeMarca, CircleShape), contentAlignment = Alignment.Center) {
                        Cifra(apodo.take(1).uppercase(), TextoSobreAcento, 24)
                    }
                    Column(Modifier.weight(1f)) {
                        Cifra(apodo, tamano = 17)
                        Etiqueta(nombreCompleto)
                        Etiqueta("Tus datos se guardan en este teléfono")
                        Enlace("Editar perfil", editarPerfil)
                    }
                }
            }
            FilaAjustes("Categorías", "tag", VerdeMarca, FondoMarca, alPulsar = verCategorias)
            FilaAjustes("Recordatorios", "bell", NaranjaAlerta, FondoAlerta, alPulsar = verRecordatorios)
            FilaAjustes("Consejos de ahorro", "bulb", AzulNoche, FondoSelector, alPulsar = verConsejos)
            Tarjeta(Modifier.fillMaxWidth(), relleno = 12) {
                Row(Modifier.fillMaxWidth().toggleable(mostrarConsejos, role = Role.Switch,
                    onValueChange = cambiarVisibilidadConsejos), verticalAlignment = Alignment.CenterVertically) {
                    Destacado("Mostrar consejos en Inicio", modifier = Modifier.weight(1f))
                    Switch(checked = mostrarConsejos, onCheckedChange = null)
                }
            }
            FilaAjustes("Moneda", "coin", VerdeMarca, FondoMarca, "Peso chileno (CLP)")
            FilaAjustes("Tema", "moon", AzulNoche, FondoSelector, temaActual.name) { elegirTema = true }
            FilaAjustes("Datos y privacidad", "list", AzulNoche, FondoSelector, alPulsar = verDatosYPrivacidad)
            Etiqueta("PayRoutine · Versión 1.0 (prototipo)")
        }
    }

    if (elegirTema) {
        var temaElegido by rememberSaveable { mutableStateOf(temaActual) }
        var patronElegido by rememberSaveable { mutableStateOf(patronActual) }
        AlertDialog(
            onDismissRequest = { elegirTema = false },
            title = { Text("Tema") },
            text = {
                Column(Modifier.verticalScroll(rememberScrollState())) {
                    Column(Modifier.selectableGroup()) {
                        TemaVisual.entries.forEach { tema ->
                            OpcionDeApariencia(tema.name, tema == temaElegido, alElegir = { temaElegido = tema })
                        }
                    }
                    HorizontalDivider(Modifier.padding(vertical = 8.dp), color = Borde)
                    Text("Patrón de Inicio", modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp))
                    Column(Modifier.selectableGroup()) {
                        PatronFondoInicio.entries.forEach { patron ->
                            OpcionDeApariencia(
                                patron.name,
                                patron == patronElegido,
                                alElegir = { patronElegido = patron },
                            ) {
                                val forma = RoundedCornerShape(8.dp)
                                Spacer(
                                    Modifier.size(width = 68.dp, height = 38.dp)
                                        .clip(forma)
                                        .background(Fondo)
                                        .border(1.dp, Borde, forma)
                                        .patronDeInicio(patron, TintePatronInicio),
                                )
                            }
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    cambiarApariencia(temaElegido, patronElegido)
                    elegirTema = false
                }) { Text("Aceptar") }
            },
            dismissButton = { TextButton(onClick = { elegirTema = false }) { Text("Cancelar") } },
        )
    }
}

@Composable
private fun OpcionDeApariencia(
    nombre: String,
    seleccionada: Boolean,
    alElegir: () -> Unit,
    muestra: (@Composable () -> Unit)? = null,
) {
    Row(
        Modifier.fillMaxWidth().heightIn(min = 48.dp)
            .selectable(seleccionada, role = Role.RadioButton, onClick = alElegir)
            .padding(horizontal = 8.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        RadioButton(selected = seleccionada, onClick = null)
        Text(nombre, Modifier.weight(1f))
        muestra?.invoke()
    }
}

@Composable
internal fun FilaAjustes(
    titulo: String,
    icono: String,
    color: Color,
    fondo: Color,
    detalle: String? = null,
    habilitada: Boolean = true,
    colorTitulo: Color = Texto,
    alPulsar: (() -> Unit)? = null,
) {
    val estado = if (habilitada) Modifier else Modifier.semantics(mergeDescendants = true) { disabled() }
    Tarjeta(Modifier.fillMaxWidth().then(estado), relleno = 12, alPulsar = alPulsar.takeIf { habilitada }) {
        Row(
            Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Insignia(icono, color, fondo)
            Column(Modifier.weight(1f)) {
                Destacado(titulo, if (habilitada) colorTitulo else TextoSecundario)
                if (!habilitada && detalle != null) Etiqueta(detalle)
            }
            if (habilitada && detalle != null) Etiqueta(detalle)
            if (habilitada && alPulsar != null) Icono("next", TextoSecundario, Modifier.size(16.dp))
        }
    }
}
