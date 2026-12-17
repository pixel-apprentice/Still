plugins { id("com.android.application"); id("org.jetbrains.kotlin.plugin.compose") }
android {
    namespace = "io.github.pixelapprentice.still"
    compileSdk = 36
    defaultConfig {
        applicationId = "io.github.pixelapprentice.still"
        minSdk = 26
        targetSdk = 36
        versionCode = 1
        versionName = "1.0"
        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
    }
    buildFeatures { compose = true }
    compileOptions { sourceCompatibility = JavaVersion.VERSION_17; targetCompatibility = JavaVersion.VERSION_17 }
    androidResources { noCompress += "wav" }
}
dependencies {
    implementation(platform("androidx.compose:compose-bom:2026.05.01"))
    implementation("androidx.activity:activity-compose:1.13.0")
    implementation("androidx.compose.material3:material3")
    implementation("androidx.compose.ui:ui-tooling-preview")
    implementation("androidx.lifecycle:lifecycle-runtime-compose:2.10.0")
    implementation("androidx.media3:media3-exoplayer:1.10.1")
    implementation("androidx.media3:media3-session:1.10.1")
    testImplementation("junit:junit:4.13.2")
    androidTestImplementation("androidx.test:runner:1.7.0")
    androidTestImplementation("androidx.test.ext:junit:1.3.0")
}

val verifyBundledAudio = tasks.register("verifyBundledAudio") {
    val assets = layout.projectDirectory.dir("src/main/assets")
    inputs.dir(assets)
    doLast {
        val manifest = assets.file("prompts.json").asFile.readText()
        val ids = Regex("\"id\":\\s*\"([^\"]+)\"").findAll(manifest).map { it.groupValues[1] }.toList()
        check(ids.size >= 338 && ids.distinct().size == ids.size) { "Prompt manifest incomplete or duplicate IDs" }
        for (voice in listOf("af_heart", "bf_emma", "kristin", "cori")) for (id in ids) {
            val file = assets.file("voices/$voice/$id.wav").asFile
            check(file.exists() && file.length() > 48) { "Missing bundled recording: $voice/$id. Run tools/make_audio.py before building." }
        }
        check(assets.file("air.wav").asFile.exists()) { "Missing soft air recording" }
    }
}
tasks.named("preBuild") { dependsOn(verifyBundledAudio) }
