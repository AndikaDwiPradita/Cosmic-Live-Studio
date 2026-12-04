buildscript {
    repositories {
        google()
        mavenCentral()
        gradlePluginPortal()
    }
    dependencies {
        classpath("com.android.tools.build:gradle:8.3.2")
        classpath("org.jetbrains.kotlin:kotlin-gradle-plugin:1.9.22")
    }
}

plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
}

tasks.register("clean", Delete::class) {
    delete(rootProject.buildDir)
}
