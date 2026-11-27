package com.apex.app.data.diagnostics

import com.apex.app.ServiceGraph
import com.apex.app.core.Result
import com.apex.app.data.bluetooth.ConnectionState
import com.apex.app.data.bluetooth.ObdTransport
import com.apex.app.data.obd.ObdCommand
import com.apex.app.data.obd.VinDecoder
import com.apex.app.data.obd.commands.CoolantCommand
import com.apex.app.data.obd.commands.FuelPressureCommand
import com.apex.app.data.obd.commands.FuelRailPressureCommand
import com.apex.app.data.obd.commands.FuelRateCommand
import com.apex.app.data.obd.commands.MafCommand
import com.apex.app.data.obd.commands.MapCommand
import com.apex.app.data.obd.commands.RpmCommand
import com.apex.app.data.obd.commands.SpeedCommand
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * Prueba, en el carro real del usuario, qué funciones de APEX sirven y cuáles no,
 * y entrega una lista de resultados ✅/⚠️/❌. No adivina: lee el OBD de verdad.
 */
object ApexDiagnostics {

    const val OK = 1
    const val FAIL = 2
    const val WARN = 3

    data class Item(val name: String, val status: Int, val detail: String)

    suspend fun run(update: (List<Item>) -> Unit) = withContext(Dispatchers.IO) {
        val t = ServiceGraph.transport
        val sp = ServiceGraph.speedProvider
        val profile = ServiceGraph.vehicleRepo.load()
        val items = ArrayList<Item>()
        fun push(i: Item) { items.add(i); update(ArrayList(items)) }

        // GPS (no depende del OBD).
        val gpsOk = sp.hasLocationPermission() && sp.isGpsEnabled()
        push(Item("GPS (ubicación)", if (gpsOk) OK else FAIL,
            if (gpsOk) "Activo" else "Falta permiso o el GPS está apagado"))

        // Conexión OBD.
        val connected = t.connectionState.value is ConnectionState.Connected
        push(Item("Conexión OBD", if (connected) OK else FAIL,
            if (connected) "Conectado" else "Conéctate en 'En vivo' antes de probar"))
        if (!connected) {
            listOf("RPM", "Velocidad", "Temperatura motor", "VIN / perfil",
                "Consumo de combustible", "Presión de combustible", "Lectura de códigos").forEach {
                push(Item(it, WARN, "Requiere conexión OBD"))
            }
            return@withContext
        }

        val rpm = readInt(t, RpmCommand())
        push(Item("RPM", if (rpm != null) OK else FAIL, rpm?.let { "$it rpm" } ?: "Sin respuesta"))

        val spd = readInt(t, SpeedCommand())
        push(Item("Velocidad", if (spd != null) OK else FAIL, spd?.let { "$it km/h" } ?: "Sin respuesta"))

        val cool = readInt(t, CoolantCommand())
        push(Item("Temperatura motor", if (cool != null) OK else FAIL, cool?.let { "$it°C" } ?: "Sin respuesta"))

        val vinResp = t.send("0902")
        val vin = if (vinResp is Result.Success) VinDecoder.parseVin(vinResp.data) else null
        push(Item("VIN / perfil", if (vin != null) OK else WARN,
            vin ?: "El carro no entregó VIN (ponlo a mano en 'Carro')"))

        val disp = profile.displacementL.toDoubleOrNull() ?: 0.0
        val rate = readFloat(t, FuelRateCommand())
        val maf = readFloat(t, MafCommand())
        val map = readInt(t, MapCommand())
        val cons = when {
            rate != null && rate > 0f -> Item("Consumo de combustible", OK, "Listo · caudal directo (015E)")
            maf != null && maf > 0f -> Item("Consumo de combustible", OK, "Listo · sensor MAF")
            map != null && map > 0 && disp > 0.0 -> Item("Consumo de combustible", OK, "Listo · MAP + cilindrada")
            map != null && map > 0 -> Item("Consumo de combustible", WARN, "Falta la cilindrada en 'Carro'")
            else -> Item("Consumo de combustible", FAIL, "El carro no entrega datos de combustible")
        }
        push(cons)

        val pres = readInt(t, FuelRailPressureCommand()) ?: readInt(t, FuelPressureCommand())
        push(Item("Presión de combustible", if (pres != null && pres > 0) OK else WARN,
            if (pres != null && pres > 0) "$pres kPa" else "No disponible en este carro"))

        val dtc = t.send("03")
        val dtcOk = dtc is Result.Success && dtc.data.replace(" ", "").contains("43")
        push(Item("Lectura de códigos", if (dtcOk) OK else WARN,
            if (dtcOk) "Responde correctamente" else "Sin respuesta o bloqueado por el carro"))
    }

    private suspend fun readInt(t: ObdTransport, cmd: ObdCommand<Int>): Int? {
        val r = t.send(cmd.command)
        if (r is Result.Success) {
            val p = cmd.parse(r.data)
            if (p is Result.Success) return p.data
        }
        return null
    }

    private suspend fun readFloat(t: ObdTransport, cmd: ObdCommand<Float>): Float? {
        val r = t.send(cmd.command)
        if (r is Result.Success) {
            val p = cmd.parse(r.data)
            if (p is Result.Success) return p.data
        }
        return null
    }
}
