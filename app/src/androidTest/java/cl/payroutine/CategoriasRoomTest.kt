package cl.payroutine

import androidx.room.Room
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import cl.payroutine.datos.local.BaseDatosPayRoutine
import cl.payroutine.datos.local.entidad.Categoria
import cl.payroutine.datos.local.entidad.IconoCategoria
import cl.payroutine.datos.local.entidad.Movimiento
import cl.payroutine.datos.local.entidad.Presupuesto
import cl.payroutine.datos.local.entidad.TipoMovimiento
import cl.payroutine.datos.repositorio.RepositorioFinanzas
import cl.payroutine.datos.repositorio.NuevoPagoUnico
import java.time.LocalDate
import java.time.YearMonth
import java.time.ZoneId
import java.util.Date
import java.util.UUID
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class CategoriasRoomTest {
    private val contexto = InstrumentationRegistry.getInstrumentation().targetContext

    @Test
    fun crearPersonalizadasRechazaDuplicadosPorTipoInclusoEnParalelo() = runBlocking {
        val base = Room.inMemoryDatabaseBuilder(contexto, BaseDatosPayRoutine::class.java).build()
        val repositorio = RepositorioFinanzas(base)
        try {
            repositorio.prepararCategoriasIniciales()
            assertFalse(repositorio.crearCategoriaPersonalizada("  ALIMENTACIÓN  ", TipoMovimiento.Gasto))
            val resultados = listOf("Clases particulares", " CLASES   particulares ").map { nombre ->
                async(Dispatchers.IO) { repositorio.crearCategoriaPersonalizada(nombre, TipoMovimiento.Gasto) }
            }.awaitAll()
            assertEquals(1, resultados.count { it })
            assertTrue(repositorio.crearCategoriaPersonalizada("Clases particulares", TipoMovimiento.Ingreso))

            val personalizadas = repositorio.observarCategorias().first().filterNot { it.esPredefinida }
            assertEquals(2, personalizadas.size)
            assertEquals(setOf(TipoMovimiento.Gasto, TipoMovimiento.Ingreso), personalizadas.map { it.tipo }.toSet())
            repositorio.eliminarTodosLosDatos()
            val conservadas = repositorio.observarCategorias().first()
            assertEquals(16, conservadas.size)
            assertTrue(conservadas.all { it.esPredefinida })
        } finally {
            base.close()
        }
    }

    @Test
    fun catalogoPersisteSinDuplicadosConInicializacionesSimultaneas() = runBlocking {
        val nombreBase = "rf41-${UUID.randomUUID()}.db"
        var base = BaseDatosPayRoutine.crear(contexto, nombreBase)
        try {
            val repositorio = RepositorioFinanzas(base)
            assertTrue(repositorio.observarCategorias().first().isEmpty())
            List(4) { async(Dispatchers.IO) { repositorio.prepararCategoriasIniciales() } }.awaitAll()
            val categorias = repositorio.observarCategorias().first()
            assertEquals(16, categorias.size)
            assertTrue(categorias.all { it.esPredefinida })
            assertEquals(
                setOf("Alimentación", "Transporte", "Hogar", "Servicios", "Ocio", "Salud", "Otros", "Educación", "Vestuario", "Mascotas"),
                categorias.filter { it.tipo == TipoMovimiento.Gasto }.map { it.nombre }.toSet(),
            )
            assertEquals(
                setOf("Sueldo", "Freelance", "Ventas", "Arriendos", "Pensiones", "Otros ingresos"),
                categorias.filter { it.tipo == TipoMovimiento.Ingreso }.map { it.nombre }.toSet(),
            )
            assertTrue(repositorio.observarCategoriasConUso().first().all { it.cantidadMovimientos == 0 })

            base.close()
            base = BaseDatosPayRoutine.crear(contexto, nombreBase)
            val reabierto = RepositorioFinanzas(base)
            reabierto.prepararCategoriasIniciales()
            assertEquals(categorias, reabierto.observarCategorias().first())
            assertEquals(13, base.openHelper.readableDatabase.version)
        } finally {
            base.close()
            contexto.deleteDatabase(nombreBase)
        }
        Unit
    }

    @Test
    fun completaCatalogoDeVersionTresSinCambiarLosIdsPredefinidos() = runBlocking {
        val base = Room.inMemoryDatabaseBuilder(contexto, BaseDatosPayRoutine::class.java).build()
        val repositorio = RepositorioFinanzas(base)
        try {
            val catalogoAnterior = mapOf(
                TipoMovimiento.Gasto to listOf("Alimentación", "Transporte", "Hogar", "Servicios", "Ocio", "Salud", "Otros"),
                TipoMovimiento.Ingreso to listOf("Sueldo", "Freelance"),
            )
            for ((tipo, nombres) in catalogoAnterior) {
                for (nombre in nombres) repositorio.insertar(Categoria(nombre = nombre, tipo = tipo, esPredefinida = true))
            }
            val anteriores = repositorio.observarCategorias().first()
            assertEquals(9, anteriores.size)

            repositorio.prepararCategoriasIniciales()
            val completas = repositorio.observarCategorias().first()
            assertEquals(16, completas.size)
            assertTrue(completas.containsAll(anteriores))
            assertTrue(completas.all { it.esPredefinida })
            repositorio.eliminarTodosLosDatos()
            assertEquals(completas, repositorio.observarCategorias().first())
        } finally {
            base.close()
        }
    }

    @Test
    fun completaCatalogoConservandoNombresIdsRelacionesYPerfilExistentes() = runBlocking {
        val base = Room.inMemoryDatabaseBuilder(contexto, BaseDatosPayRoutine::class.java).build()
        val repositorio = RepositorioFinanzas(base)
        try {
            val alimentacion = Categoria(42, " ALIMENTACIÓN ", TipoMovimiento.Gasto, esPredefinida = true)
            val personalizada = Categoria(91, "Viajes", TipoMovimiento.Gasto)
            val ingresoConMismoNombre = Categoria(92, "Hogar", TipoMovimiento.Ingreso)
            listOf(alimentacion, personalizada, ingresoConMismoNombre).forEach { repositorio.insertar(it) }
            val gasto = Movimiento(54, TipoMovimiento.Gasto, 5000L, Date(0), alimentacion.id, "Compra previa")
            val presupuesto = Presupuesto(31, alimentacion.id, 40000L, 11, 2026)
            repositorio.insertar(gasto)
            repositorio.insertar(presupuesto)
            repositorio.registrarUsuario("María Pérez", "Mari")
            val usuario = repositorio.observarUsuario().first()

            repositorio.prepararCategoriasIniciales()
            repositorio.prepararCategoriasIniciales()
            val categorias = repositorio.observarCategorias().first()
            assertEquals(18, categorias.size)
            assertTrue(categorias.containsAll(listOf(alimentacion, personalizada, ingresoConMismoNombre)))
            assertEquals(1, categorias.count { it.tipo == TipoMovimiento.Gasto && it.nombre.trim().equals("Alimentación", ignoreCase = true) })
            assertTrue(categorias.any { it.nombre == "Hogar" && it.tipo == TipoMovimiento.Gasto })
            assertEquals(gasto, repositorio.observarMovimientos().first().single())
            assertEquals(presupuesto, repositorio.observarPresupuestos().first().single())
            assertEquals(usuario, repositorio.observarUsuario().first())
            assertEquals(1, repositorio.observarCategoriasConUso().first().single { it.categoria.id == 42 }.cantidadMovimientos)
            repositorio.eliminar(gasto)
            assertEquals(0, repositorio.observarCategoriasConUso().first().single { it.categoria.id == 42 }.cantidadMovimientos)
        } finally {
            base.close()
        }
    }

    @Test
    fun cuentaSoloElMesLocalSinPerderLosUsosHistoricos() = runBlocking {
        val base = Room.inMemoryDatabaseBuilder(contexto, BaseDatosPayRoutine::class.java).build()
        val repositorio = RepositorioFinanzas(base)
        try {
            repositorio.prepararCategoriasIniciales()
            val categoria = repositorio.observarCategorias().first().single { it.nombre == "Ocio" }
            val zona = ZoneId.of("America/Santiago")
            val mes = YearMonth.of(2026, 12)
            val desde = mes.atDay(1).atStartOfDay(zona).toInstant()
            val hasta = mes.plusMonths(1).atDay(1).atStartOfDay(zona).toInstant()
            for (fecha in listOf(desde.minusMillis(1), desde, hasta.minusMillis(1), hasta)) {
                repositorio.insertar(Movimiento(tipo = TipoMovimiento.Gasto, monto = 100L, fecha = Date.from(fecha),
                    categoriaId = categoria.id))
            }
            val filas = repositorio.observarCategoriasConUso(mes, zona).first()
            val uso = filas.single { it.categoria.id == categoria.id }
            assertEquals(4, uso.cantidadMovimientos)
            assertEquals(2, uso.cantidadMovimientosDelMes)
            assertTrue(filas.filter { it.categoria.id != categoria.id }.all { it.cantidadMovimientosDelMes == 0 })
        } finally {
            base.close()
        }
    }

    @Test
    fun editarYEliminarReasignaRegistrosEnUnaTransaccionYConservaElPresupuesto() = runBlocking {
        val base = Room.inMemoryDatabaseBuilder(contexto, BaseDatosPayRoutine::class.java).build()
        val repositorio = RepositorioFinanzas(base)
        try {
            repositorio.prepararCategoriasIniciales()
            val categorias = repositorio.observarCategorias().first()
            val origen = categorias.single { it.nombre == "Servicios" }
            val transporte = categorias.single { it.nombre == "Transporte" }
            val sueldo = categorias.single { it.nombre == "Sueldo" }
            val hoy = LocalDate.now()
            val pagoId = repositorio.registrarPagoUnico(NuevoPagoUnico("Luz", 4500, hoy, origen.id)).toInt()
            repositorio.pagarVencimientos(listOf(pagoId), hoy, "Comprobante")
            val gasto = repositorio.observarMovimientosConCategoria().first().single()
            val presupuesto = Presupuesto(categoriaId = origen.id, montoPresupuestado = 9000L, mes = 3, anio = 2026)
            val limite = presupuesto.copy(id = repositorio.insertar(presupuesto).toInt())

            assertFalse(repositorio.editarCategoria(origen.id, " TRANSPORTE ", TipoMovimiento.Gasto, null, null))
            assertTrue(repositorio.editarCategoria(origen.id, "Luz y agua", TipoMovimiento.Gasto, IconoCategoria.Hogar, null))
            assertEquals(origen.copy(nombre = "Luz y agua", icono = IconoCategoria.Hogar),
                repositorio.observarCategorias().first().single { it.id == origen.id })
            assertEquals(limite, repositorio.observarPresupuestos().first().single())
            assertEquals("Luz y agua", repositorio.observarPagosConCategoria().first().single().nombreCategoria)

            assertTrue(runCatching { repositorio.eliminarCategoria(origen.id, sueldo.id) }.exceptionOrNull() is IllegalArgumentException)
            val sqlite = base.openHelper.writableDatabase
            sqlite.execSQL("CREATE TRIGGER probar_borrado_categoria BEFORE DELETE ON Categoria BEGIN SELECT RAISE(ABORT, 'Prueba'); END")
            assertTrue(runCatching { repositorio.eliminarCategoria(origen.id, transporte.id) }.isFailure)
            assertEquals(gasto.movimiento, repositorio.observarMovimientos().first().single())
            assertEquals(limite, repositorio.observarPresupuestos().first().single())
            assertEquals("Luz y agua", repositorio.observarPagosConCategoria().first().single().nombreCategoria)
            sqlite.execSQL("DROP TRIGGER probar_borrado_categoria")

            repositorio.eliminarCategoria(origen.id, transporte.id)
            val reasignado = repositorio.observarMovimientosConCategoria().first().single()
            assertEquals(gasto.movimiento.copy(categoriaId = transporte.id), reasignado.movimiento)
            assertEquals(pagoId, reasignado.pagoId)
            assertEquals("Transporte", repositorio.observarPagosConCategoria().first().single().nombreCategoria)
            assertEquals(limite.copy(categoriaId = null), repositorio.observarPresupuestos().first().single())
            repositorio.prepararCategoriasIniciales()
            assertTrue(repositorio.observarCategorias().first().none { it.id == origen.id || it.nombre == "Servicios" })
            repositorio.eliminarTodosLosDatos()
            assertTrue(repositorio.observarCategorias().first().any { it.nombre == "Servicios" && it.esPredefinida })
        } finally {
            base.close()
        }
    }

    @Test
    fun cambiarTipoDejaSinCategoriaLosGastosYPagosCuandoNoHayReemplazo() = runBlocking {
        val base = Room.inMemoryDatabaseBuilder(contexto, BaseDatosPayRoutine::class.java).build()
        val repositorio = RepositorioFinanzas(base)
        try {
            repositorio.prepararCategoriasIniciales()
            val hogar = repositorio.observarCategorias().first().single { it.nombre == "Hogar" }
            val gasto = Movimiento(tipo = TipoMovimiento.Gasto, monto = 5000L, fecha = Date(0), categoriaId = hogar.id)
            val gastoId = repositorio.insertar(gasto).toInt()
            val hoy = LocalDate.now()
            val pagoId = repositorio.registrarPagoUnico(NuevoPagoUnico("Arriendo", 12000, hoy, hogar.id)).toInt()
            val limite = Presupuesto(categoriaId = hogar.id, montoPresupuestado = 20000L, mes = 12, anio = 2026)
            val limiteId = repositorio.insertar(limite).toInt()

            assertTrue(repositorio.editarCategoria(hogar.id, "Casa", TipoMovimiento.Ingreso, IconoCategoria.Hogar, null))
            assertEquals(hogar.copy(nombre = "Casa", tipo = TipoMovimiento.Ingreso, icono = IconoCategoria.Hogar),
                repositorio.observarCategorias().first().single { it.id == hogar.id })
            assertEquals(gasto.copy(id = gastoId, categoriaId = null), repositorio.observarMovimientos().first().single())
            assertEquals(limite.copy(id = limiteId, categoriaId = null), repositorio.observarPresupuestos().first().single())
            assertNull(repositorio.observarPagosPendientes().first().single().nombreCategoria)
            repositorio.pagarVencimientos(listOf(pagoId), hoy, "")
            assertNull(repositorio.observarMovimientosConCategoria().first().single { it.pagoId == pagoId }.movimiento.categoriaId)
        } finally {
            base.close()
        }
    }
}
