package cl.payroutine.viewmodel

import android.app.Application
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.database.sqlite.SQLiteException
import android.util.Log
import androidx.core.content.ContextCompat
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import cl.payroutine.PayRoutineApplication
import cl.payroutine.datos.local.dao.PagoConCategoria
import cl.payroutine.datos.repositorio.RepositorioFinanzas
import java.time.LocalDate
import java.time.ZoneId
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.onStart
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update

internal data class EstadoPagos(
    val cargando: Boolean = true,
    val pagos: List<PagoConCategoria> = emptyList(),
    val errorCarga: Boolean = false,
) {
    val pendientes = pagos.filterNot { it.pago.pagado || it.obligacionEliminada }
    val cuotasPorObligacion = pagos.filter { it.pago.esCuota && it.pago.obligacionId != null && !it.obligacionEliminada }
        .groupBy { it.pago.obligacionId }
        .filterValues { it.size >= 2 }
    val obligaciones = (
        cuotasPorObligacion.values.map { ObligacionEnPagos(it.minBy { fila -> fila.pago.id }, it) } +
            pagos.filterNot { it.obligacionEliminada || (it.pago.esCuota && it.pago.obligacionId in cuotasPorObligacion) }
                .map { ObligacionEnPagos(it, listOf(it)) }
        ).sortedBy { it.principal.pago.id }

    fun realizados(zona: ZoneId): List<PagoRealizado> = pagos.mapNotNull { fila ->
        val movimientoId = fila.pago.movimientoId ?: return@mapNotNull null
        val fechaPago = fila.fechaPago ?: return@mapNotNull null
        PagoRealizado(fila, fechaPago.toInstant().atZone(zona).toLocalDate(), movimientoId)
    }.sortedWith(compareByDescending<PagoRealizado> { it.fechaPago }.thenByDescending { it.movimientoId })
}

internal data class PagoRealizado(val fila: PagoConCategoria, val fechaPago: LocalDate, val movimientoId: Int) {
    val descripcion = fila.nombreGasto?.takeIf { it.isNotBlank() } ?: fila.pago.descripcion
    val categoria = if (fila.nombreGasto != null) fila.categoriaGasto else fila.nombreCategoria
}

class FinanzasViewModel(aplicacion: Application) : AndroidViewModel(aplicacion) {
    private val repositorio = (aplicacion as PayRoutineApplication).repositorio

    internal val consejos = repositorio.observarConsejos().onStart { repositorio.prepararConsejos() }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(), emptyList())

    val categorias = repositorio.observarCategorias()
    val movimientos = repositorio.observarMovimientos()
    val presupuestos = repositorio.observarPresupuestos()
    val pagos = repositorio.observarPagos()

    internal val inicio = repositorio.observarInicio(observarFechaLocal(aplicacion))
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(replayExpirationMillis = 0), null)

    private val recargaPagos = MutableStateFlow(0)

    @OptIn(ExperimentalCoroutinesApi::class)
    internal val estadoPagos = recargaPagos.flatMapLatest {
        repositorio.observarPagosConCategoria()
            .map { EstadoPagos(cargando = false, pagos = it) }
            .onStart { emit(EstadoPagos()) }
            .catch { error ->
                if (error !is SQLiteException) throw error
                Log.e("FinanzasViewModel", "Error al consultar los pagos", error)
                emit(EstadoPagos(cargando = false, errorCarga = true))
            }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(replayExpirationMillis = 0), EstadoPagos())

    fun reintentarPagos() {
        if (estadoPagos.value.errorCarga) recargaPagos.update { it + 1 }
    }
}

internal fun RepositorioFinanzas.observarInicio(fechas: Flow<FechaLocal>): Flow<DatosInicio> =
    combine(fechas, observarMovimientosConCategoria(), observarPagos(), observarUsuario(), ::calcularInicio)

internal fun observarFechaLocal(contexto: Context) = callbackFlow {
    fun publicarFecha() {
        val zona = ZoneId.systemDefault()
        trySend(FechaLocal(LocalDate.now(zona), zona))
    }

    val receptor = object : BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent) = publicarFecha()
    }
    val filtro = IntentFilter(Intent.ACTION_DATE_CHANGED).apply {
        addAction(Intent.ACTION_TIME_CHANGED)
        addAction(Intent.ACTION_TIMEZONE_CHANGED)
    }
    ContextCompat.registerReceiver(contexto, receptor, filtro, ContextCompat.RECEIVER_NOT_EXPORTED)
    publicarFecha()
    awaitClose { contexto.unregisterReceiver(receptor) }
}.distinctUntilChanged()
