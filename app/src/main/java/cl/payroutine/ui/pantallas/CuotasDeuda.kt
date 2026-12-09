package cl.payroutine.ui.pantallas

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.selection.toggleable
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Checkbox
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import cl.payroutine.datos.local.dao.PagoConCategoria
import cl.payroutine.ui.theme.FondoIngreso
import cl.payroutine.ui.theme.FondoMarca
import cl.payroutine.ui.theme.Superficie
import cl.payroutine.ui.theme.VerdeIngreso
import cl.payroutine.viewmodel.FechaLocal

internal enum class SelectorCuotas { Elegir, PagarEnOrden }

@Composable
internal fun DialogoSeleccionCuotas(
    pendientes: List<PagoConCategoria>,
    fecha: FechaLocal,
    modo: SelectorCuotas,
    cerrar: () -> Unit,
    elegir: (List<Int>) -> Unit,
) {
    val enLote = modo == SelectorCuotas.PagarEnOrden
    val ids = pendientes.map { it.pago.id }
    var elegidos by rememberSaveable { mutableStateOf(intArrayOf()) }
    val seleccion = elegidos.toList().takeIf { it == ids.take(it.size) }.orEmpty()
    AlertDialog(
        onDismissRequest = cerrar,
        title = { Text(if (enLote) "Seleccionar cuotas pendientes" else "Elegir cuota") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                if (enLote) Etiqueta("Al elegir una cuota, también se seleccionan las pendientes anteriores.")
                if (pendientes.isEmpty()) Etiqueta("Ya no quedan cuotas pendientes.")
                LazyColumn(Modifier.heightIn(max = 320.dp)) {
                    itemsIndexed(pendientes, key = { _, fila -> fila.pago.id }) { indice, fila ->
                        val titulo = fila.pago.etiquetaCuota()
                        val fechaYMontos = "${fechaEnPantalla(fila.diaVencimiento(fecha))} · ${montoEnPantalla(fila.pago.monto)}"
                        if (enLote) {
                            val marcada = indice < seleccion.size
                            Row(
                                Modifier.fillMaxWidth()
                                    .toggleable(marcada, role = Role.Checkbox) { marcar ->
                                        elegidos = ids.take(if (marcar) indice + 1 else indice).toIntArray()
                                    }.padding(vertical = 10.dp),
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Checkbox(checked = marcada, onCheckedChange = null)
                                Column {
                                    Destacado(titulo)
                                    Etiqueta(fechaYMontos)
                                }
                            }
                        } else {
                            TextButton(onClick = { elegir(listOf(fila.pago.id)) }, modifier = Modifier.fillMaxWidth()) {
                                Column(Modifier.fillMaxWidth()) {
                                    Destacado(titulo)
                                    Etiqueta(fechaYMontos)
                                }
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            if (enLote) TextButton(onClick = { elegir(seleccion) }, enabled = seleccion.isNotEmpty()) {
                Text("Pagar cuotas")
            }
        },
        dismissButton = { TextButton(onClick = cerrar) { Text("Cancelar") } },
    )
}

@Composable
internal fun TarjetaCuotaPagada(
    cuota: PagoConCategoria,
    fecha: FechaLocal,
    seleccionando: Boolean,
    marcada: Boolean,
    abrir: () -> Unit,
    marcar: (Boolean) -> Unit,
) {
    val pago = cuota.pago
    val dia = cuota.fechaPago?.toInstant()?.atZone(fecha.zona)?.toLocalDate()
    val detalle = if (dia != null) "Pagado el ${fechaEnPantalla(dia)}" else "Registrada como pagada"
    val tarjeta = Modifier.fillMaxWidth().then(
        if (seleccionando && pago.movimientoId != null) Modifier.toggleable(marcada, role = Role.Checkbox, onValueChange = marcar)
        else Modifier,
    )
    Tarjeta(tarjeta, color = if (marcada) FondoMarca else Superficie, relleno = 12, alPulsar = abrir.takeUnless { seleccionando }) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Box(Modifier.weight(1f)) {
                FilaDato(pago.etiquetaCuota(), detalle, montoEnPantalla(pago.monto), "check", VerdeIngreso, FondoIngreso)
            }
            if (seleccionando && pago.movimientoId != null) Checkbox(checked = marcada, onCheckedChange = null)
        }
    }
}

@Composable
internal fun PantallaCuotaHistorica(fila: PagoConCategoria?, fecha: FechaLocal, cargando: Boolean, irAPago: () -> Unit, volver: () -> Unit) {
    Column(Modifier.fillMaxSize()) {
        Cabecera("Detalle de pago realizado", volver)
        Cuerpo(Modifier.weight(1f), espacio = 14) {
            if (fila == null) {
                Etiqueta(if (cargando) "Cargando pago…" else "El pago ya no está disponible.")
            } else {
                Tarjeta(Modifier.fillMaxWidth()) {
                    Destacado(fila.pago.descripcion)
                    Cifra(montoEnPantalla(fila.pago.monto))
                    Etiqueta("Vencía el ${fechaEnPantalla(fila.diaVencimiento(fecha))}")
                    Etiqueta("Cuota registrada como pagada al crear la deuda.")
                }
                if (!fila.obligacionEliminada) {
                    OutlinedButton(onClick = irAPago, modifier = Modifier.fillMaxWidth()) { Text("Ir a pago") }
                }
            }
        }
    }
}
