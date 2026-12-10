package com.apex.app.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Bluetooth
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.foundation.BorderStroke
import com.apex.app.data.bluetooth.ConnectionState
import com.apex.app.ui.components.ApexCard
import com.apex.app.ui.components.GaugeCard
import com.apex.app.ui.components.SectionLabel
import com.apex.app.ui.theme.ApexColors
import com.apex.app.ui.theme.ApexDisplay
import com.apex.app.ui.theme.ApexMono
import com.apex.app.ui.LiveViewModel

@Composable
fun EnVivoScreen(viewModel: LiveViewModel) {
    val state by viewModel.ui.collectAsState()
    val connected = state.connection is ConnectionState.Connected

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp)
            .padding(top = 18.dp, bottom = 24.dp)
    ) {
        // ---- Header con estado ----
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text("EN VIVO", color = ApexColors.Text, fontSize = 22.sp, fontWeight = FontWeight.Black, fontFamily = ApexDisplay)
            ConnPill(state.connection)
        }
        Spacer(Modifier.height(18.dp))

        if (connected) {
            // Alertas: solo salta si algo está fuera de rango.
            val alerts = buildAlerts(state)
            if (alerts.isNotEmpty()) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(bottom = 14.dp)
                        .clip(RoundedCornerShape(14.dp))
                        .background(ApexColors.Red.copy(alpha = 0.12f))
                        .border(1.dp, ApexColors.Red.copy(alpha = 0.5f), RoundedCornerShape(14.dp))
                        .padding(13.dp)
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text("⚠️", fontSize = 14.sp)
                        Spacer(Modifier.width(8.dp))
                        Text("ALERTAS", color = ApexColors.Red, fontSize = 11.sp, fontFamily = ApexMono, fontWeight = FontWeight.Bold)
                    }
                    alerts.forEach { a ->
                        Spacer(Modifier.height(5.dp))
                        Text("• $a", color = ApexColors.Text, fontSize = 12.5.sp)
                    }
                }
            } else {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(bottom = 14.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box(modifier = Modifier.size(7.dp).clip(CircleShape).background(ApexColors.Green))
                    Spacer(Modifier.width(8.dp))
                    Text("Sin alertas · valores en rango", color = ApexColors.Muted, fontSize = 11.sp, fontFamily = ApexMono)
                }
            }

            // Estado del consumo
            state.fuelStatus?.let { status ->
                val color = if (state.fuelReady) ApexColors.Green else ApexColors.Orange
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(bottom = 14.dp)
                        .clip(RoundedCornerShape(14.dp))
                        .background(color.copy(alpha = 0.10f))
                        .border(1.dp, color.copy(alpha = 0.4f), RoundedCornerShape(14.dp))
                        .padding(13.dp)
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(if (state.fuelReady) "✅" else "⚠️", fontSize = 14.sp)
                        Spacer(Modifier.width(8.dp))
                        Text(text = status, color = color, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                    }
                    if (!state.fuelReady) {
                        Spacer(Modifier.height(4.dp))
                        Text(
                            text = "Ve a Más → Carro y completa la cilindrada; luego reconéctate.",
                            color = ApexColors.Muted, fontSize = 11.sp
                        )
                    }
                }
            }

            // Consumo en vivo + diagnóstico
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(bottom = 14.dp)
                    .clip(RoundedCornerShape(14.dp))
                    .background(
                        Brush.linearGradient(listOf(ApexColors.Orange.copy(alpha = 0.08f), ApexColors.Surface))
                    )
                    .border(1.dp, ApexColors.Border, RoundedCornerShape(14.dp))
                    .padding(15.dp)
            ) {
                Text("CONSUMO EN VIVO", color = ApexColors.Faint, fontSize = 10.sp, fontFamily = ApexMono, letterSpacing = 1.sp)
                Spacer(Modifier.height(10.dp))
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.Bottom) {
                    Column {
                        Text(
                            state.fuelLh?.let { "%.1f".format(it) } ?: "—",
                            color = ApexColors.Orange, fontSize = 30.sp, fontWeight = FontWeight.Black, fontFamily = ApexDisplay
                        )
                        Text("L/h", color = ApexColors.Muted, fontSize = 10.sp, fontFamily = ApexMono)
                    }
                    Column(horizontalAlignment = Alignment.End) {
                        Text(
                            state.kmPerGalLive?.let { "%.0f".format(it) } ?: "—",
                            color = ApexColors.Cyan, fontSize = 30.sp, fontWeight = FontWeight.Black, fontFamily = ApexDisplay
                        )
                        Text("km/gal", color = ApexColors.Muted, fontSize = 10.sp, fontFamily = ApexMono)
                    }
                }
                state.fuelDiag?.let { diag ->
                    Spacer(Modifier.height(10.dp))
                    Text(diag, color = ApexColors.Faint, fontSize = 9.sp, fontFamily = FontFamily.Monospace)
                }
            }

            // Medidores (acento distinto cada uno)
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                GaugeCard(state.rpm, 7000, "RPM", "rpm", ApexColors.Orange, Modifier.weight(1f))
                GaugeCard(state.coolant, 120, "TEMP", "°C", ApexColors.Green, Modifier.weight(1f))
                GaugeCard(state.speed, 220, "VEL", "km/h", ApexColors.Cyan, Modifier.weight(1f))
            }

            // Estabilidad de ralentí: solo aparece cuando el carro está en ralentí.
            state.idleStable?.let { stable ->
                val color = if (stable) ApexColors.Green else ApexColors.Red
                Spacer(Modifier.height(12.dp))
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(14.dp))
                        .background(color.copy(alpha = 0.10f))
                        .border(1.dp, color.copy(alpha = 0.4f), RoundedCornerShape(14.dp))
                        .padding(13.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box(modifier = Modifier.size(8.dp).clip(CircleShape).background(color))
                    Spacer(Modifier.width(10.dp))
                    Column {
                        Text("RALENTÍ", color = ApexColors.Faint, fontSize = 10.sp, fontFamily = ApexMono)
                        Text(if (stable) "Estable" else "Inestable", color = color, fontSize = 14.sp, fontWeight = FontWeight.Bold)
                    }
                    Spacer(Modifier.weight(1f))
                    Text("±${state.idleSpread ?: 0} rpm", color = ApexColors.Muted, fontSize = 13.sp, fontFamily = ApexMono)
                }
            }

            Spacer(Modifier.height(12.dp))
            ApexCard(modifier = Modifier.fillMaxWidth()) {
                Column {
                    SectionLabel("Más datos")
                    Spacer(Modifier.height(14.dp))
                    Row(modifier = Modifier.fillMaxWidth()) {
                        ExtraCell("Acelerador", state.throttle?.let { "$it%" }, Modifier.weight(1f))
                        ExtraCell("Carga", state.load?.let { "$it%" }, Modifier.weight(1f))
                        ExtraCell("Avance", state.timing?.let { "$it°" }, Modifier.weight(1f))
                    }
                    Spacer(Modifier.height(16.dp))
                    Row(modifier = Modifier.fillMaxWidth()) {
                        ExtraCell("MAP", state.map?.let { "$it" }, Modifier.weight(1f))
                        ExtraCell("Admisión", state.intakeTemp?.let { "$it°" }, Modifier.weight(1f))
                        ExtraCell("Voltaje", state.voltage?.let { "%.1f".format(it) }, Modifier.weight(1f))
                    }
                    Spacer(Modifier.height(16.dp))
                    Row(modifier = Modifier.fillMaxWidth()) {
                        ExtraCell("STFT", state.shortTrim?.let { fmtTrim(it) }, Modifier.weight(1f))
                        ExtraCell("LTFT", state.longTrim?.let { fmtTrim(it) }, Modifier.weight(1f))
                        Spacer(Modifier.weight(1f))
                    }
                }
            }

            Spacer(Modifier.height(16.dp))
            Button(
                onClick = { viewModel.disconnect() },
                modifier = Modifier.fillMaxWidth().height(50.dp),
                shape = RoundedCornerShape(14.dp),
                colors = ButtonDefaults.buttonColors(containerColor = ApexColors.SurfaceHi, contentColor = ApexColors.Text)
            ) { Text("Desconectar") }
        } else {
            // ---- ANTES de conectar: hero + lista ----
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(20.dp))
                    .background(
                        Brush.linearGradient(listOf(ApexColors.Orange.copy(alpha = 0.12f), ApexColors.Surface))
                    )
                    .border(1.dp, ApexColors.Orange.copy(alpha = 0.22f), RoundedCornerShape(20.dp))
                    .padding(22.dp)
            ) {
                Column(modifier = Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
                    Box(
                        modifier = Modifier.size(64.dp).clip(CircleShape).background(ApexColors.Orange.copy(alpha = 0.16f)),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(Icons.Rounded.Bluetooth, contentDescription = null, tint = ApexColors.Orange, modifier = Modifier.size(30.dp))
                    }
                    Spacer(Modifier.height(14.dp))
                    Text("Conecta tu adaptador OBD", color = ApexColors.Text, fontSize = 17.sp, fontWeight = FontWeight.Bold)
                    Spacer(Modifier.height(6.dp))
                    Text(
                        "Enchufa el ELM327, enciende el carro y elige tu adaptador abajo.",
                        color = ApexColors.Muted, fontSize = 12.5.sp, textAlign = TextAlign.Center
                    )
                }
            }

            Spacer(Modifier.height(18.dp))
            SectionLabel("Adaptadores emparejados")
            Spacer(Modifier.height(10.dp))

            if (state.devices.isEmpty()) {
                Text(
                    text = "No hay adaptadores. Empareja tu ELM327 en los ajustes Bluetooth del teléfono y toca “Actualizar”.",
                    color = ApexColors.Muted, fontSize = 13.sp, modifier = Modifier.padding(vertical = 6.dp)
                )
            }

            state.devices.forEach { device ->
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 5.dp)
                        .clip(RoundedCornerShape(14.dp))
                        .background(ApexColors.Surface)
                        .border(1.dp, ApexColors.Border, RoundedCornerShape(14.dp))
                        .padding(14.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box(
                        modifier = Modifier.size(38.dp).clip(RoundedCornerShape(11.dp)).background(ApexColors.Orange.copy(alpha = 0.14f)),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(Icons.Rounded.Bluetooth, contentDescription = null, tint = ApexColors.Orange, modifier = Modifier.size(18.dp))
                    }
                    Spacer(Modifier.width(13.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(device.name, color = ApexColors.Text, fontWeight = FontWeight.SemiBold, fontSize = 14.sp)
                        Text(device.address, color = ApexColors.Muted, fontSize = 11.sp, fontFamily = ApexMono)
                    }
                    Button(
                        onClick = { viewModel.connect(device.address) },
                        shape = RoundedCornerShape(10.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = ApexColors.Orange, contentColor = ApexColors.OnOrange)
                    ) { Text("Conectar", fontSize = 13.sp, fontWeight = FontWeight.Bold) }
                }
            }

            Spacer(Modifier.height(10.dp))
            OutlinedButton(
                onClick = { viewModel.loadDevices() },
                modifier = Modifier.fillMaxWidth(),
                border = BorderStroke(1.dp, SolidColor(ApexColors.Border))
            ) {
                Icon(Icons.Rounded.Refresh, contentDescription = null, tint = ApexColors.Orange, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(8.dp))
                Text("Actualizar lista", color = ApexColors.Orange)
            }
        }

        // Registro
        Spacer(Modifier.height(22.dp))
        SectionLabel("// registro")
        Spacer(Modifier.height(8.dp))
        ApexCard(modifier = Modifier.fillMaxWidth()) {
            Column {
                if (state.log.isEmpty()) {
                    Text("Sin actividad todavía.", color = ApexColors.Muted, fontSize = 11.sp, fontFamily = FontFamily.Monospace)
                }
                state.log.forEach { line ->
                    Text(line, color = ApexColors.Text, fontSize = 11.sp, fontFamily = FontFamily.Monospace)
                }
            }
        }
    }
}

@Composable
private fun ConnPill(conn: ConnectionState) {
    val color = statusColor(conn)
    val label = when (conn) {
        is ConnectionState.Connected -> "EN LÍNEA"
        is ConnectionState.Connecting -> "CONECTANDO…"
        is ConnectionState.Failed -> "ERROR"
        is ConnectionState.Disconnected -> "SIN CONEXIÓN"
    }
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .clip(RoundedCornerShape(50))
            .background(color.copy(alpha = 0.12f))
            .border(1.dp, color.copy(alpha = 0.4f), RoundedCornerShape(50))
            .padding(horizontal = 10.dp, vertical = 5.dp)
    ) {
        Box(modifier = Modifier.size(7.dp).clip(CircleShape).background(color))
        Spacer(Modifier.width(6.dp))
        Text(label, color = color, fontSize = 9.sp, fontFamily = ApexMono, fontWeight = FontWeight.Bold)
    }
}

@Composable
private fun ExtraCell(label: String, value: String?, modifier: Modifier = Modifier) {
    Column(modifier = modifier, horizontalAlignment = Alignment.CenterHorizontally) {
        Text(text = value ?: "—", color = ApexColors.Orange, fontSize = 18.sp, fontWeight = FontWeight.Bold, fontFamily = ApexDisplay)
        Spacer(Modifier.height(2.dp))
        Text(text = label, color = ApexColors.Muted, fontSize = 10.sp)
    }
}

/**
 * Alertas: solo lo que de verdad está fuera de rango (no dependiente de cómo se maneja).
 * Lista vacía = todo en orden.
 */
private fun buildAlerts(state: com.apex.app.ui.LiveUiState): List<String> {
    val list = ArrayList<String>()
    val c = state.coolant
    if (c != null && c > 110) list.add("Temperatura alta: ${c}°C")
    val v = state.voltage
    if (v != null && v < 12.2f) list.add("Voltaje bajo: %.1f V (batería/alternador)".format(v))
    else if (v != null && v > 15.0f) list.add("Voltaje alto: %.1f V (regulador)".format(v))
    val m = state.map
    if (m != null && m <= 0) list.add("MAP sin señal: revisa el sensor")
    return list
}

/** Formatea un ajuste de mezcla con signo: +5% / -3%. */
private fun fmtTrim(v: Int): String = (if (v > 0) "+$v" else "$v") + "%"

private fun statusColor(state: ConnectionState) = when (state) {
    is ConnectionState.Connected -> ApexColors.Green
    is ConnectionState.Connecting -> ApexColors.Orange
    is ConnectionState.Failed -> ApexColors.Red
    is ConnectionState.Disconnected -> ApexColors.Muted
}
