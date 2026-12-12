pluginManagement {
  repositories {
    google {
      content {
        includeGroupByRegex("androidx.*")
        includeGroupByRegex("com\\.android.*")
        includeGroupByRegex("com\\.google.*")
      }
    }
    mavenCentral()
    gradlePluginPortal()
  }
}

dependencyResolutionManagement {
  repositoriesMode.set(RepositoriesMode.FAIL_ON_PROJECT_REPOS)
  repositories {
    google {
      content {
        includeGroupByRegex("androidx.*")
        includeGroupByRegex("com\\.android.*")
        includeGroupByRegex("com\\.google.*")
      }
    }
    mavenCentral()
  }
}

plugins {
  id("org.gradle.toolchains.foojay-resolver-convention") version "1.0.0"
}

rootProject.name = "TopikMock"

include(":app")
includeBuild("../shared/android-core") {
    dependencySubstitution {
        substitute(module("dev.sghar.android:core")).using(project(":core"))
        substitute(module("dev.sghar.android:core-ui")).using(project(":core-ui"))
        substitute(module("dev.sghar.android:core-testing")).using(project(":core-testing"))
    }
}
