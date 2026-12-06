package com.example.domain.engine

import kotlin.math.abs
import kotlin.math.ln
import kotlin.math.min

/**
 * Learns whether BATTERY_PROPERTY_CURRENT_NOW is in milliamps or microamps on this phone.
 * The check compares the raw reading with the current implied by the change in
 * BATTERY_PROPERTY_ENERGY_COUNTER and the battery voltage. Both candidates are 1000 times apart,
 * so the one that fits within a factor of 3 wins. Needs 2 agreeing checks. When the counter is
 * missing or the phone is idle, nothing is learned and the shared magnitude rule is used.
 */
class CurrentUnitLearner {
    enum class Unit { MILLIAMP, MICROAMP }

    var learned: Unit? = null
        private set
    private var lastNwh: Long? = null
    private var lastAtMs = 0L
    private var vote = 0

    fun observe(raw: Int, voltageMv: Int, energyNwh: Long?, atMs: Long) {
        if (energyNwh == null || voltageMv !in 2000..15000 || raw == 0 ||
            raw == Int.MIN_VALUE || raw == Int.MAX_VALUE
        ) {
            lastNwh = null
            return
        }
        val prev = lastNwh
        if (prev == null) {
            lastNwh = energyNwh
            lastAtMs = atMs
            return
        }
        val dtMs = atMs - lastAtMs
        if (dtMs < 10_000L) return
        lastNwh = energyNwh
        lastAtMs = atMs
        // nWh -> joules is x 3.6e-6; watts = joules / seconds.
        val watts = abs(energyNwh - prev) * 3.6e-3 / dtMs
        val expectedMa = watts / (voltageMv / 1000.0) * 1000.0
        if (expectedMa < 100.0) return
        val asMilliamps = abs(raw.toLong()).toDouble()
        val asMicroamps = asMilliamps / 1000.0
        if (asMicroamps <= 0.0) return
        val missMa = abs(ln(asMilliamps / expectedMa))
        val missUa = abs(ln(asMicroamps / expectedMa))
        if (min(missMa, missUa) > ln(3.0)) return
        vote = (vote + if (missMa < missUa) 1 else -1).coerceIn(-3, 3)
        if (vote >= 2) learned = Unit.MILLIAMP else if (vote <= -2) learned = Unit.MICROAMP
    }

    fun toMilliAmps(raw: Int, charging: Boolean): Float = when (learned) {
        Unit.MILLIAMP -> raw.toFloat()
        Unit.MICROAMP -> raw / 1000f
        null -> fallbackMilliAmps(raw, charging)
    }

    companion object {
        /**
         * Android documents microamps, but many phones report milliamps. While charging, a microamp
         * reading under 20 mA is not a real charge current, so 1..19999 is milliamps. Otherwise the
         * documented unit is used.
         */
        fun fallbackMilliAmps(raw: Int, charging: Boolean): Float {
            val mag = abs(raw.toLong())
            return if (charging && mag in 1L..19999L) raw.toFloat() else raw / 1000f
        }
    }
}
