package com.example.calorietracker.domain

import org.junit.Assert.*
import org.junit.Test

class BodyWeightPolicyTest {
    @Test fun rejectsOverflowNanAndOutOfRangeValues() {
        listOf("1e39", "NaN", "Infinity", "-1", "0", "19.99", "400.01", "").forEach {
            assertNull(it, BodyWeightPolicy.parse(it))
        }
        assertFalse(BodyWeightPolicy.isValid(Float.POSITIVE_INFINITY))
    }

    @Test fun acceptsBoundaryAndOrdinaryWeights() {
        listOf(20f, 67.85f, 400f).forEach {
            assertTrue(BodyWeightPolicy.isValid(it))
            assertEquals(it, BodyWeightPolicy.parse(it.toString())!!, 0f)
        }
    }
}
