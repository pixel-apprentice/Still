package io.github.pixelapprentice.still

import android.content.ComponentName
import android.content.Context
import android.media.AudioFocusRequest
import android.media.AudioManager
import android.os.Bundle
import androidx.media3.common.Player
import androidx.media3.common.MediaItem
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.DataSource
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.source.ProgressiveMediaSource
import androidx.media3.session.*
import androidx.test.platform.app.InstrumentationRegistry
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.google.common.util.concurrent.ListenableFuture
import org.junit.*
import org.junit.Assert.*
import org.junit.runner.RunWith
import java.util.concurrent.TimeUnit

@UnstableApi
@RunWith(AndroidJUnit4::class)
class PlaybackInstrumentedTest {
    private val instrumentation=InstrumentationRegistry.getInstrumentation()
    private val context=instrumentation.targetContext
    private lateinit var controller: MediaController
    private fun main(action:()->Unit)=instrumentation.runOnMainSync(action)
    private fun waitFor(timeout:Long=15000,condition:()->Boolean) {
        val end=android.os.SystemClock.elapsedRealtime()+timeout
        while(!condition() && android.os.SystemClock.elapsedRealtime()<end) Thread.sleep(50)
        assertTrue("Condition timed out; state=${PlaybackService.state.value}",condition())
    }
    private fun command(action:String) { main {controller.sendCustomCommand(SessionCommand(action,Bundle.EMPTY),Bundle.EMPTY)} }
    private fun launch() {context.startActivity(context.packageManager.getLaunchIntentForPackage(context.packageName)!!.addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK)); Thread.sleep(800)}
    private fun shell(cmd:String) {instrumentation.uiAutomation.executeShellCommand(cmd).close()}
    @Before fun connect() {
        launch()
        var f: ListenableFuture<MediaController>?=null
        main { f=MediaController.Builder(context,SessionToken(context,ComponentName(context,PlaybackService::class.java))).buildAsync() }
        controller=f!!.get(15,TimeUnit.SECONDS)
        Library(context).save(Favorite())
        command("finish")
    }
    @After fun disconnect() {PlaybackService.testFailure=null; command("finish"); main{controller.release()}; Library(context).save(Favorite()); shell("input keyevent 224")}
    @Test fun startPauseResumeExtendAndStop() {
        command("begin"); waitFor{PlaybackService.state.value.phase=="playing"}
        Thread.sleep(1600)
        main{controller.pause()}; waitFor{PlaybackService.state.value.phase=="paused"}
        Thread.sleep(500); val paused=PlaybackService.state.value.remainingMs
        Thread.sleep(1200); assertTrue(kotlin.math.abs(paused-PlaybackService.state.value.remainingMs)<150)
        command("extend"); waitFor{PlaybackService.state.value.remainingMs>paused+599000}
        main{controller.play()}; waitFor{PlaybackService.state.value.phase=="playing"}
        Thread.sleep(1200); assertTrue(PlaybackService.state.value.remainingMs<paused+599800)
        command("finish"); waitFor{PlaybackService.state.value.phase=="idle"}
        main {assertEquals(0,controller.mediaItemCount); assertFalse(controller.isPlaying)}
    }
    @Test fun backgroundAndScreenOffKeepProgressing() {
        Library(context).save(Favorite(airLevel=.35f))
        command("begin"); waitFor{PlaybackService.state.value.phase=="playing"}; Thread.sleep(1000)
        val before=PlaybackService.state.value.remainingMs
        shell("input keyevent 3"); Thread.sleep(1500); shell("input keyevent 223"); Thread.sleep(5000)
        val after=PlaybackService.state.value.remainingMs
        assertEquals("playing",PlaybackService.state.value.phase)
        assertTrue("Media clock must advance while screen is off: $before -> $after",before-after>5000)
        shell("input keyevent 224"); launch()
    }
    @Test fun competingAudioRequiresExplicitResume() {
        command("begin"); waitFor{PlaybackService.state.value.phase=="playing"}; Thread.sleep(800)
        val manager=context.getSystemService(Context.AUDIO_SERVICE) as AudioManager
        val focus=AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN_TRANSIENT)
            .setAudioAttributes(android.media.AudioAttributes.Builder().setUsage(android.media.AudioAttributes.USAGE_MEDIA).build())
            .setOnAudioFocusChangeListener{}.build()
        main{assertEquals(AudioManager.AUDIOFOCUS_REQUEST_GRANTED,manager.requestAudioFocus(focus))}
        waitFor{PlaybackService.state.value.phase=="paused"}
        main{manager.abandonAudioFocusRequest(focus)}
        Thread.sleep(1000); assertEquals("paused",PlaybackService.state.value.phase)
        main{controller.play()}; waitFor{PlaybackService.state.value.phase=="playing"}
    }
    @Test fun realDecoderExpiresAndOutputsNoFurtherPlayback() {
        command("finish")
        val p=Prompt("one","objects","test","a pear")
        val clip=Library(context).clips("af_heart").getValue("p000")
        val plan=SoundPlan(listOf(Cue(p,12000,clip)),4L*SAMPLE_RATE,Favorite(fade=true),shortArrayOf())
        var decoder:ExoPlayer?=null; var ended=false; var failure:String?=null
        main {
            decoder=ExoPlayer.Builder(context).build().apply {
                addListener(object:Player.Listener {
                    override fun onPlaybackStateChanged(state:Int){if(state==Player.STATE_ENDED) ended=true}
                    override fun onPlayerError(error:androidx.media3.common.PlaybackException){failure=error.toString()}
                })
                setMediaSource(ProgressiveMediaSource.Factory(DataSource.Factory{PlanDataSource(plan)}).createMediaSource(MediaItem.fromUri("still://test.wav")))
                prepare(); play()
            }
        }
        try {waitFor(10000){ended || failure!=null}; assertNull(failure); assertTrue(ended); main{assertFalse(decoder!!.isPlaying)}} finally {main{decoder?.release()}}
    }
    @Test fun allBundledAssetsDecodeAndPreviewStops() {
        val lib=Library(context)
        for(voice in listOf("af_heart","bf_emma","kristin","cori")) {
            val bank=lib.clips(voice); assertEquals(lib.prompts.size,bank.size); assertTrue(bank.values.all{it.size>2400})
        }
        assertEquals(60*SAMPLE_RATE,lib.air().size)
        command("preview"); waitFor{PlaybackService.state.value.preview && PlaybackService.state.value.phase=="playing"}
        command("finish"); waitFor{PlaybackService.state.value.phase=="idle"}
    }
    @Test fun scenesAndSettlingUseTheirOwnContent() {
        Library(context).save(Favorite(mode="scenes"))
        command("begin"); waitFor{PlaybackService.state.value.prompt?.kind=="scenes"}
        command("finish")
        Library(context).save(Favorite(mode="settle",afterIntro="scenes"))
        command("begin"); waitFor{PlaybackService.state.value.prompt?.id=="intro1"}
    }
    @Test fun excludedEntireModeFailsQuietlyWithRecoveryMessage() {
        val library=Library(context)
        library.save(Favorite(excluded=library.prompts.filter{it.kind=="objects"}.map{it.id}.toSet()))
        command("begin"); waitFor{PlaybackService.state.value.phase=="idle" && PlaybackService.state.value.message!=null}
        assertTrue(PlaybackService.state.value.message!!.contains("excluded"))
        main{assertFalse(controller.isPlaying);assertEquals(0,controller.mediaItemCount)}
    }
    @Test fun injectedAudioInitializationFailuresStaySilent() {
        for(fault in listOf("voice","ambient")) {
            command("finish"); Library(context).save(Favorite(airLevel=if(fault=="ambient") .35f else 0f)); PlaybackService.testFailure=fault
            command("begin"); waitFor { PlaybackService.state.value.phase=="idle" && PlaybackService.state.value.message!=null }
            main { assertFalse(controller.isPlaying); assertEquals(0,controller.mediaItemCount) }
            PlaybackService.testFailure=null
        }
    }
    @Test fun speechSpeedChangesVoiceLengthButNotGap() {
        val lib=Library(context); val prompts=lib.prompts; val original=lib.clips("kristin")
        val clip=original.getValue("p000")
        assertTrue(changeSpeechSpeed(clip,.85f).size>clip.size)
        assertTrue(changeSpeechSpeed(clip,1.1f).size<clip.size)
        for(speed in listOf(.85f,1f,1.1f)) {
            val bank=original.mapValues { changeSpeechSpeed(it.value,speed) }
            val plan=SoundPlan.create(prompts,bank,Favorite(voice="kristin",speed=speed),shortArrayOf(),1)
            plan.cues.take(30).zipWithNext().forEach { (a,b) -> assertEquals(8L*SAMPLE_RATE,b.start-a.end) }
        }
    }
    @Test fun selectedSpeedWorksInPreviewAndSession() {
        Library(context).save(Favorite(voice="kristin",speed=.85f))
        command("preview"); waitFor(30000) { PlaybackService.state.value.preview && PlaybackService.state.value.phase=="playing" }
        assertEquals(.85f,PlaybackService.state.value.favorite!!.speed,.001f)
        command("finish"); command("begin")
        waitFor(30000) { PlaybackService.state.value.phase=="playing" && PlaybackService.state.value.prompt?.kind=="objects" }
        assertEquals(.85f,PlaybackService.state.value.favorite!!.speed,.001f)
    }
}
