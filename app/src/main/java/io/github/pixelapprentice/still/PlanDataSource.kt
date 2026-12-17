package io.github.pixelapprentice.still

import android.net.Uri
import androidx.media3.common.C
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.BaseDataSource
import androidx.media3.datasource.DataSpec

@UnstableApi
class PlanDataSource(private val plan: SoundPlan): BaseDataSource(false) {
    private val header=plan.header()
    private var position=0L
    private var limit=0L
    private var uri: Uri?=null
    private var opened=false
    override fun open(dataSpec: DataSpec): Long {
        transferInitializing(dataSpec); position=dataSpec.position
        val size=44+plan.totalFrames*2
        require(position<=size)
        limit=if(dataSpec.length==C.LENGTH_UNSET.toLong()) size else minOf(size,position+dataSpec.length)
        uri=dataSpec.uri; opened=true; transferStarted(dataSpec); return limit-position
    }
    override fun read(buffer: ByteArray, offset: Int, length: Int): Int {
        if(length==0) return 0
        if(position>=limit) return C.RESULT_END_OF_INPUT
        val count=minOf(length.toLong(),limit-position).toInt()
        var lastFrame=-1L; var sample=0; var cue: Cue?=null
        for(i in 0 until count) {
            val byteIndex=position+i
            if(byteIndex<44) buffer[offset+i]=header[byteIndex.toInt()]
            else {
                val frame=(byteIndex-44)/2
                if(frame!=lastFrame) { if(cue==null || frame>=cue.end) cue=plan.cueAt(frame); sample=plan.sample(frame,cue).toInt(); lastFrame=frame }
                buffer[offset+i]=(if((byteIndex-44)%2==0L) sample else sample shr 8).toByte()
            }
        }
        position+=count; bytesTransferred(count); return count
    }
    override fun getUri()=uri
    override fun close() { uri=null; if(opened) {opened=false; transferEnded()} }
}
