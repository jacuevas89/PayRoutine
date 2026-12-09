package cl.payroutine.viewmodel

import android.app.Application
import android.database.sqlite.SQLiteException
import android.util.Log
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import cl.payroutine.PayRoutineApplication
import cl.payroutine.datos.local.dao.CategoriaConUso
import cl.payroutine.datos.local.entidad.IconoCategoria
import cl.payroutine.datos.local.entidad.TipoMovimiento
import cl.payroutine.datos.repositorio.RepositorioFinanzas
import java.time.YearMonth
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

internal sealed interface CambioCategoria {
    data class Crear(val nombre: String, val tipo: TipoMovimiento) : CambioCategoria
    data class Editar(
        val id: Int,
        val nombre: String,
        val tipo: TipoMovimiento,
        val icono: IconoCategoria?,
        val destinoId: Int?,
    ) : CambioCategoria
    data class Eliminar(val id: Int, val destinoId: Int?) : CambioCategoria
}

internal sealed interface EstadoOperacionCategoria {
    data object Pendiente : EstadoOperacionCategoria
    data object Guardando : EstadoOperacionCategoria
    data object Completada : EstadoOperacionCategoria
    data object Duplicada : EstadoOperacionCategoria
    data class Error(val mensaje: String) : EstadoOperacionCategoria
}

internal data class EstadoCategorias(
    val cargando: Boolean = true,
    val categorias: List<CategoriaConUso> = emptyList(),
    val errorCarga: Boolean = false,
    val operacion: EstadoOperacionCategoria = EstadoOperacionCategoria.Pendiente,
)

internal class CategoriasViewModel(
    private val aplicacion: Application,
    private val repositorio: RepositorioFinanzas,
) : AndroidViewModel(aplicacion) {
    constructor(aplicacion: Application) : this(aplicacion, (aplicacion as PayRoutineApplication).repositorio)
    private val estadoInterno = MutableStateFlow(EstadoCategorias())
    val estado = estadoInterno.asStateFlow()

    init {
        cargar()
    }

    fun reintentarCarga() {
        if (estadoInterno.value.errorCarga) cargar()
    }

    fun aplicar(cambio: CambioCategoria) {
        val actual = estadoInterno.value
        if (actual.cargando || actual.errorCarga ||
            actual.operacion == EstadoOperacionCategoria.Guardando || actual.operacion == EstadoOperacionCategoria.Completada
        ) return

        estadoInterno.update { it.copy(operacion = EstadoOperacionCategoria.Guardando) }
        viewModelScope.launch {
            val resultado = try {
                val aplicado = when (cambio) {
                    is CambioCategoria.Crear -> repositorio.crearCategoriaPersonalizada(cambio.nombre, cambio.tipo)
                    is CambioCategoria.Editar -> repositorio.editarCategoria(
                        cambio.id, cambio.nombre, cambio.tipo, cambio.icono, cambio.destinoId,
                    )
                    is CambioCategoria.Eliminar -> {
                        repositorio.eliminarCategoria(cambio.id, cambio.destinoId)
                        true
                    }
                }
                if (aplicado) EstadoOperacionCategoria.Completada else EstadoOperacionCategoria.Duplicada
            } catch (error: IllegalArgumentException) {
                EstadoOperacionCategoria.Error(error.message ?: "Revisa los datos de la categoría.")
            } catch (error: SQLiteException) {
                Log.e("CategoriasViewModel", "Error al modificar la categoría", error)
                EstadoOperacionCategoria.Error("No se pudo aplicar el cambio. Vuelve a intentarlo.")
            }
            estadoInterno.update { it.copy(operacion = resultado) }
        }
    }

    fun limpiarOperacion() {
        estadoInterno.update {
            if (it.operacion == EstadoOperacionCategoria.Guardando) it else it.copy(operacion = EstadoOperacionCategoria.Pendiente)
        }
    }

    @OptIn(ExperimentalCoroutinesApi::class)
    private fun cargar() {
        estadoInterno.update { it.copy(cargando = true, categorias = emptyList(), errorCarga = false) }
        viewModelScope.launch {
            try {
                repositorio.prepararCategoriasIniciales()
                observarFechaLocal(aplicacion)
                    .map { YearMonth.from(it.hoy) to it.zona }
                    .distinctUntilChanged()
                    .flatMapLatest { (mes, zona) -> repositorio.observarCategoriasConUso(mes, zona) }
                    .collect { categorias ->
                        estadoInterno.update { it.copy(cargando = false, categorias = categorias, errorCarga = false) }
                    }
            } catch (error: SQLiteException) {
                Log.e("CategoriasViewModel", "Error al cargar las categorías", error)
                estadoInterno.update { it.copy(cargando = false, categorias = emptyList(), errorCarga = true) }
            }
        }
    }
}
