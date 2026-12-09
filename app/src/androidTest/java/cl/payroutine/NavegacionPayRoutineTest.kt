package cl.payroutine

import androidx.activity.ComponentActivity
import androidx.compose.material3.DatePickerDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.unit.dp
import androidx.test.ext.junit.runners.AndroidJUnit4
import cl.payroutine.datos.local.PreferenciasTema
import cl.payroutine.datos.local.dao.MovimientoConCategoria
import cl.payroutine.datos.local.dao.PagoConCategoria
import cl.payroutine.datos.local.entidad.Movimiento
import cl.payroutine.datos.local.entidad.PagoPendiente
import cl.payroutine.datos.local.entidad.TipoMovimiento
import cl.payroutine.datos.local.entidad.Usuario
import cl.payroutine.ui.navegacion.NavegacionPayRoutine
import cl.payroutine.ui.pantallas.fechaEnPantalla
import cl.payroutine.ui.pantallas.montoEnPantalla
import cl.payroutine.ui.pantallas.rangoEnPantalla
import cl.payroutine.ui.theme.PayRoutineTheme
import cl.payroutine.viewmodel.EstadoPerfil
import cl.payroutine.viewmodel.EstadoEdicionPerfil
import cl.payroutine.viewmodel.EstadoBorrado
import cl.payroutine.viewmodel.EstadoPagos
import cl.payroutine.viewmodel.FechaLocal
import cl.payroutine.viewmodel.calcularInicio
import java.time.LocalDate
import java.time.YearMonth
import java.time.ZoneOffset
import java.util.Date
import java.util.UUID
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class NavegacionPayRoutineTest {
    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()

    @Test
    fun lasGuiasDeInicioAcompananLosEnlacesYSeOcultanPorSeparado() {
        var perfil by mutableStateOf(usuario)
        compose.setContent {
            PayRoutineTheme {
                NavegacionPayRoutine(
                    EstadoPerfil(cargando = false, usuario = perfil),
                    calcularInicio(fecha, emptyList(), emptyList(), perfil), {}, registrar = { _, _ -> },
                )
            }
        }
        compose.onNodeWithText("Añade tu primer pago").performScrollTo().assertIsDisplayed()
        compose.onNodeWithText("Añade tu primer gasto o ingreso").performScrollTo().assertIsDisplayed()
        compose.onNode(hasText("Ver pagos") and hasClickAction()).performScrollTo().performClick()
        ver("Pagos pendientes")
        ver("Noviembre 2026")
        tocar("Inicio")
        compose.onNode(hasText("Ver todos") and hasClickAction()).performScrollTo().performClick()
        compose.onNodeWithContentDescription("Elegir mes y año").assertIsDisplayed()
        tocar("Inicio")

        compose.runOnIdle { perfil = perfil.copy(haRegistradoPagos = true) }
        compose.onNodeWithText("Añade tu primer pago").assertDoesNotExist()
        compose.onNodeWithText("Añade tu primer gasto o ingreso").performScrollTo().assertIsDisplayed()
        compose.runOnIdle { perfil = perfil.copy(haRegistradoMovimientos = true) }
        compose.onNodeWithText("Añade tu primer gasto o ingreso").assertDoesNotExist()
    }

    @Test
    fun gestoDeTarjetaTienePrioridadYEliminarRequiereConfirmacion() {
        iniciarConPerfil()
        ver("Hola, Mari")
        deslizar("Hola, Mari", avanzar = true)
        compose.onNodeWithContentDescription("Elegir mes y año").assertIsDisplayed()
        val tarjeta = compose.onNode(hasText("Alimentación ·", substring = true) and hasClickAction())
        val inicial = tarjeta.getUnclippedBoundsInRoot().left
        tarjeta.performTouchInput {
            down(Offset(width * 0.2f, center.y))
            moveBy(Offset(32.dp.toPx(), 0f))
        }
        assertTrue(tarjeta.getUnclippedBoundsInRoot().left > inicial)
        tarjeta.performTouchInput { up() }
        assertEquals(inicial, tarjeta.getUnclippedBoundsInRoot().left)

        tarjeta.performTouchInput { swipeRight() }
        val editar = compose.onNodeWithContentDescription("Editar").assertIsDisplayed()
        val eliminar = compose.onNodeWithContentDescription("Eliminar").assertIsDisplayed()
        assertTrue(eliminar.getUnclippedBoundsInRoot().left < editar.getUnclippedBoundsInRoot().left)
        compose.onNodeWithText("Editar").assertDoesNotExist()
        compose.onNodeWithText("Eliminar").assertDoesNotExist()
        compose.onNodeWithContentDescription("Elegir mes y año").assertIsDisplayed()
        eliminar.performClick()
        ver("¿Eliminar movimiento?")
        tocar("Cancelar")
        ver("Compra de prueba")
    }

    @Test
    fun desdeInicioYMovimientosUnGastoVinculadoOfreceDeshacerElPago() {
        val compra = inicio.movimientos.first()
        val gastoPagado = compra.copy(movimiento = compra.movimiento.copy(nombre = "Pago de prueba"), pagoId = 81)
        val datos = inicio.copy(movimientos = listOf(gastoPagado) + inicio.movimientos.drop(1))
        compose.setContent {
            PayRoutineTheme {
                NavegacionPayRoutine(EstadoPerfil(cargando = false, usuario = usuario), datos, {}, registrar = { _, _ -> })
            }
        }
        val tarjeta = compose.onNode(hasText("Pago de prueba") and hasClickAction())
        val editar = compose.onNodeWithContentDescription("Editar")
        val deshacer = compose.onNodeWithContentDescription("Deshacer pago")
        for (seccion in listOf("Inicio", "Movimientos")) {
            if (seccion == "Movimientos") tocar(seccion)
            tarjeta.performScrollTo().performTouchInput { swipeRight() }
            deshacer.assertIsDisplayed()
            editar.assertIsDisplayed()
            compose.onNodeWithContentDescription("Eliminar").assertDoesNotExist()
            compose.onNodeWithText("Deshacer pago").assertDoesNotExist()

            if (seccion == "Inicio") {
                editar.performClick()
                ver("Editar fecha y nota")
                volver()
                tarjeta.performScrollTo().performTouchInput { swipeRight() }
            }
            deshacer.performClick()
            ver("¿Deshacer pago?")
            ver("«Pago de prueba» volverá a Pendientes y se retirará el gasto.")
            tocar("Cancelar")
            volver()
        }
    }

    @Test
    fun gestosDePagosPrefierenPestanasInternasAntesQueElDestinoPrincipal() {
        iniciarConPerfil()
        tocar("Pagos")
        ver("Pagos pendientes")
        deslizar("Pagos pendientes", avanzar = true)
        ver("Historial de pagos")
        compose.onNodeWithText("Resumen mensual").assertDoesNotExist()
        deslizar("Historial de pagos", avanzar = true)
        ver("Todos los pagos")
        deslizar("Todos los pagos", avanzar = false)
        deslizar("Historial de pagos", avanzar = false)
        ver("Pagos pendientes")
    }

    @Test
    fun otrosMuestraLaPistaUnaSolaVezEnLaPrimeraTarjetaDeslizable() {
        val contexto = compose.activity.applicationContext
        val nombre = "guia-pagos-${UUID.randomUUID()}"
        val preferencias = PreferenciasTema(contexto, nombre)
        preferencias.registrarGuiaDeslizamiento()
        val vencimiento = Date.from(fecha.hoy.atStartOfDay(fecha.zona).toInstant())
        val historico = PagoPendiente(
            id = 1, descripcion = "Pago histórico", monto = 3000L,
            fechaVencimiento = vencimiento, esCuota = false, pagado = true,
        )
        val primero = historico.copy(id = 2, descripcion = "Luz", pagado = false)
        val segundo = historico.copy(id = 3, descripcion = "Agua", pagado = false)
        var pagos by mutableStateOf(EstadoPagos(cargando = false, pagos = listOf(PagoConCategoria(historico, "Servicios"))))
        try {
            compose.setContent {
                PayRoutineTheme {
                    NavegacionPayRoutine(EstadoPerfil(cargando = false, usuario = usuario), inicio, {},
                        estadoPagos = pagos, preferenciasGuia = preferencias, registrar = { _, _ -> },
                    )
                }
            }
            tocar("Pagos")
            tocar("Otros")
            ver("Pago histórico")
            compose.onNodeWithContentDescription("Editar").assertDoesNotExist()
            assertTrue(preferencias.guiaDeslizamientoPagosPendiente)

            tocar("Pendientes")
            compose.runOnIdle {
                pagos = pagos.copy(pagos = pagos.pagos + listOf(PagoConCategoria(primero, "Servicios"), PagoConCategoria(segundo, "Servicios")))
            }
            compose.mainClock.autoAdvance = false
            tocar("Otros")
            compose.waitUntil(10_000) {
                compose.mainClock.advanceTimeByFrame()
                compose.onAllNodesWithContentDescription("Editar").fetchSemanticsNodes().isNotEmpty()
            }
            compose.onAllNodesWithContentDescription("Editar").assertCountEquals(1)
            val tarjeta = compose.onNodeWithText("Luz")
            val segunda = compose.onNodeWithText("Agua")
            assertTrue(tarjeta.getUnclippedBoundsInRoot().left > segunda.getUnclippedBoundsInRoot().left)
            assertFalse(PreferenciasTema(contexto, nombre).guiaDeslizamientoPagosPendiente)
            compose.mainClock.advanceTimeBy(2_000)
            compose.onNodeWithContentDescription("Editar").assertDoesNotExist()

            tocar("Pendientes")
            tocar("Otros")
            compose.mainClock.advanceTimeBy(800)
            compose.onNodeWithContentDescription("Editar").assertDoesNotExist()
        } finally {
            compose.mainClock.autoAdvance = true
            contexto.deleteSharedPreferences(nombre)
        }
    }

    @Test
    fun otrosMantieneLasAccionesSegunEstadoYElDetalleVuelveAlPagoOriginal() {
        val fechaPago = Date.from(fecha.hoy.atStartOfDay(fecha.zona).toInstant())
        val gasto = inicio.movimientos.first().copy(
            movimiento = inicio.movimientos.first().movimiento.copy(nombre = "Seguro pagado"),
            pagoId = 82,
        )
        val datos = inicio.copy(movimientos = listOf(gasto))
        val seguro = PagoPendiente(
            id = 82, descripcion = "Seguro pagado", monto = gasto.movimiento.monto,
            fechaVencimiento = fechaPago, esCuota = false, pagado = true, movimientoId = gasto.movimiento.id,
        )
        val luz = seguro.copy(id = 83, descripcion = "Luz pendiente", pagado = false, movimientoId = null)
        val pagos = EstadoPagos(cargando = false, pagos = listOf(PagoConCategoria(seguro, "Servicios", fechaPago = fechaPago),
            PagoConCategoria(luz, "Servicios")))
        compose.setContent {
            PayRoutineTheme {
                NavegacionPayRoutine(EstadoPerfil(cargando = false, usuario = usuario), datos, {}, registrar = { _, _ -> },
                    estadoPagos = pagos,
                )
            }
        }
        tocar("Pagos")
        tocar("Pagados")
        tocar("Seguro pagado")
        ver("Detalle de pago realizado")
        tocar("Ir a pago")
        ver("Detalle del pago")
        volver()
        volver()

        tocar("Otros")
        val pagado = compose.onNode(hasText("Seguro pagado") and hasClickAction())
        pagado.performTouchInput { swipeRight() }
        compose.onNodeWithContentDescription("Deshacer pago").assertIsDisplayed()
        compose.onNodeWithContentDescription("Editar").performClick()
        ver("Editar fecha y nota")
        volver()

        val pendiente = compose.onNode(hasText("Luz pendiente") and hasClickAction())
        pendiente.performTouchInput { swipeRight() }
        compose.onNodeWithContentDescription("Eliminar").performClick()
        ver("¿Eliminar pago?")
        tocar("Cancelar")
        pendiente.performClick()
        ver("Detalle del pago")
    }

    private fun deslizar(texto: String, avanzar: Boolean) {
        compose.onNodeWithText(texto).performTouchInput {
            val izquierda = Offset(width * 0.08f, center.y)
            val derecha = Offset(width * 0.92f, center.y)
            if (avanzar) swipe(derecha, izquierda) else swipe(izquierda, derecha)
        }
    }

    @Test
    fun movimientosPaginarRepiteMesYRetrocedeSiSeEliminaLaUltimaFila() {
        val base = inicio.movimientos.first()
        val datos = mutableStateOf(inicio.copy(movimientos = (1..21).map { id ->
            base.copy(movimiento = base.movimiento.copy(id = id, nombre = "Movimiento $id"))
        }))
        compose.setContent {
            PayRoutineTheme {
                NavegacionPayRoutine(EstadoPerfil(cargando = false, usuario = usuario), datos.value, {}, registrar = { _, _ -> })
            }
        }
        tocar("Movimientos")
        ver("Noviembre 2026")
        ver("Movimiento 21")
        compose.onNode(hasScrollToIndexAction()).performScrollToNode(hasText("Página 1 de 2"))
        ver("Página 1 de 2")
        tocar("Siguiente")
        ver("Noviembre 2026")
        ver("Movimiento 1")
        ver("Página 2 de 2")
        tocar("Inicio")
        tocar("Movimientos")
        ver("Movimiento 1")
        compose.runOnIdle { datos.value = datos.value.copy(movimientos = datos.value.movimientos.drop(1)) }
        ver("Movimiento 21")
        compose.onNodeWithText("Página 2 de 2").assertDoesNotExist()
    }

    @Test
    @OptIn(ExperimentalMaterial3Api::class)
    fun selectorYRangoDeMovimientosSeSincronizanYLimpiarVuelveAlMesActual() {
        val noviembre = YearMonth.from(fecha.hoy)
        val octubre = noviembre.minusMonths(1)
        val diciembre = noviembre.plusMonths(1)
        val original = inicio.movimientos.first()
        fun movimiento(id: Int, nombre: String, dia: LocalDate) = original.copy(
            movimiento = original.movimiento.copy(
                id = id, nombre = nombre, fecha = Date.from(dia.atStartOfDay(fecha.zona).toInstant()),
            ),
        )
        val datos = inicio.copy(movimientos = listOf(
            movimiento(1, "Gasto de octubre", octubre.atEndOfMonth()),
            movimiento(2, "Primer día del mes", noviembre.atDay(1)),
            movimiento(3, "Gasto dentro del rango", noviembre.atDay(19)),
            movimiento(4, "Último día del mes", noviembre.atEndOfMonth()),
            movimiento(5, "Gasto de diciembre", diciembre.atDay(1)),
        ))
        compose.setContent {
            PayRoutineTheme {
                NavegacionPayRoutine(EstadoPerfil(cargando = false, usuario = usuario), datos, {}, registrar = { _, _ -> })
            }
        }

        tocar("Movimientos")
        ver("Noviembre 2026")
        ver(rangoEnPantalla(noviembre.atDay(1), noviembre.atEndOfMonth()))
        ver("Primer día del mes")
        ver("Último día del mes")
        compose.onNodeWithText("Gasto de octubre").assertDoesNotExist()
        compose.onNodeWithText("Gasto de diciembre").assertDoesNotExist()

        val desde = noviembre.atDay(18)
        val hasta = noviembre.atDay(20)
        compose.onNodeWithContentDescription("Rango de fechas").performClick()
        for (dia in listOf(desde, hasta)) {
            val descripcion = requireNotNull(DatePickerDefaults.dateFormatter().formatDate(
                dia.atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli(),
                compose.activity.resources.configuration.locales[0], forContentDescription = true,
            ))
            compose.onNode(hasText(descripcion, substring = true) and hasClickAction()).performClick()
        }
        tocar("Aplicar rango")
        compose.onAllNodesWithText(rangoEnPantalla(desde, hasta)).assertCountEquals(2)
        ver("Gasto dentro del rango")
        compose.onNodeWithText("Primer día del mes").assertDoesNotExist()
        compose.onNodeWithText("Último día del mes").assertDoesNotExist()

        compose.onNodeWithContentDescription("Mes anterior").performClick()
        ver("Octubre 2026")
        ver(rangoEnPantalla(octubre.atDay(1), octubre.atEndOfMonth()))
        ver("Gasto de octubre")
        compose.onNodeWithText("Gasto dentro del rango").assertDoesNotExist()
        compose.onNodeWithContentDescription("Elegir mes y año").performClick()
        compose.onNodeWithContentDescription("Elegir mes").performClick()
        compose.onNodeWithText("Diciembre").performScrollTo().performClick()
        tocar("Aplicar")
        ver("Diciembre 2026")
        ver(rangoEnPantalla(diciembre.atDay(1), diciembre.atEndOfMonth()))
        ver("Gasto de diciembre")

        tocar("Limpiar filtros")
        ver("Noviembre 2026")
        ver(rangoEnPantalla(noviembre.atDay(1), noviembre.atEndOfMonth()))
        ver("Gasto dentro del rango")
        compose.onNodeWithText("Gasto de diciembre").assertDoesNotExist()
    }

    @Test
    fun avisoDePagoAbreElVencimientoCorrecto() {
        val estadoPagos = EstadoPagos(cargando = false, pagos = inicio.pagosPendientes.map { PagoConCategoria(it.pago, "Servicios") })
        compose.setContent {
            PayRoutineTheme {
                NavegacionPayRoutine(
                    estado = EstadoPerfil(cargando = false, usuario = usuario),
                    inicio = inicio,
                    reintentarCarga = {},
                    estadoPagos = estadoPagos,
                    usuarioDelAviso = usuario.id,
                    vencimientoDelAviso = estadoPagos.pagos.first().pago.id,
                    registrar = { _, _ -> },
                )
            }
        }
        ver("Detalle del pago")
        ver(estadoPagos.pagos.first().pago.descripcion)
    }

    @Test
    fun avisoMensualAbrePresupuesto() {
        compose.setContent {
            PayRoutineTheme {
                NavegacionPayRoutine(
                    estado = EstadoPerfil(cargando = false, usuario = usuario),
                    inicio = inicio,
                    reintentarCarga = {},
                    usuarioDelAviso = usuario.id,
                    avisoDePresupuesto = true,
                    registrar = { _, _ -> },
                )
            }
        }
        ver("Presupuesto mensual")
        ver("Definir presupuesto")
    }

    @Test
    fun primerUsoVuelveABienvenidaYPerfilGuardadoAbreInicio() {
        val estado = mutableStateOf(EstadoPerfil(cargando = false))
        compose.setContent {
            PayRoutineTheme {
                NavegacionPayRoutine(estado.value, null, {}) { nombre, apodo ->
                    estado.value = estado.value.copy(usuario = usuario.copy(nombreCompleto = nombre, apodo = apodo))
                }
            }
        }

        tocar("Comenzar")
        ver("Tu perfil")
        atrasAndroid()
        ver("Comenzar")
        tocar("Comenzar")
        volver()
        ver("Comenzar")
        tocar("Comenzar")
        val campos = compose.onAllNodes(hasSetTextAction())
        campos[0].performTextInput("María Pérez")
        campos[1].performTextInput("Mari")
        tocar("Guardar y continuar")
        ver("Hola, Mari")
        compose.onNodeWithText("Comenzar").assertDoesNotExist()
    }

    @Test
    fun editarPerfilPrecargaValidaCancelaYActualizaAjustesEInicio() {
        val estado = mutableStateOf(EstadoPerfil(cargando = false, usuario = usuario))
        compose.setContent {
            PayRoutineTheme {
                NavegacionPayRoutine(
                    estado = estado.value,
                    inicio = inicio,
                    reintentarCarga = {},
                    prepararEdicion = { estado.value = estado.value.copy(edicion = EstadoEdicionPerfil.Disponible) },
                    guardarEdicion = { nombre, apodo ->
                        val actual = estado.value
                        estado.value = actual.copy(
                            usuario = requireNotNull(actual.usuario).copy(nombreCompleto = nombre.trim(), apodo = apodo.trim()),
                            edicion = EstadoEdicionPerfil.Guardada,
                        )
                    },
                    registrar = { _, _ -> },
                )
            }
        }
        compose.onNodeWithContentDescription("Ajustes").performClick()
        ver(usuario.nombreCompleto)
        tocar("Editar perfil")
        val campos = compose.onAllNodes(hasSetTextAction())
        campos[0].assertTextContains(usuario.nombreCompleto)
        campos[1].assertTextContains(usuario.apodo)
        campos[0].performTextReplacement("   ")
        campos[1].performTextReplacement("   ")
        tocar("Guardar cambios")
        compose.onAllNodesWithText("Este campo es obligatorio").assertCountEquals(2)
        campos[1].performTextReplacement("Cancelado")
        tocar("Cancelar")
        esperarAjustes()
        ver(usuario.apodo)
        ver(usuario.nombreCompleto)

        tocar("Editar perfil")
        campos[0].performTextReplacement("Sin guardar")
        atrasAndroid()
        esperarAjustes()
        ver(usuario.nombreCompleto)
        tocar("Editar perfil")
        campos[0].performTextReplacement("  Ángela O'Neill  ")
        campos[1].performTextReplacement("  Ángie  ")
        tocar("Guardar cambios")
        esperarAjustes()
        ver("Ángela O'Neill")
        ver("Ángie")
        ver("Á")
        volver()
        ver("Hola, Ángie")
    }

    private fun esperarAjustes() {
        compose.waitUntil(5_000) { compose.onNodeWithText("Ajustes").isDisplayed() }
    }

    @Test
    fun privacidadCancelaReintentaYReiniciaLaNavegacion() {
        val estado = mutableStateOf(EstadoPerfil(cargando = false, usuario = usuario))
        var intentos = 0
        compose.setContent {
            PayRoutineTheme {
                NavegacionPayRoutine(
                    estado = estado.value,
                    inicio = inicio,
                    reintentarCarga = {},
                    eliminarDatos = {
                        intentos++
                        estado.value = if (intentos == 1) estado.value.copy(borrado = EstadoBorrado.Error)
                        else EstadoPerfil(cargando = false)
                    },
                    limpiarErrorBorrado = { estado.value = estado.value.copy(borrado = EstadoBorrado.Disponible) },
                    registrar = { nombre, apodo ->
                        estado.value = EstadoPerfil(
                            cargando = false,
                            usuario = Usuario("48bb0e67-a52f-4468-b198-e47897f5c40d", nombre, apodo),
                        )
                    },
                )
            }
        }
        compose.onNodeWithContentDescription("Ajustes").performClick()
        tocar("Datos y privacidad")
        tocar("Exportar datos")
        ver("Esta funcionalidad aún no está disponible. Será incorporada en una próxima actualización de PayRoutine.")
        tocar("Entendido")
        tocar("Información de privacidad")
        ver("Qué datos se guardan")
        volver()
        tocar("Eliminar todos los datos")
        ver("¿Eliminar todos los datos?")
        tocar("Cancelar")
        compose.onNodeWithText("¿Eliminar todos los datos?").assertDoesNotExist()
        org.junit.Assert.assertEquals(0, intentos)

        tocar("Eliminar todos los datos")
        val confirmar = compose.onNode(hasText("Eliminar todos los datos") and hasAnyAncestor(isDialog()))
        confirmar.performClick()
        ver("No se pudieron eliminar los datos. Puedes volver a intentarlo.")
        confirmar.performClick()
        ver("Comenzar")
        compose.onNodeWithText("Datos y privacidad").assertDoesNotExist()

        tocar("Comenzar")
        val campos = compose.onAllNodes(hasSetTextAction())
        campos[0].performTextInput("Nuevo perfil")
        campos[1].performTextInput("Nuevo")
        tocar("Guardar y continuar")
        ver("Hola, Nuevo")
        compose.onNodeWithContentDescription("Volver").assertDoesNotExist()
    }

    @Test
    fun formularioYDetallesRegresanAlOrigenTrasToquesRepetidos() {
        iniciarConPerfil()
        ver("Hola, Mari")
        abrirMovimiento("Últimos movimientos")
        tocar("Alimentación ·", parcial = true)
        ver("Detalle")
        ver("Compra de prueba")
        atrasAndroid()
        ver("Últimos movimientos")

        tocar("Ver todos")
        ver("Todos")
        tocar("Movimientos")
        abrirMovimiento("Todos")
        tocar("Transporte ·", parcial = true)
        ver("Detalle")
        ver("Pasaje de prueba")
        volver()
        ver("Todos")
        atrasAndroid()
        ver("Hola, Mari")
    }

    @Test
    fun ajustesPresupuestoPagosYResumenConservanSuRutaDeRegreso() {
        iniciarConPerfil()
        compose.onNodeWithContentDescription("Notificaciones").performClick()
        ver("Notificaciones")
        atrasAndroid()
        compose.onNodeWithContentDescription("Ajustes").performClick()
        tocar("Categorías")
        ver("Ingresos")
        volver()
        tocar("Recordatorios")
        tocar("Recordatorio de ingresos y gastos")
        ver("Activar recordatorios")
        atrasAndroid()
        ver("Recordatorio mensual de presupuesto")
        atrasAndroid()
        tocar("Consejos de ahorro")
        ver("Anota tus gastos hormiga")
        ver("Ahorra apenas recibas tu ingreso")
        volver()
        ver("Mari")
        volver()
        ver("Hola, Mari")

        tocar("Presupuesto")
        ver("Presupuesto mensual")
        ver("Sin presupuesto")
        tocar("Definir presupuesto")
        ver("Editar presupuesto")
        volver()
        ver("Presupuesto mensual")

        tocar("Inicio")
        tocar("Próximo pago: Tarjeta de crédito")
        ver("Detalle del pago")
        volver()
        tocar("Ver pagos")
        ver("Pagos pendientes")
        tocar("Calendario")
        ver("Noviembre 2026")
        val vencimiento = fechaEnPantalla(fecha.hoy.plusDays(4))
        compose.onNodeWithContentDescription("$vencimiento, con vencimientos pendientes").performClick()
        ver("Vencimientos pendientes")
        tocar("Tarjeta de crédito")
        ver("Detalle del pago")
        volver()
        ver("Vencimientos pendientes")
        atrasAndroid()
        tocar("Pagados")
        ver("Historial de pagos")
        tocar("Pendientes")
        ver("Pagos pendientes")
        tocar("Tarjeta de crédito")
        ver("Detalle del pago")
        ver("Servicios")
        volver()
        compose.onNodeWithContentDescription("Nuevo pago pendiente").performClick()
        ver("Guardar pago pendiente")
        atrasAndroid()
        ver("Pagos pendientes")

        tocar("Resumen")
        ver("Resumen mensual")
        tocar("Resumen")
        atrasAndroid()
        ver("Hola, Mari")
    }

    private fun iniciarConPerfil() {
        compose.setContent {
            PayRoutineTheme {
                NavegacionPayRoutine(
                    EstadoPerfil(cargando = false, usuario = usuario), inicio, {},
                    consejos = cl.payroutine.datos.local.consejosPredefinidos,
                    estadoPagos = EstadoPagos(
                        cargando = false,
                        pagos = inicio.pagosPendientes.map { PagoConCategoria(it.pago, "Servicios") },
                    ),
                ) { _, _ -> }
            }
        }
    }

    @Test
    fun avisoDeMovimientosAbreFormularioYSeConsumeUnaVez() {
        val aviso = mutableStateOf<String?>(usuario.id)
        compose.setContent {
            PayRoutineTheme {
                NavegacionPayRoutine(
                    EstadoPerfil(cargando = false, usuario = usuario), inicio, {},
                    usuarioDelAviso = aviso.value,
                    consumirAviso = { aviso.value = null },
                ) { _, _ -> }
            }
        }
        ver("Nuevo gasto")
        tocar("Ingreso")
        ver("Nuevo ingreso")
        atrasAndroid()
        ver("Hola, Mari")
    }

    @Test
    fun resumenPermiteElegirMesYAnioYReflejaCambiosSinSalir() {
        val datos = mutableStateOf(inicio)
        compose.setContent {
            PayRoutineTheme {
                NavegacionPayRoutine(EstadoPerfil(cargando = false, usuario = usuario), datos.value, {}) { _, _ -> }
            }
        }
        tocar("Resumen")
        ver("Noviembre 2026")
        ver("Alimentación")
        ver("Transporte")
        compose.onNodeWithContentDescription("Mes anterior").performClick()
        ver("Octubre 2026")
        ver("No hay movimientos registrados en este período.")
        compose.onAllNodesWithText(montoEnPantalla(0)).assertCountEquals(3)
        ver("No hay gastos registrados en este período.")

        compose.onNodeWithContentDescription("Elegir mes y año").performClick()
        compose.onNodeWithContentDescription("Elegir año").performClick()
        tocar("2025")
        compose.onNodeWithContentDescription("Elegir mes").performClick()
        compose.onNodeWithText("Noviembre").performScrollTo().performClick()
        tocar("Aplicar")
        ver("Noviembre 2025")
        ver("No hay movimientos registrados en este período.")

        compose.onNodeWithContentDescription("Elegir mes y año").performClick()
        compose.onNodeWithContentDescription("Elegir año").performClick()
        tocar("2026")
        tocar("Aplicar")
        ver("Noviembre 2026")
        ver("Alimentación")
        compose.runOnIdle {
            datos.value = calcularInicio(inicio.fecha, emptyList(), emptyList())
        }
        ver("Noviembre 2026")
        ver("No hay movimientos registrados en este período.")
        atrasAndroid()
        ver("Hola, Mari")
    }

    @Test
    fun inicioReflejaCambiosYElDetalleRespetaElIdAunqueSeReordeneLaLista() {
        val datos = mutableStateOf(calcularInicio(fecha, emptyList(), emptyList()))
        compose.setContent {
            PayRoutineTheme {
                NavegacionPayRoutine(EstadoPerfil(cargando = false, usuario = usuario), datos.value, {}) { _, _ -> }
            }
        }
        ver("Noviembre 2026")
        ver("Todavía no tienes movimientos registrados.")
        ver("No tienes pagos vencidos ni por vencer este mes.")
        compose.onAllNodesWithText(montoEnPantalla(0)).assertCountEquals(3)

        compose.runOnIdle { datos.value = inicio }
        ver("Próximo pago: Tarjeta de crédito")
        ver("Vence en 4 días · ${montoEnPantalla(120000)}")
        tocar("Alimentación ·", parcial = true)
        ver("Compra de prueba")
        compose.runOnIdle {
            datos.value = inicio.copy(movimientos = inicio.movimientos.reversed())
        }
        ver("Compra de prueba")
        compose.runOnIdle {
            datos.value = inicio.copy(movimientos = inicio.movimientos.filter { it.movimiento.id != 57 })
        }
        ver("El movimiento ya no está disponible.")
        volver()
        ver("Últimos movimientos")
        ver("Gasto")
    }

    private fun abrirMovimiento(origen: String) {
        tocarDosVeces(compose.onNodeWithContentDescription("Nuevo movimiento"))
        ver("Nuevo gasto")
        tocar("Ingreso")
        tocar("Gasto")
        tocar("Ingreso")
        ver("Nuevo ingreso")
        tocarDosVeces(compose.onNodeWithContentDescription("Volver"))
        ver(origen)
        compose.onNodeWithContentDescription("Nuevo movimiento").performClick()
        ver("Nuevo gasto")
        tocar("Ingreso")
        atrasAndroid()
        ver(origen)
    }

    private fun tocarDosVeces(nodo: SemanticsNodeInteraction) {
        val accion = nodo.fetchSemanticsNode().config[SemanticsActions.OnClick].action!!
        compose.runOnIdle {
            accion()
            accion()
        }
    }

    private fun tocar(texto: String, parcial: Boolean = false) =
        compose.onNode(hasText(texto, substring = parcial) and hasClickAction()).performClick()

    private fun ver(texto: String) = compose.onNodeWithText(texto).assertIsDisplayed()
    private fun volver() = compose.onNodeWithContentDescription("Volver").performClick()
    private fun atrasAndroid() = compose.runOnIdle { compose.activity.onBackPressedDispatcher.onBackPressed() }

    private val usuario = Usuario("6f828433-fa9c-4ed4-8cf3-cfc95293d2e7", "María Pérez", "Mari")
    private val fecha = FechaLocal(LocalDate.of(2026, 11, 19), ZoneOffset.UTC)
    private val inicio = calcularInicio(
        fecha,
        listOf(
            MovimientoConCategoria(
                Movimiento(57, TipoMovimiento.Gasto, 124500L, dia(19), 1, "Compra de prueba"),
                "Alimentación",
            ),
            MovimientoConCategoria(
                Movimiento(23, TipoMovimiento.Gasto, 18000L, dia(18), 2, "Pasaje de prueba"),
                "Transporte",
            ),
        ),
        listOf(PagoPendiente(9, "Tarjeta de crédito", 120000L, dia(23), false, pagado = false)),
    )

    private fun dia(dia: Int) = Date.from(fecha.hoy.withDayOfMonth(dia).atStartOfDay(fecha.zona).toInstant())
}
