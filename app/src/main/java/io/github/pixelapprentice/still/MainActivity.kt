package io.github.pixelapprentice.still

import android.content.ComponentName
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.SystemBarStyle
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.media3.common.util.UnstableApi
import androidx.media3.session.*
import com.google.common.util.concurrent.ListenableFuture
import kotlin.math.ceil

private val Night=Color(0xFF080D10)
private val Panel=Color(0xFF111B20)
private val Sage=Color(0xFFA9C1B5)
private val Ink=Color(0xFFD6DED9)
private val Muted=Color(0xFF9AA9AD)
private val Line=Color(0xFF2B3A3E)

@UnstableApi
class MainActivity: ComponentActivity() {
    private var controller by mutableStateOf<MediaController?>(null)
    private var connectionError by mutableStateOf(false)
    private var future: ListenableFuture<MediaController>?=null
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge(SystemBarStyle.dark(android.graphics.Color.rgb(8,13,16)),SystemBarStyle.dark(android.graphics.Color.rgb(8,13,16)))
        setContent {
            MaterialTheme(colorScheme=darkColorScheme(primary=Sage,onPrimary=Night,secondary=Sage,secondaryContainer=Color(0xFF253D34),onSecondaryContainer=Ink,background=Night,onBackground=Ink,surface=Panel,surfaceVariant=Panel,onSurface=Ink,onSurfaceVariant=Muted,outline=Line,outlineVariant=Line)) {
                Surface(Modifier.fillMaxSize(),color=Night) { StillApp(controller,connectionError) { connect() } }
            }
        }
    }
    override fun onStart() { super.onStart(); connect() }
    private fun connect() {
        if(future!=null) return
        connectionError=false
        val f=MediaController.Builder(this,SessionToken(this,ComponentName(this,PlaybackService::class.java))).buildAsync()
        future=f
        f.addListener({ if(future===f) { try {controller=f.get()} catch(e:Exception) {connectionError=true; future=null} } },androidx.core.content.ContextCompat.getMainExecutor(this))
    }
    override fun onStop() {
        if(PlaybackService.state.value.preview) controller?.sendCustomCommand(SessionCommand("finish",Bundle.EMPTY),Bundle.EMPTY)
        controller=null; future?.let{MediaController.releaseFuture(it)}; future=null
        super.onStop()
    }
}

@UnstableApi
@Composable
private fun StillApp(controller: MediaController?, connectionError: Boolean, reconnect: ()->Unit) {
    val context=androidx.compose.ui.platform.LocalContext.current
    val library=remember{Library(context)}
    var favorite by remember {mutableStateOf(library.read())}
    var page by rememberSaveable {mutableStateOf("night")}
    val playback by PlaybackService.state.collectAsStateWithLifecycle()
    fun command(name: String, args: Bundle=Bundle.EMPTY) { controller?.sendCustomCommand(SessionCommand(name,Bundle.EMPTY),args) }
    fun save(f: Favorite) {favorite=f; library.save(f)}
    fun back() { if(playback.preview) command("finish"); page=if(page=="library" || page=="about") "settings" else "night" }
    BackHandler(page!="night") {back()}
    when(page) {
        "night" -> NightScreen(favorite,playback,controller!=null,connectionError,reconnect,
            onStart={command("begin")},onPause={controller?.pause()},onResume={controller?.play()},onStop={command("finish")},onExtend={command("extend")},onExclude={command("exclude")},
            onSettings={favorite=library.read(); if(playback.phase!="idle") controller?.pause(); page="settings"})
        "settings" -> SettingsScreen(favorite,playback,controller!=null,::save,::back,
            onPreview={voice -> if(playback.preview && playback.favorite?.voice==voice && playback.phase!="idle") command("finish") else command("preview",Bundle().apply{putString("voice",voice)})},
            onLibrary={page="library"},onAbout={page="about"})
        "library" -> LibraryScreen(library.prompts,favorite,::save,::back)
        "about" -> AboutScreen(::back)
    }
}

@Composable
private fun NightScreen(f: Favorite,p: PlaybackView,ready:Boolean,error:Boolean,reconnect:()->Unit,onStart:()->Unit,onPause:()->Unit,onResume:()->Unit,onStop:()->Unit,onExtend:()->Unit,onExclude:()->Unit,onSettings:()->Unit) {
    val active=p.phase in listOf("playing","paused") && !p.preview
    val largeText=androidx.compose.ui.platform.LocalDensity.current.fontScale>1.3f
    val windowHeight=with(androidx.compose.ui.platform.LocalDensity.current) { androidx.compose.ui.platform.LocalWindowInfo.current.containerSize.height.toDp() }
    val compact=windowHeight<740.dp || largeText
    Column(Modifier.fillMaxSize().safeDrawingPadding().verticalScroll(rememberScrollState()).padding(horizontal=28.dp),horizontalAlignment=Alignment.CenterHorizontally) {
        Row(Modifier.fillMaxWidth().padding(top=18.dp),verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(12.dp)) {
            Text("still",fontFamily=FontFamily.Serif,fontSize=if(largeText) 20.sp else 30.sp,color=Ink,modifier=Modifier.weight(1f))
            TextButton(onClick=onSettings) {Text("Your session",color=Sage)}
        }
        Spacer(Modifier.height(if(compact) 20.dp else 44.dp))
        if(!largeText) { Moon(); Spacer(Modifier.height(if(compact) 18.dp else 30.dp)) }
        Text(if(active) if(p.phase=="paused") "A little pause." else "Nothing to\nfollow." else "Let the day\nfall away.",fontFamily=FontFamily.Serif,fontSize=(if(largeText) 28 else if(compact) 36 else 42).sp,lineHeight=(if(largeText) 33 else if(compact) 42 else 48).sp,textAlign=TextAlign.Center,color=Ink)
        Spacer(Modifier.height(18.dp))
        if(!largeText) Text(if(active) "Let each image come and go.\nIt’s fine to miss a few." else "A few quiet images.\nSpace for your mind to wander.",fontSize=16.sp,lineHeight=25.sp,color=Muted,textAlign=TextAlign.Center)
        Spacer(Modifier.height(if(compact) 22.dp else 38.dp))
        if(active) {
            Text("${modeName(p.favorite?.mode?:f.mode)}  ·  ${ceil(p.remainingMs/60000.0).toInt()} min left",color=Sage,fontSize=14.sp)
            Spacer(Modifier.height(16.dp))
        } else {
            Surface(color=Panel,shape=RoundedCornerShape(20.dp),modifier=Modifier.fillMaxWidth()) {
                Column(Modifier.padding(20.dp),horizontalAlignment=Alignment.CenterHorizontally) {
                    Text(modeName(f.mode),fontSize=18.sp,color=Ink)
                    Spacer(Modifier.height(6.dp))
                    Text("${f.minutes} min  ·  ${voiceName(f.voice)}  ·  ${f.gap}s of space",fontSize=14.sp,color=Muted,textAlign=TextAlign.Center)
                }
            }
            Spacer(Modifier.height(20.dp))
        }
        Button(onClick=if(active) if(p.phase=="paused") onResume else onPause else onStart,enabled=ready && p.phase!="loading",modifier=Modifier.fillMaxWidth().heightIn(min=76.dp),shape=RoundedCornerShape(24.dp),colors=ButtonDefaults.buttonColors(containerColor=Color(0xFF304B40),contentColor=Color(0xFFD9E7DF))) {
            Text(if(p.phase=="loading") "Preparing your voice…" else if(active) if(p.phase=="paused") "Resume drifting" else "Pause" else "Begin drifting",fontSize=20.sp,fontWeight=FontWeight.Medium,modifier=Modifier.padding(vertical=8.dp))
        }
        if(active) {
            Row(Modifier.fillMaxWidth().padding(top=8.dp),horizontalArrangement=Arrangement.SpaceEvenly) {
                TextButton(onClick=onStop,modifier=Modifier.heightIn(min=56.dp)) {Text("Stop",color=Muted)}
                TextButton(onClick=onExtend,enabled=p.extraMinutes>0,modifier=Modifier.heightIn(min=56.dp)) {Text(if(p.extraMinutes>0) "+${p.extraMinutes} minutes" else "Time limit reached")}
            }
            TextButton(onClick=onStart,modifier=Modifier.heightIn(min=48.dp)) {Text("Start fresh",color=Muted)}
            p.prompt?.takeIf{it.kind in listOf("objects","scenes")}?.let {
                TextButton(onClick=onExclude,modifier=Modifier.heightIn(min=48.dp).semantics{contentDescription="Exclude image: ${it.text}"}) {Text("Leave this image out",fontSize=13.sp,color=Muted)}
            }
        } else {
            Spacer(Modifier.height(18.dp))
            Text("No need to keep track.",fontSize=13.sp,color=Muted,textAlign=TextAlign.Center)
        }
        if(error) { Text("Audio connection unavailable.",color=Ink); TextButton(onClick=reconnect){Text("Reconnect")} }
        p.message?.let{Text(it,color=Muted,fontSize=14.sp,textAlign=TextAlign.Center,modifier=Modifier.padding(top=16.dp).semantics{liveRegion=LiveRegionMode.Polite})}
        Spacer(Modifier.height(28.dp))
    }
}

@Composable private fun Moon() {
    Canvas(Modifier.size(78.dp).clearAndSetSemantics{}) {
        drawCircle(Line,style=Stroke(1.dp.toPx()))
        drawArc(Sage,100f,220f,false,topLeft=Offset(size.width*.24f,size.height*.2f),size=androidx.compose.ui.geometry.Size(size.width*.5f,size.height*.5f),style=Stroke(1.5.dp.toPx()))
        drawLine(Sage,Offset(size.width*.25f,size.height*.76f),Offset(size.width*.75f,size.height*.76f),1.dp.toPx())
    }
}
@Composable private fun PageHeader(title:String,back:()->Unit) {
    TextButton(onClick=back,contentPadding=PaddingValues(0.dp),modifier=Modifier.heightIn(min=48.dp)) {Text("‹  Back",color=Sage)}
    Text(title,fontFamily=FontFamily.Serif,fontSize=34.sp,lineHeight=40.sp,color=Ink)
    Spacer(Modifier.height(12.dp))
}
@Composable private fun Label(text:String) { Text(text,color=Sage,fontSize=13.sp,fontWeight=FontWeight.Medium,letterSpacing=1.sp,modifier=Modifier.padding(top=26.dp,bottom=12.dp)) }
@Composable private fun Choice(title:String,detail:String,selected:Boolean,onClick:()->Unit) {
    Surface(onClick=onClick,color=if(selected) Color(0xFF1B2C2C) else Panel,shape=RoundedCornerShape(18.dp),border=BorderStroke(1.dp,if(selected) Sage.copy(alpha=.6f) else Line),modifier=Modifier.fillMaxWidth().padding(bottom=8.dp).semantics {this.selected=selected; role=Role.RadioButton}) {
        Row(Modifier.padding(16.dp),verticalAlignment=Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {Text(title,color=Ink,fontSize=17.sp); Text(detail,color=Muted,fontSize=14.sp,lineHeight=20.sp,modifier=Modifier.padding(top=4.dp))}
            if(selected) Text("✓",color=Sage,modifier=Modifier.padding(start=12.dp).clearAndSetSemantics{})
        }
    }
}
@OptIn(ExperimentalLayoutApi::class)
@Composable private fun NumberChoices(values:List<Int>,current:Int,suffix:String,onChange:(Int)->Unit) {
    FlowRow(horizontalArrangement=Arrangement.spacedBy(8.dp),verticalArrangement=Arrangement.spacedBy(4.dp)) {
        values.forEach {value -> FilterChip(selected=current==value,onClick={onChange(value)},label={Text("$value $suffix")},modifier=Modifier.heightIn(min=48.dp))}
    }
}
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun SettingsScreen(f:Favorite,p:PlaybackView,ready:Boolean,save:(Favorite)->Unit,back:()->Unit,onPreview:(String)->Unit,onLibrary:()->Unit,onAbout:()->Unit) {
    Column(Modifier.fillMaxSize().safeDrawingPadding().verticalScroll(rememberScrollState()).padding(horizontal=24.dp)) {
        PageHeader("Your session",back)
        Text("Set it once. Come back to it tonight.\nChanges save automatically for your next session.",color=Muted,fontSize=15.sp,lineHeight=23.sp)
        Label("THE IMAGES")
        Choice("Objects","Simple, unrelated things.",f.mode=="objects"){save(f.copy(mode="objects"))}
        Choice("Tiny scenes","Brief sensory images, without a story.",f.mode=="scenes"){save(f.copy(mode="scenes"))}
        Choice("Settle then shuffle","A short welcome, then images with space.",f.mode=="settle"){save(f.copy(mode="settle"))}
        if(f.mode=="settle") {
            Text("After settling",color=Muted,modifier=Modifier.padding(vertical=8.dp))
            Choice("Objects","Individual things",f.afterIntro=="objects"){save(f.copy(afterIntro="objects"))}
            Choice("Tiny scenes","Small sensory moments",f.afterIntro=="scenes"){save(f.copy(afterIntro="scenes"))}
        }
        if(f.mode!="objects") Text("An experimental variation, not a validated sleep protocol.",fontSize=13.sp,color=Muted,lineHeight=19.sp)
        Label("THE VOICE")
        listOf("af_heart" to "Mira · American English","bf_emma" to "Willow · British English","kristin" to "Kristin · American English","cori" to "Cori · British English").forEach {(voice,label) ->
            Choice(label,"Bundled audio · available offline",f.voice==voice){save(f.copy(voice=voice))}
            TextButton(onClick={onPreview(voice)},enabled=ready,modifier=Modifier.heightIn(min=48.dp)) {
                Text(if(p.preview && p.favorite?.voice==voice && p.phase!="idle") "Stop preview" else "Preview ${voiceName(voice)}")
            }
        }
        p.message?.let { Text(it,color=Muted,fontSize=14.sp) }
        Label("SPEECH SPEED")
        FlowRow(horizontalArrangement=Arrangement.spacedBy(8.dp)) {
            listOf(.85f to "Slower", 1f to "Normal", 1.1f to "Brisk").forEach { (speed, name) ->
                FilterChip(selected=f.speed==speed,onClick={save(f.copy(speed=speed))},label={Text(name)},modifier=Modifier.heightIn(min=48.dp))
            }
        }
        Text("Silence after each image stays the same at every speed.",fontSize=14.sp,color=Muted,lineHeight=21.sp)
        Label("SPACE AFTER EACH IMAGE")
        NumberChoices(listOf(4,6,8,10,12,16),f.gap,"sec"){save(f.copy(gap=it))}
        Text("Silence begins after the voice finishes.",color=Muted,fontSize=13.sp)
        Label("TIME TO WANDER")
        NumberChoices(listOf(10,20,30,45,60),f.minutes,"min"){save(f.copy(minutes=it))}
        Row(Modifier.fillMaxWidth().padding(vertical=10.dp),verticalAlignment=Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {Text("Fade into quiet",fontSize=17.sp); Text("Gently fade the final minute.\nNo closing announcement.",color=Muted,fontSize=14.sp)}
            Switch(checked=f.fade,onCheckedChange={save(f.copy(fade=it))},modifier=Modifier.semantics{contentDescription="Fade into quiet"})
        }
        Label("THE MIX")
        Text("Voice · ${(f.voiceLevel*100).toInt()}%",color=Ink)
        Slider(value=f.voiceLevel,onValueChange={save(f.copy(voiceLevel=it))},valueRange=.1f..1f,steps=8,modifier=Modifier.semantics{contentDescription="Voice level"})
        Text(if(f.airLevel==0f) "Soft air · off" else "Soft air · ${(f.airLevel*100).toInt()}%",color=Ink)
        Slider(value=f.airLevel,onValueChange={save(f.copy(airLevel=it))},steps=9,modifier=Modifier.semantics{contentDescription="Soft air ambience level"})
        Text("A quiet, continuous wash of air. Use your phone’s volume buttons for overall loudness.",color=Muted,fontSize=14.sp,lineHeight=21.sp)
        Label("MAKE IT YOURS")
        OutlinedButton(onClick=onLibrary,modifier=Modifier.fillMaxWidth().heightIn(min=56.dp)) {Text("Image library · ${f.excluded.size} excluded")}
        TextButton(onClick=onAbout,modifier=Modifier.fillMaxWidth().heightIn(min=56.dp)) {Text("About Still & audio credits",color=Muted)}
        Button(onClick=back,modifier=Modifier.fillMaxWidth().heightIn(min=60.dp)) {Text("Ready for tonight",fontSize=17.sp)}
        Spacer(Modifier.height(28.dp))
    }
}

@Composable private fun LibraryScreen(prompts:List<Prompt>,f:Favorite,save:(Favorite)->Unit,back:()->Unit) {
    var query by rememberSaveable {mutableStateOf("")}
    var excludedOnly by rememberSaveable {mutableStateOf(false)}
    val shown=prompts.filter{it.kind in listOf("objects","scenes") && it.text.contains(query,true) && (!excludedOnly || it.id in f.excluded)}
    LazyColumn(Modifier.fillMaxSize().safeDrawingPadding().padding(horizontal=24.dp)) {
        item {
        PageHeader("Leave an image out",back)
        Text("Turn off anything you’d rather not imagine. Changes apply to new sessions.",color=Muted,fontSize=14.sp,lineHeight=21.sp)
        OutlinedTextField(value=query,onValueChange={query=it},label={Text("Find an image")},singleLine=true,modifier=Modifier.fillMaxWidth().padding(top=16.dp))
        FilterChip(selected=excludedOnly,onClick={excludedOnly=!excludedOnly},label={Text("Excluded only · ${f.excluded.size}")},modifier=Modifier.heightIn(min=48.dp))
        }
            if(shown.isEmpty()) item { Text("No matching images.",color=Muted,modifier=Modifier.padding(vertical=20.dp)) }
            items(shown,key={it.id}) { prompt ->
                Row(Modifier.fillMaxWidth().heightIn(min=64.dp).clickable(role=Role.Checkbox,onClickLabel=if(prompt.id in f.excluded) "Include image" else "Exclude image") {save(f.copy(excluded=if(prompt.id in f.excluded) f.excluded-prompt.id else f.excluded+prompt.id))}.semantics {stateDescription=if(prompt.id in f.excluded) "Excluded" else "Included"},verticalAlignment=Alignment.CenterVertically) {
                    Column(Modifier.weight(1f).padding(vertical=12.dp)) {Text(prompt.text,color=Ink,fontSize=16.sp); Text(modeName(prompt.kind),color=Muted,fontSize=12.sp)}
                    Checkbox(checked=prompt.id !in f.excluded,onCheckedChange=null)
                }
                HorizontalDivider(color=Line)
            }
    }
}

@Composable private fun AboutScreen(back:()->Unit) {
    Column(Modifier.fillMaxSize().safeDrawingPadding().verticalScroll(rememberScrollState()).padding(horizontal=24.dp)) {
        PageHeader("A quieter companion",back)
        Text("Still offers unrelated images with room between them. There’s no task to complete. Missing a prompt, losing track, or imagining nothing is completely fine.",color=Ink,fontSize=17.sp,lineHeight=27.sp)
        Label("MADE FOR THE NIGHT")
        Text("A personal sleep companion, not an insomnia treatment or a sleep tracker. Tiny scenes and settling are experimental variations. There are no promises about falling asleep.",color=Muted,lineHeight=24.sp)
        Label("PREDICTABLE QUIET")
        Text("Pausing freezes the session timer. Calls, other audio, and headphone disconnection pause playback; resume yourself when ready. Dismissing Still from recent apps ends the session. Restarting the phone or app process never restarts audio. More time adds ten minutes, up to two hours total.",color=Muted,lineHeight=24.sp)
        Label("AUDIO & PRIVACY")
        Text("All four voices are included and work offline. Mira uses Kokoro af_heart; Willow uses bf_emma. Kristin and Cori use the same Piper models as Elsewhere, with recordings generated locally. Original prompts were synthesized locally using Kokoro v1.0, published by hexgrad under Apache 2.0, through kokoro-onnx (MIT). The model publisher credits Koniwa (CC BY 3.0) and SIWIS (CC BY 4.0) as training sources. Soft air was created mathematically for Still; no environmental recording was copied. Full provenance and licenses ship with the project.\n\nNo account, internet permission, analytics, microphone, or sleep data. Your favorite and exclusions stay on this device.",color=Muted,lineHeight=24.sp)
        Spacer(Modifier.height(32.dp))
    }
}
