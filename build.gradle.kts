plugins {
    id("net.fabricmc.fabric-loom") version "1.14-SNAPSHOT"
    `maven-publish`
}

group = "dev.lumenmc"
version = "${property("mod.version")}+${property("deps.minecraft")}"
base.archivesName = "lumenmirror"

dependencies {
    minecraft("com.mojang:minecraft:${property("deps.minecraft")}")
    implementation("net.fabricmc:fabric-loader:${property("deps.fabric_loader")}")
    implementation("net.fabricmc.fabric-api:fabric-api:${property("deps.fabric_api")}")
    // LumenUI: shared GUI library (client only). Release jar in libs/, not committed; see README.
    compileOnly(files("libs/lumenui-${property("deps.lumenui")}+${property("deps.minecraft")}.jar"))
    // SlayCraft Server (optional, server only): the write API for saving places. References live in one isolated class.
    compileOnly(files("libs/slaycraft-server-1.10.0+26.3.jar"))
    runtimeOnly(files("libs/lumenui-${property("deps.lumenui")}+${property("deps.minecraft")}.jar"))
    testImplementation(files("libs/slaycraft-server-1.10.0+26.3.jar"))
    testImplementation(platform("org.junit:junit-bom:5.11.4"))
    testImplementation("org.junit.jupiter:junit-jupiter")
    testRuntimeOnly("org.junit.platform:junit-platform-launcher")
}

tasks.test { useJUnitPlatform() }

fabricApi {
    configureTests {
        createSourceSet = true
        modId = "lumenmirror-gametest"
        enableGameTests = false
        enableClientGameTests = false
        eula = true
        clearRunDirectory = true
    }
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

loom {
    runs {
        create("serverTest") {
            server()
            name = "Server test"
            runDir = "build/servertest-run"
            source(sourceSets["gametest"])
            property("lumenmirror.servertest", "true")
            ideConfigGenerated(false)
        }
    }
}

// Headless dedicated-server test: real tick loop, exits non-zero on failure.
tasks.register("prepareServerTest") {
    val dir = layout.buildDirectory.dir("servertest-run")
    doFirst {
        val d = dir.get().asFile
        d.mkdirs()
        File(d, "eula.txt").writeText("eula=true\n")
        File(d, "server.properties").writeText(
            "online-mode=false\nlevel-type=minecraft\\:flat\nspawn-protection=0\nview-distance=4\n" +
            "simulation-distance=4\nspawn-monsters=false\nspawn-animals=false\ngenerate-structures=false\n" +
            "level-name=world\nmax-tick-time=-1\nserver-port=${findProperty("testPort") ?: 25565}\n")
        File(d, "world").deleteRecursively()
        File(d, "config").deleteRecursively()
    }
}
tasks.matching { it.name == "runServerTest" }.configureEach { dependsOn("prepareServerTest") }
