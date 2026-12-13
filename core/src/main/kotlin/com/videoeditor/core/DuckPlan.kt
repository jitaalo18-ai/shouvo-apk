package com.videoeditor.core

/** Main-track automation, measured relative to the current main clip in microseconds. */
class DuckPlan private constructor(private val start: LongArray, private val end: LongArray) {
    fun gain(us: Long): Float {
        if (start.isEmpty()) return 1f
        val index = start.binarySearch(us)
        if (index >= 0) return 0.2f
        val next = -index - 1
        val recovery = if (next == 0) 1f else (us - end[next-1]) / 220_000f
        val attack = if (next == start.size) 1f else (start[next] - us) / 90_000f
        return 0.2f + 0.8f * minOf(attack, recovery).coerceIn(0f,1f)
    }

    companion object {
        val NONE = DuckPlan(longArrayOf(),longArrayOf())
        fun windows(clips: List<Clip>): List<MsRange> {
            val merged = mutableListOf<MsRange>()
            for (c in clips.filter { it.track == Track.OVERLAY && it.kind == MediaKind.VIDEO &&
                it.isAudible && it.audio.duckMain && it.audio.volume > 0f }.sortedBy { it.timelineStartMs }) {
                val last = merged.lastOrNull()
                if (last == null || c.timelineStartMs > last.endMs)
                    merged.add(MsRange(c.timelineStartMs,c.timelineEndMs))
                else merged[merged.lastIndex] = last.copy(endMs=maxOf(last.endMs,c.timelineEndMs))
            }
            return merged
        }
        fun forClip(c: Clip, windows: List<MsRange>): DuckPlan {
            if (c.track != Track.MAIN || windows.isEmpty()) return NONE
            val spans = windows.filter { it.endMs+220 > c.timelineStartMs && it.startMs-90 < c.timelineEndMs }
            if (spans.isEmpty()) return NONE
            return DuckPlan(LongArray(spans.size){ (spans[it].startMs-c.timelineStartMs)*1000 },
                LongArray(spans.size){ (spans[it].endMs-c.timelineStartMs)*1000 })
        }
    }
}
