pluginManagement {
    repositories {
        google()
        mavenCentral()
        gradlePluginPortal()
    }
}

dependencyResolutionManagement {
    repositoriesMode.set(RepositoriesMode.FAIL_ON_PROJECT_REPOS)
    repositories {
        google()
        mavenCentral()
        maven { url = uri("https://jitpack.io") }
    }
}

enableFeaturePreview("TYPESAFE_PROJECT_ACCESSORS")
rootProject.name = "UnetClass"
include(":app")
include(":core")
include(":core:model")
include(":core:datastore")
include(":core:domain")
include(":core:segmentation")
include(":core:ui")
include(":features:inference_details")
include(":features:transparency_settings")
include(":services:segmentation")
