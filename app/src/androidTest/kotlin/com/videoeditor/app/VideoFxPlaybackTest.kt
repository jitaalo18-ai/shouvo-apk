package com.videoeditor.app

import androidx.media3.common.Player
import com.videoeditor.app.data.clipFrom
import com.videoeditor.app.media.PlaybackController
import com.videoeditor.core.*
import kotlinx.coroutines.*
import org.junit.Assert.*
import org.junit.Test

class VideoFxPlaybackTest {
    @Test fun stoppedOverlayResumes() = runBlocking {
        val main=clipFrom(Fixtures.info("speech_test.mp4"),Track.MAIN)
        val effect=main.copy(id="upper",track=Track.OVERLAY)
        withContext(Dispatchers.Main){
            val scope=CoroutineScope(SupervisorJob()+Dispatchers.Main)
            val p=PlaybackController(Fixtures.target,scope)
            try {
                p.setTimeline(Timeline(listOf(main,effect)))
                p.play()
                repeat(2) { n ->
                    withTimeout(12000){while(!p.auxiliaryIsPlaying(effect.id)) delay(50)}
                    p.stopAuxForTest(effect.id)
                    assertFalse(p.auxiliaryIsPlaying(effect.id))
                    withTimeout(10000){while(!p.auxiliaryIsPlaying(effect.id)) delay(50)}
                    if(n==0) { p.scrubTo(3200);p.endScrub();p.play() }
                }
                assertNull(p.playbackProblem.value)
                Report.note("Upper video: recovered twice after injected stops, including after scrub")
            } finally { p.release();scope.cancel() }
        }
    }

    @Test fun manySequentialEffectsReleaseInactivePlayersAndTimelineKeepsMoving() = runBlocking {
        val main = clipFrom(Fixtures.info("speech_test.mp4"), Track.MAIN)
        val effect = clipFrom(Fixtures.info("portrait_test.mp4"), Track.OVERLAY)
        withContext(Dispatchers.Main) {
            val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)
            val p = PlaybackController(Fixtures.target, scope)
            try {
                val effects = (0 until 55).map { i -> effect.copy(id="fx$i", timelineStartMs=i*400L, sourceEndMs=400) }
                p.setTimeline(Timeline(listOf(main) + effects))
                assertEquals("only the effect at the playhead owns a player", 1, p.activeAuxPlayerCount)
                delay(1000)
                p.seekTo(3700)
                p.play()
                withTimeout(12000) { while (p.positionMs.value < 6500) delay(50) }
                p.pause()
                assertEquals(1, p.activeAuxPlayerCount)
                assertEquals(0, p.errors)
                val at = p.positionMs.value
                delay(700)
                assertTrue("pause holds timeline", kotlin.math.abs(p.positionMs.value-at)<150)
                p.seekTo(4800)
                p.play()
                withTimeout(10000) { while (p.positionMs.value < 7000) delay(50) }
                p.pause()
                p.setTimeline(Timeline(listOf(main)))
                assertEquals("removed effects release resources", 0, p.activeAuxPlayerCount)
                Report.note("Video FX: 55 sequential effects; playback crossed 3.7s and 4.8s, pause/reseek passed, inactive players released")
            } finally { p.release(); scope.cancel() }
        }
    }

    @Test fun overlayWaitsForMainAndStoppedPreviewRecovers() = runBlocking {
        val main = clipFrom(Fixtures.info("speech_test.mp4"), Track.MAIN)
        val effect = clipFrom(Fixtures.info("portrait_test.mp4"), Track.OVERLAY)
        withContext(Dispatchers.Main) {
            val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)
            val p = PlaybackController(Fixtures.target, scope)
            try {
                p.setTimeline(Timeline(listOf(main, effect)))
                p.seekTo(1000)
                p.play()
                withTimeout(10000) { while (p.positionMs.value < 2000) delay(50) }
                val at = p.positionMs.value
                // Inject a stopped renderer with play intent still set, as a deterministic stall.
                p.main.stop()
                assertEquals(Player.STATE_IDLE, p.main.playbackState)
                delay(250)
                assertFalse("overlay must not run while main is stopped", p.auxiliaryIsPlaying(effect.id))
                withTimeout(14000) { while (p.positionMs.value < at+1000) delay(50) }
                assertEquals(1, p.stallRecoveries)
                assertNull(p.playbackProblem.value)
                p.pause()
                delay(200)
                assertFalse(p.auxiliaryIsPlaying(effect.id))
                Report.note("Video FX: main stall held overlay; preview recovered automatically at the same position")
            } finally { p.release(); scope.cancel() }
        }
    }
}
