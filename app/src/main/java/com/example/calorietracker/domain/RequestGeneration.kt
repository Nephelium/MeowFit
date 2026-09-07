package com.example.calorietracker.domain

/** A cancelled/cleared session can never accept an earlier response. */
class RequestGeneration {
    private var generation = 0L
    @Synchronized fun current(): Long = generation
    @Synchronized fun invalidate(): Long = ++generation
    @Synchronized fun accepts(token: Long): Boolean = token == generation
}
