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
import androidx.compose.material.icons.rounded.Speed
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.apex.app.data.bluetooth.ConnectionState
import com.apex.app.data.vehicle.VehicleProfileRepository
import com.apex.app.ui.LiveViewModel
import com.apex.app.ui.theme.ApexColors
import com.apex.app.ui.theme.ApexDisplay
import com.apex.app.ui.theme.ApexMono

@Composable
fun InicioScreen(viewModel: LiveViewModel, onGoLive: () -> Unit) {
    val state by viewModel.ui.collectAsState()
    val connected = state.connection is ConnectionState.Connected
    val context = LocalContext.current
    val profile = remember { VehicleProfileRepository(context).load() }

    val carName = profile.nickname.ifBlank {
        listOf(profile.make, profile.model).filter { it.isNotBlank() }.joinToString(" ").ifBlank { "Tu carro" }
    }
    val carParts = listOf(profile.make, profile.model, profile.year).filter { it.isNotBlank() }.joinToString(" ")
    val carSub = if (carParts.isBlank()) "Configúralo en Más → Carro"
        else "$carParts · ${if (profile.diesel) "Diésel" else "Gasolina"}"

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp)
            .padding(top = 18.dp, bottom = 26.dp)
    ) {
        // ---- HERO con glow ----
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(22.dp))
                .background(
                    Brush.linearGradient(
                        listOf(ApexColors.Orange.copy(alpha = 0.16f), ApexColors.Surface)
                    )
                )
                .border(1.dp, ApexColors.Orange.copy(alpha = 0.22f), RoundedCornerShape(22.dp))
                .padding(20.dp)
        ) {
            Column(modifier = Modifier.fillMaxWidth()) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        BrandWord()
                    }
                    StatusPill(connected)
                }
                Spacer(Modifier.height(4.dp))
                Text(
                    "RENDIMIENTO REAL · OBD-II",
                    color = ApexColors.Faint,
                    fontSize = 10.sp,
                    fontFamily = ApexMono,
                    letterSpacing = 1.5.sp
                )
                Spacer(Modifier.height(20.dp))
                Text("MI VEHÍCULO", color = ApexColors.Faint, fontSize = 9.sp, fontFamily = ApexMono, letterSpacing = 1.2.sp)
                Spacer(Modifier.height(4.dp))
                Text(carName, color = ApexColors.Text, fontSize = 22.sp, fontWeight = FontWeight.Black, fontFamily = ApexDisplay)
                Text(carSub, color = ApexColors.Muted, fontSize = 12.sp)
            }
        }

        Spacer(Modifier.height(16.dp))

        // ---- Datos rápidos (si está conectado) ----
        if (connected) {
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                QuickStat("RPM", state.rpm?.toString() ?: "—", ApexColors.Orange, Modifier.weight(1f))
                QuickStat("KM/H", state.speed?.toString() ?: "—", ApexColors.Cyan, Modifier.weight(1f))
                QuickStat("MOTOR", state.coolant?.let { "$it°" } ?: "—", ApexColors.Green, Modifier.weight(1f))
            }
        } else {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(16.dp))
                    .background(ApexColors.Surface)
                    .border(1.dp, ApexColors.LineSoft, RoundedCornerShape(16.dp))
                    .padding(16.dp)
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(
                        modifier = Modifier.size(8.dp).clip(CircleShape).background(ApexColors.Muted)
                    )
                    Spacer(Modifier.width(10.dp))
                    Text(
                        "Conéctate al OBD para ver el motor en vivo.",
                        color = ApexColors.Muted, fontSize = 13.sp
                    )
                }
            }
        }

        Spacer(Modifier.height(16.dp))

        // ---- CTA ----
        Button(
            onClick = onGoLive,
            modifier = Modifier.fillMaxWidth().height(54.dp),
            shape = RoundedCornerShape(16.dp),
            colors = ButtonDefaults.buttonColors(
                containerColor = ApexColors.Orange,
                contentColor = ApexColors.OnOrange
            )
        ) {
            Icon(imageVector = Icons.Rounded.Speed, contentDescription = null, modifier = Modifier.size(20.dp))
            Spacer(Modifier.width(10.dp))
            Text(
                text = if (connected) "Ver datos en vivo" else "Conectar y medir",
                fontWeight = FontWeight.Bold, fontSize = 15.sp
            )
        }

        Spacer(Modifier.height(24.dp))

        // ---- Qué puedes hacer ----
        Text("QUÉ PUEDES HACER", color = ApexColors.Faint, fontSize = 10.sp, fontFamily = ApexMono, letterSpacing = 1.2.sp)
        Spacer(Modifier.height(10.dp))
        FeatureRow("📊", "Datos en vivo", "RPM, temperatura, consumo", ApexColors.Orange)
        FeatureRow("🏁", "Medir piques", "0–100, ¼ de milla con GPS", ApexColors.Cyan)
        FeatureRow("🗺️", "Viajes", "Ruta, consumo y análisis", ApexColors.Green)
        FeatureRow("🔧", "Escáner", "Lee y borra códigos de falla", ApexColors.Violet)
    }
}

@Composable
private fun BrandWord() {
    Row {
        Text("AP", color = ApexColors.Text, fontSize = 34.sp, fontWeight = FontWeight.Black, fontFamily = ApexDisplay, letterSpacing = 3.sp)
        Text("E", color = ApexColors.Orange, fontSize = 34.sp, fontWeight = FontWeight.Black, fontFamily = ApexDisplay, letterSpacing = 3.sp)
        Text("X", color = ApexColors.Text, fontSize = 34.sp, fontWeight = FontWeight.Black, fontFamily = ApexDisplay, letterSpacing = 3.sp)
    }
}

@Composable
private fun StatusPill(connected: Boolean) {
    val color = if (connected) ApexColors.Green else ApexColors.Muted
    val label = if (connected) "CONECTADO" else "SIN CONEXIÓN"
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
private fun QuickStat(label: String, value: String, accent: Color, modifier: Modifier = Modifier) {
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(14.dp))
            .background(ApexColors.Surface2)
            .border(1.dp, ApexColors.LineSoft, RoundedCornerShape(14.dp))
            .padding(vertical = 14.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Text(value, color = accent, fontSize = 24.sp, fontWeight = FontWeight.Black, fontFamily = ApexDisplay)
        Spacer(Modifier.height(2.dp))
        Text(label, color = ApexColors.Faint, fontSize = 9.sp, fontFamily = ApexMono)
    }
}

@Composable
private fun FeatureRow(emoji: String, title: String, sub: String, accent: Color) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 5.dp)
            .clip(RoundedCornerShape(14.dp))
            .background(ApexColors.Surface)
            .border(1.dp, ApexColors.LineSoft, RoundedCornerShape(14.dp))
            .padding(14.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            modifier = Modifier.size(38.dp).clip(RoundedCornerShape(11.dp)).background(accent.copy(alpha = 0.14f)),
            contentAlignment = Alignment.Center
        ) { Text(emoji, fontSize = 17.sp) }
        Spacer(Modifier.width(13.dp))
        Column {
            Text(title, color = ApexColors.Text, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
            Text(sub, color = ApexColors.Muted, fontSize = 11.sp)
        }
    }
}
