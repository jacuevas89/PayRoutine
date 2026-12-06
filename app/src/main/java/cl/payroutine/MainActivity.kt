package cl.payroutine

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.ViewModelProvider
import cl.payroutine.ui.navegacion.PayRoutineApp
import cl.payroutine.ui.theme.PayRoutineTheme
import cl.payroutine.ui.pantallas.SelectoresEnEspanol
import cl.payroutine.recordatorios.ABRIR_NUEVO_MOVIMIENTO
import cl.payroutine.recordatorios.ABRIR_PRESUPUESTO
import cl.payroutine.recordatorios.ABRIR_PAGO
import cl.payroutine.recordatorios.EXTRA_USUARIO
import cl.payroutine.recordatorios.EXTRA_VENCIMIENTO
import cl.payroutine.viewmodel.FinanzasViewModel
import cl.payroutine.viewmodel.CategoriasViewModel
import cl.payroutine.viewmodel.PerfilViewModel
import cl.payroutine.viewmodel.PresupuestoViewModel
import cl.payroutine.viewmodel.RecordatoriosViewModel

class MainActivity : ComponentActivity() {
    private lateinit var recordatorios: RecordatoriosViewModel
    private var reabrirConsejoAlIniciar = true
    private var usuarioDelAviso by mutableStateOf<String?>(null)
    private var avisoDePresupuesto by mutableStateOf(false)
    private var vencimientoDelAviso by mutableStateOf<Int?>(null)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        reabrirConsejoAlIniciar = lastNonConfigurationInstance == null
        enableEdgeToEdge()
        val perfil = ViewModelProvider(this)[PerfilViewModel::class.java]
        val finanzas = ViewModelProvider(this)[FinanzasViewModel::class.java]
        val categorias = ViewModelProvider(this)[CategoriasViewModel::class.java]
        val presupuesto = ViewModelProvider(this)[PresupuestoViewModel::class.java]
        val preferenciasTema = (application as PayRoutineApplication).preferenciasTema
        recordatorios = ViewModelProvider(this)[RecordatoriosViewModel::class.java]
        if (savedInstanceState == null) leerAviso(intent)
        else {
            usuarioDelAviso = savedInstanceState.getString(EXTRA_USUARIO)
            avisoDePresupuesto = savedInstanceState.getBoolean(ABRIR_PRESUPUESTO)
            vencimientoDelAviso = savedInstanceState.getInt(EXTRA_VENCIMIENTO).takeIf { it > 0 }
        }
        setContent {
            val tema by preferenciasTema.tema.collectAsState()
            val patronFondo by preferenciasTema.patronFondo.collectAsState()
            val mostrarConsejos by preferenciasTema.mostrarConsejos.collectAsState()
            val tarjetaConsejo by preferenciasTema.tarjetaConsejo.collectAsState()
            SelectoresEnEspanol { PayRoutineTheme(tema, patronFondo) {
                PayRoutineApp(
                    perfil, finanzas, categorias, recordatorios, presupuesto, usuarioDelAviso, avisoDePresupuesto,
                    vencimientoDelAviso = vencimientoDelAviso,
                    cambiarTema = preferenciasTema::seleccionar,
                    cambiarPatronFondo = preferenciasTema::seleccionarPatron,
                    mostrarConsejos = mostrarConsejos,
                    cambiarVisibilidadConsejos = preferenciasTema::mostrarConsejos,
                    tarjetaConsejo = tarjetaConsejo,
                    descartarConsejo = preferenciasTema::descartarConsejo,
                ) {
                    usuarioDelAviso = null
                    avisoDePresupuesto = false
                    vencimientoDelAviso = null
                }
            } }
        }
    }

    override fun onStart() {
        super.onStart()
        if (reabrirConsejoAlIniciar) (application as PayRoutineApplication).preferenciasTema.reabrirConsejo()
        reabrirConsejoAlIniciar = false
    }

    override fun onStop() {
        super.onStop()
        reabrirConsejoAlIniciar = !isChangingConfigurations
    }

    override fun onResume() {
        super.onResume()
        recordatorios.restaurar()
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        leerAviso(intent)
    }

    override fun onSaveInstanceState(outState: Bundle) {
        outState.putString(EXTRA_USUARIO, usuarioDelAviso)
        outState.putBoolean(ABRIR_PRESUPUESTO, avisoDePresupuesto)
        vencimientoDelAviso?.let { outState.putInt(EXTRA_VENCIMIENTO, it) }
        super.onSaveInstanceState(outState)
    }

    private fun leerAviso(intent: Intent) {
        if (intent.action in setOf(ABRIR_NUEVO_MOVIMIENTO, ABRIR_PRESUPUESTO, ABRIR_PAGO)) {
            avisoDePresupuesto = intent.action == ABRIR_PRESUPUESTO
            vencimientoDelAviso = intent.getIntExtra(EXTRA_VENCIMIENTO, 0).takeIf { intent.action == ABRIR_PAGO && it > 0 }
            if (intent.action == ABRIR_PAGO && vencimientoDelAviso == null) {
                usuarioDelAviso = null
                return
            }
            usuarioDelAviso = intent.getStringExtra(EXTRA_USUARIO)
        }
    }
}
