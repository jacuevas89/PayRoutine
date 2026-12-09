package cl.payroutine.ui.pantallas

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import cl.payroutine.R
import cl.payroutine.datos.local.entidad.ConsejoAhorro
import cl.payroutine.ui.theme.*
import cl.payroutine.viewmodel.DatosInicio
import cl.payroutine.viewmodel.PagoEnInicio
import java.time.LocalDate

@Composable
internal fun PantallaBienvenida(comenzar: () -> Unit) {
    val beneficios = listOf(
        "Registra tus ingresos y gastos",
        "Define tu presupuesto mensual",
        "Controla tus pagos pendientes",
    )
    BoxWithConstraints(Modifier.fillMaxSize().background(AzulNoche)) {
        val alto = maxHeight
        Column(
            Modifier.fillMaxSize().verticalScroll(rememberScrollState())
                .heightIn(min = alto).padding(horizontal = 36.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Spacer(Modifier.height(67.dp))
            Image(painterResource(R.drawable.logo_payroutine), "Monograma PR", Modifier.size(119.dp))
            Spacer(Modifier.height(6.dp))
            Cifra("PayRoutine", TextoSobreAcento, 32)
            Text("Organiza tu dinero, simplifica tu día", color = TextoSobreAzul, fontSize = 15.sp, textAlign = TextAlign.Center)
            Spacer(Modifier.height((alto * 0.115f).coerceIn(42.dp, 90.dp)))
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                beneficios.forEach { beneficio ->
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
                        Box(Modifier.size(22.dp).background(VerdeMarca, CircleShape), contentAlignment = Alignment.Center) {
                            Icono("check", TextoSobreAcento, Modifier.padding(3.dp))
                        }
                        Text(beneficio, color = TextoSobreAcento, fontSize = 14.sp)
                    }
                }
            }
            Spacer(Modifier.height((alto * 0.085f).coerceIn(32.dp, 67.dp)))
            BotonPrincipal("Comenzar", alPulsar = comenzar)
            Spacer(Modifier.weight(1f))
            Text("Técnico en Programación y Análisis de Sistemas · AIEP", color = TextoSobreAzul,
                fontSize = 11.sp, textAlign = TextAlign.Center, modifier = Modifier.padding(top = 28.dp, bottom = 36.dp))
        }
    }
}

@Composable
internal fun PantallaInicio(
    apodo: String,
    datos: DatosInicio?,
    verMovimientos: () -> Unit,
    verPagos: () -> Unit,
    verPago: (Int) -> Unit,
    verNotificaciones: () -> Unit,
    avisosNoLeidos: Int,
    verAjustes: () -> Unit,
    verMovimiento: (Int) -> Unit,
    consejos: List<ConsejoAhorro> = emptyList(),
    registrarPresentacionDeConsejo: (LocalDate) -> Boolean = { false },
    verConsejos: () -> Unit = {},
    editarMovimiento: ((Int) -> Unit)? = null,
    eliminarMovimiento: ((Int) -> Unit)? = null,
    guia: GuiaTarjetaDeslizable? = null,
) {
    val fondo = Fondo
    val degradadoCabecera = Brush.verticalGradient(
        0f to fondo.copy(alpha = 0f),
        0.22f to fondo.copy(alpha = 0.17f),
        0.72f to fondo.copy(alpha = 0.70f),
        0.82f to fondo.copy(alpha = 0.75f),
    )
    Column(
        Modifier.fillMaxSize()
            .patronDeInicio(LocalPatronFondoInicio.current, TintePatronInicio)
            .verticalScroll(rememberScrollState()),
    ) {
        Column(
            Modifier.fillMaxWidth()
                .background(AzulNoche)
                .background(degradadoCabecera)
                .padding(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 20.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Row(
                Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(4.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(Modifier.weight(1f)) {
                    Text("Hola, $apodo", color = TextoSobreAcento, fontSize = 18.5.sp, lineHeight = 24.sp, fontWeight = FontWeight.Bold)
                    if (datos != null) Etiqueta(mesEnPantalla(datos.fecha.hoy), TextoSobreAzul)
                }
                Box {
                    BotonIcono("bell", if (avisosNoLeidos == 0) "Notificaciones" else "Notificaciones · $avisosNoLeidos sin leer",
                        verNotificaciones, circular = true)
                    if (avisosNoLeidos > 0) Box(
                        Modifier.align(Alignment.TopEnd).sizeIn(minWidth = 20.dp, minHeight = 20.dp)
                            .background(RojoGasto, CircleShape)
                            .padding(horizontal = 4.dp),
                        contentAlignment = Alignment.Center,
                    ) { Text(avisosNoLeidos.toString(), color = TextoSobreAcento, fontSize = 11.sp) }
                }
                BotonIcono("settings", "Ajustes", verAjustes, circular = true, color = AzulNoche)
            }
            if (datos != null && consejos.isNotEmpty()) {
                ConsejoDelDia(consejos, datos.fecha.hoy, registrarPresentacionDeConsejo, verConsejos)
            }
            Tarjeta(Modifier.fillMaxWidth(), espacio = 10) {
                Etiqueta("Saldo del mes")
                Cifra(datos?.let { montoEnPantalla(it.saldo) } ?: "—", tamano = 34)
                HorizontalDivider(color = Borde)
                Row(Modifier.fillMaxWidth()) {
                    Column(Modifier.weight(1f)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icono("down", VerdeIngreso, Modifier.size(14.dp))
                            Etiqueta("Ingresos")
                        }
                        Cifra(datos?.let { montoEnPantalla(it.ingresos) } ?: "—", tamano = 17)
                    }
                    Column(Modifier.weight(1f)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icono("up", RojoGasto, Modifier.size(14.dp))
                            Etiqueta("Gastos")
                        }
                        Cifra(datos?.let { montoEnPantalla(it.gastos) } ?: "—", tamano = 17)
                    }
                }
            }
        }
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                Text("Pagos pendientes", fontSize = 16.sp, fontWeight = FontWeight.SemiBold)
                Enlace("Ver pagos", verPagos)
            }
            when {
                datos == null -> Etiqueta("Cargando pagos…")
                datos.mostrarBienvenidaPagos -> GuiaDeInicio(
                    "Añade tu primer pago",
                    "Anota su fecha de vencimiento para que no se te pase.",
                )
                datos.pagosPendientes.isEmpty() -> Etiqueta("No tienes pagos vencidos ni por vencer este mes.")
                else -> datos.pagosPendientes.forEach { pago -> TarjetaPagoInicio(pago) { verPago(pago.pago.id) } }
            }
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                Text("Últimos movimientos", fontSize = 16.sp, fontWeight = FontWeight.SemiBold)
                Enlace("Ver todos", verMovimientos)
            }
            when {
                datos == null -> Etiqueta("Cargando movimientos…")
                datos.mostrarBienvenidaMovimientos -> GuiaDeInicio(
                    "Añade tu primer gasto o ingreso",
                    "Registra lo que gastas o recibes para llevar la cuenta de tu saldo.",
                )
                datos.recientes.isEmpty() -> Etiqueta("Todavía no tienes movimientos registrados.")
                else -> datos.recientes.forEach { fila ->
                    key(fila.movimiento.id) {
                        TarjetaMovimiento(
                            fila, datos.fecha.zona, editarMovimiento, eliminarMovimiento,
                            guia = guia?.takeIf { it.id == fila.movimiento.id },
                        ) {
                            verMovimiento(fila.movimiento.id)
                        }
                    }
                }
            }
            Spacer(Modifier.height(56.dp))
        }
    }
}

@Composable
private fun GuiaDeInicio(titulo: String, detalle: String) {
    Tarjeta(Modifier.fillMaxWidth(), color = FondoMarca, relleno = 14) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Destacado(titulo)
                Etiqueta(detalle)
            }
            Icon(Icons.Default.KeyboardArrowUp, contentDescription = null, tint = VerdeMarca)
        }
    }
}

internal fun elegirConsejoDiario(consejos: List<ConsejoAhorro>, fecha: LocalDate): ConsejoAhorro? =
    if (consejos.isEmpty()) null else consejos[Math.floorMod(fecha.toEpochDay(), consejos.size.toLong()).toInt()]

@Composable
private fun ConsejoDelDia(
    consejos: List<ConsejoAhorro>,
    fecha: LocalDate,
    registrarPresentacion: (LocalDate) -> Boolean,
    abrir: () -> Unit,
) {
    val estadoCiclo by LocalLifecycleOwner.current.lifecycle.currentStateFlow.collectAsState()
    val enPrimerPlano = estadoCiclo == Lifecycle.State.RESUMED
    val consejo = elegirConsejoDiario(consejos, fecha)
    var fechaVisible by remember { mutableStateOf<LocalDate?>(null) }
    LaunchedEffect(fecha, enPrimerPlano, consejo) {
        if (!enPrimerPlano || consejo == null) {
            fechaVisible = null
        } else if (fechaVisible != fecha && registrarPresentacion(fecha)) {
            fechaVisible = fecha
        }
    }
    if (enPrimerPlano && fechaVisible == fecha && consejo != null) {
        Tarjeta(Modifier.fillMaxWidth(), espacio = 4, alPulsar = abrir) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Etiqueta("Consejo de ahorro", modifier = Modifier.weight(1f))
                IconButton(onClick = { fechaVisible = null }) {
                    Icon(Icons.Default.Close, contentDescription = "Cerrar consejo", tint = TextoSecundario)
                }
            }
            Destacado(consejo.titulo)
            Etiqueta(consejo.detalle)
        }
    }
}

@Composable
private fun TarjetaPagoInicio(datos: PagoEnInicio, verPagos: () -> Unit) {
    val dias = datos.diasParaVencer
    val vencido = dias < 0
    val titulo = if (vencido) "Pago vencido" else "Próximo pago"
    val plazo = when {
        vencido -> "Venció el ${fechaEnPantalla(datos.vencimiento)}"
        dias == 0L -> "Vence hoy"
        dias == 1L -> "Vence mañana"
        else -> "Vence en $dias días"
    }
    Tarjeta(
        Modifier.fillMaxWidth(),
        color = if (vencido) FondoGasto else FondoAlerta,
        relleno = 14,
        alPulsar = verPagos,
    ) {
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
            Icono("calendar", if (vencido) RojoGasto else NaranjaAlerta)
            Column(Modifier.weight(1f)) {
                Destacado("$titulo: ${datos.pago.descripcion}")
                Etiqueta("$plazo · ${montoEnPantalla(datos.pago.monto)}")
            }
            Icono("next", TextoSecundario)
        }
    }
}
