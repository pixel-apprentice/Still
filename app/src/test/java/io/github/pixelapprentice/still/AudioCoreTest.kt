package io.github.pixelapprentice.still

import org.junit.Assert.*
import org.junit.Test
import kotlin.random.Random

class AudioCoreTest {
    private val prompts=(0 until 100).map{Prompt("p$it","objects","c${it%10}","image $it")}
    private val clips=prompts.associate{it.id to ShortArray(2400){8000}}
    @Test fun noNearbyRepeatsOrCategoryClusters() {
        val bag=ShuffleBag(prompts,Random(42))
        val drawn=(0 until 2000).map{bag.next()}
        drawn.forEachIndexed { i,p ->
            assertFalse(drawn.subList(maxOf(0,i-40),i).any{it.id==p.id})
            assertFalse(drawn.subList(maxOf(0,i-3),i).any{it.category==p.category})
        }
    }
    @Test fun exclusionsAndCrossSessionHistory() {
        val eligible=prompts.drop(20)
        val bag=ShuffleBag(eligible,Random(99),listOf("p20","p21","p22"))
        val first=bag.next()
        assertFalse(first.id in listOf("p20","p21","p22"))
        repeat(500){assertTrue(bag.next() in eligible)}
    }
    @Test fun tinyLibraryStillTerminates() {
        val bag=ShuffleBag(prompts.take(1),Random(0)); repeat(20){assertEquals("p0",bag.next().id)}
    }
    @Test(expected=IllegalArgumentException::class) fun emptyLibraryFailsClearly() {ShuffleBag(emptyList(),Random(0))}
    @Test fun gapIsMeasuredAfterClipCompletion() {
        val unequal=prompts.associate{it.id to ShortArray(1000+it.id.drop(1).toInt()*100){8000}}
        for(gap in listOf(4,8,16)) {
            val p=SoundPlan.create(prompts,unequal,Favorite(gap=gap),shortArrayOf(),9)
            p.cues.zipWithNext().forEach{(a,b)->assertEquals(gap*SAMPLE_RATE.toLong(),b.start-a.end)}
        }
    }
    @Test fun silenceIsExactAndNoOverlap() {
        val p=SoundPlan.create(prompts,clips,Favorite(),shortArrayOf(),1)
        val first=p.cues.first()
        for(frame in first.end until p.cues[1].start step 137) assertEquals(0,p.sample(frame).toInt())
        assertTrue(p.sample(first.start+1000)>0)
    }
    @Test fun fadeReachesZeroWithoutClosingAudio() {
        val p=SoundPlan(emptyList(),90L*SAMPLE_RATE,Favorite(),shortArrayOf(10000))
        assertEquals(0f,p.envelope(0),0f)
        assertEquals(1f,p.envelope(50L*SAMPLE_RATE),.001f)
        assertTrue(p.envelope(80L*SAMPLE_RATE)<p.envelope(70L*SAMPLE_RATE))
        assertEquals(0,p.sample(p.totalFrames-1).toInt())
        assertEquals(0,p.sample(p.totalFrames).toInt())
    }
    @Test fun extensionPreservesSequenceAndRecoversFadeGradually() {
        val p=SoundPlan.create(prompts,clips,Favorite(minutes=10),shortArrayOf(),2)
        val ext=p.extended(600000,590000)
        assertEquals(p.cues,ext.cues)
        assertEquals(1200000,ext.durationMs)
        assertEquals(p.envelope(590L*SAMPLE_RATE),ext.envelope(590L*SAMPLE_RATE),.0001f)
        assertTrue(ext.envelope(593L*SAMPLE_RATE)>.99f)
    }
    @Test fun noUtteranceBeginsIfItCannotFinish() {
        val cue=Cue(prompts[0],SAMPLE_RATE.toLong(),ShortArray(SAMPLE_RATE*2){1000})
        val p=SoundPlan(listOf(cue),2L*SAMPLE_RATE,Favorite(),shortArrayOf())
        assertNull(p.cueAt(SAMPLE_RATE.toLong()))
        assertEquals(0,p.sample(SAMPLE_RATE.toLong()).toInt())
    }
    @Test fun extendingNeverIntroducesTheTailOfAnOmittedPhrase() {
        val cue=Cue(prompts[0],9L*SAMPLE_RATE,ShortArray(3*SAMPLE_RATE){1000})
        val p=SoundPlan(listOf(cue),10L*SAMPLE_RATE,Favorite(),shortArrayOf())
        val extended=p.extended(600000,9500)
        assertNull(extended.cueAt(9500L*SAMPLE_RATE/1000))
        assertTrue(extended.cues.isEmpty())
    }
    @Test fun extensionCannotRunPastPreparedTimeline() {
        val p=SoundPlan(emptyList(),115L*60*SAMPLE_RATE,Favorite(),shortArrayOf())
        val e=p.extended(600000,1000)
        assertEquals(120L*60000,e.durationMs)
        assertEquals(e.durationMs,e.extended(600000,2000).durationMs)
    }
    @Test fun mixNeverClipsAndIndependentLevelsWork() {
        val cue=Cue(prompts[0],0,ShortArray(SAMPLE_RATE*3){20000})
        val p=SoundPlan(listOf(cue),10L*SAMPLE_RATE,Favorite(voiceLevel=.5f,airLevel=.25f,fade=false),shortArrayOf(4000))
        assertEquals(((10000+softAir(SAMPLE_RATE.toLong())*.25f)*p.envelope(SAMPLE_RATE.toLong())).toInt(),p.sample(SAMPLE_RATE.toLong()).toInt())
    }
    @Test fun wavRoundtripAndInvalidAssetFailure() {
        val p=SoundPlan(emptyList(),2,Favorite(),shortArrayOf())
        assertArrayEquals(shortArrayOf(1,2),decodeWav(p.header()+byteArrayOf(1,0,2,0)))
        try {decodeWav(byteArrayOf(0)); fail("must reject missing audio")} catch(_:IllegalArgumentException) {}
    }
    @Test fun previewAndIntroAreExplicit() {
        val extras=listOf(Prompt("intro1","intro","intro","settle"),Prompt("intro2","intro","intro","settle"),Prompt("intro3","intro","intro","settle"),Prompt("preview","preview","preview","preview"))
        val all=prompts+extras
        val audio=clips+mapOf("intro1" to ShortArray(24000),"intro2" to ShortArray(24000),"intro3" to ShortArray(24000),"preview" to ShortArray(48000))
        val p=SoundPlan.create(all,audio,Favorite(mode="settle"),shortArrayOf(),3)
        assertEquals(listOf("intro1","intro2","intro3"),p.cues.take(3).map{it.prompt.id})
        assertEquals(8L*SAMPLE_RATE,p.cues[1].start-p.cues[0].end)
        val preview=SoundPlan.create(all,audio,Favorite(),shortArrayOf(),3,preview=true)
        assertEquals(1,preview.cues.size); assertEquals(3000,preview.durationMs)
    }
    @Test fun generatedAirIsBoundedAndDoesNotRepeatAtOneMinute() {
        val differences=(0L until SAMPLE_RATE.toLong() step 113).count { softAir(it)!=softAir(it+60L*SAMPLE_RATE) }
        assertTrue(differences>100)
        for(frame in 0L until 5L*SAMPLE_RATE step 17) assertTrue(kotlin.math.abs(softAir(frame))<=1800f)
    }
}
