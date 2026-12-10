package com.apex.app.ui

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.apex.app.core.Result
import com.apex.app.data.bluetooth.BluetoothDeviceInfo
import com.apex.app.data.bluetooth.ConnectionState
import com.apex.app.data.bluetooth.ObdTransport
import com.apex.app.data.obd.ObdInitializer
import com.apex.app.data.obd.VehicleInfo
import com.apex.app.data.obd.VinDecoder
import com.apex.app.data.vehicle.VehicleProfile
import com.apex.app.data.vehicle.VehicleProfileRepository
import com.apex.app.data.obd.commands.CoolantCommand
import com.apex.app.data.obd.commands.EngineLoadCommand
import com.apex.app.data.obd.commands.FuelRateCommand
import com.apex.app.data.obd.commands.IntakeTempCommand
import com.apex.app.data.obd.commands.MafCommand
import com.apex.app.data.obd.commands.MapCommand
import com.apex.app.data.obd.commands.LongFuelTrimCommand
import com.apex.app.data.obd.commands.RpmCommand
import com.apex.app.data.obd.commands.ShortFuelTrimCommand
import com.apex.app.data.obd.commands.SpeedCommand
import com.apex.app.data.obd.commands.ThrottleCommand
import com.apex.app.data.obd.commands.TimingAdvanceCommand
import com.apex.app.data.obd.commands.VoltageCommand
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** Estado inmutable que la pantalla observa. */
data class LiveUiState(
    val connection: ConnectionState = ConnectionState.Disconnected,
    val devices: List<BluetoothDeviceInfo> = emptyList(),
    val rpm: Int? = null,
    val speed: Int? = null,
    val coolant: Int? = null,
    // Datos extra (se leen rotando, uno por ciclo)
    val throttle: Int? = null,
    val load: Int? = null,
    val map: Int? = null,
    val intakeTemp: Int? = null,
    val timing: Int? = null,
    val voltage: Float? = null,
    val vehicle: VehicleInfo? = null,
    val fuelStatus: String? = null,
    val fuelReady: Boolean = false,
    val fuelLh: Float? = null,          // consumo instantáneo (litros/hora)
    val kmPerGalLive: Float? = null,    // rendimiento instantáneo (km/galón)
    val fuelDiag: String? = null,       // diagnóstico: qué devuelve cada sensor
    val shortTrim: Int? = null,         // ajuste de mezcla corto plazo (STFT, %)
    val longTrim: Int? = null,          // ajuste de mezcla largo plazo (LTFT, %)
    val idleStable: Boolean? = null,    // estabilidad de ralentí (null = no está en ralentí)
    val idleSpread: Int? = null,        // variación de RPM en ralentí (máx - mín)
    val log: List<String> = emptyList()
)

class LiveViewModel(
    private val transport: ObdTransport,
    private val initializer: ObdInitializer,
    private val vehicleRepo: VehicleProfileRepository
) : ViewModel() {

    private companion object {
        const val POLL_DELAY_MS = 150L
        const val MAX_LOG_LINES = 40
    }

    private val _ui = MutableStateFlow(LiveUiState())
    val ui: StateFlow<LiveUiState> = _ui.asStateFlow()

    private val rpmCmd = RpmCommand()
    private val speedCmd = SpeedCommand()
    private val coolantCmd = CoolantCommand()
    private val throttleCmd = ThrottleCommand()
    private val loadCmd = EngineLoadCommand()
    private val mapCmd = MapCommand()
    private val intakeCmd = IntakeTempCommand()
    private val timingCmd = TimingAdvanceCommand()
    private val voltageCmd = VoltageCommand()
    private val fuelRateCmd = FuelRateCommand()
    private val mafLiveCmd = MafCommand()
    private val shortTrimCmd = ShortFuelTrimCommand()
    private val longTrimCmd = LongFuelTrimCommand()
    private var pollJob: Job? = null

    // Muestras de RPM en ralentí para medir la estabilidad.
    private val idleSamples = ArrayList<Int>()

    // Parámetros de consumo (se fijan al conectar desde el perfil).
    private var liveAfr = 14.7
    private var liveDensity = 745.0
    private var liveDisp = 0.0

    private val extraReaders: List<suspend () -> Unit> = listOf(
        ::readThrottle, ::readLoad, ::readMap, ::readIntake, ::readVoltage, ::readFuelLive, ::readTrims
    )
    private var extraIndex = 0

    init {
        viewModelScope.launch {
            transport.connectionState.collect { state ->
                _ui.value = _ui.value.copy(connection = state)
            }
        }
        loadDevices()
    }

    fun loadDevices() {
        when (val r = transport.pairedDevices()) {
            is Result.Success -> _ui.value = _ui.value.copy(devices = r.data)
            is Result.Failure -> appendLog(r.error.message)
        }
    }

    fun connect(address: String) {
        viewModelScope.launch {
            appendLog("Conectando a $address…")
            when (val r = transport.connect(address)) {
                is Result.Success -> {
                    appendLog("Conectado. Inicializando…")
                    initializer.initialize().forEach { appendLog(it) }
                    scanVehicle()
                    loadFuelParams()
                    checkFuelCapability()
                    startPolling()
                }
                is Result.Failure -> appendLog("Error: ${r.error.message}")
            }
        }
    }

    fun disconnect() {
        pollJob?.cancel()
        viewModelScope.launch {
            transport.disconnect()
            appendLog("Desconectado.")
        }
    }

    /** Barrido inicial: lee VIN y combustible, decodifica y crea el perfil solo. */
    private suspend fun scanVehicle() {
        appendLog("Barrido del vehículo…")

        // Primar el protocolo: la primera petición dispara la búsqueda del ELM327
        // (puede tardar). Esto la fija ANTES de leer el VIN, que si no se perdía.
        repeat(2) { transport.send("0100") }

        // VIN (modo 09 PID 02) — con diagnóstico de lo que respondió el carro.
        val vinResp = transport.send("0902")
        val vinRaw = if (vinResp is Result.Success) vinResp.data else "(sin respuesta)"
        appendLog("VIN resp: ${vinRaw.replace("\r", " ").replace("\n", " ").trim().take(60)}")
        val vin = if (vinResp is Result.Success) VinDecoder.parseVin(vinResp.data) else null

        // Combustible (modo 01 PID 51)
        val fuelResp = transport.send("0151")
        val fuelRaw = if (fuelResp is Result.Success) fuelResp.data else "(sin respuesta)"
        appendLog("Combustible resp: ${fuelRaw.replace("\r", " ").replace("\n", " ").trim().take(40)}")
        val diesel = if (fuelResp is Result.Success) VinDecoder.parseFuelType(fuelResp.data) else null

        if (vin == null && diesel == null) {
            appendLog("Tu carro no entregó VIN ni combustible por OBD. Ponlo a mano en 'Carro'.")
            return
        }

        var make: String? = null
        var model: String? = null
        var year: String? = null
        var disp: String? = null
        if (vin != null) {
            appendLog("VIN: $vin")
            val online = withContext(Dispatchers.IO) { VinDecoder.decodeOnline(vin) }
            if (online != null) {
                make = online.make; model = online.model; year = online.year; disp = online.displacementL
            }
            if (make == null) make = VinDecoder.makeFromVin(vin)
            if (year == null) year = VinDecoder.yearFromVin(vin)
        }

        val info = VehicleInfo(vin, make, model, year, diesel)
        _ui.value = _ui.value.copy(vehicle = info)
        val detected = listOfNotNull(make, model, year).joinToString(" ").ifBlank { "—" }
        val fuelTxt = diesel?.let { if (it) " · Diésel" else " · Gasolina" } ?: ""
        appendLog("Detectado: $detected$fuelTxt")

        // Crear/actualizar el perfil sin pisar lo que el usuario ya haya puesto.
        val current = vehicleRepo.load()
        val updated = current.copy(
            make = current.make.ifBlank { make ?: "" },
            model = current.model.ifBlank { model ?: "" },
            year = current.year.ifBlank { year ?: "" },
            vin = current.vin.ifBlank { vin ?: "" },
            displacementL = current.displacementL.ifBlank { disp ?: "" },
            diesel = diesel ?: current.diesel,
            nickname = current.nickname.ifBlank { listOfNotNull(make, model).joinToString(" ") }
        )
        vehicleRepo.save(updated)
    }

    /**
     * Prueba, al conectar, con qué método se puede medir el consumo y deja un
     * estado claro para la UI. Así el usuario sabe de una si va a funcionar o qué falta.
     */
    private suspend fun checkFuelCapability() {
        val disp = vehicleRepo.load().displacementL.toDoubleOrNull() ?: 0.0
        // 1. Caudal directo (PID 015E) — el método más exacto.
        val rate = readFloatRaw(FuelRateCommand())
        if (rate != null && rate > 0f) { setFuel(true, "Consumo listo · método: caudal directo"); return }
        // 2. Sensor MAF (PID 10).
        val maf = readFloatRaw(MafCommand())
        if (maf != null && maf > 0f) { setFuel(true, "Consumo listo · método: sensor MAF"); return }
        // 3. MAP + cilindrada (speed-density).
        val map = readIntRaw(MapCommand())
        if (map != null && map > 0) {
            if (disp > 0.0) setFuel(true, "Consumo listo · método: MAP + cilindrada (%.1f L)".format(disp))
            else setFuel(false, "Falta la CILINDRADA en “Carro” para medir el consumo")
            return
        }
        setFuel(false, "Tu carro no entrega datos de combustible por OBD")
    }

    private fun setFuel(ready: Boolean, status: String) {
        _ui.value = _ui.value.copy(fuelReady = ready, fuelStatus = status)
        appendLog(status)
    }

    private fun loadFuelParams() {
        val p = vehicleRepo.load()
        if (p.diesel) { liveAfr = 14.5; liveDensity = 832.0 } else { liveAfr = 14.7; liveDensity = 745.0 }
        liveDisp = p.displacementL.toDoubleOrNull() ?: 0.0
    }

    /**
     * Calcula el consumo en vivo con la misma lógica del viaje (caudal directo →
     * MAF → MAP+cilindrada) y deja un diagnóstico con lo que respondió cada sensor.
     */
    private suspend fun readFuelLive() {
        val rateDirect = readFloatRaw(fuelRateCmd)   // PID 015E
        val maf = readFloatRaw(mafLiveCmd)           // PID 10
        val mapV = readIntRaw(mapCmd)                // PID 0B
        val iat = readIntRaw(intakeCmd)              // PID 0F
        val rpm = _ui.value.rpm ?: 0
        val speed = _ui.value.speed ?: 0

        var lh: Float? = null
        when {
            rateDirect != null && rateDirect > 0f -> lh = rateDirect
            maf != null && maf > 0f -> lh = ((maf / liveAfr / liveDensity) * 3600.0).toFloat()
            mapV != null && mapV > 0 && iat != null && liveDisp > 0.0 && rpm > 0 -> {
                val iatK = iat + 273.15
                val airDensity = (mapV * 1000.0) / (287.0 * iatK)
                val volPerSec = (rpm / 2.0 / 60.0) * (liveDisp / 1000.0) * 0.85
                val gps = airDensity * volPerSec * 1000.0
                lh = ((gps / liveAfr / liveDensity) * 3600.0).toFloat()
            }
        }
        val kmGal = if (lh != null && lh > 0f && speed > 0)
            (speed / (lh / 3.785411784f)) else null
        val diag = "015E=${rateDirect?.let { "%.1f".format(it) } ?: "—"} · " +
            "MAF=${maf?.let { "%.1f".format(it) } ?: "—"} · " +
            "MAP=${mapV ?: "—"} · IAT=${iat ?: "—"} · " +
            "cil=${if (liveDisp > 0.0) "%.1f".format(liveDisp) else "—"}"
        _ui.value = _ui.value.copy(fuelLh = lh, kmPerGalLive = kmGal, fuelDiag = diag)
    }

    private suspend fun readFloatRaw(cmd: com.apex.app.data.obd.ObdCommand<Float>): Float? {
        val r = transport.send(cmd.command)
        if (r is Result.Success) {
            val p = cmd.parse(r.data)
            if (p is Result.Success) return p.data
        }
        return null
    }

    private suspend fun readIntRaw(cmd: com.apex.app.data.obd.ObdCommand<Int>): Int? {
        val r = transport.send(cmd.command)
        if (r is Result.Success) {
            val p = cmd.parse(r.data)
            if (p is Result.Success) return p.data
        }
        return null
    }

    private fun startPolling() {
        pollJob?.cancel()
        pollJob = viewModelScope.launch {
            while (isActive) {
                readRpm()
                readSpeed()
                readCoolant()
                // Un dato extra por ciclo (rotando), para no frenar los medidores grandes.
                extraReaders[extraIndex].invoke()
                extraIndex = (extraIndex + 1) % extraReaders.size
                delay(POLL_DELAY_MS)
            }
        }
    }

    private suspend fun readRpm() {
        val r = transport.send(rpmCmd.command)
        if (r is Result.Success) {
            val v = rpmCmd.parse(r.data)
            if (v is Result.Success) {
                _ui.value = _ui.value.copy(rpm = v.data)
                updateIdle(v.data)
            }
        }
    }

    /** Lee los ajustes de mezcla (STFT/LTFT). Si el carro no los da, quedan en null. */
    private suspend fun readTrims() {
        val st = readIntRaw(shortTrimCmd)
        val lt = readIntRaw(longTrimCmd)
        if (st != null || lt != null) {
            _ui.value = _ui.value.copy(
                shortTrim = st ?: _ui.value.shortTrim,
                longTrim = lt ?: _ui.value.longTrim
            )
        }
    }

    /**
     * Mide la estabilidad del ralentí: junta muestras de RPM cuando el carro está
     * quieto, caliente y sin acelerar, y calcula cuánto varían (máx - mín).
     */
    private fun updateIdle(rpm: Int) {
        val s = _ui.value
        val speed = s.speed ?: 0
        val throttle = s.throttle
        val coolant = s.coolant ?: 0
        val atIdle = speed == 0 && rpm in 400..1300 &&
            (throttle == null || throttle <= 5) && coolant >= 60
        if (!atIdle) {
            idleSamples.clear()
            if (s.idleStable != null || s.idleSpread != null) {
                _ui.value = _ui.value.copy(idleStable = null, idleSpread = null)
            }
            return
        }
        idleSamples.add(rpm)
        if (idleSamples.size > 20) idleSamples.removeAt(0)
        if (idleSamples.size >= 8) {
            val spread = (idleSamples.maxOrNull() ?: rpm) - (idleSamples.minOrNull() ?: rpm)
            _ui.value = _ui.value.copy(idleSpread = spread, idleStable = spread <= 80)
        }
    }

    private suspend fun readSpeed() {
        val r = transport.send(speedCmd.command)
        if (r is Result.Success) {
            val v = speedCmd.parse(r.data)
            if (v is Result.Success) _ui.value = _ui.value.copy(speed = v.data)
        }
    }

    private suspend fun readCoolant() {
        val r = transport.send(coolantCmd.command)
        if (r is Result.Success) {
            val v = coolantCmd.parse(r.data)
            if (v is Result.Success) _ui.value = _ui.value.copy(coolant = v.data)
        }
    }

    private suspend fun readThrottle() {
        val r = transport.send(throttleCmd.command)
        if (r is Result.Success) {
            val v = throttleCmd.parse(r.data)
            if (v is Result.Success) _ui.value = _ui.value.copy(throttle = v.data)
        }
    }

    private suspend fun readLoad() {
        val r = transport.send(loadCmd.command)
        if (r is Result.Success) {
            val v = loadCmd.parse(r.data)
            if (v is Result.Success) _ui.value = _ui.value.copy(load = v.data)
        }
    }

    private suspend fun readMap() {
        val r = transport.send(mapCmd.command)
        if (r is Result.Success) {
            val v = mapCmd.parse(r.data)
            if (v is Result.Success) _ui.value = _ui.value.copy(map = v.data)
        }
    }

    private suspend fun readIntake() {
        val r = transport.send(intakeCmd.command)
        if (r is Result.Success) {
            val v = intakeCmd.parse(r.data)
            if (v is Result.Success) _ui.value = _ui.value.copy(intakeTemp = v.data)
        }
    }

    private suspend fun readTiming() {
        val r = transport.send(timingCmd.command)
        if (r is Result.Success) {
            val v = timingCmd.parse(r.data)
            if (v is Result.Success) _ui.value = _ui.value.copy(timing = v.data)
        }
    }

    private suspend fun readVoltage() {
        val r = transport.send(voltageCmd.command)
        if (r is Result.Success) {
            val v = voltageCmd.parse(r.data)
            if (v is Result.Success) _ui.value = _ui.value.copy(voltage = v.data)
        }
    }

    private fun appendLog(msg: String) {
        _ui.value = _ui.value.copy(log = (_ui.value.log + msg).takeLast(MAX_LOG_LINES))
    }

    /** Fábrica manual (inyección simple, sin Hilt por ahora). */
    class Factory(
        private val transport: ObdTransport,
        private val initializer: ObdInitializer,
        private val vehicleRepo: VehicleProfileRepository
    ) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T =
            LiveViewModel(transport, initializer, vehicleRepo) as T
    }
}
