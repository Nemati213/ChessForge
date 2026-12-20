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

tasks.withType<JavaCompile>().configureEach {
    options.encoding = "UTF-8"
    options.release.set(17)
}

dependencies {
    implementation("com.github.bhlangonijr:chesslib:1.3.7")

    testImplementation(platform("org.junit:junit-bom:5.10.0"))
    testImplementation("org.junit.jupiter:junit-jupiter")
    testRuntimeOnly("org.junit.platform:junit-platform-launcher")
}

tasks.test {
    useJUnitPlatform()
    inputs.property("stockfishPath", providers.environmentVariable("STOCKFISH_PATH").orElse(""))
}
