package cl.payroutine.datos.local.entidad

import androidx.room.Entity
import androidx.room.ColumnInfo
import androidx.room.PrimaryKey

@Entity(tableName = "Categoria")
data class Categoria(
    @PrimaryKey(autoGenerate = true) val id: Int = 0,
    val nombre: String,
    val tipo: TipoMovimiento,
    @ColumnInfo(name = "es_predefinida", defaultValue = "0")
    val esPredefinida: Boolean = false,
    val icono: IconoCategoria? = null,
)

enum class IconoCategoria(val recurso: String, val etiqueta: String) {
    Etiqueta("tag", "Etiqueta"),
    Moneda("coin", "Moneda"),
    Compras("cart", "Compras"),
    Transporte("bus", "Transporte"),
    Hogar("house", "Hogar"),
    Servicios("bolt", "Servicios"),
    Ocio("play", "Ocio"),
    Salud("heart", "Salud"),
    Estudios("educacion", "Estudios"),
    Vestuario("vestuario", "Vestuario"),
    Mascotas("mascotas", "Mascotas"),
    Trabajo("trabajo", "Trabajo"),
    Ventas("ventas", "Ventas"),
}

@Entity
data class CatalogoCategorias(@PrimaryKey val id: Int)
