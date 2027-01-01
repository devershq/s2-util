/**
 * S2Util Library
 *
 * Copyright 2020 - 2027 devers2 (이승수, Daejeon, Korea)
 * Contact: eseungsu.dev@gmail.com
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *     http://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 *
 * For more information, please see the LICENSE file in the root directory.
 */

/*
 * [배포 / Publishing]
 * 이 모듈(s2-validator-plugin)은 루트 s2-util 과 독립된 별도 Gradle 빌드(Composite Build)입니다.
 * 루트의 command-palette는 includeBuild 를 모듈로 인식하지 않으므로,
 * 반드시 이 디렉터리(s2-validator-plugin/)에서 직접 배포해야 합니다.
 *
 * ▶ command-palette 사용 시:
 *     s2-validator-plugin/ 디렉터리에서 command-palette → "Maven 중앙 저장소 배포" 선택
 *
 * ▶ 직접 실행 시 (루트 s2-util 기준) — 되돌릴 수 없는 Central 배포가 섞이지 않도록 그냥 `publish` 는 막는다:
 *     $ ./gradlew -p s2-validator-plugin publishToGitHubPackages    GitHub Packages(devershq/packages, 비공개 — 지울 수 있음)
 *     $ ./gradlew -p s2-validator-plugin publishToMavenCentral      Maven Central
 *   스냅샷(-SNAPSHOT)은 develop 에서만, 정식 번호는 main 에서만 올라간다(루트와 같음).
 *   (태스크 이름에 "Central" 이 있어야 S2BuildUtils 가 Maven Central 배포로 보고 소스 JAR 을 만든다)
 *   GitHub Packages 에서 받으려면 쓰는 쪽 pluginManagement.repositories 에 https://maven.pkg.github.com/devershq/packages(인증)를 더한다.
 *
 * ※ 버전은 libs.versions.toml 의 [versions] 섹션에서 "s2-validator-plugin" 키로 관리됩니다.
 *    이 build.gradle.kts 에서 version 을 변경하면 S2BuildUtils.syncVersionToCatalog 에 의해
 *    libs.versions.toml 의 버전이 자동으로 동기화됩니다.
 */


import io.github.devers2.buildsupport.S2BuildUtils
import org.gradle.api.tasks.bundling.Jar
import org.gradle.plugin.devel.GradlePluginDevelopmentExtension

plugins {
    `java-gradle-plugin`
    `maven-publish`
    signing
    // Declare with the catalog version so a fresh clone without ../../s2-build-support resolves it from Maven Central. | 버전 카탈로그의 버전으로 선언하여 ../../s2-build-support 가 없는 새 클론에서도 Maven Central 에서 받도록 함
    alias(libs.plugins.s2.build.support)
}

// 2. 중앙 저장소 배포 플러그인 메타데이터 설정
configure<GradlePluginDevelopmentExtension> {
    plugins {
        create("s2Validator") {
            id = "io.github.devers2.validator"
            implementationClass = "io.github.devers2.validator.plugin.S2ValidatorPlugin"
            displayName = "S2 Validator Field Checker"
            description = "Static analysis plugin for S2Validator field name validation"
        }
    }
}

group = "io.github.devers2"
version = "2.4.0-SNAPSHOT"

// 원격 저장소에 스냅샷(-SNAPSHOT)은 develop 에서만, 정식 번호는 커밋을 마친 main 에서만 올린다 — 어긋나면 S2BuildUtils 가 배포를 막는다
extra["snapshotBranch"] = "develop"
extra["releaseBranch"] = "main"

// 빌드 시 루트 gradle/libs.versions.toml의 s2-validator-plugin 버전 자동 동기화
S2BuildUtils.syncVersionToCatalog(project, "s2-validator-plugin", version.toString())

/*
 * [추가 소스 목록]
 * dynamicSourceInfoMap에 정의된 기능 키(예: 'licensesInfo')를 추가하여 관련된 소스 파일 및 라이브러리 의존성을 빌드에 자동으로 포함시킬 수 있다.
 */
extra["activeFeatures"] = setOf("licensesInfo")

/**
 * [동적 기능 소스 정보 (Feature Toggles)]
 * - 특정 기능(Feature)에 포함될 소스 파일과 라이선스 정보 정의
 */
extra["dynamicSourceInfoMap"] = mapOf(
    "licensesInfo" to mapOf(
        "licenses" to listOf(
            "README.md",
            "README.ko.md",
            "LICENSE",
            "licenses/LICENSE-APACHE-2.0",
            "licenses/NOTICE"
        )
    )
)

/**
 * [패키징 제외 설정]
 * S2BuildUtils.configureProject()에서 패키징 설정(JAR/Shadow JAR)을 건너뛰도록 설정
 * Gradle 플러그인 프로젝트는 자체 패키징 규칙을 사용하므로 표준 패키징 로직 제외
 */
extra["skipPackaging"] = true

base {
    archivesName.set("s2-validator-plugin")
}

/**
 * 의존성 저장소 — Maven Central 을 먼저 찾고, 없을 때만 GitHub Packages(devershq/packages)에서 찾는다.
 * s2-core 처럼 Central 에 올리기 전 버전을 GitHub Packages 에만 올려 둔 경우에도 받게 하기 위함.
 * Central 이 먼저라 Central 에 있는 버전은 토큰 없이 받는다(인증 실패는 다음 저장소로 넘어가지 않고 빌드를 멈추므로 순서가 중요).
 * 인증: gpr.user / gpr.key(read:packages) 또는 환경 변수 GITHUB_ACTOR / GITHUB_TOKEN(CI). devers2 묶음만 여기서 찾는다.
 * CI 는 GITHUB_TOKEN 에 비밀값 PACKAGES_READ_TOKEN(classic, read:packages 만)을 넣는다 — Actions 기본 GITHUB_TOKEN 은
 * 다른 저장소(devershq/packages)의 Maven 패키지를 읽지 못한다. 공개 저장소는 조직 비밀값, 비공개 저장소는 저장소 비밀값.
 */
fun RepositoryHandler.s2DependencyRepositories() {
    mavenCentral()
    // 스냅샷(-SNAPSHOT)은 Central 의 따로 있는 저장소에서 받는다 (토큰 없음, 90일 뒤 지워짐)
    maven("https://central.sonatype.com/repository/maven-snapshots/") {
        mavenContent {
            snapshotsOnly()
            includeGroupByRegex("io\\.github\\.devers2(\\..+)?")
        }
    }
    maven("https://maven.pkg.github.com/devershq/packages") {
        name = "s2Packages"
        credentials {
            username = providers.gradleProperty("gpr.user").orElse(providers.environmentVariable("GITHUB_ACTOR")).orNull
            password = providers.gradleProperty("gpr.key").orElse(providers.environmentVariable("GITHUB_TOKEN")).orNull
        }
        content { includeGroupByRegex("io\\.github\\.devers2(\\..+)?") }
    }
}

repositories {
    s2DependencyRepositories()
    gradlePluginPortal()
}

// 툴체인(javaVersion)과 Javadoc/Sources JAR 설정. 이 프로젝트는 pluginMaven/marker라는 자체
// Publication 체계를 쓰기 때문에 S2BuildUtils.configureLibraryPublishing()(mavenJava 전용) 대신
// 필요한 두 조각만 개별 호출한다.
// 이 빌드는 독립 빌드라 s2-util 루트의 javaVersion·releaseCompatibility 를 물려받지 못한다. 정하지 않으면 Gradle 을 띄운 JDK 버전으로
// 컴파일되어(2.3.0 은 Java 25 용) 그보다 낮은 JDK 에서 플러그인을 적용할 수 없으므로, 루트와 같은 값을 여기에도 둔다.
extra["javaVersion"] = JavaVersion.VERSION_21
extra["releaseCompatibility"] = JavaVersion.VERSION_17
S2BuildUtils.configureJavaCompatibility(project)
S2BuildUtils.configurePublishArtifacts(project)
S2BuildUtils.configureTestDefaults(project)

// 저작권 연도 업데이트 (수정이 필요한 경우에만 파일 IO 발생)
S2BuildUtils.updateCopyright(project, arrayOf("src/main/java", "README.md", "README.ko.md", "build.gradle.kts"))

// RuleTypeSyncTest 가 읽는 s2-validator 소스 — 바뀌면 시험을 다시 돌린다
tasks.test {
    inputs.files(listOf("S2RuleType", "S2Operator").map { "../s2-validator/src/main/java/io/github/devers2/s2util/validation/$it.java" })
        .withPropertyName("ruleTypeSources").withPathSensitivity(PathSensitivity.NONE)
    // 시험 실행 JDK 지정(루트 build.gradle.kts 의 s2.testJavaVersion 과 같다) — TestKit 이 띄우는 Gradle 도 그 JDK 로 돈다
    providers.gradleProperty("s2.testJavaVersion").orNull?.let { testJavaVersion ->
        javaLauncher.set(javaToolchains.launcherFor { languageVersion.set(JavaLanguageVersion.of(testJavaVersion)) })
        doFirst { logger.lifecycle("[s2.testJavaVersion] Test JDK: ${javaLauncher.get().metadata.languageVersion}") }
    }
}

// 4. Gradle Module Metadata 생성 비활성화 (Maven Central 배포 오류 방지)
tasks.withType<GenerateModuleMetadata>().configureEach {
    enabled = false
}

dependencies {
    implementation(gradleApi())

    // JavaParser for AST-based source code analysis
    implementation(libs.javaparser.core)

    // Test dependencies
    testImplementation(libs.junit.jupiter)
    testRuntimeOnly(libs.junit.platform.launcher)
    testImplementation(gradleApi())
    testImplementation(gradleTestKit())
}

/**
 * [라이선스 파일 자동 포함]
 * skipPackaging = true 설정 시 S2BuildUtils의 자동 패키징 로직이 동작하지 않으므로,
 * activeFeatures와 dynamicSourceInfoMap에 정의된 라이선스 파일들을 수동으로 jar 태스크에 주입한다.
 */
project.afterEvaluate {
    @Suppress("UNCHECKED_CAST")
    val activeFeaturesLocal = extra["activeFeatures"] as Set<String>

    @Suppress("UNCHECKED_CAST")
    val dynamicSourceInfoMapLocal = extra["dynamicSourceInfoMap"] as Map<String, Map<String, Any>>

    val extraFiles = mutableSetOf<String>()

    // 1. activeFeatures에 선언된 기능들의 라이선스 정보 수집
    activeFeaturesLocal.forEach { feature ->
        val info = dynamicSourceInfoMapLocal[feature]
        @Suppress("UNCHECKED_CAST")
        val licenses = info?.get("licenses") as? List<String>
        if (licenses != null) {
            extraFiles.addAll(licenses)
        }
    }

    // 2. 수집된 파일들을 JAR에 포함 (S2BuildUtils의 검증된 로직 재사용)
    if (extraFiles.isNotEmpty()) {
        val jarTask = tasks.named<Jar>("jar").get()
        S2BuildUtils.includeExtraFiles(jarTask, project, extraFiles)
    }

    // 3. Gradle 플러그인 publication의 groupId와 artifactId 통일
    publishing.publications.forEach { pub ->
        if (pub.name in listOf("pluginMaven", "s2ValidatorPluginMarkerMaven")) {
            (pub as MavenPublication).groupId = "io.github.devers2"
            pub.artifactId = "s2-validator-plugin"
        }
    }
}

publishing {
    publications {
        // java-gradle-plugin이 'pluginMaven' publication을 (afterEvaluate 등) 지연 생성하므로
        // named(...)로 즉시 조회하지 않고, 생성되는 시점에 안전하게 구성되도록 configureEach를 사용한다.
        withType<MavenPublication>().configureEach {
            if (name == "pluginMaven") {
                groupId = "io.github.devers2"
                artifactId = "s2-validator-plugin"
                // POM의 라이선스/개발자/SCM 등 공통 메타데이터는 S2BuildUtils.applyStandardPom이 채워준다.
                S2BuildUtils.applyStandardPom(
                    this,
                    "S2 Validator Gradle Plugin",
                    "Static analysis plugin for S2Validator field name validation",
                    "https://github.com/devershq/s2-util"
                )
            }
        }
    }
}

// 배포 리포지토리 설정 (S2BuildUtils 공통 로직 재사용 - CentralPortal 등록 + 서명 필수화까지 자동 처리됨.
// .all()로 반응형 서명을 적용하므로, 아래 s2ValidatorPluginMarkerMaven처럼 나중에 등록되는 Publication도 서명 대상에 포함됨)
S2BuildUtils.configureCentralPortalRepository(project)

// Central Portal은 개별 파일 PUT 요청(404 에러 발생)을 지원하지 않고 Zip 번들 업로드만 지원하므로,
// PublishToMavenRepository 태스크를 Zip 번들 생성 및 업로드 로직으로 가로채는(Hijack) 핸들러를 등록
S2BuildUtils.configureCentralPortalPublishing(project)

// GitHub Packages(devershq/packages — s2-util·s2-kit 과 같은 공용 비공개 저장소)
S2BuildUtils.configureGitHubPackagesRepository(project, "devershq", "packages")

// --------------------------------------------------------------------------------------
// [배포 대상 고르기] — 맨 위 "배포" 주석 참고 (s2-build-support 와 같은 방식)
// --------------------------------------------------------------------------------------
tasks.register("publishToGitHubPackages") {
    group = "publishing"
    description = "Publishes to GitHub Packages (devershq/packages) | GitHub Packages(devershq/packages)에 배포"
    dependsOn("publishAllPublicationsToS2-packagesRepository")
}

tasks.register("publishToMavenCentral") {
    group = "publishing"
    description = "Uploads to the Maven Central Portal | Maven Central Portal 에 업로드"
    dependsOn("publishAllPublicationsToCentralPortalRepository")
}

// A bare `publish` would go to both places at once | 그냥 publish 는 두 곳에 동시에 배포되므로 막는다
gradle.taskGraph.whenReady {
    val repos = allTasks.filterIsInstance<PublishToMavenRepository>().mapNotNull { it.repository?.name }.toSet()
    if ("CentralPortal" in repos && "s2-packages" in repos && findProperty("publishAll")?.toString() != "true") {
        throw GradleException(
            "배포 대상을 골라 주세요: publishToGitHubPackages 또는 publishToMavenCentral (두 곳 모두: publish -PpublishAll=true) | " +
                "Choose a target: publishToGitHubPackages or publishToMavenCentral (both: publish -PpublishAll=true)"
        )
    }
}

// Marker Artifact에 대한 메타데이터 설정 (이미 존재하는 Publication 설정)
project.afterEvaluate {
    publishing.publications.named<MavenPublication>("s2ValidatorPluginMarkerMaven") {
        // Gradle Plugin Marker Artifact 관례에 맞게 강제 설정
        groupId = "io.github.devers2.validator"
        artifactId = "io.github.devers2.validator.gradle.plugin"

        // POM의 라이선스/개발자/SCM 등 공통 메타데이터는 S2BuildUtils.applyStandardPom이 채워준다.
        S2BuildUtils.applyStandardPom(
            this,
            "S2 Validator Gradle Plugin Marker",
            "Marker for S2 Validator Gradle Plugin",
            "https://github.com/devershq/s2-util"
        )
    }
}
