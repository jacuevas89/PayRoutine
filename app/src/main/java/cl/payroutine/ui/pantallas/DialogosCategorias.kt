package cl.payroutine.ui.pantallas

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.unit.dp
import cl.payroutine.datos.local.dao.CategoriaConUso
import cl.payroutine.datos.local.entidad.IconoCategoria
import cl.payroutine.datos.local.entidad.TipoMovimiento
import cl.payroutine.ui.theme.RojoGasto
import cl.payroutine.ui.theme.Texto
import cl.payroutine.ui.theme.TextoSecundario
import cl.payroutine.viewmodel.EstadoOperacionCategoria

@Composable
internal fun FormularioCategoria(
    fila: CategoriaConUso?,
    tipoInicial: TipoMovimiento,
    categorias: List<CategoriaConUso>,
    operacion: EstadoOperacionCategoria,
    limpiarOperacion: () -> Unit,
    cerrar: () -> Unit,
    guardar: (String, TipoMovimiento, IconoCategoria?, Int?) -> Unit,
) {
    val categoria = fila?.categoria
    var nombre by rememberSaveable(categoria?.id) { mutableStateOf(categoria?.nombre.orEmpty()) }
    var tipo by rememberSaveable(categoria?.id) { mutableStateOf(categoria?.tipo ?: tipoInicial) }
    var icono by rememberSaveable(categoria?.id) { mutableStateOf(categoria?.icono) }
    var destinoId by rememberSaveable(categoria?.id) { mutableStateOf<Int?>(null) }
    val cambiaTipo = categoria != null && tipo != categoria.tipo
    val habilitado = operacion.permiteCambios()
    val duplicada = operacion == EstadoOperacionCategoria.Duplicada

    AlertDialog(
        onDismissRequest = { if (habilitado) cerrar() },
        title = { Text(if (categoria == null) "Nueva categoría" else "Editar categoría") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Segmentos(listOf("Gasto", "Ingreso"), if (tipo == TipoMovimiento.Gasto) 0 else 1) {
                    if (habilitado) {
                        tipo = if (it == 0) TipoMovimiento.Gasto else TipoMovimiento.Ingreso
                        destinoId = null
                        limpiarOperacion()
                    }
                }
                OutlinedTextField(
                    value = nombre,
                    onValueChange = {
                        nombre = it
                        limpiarOperacion()
                    },
                    label = { Text("Nombre de la categoría") },
                    singleLine = true,
                    enabled = habilitado,
                    modifier = Modifier.fillMaxWidth(),
                    keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
                    isError = duplicada,
                    supportingText = if (duplicada) ({ Text("Ya existe una categoría con ese nombre para este tipo.") }) else null,
                )
                if (categoria != null) {
                    SelectorIconoCategoria(icono, habilitado) {
                        icono = it
                        limpiarOperacion()
                    }
                }
                if (fila != null && cambiaTipo) {
                    if (fila.cantidadMovimientos > 0) Text("Los movimientos asociados conservarán su tipo original.")
                    ReasignacionCategoria(fila, categorias, destinoId, habilitado) {
                        destinoId = it
                        limpiarOperacion()
                    }
                }
                ErrorOperacionCategoria(operacion)
            }
        },
        confirmButton = {
            TextButton(
                enabled = habilitado && nombre.isNotBlank(),
                onClick = { guardar(nombre, tipo, icono, destinoId.takeIf { cambiaTipo }) },
            ) { Text(if (operacion == EstadoOperacionCategoria.Guardando) "Guardando…" else "Guardar categoría") }
        },
        dismissButton = { TextButton(enabled = habilitado, onClick = cerrar) { Text("Cancelar") } },
    )
}

@Composable
internal fun DialogoEliminarCategoria(
    fila: CategoriaConUso,
    categorias: List<CategoriaConUso>,
    operacion: EstadoOperacionCategoria,
    limpiarOperacion: () -> Unit,
    cerrar: () -> Unit,
    eliminar: (Int?) -> Unit,
) {
    var destinoId by rememberSaveable(fila.categoria.id) { mutableStateOf<Int?>(null) }
    val habilitado = operacion.permiteCambios()
    AlertDialog(
        onDismissRequest = { if (habilitado) cerrar() },
        title = { Text("Eliminar categoría") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text("Se eliminará «${fila.categoria.nombre}» de forma permanente.")
                ReasignacionCategoria(fila, categorias, destinoId, habilitado) {
                    destinoId = it
                    limpiarOperacion()
                }
                ErrorOperacionCategoria(operacion)
            }
        },
        confirmButton = {
            TextButton(enabled = habilitado, onClick = { eliminar(destinoId) }) {
                Text(if (operacion == EstadoOperacionCategoria.Guardando) "Eliminando…" else "Eliminar", color = RojoGasto)
            }
        },
        dismissButton = { TextButton(enabled = habilitado, onClick = cerrar) { Text("Cancelar") } },
    )
}

@Composable
private fun SelectorIconoCategoria(icono: IconoCategoria?, habilitado: Boolean, cambiar: (IconoCategoria?) -> Unit) {
    var abierto by remember { mutableStateOf(false) }
    Box {
        OutlinedButton(enabled = habilitado, onClick = { abierto = true }, modifier = Modifier.fillMaxWidth()) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                Icono(icono?.recurso ?: "tag", TextoSecundario)
                Text("Icono · ${icono?.etiqueta ?: "Automático"}", Modifier.weight(1f))
                Icono("down", TextoSecundario)
            }
        }
        DropdownMenu(expanded = abierto && habilitado, onDismissRequest = { abierto = false }) {
            DropdownMenuItem(text = { Text("Automático") }, onClick = { abierto = false; cambiar(null) })
            IconoCategoria.entries.forEach { opcion ->
                DropdownMenuItem(
                    text = { Text(opcion.etiqueta) },
                    leadingIcon = { Icono(opcion.recurso, Texto) },
                    onClick = {
                        abierto = false
                        cambiar(opcion)
                    },
                )
            }
        }
    }
}

@Composable
private fun ReasignacionCategoria(
    fila: CategoriaConUso,
    categorias: List<CategoriaConUso>,
    destinoId: Int?,
    habilitado: Boolean,
    cambiar: (Int?) -> Unit,
) {
    val origen = fila.categoria
    val movimientos = fila.cantidadMovimientos
    val obligaciones = fila.cantidadObligaciones
    if (movimientos > 0 || obligaciones > 0) {
        val usos = buildList {
            if (movimientos > 0) add(if (movimientos == 1) "1 movimiento" else "$movimientos movimientos")
            if (obligaciones > 0) add(if (obligaciones == 1) "1 pago o deuda" else "$obligaciones pagos o deudas")
        }.joinToString(" y ")
        Text("Se conservarán los registros asociados ($usos).")
        Etiqueta("Categoría para esos registros")
        val alternativas = categorias.map { it.categoria }.filter { it.id != origen.id && it.tipo == origen.tipo }
        var abierto by remember { mutableStateOf(false) }
        Box {
            OutlinedButton(
                enabled = habilitado && alternativas.isNotEmpty(),
                onClick = { abierto = true },
                modifier = Modifier.fillMaxWidth(),
            ) {
                Text(alternativas.find { it.id == destinoId }?.nombre ?: "Sin categoría", Modifier.weight(1f))
                if (alternativas.isNotEmpty()) Icono("down", TextoSecundario)
            }
            DropdownMenu(expanded = abierto && habilitado, onDismissRequest = { abierto = false }) {
                DropdownMenuItem(text = { Text("Sin categoría") }, onClick = { abierto = false; cambiar(null) })
                alternativas.forEach { alternativa ->
                    DropdownMenuItem(
                        text = { Text(alternativa.nombre) },
                        onClick = {
                            abierto = false
                            cambiar(alternativa.id)
                        },
                    )
                }
            }
        }
    }
    if (fila.cantidadLimites > 0) Text("Los límites de presupuesto quedarán en «Sin categoría» y conservarán su monto y período.")
}

@Composable
private fun ErrorOperacionCategoria(operacion: EstadoOperacionCategoria) {
    if (operacion is EstadoOperacionCategoria.Error) Etiqueta(operacion.mensaje, RojoGasto)
}

private fun EstadoOperacionCategoria.permiteCambios() =
    this != EstadoOperacionCategoria.Guardando && this != EstadoOperacionCategoria.Completada
