package cl.payroutine.datos.local.dao

import androidx.room.Dao
import androidx.room.Delete
import androidx.room.Insert
import androidx.room.Query
import androidx.room.Update
import cl.payroutine.datos.local.entidad.Presupuesto
import kotlinx.coroutines.flow.Flow

@Dao
interface PresupuestoDao {
    @Query("DELETE FROM Presupuesto")
    suspend fun eliminarTodos()

    @Query("DELETE FROM Presupuesto WHERE anio = :anio AND mes = :mes")
    suspend fun eliminarPeriodo(anio: Int, mes: Int)

    @Query("SELECT * FROM Presupuesto WHERE anio = :anio AND mes = :mes AND categoria_id IS NULL")
    suspend fun sinCategoria(anio: Int, mes: Int): List<Presupuesto>

    @Query("UPDATE Presupuesto SET categoria_id = NULL WHERE categoria_id = :categoriaId")
    suspend fun desvincularCategoria(categoriaId: Int)

    @Insert
    suspend fun insertarTodos(entidades: List<Presupuesto>)

    @Query("SELECT * FROM Presupuesto ORDER BY anio DESC, mes DESC, id")
    fun observarTodos(): Flow<List<Presupuesto>>

    @Insert
    suspend fun insertar(entidad: Presupuesto): Long

    @Update
    suspend fun actualizar(entidad: Presupuesto): Int

    @Delete
    suspend fun eliminar(entidad: Presupuesto): Int
}
