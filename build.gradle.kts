plugins {
    application
}

group = "ru.itmo.nemat"
version = "1.0-SNAPSHOT"

repositories {
    mavenCentral()
    maven {
        url = uri("https://jitpack.io")
        content { includeModule("com.github.bhlangonijr", "chesslib") }
    }
}

application {
    mainClass.set("Main")
}

tasks.register<JavaExec>("benchmark") {
    group = "application"
    description = "Benchmark complete game analysis with warmups, repeated runs and optional CSV export"
    classpath = sourceSets.main.get().runtimeClasspath
    mainClass.set("ru.itmo.nemat.chessforge.benchmark.BenchmarkRunner")
}

tasks.withType<JavaCompile>().configureEach {
    options.encoding = "UTF-8"
    options.release.set(17)
}

val mockitoVersion = "5.23.0"
val mockitoAgent by configurations.creating {
    isCanBeConsumed = false
    isTransitive = false
}

dependencies {
    implementation("com.github.bhlangonijr:chesslib:1.3.7")

    testImplementation(platform("org.junit:junit-bom:5.13.4"))
    testImplementation("org.junit.jupiter:junit-jupiter")
    testImplementation("org.mockito:mockito-junit-jupiter:$mockitoVersion")
    mockitoAgent("org.mockito:mockito-core:$mockitoVersion")
    testImplementation("org.assertj:assertj-core:3.27.7")
    testImplementation("org.awaitility:awaitility:4.3.0")
    testRuntimeOnly("org.junit.platform:junit-platform-launcher")
}

tasks.test {
    useJUnitPlatform()
    jvmArgs("-javaagent:${mockitoAgent.singleFile.absolutePath}")
    inputs.property("stockfishPath", providers.environmentVariable("STOCKFISH_PATH").orElse(""))
}
