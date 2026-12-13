package com.videoeditor.core

import kotlin.math.abs

/** One frame of lookahead rejects flashes. The moving baseline discounts sustained motion. */
class SceneDetector {
    private var older: IntArray? = null
    private var previous: IntArray? = null
    private var pending = -1L
    private var baseline = 4f
    private var last = -500L
    val cuts = mutableListOf<Long>()

    private fun delta(a: IntArray, b: IntArray): Float {
        var d = 0
        for (i in a.indices) d += abs(a[i]-b[i])
        return d.toFloat()/a.size
    }
    fun frame(ms: Long, samples: IntArray) {
        val prev = previous
        if (prev != null) {
            val score = delta(prev,samples)
            val before = older
            val flash = pending >= 0 && before != null && delta(before,samples) < score * 0.48f
            if (pending >= 0 && !flash) {
                cuts.add(pending)
                last = pending
            }
            pending = if (!flash && ms-last >= TimelineOps.MIN_SPLIT_MS && score >= maxOf(17f,baseline*2.8f)) ms else -1L
            if (pending < 0 && !flash) baseline = baseline*0.84f + score*0.16f
        }
        older = prev
        previous = samples
    }
}
