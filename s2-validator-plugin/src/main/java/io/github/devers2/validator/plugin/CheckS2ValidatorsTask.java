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
package io.github.devers2.validator.plugin;

import java.io.File;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;
import java.util.stream.Stream;

import com.github.javaparser.JavaParser;
import com.github.javaparser.ast.type.Type;

import org.gradle.api.DefaultTask;
import org.gradle.api.Project;
import org.gradle.api.file.ConfigurableFileCollection;
import org.gradle.api.file.DirectoryProperty;
import org.gradle.api.file.RegularFileProperty;
import org.gradle.api.provider.ListProperty;
import org.gradle.api.tasks.CacheableTask;
import org.gradle.api.tasks.IgnoreEmptyDirectories;
import org.gradle.api.tasks.InputFiles;
import org.gradle.api.tasks.Internal;
import org.gradle.api.tasks.OutputFile;
import org.gradle.api.tasks.PathSensitive;
import org.gradle.api.tasks.PathSensitivity;
import org.gradle.api.tasks.TaskAction;

/**
 * Gradle Task that performs static analysis on source code to validate {@code S2Validator} field names
 * and chaining completeness.
 * <p>
 * This task uses JavaParser to analyze the AST (Abstract Syntax Tree) of source code.
 * It identifies {@code .field("fieldName")} call patterns and verifies if the specified
 * field actually exists in the target DTO class. Additionally, it detects incomplete
 * validator chains where terminal methods ({@code .validate()} / {@code .build()}) are missing.
 * </p>
 *
 * <p>
 * <b>[한국어 설명]</b>
 * </p>
 * 소스 코드를 정적 분석하여 {@code S2Validator}의 필드명 유효성과 체이닝 완결성을 검증하는 Gradle Task입니다.
 * <p>
 * JavaParser를 사용하여 소스 코드의 AST(Abstract Syntax Tree)를 분석하고,
 * {@code .field("fieldName")} 호출 패턴을 찾아 대상 DTO 클래스에 해당 필드가
 * 실제로 존재하는지 확인합니다. 또한 종단 메서드({@code .validate()} / {@code .build()})가
 * 누락된 불완전 체이닝을 감지하여 빌드를 실패시킵니다.
 * </p>
 *
 * <b>Key Features (주요 특징)</b>
 * <ul>
 * <li><b>Target Type Inference:</b> Uses the explicit type argument ({@code S2Validator.<Dto>builder()}) or the declared type of the {@code of(dto)} argument; skips {@code ?}, {@code Object}, JDK types ({@code Map}) and unknown types. | 명시적 타입 인자 또는 {@code of(dto)} 인자의 선언 타입으로 대상 추론. {@code ?}, {@code Object}, JDK 타입({@code Map}), 알 수 없는 타입은 생략</li>
 * <li><b>Incremental &amp; Cacheable:</b> Inputs are the {@code src/main/java} trees of all projects; the task is UP-TO-DATE or restored from the build cache when they are unchanged. | 모든 프로젝트의 {@code src/main/java}가 입력이며, 바뀌지 않으면 UP-TO-DATE 또는 빌드 캐시에서 복원</li>
 * <li><b>Inheritance Support:</b> Includes fields from parent classes in the validation. | 상속받은 부모 클래스의 필드까지 포함하여 검증</li>
 * <li><b>Multi-Project Support:</b> Searches for DTOs across all subprojects within the root project. | 멀티 프로젝트 환경 지원</li>
 * <li><b>Performance Optimization:</b> Caches analyzed DTO field information for faster subsequent checks. | DTO 필드 정보 캐싱을 통한 성능 최적화</li>
 * <li><b>Chaining Completeness Check:</b> Detects incomplete validator chains (e.g. missing terminal {@code .validate()} or {@code .build()}) and fails the build. | 종단 메서드({@code .validate()}/{@code .build()}) 누락 등 불완전 체이닝을 감지하여 빌드 실패 처리</li>
 * </ul>
 *
 * @author devers2
 * @version 1.5
 * @since 1.0
 */
@CacheableTask
public abstract class CheckS2ValidatorsTask extends DefaultTask {

    // ANSI 제어 문자를 사용한 로그 색상 정의
    static final String ANSI_RESET = "\u001B[0m";
    private static final String ANSI_RED = "\u001B[31m";
    static final String ANSI_GREEN = "\u001B[32m";
    private static final String ANSI_YELLOW = "\u001B[33m";
    private static final String ANSI_CYAN = "\u001B[36m";
    private static final String ANSI_BOLD = "\u001B[1m";

    /**
     * Constructs a new {@code CheckS2ValidatorsTask} and sets the Gradle task group and description.
     *
     * <p>
     * <b>[한국어 설명]</b>
     * </p>
     * {@code CheckS2ValidatorsTask} 객체를 생성하고 Gradle 태스크 그룹 및 설명을 설정합니다.
     */
    public CheckS2ValidatorsTask() {
        setGroup("verification");
        setDescription("소스 코드를 정적 분석하여 S2Validator 필드명 유효성을 검증합니다.");

        // Capture project paths at configuration time; Project must not be accessed in @TaskAction under the configuration cache. | configuration cache 에서는 @TaskAction 안에서 Project 에 접근할 수 없으므로 프로젝트 경로를 설정 시점에 수집
        Project project = getProject();
        getProjectDirectory().convention(project.getLayout().getProjectDirectory());
        getSourceRoots().convention(project.provider(() -> project.getRootProject().getAllprojects().stream()
                .map(p -> p.file("src/main/java"))
                .collect(Collectors.toList())));
        // Every scanned tree is an input: checked files and DTO lookups across projects. | 스캔하는 모든 트리가 입력: 검사 대상 파일과 프로젝트 간 DTO 조회
        getSourceFiles().from(getSourceRoots());
        getCheckedSourceFiles().from(getProjectDirectory().dir("src/main/java"));
        getResultFile().convention(project.getLayout().getBuildDirectory().file("s2-validator/checkS2Validators.txt"));
        // 해석하지 못해 검사하지 못한 파일이 있으면 바뀐 것이 없어도 다시 실행해 그 경고를 매번 보여 준다
        getOutputs().upToDateWhen(task -> !((CheckS2ValidatorsTask) task).lastRunSkippedFiles());
    }

    private static final String NOT_CHECKED = "NOT CHECKED ";

    private boolean lastRunSkippedFiles() {
        Path result = getResultFile().get().getAsFile().toPath();
        if (!Files.isRegularFile(result)) {
            return false;
        }
        try {
            return Files.readAllLines(result, java.nio.charset.StandardCharsets.UTF_8).stream().anyMatch(line -> line.startsWith(NOT_CHECKED));
        } catch (IOException e) {
            return true; // 지난 결과를 모르므로 다시 검사한다
        }
    }

    /**
     * The source trees read by the check, declared as inputs so the task is skipped when nothing changed.
     *
     * <p>
     * <b>[한국어 설명]</b>
     * </p>
     * 검사가 읽는 소스 트리입니다. 입력으로 선언되어 바뀐 것이 없으면 태스크를 건너뜁니다.
     *
     * @return The input source files | 입력 소스 파일
     */
    @InputFiles
    @PathSensitive(PathSensitivity.RELATIVE)
    @IgnoreEmptyDirectories
    public abstract ConfigurableFileCollection getSourceFiles();

    /**
     * The sources of the project being checked. {@link #getSourceFiles()} is the same for every project in the build, so
     * without this input the build cache would answer one project's check with the result of another project.
     *
     * <p>
     * <b>[한국어 설명]</b>
     * </p>
     * 검사 대상 프로젝트의 소스입니다. {@link #getSourceFiles()}는 빌드의 모든 프로젝트에서 같으므로, 이 입력이 없으면 빌드 캐시가 다른
     * 프로젝트의 통과 결과를 돌려줍니다.
     *
     * @return The source files of this project | 이 프로젝트의 소스 파일
     */
    @InputFiles
    @PathSensitive(PathSensitivity.RELATIVE)
    @IgnoreEmptyDirectories
    public abstract ConfigurableFileCollection getCheckedSourceFiles();

    /**
     * Summary of the last successful check; the task output that enables up-to-date checks and the build cache.
     *
     * <p>
     * <b>[한국어 설명]</b>
     * </p>
     * 마지막으로 성공한 검사의 요약입니다. 최신 상태 판정과 빌드 캐시를 가능하게 하는 태스크 출력입니다.
     *
     * @return The result file property | 결과 파일 속성
     */
    @OutputFile
    public abstract RegularFileProperty getResultFile();

    /**
     * The directory of the project being checked; its {@code src/main/java} is scanned.
     *
     * <p>
     * <b>[한국어 설명]</b>
     * </p>
     * 검사 대상 프로젝트 디렉터리이며, 그 아래 {@code src/main/java}를 스캔합니다.
     *
     * @return The project directory property | 프로젝트 디렉터리 속성
     */
    @Internal
    public abstract DirectoryProperty getProjectDirectory();

    /**
     * The {@code src/main/java} directories of all projects in the build, searched to resolve DTO classes.
     *
     * <p>
     * <b>[한국어 설명]</b>
     * </p>
     * DTO 클래스를 찾기 위해 탐색하는 빌드 내 모든 프로젝트의 {@code src/main/java} 디렉터리 목록입니다.
     *
     * @return The source roots property | 소스 루트 목록 속성
     */
    @Internal
    public abstract ListProperty<File> getSourceRoots();

    /** DTO 를 찾을 소스 루트. 모듈마다 전체 이름이 같은 클래스가 있으면 실행 시처럼 검사 대상 모듈의 것을 쓰도록 맨 앞에 둔다 */
    private List<File> ownSourcesFirst() {
        List<File> roots = new java.util.ArrayList<>(getSourceRoots().get());
        File own = getProjectDirectory().dir("src/main/java").get().getAsFile();
        if (roots.remove(own)) {
            roots.add(0, own);
        }
        return roots;
    }

    /**
     * Entry point for the Gradle Task execution.
     * <p>
     * Scans all Java files in the project to identify {@code S2Validator} configuration errors.
     * </p>
     *
     * <p>
     * <b>[한국어 설명]</b>
     * </p>
     * Gradle Task의 실제 실행 진입점입니다.
     * 프로젝트 내의 모든 Java 파일을 스캔하여 {@code S2Validator} 설정 오류를 찾아냅니다.
     *
     * @throws IllegalStateException If any invalid field names or incomplete chaining is found | 유효하지 않은 필드명 또는 불완전한 체이닝이 발견된 경우 빌드 실패
     */
    @TaskAction
    public void checkValidators() {
        getLogger().lifecycle("🔍 소스 코드 정적 분석 시작 (JavaParser)...");
        // Parse with the Java 17 baseline so records and other modern syntax are understood. | record 등 최신 문법을 해석하도록 Java 17 기준으로 파싱

        try {
            File projectDir = getProjectDirectory().get().getAsFile();

            // src/main/java 경로
            File srcDir = new File(projectDir, "src/main/java");
            if (!srcDir.exists()) {
                getLogger().info("ℹ️  src/main/java 디렉토리가 없습니다. 검증 생략.");
                writeResult(0, Map.of(), Map.of(), Map.of(), projectDir);
                return;
            }

            Map<String, List<FieldPathCheck.ValidationError>> errorsByFile = new LinkedHashMap<>();
            Map<String, List<ChainingCheck.ChainingError>> chainingErrorsByFile = new LinkedHashMap<>();
            Map<String, List<BindUsageCheck.BindValidatorWarning>> bindWarningsByFile = new LinkedHashMap<>();
            Map<String, List<CriterionCheck.CriterionIssue>> criterionErrorsByFile = new LinkedHashMap<>();
            Map<String, List<CriterionCheck.CriterionIssue>> criterionWarningsByFile = new LinkedHashMap<>();
            Map<String, String> uncheckedFiles = new LinkedHashMap<>();
            int totalFiles = 0;
            int validatorFiles = 0;

            // 모든 Java 파일 스캔
            try (Stream<Path> paths = Files.walk(srcDir.toPath())) {
                List<Path> javaFiles = paths
                        .filter(path -> path.toString().endsWith(".java"))
                        .collect(Collectors.toList());

                totalFiles = javaFiles.size();

                SourceAnalyzer analyzer = new SourceAnalyzer(ownSourcesFirst(), getLogger());
                for (Path javaFile : javaFiles) {
                    SourceAnalyzer.FileAnalysisResult result = analyzer.analyze(javaFile);
                    if (!result.fieldErrors.isEmpty()) {
                        validatorFiles++;
                        errorsByFile.put(javaFile.toString(), result.fieldErrors);
                    }
                    if (!result.chainingErrors.isEmpty()) {
                        chainingErrorsByFile.put(javaFile.toString(), result.chainingErrors);
                    }
                    if (!result.bindValidatorWarnings.isEmpty()) {
                        bindWarningsByFile.put(javaFile.toString(), result.bindValidatorWarnings);
                    }
                    if (!result.criterionErrors.isEmpty()) {
                        criterionErrorsByFile.put(javaFile.toString(), result.criterionErrors);
                    }
                    if (!result.criterionWarnings.isEmpty()) {
                        criterionWarningsByFile.put(javaFile.toString(), result.criterionWarnings);
                    }
                    if (result.unread != null) {
                        uncheckedFiles.put(javaFile.toString(), result.unread);
                    }
                }
            }

            // 필드명 오류 결과 출력
            if (errorsByFile.isEmpty()) {
                getLogger().lifecycle(
                        ANSI_GREEN + ANSI_BOLD + "✅ [S2Validator Field Check Success] " + ANSI_RESET + "{}개 파일 스캔 완료{}",
                        totalFiles, uncheckedFiles.isEmpty() ? "" : " (해석하지 못해 검사하지 못한 파일 " + uncheckedFiles.size() + "개 제외)");
            } else {
                getLogger().error("");
                getLogger().error(ANSI_RED + ANSI_BOLD + "[S2Validator Field Check Error]" + ANSI_RESET);
                getLogger().error(ANSI_RED + "❌ {}개 파일에서 잘못된 필드명이 발견되었습니다." + ANSI_RESET, validatorFiles);

                errorsByFile.forEach((file, errors) -> {
                    Path relativePath = projectDir.toPath().relativize(Path.of(file));
                    getLogger().error("");
                    getLogger().error("  📄 " + ANSI_BOLD + "{}" + ANSI_RESET, relativePath);
                    errors.forEach(error -> {
                        if (error.problem != null) {
                            getLogger().error("    " + ANSI_YELLOW + "⚠️  Line {}:" + ANSI_RESET + " '{}' (메서드: {}) {}",
                                    error.lineNumber, error.fieldName, error.methodName, error.problem);
                        } else if (error.missingField.equals(error.fieldName)) {
                            getLogger().error("    " + ANSI_YELLOW + "⚠️  Line {}:" + ANSI_RESET + " '{}' (메서드: {}) 필드가 "
                                    + ANSI_CYAN + "{}" + ANSI_RESET + "에 없습니다",
                                    error.lineNumber, error.fieldName, error.methodName, error.targetClass);
                        } else {
                            // A later part of a path: name the part and the class it was looked up in | 경로 뒷부분: 그 부분과 찾은 클래스를 표시
                            getLogger().error("    " + ANSI_YELLOW + "⚠️  Line {}:" + ANSI_RESET + " '{}' (메서드: {})의 '{}' 필드가 "
                                    + ANSI_CYAN + "{}" + ANSI_RESET + "에 없습니다",
                                    error.lineNumber, error.fieldName, error.methodName, error.missingField, error.targetClass);
                        }
                    });
                });
                getLogger().error("");
            }

            // 체이닝 완결성 오류 결과 출력
            if (!chainingErrorsByFile.isEmpty()) {
                int totalChainingErrors = chainingErrorsByFile.values().stream().mapToInt(List::size).sum();
                getLogger().error("");
                getLogger().error(ANSI_RED + ANSI_BOLD + "[S2Validator Chaining Error]" + ANSI_RESET);
                getLogger().error(
                        ANSI_RED + "🚫 {}개 파일에서 종단 메서드 누락으로 인한 '죽은 코드(Dead Code)'가 {}건 발견되었습니다." + ANSI_RESET,
                        chainingErrorsByFile.size(), totalChainingErrors);
                getLogger().error(ANSI_RED + "   체이닝이 완결되지 않으면 검증 로직이 실제로 실행되지 않습니다!" + ANSI_RESET);

                chainingErrorsByFile.forEach((file, chainingErrors) -> {
                    Path relativePath = projectDir.toPath().relativize(Path.of(file));
                    getLogger().error("");
                    getLogger().error("  📄 " + ANSI_BOLD + "{}" + ANSI_RESET, relativePath);
                    chainingErrors.forEach(
                            err -> getLogger().error(
                                    "    " + ANSI_RED + "🚫 Line {}:" + ANSI_RESET
                                            + " S2Validator.{}() 체인이 .{}()로 끝나지 않았습니다 (죽은 코드)",
                                    err.lineNumber, err.starterMethod, err.expectedTerminal));
                });
                getLogger().error("");
            } else {
                getLogger().lifecycle(ANSI_GREEN + ANSI_BOLD + "✅ [S2Validator Chaining Check Success] " + ANSI_RESET
                        + "체이닝 완결성 검사 통과");
            }

            // 규칙 기준값·조건 값 검사 결과 출력 (오류는 빌드 실패, 경고는 계속) | Criterion check results (errors fail the build, warnings do not)
            logCriterionIssues(criterionErrorsByFile, projectDir, true);
            logCriterionIssues(criterionWarningsByFile, projectDir, false);

            // S2BindValidator.bind(...)로 바인딩한 검증기가 validate()/getRulesJson() 없이 버려지는 것으로 의심되는 지점 경고 (빌드는 막지 않음)
            logBindValidatorWarnings(bindWarningsByFile, projectDir);

            boolean hasFatalErrors = !errorsByFile.isEmpty() || !chainingErrorsByFile.isEmpty()
                    || !criterionErrorsByFile.isEmpty();
            if (hasFatalErrors) {
                int fieldErrorCount = errorsByFile.values().stream().mapToInt(List::size).sum();
                int chainingErrorCount = chainingErrorsByFile.values().stream().mapToInt(List::size).sum();
                int criterionErrorCount = criterionErrorsByFile.values().stream().mapToInt(List::size).sum();
                List<String> messages = new ArrayList<>();
                if (fieldErrorCount > 0)
                    messages.add(String.format("%d개의 잘못된 필드명", fieldErrorCount));
                if (chainingErrorCount > 0)
                    messages.add(String.format("%d개의 불완전한 체이닝(Dead Code)", chainingErrorCount));
                if (criterionErrorCount > 0)
                    messages.add(String.format("%d개의 잘못된 규칙 기준값", criterionErrorCount));
                throw new IllegalStateException(
                        String.format("S2Validator 정적 분석 실패: %s 발견되었습니다.", String.join(", ", messages)));
            }

            writeResult(totalFiles, bindWarningsByFile, criterionWarningsByFile, uncheckedFiles, projectDir);

        } catch (IllegalStateException e) {
            throw e;
        } catch (Exception e) {
            getLogger().error("검증 중 오류 발생: {}", e.getMessage(), e);
            throw new RuntimeException("S2Validator 필드명 검증 실패", e);
        }
    }

    /**
     * Writes the result file (task output). Warnings are kept here because an UP-TO-DATE run does not log them again.
     *
     * <p>
     * <b>[한국어 설명]</b>
     * </p>
     * 결과 파일(태스크 출력)을 씁니다. UP-TO-DATE 실행에서는 경고가 다시 출력되지 않으므로 여기에 남깁니다.
     *
     * @param totalFiles              Number of scanned files | 스캔한 파일 수
     * @param warningsByFile          Bind usage warnings by file | 파일별 bind 사용 경고
     * @param criterionWarningsByFile Criterion warnings by file | 파일별 기준값 경고
     * @param uncheckedFiles          Files that could not be parsed and why; the next run reads them back | 해석하지 못한 파일과 까닭. 다음 실행이 다시 읽는다
     * @param projectDir     Project directory for relative paths | 상대 경로 기준 프로젝트 디렉터리
     * @throws java.io.IOException If writing fails | 쓰기 실패 시
     */
    private void writeResult(int totalFiles, Map<String, List<BindUsageCheck.BindValidatorWarning>> warningsByFile,
            Map<String, List<CriterionCheck.CriterionIssue>> criterionWarningsByFile, Map<String, String> uncheckedFiles, File projectDir)
            throws java.io.IOException {
        StringBuilder sb = new StringBuilder("S2Validator check passed: ").append(totalFiles - uncheckedFiles.size()).append(" files\n");
        uncheckedFiles.forEach((file, reason) -> sb.append(NOT_CHECKED)
                .append(projectDir.toPath().relativize(Path.of(file)).toString().replace('\\', '/'))
                .append(" (").append(reason).append(")\n"));
        warningsByFile.forEach((file, warnings) -> warnings.forEach(w -> sb.append("WARN ")
                .append(projectDir.toPath().relativize(Path.of(file)).toString().replace('\\', '/'))
                .append(':').append(w.lineNumber).append(" bind(").append(w.target).append(") - ").append(w.reason)
                .append('\n')));
        criterionWarningsByFile.forEach((file, warnings) -> warnings.forEach(w -> sb.append("WARN ")
                .append(projectDir.toPath().relativize(Path.of(file)).toString().replace('\\', '/'))
                .append(':').append(w.lineNumber).append(' ').append(w.message).append('\n')));
        Path out = getResultFile().get().getAsFile().toPath();
        Files.createDirectories(out.getParent());
        Files.writeString(out, sb.toString(), java.nio.charset.StandardCharsets.UTF_8);
    }

    /**
     * 발견된 {@link BindUsageCheck.BindValidatorWarning}들을 파일별로 정리하여 경고 로그로 출력합니다.
     * 필드명 오류와 달리 이 검사는 위임(다른 메서드로 전달) 여부를 완전히 판별할 수 없는 휴리스틱이라
     * 빌드를 실패시키지 않고 경고만 남깁니다.
     *
     * @param warningsByFile 파일 경로별 경고 목록
     * @param projectDir     경로 상대화를 위한 프로젝트 디렉터리
     */
    private void logBindValidatorWarnings(Map<String, List<BindUsageCheck.BindValidatorWarning>> warningsByFile, File projectDir) {
        if (warningsByFile.isEmpty()) {
            return;
        }

        int totalWarnings = warningsByFile.values().stream().mapToInt(list -> list.size()).sum();
        getLogger().warn("");
        getLogger().warn(ANSI_YELLOW + ANSI_BOLD + "[S2BindValidator Usage Warning]" + ANSI_RESET);
        getLogger().warn(
                ANSI_YELLOW
                        + "⚠️  {}개 파일에서 validate()/getRulesJson() 호출이 확인되지 않는 S2BindValidator.bind(...) 사용이 {}건 발견되었습니다 (빌드는 계속 진행됩니다)."
                        + ANSI_RESET,
                warningsByFile.size(), totalWarnings);

        warningsByFile.forEach((file, warnings) -> {
            Path relativePath = projectDir.toPath().relativize(Path.of(file));
            getLogger().warn("");
            getLogger().warn("  📄 " + ANSI_BOLD + "{}" + ANSI_RESET, relativePath);
            warnings.forEach(
                    w -> getLogger().warn(
                            "    " + ANSI_YELLOW + "⚠️  Line {}:" + ANSI_RESET + " bind({}) - {}",
                            w.lineNumber, w.target, w.reason));
        });
        getLogger().warn("");
    }

    /** 기준값 검사 결과를 파일별로 출력합니다 | Logs criterion issues by file */
    private void logCriterionIssues(Map<String, List<CriterionCheck.CriterionIssue>> issuesByFile, File projectDir, boolean fatal) {
        if (issuesByFile.isEmpty()) {
            return;
        }
        int total = issuesByFile.values().stream().mapToInt(List::size).sum();
        java.util.function.Consumer<String> log = fatal ? getLogger()::error : getLogger()::warn;
        String color = fatal ? ANSI_RED : ANSI_YELLOW;
        log.accept("");
        log.accept(color + ANSI_BOLD + (fatal ? "[S2Validator Criterion Error]" : "[S2Validator Criterion Warning]") + ANSI_RESET);
        log.accept(color + (fatal ? "❌ " : "⚠️  ") + issuesByFile.size() + "개 파일에서 규칙 기준값·조건 값 문제가 " + total + "건 발견되었습니다"
                + (fatal ? "." : " (빌드는 계속 진행됩니다).") + ANSI_RESET);
        issuesByFile.forEach((file, issues) -> {
            log.accept("");
            log.accept("  📄 " + ANSI_BOLD + projectDir.toPath().relativize(Path.of(file)) + ANSI_RESET);
            issues.forEach(issue -> log.accept("    " + color + "Line " + issue.lineNumber + ":" + ANSI_RESET + " " + issue.message));
        });
        log.accept("");
    }
}
