package cl.payroutine.datos.local.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.Query
import androidx.room.Update
import cl.payroutine.datos.local.entidad.ObligacionPago

@Dao
interface ObligacionPagoDao {
    @Insert
    suspend fun insertar(obligacion: ObligacionPago): Long

    @Query("SELECT * FROM ObligacionPago WHERE id = :id")
    suspend fun buscarPorId(id: Int): ObligacionPago?

    @Update
    suspend fun actualizar(obligacion: ObligacionPago)

    @Query("DELETE FROM ObligacionPago WHERE id = :id")
    suspend fun eliminarPorId(id: Int)

    @Query("SELECT categoria_id FROM ObligacionPago WHERE id = :id")
    suspend fun obtenerCategoria(id: Int): Int?

    @Query("UPDATE ObligacionPago SET categoria_id = :destino WHERE categoria_id = :origen")
    suspend fun reasignarCategoria(origen: Int, destino: Int?)

    @Query("DELETE FROM ObligacionPago")
    suspend fun eliminarTodas()
}
