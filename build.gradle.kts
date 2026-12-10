plugins {
    id("net.fabricmc.fabric-loom") version "1.14-SNAPSHOT"
    `maven-publish`
}

group = "dev.lumenmc"
version = "${property("mod.version")}+${property("deps.minecraft")}"
base.archivesName = "lumeninventory"

repositories {
    mavenCentral()
    maven("https://api.modrinth.com/maven") {
        content { includeGroup("maven.modrinth") }
    }
    maven("https://maven.terraformersmc.com/releases/") {
        content { includeGroupAndSubgroups("com.terraformersmc") }
    }
}

// Release jars of the sibling mods, in libs/ (not committed; see README).
fun lib(name: String, version: String) = files("libs/$name-${property(version)}+${property("deps.minecraft")}.jar")

dependencies {
    minecraft("com.mojang:minecraft:${property("deps.minecraft")}")
    implementation("net.fabricmc:fabric-loader:${property("deps.fabric_loader")}")
    implementation("net.fabricmc.fabric-api:fabric-api:${property("deps.fabric_api")}")
    compileOnly("com.terraformersmc:modmenu:${property("deps.modmenu")}")
    // LumenUI: shared GUI library (client only, optional).
    compileOnly(lib("lumenui", "deps.lumenui"))
    localRuntime(lib("lumenui", "deps.lumenui"))
    // LumenBackpacks: optional. Only core/backpack/BackpackImpl touches it.
    compileOnly(lib("lumenbackpacks", "deps.lumenbackpacks"))
    localRuntime(lib("lumenbackpacks", "deps.lumenbackpacks"))
    // Test companions so the server runs mirror the real setup (stacked empty shulkers, Easy Shulker Boxes).
    localRuntime(lib("lumenstackableshulkers", "deps.stackableshulkers"))
    localRuntime(lib("lumenstackablepotions", "deps.stackablepotions"))
    localRuntime("maven.modrinth:easy-shulker-boxes:${property("deps.esb")}")
    localRuntime("maven.modrinth:puzzles-lib:${property("deps.puzzleslib")}")
    localRuntime("maven.modrinth:forge-config-api-port:${property("deps.fcap")}")
    testRuntimeOnly(lib("lumenui", "deps.lumenui")) // reflection on the filter screen
    testImplementation(platform("org.junit:junit-bom:5.11.4"))
    testImplementation("org.junit.jupiter:junit-jupiter")
    testRuntimeOnly("org.junit.platform:junit-platform-launcher")
}

tasks.test {
    useJUnitPlatform()
    forkEvery = 1 // FilterScreenNoWorldTest needs a JVM where no other test bound the item components
}

fabricApi {
    configureTests {
        createSourceSet = true
        modId = "lumeninventory-gametest"
        enableGameTests = false
        enableClientGameTests = false
        eula = true
        clearRunDirectory = true
    }
}

// The server tests build real backpacks, so their source set needs the API jar too.
configurations.matching { it.name == "gametestCompileOnly" }.configureEach {
    project.dependencies.add(name, lib("lumenbackpacks", "deps.lumenbackpacks"))
}

java {
    withSourcesJar()
    sourceCompatibility = JavaVersion.VERSION_25
    targetCompatibility = JavaVersion.VERSION_25
}

tasks.processResources {
    inputs.property("version", project.version)
    filesMatching("fabric.mod.json") { expand("version" to project.version) }
}

// Headless dedicated-server tests, one run per module; each exits non-zero on failure. `runServerTest` runs them all in order.
val suites = listOf("tidyup", "stash", "autoshulker", "chest", "craft", "restock", "shulkerpick")
val testPort = findProperty("servertest.port") ?: 25870

loom {
    runs {
        suites.forEach { suite ->
            create("serverTest" + suite.replaceFirstChar { it.uppercase() }) {
                server()
                name = "Server test: $suite"
                runDir = "build/servertest-run/$suite"
                source(sourceSets["gametest"])
                property("lumeninventory.servertest", suite)
                ideConfigGenerated(false)
            }
        }
    }
}

val serverTest = tasks.register("runServerTest") { group = "verification" }
var previous: String? = null
suites.forEach { suite ->
    val cap = suite.replaceFirstChar { it.uppercase() }
    val prepare = tasks.register("prepareServerTest$cap") {
        val dir = layout.buildDirectory.dir("servertest-run/$suite")
        val port = testPort.toString()
        doFirst {
            val d = dir.get().asFile
            d.mkdirs()
            File(d, "eula.txt").writeText("eula=true\n")
            File(d, "server.properties").writeText(
                "online-mode=false\nserver-port=$port\nlevel-type=minecraft\\:flat\nspawn-protection=0\nview-distance=4\n" +
                "simulation-distance=4\nspawn-monsters=false\nspawn-animals=false\ngenerate-structures=false\n" +
                "level-name=world\nmax-tick-time=-1\n")
            File(d, "world").deleteRecursively()
            File(d, "config").deleteRecursively()
        }
    }
    val before = previous
    tasks.matching { it.name == "runServerTest$cap" }.configureEach {
        dependsOn(prepare)
        if (before != null) mustRunAfter(before)
    }
    previous = "runServerTest$cap"
    serverTest.configure { dependsOn("runServerTest$cap") }
}
