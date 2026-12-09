package cl.payroutine.datos.local.dao

import androidx.room.Dao
import androidx.room.Delete
import androidx.room.Embedded
import androidx.room.Insert
import androidx.room.Query
import androidx.room.Transaction
import androidx.room.Update
import cl.payroutine.datos.local.categoriasPredefinidas
import cl.payroutine.datos.local.entidad.Categoria
import cl.payroutine.datos.local.normalizarNombreCategoria
import kotlinx.coroutines.flow.Flow

data class CategoriaConUso(
    @Embedded val categoria: Categoria,
    val cantidadMovimientos: Int,
    val cantidadMovimientosDelMes: Int = 0,
    val cantidadObligaciones: Int = 0,
    val cantidadLimites: Int = 0,
    val ultimoMovimientoId: Int? = null,
    val cantidadPagosActivos: Int = 0,
    val ultimoPagoId: Int? = null,
)

@Dao
interface CategoriaDao {
    @Query("SELECT * FROM Categoria ORDER BY nombre, id")
    fun observarTodos(): Flow<List<Categoria>>

    @Query("""
        SELECT Categoria.*, COUNT(Movimiento.id) AS cantidadMovimientos,
            COUNT(CASE WHEN Movimiento.fecha >= :desde AND Movimiento.fecha < :hasta THEN 1 END)
                AS cantidadMovimientosDelMes,
            (SELECT COUNT(*) FROM ObligacionPago WHERE categoria_id = Categoria.id) AS cantidadObligaciones,
            (SELECT COUNT(*) FROM Presupuesto WHERE categoria_id = Categoria.id) AS cantidadLimites,
            MAX(Movimiento.id) AS ultimoMovimientoId,
            (SELECT COUNT(*) FROM ObligacionPago WHERE categoria_id = Categoria.id AND eliminada = 0) AS cantidadPagosActivos,
            (SELECT MAX(id) FROM ObligacionPago WHERE categoria_id = Categoria.id AND eliminada = 0) AS ultimoPagoId
        FROM Categoria LEFT JOIN Movimiento ON Movimiento.categoria_id = Categoria.id
        GROUP BY Categoria.id
        ORDER BY Categoria.nombre, Categoria.id
    """)
    fun observarConUso(desde: Long, hasta: Long): Flow<List<CategoriaConUso>>

    @Query("SELECT * FROM Categoria")
    suspend fun obtenerTodos(): List<Categoria>

    @Query("SELECT * FROM Categoria WHERE id = :id")
    suspend fun buscarPorId(id: Int): Categoria?

    @Insert
    suspend fun insertarTodas(entidades: List<Categoria>)

    @Query("SELECT EXISTS(SELECT 1 FROM CatalogoCategorias WHERE id = 1)")
    suspend fun catalogoInicializado(): Boolean

    @Query("INSERT OR IGNORE INTO CatalogoCategorias (id) VALUES (1)")
    suspend fun marcarCatalogoInicializado()

    @Transaction
    suspend fun prepararIniciales() {
        if (catalogoInicializado()) return
        val existentes = obtenerTodos().filter { it.esPredefinida }.map(Categoria::claveCatalogo).toSet()
        insertarTodas(catalogoOriginal().filter { it.claveCatalogo() !in existentes })
        marcarCatalogoInicializado()
    }

    @Transaction
    suspend fun restaurarIniciales() {
        val pendientes = catalogoOriginal().associateBy(Categoria::claveCatalogo).toMutableMap()
        for (categoria in obtenerTodos()) {
            val original = if (categoria.esPredefinida) pendientes.remove(categoria.claveCatalogo()) else null
            if (original == null) {
                eliminar(categoria)
            } else {
                val recuperada = original.copy(id = categoria.id)
                if (categoria != recuperada) actualizar(recuperada)
            }
        }
        insertarTodas(pendientes.values.toList())
        marcarCatalogoInicializado()
    }

    @Insert
    suspend fun insertar(entidad: Categoria): Long

    @Update
    suspend fun actualizar(entidad: Categoria): Int

    @Delete
    suspend fun eliminar(entidad: Categoria): Int
}

private fun Categoria.claveCatalogo() = tipo to normalizarNombreCategoria(nombre)

private fun catalogoOriginal() = categoriasPredefinidas.flatMap { (tipo, nombres) ->
    nombres.map { Categoria(nombre = it, tipo = tipo, esPredefinida = true) }
}
