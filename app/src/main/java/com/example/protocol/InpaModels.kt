package com.example.protocol

import kotlin.math.sin

data class InpaUifEntry(
    val module: Tool32EcuModule,
    val status: String,
    val zbNumber: String,
    val date: String,
    val vin: String,
    val faultCount: Int,
    val faults: List<DtcFault>,
    val latencyMs: Long,
    val isSimulated: Boolean
)

data class InpaAnalogChannel(
    val key: String,
    val label: String,
    val unit: String,
    val value: Double,
    val min: Double,
    val max: Double,
    val warnThreshold: Double? = null,
    val warnBelow: Boolean = false
) {
    val fraction: Float
        get() = ((value - min) / (max - min).coerceAtLeast(0.001)).toFloat().coerceIn(0f, 1f)

    val isWarning: Boolean
        get() = warnThreshold != null && if (warnBelow) value < warnThreshold else value > warnThreshold
}

data class InpaDigitalBit(
    val key: String,
    val label: String,
    val active: Boolean,
    val isFaultStyle: Boolean = false
)

data class InpaActuatorTest(
    val id: String,
    val moduleId: String,
    val name: String,
    val description: String,
    val udsCommand: ByteArray,
    val confirmationMessage: String
)

data class InpaLiveSnapshot(
    val analogs: List<InpaAnalogChannel> = emptyList(),
    val digitals: List<InpaDigitalBit> = emptyList(),
    val roughRunningCyls: List<Double> = emptyList(),
    val timestampMs: Long = 0L,
    val isSimulated: Boolean = false
)

object InpaCatalog {

    val actuatorTests: List<InpaActuatorTest> = listOf(
        InpaActuatorTest(
            id = "fuel_pump_prime",
            moduleId = "EKP",
            name = "Fuel Pump Prime (10s)",
            description = "Energizes low-pressure electric fuel pump (EKP 0x17) for priming after filter service.",
            udsCommand = byteArrayOf(0x2F, 0x01, 0x0A, 0x03, 0x01),
            confirmationMessage = "Prime the low-pressure fuel pump now? Confirm fuel lines are sealed and ignition is ON."
        ),
        InpaActuatorTest(
            id = "rad_fan_50",
            moduleId = "DME",
            name = "Electric Radiator Fan (50%)",
            description = "Drives the DME-controlled cooling fan PWM duty to 50% for thermal verification.",
            udsCommand = byteArrayOf(0x2F, 0x01, 0x12, 0x03, 0x32),
            confirmationMessage = "Spin the radiator cooling fan at 50%? Keep hands and tools clear of the engine bay."
        ),
        InpaActuatorTest(
            id = "throttle_sweep",
            moduleId = "DME",
            name = "Throttle Body Actuator Sweep",
            description = "Commands electronic throttle butterfly open/closed end-stop sweep (engine OFF).",
            udsCommand = byteArrayOf(0x2F, 0x01, 0x15, 0x03, 0x01),
            confirmationMessage = "Sweep the throttle body actuator? Engine must be OFF with ignition ON (KL15)."
        ),
        InpaActuatorTest(
            id = "kombi_gauge_sweep",
            moduleId = "KOMBI",
            name = "KOMBI Instrument Self-Test",
            description = "Runs cluster pointer sweep, LCD segment check, and warning telltale lamp test.",
            udsCommand = byteArrayOf(0x31, 0x01, 0x0F, 0x60),
            confirmationMessage = "Trigger full KOMBI gauge and telltale lamp self-test?"
        ),
        InpaActuatorTest(
            id = "coolant_pump_bleed",
            moduleId = "DME",
            name = "Electric Water Pump Bleed",
            description = "Initiates electric coolant pump air-bleeding cycle (DME Routine 0x0F18).",
            udsCommand = byteArrayOf(0x31, 0x01, 0x0F, 0x18),
            confirmationMessage = "Start electric coolant pump bleed procedure? Verify coolant level and battery charger."
        ),
        InpaActuatorTest(
            id = "dsc_valve_check",
            moduleId = "DSC",
            name = "DSC Solenoid Buzz Check",
            description = "Briefly pulses hydraulic ABS/DSC valve relays to verify coil response.",
            udsCommand = byteArrayOf(0x31, 0x01, 0x0F, 0x29),
            confirmationMessage = "Run DSC solenoid check? Vehicle must be stationary in Park with parking brake engaged."
        )
    )

    fun simulateLiveSnapshot(tick: Long): InpaLiveSnapshot {
        val t = tick * 0.4
        return InpaLiveSnapshot(
            analogs = listOf(
                InpaAnalogChannel("rpm", "Engine Speed", "rpm", 688.0 + sin(t) * 26.0, 0.0, 7000.0, 6200.0),
                InpaAnalogChannel("ect", "Coolant Temp", "°C", 91.5 + sin(t * 0.25) * 1.8, -20.0, 130.0, 112.0),
                InpaAnalogChannel("oil", "Oil Temp", "°C", 96.0 + sin(t * 0.18) * 2.0, -20.0, 150.0, 128.0),
                InpaAnalogChannel("iat", "Intake Air", "°C", 34.0 + sin(t * 0.3) * 1.2, -20.0, 90.0, 65.0),
                InpaAnalogChannel("map", "Manifold / Boost", "kPa", 102.0 + sin(t * 0.5) * 5.0, 20.0, 280.0, 240.0),
                InpaAnalogChannel("rail", "Fuel Rail Press.", "bar", 151.0 + sin(t * 0.6) * 4.5, 0.0, 350.0, 300.0),
                InpaAnalogChannel("lambda", "Lambda Bank 1", "λ", 1.00 + sin(t * 0.9) * 0.03, 0.70, 1.30),
                InpaAnalogChannel("ubatt", "Battery (KL30)", "V", 13.86 + sin(t * 0.35) * 0.14, 9.0, 16.0, 12.2, warnBelow = true),
                InpaAnalogChannel("ign", "Ignition Advance", "°BTDC", 8.5 + sin(t * 0.7) * 1.8, -10.0, 45.0),
                InpaAnalogChannel("thr", "Throttle Valve", "%", 4.4 + sin(t * 0.8) * 0.8, 0.0, 100.0),
                InpaAnalogChannel("load", "Engine Load", "%", 18.2 + sin(t * 0.65) * 2.4, 0.0, 100.0, 92.0),
                InpaAnalogChannel("maf", "Air Mass Flow", "g/s", 4.2 + sin(t * 0.55) * 0.4, 0.0, 280.0)
            ),
            digitals = listOf(
                InpaDigitalBit("kl15", "KL15 Ignition", true),
                InpaDigitalBit("kl30", "KL30 Voltage OK", true),
                InpaDigitalBit("idle", "Idle Switch", true),
                InpaDigitalBit("park", "Gear in P / N", true),
                InpaDigitalBit("brake", "Brake Pedal", false),
                InpaDigitalBit("ekp", "Fuel Pump Relay", true),
                InpaDigitalBit("fan", "Radiator Fan", false),
                InpaDigitalBit("ac", "A/C Compressor", false),
                InpaDigitalBit("knock", "Knock Control", false, isFaultStyle = true),
                InpaDigitalBit("mil", "MIL / Check Eng.", false, isFaultStyle = true),
                InpaDigitalBit("transport", "Transport Mode", false, isFaultStyle = true),
                InpaDigitalBit("caf", "Coding Valid", true)
            ),
            roughRunningCyls = listOf(
                0.12 + sin(t + 0.0) * 0.18,
                -0.08 + sin(t + 1.1) * 0.22,
                0.05 + sin(t + 2.2) * 0.15,
                0.19 + sin(t + 3.1) * 0.28,
                -0.14 + sin(t + 4.0) * 0.19,
                0.04 + sin(t + 5.2) * 0.16
            ),
            timestampMs = System.currentTimeMillis(),
            isSimulated = true
        )
    }

    fun simulateUifEntry(module: Tool32EcuModule): InpaUifEntry {
        val faults = when (module.id) {
            "DME" -> listOf(
                DtcFault("120408", 0x28, "Charging pressure control: switch-off as consequence", true, false)
            )
            "FEM" -> listOf(
                DtcFault("804415", 0x24, "Rain-light-solar sensor: signal plausibility", false, true)
            )
            else -> emptyList()
        }
        return InpaUifEntry(
            module = module,
            status = "OKAY",
            zbNumber = module.defaultZbNumber,
            date = "2025-02-11",
            vin = "WBA8B7G59HK001234",
            faultCount = faults.size,
            faults = faults,
            latencyMs = (18L + (module.address % 15)),
            isSimulated = true
        )
    }
}
