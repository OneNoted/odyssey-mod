import net.fabricmc.loom.api.LoomGradleExtensionAPI
import net.fabricmc.loom.task.RemapJarTask
import net.fabricmc.loom.task.prod.ClientProductionRunTask

plugins {
    java
    id("net.fabricmc.fabric-loom") version "1.20.2" apply false
}

class Target(val minecraft: String, val accepts: String, val java: Int, val api: String, val gametest: String, val remap: Boolean, val mixins: List<String>)

val targets = mapOf(
    "mc1_21_11" to Target("1.21.11", "1.21.11", 21, "0.141.6+1.21.11", "4.3.5+bfe9fcf43e", true, listOf("GuiGraphicsMixin", "ItemLayerMixin", "ContainerScreenMixin", "GuiRendererMixin", "LevelRendererMixin", "LoadingOverlayMixin")),
    "mc26" to Target("26.4.1", "~26.4", 25, "0.170.0+26.4.1", "6.0.27+d014d2f6ed", false, listOf("GuiGraphicsMixin", "ItemLayerMixin", "ContainerScreenMixin", "GuiRendererMixin", "LevelRendererMixin", "RenderSystemMixin")),
)
val branding = file("../branding.toml")
val slug = Regex("(?m)^slug\\s*=\\s*\"([^\"]+)\"").find(branding.readText())?.groupValues?.get(1) ?: error("branding.toml has no slug")

allprojects {
    apply(plugin = "java")
    repositories { mavenCentral() }
    tasks.withType<JavaCompile>().configureEach {
        options.encoding = "UTF-8"
        options.debugOptions.debugLevel = "source,lines"
        options.compilerArgs.addAll(listOf("-Xlint:all,-classfile,-processing,-serial,-this-escape", "-Werror"))
    }
    tasks.withType<AbstractArchiveTask>().configureEach {
        isPreserveFileTimestamps = false
        isReproducibleFileOrder = true
    }
}

subprojects {
    val target = targets.getValue(name)
    apply(plugin = if (target.remap) "net.fabricmc.fabric-loom-remap" else "net.fabricmc.fabric-loom")
    layout.buildDirectory = rootProject.file("build/$name")
    val loom = the<LoomGradleExtensionAPI>()
    val sets = the<SourceSetContainer>()
    val main = sets["main"]
    val play = sets.create("play") {
        java.setSrcDirs(listOf(rootProject.file("src/play/java"), rootProject.file("src/look/java"), file("play")))
        resources.setSrcDirs(listOf(rootProject.file("src/play/resources")))
        compileClasspath += main.output + main.compileClasspath
        runtimeClasspath += main.output + main.runtimeClasspath
    }
    val mod = if (target.remap) "modImplementation" else "implementation"
    val gametest = "net.fabricmc.fabric-api:fabric-client-gametest-api-v1:${target.gametest}"
    if (target.remap) loom.createRemapConfigurations(play)
    dependencies {
        "minecraft"("com.mojang:minecraft:${target.minecraft}")
        if (target.remap) "mappings"(loom.officialMojangMappings())
        mod("net.fabricmc:fabric-loader:0.20.1")
        mod("net.fabricmc.fabric-api:fabric-api:${target.api}")
        (if (target.remap) "modPlayImplementation" else "playImplementation")(gametest)
        "productionRuntimeMods"("net.fabricmc.fabric-api:fabric-api:${target.api}")
        "productionRuntimeMods"(gametest)
    }

    val brand = tasks.register<BrandTask>("brand") {
        branding = rootProject.file("../branding.toml")
        transport = rootProject.file("../protocol/transport.toml")
        modVersion = project.version.toString()
        builtFor = target.minecraft
        minecraft = target.accepts
        java = target.java
        mixins = target.mixins + listOf("PacketMixin", "BossMixin", "MessageMixin", "ChatComponentMixin", "ChatScreenMixin", "EffectsMixin", "FontMixin", "NameMixin", "TooltipMixin")
        sources = layout.buildDirectory.dir("brand/java")
        resources = layout.buildDirectory.dir("brand/resources")
    }
    main.java.setSrcDirs(listOf(rootProject.file("src/main/java"), file("java"), brand.flatMap { it.sources }))
    main.resources.setSrcDirs(listOf(rootProject.file("src/main/resources"), brand.flatMap { it.resources }))
    val brandSlug = slug
    tasks.named<ProcessResources>("processResources") {
        filesMatching("assets/brand/**") { path = path.replace("assets/brand/", "assets/$brandSlug/") }
        filesMatching("**/font/*.json") { filter { it.replace("\"brand:", "\"$brandSlug:") } }
        includeEmptyDirs = false
    }
    tasks.withType<JavaCompile>().configureEach { options.release = target.java }
    tasks.withType<Jar>().configureEach {
        from(rootProject.file("../LICENSE")) { rename { "LICENSE_$brandSlug" } }
        from(rootProject.file("LICENSE-Wynntils")) { rename { "LICENSE_${brandSlug}_map_pictures_by_Wynntils" } }
        from(rootProject.file("NOTICE-swisstopo")) { rename { "NOTICE_${brandSlug}_mountains_by_swisstopo" } }
        manifest.attributes("Implementation-Version" to project.version)
    }
    the<BasePluginExtension>().archivesName = "$slug-${target.minecraft}"

    val toolchains = the<JavaToolchainService>()
    val playJar = tasks.register<Jar>("playJar") {
        from(play.output)
        archiveClassifier = "play"
        destinationDirectory = layout.buildDirectory.dir("play")
    }
    val playMod = if (!target.remap) playJar else tasks.register<RemapJarTask>("remapPlayJar") {
        inputFile = playJar.flatMap { it.archiveFile }
        classpath.from(play.compileClasspath, main.output)
        archiveClassifier = "play-mod"
        destinationDirectory = layout.buildDirectory.dir("play")
        addNestedDependencies = false
    }
    tasks.register<ClientProductionRunTask>("play") {
        doNotTrackState("Gradle would empty the folder that play.sh prepared")
        mods.from(playMod)
        runDir = file(providers.gradleProperty("playDir").getOrElse("build/play"))
        jvmArgs = providers.gradleProperty("playJvm").map { it.trim().split(" ") }.orElse(emptyList())
        programArgs = providers.gradleProperty("playArgs").map { it.trim().split(" ") }.orElse(emptyList())
        javaLauncher = toolchains.launcherFor { languageVersion = JavaLanguageVersion.of(target.java) }
    }
}

val testBrand = tasks.register<BrandTask>("testBrand") {
    description = "Names the guild for the tests, always with the same version, so raising ours runs none of them again"
    val target = targets.getValue("mc26")
    branding = file("../branding.toml")
    transport = file("../protocol/transport.toml")
    modVersion = "1.0.0"
    builtFor = target.minecraft
    minecraft = target.accepts
    java = target.java
    mixins = target.mixins
    sources = layout.buildDirectory.dir("test-brand/java")
    resources = layout.buildDirectory.dir("test-brand/resources")
}

val preview = sourceSets.create("preview") { java.srcDir("src/look/java") }
val natives = configurations.create("natives") { isTransitive = false }
val arm = if (System.getProperty("os.arch") == "aarch64") "-arm64" else ""
val graphics = tasks.register<Sync>("graphics") {
    description = "Unpacks the graphics libraries once. Test processes that find them on the class path do it at the same time and crash each other."
    from({ natives.map(::zipTree) }) { include("**/*.so") }
    eachFile { path = name }
    includeEmptyDirs = false
    into(layout.buildDirectory.dir("graphics"))
}

dependencies {
    implementation("com.google.code.gson:gson:2.13.2")
    for (part in listOf("lwjgl", "lwjgl-opengl")) {
        "previewImplementation"("org.lwjgl:$part:3.3.3")
        natives("org.lwjgl:$part:3.3.3:natives-linux$arm")
    }
    "previewImplementation"("org.lwjgl:lwjgl-egl:3.3.3")
    testImplementation("org.junit.jupiter:junit-jupiter:6.0.2")
    testImplementation("org.ow2.asm:asm-tree:9.10.1")
    testRuntimeOnly("org.junit.platform:junit-platform-launcher")
}

sourceSets.main { java.include("odyssey/ui/**", "odyssey/settings/**", "odyssey/lookup/**", "odyssey/home/**", "odyssey/hud/**", "odyssey/level/**", "odyssey/map/**", "odyssey/net/**", "odyssey/chat/**", "odyssey/shop/**", "odyssey/report/**", "odyssey/sidebar/**", "odyssey/Brand.java")
    java.srcDir(testBrand.flatMap { it.sources }) }
sourceSets.main { resources.setSrcDirs(listOf("src/main/resources")) }
preview.compileClasspath += sourceSets.main.get().output + sourceSets.main.get().compileClasspath
preview.runtimeClasspath += sourceSets.main.get().output + sourceSets.main.get().runtimeClasspath + natives
sourceSets.test { compileClasspath += preview.output + preview.compileClasspath; runtimeClasspath += preview.output + preview.runtimeClasspath }
tasks.withType<JavaCompile>().configureEach { options.release = 21 }

val software = mapOf("LIBGL_ALWAYS_SOFTWARE" to "1", "EGL_PLATFORM" to "surfaceless", "__EGL_VENDOR_LIBRARY_FILENAMES" to "/usr/share/glvnd/egl_vendor.d/50_mesa.json")

tasks.withType<Test>().configureEach {
    useJUnitPlatform()
    dependsOn(graphics)
    systemProperty("org.lwjgl.librarypath", layout.buildDirectory.dir("graphics").get().asFile.path)
    environment(software)
    inputs.file(branding)
    inputs.file("../protocol/v3/frames.json")
    inputs.files(fileTree("../protocol/v2") { include("client_guild_event_*.json") })
    systemProperty("frames", file("../protocol/v3/frames.json").path)
    inputs.dir("src/test/goldens")
    systemProperty("goldens", file("src/test/goldens").path)
    systemProperty("branding", branding.path)
    jvmArgs("--enable-native-access=ALL-UNNAMED", "-Djdk.net.hosts.file=" + file("src/test/hosts").path)
    testLogging { exceptionFormat = org.gradle.api.tasks.testing.logging.TestExceptionFormat.FULL }
}

val withoutGraphics = sourceSets.test.get().runtimeClasspath - natives
val heavy = listOf("**/*ScreensTest*", "**/*WideFontTest*", "**/GoldenTest*", "**/InstallTest*")
val heavyTest = tasks.register<Test>("heavyTest") {
    description = "Runs the slowest tests beside the others"
    testClassesDirs = sourceSets.test.get().output.classesDirs
    classpath = withoutGraphics
    include(heavy)
}
tasks.test {
    classpath = withoutGraphics
    exclude(heavy + "**/JarTest*")
}
for (task in listOf(tasks.test, heavyTest)) task {
    maxParallelForks = Runtime.getRuntime().availableProcessors().coerceIn(1, 4)
    val passed = layout.buildDirectory.dir("unchanged/$name").get().asFile
    systemProperty("unchanged", passed.path)
    doFirst { passed.listFiles { file -> file.extension == "new" }?.forEach { it.delete() } }
    doLast { passed.listFiles { file -> file.extension == "new" }?.forEach { it.renameTo(passed.resolve(it.nameWithoutExtension)) } }
}

val jarTest = tasks.register<Test>("jarTest") {
    description = "Checks the built jars"
    val jars = files(targets.map { (name, target) -> project(":$name").tasks.named<AbstractArchiveTask>(if (target.remap) "remapJar" else "jar") })
    testClassesDirs = sourceSets.test.get().output.classesDirs
    classpath = withoutGraphics
    include("**/JarTest*")
    inputs.files(jars)
    jvmArgumentProviders.add(CommandLineArgumentProvider { listOf("-Djars=" + jars.files.joinToString(File.pathSeparator)) })
}
tasks.check { dependsOn(heavyTest, jarTest) }

val console = configurations.create("console")
dependencies { "console"("org.junit.platform:junit-platform-console-standalone:6.0.2") }

tasks.register<Sync>("plainTests") {
    description = "Collects the tests that need no Minecraft and no pictures, so other systems only have to run them"
    into(layout.buildDirectory.dir("plain-tests"))
    into("classes") { from(sourceSets.main.get().output, sourceSets.test.get().output, preview.output) }
    into("libs") {
        from(sourceSets.test.get().runtimeClasspath.filter { it.extension == "jar" && !it.name.contains("lwjgl") && !it.name.startsWith("junit-platform") }, console)
    }
    into("protocol/v2") { from("../protocol/v2") { include("client_guild_event_*.json") } }
    into("protocol/v3") { from("../protocol/v3/frames.json") }
    from(branding)
    from("plain-tests.sh")
}

tasks.register("uiSetup") {
    description = "Writes the class path and the client jar that mise run ui needs"
    val libraries = preview.runtimeClasspath.filter { it.extension == "jar" }
    val client = project(":mc26").the<LoomGradleExtensionAPI>().namedMinecraftJars
    inputs.files(libraries, client)
    val out = layout.buildDirectory.dir("ui")
    outputs.dir(out)
    doLast {
        out.get().file("classpath").asFile.writeText(libraries.joinToString(File.pathSeparator))
        out.get().file("client").asFile.writeText(client.files.single { it.name.contains("minecraft") }.path)
    }
}
