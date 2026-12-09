package cl.payroutine.ui.pantallas

import androidx.compose.foundation.layout.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import cl.payroutine.datos.local.dao.CategoriaConUso
import cl.payroutine.datos.local.entidad.TipoMovimiento
import cl.payroutine.viewmodel.CambioCategoria
import cl.payroutine.viewmodel.EstadoCategorias
import cl.payroutine.viewmodel.EstadoOperacionCategoria

private enum class DialogoCategoria { Nueva, Editar, Eliminar }

@Composable
internal fun PantallaCategorias(
    estado: EstadoCategorias,
    reintentar: () -> Unit,
    aplicar: (CambioCategoria) -> Unit,
    limpiarOperacion: () -> Unit,
    verMovimientos: (Int) -> Unit,
    registrarGuia: (() -> Boolean)? = null,
    volver: () -> Unit,
) {
    var ingreso by rememberSaveable { mutableStateOf(false) }
    var dialogo by rememberSaveable { mutableStateOf<DialogoCategoria?>(null) }
    var idSeleccionada by rememberSaveable { mutableStateOf<Int?>(null) }
    var ingresoGuardado by rememberSaveable { mutableStateOf(false) }
    val tipo = if (ingreso) TipoMovimiento.Ingreso else TipoMovimiento.Gasto
    val categorias = estado.categorias.filter { it.categoria.tipo == tipo }
    val seleccionada = estado.categorias.find { it.categoria.id == idSeleccionada }
    val primeraCategoria = if (!estado.cargando && !estado.errorCarga && dialogo == null) categorias.firstOrNull() else null
    val guia = recordarGuiaTarjetaDeslizable(primeraCategoria?.categoria?.id, registrarGuia)

    fun abrir(destino: DialogoCategoria, id: Int? = null) {
        limpiarOperacion()
        idSeleccionada = id
        dialogo = destino
    }

    fun cerrar() {
        dialogo = null
        idSeleccionada = null
        limpiarOperacion()
    }

    LaunchedEffect(estado.operacion, dialogo) {
        if (dialogo != null && estado.operacion == EstadoOperacionCategoria.Completada) {
            if (dialogo != DialogoCategoria.Eliminar) ingreso = ingresoGuardado
            cerrar()
        } else if (dialogo == null && estado.operacion == EstadoOperacionCategoria.Completada) {
            limpiarOperacion()
        }
    }

    Column(Modifier.fillMaxSize().deslizarHorizontal(
        avanzar = if (!ingreso) { { ingreso = true } } else null,
        regresar = if (ingreso) { { ingreso = false } } else null,
        protegerBordes = true,
    )) {
        Cabecera(
            titulo = "Categorías",
            volver = volver,
            accion = if (estado.cargando || estado.errorCarga) null else "Nueva categoría",
            alAccionar = { abrir(DialogoCategoria.Nueva) },
        )
        Cuerpo(Modifier.weight(1f), espacio = 10) {
            Segmentos(listOf("Gastos", "Ingresos"), if (ingreso) 1 else 0) { ingreso = it == 1 }
            when {
                estado.cargando -> Etiqueta("Cargando categorías…")
                estado.errorCarga -> {
                    Etiqueta("No se pudieron cargar las categorías.")
                    BotonPrincipal("Reintentar", alPulsar = reintentar)
                }
                categorias.isEmpty() -> Etiqueta("No hay categorías disponibles.")
                else -> {
                    Etiqueta("Movimientos del mes actual")
                    categorias.forEach { fila ->
                        key(fila.categoria.id) {
                            TarjetaCategoria(
                                fila,
                                editar = { abrir(DialogoCategoria.Editar, fila.categoria.id) },
                                eliminar = { abrir(DialogoCategoria.Eliminar, fila.categoria.id) },
                                verMovimientos = { verMovimientos(fila.categoria.id) },
                                guia = guia?.takeIf { it.id == fila.categoria.id },
                            )
                        }
                    }
                }
            }
        }
    }

    when (dialogo) {
        DialogoCategoria.Nueva, DialogoCategoria.Editar -> if (dialogo == DialogoCategoria.Nueva || seleccionada != null) {
            FormularioCategoria(
                fila = seleccionada,
                tipoInicial = tipo,
                categorias = estado.categorias,
                operacion = estado.operacion,
                limpiarOperacion = limpiarOperacion,
                cerrar = ::cerrar,
                guardar = { nombre, nuevoTipo, icono, destino ->
                    ingresoGuardado = nuevoTipo == TipoMovimiento.Ingreso
                    aplicar(
                        if (seleccionada == null) CambioCategoria.Crear(nombre, nuevoTipo)
                        else CambioCategoria.Editar(seleccionada.categoria.id, nombre, nuevoTipo, icono, destino),
                    )
                },
            )
        }
        DialogoCategoria.Eliminar -> if (seleccionada != null) DialogoEliminarCategoria(
            seleccionada, estado.categorias, estado.operacion, limpiarOperacion, ::cerrar,
        ) { destino -> aplicar(CambioCategoria.Eliminar(seleccionada.categoria.id, destino)) }
        null -> Unit
    }
}

@Composable
private fun TarjetaCategoria(
    fila: CategoriaConUso,
    editar: () -> Unit,
    eliminar: () -> Unit,
    verMovimientos: () -> Unit,
    guia: GuiaTarjetaDeslizable?,
) {
    val apariencia = aparienciaCategoria(fila.categoria)
    val cantidad = fila.cantidadMovimientosDelMes
    TarjetaConAccionesDeslizables(listOf(
        AccionDeslizable(TipoAccionDeslizable.Eliminar, eliminar),
        AccionDeslizable(TipoAccionDeslizable.Editar, editar),
    ), guia) {
        Tarjeta(Modifier.fillMaxWidth(), relleno = 12, alPulsar = verMovimientos) {
            Row(
                Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Insignia(apariencia.icono, apariencia.color, apariencia.fondo)
                Destacado(fila.categoria.nombre, modifier = Modifier.weight(1f))
                Etiqueta(if (cantidad == 1) "1 movimiento" else "$cantidad movimientos")
            }
        }
    }
}
