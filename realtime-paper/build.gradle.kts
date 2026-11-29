import io.papermc.hangarpublishplugin.model.Platforms

/** Hangar rejects version descriptions above this size; keep the notes readable. */
val hangarChangelogLimit = 2000

plugins {
    kotlin("jvm")
    id("com.gradleup.shadow")
    id("io.papermc.hangar-publish-plugin")
}

kotlin {
    jvmToolchain(25)
}

repositories {
    maven {
        name = "papermc"
        url = uri("https://repo.papermc.io/repository/maven-public/")
    }
    maven {
        name = "placeholderapi"
        url = uri("https://repo.extendedclip.com/releases/")
    }
}

dependencies {
    implementation(project(":realtime-core"))
    implementation(kotlin("stdlib"))
    compileOnly("io.papermc.paper:paper-api:26.3.build.+")
    compileOnly("me.clip:placeholderapi:2.12.3")
    testImplementation(platform("org.junit:junit-bom:5.14.2"))
    testImplementation("org.junit.jupiter:junit-jupiter")
    testRuntimeOnly("org.junit.platform:junit-platform-launcher")
    testImplementation("io.papermc.paper:paper-api:26.3.build.+")
    testImplementation("me.clip:placeholderapi:2.12.3")
}

tasks.test {
    useJUnitPlatform()
}

tasks.processResources {
    filteringCharset = "UTF-8"
    // Declare the version as an input so an incremental build cannot reuse a
    // plugin.yml expanded from a different version (e.g. a stale 0.1.0-SNAPSHOT
    // descriptor inside a RealTime-0.1.0.jar).
    inputs.property("version", project.version.toString())
    filesMatching("plugin.yml") {
        expand("project" to mapOf("version" to project.version))
    }
}

tasks.jar {
    archiveBaseName.set("RealTime")
    archiveClassifier.set("plain")
}

tasks.shadowJar {
    archiveBaseName.set("RealTime")
    archiveClassifier.set("")
    mergeServiceFiles()
}

/**
 * Hangar version description: the publish plugin sends this as the version's
 * description on the project page.
 *
 * A release run passes `-PhangarChangelogFile=dist/release-notes.md` so Hangar shows
 * exactly the notes the GitHub release has; a manual publish falls back to the
 * `CHANGELOG.md` section for this version. Hangar rejects oversized descriptions, so
 * the text is cut at the last full line under [hangarChangelogLimit] characters.
 */
val hangarChangelog: String =
    run {
        val raw =
            providers
                .gradleProperty("hangarChangelogFile")
                .orNull
                ?.let { rootProject.file(it) }
                ?.takeIf { it.isFile }
                ?.readText()
                ?: runCatching {
                    val changelog = rootProject.file("CHANGELOG.md")
                    if (!changelog.isFile) return@runCatching ""
                    val text = changelog.readText()
                    val heading =
                        Regex("(?m)^## \\[" + Regex.escape(project.version.toString()) + "\\][ \\t]*$")
                            .find(text) ?: return@runCatching ""
                    val rest = text.substring(heading.range.last + 1)
                    val next = Regex("(?m)^## \\[").find(rest)
                    (if (next != null) rest.substring(0, next.range.first) else rest).trim()
                }.getOrDefault("")
        if (raw.length <= hangarChangelogLimit) {
            raw
        } else {
            raw.take(hangarChangelogLimit).substringBeforeLast('\n').trimEnd() + "\n\n…"
        }
    }

tasks.register("printHangarChangelog") {
    group = "help"
    description = "Prints the description that would be sent to Hangar for this version."
    doLast { println(hangarChangelog) }
}

hangarPublish {
    publications.register("plugin") {
        version.set(project.version.toString())
        channel.set(if (project.version.toString().contains('-')) "Snapshot" else "Release")
        changelog.set(hangarChangelog)
        id.set(providers.gradleProperty("hangarProjectId"))
        apiKey.set(providers.environmentVariable("HANGAR_API_TOKEN"))

        platforms {
            register(Platforms.PAPER) {
                jar.set(tasks.shadowJar.flatMap { it.archiveFile })
                platformVersions.set(
                    providers
                        .gradleProperty("hangarPaperVersions")
                        .map { it.split(",").map(String::trim) }
                        .orElse(listOf("26.3")),
                )
            }
        }
    }
}

tasks.build {
    dependsOn(tasks.shadowJar)
}
