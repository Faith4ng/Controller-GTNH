import java.util.zip.ZipFile

plugins {
    id("com.gtnewhorizons.gtnhconvention")
}

// ---------------------------------------------------------------------------------------
// Version policy
//
// Set here rather than derived from git. The derived name was
// "controllergtnh-v0.0.1-master.24+8477172518-dirty.jar", which told a tester nothing about which
// behaviour they were holding, and the git part described the commit *before* the build. A jar
// handed over for testing has to be identifiable from its name alone: bump the patch for every
// round of fixes. The minor waits for a layout that has stopped moving -- one still being tuned
// stays on the patch line, however much of it has changed.
// ---------------------------------------------------------------------------------------
version = "0.5.11"

// ---------------------------------------------------------------------------------------
// Nested transport jar (docs/DECISIONS.md 十七/十八, docs/findings-JNA.md)
//
// hid4java and JNA must NOT be normal dependencies of this mod. JNA cannot be package
// relocated at all -- its JNI symbol names, its FindClass strings and its resource path are
// all literal com/sun/jna -- and a second JNA of a different version dies in Native.<clinit>
// even behind its own loader. So the transport travels inside the mod jar and is loaded by
// TransportClassLoader, which shares the game's JNA when there is one and isolates hid4java.
//
// Linux/SteamOS leaves are deliberately not opened here: this task only encodes the layout.
// ---------------------------------------------------------------------------------------

/** Resolved artifacts that are carried inside the jar instead of being put on the classpath. */
val transportLib = configurations.getByName("transportLib")

val compileTransport = tasks.register<JavaCompile>("compileTransport") {
    description = "Compiles the bundled transport against hid4java, as Java 8 bytecode."
    group = "build"
    source = fileTree("src/transport/java")
    // Only the compiled contract classes, not the whole main output: depending on
    // sourceSets.main.output would pull in processResources, which is where this jar is
    // assembled, and close a cycle.
    classpath = files(transportLib, sourceSets.main.get().output.classesDirs)
    destinationDirectory.set(layout.buildDirectory.dir("transport-classes"))
    // The nested jar runs on a Java 8 baseline, so it must not inherit the main set's jabel
    // freedom; plain --release 8 keeps that honest.
    options.release.set(8)
    options.encoding = "UTF-8"
}

val transportJar = tasks.register<Jar>("transportJar") {
    description = "Packs the bundled transport that TransportClassLoader unpacks at runtime."
    group = "build"
    archiveFileName.set("transport-hid4java.jar")
    destinationDirectory.set(layout.buildDirectory.dir("transport"))
    from(compileTransport.map { it.destinationDirectory })
}

// Both the jar and the dev runtime read these from resources, so wiring them here covers
// `jar`, `runClient` and `reobfJar` without touching any of them.
tasks.named<ProcessResources>("processResources") {
    from(transportJar) { into("META-INF/controllergtnh") }
    from(transportLib) { into("META-INF/controllergtnh/lib") }
}

// The loader names the nested jars explicitly (TransportClassLoader.HID4JAVA_TRANSPORT_RESOURCES).
// This keeps that list honest: bumping a dependency without updating the loader fails `check`
// instead of failing at a player's first launch.
val verifyTransportLayout = tasks.register("verifyTransportLayout") {
    // Everything the closure needs is captured as a plain value here: the GTNH build turns on the
    // configuration cache, which refuses to serialize references back into the build script.
    val expected = listOf(
        "META-INF/controllergtnh/transport-hid4java.jar",
        "META-INF/controllergtnh/lib/hid4java-0.8.0.jar",
        "META-INF/controllergtnh/lib/jna-5.16.0.jar",
    )
    val packagedJar = tasks.named<Jar>("jar").flatMap { it.archiveFile }
    description = "Checks the packaged nested transport matches what TransportClassLoader looks for."
    group = "verification"
    dependsOn(tasks.named("jar"))
    inputs.file(packagedJar)
    doLast {
        val jarFile = packagedJar.get().asFile
        val entries = ZipFile(jarFile).use { zip -> zip.entries().toList().map { it.name } }
        val missing = expected.filterNot(entries::contains)
        if (missing.isNotEmpty()) {
            throw GradleException("nested transport layout is broken; missing from " + jarFile.name + ": " + missing)
        }
    }
}

tasks.named("check") { dependsOn(verifyTransportLayout) }
