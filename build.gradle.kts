import java.security.MessageDigest
import java.util.zip.ZipFile

import org.gradle.api.tasks.bundling.AbstractArchiveTask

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
version = "0.7.25"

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

// spotlessApply rewrites the files spotlessCheck inspects, so the order between them has to be
// explicit instead of left to the scheduler: `./gradlew spotlessApply build` has to apply first.
tasks.named("spotlessCheck") { mustRunAfter("spotlessApply") }

// ---------------------------------------------------------------------------------------
// Handoff to the acceptance instance (docs/TOOLCHAIN.md 十一)
//
// tools/handoff.sh runs these two in order, and that pair is the whole of a test round. The bump
// is its own invocation on purpose: the jar's name and the version GTNHGradle writes into
// Tags.VERSION are both fixed while this script is evaluated, which happens before any task runs,
// so a task that rewrote the version files afterwards would build under the version before last
// and hand over a jar whose name does not match what is in it.
// ---------------------------------------------------------------------------------------

/** Mods folder of the instance used for acceptance testing; override for another machine. */
val testModsDir: String = providers.gradleProperty("testModsDir")
    .getOrElse(
        "/mnt/c/Users/user/AppData/Roaming/PrismLauncher/instances/" +
            "Controller-GTNH-Lightweight-Java25-0.5.1/.minecraft/mods",
    )

// The helpers live inside the task actions rather than beside them: the configuration cache
// refuses to serialize a reference back into the script, and a doLast that calls a script-level
// fun captures exactly that.

/**
 * The version is pinned in two files, so raising it is a task of its own. [level] is the position to
 * raise: 2 for a round of fixes, 1 for a round that settles a layout or closes out a feature, 0 for a
 * release that breaks something the mod used to promise. The positions below the one raised go back
 * to zero, so 0.5.15 plus a minor is 0.6.0.
 *
 * [needsHuman] marks the levels a model may only propose: those refuse to run unless a person passed
 * `-PhumanApproved` on the command line. See AGENTS.md.
 */
fun registerBump(taskName: String, level: Int, what: String, needsHuman: Boolean = false) {
    val approved = providers.gradleProperty("humanApproved").isPresent
    tasks.register(taskName) {
        description = "Bumps the " + what + " version, in both files that pin it."
        group = "distribution"
        // Plain Files, because the configuration cache refuses to serialize a reference back into
        // the script.
        val propertiesFile = layout.projectDirectory.file("gradle.properties").asFile
        val buildScriptFile = layout.projectDirectory.file("build.gradle.kts").asFile
        doLast {
            if (needsHuman && !approved) {
                throw GradleException(
                    "a " + what + " version is a person's call: rerun with -PhumanApproved once you agree",
                )
            }
            // [ \t] rather than \s: \s also matches the newline, which would swallow the blank
            // line after the one being rewritten.
            val declaredPattern = Regex("^modVersion[ \\t]*=[ \\t]*(\\S+)[ \\t]*$", RegexOption.MULTILINE)
            val pinnedPattern = Regex("^version[ \\t]*=[ \\t]*\"[^\"]*\"[ \\t]*$", RegexOption.MULTILINE)

            /** Rewrites the one line matching [pattern]; comments and blank lines are left alone. */
            fun replaceTheLine(file: File, pattern: Regex, replacement: String) {
                val text = file.readText()
                val matches = pattern.findAll(text).count()
                if (matches != 1) {
                    throw GradleException("expected one version line in " + file.name + ", found " + matches)
                }
                file.writeText(pattern.replace(text) { replacement })
            }

            val declared = declaredPattern.find(propertiesFile.readText())
                ?.groupValues
                ?.get(1)
                ?: throw GradleException("modVersion is not set in gradle.properties")
            val parts = declared.trim().split('.')
            val numbers = parts.map { it.toIntOrNull() }
            if (numbers.size != 3 || numbers.any { it == null }) {
                throw GradleException("version '$declared' is not major.minor.patch, so it cannot be bumped")
            }
            val bumped = numbers.map { it!! }.toMutableList()
            bumped[level] = bumped[level] + 1
            for (lower in level + 1 until bumped.size) {
                bumped[lower] = 0
            }
            val next = bumped.joinToString(".")
            replaceTheLine(propertiesFile, declaredPattern, "modVersion = $next")
            replaceTheLine(buildScriptFile, pinnedPattern, "version = \"$next\"")
            logger.lifecycle("version $declared -> $next  (commit it with the change it belongs to)")
        }
    }
}

registerBump("bumpPatch", 2, "patch")
registerBump("bumpMinor", 1, "minor")
registerBump("bumpMajor", 0, "major", needsHuman = true)

// The reobfuscated jar is the one a player loads; `jar` produces the -dev build beside it.
val reobfuscatedJar = tasks.named("reobfJar")
val reobfuscatedJarFile = reobfuscatedJar.flatMap { (it as AbstractArchiveTask).archiveFile }

tasks.register("deployToTest") {
    description = "Formats, builds and tests, then copies the reobfuscated jar into the test instance."
    group = "distribution"
    val jarFile = reobfuscatedJarFile
    val target = testModsDir
    val staleJar = Regex("^" + Regex.escape(providers.gradleProperty("modId").get()) + "-.*\\.jar$")
    dependsOn("spotlessApply", "build", reobfuscatedJar)
    inputs.file(jarFile)
    doLast {
        fun sha256Of(file: File): String {
            val digest = MessageDigest.getInstance("SHA-256")
            file.inputStream().use { stream ->
                val buffer = ByteArray(8192)
                while (true) {
                    val read = stream.read(buffer)
                    if (read < 0) break
                    digest.update(buffer, 0, read)
                }
            }
            return digest.digest().joinToString("") { "%02x".format(it) }
        }

        val source = jarFile.get().asFile
        val modsDir = File(target)
        if (!modsDir.isDirectory) {
            throw GradleException(
                "test mods folder is not there: " + modsDir +
                    "\nPoint at it with -PtestModsDir=<the instance's mods folder>.",
            )
        }
        // FML loads every jar in mods/, so an older build of this mod has to go rather than sit
        // beside the new one. Nothing but this mod's own jars is touched.
        modsDir.listFiles { file -> file.isFile && staleJar.matches(file.name) }.orEmpty().forEach { old ->
            if (!old.delete()) {
                throw GradleException("could not remove " + old + ", so the game would load two copies")
            }
            logger.lifecycle("removed the older " + old.name)
        }
        val deployed = File(modsDir, source.name)
        source.copyTo(deployed, overwrite = true)
        val expected = sha256Of(source)
        val actual = sha256Of(deployed)
        if (expected != actual) {
            throw GradleException("the copy does not match the build: $expected out, $actual on disk")
        }
        logger.lifecycle("deployed " + source.name + "  sha256 " + expected.take(16) + "  ->  " + modsDir)
        logger.lifecycle("restart the game: a mod jar is only read at launch")
    }
}
