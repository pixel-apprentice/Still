package io.github.pixelapprentice.still

import android.content.Context
import org.json.JSONArray

class Library(private val context: Context) {
    private val prefs=context.getSharedPreferences("favorite",Context.MODE_PRIVATE)
    val prompts: List<Prompt> by lazy {
        val a=JSONArray(context.assets.open("prompts.json").bufferedReader().use{it.readText()})
        List(a.length()) { i -> a.getJSONObject(i).let { Prompt(it.getString("id"),it.getString("kind"),it.getString("category"),it.getString("text")) } }
    }
    fun read()=Favorite(
        mode=prefs.getString("mode","objects")!!.takeIf{it in listOf("objects","scenes","settle")}?:"objects",
        afterIntro=prefs.getString("afterIntro","objects")!!.takeIf{it in listOf("objects","scenes")}?:"objects",
        voice=prefs.getString("voice","af_heart")!!.takeIf{it in listOf("af_heart","bf_emma","kristin","cori")}?:"af_heart",
        minutes=prefs.getInt("minutes",20).coerceIn(10,60), gap=prefs.getInt("gap",8).coerceIn(4,16),
        speed=prefs.getFloat("speed",1f).takeIf{it in listOf(.85f,1f,1.1f)}?:1f, fade=prefs.getBoolean("fade",true),voiceLevel=prefs.getFloat("voiceLevel",0.8f).coerceIn(0.1f,1f),airLevel=prefs.getFloat("airLevel",0f).coerceIn(0f,1f),excluded=prefs.getStringSet("excluded",emptySet())!!.toSet()
    )
    fun save(f: Favorite) { prefs.edit().putString("mode",f.mode).putString("afterIntro",f.afterIntro).putString("voice",f.voice).putInt("minutes",f.minutes).putInt("gap",f.gap).putBoolean("fade",f.fade).putFloat("speed",f.speed).putFloat("voiceLevel",f.voiceLevel).putFloat("airLevel",f.airLevel).putStringSet("excluded",f.excluded).apply() }
    fun history()=prefs.getString("recent","")!!.split(',').filter{it.isNotEmpty()}
    fun remember(ids: List<String>) { prefs.edit().putString("recent",(history()+ids).takeLast(40).joinToString(",")).apply() }
    fun clips(voice: String): Map<String,ShortArray> {
        require(voice in listOf("af_heart","bf_emma","kristin","cori"))
        return prompts.associate { p -> p.id to decodeWav(context.assets.open("voices/$voice/${p.id}.wav").use{it.readBytes()}) }
    }
    fun air()=decodeWav(context.assets.open("air.wav").use{it.readBytes()})
}
