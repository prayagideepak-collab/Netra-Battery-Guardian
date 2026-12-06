package com.example.domain.engine

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class CurrentUnitLearnerTest {
    private val v = 4000 // mV

    /** Feeds a steady 1500 mA, 4 V = 6 W charge as energy counter steps every 15 s. */
    private fun feed(l: CurrentUnitLearner, raw: Int, steps: Int) {
        // 6 W for 15 s = 90 J = 25,000,000 nWh
        for (i in 0..steps) l.observe(raw, v, 1_000_000_000L + i * 25_000_000L, i * 15_000L)
    }

    @Test
    fun milliampPhoneUnderTwoAmpsIsLearnedAsMilliamps() {
        val l = CurrentUnitLearner()
        feed(l, 1500, 4)
        assertEquals(CurrentUnitLearner.Unit.MILLIAMP, l.learned)
        assertEquals(1500f, l.toMilliAmps(1500, true), 0.01f)
    }

    @Test
    fun microampPhoneIsLearnedAsMicroamps() {
        val l = CurrentUnitLearner()
        feed(l, 1_500_000, 4)
        assertEquals(CurrentUnitLearner.Unit.MICROAMP, l.learned)
        assertEquals(1500f, l.toMilliAmps(1_500_000, true), 0.01f)
    }

    @Test
    fun noCounterLearnsNothingAndFallsBackToMagnitudeRule() {
        val l = CurrentUnitLearner()
        for (i in 0..4) l.observe(1500, v, null, i * 15_000L)
        assertNull(l.learned)
        // charging: 1500 cannot be a microamp charge current, so it is milliamps
        assertEquals(1500f, l.toMilliAmps(1500, true), 0.01f)
        // not charging: spec unit (microamps)
        assertEquals(1.5f, l.toMilliAmps(1500, false), 0.01f)
    }

    @Test
    fun readingThatFitsNeitherUnitIsNotLearned() {
        val l = CurrentUnitLearner()
        feed(l, 40_000_000, 6)
        assertNull(l.learned)
    }

    @Test
    fun idleDrainBelowTheThresholdIsNotLearned() {
        val l = CurrentUnitLearner()
        for (i in 0..6) l.observe(30, v, 1_000_000_000L + i * 100_000L, i * 15_000L)
        assertNull(l.learned)
    }

    @Test
    fun fallbackRuleReadsMilliampChargingBelowTwoAmps() {
        assertEquals(1500f, CurrentUnitLearner.fallbackMilliAmps(1500, true), 0.01f)
        assertEquals(500f, CurrentUnitLearner.fallbackMilliAmps(500, true), 0.01f)
        assertEquals(-650f, CurrentUnitLearner.fallbackMilliAmps(-650_000, false), 0.01f)
        assertEquals(3000f, CurrentUnitLearner.fallbackMilliAmps(3_000_000, true), 0.01f)
    }
}
