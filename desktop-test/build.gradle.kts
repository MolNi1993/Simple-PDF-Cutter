// Desktop-Prüfprogramm: übersetzt den plattformunabhängigen Kern der App (core/*.kt)
// mit Apache PDFBox statt PDFBox-Android und rastert die Seiten mit Java2D.
plugins {
    kotlin("jvm") version "2.1.21"
    application
}
kotlin { jvmToolchain(21) }
dependencies {
    implementation("org.apache.pdfbox:pdfbox:2.0.27")
}
val coreSrc = file("../app/src/main/java/app/pdfcutter/core")
val genDir = layout.buildDirectory.dir("generated/core")
val copyCore by tasks.registering(Copy::class) {
    from(coreSrc)
    into(genDir)
    filter { line: String -> line.replace("com.tom_roush.pdfbox", "org.apache.pdfbox") }
}
sourceSets["main"].kotlin.srcDir(genDir)
tasks.named("compileKotlin") { dependsOn(copyCore) }
application { mainClass.set("DesktopTestKt") }
