package io.github.devers2.validator.plugin;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;

import org.gradle.testkit.runner.BuildResult;
import org.gradle.testkit.runner.GradleRunner;
import org.gradle.testkit.runner.TaskOutcome;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/**
 * 라이브러리의 호출만 검사하는지(이름이 같은 자체 클래스·메서드는 빼고, static import 는 넣고)와, 하위 검증기의 조건이 가리키는 바깥 필드를
 * 오타로 보지 않는지 확인한다. 고치기 전에는 정상 코드가 빌드를 막거나 실수가 조용히 통과하던 모양들이다.
 */
public class LibraryCallAndNestingTest {

    private static final String LIBRARY = "import io.github.devers2.s2util.validation.*;\n";

    @TempDir
    Path projectDir;

    @BeforeEach
    void setUp() throws IOException {
        Files.writeString(projectDir.resolve("settings.gradle"), "rootProject.name = 'library-call-sample'\n");
        Files.writeString(projectDir.resolve("build.gradle"),
                "plugins {\n    id 'java'\n    id 'io.github.devers2.validator'\n}\n");
        write("app/User.java", "package app;\npublic class User { private String name; private String email; }\n");
        write("app/Item.java", "package app;\npublic class Item { private Integer qty; }\n");
    }

    private void write(String path, String content) throws IOException {
        Path file = projectDir.resolve("src/main/java").resolve(path);
        Files.createDirectories(file.getParent());
        Files.writeString(file, content);
    }

    private GradleRunner runner(String... arguments) {
        return GradleRunner.create().withProjectDir(projectDir.toFile()).withPluginClasspath()
                .withArguments(arguments.length == 0 ? new String[] { "checkS2Validators" } : arguments);
    }

    @Test
    @DisplayName("프로젝트에 있는 같은 이름의 S2Validator 와 직접 만든 rule(…)·when(…) 은 검사하지 않는다")
    void ownClassesAndHelpersWithTheSameNamesAreNotChecked() throws IOException {
        write("common/S2Validator.java", "package common;\npublic class S2Validator { public static void check(Object form) { } }\n");
        write("app/Own.java", """
                package app;
                import common.S2Validator;
                class Own {
                    void imported() { S2Validator.check("x"); }
                    void qualified() { common.S2Validator.check("x"); }
                }
                """);
        write("app/Nested.java", """
                package app;
                class Nested {
                    static class S2Validator { static Nested of(Object form) { return null; } }
                    void nested() { S2Validator.of("x"); }
                }
                """);
        write("app/External.java", "package app;\nimport com.other.S2Validator;\nclass External { void r() { S2Validator.check(\"x\"); } }\n");
        write("app/Specs.java", """
                package app;
                import io.github.devers2.s2util.validation.*;
                import java.util.*;
                class Specs {
                    record Spec(S2RuleType type, String message) { }
                    static Spec rule(S2RuleType type, String message) { return new Spec(type, message); }
                    Specs when(String field, S2Operator operator, String value) { return this; }
                    final Map<String, List<Spec>> specs = Map.of("name", List.of(rule(S2RuleType.REQUIRED, "이름을 적어 주세요")));
                    void calls(Specs other) {
                        this.rule(S2RuleType.EMAIL, "이메일 형식이 아닙니다");
                        Specs.rule(S2RuleType.EMAIL, "이메일 형식이 아닙니다");
                        other.rule(S2RuleType.EMAIL, "이메일 형식이 아닙니다");
                        when("type", S2Operator.IN, "A");
                        other.when("type", S2Operator.IN, "A");
                    }
                }
                """);
        String output = runner().build().getOutput();
        assertFalse(output.contains("Criterion"), output);
    }

    @Test
    @DisplayName("라이브러리의 호출은 변수·파라미터로 이어져도 계속 검사한다")
    void libraryChainsInVariablesAreStillChecked() throws IOException {
        write("app/Rules.java", "package app;\n" + LIBRARY + """
                class Rules {
                    void variable() {
                        var chain = S2Validator.<User>builder().field("name");
                        chain.rule(S2RuleType.EMAIL, "문구");
                        chain.build();
                    }
                    void parameter(S2RuleStep.BuilderRuleStep<User> step) { step.rule(S2RuleType.EMAIL, "문구"); }
                    void qualified(User u) { io.github.devers2.s2util.validation.S2Validator.of(u).field("name"); }
                }
                """);
        String output = runner().buildAndFail().getOutput();
        assertTrue(output.contains("1개의 불완전한 체이닝(Dead Code), 2개의 잘못된 규칙 기준값"), output);
    }

    @Test
    @DisplayName("static import 한 of·builder·check 도 검사한다")
    void staticallyImportedStartersAreChecked() throws IOException {
        write("app/Rules.java", """
                package app;
                import static io.github.devers2.s2util.validation.S2Validator.of;
                import static io.github.devers2.s2util.validation.S2Validator.*;
                import static io.github.devers2.s2util.validation.S2RuleType.*;
                class Rules {
                    void typo(User u) { of(u).field("nmae").rule(MIN_LENGTH, 2).validate(); }
                    void dead(User u) { of(u).field("name").rule(REQUIRED); }
                    void wildcard(String s) { check(s).rule(REQUIRED); }
                    void list(User u) { of(u).field("name").when("email", java.util.List.of("a")).rule(REQUIRED).validate(); }
                    void fine(User u) { of(u).field("name").rule(REQUIRED).validate(); }
                }
                """);
        write("app/Binding.java", """
                package app;
                import static io.github.devers2.s2util.validation.spring.S2BindValidator.bind;
                class Binding { void unused(Object rules) { bind(rules); } }
                """);
        String output = runner().buildAndFail().getOutput();
        assertTrue(output.contains("1개의 잘못된 필드명, 2개의 불완전한 체이닝(Dead Code), 1개의 잘못된 규칙 기준값"), output);
        assertTrue(output.contains("'nmae'"), output);
        assertTrue(output.contains("반환값이 사용되지 않고 버려졌습니다"), output);
    }

    @Test
    @DisplayName("같은 이름의 다른 static import 나 자기 메서드는 라이브러리의 것이 아니다")
    void otherMethodsNamedOfAndCheckAreNotChecked() throws IOException {
        write("app/Checks.java", "package app;\npublic class Checks { public static void check(Object o) { } }\n");
        write("app/Base.java", "package app;\npublic class Base { protected void check(Object o) { } }\n");
        String imports = "import static io.github.devers2.s2util.validation.S2Validator.*;\n";
        write("app/Single.java", "package app;\n" + imports + "import static app.Checks.check;\nclass Single { void r() { check(\"x\"); } }\n");
        write("app/OnDemand.java", "package app;\n" + imports + "import static app.Checks.*;\nclass OnDemand { void r() { check(\"x\"); } }\n");
        write("app/Unknown.java", "package app;\n" + imports + "import static com.other.Checks.*;\nclass Unknown { void r() { check(\"x\"); } }\n");
        write("app/Own.java", "package app;\n" + imports + "class Own { void check(Object o) { } void r() { check(\"x\"); } }\n");
        write("app/Inherited.java", "package app;\n" + imports + "class Inherited extends Base { void r() { check(\"x\"); } }\n");
        runner().build();
    }

    @Test
    @DisplayName("build() 로 끝나지 않은 하위 검증기는 실행할 때 거부되므로 빌드를 막는다")
    void subValidatorsWithoutBuildFailTheBuild() throws IOException {
        write("app/Rules.java", "package app;\n" + LIBRARY + """
                import java.util.List;
                class Rules {
                    Object nested() {
                        return S2Validator.<User>builder().field("name")
                            .rule(S2RuleType.NESTED, S2Validator.<Item>builder().field("qty").rule(S2RuleType.REQUIRED)).build();
                    }
                    Object each() {
                        var rows = S2Validator.<Item>builder().field("qty").rule(S2RuleType.REQUIRED);
                        return S2Validator.<User>builder().field("name").rule(S2RuleType.EACH, rows).build();
                    }
                    Object direct(Item item) {
                        return S2Validator.<User>builder().field("name").rule(S2RuleType.NESTED, S2Validator.of(item).field("qty")).build();
                    }
                }
                """);
        write("app/Good.java", "package app;\n" + LIBRARY + """
                class Good {
                    static final S2Validator<Item> ITEM = S2Validator.<Item>builder().field("qty").rule(S2RuleType.REQUIRED).build();
                    Object good(S2Validator<Item> given) {
                        var open = S2Validator.<Item>builder();
                        open.field("qty").rule(S2RuleType.REQUIRED);
                        Object replaced = S2Validator.<Item>builder();
                        replaced = ITEM;
                        return S2Validator.<User>builder().field("name")
                            .rule(S2RuleType.NESTED, S2Validator.<Item>builder().field("qty").rule(S2RuleType.REQUIRED).build())
                            .rule(S2RuleType.NESTED, ITEM).rule(S2RuleType.EACH, given).rule(S2RuleType.EACH, open.build())
                            .rule(S2RuleType.EACH, replaced).rule(S2RuleType.EACH, make()).build();
                    }
                    S2Validator<Item> make() { return ITEM; }
                }
                """);
        String output = runner().buildAndFail().getOutput();
        assertTrue(output.contains("3개의 잘못된 규칙 기준값"), output);
        assertFalse(output.contains("Good.java"), output);
        for (String expected : new String[] { "Line 7: rule(NESTED, …): 하위 검증기의 체인이 build() 로 끝나지 않았습니다",
                "Line 11: rule(EACH, rows): 하위 검증기의 체인이 build() 로", "Line 14: rule(NESTED, …): 하위 검증기는 S2Validator.builder()…build() 로" }) {
            assertTrue(output.replaceAll("\\u001B\\[[0-9;]*m", "").contains(expected), expected + "\n" + output);
        }
    }

    /** {@code when} 이 바깥 DTO 의 필드({@code mode})를 가리키는 하위 검증기를, 바깥 DTO 의 모양을 바꿔 가며 검사한다 */
    private BuildResult conditionOnOuterField(boolean passes) throws IOException {
        write("app/ItemRules.java", "package app;\n" + LIBRARY + """
                class ItemRules {
                    static final S2Validator<Item> ITEM = S2Validator.<Item>builder()
                            .field("qty").when("mode", "UPDATE").rule(S2RuleType.REQUIRED).build();
                }
                """);
        BuildResult result = passes ? runner().build() : runner().buildAndFail();
        String output = result.getOutput();
        assertTrue(output.contains(passes ? "조건 필드 'mode'가 app.Item에 없습니다 (바깥 객체 필드를" : "1개의 잘못된 필드명"), output);
        return result;
    }

    @Test
    @DisplayName("바깥 DTO 가 제네릭이면 타입 인자로 쓰인 클래스의 조건 필드는 경고만 한다")
    void genericOuterTypes() throws IOException {
        write("app/Bulk.java", """
                package app;
                import java.util.*;
                public class Bulk<T> { private String mode; private Optional<List<T>> rows; }
                """);
        write("app/PagedBulk.java", "package app;\npublic class PagedBulk<R> extends Bulk<R> { private int page; }\n");
        write("app/Api.java", "package app;\nclass Api { void save(PagedBulk<Item> request) { } }\n");
        conditionOnOuterField(true);
        Files.delete(projectDir.resolve("src/main/java/app/Api.java"));
        conditionOnOuterField(false);

        // 서비스처럼 T 를 필드 값으로 담지 않는 제네릭은 바깥 DTO 가 아니다
        write("app/BaseService.java", "package app;\npublic class BaseService<T> { private com.lib.Repository<T> repository; T find() { return null; } }\n");
        write("app/ItemService.java", "package app;\nclass ItemService extends BaseService<Item> { }\n");
        conditionOnOuterField(false);
        // 소스가 없는 상위 클래스는 무엇을 담는지 모른다
        write("app/ItemBulk.java", "package app;\nclass ItemBulk extends com.lib.BulkRequest<Item> { }\n");
        conditionOnOuterField(true);
    }

    @Test
    @DisplayName("필드 타입이 상위 타입·Optional 이거나, getter 로만 보이거나, 바깥 DTO 를 해석하지 못해도 경고만 한다")
    void otherShapesOfOuterTypes() throws IOException {
        conditionOnOuterField(false);
        write("app/Outer.java", "package app;\npublic class Outer { private String mode; private java.util.Optional<Item> item; }\n");
        conditionOnOuterField(true);
        write("app/Outer.java", "package app;\npublic interface Outer { String getMode(); java.util.List<Item> getItems(); }\n");
        conditionOnOuterField(true);
        // JavaParser 는 메서드 안의 enum(Java 16)을 읽지 못한다
        write("app/Outer.java", "package app;\npublic class Outer { private String mode; private Item item; void f() { enum Level { LOW } } }\n");
        conditionOnOuterField(true);
        write("app/Outer.java", "package app;\npublic class Outer { private String mode; private Priced item; }\n");
        conditionOnOuterField(false);
        write("app/Priced.java", "package app;\npublic interface Priced { }\n");
        write("app/Item.java", "package app;\npublic class Item implements Priced { private Integer qty; }\n");
        conditionOnOuterField(true);
    }

    @Test
    @DisplayName("소스로 이름을 다 알 수 없는 DTO(Map 구현, Lombok prefix·Delegate)와 getter 의 타입이 다른 필드는 빌드를 막지 않는다")
    void propertiesTheSourcesDoNotShow() throws IOException {
        write("app/Bag.java", "package app;\nimport java.util.Map;\npublic abstract class Bag implements Map<String, Object> { private String a; }\n");
        write("app/Prefixed.java", "package app;\n@lombok.Getter @lombok.experimental.Accessors(prefix = \"m\")\npublic class Prefixed { private String mName; }\n");
        write("app/Delegating.java", "package app;\npublic class Delegating { @lombok.experimental.Delegate private User user; }\n");
        write("app/Address.java", "package app;\npublic class Address { private String zip; }\n");
        write("app/Converted.java", """
                package app;
                public class Converted {
                    private Address address;
                    public java.util.Map<String, Object> getAddress() { return null; }
                    private Address plain;
                    public Address getPlain() { return plain; }
                }
                """);
        write("app/Rules.java", "package app;\n" + LIBRARY + """
                class Rules {
                    Object unknown() {
                        S2Validator.<Bag>builder().field("anything").build();
                        S2Validator.<Prefixed>builder().field("name").build();
                        S2Validator.<Delegating>builder().field("email").build();
                        return S2Validator.<Converted>builder().field("address.postcode").field("plain.zip").build();
                    }
                }
                """);
        String output = runner().build().getOutput();
        assertTrue(output.contains("문제가 3건"), output);

        write("app/Typo.java", "package app;\n" + LIBRARY
                + "class Typo { Object t() { return S2Validator.<Converted>builder().field(\"plain.zpi\").build(); } }\n");
        assertTrue(runner().buildAndFail().getOutput().contains("1개의 잘못된 필드명"));
    }

    @Test
    @DisplayName("이 JDK 가 모르는 정규식 문자 속성은 경고, 문법이 틀린 정규식은 오류")
    void unknownCharacterPropertiesAreWarnings() throws IOException {
        write("app/Rules.java", "package app;\n" + LIBRARY + """
                class Rules {
                    Object r() { return S2Validator.<User>builder().field("name").rule(S2RuleType.REGEX, "\\\\p{IsSomethingNew}+").build(); }
                }
                """);
        assertTrue(runner().build().getOutput().contains("모르는 정규식 문자 속성입니다(Unknown "));
        write("app/Rules.java", "package app;\n" + LIBRARY + """
                class Rules {
                    Object r() { return S2Validator.<User>builder().field("name").rule(S2RuleType.REGEX, "(?<a").build(); }
                }
                """);
        assertTrue(runner().buildAndFail().getOutput().contains("정규식 문법 오류"));
    }

    @Test
    @DisplayName("해석하지 못한 파일은 결과에 남고, 바뀐 것이 없어도 다시 실행해 경고한다")
    void unparsableFilesAreReportedOnEveryRun() throws IOException {
        Files.writeString(projectDir.resolve("settings.gradle"), "rootProject.name = 'library-call-sample'\n"
                + "buildCache { local { directory = new File(rootDir, '.build-cache') } }\n");
        write("app/Broken.java", "package app;\n" + LIBRARY
                + "class Broken { void f() { enum Level { LOW } S2Validator.<User>builder().field(\"nmae\").build(); } }\n");
        for (int run = 0; run < 3; run++) {
            BuildResult result = runner("checkS2Validators", "--build-cache", "--configuration-cache").build();
            assertEquals(TaskOutcome.SUCCESS, result.task(":checkS2Validators").getOutcome(), "run " + run);
            assertTrue(result.getOutput().contains("해석하지 못해 검사하지 못했습니다: Broken.java"), result.getOutput());
            assertTrue(result.getOutput().contains("검사하지 못한 파일 1개 제외"), result.getOutput());
        }
        String written = Files.readString(projectDir.resolve("build/s2-validator/checkS2Validators.txt"));
        assertTrue(written.startsWith("S2Validator check passed: 2 files\nNOT CHECKED src/main/java/app/Broken.java ("), written);

        Files.delete(projectDir.resolve("src/main/java/app/Broken.java"));
        assertEquals(TaskOutcome.SUCCESS, runner().build().task(":checkS2Validators").getOutcome());
        assertEquals(TaskOutcome.UP_TO_DATE, runner().build().task(":checkS2Validators").getOutcome());
    }

    @Test
    @DisplayName("README 의 다중 모듈 설정: 루트에서 하위 모듈에 한꺼번에 적용하면 모듈마다 검사하고, DTO 는 다른 모듈에서도 찾는다")
    void appliedToEveryModuleFromTheRoot() throws IOException {
        Files.writeString(projectDir.resolve("settings.gradle"), "rootProject.name = 'multi'\ninclude 'dto', 'web', 'docs'\n");
        Files.writeString(projectDir.resolve("build.gradle"), """
                plugins {
                    id 'io.github.devers2.validator' apply false
                }
                subprojects {
                    plugins.withId('java') {
                        apply plugin: 'io.github.devers2.validator'
                    }
                }
                """);
        for (String module : new String[] { "dto", "web" }) {
            Files.createDirectories(projectDir.resolve(module));
            Files.writeString(projectDir.resolve(module).resolve("build.gradle"), "plugins { id 'java' }\n");
        }
        Files.createDirectories(projectDir.resolve("docs"));
        write("../../../dto/src/main/java/app/Form.java", "package app;\npublic class Form { private String title; }\n");
        write("../../../web/src/main/java/app/Rules.java", "package app;\n" + LIBRARY
                + "class Rules { Object r() { return S2Validator.<Form>builder().field(\"titel\").build(); } }\n");
        BuildResult result = runner("check", "--continue").buildAndFail();
        assertEquals(TaskOutcome.SUCCESS, result.task(":dto:checkS2Validators").getOutcome());
        assertEquals(TaskOutcome.FAILED, result.task(":web:checkS2Validators").getOutcome());
        assertTrue(result.getOutput().contains("'titel'"), result.getOutput());
    }

    @Test
    @DisplayName("소스를 만드는 JavaExec 를 검사 앞에 둘 수 있고, 앱을 실행하는 JavaExec 앞에서는 검사한다")
    void generatorsMayRunBeforeTheCheck() throws IOException {
        Files.writeString(projectDir.resolve("build.gradle"), """
                plugins {
                    id 'java'
                    id 'io.github.devers2.validator'
                }
                tasks.register('generateSources', JavaExec) {
                    classpath = files('generator')
                    mainClass = 'Generator'
                    outputs.dir('src/main/java/gen')
                }
                tasks.named('checkS2Validators') { dependsOn 'generateSources' }
                tasks.named('compileJava') { dependsOn 'generateSources' }
                tasks.register('runApp', JavaExec) {
                    classpath = sourceSets.main.runtimeClasspath
                    mainClass = 'app.Main'
                }
                """);
        String plan = runner("runApp", "--dry-run").build().getOutput();
        assertTrue(plan.indexOf(":generateSources") >= 0 && plan.indexOf(":generateSources") < plan.indexOf(":checkS2Validators"), plan);
        assertTrue(plan.indexOf(":checkS2Validators") < plan.indexOf(":runApp"), plan);
    }
}
