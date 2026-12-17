package io.github.pixelapprentice.still

import android.app.PendingIntent
import android.content.Intent
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import androidx.media3.common.*
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.DataSource
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.DefaultLoadControl
import androidx.media3.exoplayer.source.ProgressiveMediaSource
import androidx.media3.session.*
import com.google.common.util.concurrent.Futures
import com.google.common.util.concurrent.ListenableFuture
import kotlinx.coroutines.flow.MutableStateFlow
import java.util.concurrent.Executors

data class PlaybackView(val phase: String="idle", val remainingMs: Long=0, val prompt: Prompt?=null, val message: String?=null, val preview: Boolean=false, val favorite: Favorite?=null, val extraMinutes: Int=10)

@UnstableApi
class PlaybackService: MediaSessionService() {
    companion object {
        val state=MutableStateFlow(PlaybackView())
        val actions=listOf("begin","preview","extend","finish","exclude")
        // In-process test hook, honored only in debuggable builds; never exposed by the session.
        @Volatile internal var testFailure: String?=null
    }
    private lateinit var player: ExoPlayer
    private lateinit var session: MediaSession
    private lateinit var library: Library
    private val handler=Handler(Looper.getMainLooper())
    private val worker=Executors.newSingleThreadExecutor()
    private var generation=0
    private var plan: SoundPlan?=null
    private var preview=false
    private var changing=false
    private var loading=false
    private var bankVoice=""
    private var bank=emptyMap<String,ShortArray>()
    private var speedBankVoice=""
    private var speedBankRate=1f
    private var speedBank=emptyMap<String,ShortArray>()
    private var cachedAir: ShortArray?=null
    private var lastRememberedStart=-1L
    private var note: String?=null
    private val tick=object: Runnable {
        override fun run() { publish(); handler.postDelayed(this,400) }
    }
    override fun onCreate() {
        super.onCreate(); library=Library(this)
        player=ExoPlayer.Builder(this)
            .setLoadControl(DefaultLoadControl.Builder().setBufferDurationsMs(1000,3000,250,500).build())
            .setAudioAttributes(AudioAttributes.Builder().setUsage(C.USAGE_MEDIA).setContentType(C.AUDIO_CONTENT_TYPE_SPEECH).build(),true)
            .setHandleAudioBecomingNoisy(true).setWakeMode(C.WAKE_MODE_LOCAL).build()
        player.addListener(object: Player.Listener {
            override fun onPlaybackSuppressionReasonChanged(reason: Int) {
                if(reason!=Player.PLAYBACK_SUPPRESSION_REASON_NONE) { note="Interrupted. Resume whenever you like."; player.pause(); publish() }
            }
            override fun onPlayWhenReadyChanged(ready: Boolean, reason: Int) {
                if(!ready && (reason==Player.PLAY_WHEN_READY_CHANGE_REASON_AUDIO_FOCUS_LOSS || reason==Player.PLAY_WHEN_READY_CHANGE_REASON_AUDIO_BECOMING_NOISY)) note="Interrupted. Resume whenever you like."
                if(ready) note=null
                publish()
            }
            override fun onPlaybackStateChanged(status: Int) {
                if(!changing && !loading && plan!=null && status==Player.STATE_ENDED) finish()
                else if(!changing && !loading && plan!=null && status==Player.STATE_IDLE) finish()
                else publish()
            }
            override fun onPlayerError(error: PlaybackException) { finish("Audio could not play. Try starting again. If this continues, reinstall the bundled voice assets.") }
        })
        setMediaNotificationProvider(DefaultMediaNotificationProvider.Builder(this).build().apply {setSmallIcon(R.drawable.ic_notification)})
        session=MediaSession.Builder(this,player).setSessionActivity(PendingIntent.getActivity(this,0,Intent(this,MainActivity::class.java),PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT))
            .setMediaButtonPreferences(listOf(
                CommandButton.Builder(CommandButton.ICON_STOP).setDisplayName("Stop").setPlayerCommand(Player.COMMAND_STOP).setSlots(CommandButton.SLOT_BACK).build(),
                CommandButton.Builder(CommandButton.ICON_PLUS).setDisplayName("Ten more minutes").setSessionCommand(SessionCommand("extend",Bundle.EMPTY)).setSlots(CommandButton.SLOT_FORWARD).build()
            ))
            .setCallback(object: MediaSession.Callback {
                override fun onConnect(session: MediaSession, controller: MediaSession.ControllerInfo): MediaSession.ConnectionResult {
                    val own=controller.uid==applicationInfo.uid
                    if(!own && !controller.isTrusted) return MediaSession.ConnectionResult.reject()
                    val commands=MediaSession.ConnectionResult.DEFAULT_SESSION_COMMANDS.buildUpon()
                    if(own) actions.forEach {commands.add(SessionCommand(it,Bundle.EMPTY))}
                    else commands.add(SessionCommand("extend",Bundle.EMPTY))
                    val pc=MediaSession.ConnectionResult.DEFAULT_PLAYER_COMMANDS.buildUpon()
                        .remove(Player.COMMAND_SEEK_IN_CURRENT_MEDIA_ITEM).remove(Player.COMMAND_SEEK_BACK).remove(Player.COMMAND_SEEK_FORWARD)
                        .remove(Player.COMMAND_SEEK_TO_NEXT).remove(Player.COMMAND_SEEK_TO_PREVIOUS)
                        .remove(Player.COMMAND_SET_SPEED_AND_PITCH).remove(Player.COMMAND_CHANGE_MEDIA_ITEMS).build()
                    return MediaSession.ConnectionResult.AcceptedResultBuilder(session).setAvailableSessionCommands(commands.build()).setAvailablePlayerCommands(pc).build()
                }
                override fun onCustomCommand(session: MediaSession, controller: MediaSession.ControllerInfo, customCommand: SessionCommand, args: Bundle): ListenableFuture<SessionResult> {
                    if(controller.uid!=applicationInfo.uid && !(controller.isTrusted && customCommand.customAction=="extend")) return Futures.immediateFuture(SessionResult(SessionError.ERROR_PERMISSION_DENIED))
                    when(customCommand.customAction) {
                        "begin" -> begin(false)
                        "preview" -> begin(true,args.getString("voice"))
                        "finish" -> finish()
                        "extend" -> extend()
                        "exclude" -> exclude()
                    }
                    return Futures.immediateFuture(SessionResult(SessionResult.RESULT_SUCCESS))
                }
            }).build()
        handler.post(tick)
        // Warm local assets while the night screen opens; never prepare or play audio here.
        worker.execute {
            try { val voice=library.read().voice; bank=library.clips(voice); bankVoice=voice; cachedAir=library.air() }
            catch(_: Exception) { /* Begin will retry and surface an actionable error. */ }
        }
    }
    private fun begin(isPreview: Boolean, voice: String?=null) {
        finish(); val token=++generation; loading=true; preview=isPreview
        val f=library.read().let {if(voice in listOf("af_heart","bf_emma","kristin","cori")) it.copy(voice=voice!!) else it}
        state.value=PlaybackView(phase="loading",preview=isPreview,favorite=f)
        worker.execute {
            try {
                if((applicationInfo.flags and android.content.pm.ApplicationInfo.FLAG_DEBUGGABLE)!=0 && testFailure=="voice") throw java.io.IOException("Injected voice loading failure")
                if(bankVoice!=f.voice) { val newBank=library.clips(f.voice); bank=newBank; bankVoice=f.voice }
                if((applicationInfo.flags and android.content.pm.ApplicationInfo.FLAG_DEBUGGABLE)!=0 && f.airLevel>0f && testFailure=="ambient") throw java.io.IOException("Injected ambience initialization failure")
                val air=cachedAir ?: library.air().also{cachedAir=it}
                val playbackBank=if(f.speed==1f) bank else {
                    if(speedBankVoice!=f.voice || speedBankRate!=f.speed) {
                        val rendered=bank.mapValues { (_, samples) -> changeSpeechSpeed(samples,f.speed) }
                        speedBank=rendered; speedBankVoice=f.voice; speedBankRate=f.speed
                    }
                    speedBank
                }
                val built=SoundPlan.create(library.prompts,playbackBank,f,air,System.nanoTime(),library.history(),isPreview)
                handler.post { if(token==generation) { loading=false; plan=built; lastRememberedStart=-1; setSource(built,0,true); publish() } }
            } catch(e: Exception) {
                handler.post { if(token==generation) finish(if(e is IllegalArgumentException) e.message ?: "Unable to prepare audio." else "Audio could not be prepared. Check the bundled recordings and try again.") }
            }
        }
    }
    private fun setSource(p: SoundPlan, position: Long, play: Boolean) {
        changing=true
        val title=if(preview) "Voice preview" else "${modeName(p.favorite.mode)} · Still"
        val media=MediaItem.Builder().setUri("still://session/audio.wav").setMediaId("still-session")
            .setMediaMetadata(MediaMetadata.Builder().setTitle(title).setArtist("Nothing to follow").build()).build()
        val source=ProgressiveMediaSource.Factory(DataSource.Factory{PlanDataSource(p)}).createMediaSource(media)
        player.setMediaSource(source,position); player.prepare(); player.playWhenReady=play
        changing=false
    }
    private fun extend() {
        val old=plan?:return
        if(preview) return
        val position=player.currentPosition
        val p=old.extended(600_000,position); plan=p
        val added=(p.durationMs-old.durationMs)/60000
        if(added>0) setSource(p,position,player.playWhenReady)
        note=if(added>0) "$added more minutes added." else "This session already has two hours."
        publish()
    }
    private fun exclude() {
        val prompt=state.value.prompt?:return
        if(prompt.kind !in listOf("objects","scenes")) return
        val f=library.read(); library.save(f.copy(excluded=f.excluded+prompt.id))
        // Remove future instances too; preserve timing and avoid cutting the current utterance.
        val p=plan?:return; val position=player.currentPosition; val frame=position*SAMPLE_RATE/1000
        val next=SoundPlan(p.cues.filter{it.prompt.id!=prompt.id || it.start<=frame},p.totalFrames,p.favorite,p.air,p.rampStart,p.rampFrom)
        plan=next; setSource(next,position,player.playWhenReady); note="That image is excluded from future prompts."; publish()
    }
    private fun publish() {
        if(loading) return
        val p=plan?:return
        val frame=player.currentPosition*SAMPLE_RATE/1000
        val cue=p.cues.lastOrNull{it.start<=frame && it.end<=p.totalFrames-SAMPLE_RATE/10}
        if(!preview && cue!=null && cue.start!=lastRememberedStart) { lastRememberedStart=cue.start; library.remember(listOf(cue.prompt.id)) }
        state.value=PlaybackView(if(player.playWhenReady) "playing" else "paused",(p.durationMs-player.currentPosition).coerceAtLeast(0),cue?.prompt,note,preview,p.favorite,minOf(10,((120*60_000-p.durationMs)/60_000).toInt()).coerceAtLeast(0))
    }
    private fun finish(error: String?=null) {
        generation++; loading=false; changing=true; plan=null; player.stop(); player.clearMediaItems(); changing=false; note=null
        state.value=PlaybackView(message=error)
    }
    override fun onGetSession(controllerInfo: MediaSession.ControllerInfo)=session
    override fun onTaskRemoved(rootIntent: Intent?) { finish(); stopSelf() }
    override fun onDestroy() {
        generation++; handler.removeCallbacksAndMessages(null); worker.shutdownNow(); player.release(); session.release(); state.value=PlaybackView(); super.onDestroy()
    }
}

fun modeName(mode: String)=when(mode) {"scenes"->"Tiny scenes"; "settle"->"Settle then shuffle"; else->"Objects"}
fun voiceName(voice: String)=when(voice) { "bf_emma" -> "Willow"; "kristin" -> "Kristin"; "cori" -> "Cori"; else -> "Mira" }
