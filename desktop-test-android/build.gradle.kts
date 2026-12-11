// Gegenprobe: dieselben Kernklassen (core/*.kt) mit der in der APK enthaltenen Bibliothek
// PDFBox-Android 2.0.27.0 auf der JVM ausführen (android.jar als Stub, ANDROID_HOME nötig).
// Aufruf: gradle installDist && build/install/.../bin/pdfcutter-desktop-test-android <ein.pdf> <plan.tsv> <aus.pdf>
// Die plan.tsv erzeugt das Programm in ../desktop-test.
plugins { kotlin("jvm") version "2.1.21"; application }
kotlin { jvmToolchain(21) }
val aar by configurations.creating
val sdk = System.getenv("ANDROID_HOME") ?: error("ANDROID_HOME nicht gesetzt")
val extractAar by tasks.registering(Copy::class) {
    from({ zipTree(aar.singleFile) }) { include("classes.jar") }
    into(layout.buildDirectory.dir("aar"))
}
dependencies {
    aar("com.tom-roush:pdfbox-android:2.0.27.0@aar")
    implementation(files(layout.buildDirectory.file("aar/classes.jar")))
    implementation("org.bouncycastle:bcprov-jdk15to18:1.72")
    implementation("org.bouncycastle:bcpkix-jdk15to18:1.72")
    implementation(files("$sdk/platforms/android-35/android.jar"))
}
sourceSets["main"].kotlin.srcDir("../app/src/main/java/app/pdfcutter/core")
tasks.named("compileKotlin") { dependsOn(extractAar) }
application { mainClass.set("LibTestKt") }
