package io.github.pixelapprentice.still

import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.*
import kotlin.random.Random

const val SAMPLE_RATE = 24000
data class Prompt(val id: String, val kind: String, val category: String, val text: String)
data class Favorite(
    val mode: String = "objects", val afterIntro: String = "objects", val voice: String = "af_heart",
    val minutes: Int = 20, val gap: Int = 8, val fade: Boolean = true,
    val voiceLevel: Float = 0.8f, val airLevel: Float = 0f, val speed: Float = 1f,
    val excluded: Set<String> = emptySet()
)

/** Category distance and ID distance are separate constraints. Small libraries degrade honestly. */
class ShuffleBag(private val prompts: List<Prompt>, private val random: Random, history: List<String> = emptyList()) {
    private val recent = ArrayDeque(history.takeLast(40))
    private val categories = ArrayDeque(history.takeLast(3).mapNotNull { id -> prompts.find { it.id==id }?.category })
    init { require(prompts.isNotEmpty()) { "All prompts in this mode are excluded. Restore one in Your session." } }
    fun next(): Prompt {
        val unseen = prompts.filter { it.id !in recent }.ifEmpty { prompts.filter { it.id != recent.lastOrNull() }.ifEmpty { prompts } }
        val pick = unseen.filter { it.category !in categories }.ifEmpty { unseen }.random(random)
        recent.addLast(pick.id); while(recent.size > min(40, max(0,prompts.size-1))) recent.removeFirst()
        categories.addLast(pick.category); while(categories.size > 3) categories.removeFirst()
        return pick
    }
}

data class Cue(val prompt: Prompt, val start: Long, val samples: ShortArray) { val end get() = start + samples.size }

class SoundPlan(
    val cues: List<Cue>, val totalFrames: Long, val favorite: Favorite, val air: ShortArray,
    val rampStart: Long = 0, val rampFrom: Float = 1f
) {
    val durationMs get() = totalFrames * 1000 / SAMPLE_RATE
    fun cueAt(frame: Long): Cue? {
        var low=0; var high=cues.lastIndex; var found: Cue?=null
        while(low<=high) { val mid=(low+high)/2; if(cues[mid].start<=frame) { found=cues[mid]; low=mid+1 } else high=mid-1 }
        return found?.takeIf { frame < it.end && it.end <= totalFrames - SAMPLE_RATE/10 }
    }
    fun envelope(frame: Long): Float {
        if(frame<0 || frame>=totalFrames) return 0f
        val fadeFrames = if(favorite.fade) min(60L*SAMPLE_RATE,totalFrames/3) else SAMPLE_RATE/50L
        val end = ((totalFrames - 1 - frame).toDouble()/fadeFrames).coerceIn(0.0,1.0)
        val start=(frame.toDouble()/(SAMPLE_RATE*0.4)).coerceIn(0.0,1.0)
        val recovery=(rampFrom+(1f-rampFrom)*((frame-rampStart).toFloat()/(SAMPLE_RATE*3)).coerceIn(0f,1f))
        return (end * start * recovery).toFloat()
    }
    fun sample(frame: Long, cue: Cue? = cueAt(frame)): Short {
        if(frame !in 0 until totalFrames) return 0
        val voice=if(cue!=null && frame>=cue.start && frame<cue.end && cue.end<=totalFrames-SAMPLE_RATE/10) cue.samples[(frame-cue.start).toInt()]*favorite.voiceLevel else 0f
        val ambience=if(favorite.airLevel>0f) softAir(frame)*favorite.airLevel else 0f
        return ((voice+ambience)*envelope(frame)).toInt().coerceIn(-32767,32767).toShort()
    }
    fun extended(milliseconds: Long, positionMs: Long): SoundPlan {
        val frame=positionMs*SAMPLE_RATE/1000
        // An omitted final phrase must not reappear halfway through when time is added.
        val retained=cues.filterNot { it.start<frame && it.end>totalFrames-SAMPLE_RATE/10 }
        return SoundPlan(retained,min(totalFrames+milliseconds*SAMPLE_RATE/1000,120L*60*SAMPLE_RATE),favorite,air,frame,envelope(frame))
    }
    fun header(): ByteArray = ByteBuffer.allocate(44).order(ByteOrder.LITTLE_ENDIAN).apply {
        put("RIFF".toByteArray()); putInt((totalFrames*2+36).toInt()); put("WAVEfmt ".toByteArray())
        putInt(16); putShort(1); putShort(1); putInt(SAMPLE_RATE); putInt(SAMPLE_RATE*2); putShort(2); putShort(16)
        put("data".toByteArray()); putInt((totalFrames*2).toInt())
    }.array()
    companion object {
        fun create(prompts: List<Prompt>, clips: Map<String,ShortArray>, favorite: Favorite, air: ShortArray, seed: Long, history: List<String> = emptyList(), preview: Boolean = false): SoundPlan {
            if(preview) {
                val p=prompts.first{it.id=="preview"}; val clip=clips.getValue(p.id)
                return SoundPlan(listOf(Cue(p, SAMPLE_RATE/4L,clip)),clip.size+SAMPLE_RATE.toLong(),favorite.copy(fade=false,airLevel=0f),air)
            }
            val mode=if(favorite.mode=="settle") favorite.afterIntro else favorite.mode
            val bag=ShuffleBag(prompts.filter{it.kind==mode && it.id !in favorite.excluded},Random(seed),history)
            val cues=mutableListOf<Cue>(); var cursor=SAMPLE_RATE/2L
            if(favorite.mode=="settle") { for(id in listOf("intro1","intro2","intro3")) { val p=prompts.first{it.id==id}; val clip=clips.getValue(p.id); cues+=Cue(p,cursor,clip); cursor+=clip.size+favorite.gap*SAMPLE_RATE } }
            while(cursor<120L*60*SAMPLE_RATE) {
                val p=bag.next(); val clip=clips.getValue(p.id)
                cues+=Cue(p,cursor,clip); cursor+=clip.size+favorite.gap*SAMPLE_RATE
            }
            return SoundPlan(cues,favorite.minutes*60L*SAMPLE_RATE,favorite,air)
        }
    }
}

/** Parse chunks, rather than assuming every WAV has a 44-byte header. */
fun decodeWav(bytes: ByteArray): ShortArray {
    val b=ByteBuffer.wrap(bytes).order(ByteOrder.LITTLE_ENDIAN)
    require(bytes.size>=44 && String(bytes,0,4)=="RIFF" && String(bytes,8,4)=="WAVE") { "Invalid recording" }
    var cursor=12; var valid=false
    while(cursor+8<=bytes.size) {
        val id=String(bytes,cursor,4); val size=b.getInt(cursor+4)
        require(size>=0 && cursor.toLong()+8+size<=bytes.size) { "Incomplete recording" }
        if(id=="fmt ") { require(size>=16); valid=b.getShort(cursor+8).toInt()==1 && b.getShort(cursor+10).toInt()==1 && b.getInt(cursor+12)==SAMPLE_RATE && b.getShort(cursor+22).toInt()==16 }
        if(id=="data") { require(valid && size>0 && size%2==0) { "Unsupported recording format" }; return ShortArray(size/2){b.getShort(cursor+8+it*2)} }
        cursor+=8+size+(size%2)
    }
    error("Recording contains no audio")
}

/** Deterministic band-limited noise; no recorded loop, random-access safe. */
fun softAir(frame: Long): Float {
    fun layer(step: Int, salt: Long): Float {
        val cell=frame/step; val fraction=(frame%step).toFloat()/step
        fun value(i: Long): Float {
            var z=i+salt; z=(z xor (z ushr 30))*-4658895280553007687L
            z=(z xor (z ushr 27))*-7723592293110705685L; z=z xor (z ushr 31)
            return ((z ushr 40).toInt()/8388607.5f)-1f
        }
        return value(cell)*(1f-fraction)+value(cell+1)*fraction
    }
    return (layer(48, 7193)*.55f+layer(137, 9839)*.45f)*1800f
}
