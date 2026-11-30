package com.example.calorietracker.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class SleepDurationPolicyTest {
    @Test fun acceptsMinutesWithinOneDayAndAnOmittedUnit() {
        assertEquals(465, SleepDurationPolicy.parse("7", "45"))
        assertEquals(420, SleepDurationPolicy.parse("7", ""))
        assertEquals(45, SleepDurationPolicy.parse("", "45"))
        assertEquals(1440, SleepDurationPolicy.parse("24", "0"))
        assertEquals(0, SleepDurationPolicy.parse("0", "0"))
    }

    @Test fun rejectsInvalidInputInsteadOfOverwritingThePreviousDuration() {
        for ((hours, minutes) in listOf("" to "", "七" to "30", "7" to "-1", "24" to "1",
            "25" to "0", "1" to "60", "2147483647" to "0", "0" to "999999999999")) {
            assertNull("hours=$hours minutes=$minutes", SleepDurationPolicy.parse(hours, minutes))
        }
    }
}
