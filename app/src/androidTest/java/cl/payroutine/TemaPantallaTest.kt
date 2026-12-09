package cl.payroutine

import androidx.activity.ComponentActivity
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.test.ext.junit.runners.AndroidJUnit4
import cl.payroutine.datos.local.PatronFondoInicio
import cl.payroutine.datos.local.PreferenciasTema
import cl.payroutine.datos.local.TemaVisual
import cl.payroutine.datos.local.entidad.Usuario
import cl.payroutine.datos.local.entidad.ConsejoAhorro
import cl.payroutine.ui.navegacion.NavegacionPayRoutine
import cl.payroutine.ui.theme.AzulNoche
import cl.payroutine.ui.theme.Fondo
import cl.payroutine.ui.theme.NaranjaAlerta
import cl.payroutine.ui.theme.PayRoutineTheme
import cl.payroutine.viewmodel.EstadoPerfil
import cl.payroutine.viewmodel.FechaLocal
import cl.payroutine.viewmodel.calcularInicio
import java.time.LocalDate
import java.time.ZoneOffset
import java.util.UUID
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class TemaPantallaTest {
    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()

    @Test
    fun cerrarConsejoLoOcultaHastaElDiaSiguienteInclusoAlVolverAInicio() {
        val contexto = compose.activity.applicationContext
        val nombre = "consejo-cerrado-${UUID.randomUUID()}"
        val preferencias = PreferenciasTema(contexto, nombre)
        val consejos = (1..4).map { ConsejoAhorro("$it", "Consejo de prueba $it", "Detalle", it) }
        var dia by mutableStateOf(LocalDate.of(2026, 12, 8))
        try {
            compose.setContent {
                PayRoutineTheme {
                    NavegacionPayRoutine(
                        estado = EstadoPerfil(cargando = false, usuario = Usuario("prueba", "Perfil de prueba", "Prueba")),
                        inicio = calcularInicio(FechaLocal(dia, ZoneOffset.UTC), emptyList(), emptyList()),
                        reintentarCarga = {},
                        consejos = consejos,
                        registrarPresentacionDeConsejo = preferencias::registrarPresentacionDeConsejo,
                        registrar = { _, _ -> },
                    )
                }
            }
            val anterior = consejos.single { consejo ->
                compose.onAllNodesWithText(consejo.titulo).fetchSemanticsNodes().isNotEmpty()
            }
            compose.onNodeWithContentDescription("Cerrar consejo").performClick()
            compose.onNodeWithContentDescription("Cerrar consejo").assertDoesNotExist()
            compose.onNodeWithText("Consejos de ahorro").assertDoesNotExist()
            assertEquals(false, PreferenciasTema(contexto, nombre).registrarPresentacionDeConsejo(dia))
            compose.onNodeWithText("Movimientos").performClick()
            compose.onNodeWithText("Inicio").performClick()
            compose.onNodeWithContentDescription("Cerrar consejo").assertDoesNotExist()
            compose.runOnIdle { dia = dia.plusDays(1) }
            compose.onNodeWithContentDescription("Cerrar consejo").assertIsDisplayed()
            compose.onNodeWithText(anterior.titulo).assertDoesNotExist()
            compose.onNode(hasText("Consejo de prueba", substring = true) and hasClickAction()).performClick()
            compose.onNodeWithText("Consejos de ahorro").assertIsDisplayed()
        } finally {
            contexto.deleteSharedPreferences(nombre)
        }
    }

    @Test
    fun tarjetaDeConsejosAbreListadoYSePuedeOcultarDeFormaPersistente() {
        val contexto = compose.activity.applicationContext
        val nombre = "consejos-prueba-${UUID.randomUUID()}"
        val preferencias = PreferenciasTema(contexto, nombre)
        try {
            compose.setContent {
                val mostrar by preferencias.mostrarConsejos.collectAsState()
                PayRoutineTheme {
                    NavegacionPayRoutine(
                        estado = EstadoPerfil(cargando = false, usuario = Usuario("prueba", "Perfil de prueba", "Prueba")),
                        inicio = calcularInicio(FechaLocal(LocalDate.of(2026, 12, 8), ZoneOffset.UTC), emptyList(), emptyList()),
                        reintentarCarga = {},
                        consejos = listOf(ConsejoAhorro("prueba", "Consejo comprobable", "Detalle", 1)),
                        mostrarConsejos = mostrar,
                        cambiarVisibilidadConsejos = preferencias::mostrarConsejos,
                        registrarPresentacionDeConsejo = preferencias::registrarPresentacionDeConsejo,
                        registrar = { _, _ -> },
                    )
                }
            }
            compose.onNode(hasText("Consejo comprobable") and hasClickAction()).performClick()
            compose.onNodeWithText("Consejos de ahorro").assertExists()
            compose.onNodeWithContentDescription("Volver").performClick()
            compose.onNodeWithText("Consejo comprobable").assertDoesNotExist()
            compose.onNodeWithContentDescription("Ajustes").performClick()
            compose.onNodeWithText("Mostrar consejos en Inicio").performScrollTo().assertIsOn().performClick()
            compose.onNodeWithContentDescription("Volver").performClick()
            compose.onNodeWithText("Consejo comprobable").assertDoesNotExist()
            assertEquals(false, PreferenciasTema(contexto, nombre).mostrarConsejos.value)
            preferencias.restablecer()
            compose.onNodeWithText("Consejo comprobable").assertExists()
        } finally {
            contexto.deleteSharedPreferences(nombre)
        }
    }

    @Test
    fun ajustesAplicaAmbosTemasYConservaLaPreferenciaAlVolverALeerla() {
        val contexto = compose.activity.applicationContext
        val nombre = "tema-prueba-${UUID.randomUUID()}"
        val preferencias = PreferenciasTema(contexto, nombre)
        val usuario = Usuario("tema-prueba", "Perfil de prueba", "Prueba")
        var coloresMostrados = emptyList<Color>()
        try {
            compose.setContent {
                val tema by preferencias.tema.collectAsState()
                val patron by preferencias.patronFondo.collectAsState()
                PayRoutineTheme(tema, patron) {
                    val colores = listOf(AzulNoche, Fondo, MaterialTheme.colorScheme.surface, MaterialTheme.colorScheme.primary, NaranjaAlerta)
                    SideEffect { coloresMostrados = colores }
                    NavegacionPayRoutine(
                        estado = EstadoPerfil(cargando = false, usuario = usuario),
                        inicio = null,
                        reintentarCarga = {},
                        cambiarApariencia = preferencias::seleccionarApariencia,
                    ) { _, _ -> }
                }
            }

            compose.onNodeWithContentDescription("Ajustes").performClick()
            val filaTema = compose.onNode(hasText("Tema") and hasClickAction())
            filaTema.performScrollTo().assertTextContains("Claro").performClick()
            val enDialogo = hasAnyAncestor(isDialog())
            compose.onNode(hasText("Claro") and enDialogo).assertIsSelected()
            compose.onNode(hasText("Oscuro") and enDialogo).performClick().assertIsSelected()
            compose.onNode(hasText("Figuras") and enDialogo).performScrollTo().performClick().assertIsSelected()
            compose.runOnIdle {
                assertEquals(TemaVisual.Claro, preferencias.tema.value)
                assertEquals(PatronFondoInicio.Curvas, preferencias.patronFondo.value)
            }
            compose.onNodeWithText("Cancelar").performClick()
            filaTema.assertTextContains("Claro").performClick()
            compose.onNode(hasText("Curvas") and enDialogo).performScrollTo().assertIsSelected()
            compose.onNode(hasText("Oscuro") and enDialogo).performScrollTo().performClick()
            compose.onNode(hasText("Figuras") and enDialogo).performScrollTo().performClick()
            compose.onNodeWithText("Aceptar").performClick()
            filaTema.assertTextContains("Oscuro")
            compose.runOnIdle {
                assertEquals(
                    listOf(Color(0xFF9C90C1), Color(0xFF171717), Color(0xFF2E2E2E), Color(0xFFD5B3D3), Color(0xFFFFD84D)),
                    coloresMostrados,
                )
                assertEquals(TemaVisual.Oscuro, PreferenciasTema(contexto, nombre).tema.value)
                assertEquals(PatronFondoInicio.Figuras, PreferenciasTema(contexto, nombre).patronFondo.value)
            }

            filaTema.performClick()
            compose.onNode(hasText("Oscuro") and enDialogo).assertIsSelected()
            compose.onNode(hasText("Figuras") and enDialogo).performScrollTo().assertIsSelected()
            compose.onNode(hasText("Puntos") and enDialogo).performScrollTo().performClick()
            compose.onNode(hasText("Claro") and enDialogo).performScrollTo().performClick()
            compose.onNodeWithText("Aceptar").performClick()
            filaTema.assertTextContains("Claro")
            filaTema.performClick()
            compose.onNode(hasText("Puntos") and enDialogo).performScrollTo().assertIsSelected()
            compose.runOnIdle {
                assertEquals(Color(0xFF1B2A4A), coloresMostrados.first())
                val reabiertas = PreferenciasTema(contexto, nombre)
                assertEquals(TemaVisual.Claro, reabiertas.tema.value)
                assertEquals(PatronFondoInicio.Puntos, reabiertas.patronFondo.value)
            }
        } finally {
            contexto.deleteSharedPreferences(nombre)
        }
    }
}
