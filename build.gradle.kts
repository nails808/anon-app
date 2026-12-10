// Top-level build file. Plugins declared in settings.gradle.kts (apply false).
tasks.register("clean", Delete::class) {
    delete(rootProject.layout.buildDirectory)
}
