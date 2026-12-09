package cl.payroutine.ui.pantallas

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.OutlinedIconButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.unit.dp
import cl.payroutine.datos.local.dao.CategoriaConUso
import cl.payroutine.datos.local.entidad.TipoMovimiento
import cl.payroutine.ui.theme.Borde
import cl.payroutine.ui.theme.Superficie
import cl.payroutine.ui.theme.Texto
import cl.payroutine.viewmodel.EstadoCategorias

@Composable
internal fun SelectorCategoriasRegistro(
    etiqueta: String,
    estado: EstadoCategorias,
    tipo: TipoMovimiento,
    seleccionada: Int?,
    habilitado: Boolean,
    reintentar: () -> Unit,
    paraPagos: Boolean = false,
    elegir: (Int?) -> Unit,
) {
    val categorias = remember(estado.categorias, tipo) { estado.categorias.filter { it.categoria.tipo == tipo } }
    var ultimas by rememberSaveable { mutableStateOf(false) }
    val rapidas = remember(categorias, ultimas, paraPagos) {
        val cantidad = if (paraPagos) CategoriaConUso::cantidadPagosActivos else CategoriaConUso::cantidadMovimientos
        val ultimoId = if (paraPagos) CategoriaConUso::ultimoPagoId else CategoriaConUso::ultimoMovimientoId
        val ordenReciente = compareByDescending(ultimoId)
        val orden = if (ultimas) ordenReciente else compareByDescending(cantidad).then(ordenReciente)
        categorias.filter { ultimoId(it) != null }.sortedWith(orden).take(3)
    }

    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        when {
            estado.cargando -> Etiqueta("Cargando categorías…")
            estado.errorCarga -> {
                Etiqueta("No se pudieron cargar las categorías.")
                BotonPrincipal("Reintentar", alPulsar = reintentar)
            }
            else -> {
                val opciones = remember(categorias) { listOf(null) + categorias.map { it.categoria } }
                SelectorDesplegable(
                    etiqueta = etiqueta,
                    seleccionado = opciones.firstOrNull { it?.id == seleccionada },
                    opciones = opciones,
                    formato = { it?.nombre ?: "Sin categoría" },
                    habilitado = habilitado,
                    descripcion = "Elegir categoría",
                ) { elegir(it?.id) }

                Etiqueta(if (ultimas) "Últimas categorías" else "Categorías más usadas")
                Row(
                    Modifier.fillMaxWidth().selectableGroup(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    OutlinedIconButton(
                        onClick = { ultimas = !ultimas },
                        modifier = Modifier.weight(1f).height(36.dp),
                        enabled = habilitado,
                        border = BorderStroke(1.dp, Borde),
                        colors = IconButtonDefaults.outlinedIconButtonColors(containerColor = Superficie, contentColor = Texto),
                    ) {
                        Icon(
                            Icons.Default.Refresh,
                            contentDescription = if (ultimas) "Mostrar categorías más usadas" else "Mostrar últimas categorías",
                            modifier = Modifier.size(16.dp),
                        )
                    }
                    repeat(3) { indice ->
                        val categoria = rapidas.getOrNull(indice)?.categoria
                        val ancho = Modifier.weight(3f)
                        if (categoria == null) {
                            Pildora("—", modifier = ancho.clearAndSetSemantics {}, unaLinea = true, habilitada = false)
                        } else {
                            Pildora(
                                categoria.nombre,
                                activa = categoria.id == seleccionada,
                                modifier = ancho,
                                unaLinea = true,
                                habilitada = habilitado,
                                rellenoHorizontal = 8.dp,
                            ) { elegir(categoria.id.takeUnless { it == seleccionada }) }
                        }
                    }
                }
            }
        }
    }
}
