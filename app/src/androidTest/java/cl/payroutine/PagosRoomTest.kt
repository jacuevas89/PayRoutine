package cl.payroutine

import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteException
import androidx.room.Room
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import cl.payroutine.datos.local.BaseDatosPayRoutine
import cl.payroutine.datos.local.entidad.IconoCategoria
import cl.payroutine.datos.local.entidad.OpcionesAvisoPago
import cl.payroutine.datos.local.entidad.PagoPendiente
import cl.payroutine.datos.local.entidad.TipoMovimiento
import cl.payroutine.datos.repositorio.AjusteCuota
import cl.payroutine.datos.repositorio.EliminacionPago
import cl.payroutine.datos.repositorio.NuevaDeudaEnCuotas
import cl.payroutine.datos.repositorio.NuevoMovimiento
import cl.payroutine.datos.repositorio.NuevoPagoUnico
import cl.payroutine.datos.repositorio.PeriodicidadCuotas
import cl.payroutine.datos.repositorio.RepositorioFinanzas
import cl.payroutine.datos.repositorio.ReprogramacionCuotas
import cl.payroutine.datos.repositorio.generarCronogramaCuotas
import cl.payroutine.datos.repositorio.prepararEdicionDeuda
import cl.payroutine.viewmodel.EstadoPagos
import cl.payroutine.viewmodel.FechaLocal
import cl.payroutine.viewmodel.observarInicio
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.runBlocking
import java.math.BigDecimal
import java.time.LocalDate
import java.time.YearMonth
import java.time.ZoneId
import java.util.Date
import java.util.UUID
import org.json.JSONObject
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class PagosRoomTest {
    private val instrumentacion = InstrumentationRegistry.getInstrumentation()
    private val contexto = instrumentacion.targetContext

    @Test
    fun pagaVariosUnaSolaVezYPermiteEditarYDeshacerUnGasto() = runBlocking {
        val base = Room.inMemoryDatabaseBuilder(contexto, BaseDatosPayRoutine::class.java).build()
        try {
            val repositorio = RepositorioFinanzas(base)
            repositorio.prepararCategoriasIniciales()
            val categorias = repositorio.observarCategorias().first().filter { it.tipo == TipoMovimiento.Gasto }
            val hoy = LocalDate.now()
            val fechaPago = hoy.minusDays(1)
            val luz = repositorio.registrarPagoUnico(NuevoPagoUnico("Luz", 19000, hoy, null)).toInt()
            val agua = repositorio.registrarPagoUnico(NuevoPagoUnico("Agua", 11000, hoy.plusDays(1), categorias[1].id)).toInt()
            val seleccion = listOf(luz, agua, luz)

            List(2) { async { repositorio.pagarVencimientos(seleccion, fechaPago, "  Comprobante  ") } }.awaitAll()

            val gastos = repositorio.observarMovimientosConCategoria().first().associateBy { it.pagoId }
            assertEquals(setOf(luz, agua), gastos.keys)
            assertTrue(repositorio.observarPagosPendientes().first().isEmpty())
            val gastoLuz = gastos.getValue(luz).movimiento
            val gastoAgua = gastos.getValue(agua).movimiento
            assertEquals(19000L, gastoLuz.monto)
            assertNull(gastoLuz.categoriaId)
            assertEquals(categorias[1].id, gastoAgua.categoriaId)
            assertEquals(TipoMovimiento.Gasto, gastoAgua.tipo)
            assertEquals(fechaPago, gastoLuz.fecha.toInstant().atZone(ZoneId.systemDefault()).toLocalDate())
            assertEquals("Comprobante", gastoLuz.nota)
            assertEquals(gastoLuz.fecha, repositorio.observarPagosConCategoria().first().single { it.pago.id == luz }.fechaPago)

            val corregida = hoy.minusMonths(1)
            assertTrue(repositorio.editarMovimiento(
                gastoLuz.id, NuevoMovimiento("Otro monto", TipoMovimiento.Gasto, 1, corregida, categorias[1].id, "Nota nueva"),
            ))
            val editado = repositorio.observarMovimientosConCategoria().first().single { it.pagoId == luz }.movimiento
            assertEquals(gastoLuz.nombre, editado.nombre)
            assertEquals(gastoLuz.monto, editado.monto)
            assertEquals(gastoLuz.categoriaId, editado.categoriaId)
            assertEquals(corregida, editado.fecha.toInstant().atZone(ZoneId.systemDefault()).toLocalDate())
            assertEquals("Nota nueva", editado.nota)
            assertEquals(editado.fecha, repositorio.observarPagosConCategoria().first().single { it.pago.id == luz }.fechaPago)
            assertThrows(SQLiteException::class.java) { runBlocking { repositorio.eliminarMovimiento(gastoLuz.id) } }

            repositorio.deshacerPago(luz, gastoLuz.id)
            repositorio.deshacerPago(luz, gastoLuz.id)
            val pendiente = repositorio.observarPagosPendientes().first().single()
            assertEquals(luz, pendiente.pago.id)
            assertNull(pendiente.fechaPago)
            assertEquals(gastoAgua, repositorio.observarMovimientos().first().single())
            repositorio.pagarVencimientos(listOf(luz), hoy, "")
            repositorio.deshacerPago(luz, gastoLuz.id)
            assertTrue(repositorio.observarPagosPendientes().first().isEmpty())
            assertEquals(2, repositorio.observarMovimientos().first().size)

            repositorio.eliminarTodosLosDatos()
            assertTrue(repositorio.observarMovimientos().first().isEmpty())
            assertTrue(repositorio.observarPagos().first().isEmpty())
        } finally {
            base.close()
        }
    }

    @Test
    fun loteRechazadoRevierteCambiosYLaFechaFuturaEsInvalida() = runBlocking {
        val base = Room.inMemoryDatabaseBuilder(contexto, BaseDatosPayRoutine::class.java).build()
        try {
            val repositorio = RepositorioFinanzas(base)
            repositorio.prepararCategoriasIniciales()
            val categoria = repositorio.observarCategorias().first().first { it.tipo == TipoMovimiento.Gasto }
            val hoy = LocalDate.now()
            val valido = repositorio.registrarPagoUnico(NuevoPagoUnico("Internet", 12000, hoy, categoria.id)).toInt()
            val invalido = repositorio.insertar(
                PagoPendiente(descripcion = "Anterior", monto = -2000L, fechaVencimiento = Date(0), esCuota = false, pagado = false),
            ).toInt()
            assertThrows(IllegalArgumentException::class.java) {
                runBlocking { repositorio.pagarVencimientos(listOf(valido, invalido), hoy, "") }
            }
            assertThrows(IllegalArgumentException::class.java) {
                runBlocking { repositorio.pagarVencimientos(listOf(valido), hoy.plusDays(1), "") }
            }
            assertTrue(repositorio.observarMovimientos().first().isEmpty())
            assertEquals(2, repositorio.observarPagosPendientes().first().size)
        } finally {
            base.close()
        }
    }

    @Test
    fun editarDeudaConservaPagosPorDefectoYRetroactividadUsaLosMesesEfectivos() = runBlocking {
        val base = Room.inMemoryDatabaseBuilder(contexto, BaseDatosPayRoutine::class.java).build()
        try {
            val repositorio = RepositorioFinanzas(base)
            val zona = ZoneId.systemDefault()
            val primerMesPagado = LocalDate.now(zona).withDayOfMonth(1).minusMonths(3)
            val segundoMesPagado = primerMesPagado.plusMonths(1)
            val vencimiento = segundoMesPagado.plusMonths(1)
            val cronograma = generarCronogramaCuotas(50000, 5, vencimiento, PeriodicidadCuotas.Mensual, AjusteCuota.Ultima)
            repositorio.registrarDeuda(NuevaDeudaEnCuotas("Crédito", 50000, null, 0, cronograma))
            val ids = repositorio.observarPagos().first().map { it.id }
            repositorio.pagarVencimientos(listOf(ids[0]), primerMesPagado, "Primera")
            repositorio.pagarVencimientos(listOf(ids[1]), segundoMesPagado, "Segunda")
            val gastosOriginales = repositorio.observarMovimientos().first()

            val originales = repositorio.observarPagosConCategoria().first()
            assertTrue(runCatching { prepararEdicionDeuda(originales, "Equipo", null, 20002, false, null, zona) }.isFailure)
            val conservar = prepararEdicionDeuda(originales, "Equipo", null, 80000, false, null, zona)
            assertEquals(20000L, conservar.abonado)
            assertEquals(60000L, conservar.saldo)
            assertTrue(conservar.cambiosPorMes.isEmpty())
            repositorio.editarDeuda(conservar, zona)
            assertEquals(gastosOriginales, repositorio.observarMovimientos().first())
            assertEquals(listOf(10000L, 10000L, 20000L, 20000L, 20000L), repositorio.observarPagos().first().map { it.monto })

            val despues = repositorio.observarPagosConCategoria().first()
            val retroactivo = prepararEdicionDeuda(despues, "Equipo", null, 85000, true, null, zona)
            assertEquals(mapOf(YearMonth.from(primerMesPagado) to 7000L, YearMonth.from(segundoMesPagado) to 7000L),
                retroactivo.cambiosPorMes)
            val segundoGasto = gastosOriginales.first()
            val datosGasto = NuevoMovimiento("Equipo", TipoMovimiento.Gasto, 10000, primerMesPagado, null, "Segunda")
            repositorio.editarMovimiento(segundoGasto.id, datosGasto)
            assertTrue(runCatching { repositorio.editarDeuda(retroactivo, zona) }.exceptionOrNull() is IllegalArgumentException)
            assertEquals(despues.map { it.pago }, repositorio.observarPagos().first())
            assertEquals(listOf(10000L, 10000L), repositorio.observarMovimientos().first().map { it.monto })

            repositorio.editarMovimiento(segundoGasto.id, datosGasto.copy(fecha = segundoMesPagado))
            val plan = prepararEdicionDeuda(repositorio.observarPagosConCategoria().first(), "Equipo", null, 85000, true, null, zona)
            repositorio.editarDeuda(plan, zona)
            assertEquals(ids, repositorio.observarPagos().first().map { it.id })
            assertEquals(List(5) { 17000L }, repositorio.observarPagos().first().map { it.monto })
            assertEquals(gastosOriginales.map { it.copy(monto = 17000L) }, repositorio.observarMovimientos().first())
        } finally {
            base.close()
        }
    }

    @Test
    fun reprogramaCuotasYEliminaDeudaConOpcionesParaElHistorial() = runBlocking {
        val base = Room.inMemoryDatabaseBuilder(contexto, BaseDatosPayRoutine::class.java).build()
        try {
            val repositorio = RepositorioFinanzas(base)
            repositorio.registrarUsuario("María Pérez", "Mari")
            val usuarioId = requireNotNull(repositorio.observarUsuario().first()).id
            val zona = ZoneId.systemDefault()
            val hoy = LocalDate.now(zona)
            val cronograma = generarCronogramaCuotas(30000, 3, hoy, PeriodicidadCuotas.Mensual, AjusteCuota.Ultima)
            val id = repositorio.registrarDeuda(NuevaDeudaEnCuotas("Equipo", 30000, null, 0, cronograma, OpcionesAvisoPago())).toInt()
            repositorio.pagarVencimientos(listOf(id), hoy, "")
            val originales = repositorio.observarPagosConCategoria().first()
            val proximo = hoy.plusWeeks(2)
            val plan = prepararEdicionDeuda(originales, "Equipo", null, 43000, false,
                ReprogramacionCuotas(4, proximo, PeriodicidadCuotas.Semanal), zona)
            repositorio.editarDeuda(plan, zona)
            val editados = repositorio.observarPagosConCategoria().first()
            assertEquals(originales.map { it.pago.id }, editados.take(3).map { it.pago.id })
            assertEquals(listOf(hoy, proximo, proximo.plusWeeks(1), proximo.plusWeeks(2)),
                editados.map { it.pago.fechaVencimiento.toInstant().atZone(zona).toLocalDate() })
            assertEquals(3, base.recordatorioPagoDao().pendientesSeleccionados().size)
            assertTrue(runCatching { repositorio.eliminarPago(id, EliminacionPago.SinPagos) }.isFailure)

            repositorio.eliminarPago(id, EliminacionPago.ConservarPagos)
            val estado = EstadoPagos(cargando = false, pagos = repositorio.observarPagosConCategoria().first())
            assertTrue(estado.pendientes.isEmpty())
            assertTrue(estado.cuotasPorObligacion.isEmpty())
            assertTrue(estado.realizados(zona).single().fila.obligacionEliminada)
            val conservado = repositorio.observarMovimientosConCategoria().first().single()
            assertTrue(conservado.pagoEliminado)
            assertEquals(10000L, conservado.movimiento.monto)
            assertTrue(repositorio.observarConfiguracionesAvisosPago(usuarioId).first().isEmpty())
            assertTrue(base.recordatorioPagoDao().seleccionados().first().isEmpty())
            assertTrue(runCatching { repositorio.deshacerPago(id, conservado.movimiento.id) }.isFailure)

            val otra = repositorio.registrarDeuda(NuevaDeudaEnCuotas("Otra deuda", 30000, null, 0, cronograma)).toInt()
            repositorio.pagarVencimientos(listOf(otra), hoy, "")
            repositorio.eliminarPago(otra, EliminacionPago.DeshacerPagos)
            assertEquals(listOf(conservado), repositorio.observarMovimientosConCategoria().first())
            assertEquals(id, repositorio.observarPagos().first().single().id)
        } finally {
            base.close()
        }
    }

    @Test
    fun editaYEliminaPagoUnicoPendienteConSuRecordatorio() = runBlocking {
        val base = Room.inMemoryDatabaseBuilder(contexto, BaseDatosPayRoutine::class.java).build()
        try {
            val repositorio = RepositorioFinanzas(base)
            repositorio.registrarUsuario("María Pérez", "Mari")
            val zona = ZoneId.systemDefault()
            val hoy = LocalDate.now(zona)
            val categoria = repositorio.observarCategorias().first().first { it.tipo == TipoMovimiento.Gasto }
            val id = repositorio.registrarPagoUnico(NuevoPagoUnico("Luz", 10000, hoy, categoria.id, OpcionesAvisoPago())).toInt()
            val anterior = repositorio.observarPagos().first().single()
            repositorio.editarVencimiento(anterior, NuevoPagoUnico("Luz corregida", 12000, hoy.plusDays(5), null), zona)
            val editado = repositorio.observarPagosConCategoria().first().single()
            assertEquals(id, editado.pago.id)
            assertEquals("Luz corregida", editado.nombreObligacion)
            assertNull(editado.categoriaId)
            assertEquals(12000L, editado.pago.monto)
            assertEquals(hoy.plusDays(5), editado.pago.fechaVencimiento.toInstant().atZone(zona).toLocalDate())
            assertEquals(id, base.recordatorioPagoDao().pendientesSeleccionados().single().pago.id)
            assertTrue(runCatching { repositorio.editarVencimiento(anterior, NuevoPagoUnico("Otro", 1, hoy, null), zona) }.isFailure)
            repositorio.eliminarPago(id, EliminacionPago.SinPagos)
            assertTrue(repositorio.observarPagos().first().isEmpty())
            assertTrue(base.recordatorioPagoDao().seleccionados().first().isEmpty())
        } finally {
            base.close()
        }
    }

    @Test
    fun registraCuotasPendientesEnOrdenYDeshaceUnLoteEnUnaTransaccion() = runBlocking {
        val base = Room.inMemoryDatabaseBuilder(contexto, BaseDatosPayRoutine::class.java).build()
        try {
            val repositorio = RepositorioFinanzas(base)
            val hoy = LocalDate.now()
            val cronograma = generarCronogramaCuotas(36000, 3, hoy, PeriodicidadCuotas.Mensual, AjusteCuota.Ultima)
            repositorio.registrarDeuda(NuevaDeudaEnCuotas("Seguro", 36000, null, 0, cronograma))
            val cuotas = repositorio.observarPagos().first()
            val obligacion = requireNotNull(cuotas.first().obligacionId)
            val ids = cuotas.map { it.id }
            assertTrue(runCatching {
                repositorio.pagarVencimientos(listOf(ids.first(), ids.last()), hoy, "", obligacionOrdenada = obligacion)
            }.exceptionOrNull() is IllegalArgumentException)
            assertTrue(repositorio.observarMovimientos().first().isEmpty())
            repositorio.pagarVencimientos(ids.take(2), hoy, "Comprobante", obligacionOrdenada = obligacion)
            val pagadas = repositorio.observarPagos().first().filter { it.pagado }
            val referencias = pagadas.map { it.id to requireNotNull(it.movimientoId) }
            assertEquals(ids.take(2), referencias.map { it.first })

            val sqlite = base.openHelper.writableDatabase
            sqlite.execSQL("""CREATE TRIGGER fallo_deshacer_cuota BEFORE DELETE ON Movimiento
                WHEN OLD.id = ${referencias.last().second} BEGIN SELECT RAISE(ABORT, 'Prueba'); END""")
            assertTrue(runCatching { repositorio.deshacerCuotas(obligacion, referencias) }.exceptionOrNull() is SQLiteException)
            assertEquals(pagadas, repositorio.observarPagos().first().filter { it.pagado })
            assertEquals(2, repositorio.observarMovimientos().first().size)
            sqlite.execSQL("DROP TRIGGER fallo_deshacer_cuota")

            repositorio.deshacerCuotas(obligacion, referencias)
            assertEquals(ids, repositorio.observarPagosPendientes().first().map { it.pago.id })
            assertTrue(repositorio.observarMovimientos().first().isEmpty())
        } finally {
            base.close()
        }
    }

    @Test
    fun registraYPagaCuotasSinCategoriaConUnGastoPorVencimiento() = runBlocking {
        val base = Room.inMemoryDatabaseBuilder(contexto, BaseDatosPayRoutine::class.java).build()
        try {
            val repositorio = RepositorioFinanzas(base)
            val hoy = LocalDate.now()
            val cronograma = generarCronogramaCuotas(10000, 2, hoy, PeriodicidadCuotas.Mensual, AjusteCuota.Ultima)
            repositorio.registrarDeuda(NuevaDeudaEnCuotas("Crédito", 10000, null, 0, cronograma))

            val vencimientos = repositorio.observarPagosPendientes().first()
            assertEquals(2, vencimientos.size)
            assertTrue(vencimientos.all { it.nombreCategoria == null && it.pago.esCuota })
            val ids = vencimientos.map { it.pago.id }
            repositorio.pagarVencimientos(ids, hoy, "")

            val gastos = repositorio.observarMovimientosConCategoria().first()
            assertEquals(ids.toSet(), gastos.map { it.pagoId }.toSet())
            assertEquals(10000L, gastos.sumOf { it.movimiento.monto })
            assertTrue(gastos.all { it.movimiento.categoriaId == null && it.categoria == "Sin categoría" })
            assertTrue(repositorio.observarPagosPendientes().first().isEmpty())
        } finally {
            base.close()
        }
    }

    @Test
    fun registraCuatroDeDoceComoAntecedentesYLaQuintaQuedaPendienteSinAfectarElSaldo() = runBlocking {
        val base = Room.inMemoryDatabaseBuilder(contexto, BaseDatosPayRoutine::class.java).build()
        try {
            val repositorio = RepositorioFinanzas(base)
            repositorio.prepararCategoriasIniciales()
            val categoria = repositorio.observarCategorias().first().single { it.nombre == "Hogar" }
            val zona = ZoneId.systemDefault()
            val hoy = LocalDate.now(zona)
            val primera = hoy.withDayOfMonth(1).minusMonths(4)
            val cronograma = generarCronogramaCuotas(100000, 12, primera, PeriodicidadCuotas.Mensual, AjusteCuota.Ultima)
            val deuda = NuevaDeudaEnCuotas("Notebook", 100000, categoria.id, 4, cronograma)
            repositorio.registrarDeuda(deuda)
            repositorio.registrarDeuda(deuda.copy(nombre = "Deuda anterior", cuotasPagadas = 12))

            val estado = EstadoPagos(cargando = false, pagos = repositorio.observarPagosConCategoria().first())
            val cuotas = estado.cuotasPorObligacion.values.single { it.first().nombreObligacion == "Notebook" }
            assertEquals((1..12).toList(), cuotas.map { it.pago.cuotaActual })
            assertTrue(cuotas.all { it.pago.totalCuotas == 12 && it.nombreCategoria == "Hogar" })
            assertEquals(4, cuotas.count { it.pago.pagado })
            assertEquals(33332L, cuotas.filter { it.pago.pagado }.sumOf { it.pago.monto.toLong() })
            assertEquals(66668L, estado.pendientes.sumOf { it.pago.monto.toLong() })
            assertEquals((5..12).toList(), estado.pendientes.map { it.pago.cuotaActual })
            assertEquals("Deuda anterior", estado.obligaciones.single { it.realizadas == it.vencimientos.size }.nombre)
            val inicio = repositorio.observarInicio(flowOf(FechaLocal(hoy, zona))).first()
            assertEquals(5, inicio.pagosPendientes.single().pago.cuotaActual)
            assertTrue(repositorio.observarMovimientos().first().isEmpty())
            assertEquals(BigDecimal.ZERO, inicio.saldo)
        } finally {
            base.close()
        }
    }

    @Test
    fun registraPagosOrdenadosYLosReflejaEnInicioSinAfectarElSaldo() = runBlocking {
        val base = Room.inMemoryDatabaseBuilder(contexto, BaseDatosPayRoutine::class.java).build()
        try {
            val repositorio = RepositorioFinanzas(base)
            repositorio.prepararCategoriasIniciales()
            val categoria = repositorio.observarCategorias().first().single { it.nombre == "Servicios" }
            val zona = ZoneId.systemDefault()
            val hoy = LocalDate.now(zona)

            val seguro = repositorio.registrarPagoUnico(NuevoPagoUnico(" Seguro ", 55000, hoy.plusMonths(1), categoria.id))
            val internet = repositorio.registrarPagoUnico(NuevoPagoUnico("Internet", 24990, hoy, categoria.id))
            val vencido = repositorio.registrarPagoUnico(NuevoPagoUnico("Vencido", 12000, hoy.minusDays(2), categoria.id))
            val pendientes = repositorio.observarPagosPendientes().first()
            assertEquals(listOf(vencido, internet, seguro), pendientes.map { it.pago.id.toLong() })
            assertEquals(listOf("Vencido", "Internet", "Seguro"), pendientes.map { it.pago.descripcion })
            assertTrue(pendientes.all { it.nombreCategoria == "Servicios" && !it.pago.pagado && !it.pago.esCuota })
            assertEquals(3, pendientes.mapNotNull { it.pago.obligacionId }.toSet().size)
            assertEquals(24990L, pendientes[1].pago.monto)
            assertEquals(hoy, pendientes[1].pago.fechaVencimiento.toInstant().atZone(zona).toLocalDate())

            val inicio = repositorio.observarInicio(flowOf(FechaLocal(hoy, zona))).first()
            assertEquals(listOf(vencido, internet), inicio.pagosPendientes.map { it.pago.id.toLong() })
            assertEquals(BigDecimal.ZERO, inicio.saldo)
            assertTrue(repositorio.observarMovimientos().first().isEmpty())
        } finally {
            base.close()
        }
    }

    @Test
    fun validaCategoriaYRevierteUnAltaIncompletaYPermiteRestablecerLosDatos() = runBlocking {
        val base = Room.inMemoryDatabaseBuilder(contexto, BaseDatosPayRoutine::class.java).build()
        try {
            val repositorio = RepositorioFinanzas(base)
            repositorio.registrarUsuario("María Pérez", "Mari")
            assertTrue(repositorio.crearCategoriaPersonalizada("Facturas", TipoMovimiento.Gasto))
            val categorias = repositorio.observarCategorias().first()
            val categoria = categorias.single { it.nombre == "Facturas" }
            val sueldo = categorias.single { it.nombre == "Sueldo" }
            val datos = NuevoPagoUnico("Luz", 20000, LocalDate.now().plusDays(2), categoria.id)
            for (invalido in listOf(datos.copy(categoriaId = sueldo.id), datos.copy(categoriaId = -1), datos.copy(monto = 0), datos.copy(nombre = " "))) {
                assertTrue(runCatching { repositorio.registrarPagoUnico(invalido) }.exceptionOrNull() is IllegalArgumentException)
            }

            val sqlite = base.openHelper.writableDatabase
            sqlite.execSQL("CREATE TRIGGER fallar_vencimiento BEFORE INSERT ON PagoPendiente BEGIN SELECT RAISE(ABORT, 'Prueba'); END")
            assertTrue(runCatching { repositorio.registrarPagoUnico(datos) }.exceptionOrNull() is SQLiteException)
            assertTrue(repositorio.observarPagos().first().isEmpty())
            sqlite.query("SELECT COUNT(*) FROM ObligacionPago").use { cursor ->
                assertTrue(cursor.moveToFirst())
                assertEquals(0, cursor.getInt(0))
            }

            sqlite.execSQL("DROP TRIGGER fallar_vencimiento")
            repositorio.registrarPagoUnico(datos)
            repositorio.eliminarTodosLosDatos()
            assertTrue(repositorio.observarPagos().first().isEmpty())
            assertNull(repositorio.observarUsuario().first())
            assertEquals(16, repositorio.observarCategorias().first().size)
            assertTrue(repositorio.observarCategorias().first().all { it.esPredefinida })
        } finally {
            base.close()
        }
    }

    @Test
    fun migraDesdeVersionCuatroSinPerderPagosAnteriores() = runBlocking {
        val nombre = "rf81-${UUID.randomUUID()}.db"
        try {
            prepararBaseAnterior(nombre, 4) {
                execSQL("INSERT INTO PagoPendiente VALUES (7, 'Pendiente anterior', 20000.25, 0, 1, 2, 6, 0)")
                execSQL("INSERT INTO PagoPendiente VALUES (9, 'Pagado anterior', 10000, 0, 0, NULL, NULL, 1)")
            }
            val base = BaseDatosPayRoutine.crear(contexto, nombre)
            try {
                val repositorio = RepositorioFinanzas(base)
                val pagos = repositorio.observarPagos().first()
                assertEquals(listOf(7, 9), pagos.map { it.id })
                assertNull(pagos.first().obligacionId)
                assertEquals(20000L, pagos.first().monto)
                assertEquals(2, pagos.first().cuotaActual)
                assertEquals(6, pagos.first().totalCuotas)
                assertTrue(pagos.last().pagado)
                val pendiente = repositorio.observarPagosPendientes().first().single()
                assertEquals("Pendiente anterior", pendiente.pago.descripcion)
                assertNull(pendiente.nombreCategoria)
                assertEquals(14, base.openHelper.readableDatabase.version)
                val zona = ZoneId.systemDefault()
                val vencimiento = LocalDate.now(zona).plusDays(3)
                repositorio.editarVencimiento(pendiente.pago, NuevoPagoUnico("Cuota anterior", 22000, vencimiento, null), zona)
                val editada = repositorio.observarPagosPendientes().first().single().pago
                assertEquals(pendiente.pago.id, editada.id)
                assertTrue(editada.esCuota)
                assertEquals(pendiente.pago.cuotaActual, editada.cuotaActual)
                assertEquals(22000L, editada.monto)
            } finally {
                base.close()
            }
        } finally {
            contexto.deleteDatabase(nombre)
        }
        Unit
    }

    @Test
    fun migraLaVersionCincoLocalYConservaLasCuotasVinculadas() = runBlocking {
        val nombre = "pagos-v5-${UUID.randomUUID()}.db"
        try {
            prepararBaseAnterior(nombre, 4) {
                execSQL("CREATE TABLE ObligacionPago (id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, nombre TEXT NOT NULL, categoria_id INTEGER NOT NULL REFERENCES Categoria(id))")
                execSQL("CREATE INDEX index_ObligacionPago_categoria_id ON ObligacionPago(categoria_id)")
                execSQL("ALTER TABLE PagoPendiente ADD COLUMN obligacion_id INTEGER REFERENCES ObligacionPago(id)")
                execSQL("CREATE INDEX index_PagoPendiente_obligacion_id ON PagoPendiente(obligacion_id)")
                execSQL("UPDATE room_master_table SET identity_hash = 'a6b2aa185822f70d9d966a667ff31702' WHERE id = 42")
                execSQL("INSERT INTO Categoria VALUES (42, 'Servicios', 'Gasto', 1)")
                execSQL("INSERT INTO ObligacionPago VALUES (8, 'Computación', 42)")
                execSQL("INSERT INTO PagoPendiente VALUES (7, 'Cuota 1 de 2', 12000, 0, 1, 1, 2, 1, 8)")
                execSQL("INSERT INTO PagoPendiente VALUES (9, 'Cuota 2 de 2', 12000, 86400000, 1, 2, 2, 0, 8)")
                version = 5
            }
            val base = BaseDatosPayRoutine.crear(contexto, nombre)
            try {
                val repositorio = RepositorioFinanzas(base)
                val cuotas = repositorio.observarPagosConCategoria().first()
                assertEquals(14, base.openHelper.readableDatabase.version)
                assertEquals(listOf(8, 8), cuotas.map { it.pago.obligacionId })
                assertEquals(listOf(true, false), cuotas.map { it.pago.pagado })
                assertEquals("Computación", cuotas.first().nombreObligacion)
                assertEquals("Servicios", cuotas.first().nombreCategoria)
                assertNull(repositorio.obtenerRecordatorio())
            } finally {
                base.close()
            }
        } finally {
            contexto.deleteDatabase(nombre)
        }
        Unit
    }

    @Test
    fun migraLaVersionSeisYConservaPresupuestosRecordatoriosYPagos() = runBlocking {
        val nombre = "pagos-v6-${UUID.randomUUID()}.db"
        try {
            prepararBaseAnterior(nombre, 6) {
                execSQL("INSERT INTO Usuario VALUES ('perfil-anterior', 'María Pérez', 'Mari')")
                execSQL("INSERT INTO RecordatorioMovimiento VALUES ('perfil-anterior', 1, 1200, NULL, 0, 'Diaria', 'recordatorio', NULL)")
                execSQL("INSERT INTO PresupuestoMensual (anio, mes, modalidad, limiteGeneral, generado) VALUES (2026, 11, 'General', 80000, 0)")
                execSQL("INSERT INTO PagoPendiente VALUES (7, 'Pendiente anterior', 24000, 0, 0, NULL, NULL, 0)")
            }
            val base = BaseDatosPayRoutine.crear(contexto, nombre)
            try {
                val repositorio = RepositorioFinanzas(base)
                assertEquals(14, base.openHelper.readableDatabase.version)
                assertEquals("recordatorio", repositorio.obtenerRecordatorio()?.programacionId)
                assertTrue(repositorio.existePresupuesto(YearMonth.of(2026, 11)))
                val pago = repositorio.observarPagos().first().single()
                assertEquals("Pendiente anterior", pago.descripcion)
                assertNull(pago.obligacionId)
            } finally {
                base.close()
            }
        } finally {
            contexto.deleteDatabase(nombre)
        }
        Unit
    }

    @Test
    fun migraDesdeVersionSieteSinCrearGastosParaCuotasHistoricas() = runBlocking {
        val nombre = "pagos-v7-${UUID.randomUUID()}.db"
        try {
            prepararBaseAnterior(nombre, 7) {
                execSQL("INSERT INTO Categoria VALUES (42, 'Servicios', 'Gasto', 1)")
                execSQL("INSERT INTO ObligacionPago VALUES (8, 'Equipo', 42)")
                execSQL("INSERT INTO PagoPendiente VALUES (7, 'Cuota 1 de 2', 12000, 0, 1, 1, 2, 1, 8)")
                execSQL("INSERT INTO PagoPendiente VALUES (9, 'Cuota 2 de 2', 12000, 86400000, 1, 2, 2, 0, 8)")
            }
            val base = BaseDatosPayRoutine.crear(contexto, nombre)
            try {
                val repositorio = RepositorioFinanzas(base)
                assertEquals(14, base.openHelper.readableDatabase.version)
                val anterior = repositorio.observarPagos().first().first()
                assertTrue(anterior.pagado)
                assertNull(anterior.movimientoId)
                assertTrue(repositorio.observarMovimientos().first().isEmpty())
                repositorio.pagarVencimientos(listOf(9), LocalDate.now(), "")
                assertEquals(9, repositorio.observarMovimientosConCategoria().first().single().pagoId)
            } finally {
                base.close()
            }
        } finally {
            contexto.deleteDatabase(nombre)
        }
        Unit
    }

    @Test
    fun migraVersionOchoConservandoElVinculoPagoGastoYSinActivarAvisos() = runBlocking {
        val nombre = "pagos-v8-${UUID.randomUUID()}.db"
        try {
            prepararBaseAnterior(nombre, 8) {
                execSQL("INSERT INTO Usuario VALUES ('perfil-v8', 'Perfil anterior', 'Anterior')")
                execSQL("INSERT INTO Categoria VALUES (42, 'Servicios', 'Gasto', 1)")
                execSQL("INSERT INTO Movimiento (id, tipo, monto, fecha, categoria_id, nombre) VALUES (17, 'Gasto', 12000, 0, 42, 'Equipo')")
                execSQL("INSERT INTO ObligacionPago VALUES (8, 'Equipo', 42)")
                execSQL("INSERT INTO PagoPendiente VALUES (7, 'Equipo', 12000, 0, 0, NULL, NULL, 1, 8, 17)")
            }
            val base = BaseDatosPayRoutine.crear(contexto, nombre)
            try {
                val repositorio = RepositorioFinanzas(base)
                assertEquals(14, base.openHelper.readableDatabase.version)
                assertEquals(17, repositorio.observarPagos().first().single().movimientoId)
                assertEquals(7, repositorio.observarMovimientosConCategoria().first().single().pagoId)
                assertTrue(repositorio.observarConfiguracionesAvisosPago("perfil-v8").first().isEmpty())
            } finally {
                base.close()
            }
        } finally {
            contexto.deleteDatabase(nombre)
        }
        Unit
    }

    @Test
    fun migraPesosYConservaCuotasExcluidasMovimientosYConsejos() = runBlocking {
        val nombre = "pesos-v9-${UUID.randomUUID()}.db"
        try {
            prepararBaseAnterior(nombre, 9) {
                execSQL("INSERT INTO Usuario VALUES ('perfil-v9', 'Perfil anterior', 'Anterior')")
                execSQL("INSERT INTO Categoria VALUES (42, 'Servicios', 'Gasto', 1)")
                execSQL("INSERT INTO Movimiento VALUES (17, 'Gasto', 100.4, 0, 42, NULL, 'Cuota anterior')")
                execSQL("INSERT INTO Movimiento VALUES (18, 'Gasto', 1.6, 0, 404, NULL, 'Registro sin categoría')")
                execSQL("INSERT INTO ObligacionPago VALUES (8, 'Equipo', 42)")
                execSQL("INSERT INTO PagoPendiente VALUES (7, 'Cuota 1', 100.4, 0, 1, 1, 2, 1, 8, 17)")
                execSQL("INSERT INTO PagoPendiente VALUES (9, 'Cuota 2', 200.4, 86400000, 1, 2, 2, 0, 8, NULL)")
                execSQL("INSERT INTO PreferenciasAvisosPago VALUES ('perfil-v9', 1, 3, 1080, 'Semanal')")
                execSQL("INSERT INTO RecordatorioPago (vencimientoId) VALUES (7)")
                execSQL("INSERT INTO Presupuesto VALUES (21, 42, 50.4, 11, 2026)")
                execSQL("INSERT INTO Presupuesto VALUES (22, 404, 60.4, 11, 2026)")
            }
            val base = BaseDatosPayRoutine.crear(contexto, nombre)
            try {
                val repositorio = RepositorioFinanzas(base)
                val pagos = repositorio.observarPagos().first()
                assertEquals(301L, pagos.sumOf { it.monto })
                val movimientos = repositorio.observarMovimientosConCategoria().first().associateBy { it.movimiento.id }
                assertEquals(pagos.first().monto, movimientos.getValue(17).movimiento.monto)
                assertEquals("Sin categoría", movimientos.getValue(18).categoria)
                assertEquals(2L, movimientos.getValue(18).movimiento.monto)
                assertEquals(111L, repositorio.observarPresupuestos().first().sumOf { it.montoPresupuestado })
                val config = repositorio.observarConfiguracionesAvisosPago("perfil-v9").first().single().configuracion
                assertEquals(3, config.opciones.anticipacion)
                assertEquals("Semanal", config.opciones.frecuencia.name)
                repositorio.guardarConfiguracionAvisoPago("perfil-v9", 9, config.opciones.copy(minuto = 1230))
                assertTrue(base.recordatorioPagoDao().pendientesSeleccionados().isEmpty())
                repositorio.prepararConsejos()
                repositorio.prepararConsejos()
                assertEquals(4, repositorio.observarConsejos().first().size)
                repositorio.eliminarTodosLosDatos()
                assertEquals(4, repositorio.observarConsejos().first().size)
                assertTrue(repositorio.observarConfiguracionesAvisosPago("perfil-v9").first().isEmpty())
            } finally {
                base.close()
            }
        } finally {
            contexto.deleteDatabase(nombre)
        }
        Unit
    }

    @Test
    fun migraVersionOnceYConservaReferenciasAlEditarCategoria() = runBlocking {
        val nombre = "categorias-v11-${UUID.randomUUID()}.db"
        try {
            prepararBaseAnterior(nombre, 11) {
                execSQL("INSERT INTO Categoria VALUES (42, 'Servicios', 'Gasto', 1)")
                execSQL("INSERT INTO Movimiento (id, tipo, monto, fecha, categoria_id, nombre) VALUES (17, 'Gasto', 12000, 0, 42, 'Equipo')")
                execSQL("INSERT INTO Presupuesto (id, categoria_id, monto_presupuestado, mes, anio) VALUES (3, 42, 20000, 12, 2026)")
                execSQL("INSERT INTO ObligacionPago VALUES (8, 'Equipo', 42)")
                execSQL("INSERT INTO PagoPendiente VALUES (7, 'Equipo', 12000, 0, 0, NULL, NULL, 1, 8, 17)")
            }
            val base = BaseDatosPayRoutine.crear(contexto, nombre)
            try {
                val repositorio = RepositorioFinanzas(base)
                assertEquals(14, base.openHelper.readableDatabase.version)
                val categoria = repositorio.observarCategorias().first().single()
                assertNull(categoria.icono)
                repositorio.prepararCategoriasIniciales()
                assertTrue(repositorio.editarCategoria(categoria.id, "Equipo y servicios", TipoMovimiento.Gasto, IconoCategoria.Servicios, null))
                repositorio.prepararCategoriasIniciales()
                val editada = repositorio.observarCategorias().first().single { it.id == categoria.id }
                assertEquals(categoria.copy(nombre = "Equipo y servicios", icono = IconoCategoria.Servicios), editada)
                assertTrue(repositorio.observarCategorias().first().none { it.nombre == "Servicios" })
                assertEquals(7, repositorio.observarMovimientosConCategoria().first().single().pagoId)
                assertEquals(42, repositorio.observarPresupuestos().first().single().categoriaId)
                assertEquals("Equipo y servicios", repositorio.observarPagosConCategoria().first().single().nombreCategoria)
            } finally {
                base.close()
            }
        } finally {
            contexto.deleteDatabase(nombre)
        }
        Unit
    }

    @Test
    fun migraVersionDoceYConservaObligacionesYMovimientosExistentes() = runBlocking {
        val nombre = "pagos-v12-${UUID.randomUUID()}.db"
        try {
            prepararBaseAnterior(nombre, 12) {
                execSQL("INSERT INTO Movimiento (id, tipo, monto, fecha, nombre) VALUES (17, 'Gasto', 10000, 0, 'Equipo')")
                execSQL("INSERT INTO ObligacionPago VALUES (8, 'Equipo', NULL)")
                execSQL("INSERT INTO PagoPendiente VALUES (7, 'Cuota pagada', 10000, 0, 1, 1, 2, 1, 8, 17)")
                execSQL("INSERT INTO PagoPendiente VALUES (9, 'Cuota pendiente', 10000, 1, 1, 2, 2, 0, 8, NULL)")
            }
            val base = BaseDatosPayRoutine.crear(contexto, nombre)
            try {
                val repositorio = RepositorioFinanzas(base)
                val estado = EstadoPagos(cargando = false, pagos = repositorio.observarPagosConCategoria().first())
                assertEquals(14, base.openHelper.readableDatabase.version)
                assertEquals(9, estado.pendientes.single().pago.id)
                assertFalse(estado.pagos.any { it.obligacionEliminada })
                assertEquals(listOf(7, 9), estado.cuotasPorObligacion.getValue(8).map { it.pago.id })
                val gasto = repositorio.observarMovimientosConCategoria().first().single()
                assertEquals(7, gasto.pagoId)
                assertEquals(10000L, gasto.movimiento.monto)
                assertFalse(gasto.pagoEliminado)
            } finally {
                base.close()
            }
        } finally {
            contexto.deleteDatabase(nombre)
        }
        Unit
    }

    @Test
    fun migraHistorialDeBienvenidaInclusoSiLosRegistrosSeHabianEliminado() = runBlocking {
        for (teniaHistorial in listOf(false, true)) {
            val nombre = "bienvenida-v13-${UUID.randomUUID()}.db"
            try {
                prepararBaseAnterior(nombre, 13) {
                    execSQL("INSERT INTO Usuario VALUES ('perfil-v13', 'María Pérez', 'Mari')")
                    if (teniaHistorial) {
                        execSQL("""INSERT INTO PagoPendiente (descripcion, monto, fecha_vencimiento, es_cuota, pagado)
                            VALUES ('Pago anterior', 1000, 0, 0, 0)""")
                        execSQL("INSERT INTO Movimiento (tipo, monto, fecha, nombre) VALUES ('Gasto', 1000, 0, 'Gasto anterior')")
                        execSQL("DELETE FROM PagoPendiente")
                        execSQL("DELETE FROM Movimiento")
                    }
                }
                val base = BaseDatosPayRoutine.crear(contexto, nombre)
                try {
                    val repositorio = RepositorioFinanzas(base)
                    val usuario = requireNotNull(repositorio.observarUsuario().first())
                    assertEquals(14, base.openHelper.readableDatabase.version)
                    assertEquals("perfil-v13", usuario.id)
                    assertEquals(teniaHistorial, usuario.haRegistradoPagos)
                    assertEquals(teniaHistorial, usuario.haRegistradoMovimientos)
                    assertTrue(repositorio.observarPagos().first().isEmpty())
                    assertTrue(repositorio.observarMovimientos().first().isEmpty())
                } finally {
                    base.close()
                }
            } finally {
                contexto.deleteDatabase(nombre)
            }
        }
    }

    private fun prepararBaseAnterior(nombre: String, versionEsquema: Int, insertar: SQLiteDatabase.() -> Unit) {
        val esquema = instrumentacion.context.assets.open("${BaseDatosPayRoutine::class.java.name}/$versionEsquema.json")
            .bufferedReader().use { JSONObject(it.readText()).getJSONObject("database") }
        val archivo = contexto.getDatabasePath(nombre)
        archivo.parentFile?.mkdirs()
        SQLiteDatabase.openOrCreateDatabase(archivo, null).use { sqlite ->
            val entidades = esquema.getJSONArray("entities")
            for (i in 0 until entidades.length()) {
                val entidad = entidades.getJSONObject(i)
                val tabla = entidad.getString("tableName")
                sqlite.execSQL(entidad.getString("createSql").replace("\${TABLE_NAME}", tabla))
                val indices = entidad.optJSONArray("indices") ?: continue
                for (j in 0 until indices.length()) {
                    sqlite.execSQL(indices.getJSONObject(j).getString("createSql").replace("\${TABLE_NAME}", tabla))
                }
            }
            val consultas = esquema.getJSONArray("setupQueries")
            for (i in 0 until consultas.length()) sqlite.execSQL(consultas.getString(i))
            sqlite.version = versionEsquema
            sqlite.insertar()
        }
    }
}
