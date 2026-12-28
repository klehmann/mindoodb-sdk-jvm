plugins {
    kotlin("jvm")
    kotlin("plugin.serialization")
    kotlin("plugin.compose")
    id("org.jetbrains.compose")
}
dependencies {
    implementation("de.mindoo:mindoodb-jvm:0.0.6")
    implementation(compose.desktop.currentOs)
    implementation("org.jetbrains.compose.material3:material3:1.9.0")
    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-swing:1.10.2")
    testImplementation("junit:junit:4.13.2")
    testImplementation("org.jetbrains.compose.ui:ui-test-junit4:1.12.1")
}
compose.desktop { application {
    mainClass = "de.mindoo.notes.MainKt"
    jvmArgs("--enable-native-access=ALL-UNNAMED")
} }
