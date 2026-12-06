package com.videoeditor.app.ui

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.videoeditor.app.captions.CaptionRenderer
import com.videoeditor.core.Clip
import com.videoeditor.core.TextDesign
import com.videoeditor.core.TextMotion
import kotlinx.coroutines.delay

private fun label(value: String) = value.lowercase().split('_').joinToString(" ") { it.replaceFirstChar(Char::uppercase) }

@Composable
fun DynamicTextSheet(ctl: EditorController, clip: Clip) {
    val design = TextDesign.parse(clip.style) ?: TextDesign()
    var section by remember { mutableStateOf("Styles") }
    var category by remember { mutableStateOf("All") }
    var all by remember { mutableStateOf(false) }
    var animate by remember { mutableStateOf(false) }
    var elapsed by remember { mutableStateOf(1500L) }
    var editing by remember { mutableStateOf(false) }
    var draft by remember(clip.id) { mutableStateOf(clip.text) }
    fun update(d: TextDesign) { ctl.designText(clip.id,d.encode(),all); animate=false;elapsed=1500L }
    LaunchedEffect(animate,clip.style) {
        if(animate) {
            val start=android.os.SystemClock.uptimeMillis()
            do { elapsed=android.os.SystemClock.uptimeMillis()-start;delay(16) } while(elapsed<3000)
            animate=false;elapsed=1500
        }
    }
    Dialog(onDismissRequest={ctl.textStyleSheet=false;ctl.endGesture()},properties=DialogProperties(usePlatformDefaultWidth=false)) {
        Surface(Modifier.fillMaxWidth().fillMaxHeight(.92f).testTag("textStyleSheet"),color=Bg,shape=RoundedCornerShape(24.dp)) {
            Column(Modifier.padding(16.dp)) {
                Row(verticalAlignment=Alignment.CenterVertically) {
                    Checkbox(all,{all=it},modifier=Modifier.testTag("textApplyTrack"))
                    Text("Apply to text track",Modifier.weight(1f),fontSize=13.sp)
                    TextButton(onClick={ctl.textStyleSheet=false;ctl.endGesture()},modifier=Modifier.testTag("textStyleDone")) { Text("Done") }
                }
                val bitmap=remember(clip.text,clip.style,clip.scale) { CaptionRenderer.render(clip.text,clip.style,clip.scale,720,720) }
                val pose=TextMotion.at(clip.style,elapsed,3000)
                Box(Modifier.fillMaxWidth().height(125.dp).background(Color(0xFF272B32),RoundedCornerShape(12.dp)),contentAlignment=Alignment.Center) {
                    Image(bitmap.asImageBitmap(),"Text design preview",Modifier.fillMaxWidth(.85f).height(110.dp).graphicsLayer {
                        alpha=pose.alpha;scaleX=pose.scale;scaleY=pose.scale;rotationZ=pose.rotation
                        translationX=pose.x*size.width;translationY=pose.y*size.height
                    })
                }
                Row {
                    TextButton(onClick={draft=clip.text;editing=true},modifier=Modifier.testTag("designEditText")) { Text("Edit text / বাংলা") }
                    TextButton(onClick={animate=true},modifier=Modifier.testTag("previewTextMotion")) { Text("Preview animation") }
                }
                Row(Modifier.horizontalScroll(rememberScrollState()),horizontalArrangement=Arrangement.spacedBy(8.dp)) {
                    listOf("Styles","Colour","Texture","In","Out","Size").forEach { tab ->
                        FilterChip(section==tab,{section=tab},label={Text(tab)},modifier=Modifier.testTag("textTab_$tab"))
                    }
                }
                Column(Modifier.weight(1f).verticalScroll(rememberScrollState())) {
                    when(section) {
                        "Styles" -> {
                            Row(Modifier.horizontalScroll(rememberScrollState()),horizontalArrangement=Arrangement.spacedBy(8.dp)) {
                                listOf("All","Simple","Bold","Colourful","বাংলা").forEach { cat -> FilterChip(category==cat,{category=cat},label={Text(cat)}) }
                            }
                            val presets=TextDesign.presets.filter { when(category) {
                                "Simple" -> it in listOf("LIGHT","MODERN","SERIF","MONO","SIGNATURE")
                                "Bold" -> it in listOf("BOLD","POSTER","BUBBLE","OUTLINE","BOX","NEWS","SHADOW")
                                "Colourful" -> it in listOf("NEON","GOLD","SUNSET","OCEAN","PILL")
                                "বাংলা" -> it in listOf("BENGALI","BOLD","BOX","NEWS","GOLD","OUTLINE")
                                else -> true
                            } }
                            presets.chunked(2).forEach { pair ->
                                Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.spacedBy(10.dp)) {
                                    pair.forEach { preset ->
                                        val sample=if(category=="বাংলা" || preset=="BENGALI") "বাংলা লেখা" else label(preset)
                                        val look=design.copy(preset=preset,texture=if(preset in listOf("GOLD","SUNSET","OCEAN")) preset else design.texture)
                                        val img=remember(sample,look) { CaptionRenderer.render(sample,look.encode(),.12f,360,180) }
                                        Surface(Modifier.weight(1f).padding(vertical=5.dp).height(82.dp).testTag("textPreset_$preset").clickable{update(look)},
                                            color=if(design.preset==preset) Color(0xFF47435B) else Panel,shape=RoundedCornerShape(14.dp)) {
                                            Column(horizontalAlignment=Alignment.CenterHorizontally,verticalArrangement=Arrangement.Center) {
                                                Image(img.asImageBitmap(),label(preset),Modifier.fillMaxWidth().height(50.dp))
                                                Text(if(preset=="BENGALI") "Bengali" else label(preset),fontSize=11.sp)
                                            }
                                        }
                                    }
                                    if(pair.size==1) Spacer(Modifier.weight(1f))
                                }
                            }
                            Text("All styles support Bengali. Long text wraps; use separate text clips for long paragraphs.",fontSize=12.sp,color=Color.Gray)
                        }
                        "Colour" -> {
                            Text("Text colour (choose Solid texture for a flat colour)")
                            val colors=listOf(-1,0xFFFFFF00.toInt(),0xFFFF667D.toInt(),0xFF66D9FF.toInt(),0xFF91ED9D.toInt(),0xFFD8A0FF.toInt(),0xFFFFB85C.toInt(),0xFF101010.toInt())
                            colors.chunked(4).forEach { row -> Row {
                                row.forEachIndexed { i,c -> Button(onClick={update(design.copy(color=c))},modifier=Modifier.weight(1f).padding(3.dp).testTag("textColour_$c"),colors=ButtonDefaults.buttonColors(containerColor=Color(c))) {
                                    Text(if(c==design.color) "✓" else "Aa",color=if(c==0xFF101010.toInt()) Color.White else Color.Black)
                                } }
                            } }
                        }
                        "Texture" -> TextDesign.textures.forEach { texture -> FilterChip(design.texture==texture,{update(design.copy(texture=texture))},label={Text(label(texture))},modifier=Modifier.testTag("textTexture_$texture")) }
                        "In","Out" -> {
                            Text(if(section=="In") "Entrance transition" else "Exit transition")
                            TextDesign.motions.chunked(2).forEach { pair -> Row(horizontalArrangement=Arrangement.spacedBy(8.dp)) {
                                pair.forEach { motion -> FilterChip((if(section=="In") design.entrance else design.exit)==motion,
                                    {update(if(section=="In") design.copy(entrance=motion) else design.copy(exit=motion))},label={Text(label(motion))},modifier=Modifier.testTag("textMotion_${section}_$motion")) }
                            } }
                            Text("Transition duration: ${design.durationMs} ms")
                            Row(Modifier.horizontalScroll(rememberScrollState())) { listOf(250,500,1000,1500,2000).forEach { duration ->
                                FilterChip(design.durationMs==duration,{update(design.copy(durationMs=duration))},label={Text("${duration}ms")})
                            } }
                            Text("For short clips, each transition is limited to half the clip length.",fontSize=12.sp,color=Color.Gray)
                        }
                        "Size" -> {
                            Text("Size")
                            Slider(clip.scale.coerceIn(.025f,.14f),{ctl.restyleText(clip.id,size=it,live=true)},onValueChangeFinished={ctl.endGesture()},valueRange=.025f.. .14f,modifier=Modifier.testTag("textSize"))
                            Text("Vertical position")
                            Slider(clip.posY.coerceIn(.08f,.92f),{ctl.restyleText(clip.id,posY=it,live=true)},onValueChangeFinished={ctl.endGesture()},valueRange=.08f.. .92f)
                            Text("Drag text in the video preview to position it. Apply to text track affects style, colour, texture and animation.",fontSize=12.sp,color=Color.Gray)
                        }
                    }
                }
            }
        }
        if(editing) AlertDialog(onDismissRequest={editing=false},title={Text("Text / বাংলা লেখা")},text={
            OutlinedTextField(draft,{if(it.length<=2000) draft=it},minLines=3,maxLines=6,modifier=Modifier.testTag("designTextInput"),supportingText={Text("Use your Bengali keyboard. ${draft.length}/2000")})
        },confirmButton={TextButton(onClick={ctl.setText(clip.id,draft);editing=false},enabled=draft.isNotBlank(),modifier=Modifier.testTag("designTextSave")){Text("Save")}},dismissButton={TextButton(onClick={editing=false}){Text("Cancel")}})
    }
}
