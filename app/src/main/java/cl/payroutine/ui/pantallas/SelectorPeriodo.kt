package cl.payroutine.ui.pantallas

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExposedDropdownMenuAnchorType
import androidx.compose.material3.ExposedDropdownMenuBox
import androidx.compose.material3.ExposedDropdownMenuDefaults
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import cl.payroutine.datos.repositorio.aniosCronograma
import cl.payroutine.ui.theme.FondoMarca
import cl.payroutine.ui.theme.Superficie
import cl.payroutine.ui.theme.Texto
import cl.payroutine.ui.theme.TextoSecundario
import cl.payroutine.viewmodel.PeriodoPagos
import java.time.Month
import java.time.YearMonth

@Composable
internal fun SelectorMes(
    mes: String,
    anterior: (() -> Unit)?,
    siguiente: (() -> Unit)?,
    paso: String = "Mes",
    descripcion: String = "Elegir mes y año",
    elegir: () -> Unit,
) {
    Tarjeta(Modifier.fillMaxWidth(), relleno = 0) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            if (anterior != null) IconButton(onClick = anterior, modifier = Modifier.size(48.dp)) {
                Icono("back", TextoSecundario, descripcion = "$paso anterior")
            }
            TextButton(
                onClick = elegir,
                modifier = Modifier.weight(1f).semantics { contentDescription = descripcion },
                contentPadding = PaddingValues(horizontal = 4.dp),
            ) {
                Text(mes, color = Texto, fontSize = 14.sp, lineHeight = 18.sp,
                    fontWeight = FontWeight.SemiBold, textAlign = TextAlign.Center)
            }
            if (siguiente != null) IconButton(onClick = siguiente, modifier = Modifier.size(48.dp)) {
                Icono("next", TextoSecundario, descripcion = "$paso siguiente")
            }
        }
    }
}

private enum class TipoPeriodoPagos(val etiqueta: String) {
    Mes("Mes y año"), Anio("Solo año"), Futuros("Próximos vencimientos"), Todos("Todos los períodos"),
}

@Composable
internal fun SelectorPeriodoPagos(periodo: PeriodoPagos, actual: YearMonth, cerrar: () -> Unit, elegir: (PeriodoPagos) -> Unit) {
    val inicial = when (periodo) {
        is PeriodoPagos.Mes -> TipoPeriodoPagos.Mes
        is PeriodoPagos.Anio -> TipoPeriodoPagos.Anio
        PeriodoPagos.Futuros -> TipoPeriodoPagos.Futuros
        PeriodoPagos.Todos -> TipoPeriodoPagos.Todos
    }
    val mesInicial = (periodo as? PeriodoPagos.Mes)?.valor ?: actual
    val anioInicial = (periodo as? PeriodoPagos.Anio)?.valor ?: mesInicial.year
    var tipo by rememberSaveable(periodo) { mutableStateOf(inicial) }
    var anio by rememberSaveable(periodo) { mutableIntStateOf(anioInicial) }
    var mes by rememberSaveable(periodo) { mutableStateOf(mesInicial.month) }
    val anios = remember(anioInicial) { (aniosCronograma + anioInicial).distinct().sortedDescending() }
    AlertDialog(
        onDismissRequest = cerrar,
        title = { Text("Elegir período de pagos") },
        containerColor = Superficie,
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                SelectorDesplegable("Período", tipo, TipoPeriodoPagos.entries, TipoPeriodoPagos::etiqueta) { tipo = it }
                if (tipo == TipoPeriodoPagos.Mes || tipo == TipoPeriodoPagos.Anio) {
                    SelectorDesplegable("Año", anio, anios, Int::toString) { anio = it }
                }
                if (tipo == TipoPeriodoPagos.Mes) SelectorDesplegable("Mes", mes, Month.entries, ::nombreMesEnPantalla) { mes = it }
            }
        },
        confirmButton = {
            TextButton(onClick = {
                elegir(when (tipo) {
                    TipoPeriodoPagos.Mes -> PeriodoPagos.Mes(YearMonth.of(anio, mes))
                    TipoPeriodoPagos.Anio -> PeriodoPagos.Anio(anio)
                    TipoPeriodoPagos.Futuros -> PeriodoPagos.Futuros
                    TipoPeriodoPagos.Todos -> PeriodoPagos.Todos
                })
            }) { Text("Aplicar") }
        },
        dismissButton = { TextButton(onClick = cerrar) { Text("Cancelar") } },
    )
}

@Composable
internal fun SelectorPeriodo(periodo: YearMonth, cerrar: () -> Unit, elegir: (YearMonth) -> Unit) {
    var anio by rememberSaveable(periodo) { mutableIntStateOf(periodo.year) }
    var mes by rememberSaveable(periodo) { mutableStateOf(periodo.month) }
    val anios = remember(periodo.year) { (aniosCronograma + periodo.year).distinct().sortedDescending() }

    AlertDialog(
        onDismissRequest = cerrar,
        title = { Text("Elegir mes y año") },
        containerColor = Superficie,
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                SelectorDesplegable("Año", anio, anios, Int::toString) { anio = it }
                SelectorDesplegable("Mes", mes, Month.entries, ::nombreMesEnPantalla) { mes = it }
            }
        },
        confirmButton = { TextButton(onClick = { elegir(YearMonth.of(anio, mes)) }) { Text("Aplicar") } },
        dismissButton = { TextButton(onClick = cerrar) { Text("Cancelar") } },
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun <T> SelectorDesplegable(
    etiqueta: String,
    seleccionado: T,
    opciones: List<T>,
    formato: (T) -> String,
    habilitado: Boolean = true,
    descripcion: String = "Elegir ${etiqueta.lowercase()}",
    elegir: (T) -> Unit,
) {
    var abierto by rememberSaveable { mutableStateOf(false) }
    val alturaOpcion = 48.dp
    val alturaOpcionPx = with(LocalDensity.current) { alturaOpcion.roundToPx() }
    val posicion = (opciones.indexOf(seleccionado) - 1).coerceAtLeast(0) * alturaOpcionPx
    val desplazamiento = rememberScrollState(posicion)
    LaunchedEffect(abierto, posicion) {
        if (abierto) desplazamiento.scrollTo(posicion)
    }

    ExposedDropdownMenuBox(expanded = abierto && habilitado, onExpandedChange = { abierto = it && habilitado }) {
        OutlinedTextField(
            value = formato(seleccionado),
            onValueChange = {},
            readOnly = true,
            enabled = habilitado,
            singleLine = true,
            label = { Text(etiqueta) },
            trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = abierto && habilitado) },
            shape = RoundedCornerShape(12.dp),
            modifier = Modifier.fillMaxWidth()
                .menuAnchor(ExposedDropdownMenuAnchorType.PrimaryNotEditable, enabled = habilitado)
                .semantics { contentDescription = descripcion },
        )
        ExposedDropdownMenu(
            expanded = abierto && habilitado,
            onDismissRequest = { abierto = false },
            modifier = Modifier.heightIn(max = 256.dp),
            scrollState = desplazamiento,
            shape = RoundedCornerShape(12.dp),
            containerColor = Superficie,
        ) {
            opciones.forEach { opcion ->
                DropdownMenuItem(
                    text = { Text(formato(opcion)) },
                    onClick = {
                        abierto = false
                        elegir(opcion)
                    },
                    modifier = Modifier.height(alturaOpcion)
                        .background(if (opcion == seleccionado) FondoMarca else Color.Transparent),
                )
            }
        }
    }
}
