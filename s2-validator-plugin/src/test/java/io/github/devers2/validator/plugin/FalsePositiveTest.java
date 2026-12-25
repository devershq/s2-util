package io.github.devers2.validator.plugin;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.regex.Pattern;

import org.gradle.testkit.runner.BuildResult;
import org.gradle.testkit.runner.GradleRunner;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/**
 * Code that is correct at run time must not fail the build: chains continued after the terminal call or returned from a
 * lambda, fields the sources cannot show (external superclass, implementation of an interface) and same-named variables in
 * sibling blocks. Real mistakes next to them are still errors.
 *
 * <p>
 * <b>[한국어 설명]</b>
 * </p>
 * 실행 시 정상인 코드가 빌드를 막지 않는지 확인합니다: 종단 호출 뒤에 이어지거나 람다가 돌려주는 체인, 소스에서 볼 수 없는 필드(외부 상위
 * 클래스, 인터페이스 구현 클래스), 형제 블록의 같은 이름 변수. 그 옆의 실제 실수는 그대로 오류입니다.
 */
public class FalsePositiveTest {

    @TempDir
    Path projectDir;

    @BeforeEach
    void setUp() throws IOException {
        Files.writeString(projectDir.resolve("settings.gradle"), "rootProject.name = 'fp-sample'\n");
        Files.writeString(projectDir.resolve("build.gradle"),
                "plugins {\n    id 'java'\n    id 'io.github.devers2.validator'\n}\n");
        write("lib/Base.java", "package lib;\npublic class Base { private String id; }\n");
        write("lib/Star.java", "package lib;\npublic class Star { private String s; }\n");
        write("app/HasName.java", "package app;\npublic interface HasName { default String getName() { return \"n\"; } }\n");
        write("app/External.java", "package app;\npublic class External extends ext.ExternalBase { private String a; }\n");
        write("app/Person.java", """
                package app;
                import java.io.*;
                import lib.*;
                public class Person extends Base implements HasName, Serializable, Comparable<Person> {
                    private String nick;
                    private Payment payment;
                    public int compareTo(Person other) { return 0; }
                }
                """);
        write("app/Payment.java", "package app;\npublic interface Payment { }\n");
        write("app/Item.java", "package app;\npublic class Item { private int qty; }\n");
    }

    private void write(String path, String content) throws IOException {
        Path file = projectDir.resolve("src/main/java").resolve(path);
        Files.createDirectories(file.getParent());
        Files.writeString(file, content);
    }

    private GradleRunner runner() {
        return GradleRunner.create().withProjectDir(projectDir.toFile()).withPluginClasspath().withArguments("checkS2Validators");
    }

    private void rules(String body) throws IOException {
        write("app/Rules.java", "package app;\nimport lib.*;\nimport java.util.*;\nimport java.util.function.*;\npublic class Rules {\n" + body + "}\n");
    }

    @Test
    void completedOrReturnedChainsAreNotDeadCode() throws IOException {
        rules("""
                    Object kept;
                    void validateAfterBuild(Person p) { S2Validator.<Person>builder().field("nick").build().validate(p, e -> {}); }
                    void resultAfterBuild(Person p) { S2Validator.<Person>builder().field("nick").build().validateAll(p).throwIfInvalid(); }
                    Supplier<Object> expressionLambda() { return () -> S2Validator.<Person>builder().field("nick"); }
                    Object switchExpression(int k) {
                        var chain = switch (k) {
                            case 1 -> S2Validator.<Person>builder().field("nick");
                            default -> S2Validator.<Person>builder().field("id");
                        };
                        return chain.build();
                    }
                    void keptInField() { kept = S2Validator.<Person>builder(); }
                    Object methodReference() {
                        var chain = S2Validator.<Person>builder().field("nick");
                        Supplier<Object> built = chain::build;
                        return built.get();
                    }
                    void boundInLambda(Person p) { Function<Object, Object> f = v -> S2BindValidator.bind(v); }
                """);
        String output = runner().build().getOutput();
        assertFalse(output.contains("Chaining Error"), output);
        assertFalse(output.contains("S2BindValidator Usage Warning"), output);
    }

    @Test
    void discardedChainsAreStillErrors() throws IOException {
        rules("""
                    void statement(Person p) { S2Validator.of(p).field("nick"); }
                    void blockLambda() { Runnable r = () -> { S2Validator.<Person>builder().field("nick"); }; }
                    void switchStatement(int k) { switch (k) { case 1 -> S2Validator.<Person>builder().field("nick"); default -> { } } }
                    void local() { Object chain; chain = S2Validator.<Person>builder().field("nick"); }
                """);
        String output = runner().buildAndFail().getOutput();
        assertTrue(output.contains("4개의 불완전한 체이닝"), output);
    }

    @Test
    void inheritedFieldsOfWildcardImportsAndDefaultGettersAreKnown() throws IOException {
        rules("""
                    void known() { S2Validator.<Person>builder().field("id").field("name").field("nick").build(); }
                """);
        String output = runner().build().getOutput();
        assertFalse(output.contains("찾지 못했습니다"), output);

        // 상위 타입을 모두 아는 클래스(JDK 인터페이스 포함)의 오타와, 별표 import 로 가져온 DTO 의 오타는 그대로 오류
        rules("""
                    void typo() { S2Validator.<Person>builder().field("nickk").build(); }
                    void star() { S2Validator.<Star>builder().field("t").build(); }
                """);
        output = runner().buildAndFail().getOutput();
        assertTrue(output.contains("2개의 잘못된 필드명"), output);
    }

    @Test
    void fieldsTheSourcesCannotShowAreWarnings() throws IOException {
        rules("""
                    void external() { S2Validator.<External>builder().field("fromLibrary").build(); }
                    void implementation() { S2Validator.<Person>builder().field("payment.cardNo").build(); }
                """);
        String output = runner().build().getOutput();
        assertTrue(output.contains("'fromLibrary' 필드를") && output.contains("'cardNo' 필드를"), output);
    }

    @Test
    void sameNamedVariablesInSiblingScopesKeepTheirOwnTypes() throws IOException {
        rules("""
                    private Person target;
                    void blocks(boolean first) {
                        if (first) { var v = S2Validator.<Person>builder(); v.field("nick").build(); }
                        else { var v = S2Validator.<Item>builder(); v.field("qty").build(); }
                    }
                    void loops(List<Person> people, List<Item> items) {
                        for (Person each : people) { S2Validator.of(each).field("nick").validate(); }
                        for (Item each : items) { S2Validator.of(each).field("qty").validate(); }
                    }
                    void pattern(Object o) { if (o instanceof Item i) { S2Validator.of(i).field("qty").validate(); } }
                    void shadowed(Item target) { S2Validator.of(this.target).field("nick").validate(); S2Validator.of(target).field("qty").validate(); }
                """);
        assertFalse(runner().build().getOutput().contains("Field Check Error"));

        rules("""
                    void loops(List<Person> people, List<Item> items) {
                        for (Person each : people) { S2Validator.of(each).field("nick").validate(); }
                        for (Item each : items) { S2Validator.of(each).field("nick").validate(); }
                    }
                    void pattern(Object o) { if (o instanceof Item i) { S2Validator.of(i).field("nick").validate(); } }
                """);
        BuildResult result = runner().buildAndFail();
        assertTrue(result.getOutput().contains("2개의 잘못된 필드명"), result.getOutput());
        List<String> targets = Pattern.compile("app\\.(Item|Person)\\S*에 없습니다").matcher(result.getOutput()).results()
                .map(match -> match.group(1)).toList();
        assertEquals(List.of("Item", "Item"), targets, result.getOutput());
    }
}
