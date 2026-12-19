package com.videoeditor.app

import android.graphics.Bitmap
import android.net.Uri
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createComposeRule
import com.videoeditor.app.ui.AppTheme
import com.videoeditor.app.ui.EditorController
import com.videoeditor.app.ui.EditorScreen
import com.videoeditor.core.*
import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import java.io.File
import kotlin.math.abs

class KeyframeJoystick60Test {
    @get:Rule val rule=createComposeRule()

    @Test fun keyframeMarkersMoveMainAndImagePrecisely() {
        val app=Fixtures.target.applicationContext as App
        val id=runBlocking { app.projects.create(listOf(Fixtures.info("speech_test.mp4"))) }
        rule.setContent { AppTheme { EditorScreen(app,id,{}) } }
        rule.waitUntil(30000){EditorController.current?.projectId==id && EditorController.current?.loaded==true}
        val ctl=EditorController.current!!
        val main=ctl.timeline.main.single()
        fun addKey(at:Long) {
            rule.runOnIdle { ctl.player.seekTo(at);ctl.toggleKeyframe() }
            rule.waitUntil(10000){ctl.timeline.selected?.let{ClipTools.near(it,at)}!=null}
        }
        fun choose(c:Clip,ms:Long) {
            val tag="keyframeMarker_${c.id}_$ms"
            rule.waitUntil(10000){rule.onAllNodesWithTag(tag).fetchSemanticsNodes().isNotEmpty()}
            rule.onNodeWithTag(tag).assertIsDisplayed().performTouchInput { click(center) }
            rule.waitUntil(15000){rule.onAllNodesWithTag("keyframeJoystickPad").fetchSemanticsNodes().isNotEmpty()}
            rule.onNodeWithTag("keyframeJoystickPad").assertIsDisplayed()
            rule.runOnIdle {
                assertEquals(c.id,ctl.activeKeyframe?.clipId)
                assertEquals(ms,ctl.activeKeyframe?.sourceMs)
                assertTrue(abs(ctl.player.positionMs.value-(c.timelineStartMs+ms-c.sourceStartMs))<=40L)
            }
        }
        fun point(c:Clip,ms:Long)=Visual.parse(ctl.timeline.byId(c.id)!!.style).points.single{it.ms==ms}
        fun move(x:Float,y:Float) {
            rule.onNodeWithTag("keyframeJoystickPad").performTouchInput {
                swipe(center,center+Offset(width*x,height*y),durationMillis=400)
            }
            rule.waitForIdle()
        }
        rule.runOnIdle { if(!main.selected)ctl.select(main.id) }
        addKey(2200);addKey(8200)
        val original=point(main,2200)
        val other=point(main,8200)
        choose(main,2200)
        Shots.take("joystick60_main")
        move(.28f,0f);assertTrue(point(main,2200).x>original.x+.04f)
        val right=point(main,2200)
        move(-.28f,0f);assertTrue(point(main,2200).x<right.x-.04f)
        val left=point(main,2200)
        move(0f,-.28f);assertTrue(point(main,2200).y<left.y-.04f)
        val up=point(main,2200)
        move(0f,.28f);assertTrue(point(main,2200).y>up.y+.04f)
        assertEquals(other,point(main,8200));assertEquals(original.scale,point(main,2200).scale,0f)
        val afterMove=point(main,2200)
        assertEquals(original.angle,afterMove.angle,0f)
        rule.runOnIdle {ctl.undo()}
        assertEquals(up,point(main,2200))
        rule.runOnIdle {ctl.redo()}
        assertEquals(afterMove,point(main,2200))
        assertEquals(other,point(main,8200)); assertEquals(main.durationMs,ctl.timeline.durationMs)

        // Test a real saved still image overlay as well as the main video.
        val img=File(app.filesDir,"joystick-test-still.png")
        val bmp=Bitmap.createBitmap(64,64,Bitmap.Config.ARGB_8888)
        bmp.eraseColor(android.graphics.Color.GREEN)
        img.outputStream().use{bmp.compress(Bitmap.CompressFormat.PNG,100,it)};bmp.recycle()
        rule.runOnIdle {ctl.player.seekTo(4000);ctl.addOverlay(Uri.fromFile(img))}
        rule.waitUntil(20000){ctl.busy==null && ctl.timeline.selected?.kind==MediaKind.IMAGE}
        val still=ctl.timeline.selected!!
        val first=still.sourceStartMs+300
        val last=still.sourceEndMs-300
        addKey(still.timelineStartMs+300)
        addKey(still.timelineStartMs+still.durationMs-300)
        val imageOther=point(still,last)
        val imageBefore=point(still,first)
        // Seek the key first so its very short clip is centered and its marker can be selected.
        rule.runOnIdle {ctl.player.seekTo(still.timelineStartMs+300)}
        choose(still,first)
        rule.onNodeWithTag("nextKey").performClick()
        rule.waitUntil(10000){ctl.activeKeyframe?.sourceMs==last}
        rule.onNodeWithTag("prevKey").performClick()
        rule.waitUntil(10000){ctl.activeKeyframe?.sourceMs==first}
        choose(still,last)
        choose(still,first)
        move(.24f,-.24f)
        val imageAfter=point(still,first)
        assertTrue(imageAfter.x>imageBefore.x+.02f);assertTrue(imageAfter.y<imageBefore.y-.02f)
        assertEquals(imageOther,point(still,last))
        assertEquals(Track.OVERLAY,ctl.timeline.byId(still.id)!!.track)
        Shots.take("joystick60_image")
        rule.onNodeWithTag("keyframeDone").performClick()
        rule.onNodeWithTag("keyframeJoystickPad").assertDoesNotExist()
        rule.onNodeWithTag("addVideo").assertIsDisplayed()
        img.delete()
        still.libraryItemId?.let { runBlocking { app.library.remove(it) } }
        Report.note("V0.60 joystick: real main video and still image markers, exact key selection, four directions, angle/scale and other keys preserved, undo/redo, exit restores Add buttons")
    }
}
