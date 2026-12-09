package cl.payroutine.datos.local.dao

import androidx.room.Dao
import androidx.room.Delete
import androidx.room.Embedded
import androidx.room.Insert
import androidx.room.Query
import androidx.room.Update
import cl.payroutine.datos.local.entidad.Movimiento
import cl.payroutine.datos.local.entidad.TipoMovimiento
import kotlinx.coroutines.flow.Flow

data class MovimientoConCategoria(
    @Embedded val movimiento: Movimiento,
    val categoria: String,
    val pagoId: Int? = null,
    val pagoEliminado: Boolean = false,
)

@Dao
interface MovimientoDao {
    @Query("DELETE FROM Movimiento")
    suspend fun eliminarTodos()

    @Query("DELETE FROM Movimiento WHERE id = :id")
    suspend fun eliminarPorId(id: Int): Int

    @Query("SELECT * FROM Movimiento WHERE id = :id")
    suspend fun buscarPorId(id: Int): Movimiento?

    @Query("SELECT * FROM Movimiento ORDER BY fecha DESC, id DESC")
    fun observarTodos(): Flow<List<Movimiento>>

    @Query("SELECT * FROM Movimiento WHERE fecha >= :desde AND fecha < :hasta")
    suspend fun obtenerEntre(desde: Long, hasta: Long): List<Movimiento>

    @Query("""
        UPDATE Movimiento
        SET categoria_id = CASE WHEN tipo = :tipo THEN :destino ELSE NULL END
        WHERE categoria_id = :origen
    """)
    suspend fun reasignarCategoria(origen: Int, destino: Int?, tipo: TipoMovimiento)

    @Query("""
        SELECT Movimiento.*, COALESCE(Categoria.nombre, 'Sin categoría') AS categoria, PagoPendiente.id AS pagoId,
               COALESCE(ObligacionPago.eliminada, 0) AS pagoEliminado
        FROM Movimiento LEFT JOIN Categoria ON Categoria.id = Movimiento.categoria_id
        LEFT JOIN PagoPendiente ON PagoPendiente.movimiento_id = Movimiento.id
        LEFT JOIN ObligacionPago ON ObligacionPago.id = PagoPendiente.obligacion_id
        ORDER BY Movimiento.fecha DESC, Movimiento.id DESC
    """)
    fun observarConCategoria(): Flow<List<MovimientoConCategoria>>

    @Insert
    suspend fun insertar(entidad: Movimiento): Long

    @Update
    suspend fun actualizar(entidad: Movimiento): Int

    @Delete
    suspend fun eliminar(entidad: Movimiento): Int
}
