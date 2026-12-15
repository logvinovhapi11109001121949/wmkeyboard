import com.android.build.api.dsl.ApplicationExtension
import com.android.build.api.variant.ApplicationAndroidComponentsExtension

// :app's half of native/gates.json, in every channel:
//
// - On Play, every gate's `:feature:<id>` module that settings.gradle.kts
//   included (it includes them from the same table, under the same flags) is
//   one of the app's `dynamicFeatures`: Play Feature Delivery fetches each the
//   first time its feature asks. Off Play none of them is in the build.
// - R8 keeps the JNI classes the table names (NativeKeepsTask), whichever
//   module the class lives in.
//
// Apply after com.android.application.

val gateTable = NativeGates.of(project)
val playStoreChannel = (wmkbFlag("wmkb.enablePlayStore", "WMKB_ENABLE_PLAY_STORE") ?: "false").toBoolean()

if (playStoreChannel) {
    val android = extensions.getByType(ApplicationExtension::class.java)
    for (gate in gateTable.gates) {
        val module = gate.playModule ?: continue
        if (rootProject.findProject(module) != null) android.dynamicFeatures += module
    }
}

val keeps = tasks.register("nativeGateKeeps", NativeKeepsTask::class.java) {
    table.set(rootProject.layout.projectDirectory.file(NativeGates.PATH))
    outputFile.set(layout.buildDirectory.file("generated/nativeGateKeeps/native-gates.pro"))
}

extensions.getByType(ApplicationAndroidComponentsExtension::class.java).onVariants { variant ->
    variant.proguardFiles.add(keeps.flatMap { it.outputFile })
}

// ---- LIGHT FORK (branch `light`) -------------------------------------------
// Private EN/RU offline build: keep the repository whole, keep the APK light.
// At configuration time this reads the real asset tree and keeps out of the APK
// everything a two-language keyboard does not use:
//   - all layouts whose language token is not en/ru (4,000+ of the 4,120 files,
//     ~75 MB: only en.wmlayout.json, ru.wmlayout.json and their variants stay);
//   - whole directories no longer used here: Bangla phonetic tables (avro),
//     Indic varnam transliteration, dynamic stickers, Hebrew nikud, Lua plugin
//     templates, calendar holidays, the remote settings sync and the legacy
//     input_methods web assets.
// Ant-style globs relative to the assets srcDir, via sourceSets excludes.
plugins.withId("com.android.application") {
    val layoutsDir = java.io.File(project.projectDir, "src/main/assets/layouts")
    val keepPrefixes = setOf("en", "ru")
    val layoutExcludes: List<String> = layoutsDir.listFiles().orEmpty()
        .map { it.name }
        .map { it.substringBefore('_').substringBefore('.') }
        .distinct()
        .filterNot { it in keepPrefixes }
        .map { "layouts/$it*" }
    val dirExcludes = listOf(
        "dynstickers/**", "varnam/**", "avro/**", "holidays/**",
        "input_methods/**", "remote/**", "plugin-templates/**", "nikud/**",
    )
    extensions.configure(ApplicationExtension::class.java) {
        sourceSets {
            getByName("main") {
                assets.excludes += (layoutExcludes + dirExcludes)
            }
        }
    }
}
