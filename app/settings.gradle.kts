pluginManagement {
    repositories {
        // اگر به رجیستری‌های خارجی دسترسی ناپایدار است، این‌جا میرور داخلی را اضافه کنید (spec §8)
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
        google()
        mavenCentral()
    }
}

rootProject.name = "KhajenasirMan"
include(":app")

// ماژول‌های آینده (فعلاً کد در :app است؛ پکیج‌ها از همین حالا با مرز ماژول‌ها هم‌خوان‌اند):
// include(":core:designsystem", ":core:model", ":core:network", ":core:database", ":core:sync")
// include(":feature:users", ":feature:education", ":feature:comms", ":feature:security", ":feature:settings", ":feature:reports")
