pluginManagement {
  repositories {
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

plugins { id("org.gradle.toolchains.foojay-resolver-convention") version "1.0.0" }

dependencyResolutionManagement {
  repositoriesMode.set(RepositoriesMode.FAIL_ON_PROJECT_REPOS)
  repositories {
    google()
    mavenCentral()
    ivy {
      name = "mpvlibGitHubReleases"
      url = uri("https://github.com/Riteshp2001/mpvlibAndroid/releases/download")
      patternLayout {
        artifact("v[revision]/[artifact]-[revision].[ext]")
      }
      metadataSources {
        artifact()
      }
      content {
        includeGroup("app.gyrolet.mpvlib")
      }
    }
  }
}

rootProject.name = "KuroStream"

include(":app")
