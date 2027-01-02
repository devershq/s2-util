package io.github.devers2.validator.plugin;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;

import org.gradle.testkit.runner.BuildResult;
import org.gradle.testkit.runner.GradleRunner;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/**
 * Field paths are checked part by part: {@code address.city}, {@code items[0].name}, {@code products[].price} follow
 * the declared types into nested objects and array, collection and map elements, and stop quietly where the type
 * cannot be read from the sources.
 *
 * <p>
 * <b>[한국어 설명]</b>
 * </p>
 * 필드 경로를 부분마다 검사하는지 확인합니다. {@code address.city}, {@code items[0].name}, {@code products[].price}는 선언 타입을 따라
 * 중첩 객체와 배열·컬렉션·맵 요소로 들어가며, 소스에서 타입을 알 수 없는 지점에서는 조용히 멈춥니다.
 */
public class FieldPathTest {

    @TempDir
    Path projectDir;

    @Test
    void everyPartOfAPathIsChecked() throws IOException {
        Files.writeString(projectDir.resolve("settings.gradle"), "rootProject.name = 'path-sample'\n");
        Files.writeString(projectDir.resolve("build.gradle"),
                "plugins {\n    id 'java'\n    id 'io.github.devers2.validator'\n}\n");
        Path pkg = Files.createDirectories(projectDir.resolve("src/main/java/com/example"));
        Files.writeString(pkg.resolve("Address.java"), "package com.example;\npublic class Address {\n    String city;\n}\n");
        Files.writeString(pkg.resolve("Item.java"),
                "package com.example;\npublic record Item(String name, int qty) {\n}\n");
        Files.writeString(pkg.resolve("Box.java"), "package com.example;\npublic class Box<T> {\n    T value;\n}\n");
        Files.writeString(pkg.resolve("Order.java"), """
                package com.example;
                import java.time.LocalDate;
                import java.util.*;
                public class Order {
                    Address address;
                    List<Item> items;
                    Item[] array;
                    Map<String, Item> byCode;
                    List<? extends Item> bounded;
                    Set<String> tags;
                    Map<String, Object> meta;
                    Box<Item> box;
                    int[][] matrix;
                    LocalDate date;
                    List<Line> lines;
                    public static class Line {
                        String sku;
                    }
                }
                """);
        Files.writeString(pkg.resolve("Rules.java"), """
                package com.example;
                public class Rules {
                    void valid() {
                        S2Validator.<Order>builder()
                                .field("address.city").field("items[0].name").field("items[].qty").field("array[].name")
                                .field("byCode[A1].qty").field("bounded[].name").field("tags[]").field("meta.anything")
                                .field("box.value.anything").field("matrix[1][2]").field("date.year").field("lines[].sku")
                                .when("items[].name", "x")
                                .field("byCode[a.b].qty").field("byCode['A1'].name").field("meta[mail.host]").when("byCode[a.b].name", "x")
                                .build();
                    }
                    void invalid() {
                        S2Validator.<Order>builder()
                                .field("adress.city")
                                .field("address.ctiy")
                                .field("items[].nmae")
                                .field("array[0].qtyy")
                                .field("byCode[A1].nam")
                                .field("lines[].skuu")
                                .when("bounded[].wrong", "x")
                                .field("items[0]name")
                                .field("items[]qty")
                                .field("array[0.name")
                                .field("items[x].name")
                                .field("byCode[a.b].namm")
                                .build();
                    }
                }
                """);

        BuildResult result = GradleRunner.create().withProjectDir(projectDir.toFile()).withPluginClasspath()
                .withArguments("checkS2Validators").buildAndFail();
        String output = result.getOutput();
        assertTrue(output.contains("12개의 잘못된 필드명이 발견되었습니다."), output);
        // A path names the missing part and the class it was looked up in | 경로는 없는 부분과 찾은 클래스를 표시
        assertTrue(output.contains("'adress.city' (메서드: field)의 'adress' 필드가 "), output);
        assertTrue(output.contains("'address.ctiy' (메서드: field)의 'ctiy' 필드가 "), output);
        assertTrue(output.contains("com.example.Address"), output);
        for (String missing : new String[] { "'nmae'", "'qtyy'", "'nam'", "'skuu'", "'wrong'", "'namm'" }) {
            assertTrue(output.contains(missing), missing + " not reported:\n" + output);
        }
        assertTrue(output.contains("com.example.Order.Line"), output);
        // 점이 빠지거나 괄호가 닫히지 않은 이름, 목록에 번호가 아닌 것을 적은 이름은 실행할 때 늘 빈 값이다
        for (String unreadable : new String[] { "'items[0]name' (메서드: field)", "'items[]qty' (메서드: field)" }) {
            assertTrue(output.contains(unreadable + " 필드가 "), unreadable + " not reported:\n" + output);
        }
        assertTrue(output.contains("'array[0.name' (메서드: field)의 'array[0' 필드가 "), output);
        assertTrue(output.contains("'items[x].name' (메서드: field)의 'items[x]' 필드가 "), output);
        assertEquals(-1, output.indexOf("'address.city'"), output);
        // Each error points at its own line of the chain | 오류마다 체인 안의 자기 줄을 가리킴
        assertTrue(output.contains("Line 14:") && output.contains("Line 20:"), output);
    }

    /** 행 규칙의 조건·비교 대상은 실행할 때처럼 행에서 먼저 찾고, 없으면 대상 객체에서 찾는다 */
    @Test
    void rowRulesLookUpConditionsAndComparisonsInTheRowFirst() throws IOException {
        Files.writeString(projectDir.resolve("settings.gradle"), "rootProject.name = 'row-sample'\n");
        Files.writeString(projectDir.resolve("build.gradle"),
                "plugins {\n    id 'java'\n    id 'io.github.devers2.validator'\n}\n");
        Path pkg = Files.createDirectories(projectDir.resolve("src/main/java/com/example"));
        Files.writeString(pkg.resolve("Order.java"), """
                package com.example;
                import java.util.*;
                public class Order {
                    String type;
                    String day;
                    Period period;
                    List<Line> lines;
                    List<Map<String, Object>> rows;
                    Map<String, Line> byCode;
                    public static class Line { String sku; String kind; String start; String end; Period period; }
                    public static class Period { String from; String to; }
                }
                """);
        String valid = """
                                .field("lines[].sku").when("kind", "A").and("type", "B").rule(S2RuleType.REQUIRED)
                                .field("lines[].sku").when("period.from", "A").rule(S2RuleType.REQUIRED)
                                .field("rows[].a").when("anything", "A").rule(S2RuleType.DATE_AFTER, "anything")
                                .field("lines[].end").rule(S2RuleType.DATE_AFTER, "start").rule(S2RuleType.DATE_AFTER, "day")
                                .field("lines[].end").rule(S2RuleType.DATE_AFTER, "lines[].start")
                                .field("lines[0].end").rule(S2RuleType.DATE_AFTER, "start").rule(S2RuleType.DATE_AFTER, "day")
                                .field("rows[0].a").rule(S2RuleType.DATE_AFTER, "anything")
                                .field("byCode[A.1].end").rule(S2RuleType.DATE_AFTER, "start").rule(S2RuleType.DATE_AFTER, "day")
                                .field("lines[].period.to").rule(S2RuleType.DATE_AFTER, "period.from")
                                .field("period.to").rule(S2RuleType.DATE_AFTER, "period.from")
                """;
        String typos = """
                                .field("lines[].end").rule(S2RuleType.DATE_AFTER, "strat")
                                .field("lines[].end").rule(S2RuleType.DATE_AFTER, "lines[].begin")
                                .field("period.to").rule(S2RuleType.DATE_AFTER, "period.form")
                                .field("lines[0].end").rule(S2RuleType.DATE_AFTER, "satrt")
                                .field("byCode[A.1].end").rule(S2RuleType.DATE_AFTER, "strta")
                """;
        Path rules = pkg.resolve("Rules.java");
        String source = "package com.example;\npublic class Rules {\n    Object rules() {\n        return S2Validator.<Order>builder()\n%s"
                + "                .build();\n    }\n}\n";
        GradleRunner runner = GradleRunner.create().withProjectDir(projectDir.toFile()).withPluginClasspath()
                .withArguments("checkS2Validators");

        Files.writeString(rules, source.formatted(valid));
        String output = runner.build().getOutput();
        assertFalse(output.contains("Criterion"), output);

        Files.writeString(rules, source.formatted(typos));
        output = runner.build().getOutput();
        assertTrue(output.contains("문제가 5건"), output);
        assertTrue(output.contains("'strat'가 com.example.Order.Line에 없습니다"), output);
        assertTrue(output.contains("'lines[].begin'가 com.example.Order.Line에 없습니다"), output);
        assertTrue(output.contains("'period.form'가 com.example.Order.Period에 없습니다"), output);
        assertTrue(output.contains("'satrt'") && output.contains("'strta'"), output);

        Files.writeString(rules, source.formatted(valid.replace("\"kind\"", "\"knid\"")));
        output = runner.buildAndFail().getOutput();
        assertTrue(output.contains("1개의 잘못된 필드명") && output.contains("'knid'"), output);
    }

    /** 실행할 때 거부하는 이름을 빌드에서도 알린다. 대상이 Map 이어도 같고, 다른 라이브러리의 field 는 보지 않는다 */
    @Test
    void aNameWithTwoWildcardsIsAnError() throws IOException {
        Files.writeString(projectDir.resolve("settings.gradle"), "rootProject.name = 'wildcard-sample'\n");
        Files.writeString(projectDir.resolve("build.gradle"),
                "plugins {\n    id 'java'\n    id 'io.github.devers2.validator'\n}\n");
        Path pkg = Files.createDirectories(projectDir.resolve("src/main/java/com/example"));
        Files.writeString(pkg.resolve("Order.java"),
                "package com.example;\nimport java.util.*;\npublic class Order {\n    List<Line> lines;\n"
                        + "    public static class Line {\n        List<String> tags;\n    }\n}\n");
        Files.writeString(pkg.resolve("Rules.java"), """
                package com.example;
                public class Rules {
                    void invalid() {
                        S2Validator.<Map<String, Object>>builder().field("orders[].items[].qty").build();
                        S2Validator.<Order>builder().field("lines[].tags")
                                .when("lines[].tags[]", "x").build();
                        var later = S2Validator.<Order>builder();
                        later.field("lines[].tags[]").build();
                    }
                    void valid(S2Validator<Object> row) {
                        S2Validator.<Order>builder().field("lines[0].tags[]").field("lines[].tags").rule(EACH, row).build();
                        query.field("orders[].items[].qty");
                    }
                }
                """);

        String output = GradleRunner.create().withProjectDir(projectDir.toFile()).withPluginClasspath()
                .withArguments("checkS2Validators").buildAndFail().getOutput();
        assertTrue(output.contains("3개의 잘못된 필드명"), output);
        for (String line : new String[] { "Line 4:", "Line 6:", "Line 8:" }) {
            assertTrue(output.contains(line), line + " not reported:\n" + output);
        }
        assertTrue(output.contains("field(\"orders[].items\").rule(S2RuleType.EACH, 행 검증기)"), output);
    }
}
