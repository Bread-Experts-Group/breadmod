@file:Suppress("ImplicitThis", "UnstableApiUsage")

pluginManagement {
	repositories {
		mavenLocal()
		gradlePluginPortal()
		maven {
			name = "NeoForge Releases"
			url = uri("https://maven.neoforged.net/releases")
		}
	}
}

plugins {
	id("org.gradle.toolchains.foojay-resolver-convention") version "1.0.0"
}