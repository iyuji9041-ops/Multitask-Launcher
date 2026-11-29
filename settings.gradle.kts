pluginManagement {
    repositories {
        val localMaven = file("/root/maven/localMvnRepository")
        if (localMaven.exists()) {
            maven { url = uri(localMaven) }
        }
        google {
            content {
                includeGroupByRegex("com\\.android.*")
                includeGroupByRegex("com\\.google.*")
                includeGroupByRegex("androidx.*")
            }
        }
        mavenCentral()
        gradlePluginPortal()
    }
}
dependencyResolutionManagement {
    repositoriesMode.set(RepositoriesMode.FAIL_ON_PROJECT_REPOS)
    repositories {
        val localMaven = file("/root/maven/localMvnRepository")
        if (localMaven.exists()) {
            maven { url = uri(localMaven) }
        }
        google()
        mavenCentral()
    }
}

rootProject.name = "MultitaskLauncher"
