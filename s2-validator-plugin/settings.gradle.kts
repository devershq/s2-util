rootProject.name = "s2-validator-plugin"

pluginManagement {
    // pluginManagement 블록 평가 시점에 사용자 홈의 gradle.properties 를 읽어올 수 없어 직접 읽어온다.
    val globalProperties = java.util.Properties()
    val globalFile = java.io.File(gradle.gradleUserHomeDir, "gradle.properties")
    if (globalFile.exists()) {
        globalFile.inputStream().use { stream ->
            globalProperties.load(stream)
        }
    }

    repositories {
        mavenCentral()
        gradlePluginPortal()
        mavenLocal()
        // 스냅샷(-SNAPSHOT)은 Central 의 따로 있는 저장소에서 받는다 (토큰 없음, 90일 뒤 지워짐)
        maven("https://central.sonatype.com/repository/maven-snapshots/") {
            mavenContent {
                snapshotsOnly()
                includeGroupByRegex("io\\.github\\.devers2(\\..+)?")
            }
        }
        // Maven Central·Plugin Portal 에 없는 devers2 플러그인 버전(예: GitHub Packages 에만 올린 s2-build-support)을 받는다 — 맨 뒤에 두고
        // devers2 묶음만 찾는다(인증 실패는 다음 저장소로 넘어가지 않고 빌드를 멈추므로). 인증: gpr.user / gpr.key(read:packages)
        // 또는 환경 변수 GITHUB_ACTOR / GITHUB_TOKEN(CI 는 PACKAGES_READ_TOKEN) — build.gradle.kts 의 s2Packages 와 같다
        maven("https://maven.pkg.github.com/devershq/packages") {
            name = "s2Packages"
            credentials {
                username = globalProperties.getProperty("gpr.user") ?: System.getenv("GITHUB_ACTOR")
                password = globalProperties.getProperty("gpr.key") ?: System.getenv("GITHUB_TOKEN")
            }
            content { includeGroupByRegex("io\\.github\\.devers2(\\..+)?") }
        }
    }
}

plugins {
    // 툴체인 JDK(21)가 없으면 자동으로 받는다(상위 빌드 settings.gradle.kts 와 같음)
    id("org.gradle.toolchains.foojay-resolver-convention") version "1.0.0"
}

dependencyResolutionManagement {
    repositories {
        mavenCentral()
        gradlePluginPortal()
        mavenLocal()
    }
    versionCatalogs {
        create("libs") {
            from(files("../gradle/libs.versions.toml"))
        }
    }
}

// 로컬 개발: 옆 폴더의 s2-build-support 소스가 있으면 배포본 대신 사용 (배포본으로만 확인: -Ps2.localBuilds=false, 상위 빌드와 같은 스위치)
val useLocalBuilds = providers.gradleProperty("s2.localBuilds").orNull != "false"
val s2BuildSupportDir = file("../../s2-build-support")
if (useLocalBuilds && s2BuildSupportDir.exists()) {
    includeBuild(s2BuildSupportDir)
}
