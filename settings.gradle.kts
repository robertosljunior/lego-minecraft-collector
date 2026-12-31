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
    }
}

rootProject.name = "lego-minecraft-collector"

include(":core")

// Sem SDK Android instalado, use -PsomenteCore=true para compilar e testar apenas o domínio na JVM.
val somenteCore = providers.gradleProperty("somenteCore").map { it.toBoolean() }.getOrElse(false)
if (!somenteCore) {
    include(":app")
}
