package io.github.gentuser.datum.util

import kotlin.math.abs

/**
 * Exponential moving average for a scalar sensor channel.
 *
 * The first sample passes through untouched so gauges don't ease in from zero;
 * later samples move [alpha] of the way toward the raw value. Lower alphas
 * give heavier inertia. Not thread-safe: call from the sensor callback thread
 * (or a single dispatcher) only.
 */
class EmaFilter(private val alpha: Float) {

    var value: Float? = null
        private set

    fun update(sample: Float): Float {
        val current = value
        val next = if (current == null) sample else current + (sample - current) * alpha
        value = next
        return next
    }

    fun reset() {
        value = null
    }
}

/**
 * Drop-based emission gate: [allow] returns true at most once per
 * [minIntervalMs]. Dropped samples are discarded (callers keep their own
 * smoothed/peak state), which keeps UI emission at a fixed cadence without
 * queuing stale values. The first call always allows.
 */
class RateGate(
    private val minIntervalMs: Long,
    private val clock: () -> Long = System::currentTimeMillis
) {
    private var lastAllowedMs: Long? = null

    fun allow(): Boolean {
        val now = clock()
        val last = lastAllowedMs
        return if (last == null || now - last >= minIntervalMs) {
            lastAllowedMs = now
            true
        } else {
            false
        }
    }

    fun reset() {
        lastAllowedMs = null
    }
}

/**
 * Numeric deadband: returns [previous] when this value is within
 * [minDelta] of it, so the last digit doesn't flicker at rest.
 */
fun Float.deadbanded(previous: Float?, minDelta: Float): Float =
    if (previous == null || abs(this - previous) >= minDelta) this else previous
