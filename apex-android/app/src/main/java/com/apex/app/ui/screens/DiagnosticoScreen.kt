package com.apex.app.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.apex.app.data.diagnostics.ApexDiagnostics
import com.apex.app.ui.components.ApexCard
import com.apex.app.ui.components.SectionLabel
import com.apex.app.ui.theme.ApexColors
import kotlinx.coroutines.launch

@Composable
fun DiagnosticoScreen() {
    val scope = rememberCoroutineScope()
    var items by remember { mutableStateOf<List<ApexDiagnostics.Item>>(emptyList()) }
    var running by remember { mutableStateOf(false) }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(16.dp)
    ) {
        SectionLabel("Diagnóstico de tu carro")
        Spacer(Modifier.height(6.dp))
        Text(
            "Conéctate al OBD en “En vivo” y pulsa probar. APEX revisa qué funciona en TU carro y te lo dice con ✅ / ⚠️ / ❌.",
            color = ApexColors.Muted, fontSize = 12.sp
        )
        Spacer(Modifier.height(16.dp))

        Button(
            onClick = {
                if (!running) {
                    running = true
                    items = emptyList()
                    scope.launch {
                        ApexDiagnostics.run { items = it }
                        running = false
                    }
                }
            },
            modifier = Modifier.fillMaxWidth().height(52.dp),
            colors = ButtonDefaults.buttonColors(
                containerColor = ApexColors.Orange, contentColor = ApexColors.OnOrange
            )
        ) {
            Text(if (running) "Probando…" else "Probar mi carro", fontWeight = FontWeight.Bold, fontSize = 16.sp)
        }

        if (items.isNotEmpty()) {
            val ok = items.count { it.status == ApexDiagnostics.OK }
            Spacer(Modifier.height(16.dp))
            Text(
                "$ok de ${items.size} funciones OK",
                color = ApexColors.Cyan, fontSize = 13.sp, fontWeight = FontWeight.Bold
            )
            Spacer(Modifier.height(10.dp))
            items.forEach { item ->
                DiagRow(item)
                Spacer(Modifier.height(8.dp))
            }
        }

        Spacer(Modifier.height(20.dp))
    }
}

@Composable
private fun DiagRow(item: ApexDiagnostics.Item) {
    val (mark, color) = when (item.status) {
        ApexDiagnostics.OK -> "✅" to ApexColors.Green
        ApexDiagnostics.FAIL -> "❌" to ApexColors.Red
        else -> "⚠️" to ApexColors.Orange
    }
    ApexCard(modifier = Modifier.fillMaxWidth()) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(
                modifier = Modifier.size(28.dp).clip(RoundedCornerShape(50))
                    .background(color.copy(alpha = 0.14f)),
                contentAlignment = Alignment.Center
            ) { Text(mark, fontSize = 14.sp) }
            Spacer(Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(item.name, color = ApexColors.Text, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
                Text(item.detail, color = color, fontSize = 11.sp)
            }
        }
    }
}
