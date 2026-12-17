package io.github.pixelapprentice.still

import androidx.media3.common.C
import androidx.media3.common.audio.AudioProcessor
import androidx.media3.common.audio.SonicAudioProcessor
import androidx.media3.common.util.UnstableApi
import java.nio.ByteBuffer
import java.nio.ByteOrder

/** Process each utterance separately so the chosen silence is never time-stretched. */
@UnstableApi
fun changeSpeechSpeed(samples: ShortArray, speed: Float): ShortArray {
    if(speed==1f) return samples
    val sonic=SonicAudioProcessor()
    sonic.setSpeed(speed); sonic.setPitch(1f)
    sonic.configure(AudioProcessor.AudioFormat(SAMPLE_RATE,1,C.ENCODING_PCM_16BIT)); sonic.flush(AudioProcessor.StreamMetadata.DEFAULT)
    val input=ByteBuffer.allocateDirect(samples.size*2).order(ByteOrder.nativeOrder())
    for(sample in samples) input.putShort(sample)
    input.flip(); sonic.queueInput(input); sonic.queueEndOfStream()
    val output=sonic.output.order(ByteOrder.nativeOrder())
    val result=ShortArray(output.remaining()/2) { output.short }
    sonic.reset()
    require(result.isNotEmpty()) { "Speech speed conversion failed" }
    return result
}
