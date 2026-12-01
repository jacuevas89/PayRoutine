package cl.payroutine

import androidx.activity.ComponentActivity
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.test.ext.junit.runners.AndroidJUnit4
import cl.payroutine.datos.local.PatronFondoInicio
import cl.payroutine.datos.local.PreferenciasTema
import cl.payroutine.datos.local.TemaVisual
import cl.payroutine.datos.local.entidad.Usuario
import cl.payroutine.ui.navegacion.NavegacionPayRoutine
import cl.payroutine.ui.theme.AzulNoche
import cl.payroutine.ui.theme.Fondo
import cl.payroutine.ui.theme.NaranjaAlerta
import cl.payroutine.ui.theme.PayRoutineTheme
import cl.payroutine.viewmodel.EstadoPerfil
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
                        cambiarTema = preferencias::seleccionar,
                        cambiarPatronFondo = preferencias::seleccionarPatron,
                    ) { _, _ -> }
                }
            }

            compose.onNodeWithContentDescription("Ajustes").performClick()
            val filaTema = compose.onNode(hasText("Tema") and hasClickAction())
            filaTema.performScrollTo().assertTextContains("Claro").performClick()
            val enDialogo = hasAnyAncestor(isDialog())
            compose.onNode(hasText("Claro") and enDialogo).assertIsSelected()
            compose.onNode(hasText("Oscuro") and enDialogo).performClick()
            filaTema.assertTextContains("Oscuro")
            compose.runOnIdle {
                assertEquals(
                    listOf(Color(0xFF9C90C1), Color(0xFF171717), Color(0xFF2E2E2E), Color(0xFFD5B3D3), Color(0xFFFFD84D)),
                    coloresMostrados,
                )
                assertEquals(TemaVisual.Oscuro, PreferenciasTema(contexto, nombre).tema.value)
            }

            filaTema.performClick()
            compose.onNode(hasText("Oscuro") and enDialogo).assertIsSelected()
            compose.onNode(hasText("Curvas") and enDialogo).performScrollTo().assertIsSelected()
            compose.onNode(hasText("Figuras") and enDialogo).performScrollTo().performClick()
            filaTema.performClick()
            compose.onNode(hasText("Figuras") and enDialogo).performScrollTo().assertIsSelected()
            compose.onNode(hasText("Puntos") and enDialogo).performScrollTo().performClick()
            filaTema.performClick()
            compose.onNode(hasText("Claro") and enDialogo).performClick()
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
