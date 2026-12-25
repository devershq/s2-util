package io.github.devers2.validator.plugin;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;

import org.gradle.testkit.runner.GradleRunner;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/**
 * Names given by constants ({@code field(UserFields.NAME)}) or joined from them ({@code ADDRESS + ".city"}) are checked like
 * string literals when their value is fixed at compile time. A name that is only known at runtime, or that might come from a
 * class without source, is never reported.
 *
 * <p>
 * <b>[한국어 설명]</b>
 * </p>
 * 상수({@code field(UserFields.NAME)})로 주거나 이어 붙인({@code ADDRESS + ".city"}) 이름도 값이 컴파일할 때 정해지면 문자열로 적은 것처럼
 * 검사하는지 확인합니다. 실행해야 알 수 있거나 소스가 없는 클래스에서 왔을 수 있는 이름은 알리지 않습니다.
 */
public class ConstantNameTest {

    @TempDir
    Path projectDir;

    @BeforeEach
    void setUp() throws IOException {
        Files.writeString(projectDir.resolve("settings.gradle"), "rootProject.name = 'constant-sample'\n");
        Files.writeString(projectDir.resolve("build.gradle"),
                "plugins {\n    id 'java'\n    id 'io.github.devers2.validator'\n}\n");
        write("app/User.java", """
                package app;
                import java.time.LocalDate;
                public class User {
                    String name;
                    String email;
                    LocalDate start;
                    LocalDate end;
                    Address address;
                    public static class Address {
                        String city;
                    }
                }
                """);
        write("names/UserFields.java", """
                package names;
                public final class UserFields {
                    public static final String NAME = "name", ADDRESS = "address";
                    public static final String CITY = ADDRESS + ".city";
                    public static final String BAD_NAME = "nmae";
                    public static final String BAD_CITY = ADDRESS + '.' + ("ct" + "iy");
                    public static final String LOOP = Loop.LOOP;
                    public static final String COMPUTED = String.valueOf("wrong");
                    public static String changing = "wrong";
                    public interface Contact {
                        String EMAIL = "email";
                        String BAD_EMAIL = "emial";
                    }
                }
                """);
        write("names/Loop.java", "package names;\ninterface Loop {\n    String LOOP = UserFields.LOOP;\n}\n");
        write("names/BaseRules.java", """
                package names;
                public class BaseRules {
                    protected static final String INHERITED = "name";
                    protected static final String BAD_INHERITED = "naem";
                    private static final String OWN = "wrong";
                    static final String PACKAGE_ONLY = "wrong";
                }
                """);
        write("names/Mixed.java", "package names;\npublic class Mixed extends MixedBase implements MixedNames { }\n");
        write("names/MixedNames.java", "package names;\ninterface MixedNames {\n    String TITLE = \"name\";\n}\n");
        write("names/MixedBase.java", """
                package names;
                class MixedBase {
                    protected static final String TITLE = "wrong";
                    static final String LOCAL = "wrong";
                }
                """);
        write("names/NotImported.java", """
                package names;
                public class NotImported {
                    public final String FIRST = "wrong";
                    protected static final String SECOND = "wrong";
                }
                """);
        write("names/Imported.java", "package names;\npublic interface Imported {\n    String FIRST = \"name\", SECOND = \"email\";\n}\n");
    }

    private void write(String path, String content) throws IOException {
        Path file = projectDir.resolve("src/main/java").resolve(path);
        Files.createDirectories(file.getParent());
        Files.writeString(file, content);
    }

    private GradleRunner runner() {
        return GradleRunner.create().withProjectDir(projectDir.toFile()).withPluginClasspath().withArguments("checkS2Validators");
    }

    @Test
    void wrongNamesInConstantsAreErrors() throws IOException {
        write("app/Rules.java", """
                package app;
                import static names.UserFields.BAD_NAME;
                import static names.UserFields.Contact.*;
                import names.BaseRules;
                import names.UserFields;
                public class Rules extends BaseRules implements java.io.Serializable {
                    private static final String TYPO = "nam";
                    private static final String FROM = "2024-01-01", OTHER = "strat", END = "end";
                    void rules() {
                        final var prefix = "address.";
                        S2Validator.<User>builder()
                                .field(TYPO)
                                .field(BAD_NAME)
                                .field(BAD_EMAIL)
                                .field(BAD_INHERITED)
                                .field(UserFields.BAD_CITY)
                                .field(names.UserFields.Contact.BAD_EMAIL)
                                .field(prefix + "zip")
                                .when(TYPO, "x")
                                .field(UserFields.CITY + "[].x[]")
                                .field(END).rule(S2RuleType.DATE_AFTER, OTHER)
                                .field(END).rule(S2RuleType.DATE_AFTER, FROM)
                                .build();
                    }
                    static class Task extends Thread implements Comparable<Task> {
                        Object rules() { return S2Validator.<User>builder().field(TYPO).build(); }
                    }
                }
                """);

        String output = runner().buildAndFail().getOutput();
        assertTrue(output.contains("10개의 잘못된 필드명"), output);
        for (String error : new String[] {
                "Line 12:", "Line 26:", "'nam' (메서드: field(TYPO)) 필드가 ", "'nmae' (메서드: field(BAD_NAME)) 필드가 ",
                "'emial' (메서드: field(BAD_EMAIL)) 필드가 ", "'naem' (메서드: field(BAD_INHERITED)) 필드가 ",
                "'address.ctiy' (메서드: field(UserFields.BAD_CITY))의 'ctiy' 필드가 ",
                "'emial' (메서드: field(names.UserFields.Contact.BAD_EMAIL)) 필드가 ",
                "'address.zip' (메서드: field(prefix + \"zip\"))의 'zip' 필드가 ", "'nam' (메서드: when(TYPO)) 필드가 ",
                "'address.city[].x[]' (메서드: field(UserFields.CITY + \"[].x[]\")) 이름에는 []를 한 번만",
                // 비교 대상의 이름
                "'end'의 비교 대상 필드 'strat'가 app.User에 없습니다", "rule(DATE_AFTER, FROM): 비교할 날짜가 아니라" }) {
            assertTrue(output.replaceAll("\u001B\\[[0-9]+m", "").contains(error), error + " not reported:\n" + output);
        }
    }

    @Test
    void rightNamesAndNamesOnlyKnownAtRuntimeAreNotErrors() throws IOException {
        write("app/Rules.java", """
                package app;
                import static names.UserFields.NAME;
                import static names.UserFields.Contact.*;
                import java.util.*;
                import java.util.function.*;
                import static names.BaseRules.*;
                import static names.NotImported.*;
                import static names.Imported.*;
                import static lib.Names.*;
                import names.*;
                public class Rules extends BaseRules {
                    private static final String OWN = "email";
                    private static final String SHADOWED = "wrong";
                    private static final String NOT_YET;
                    static { NOT_YET = "name"; }
                    private final String mine = "wrong";
                    static String changing = "wrong";
                    void right() {
                        String city = "address" + "." + "city";
                        S2Validator.<User>builder()
                                .field(NAME).field(EMAIL).field(INHERITED).field(UserFields.CITY).field(OWN).field(city)
                                .field("na\\u006de").field(("address") + '.' + "city")
                                .field(UserFields.Contact.EMAIL).rule(S2RuleType.EQUALS_FIELD, NAME)
                                .build();
                    }
                    void onlyKnownAtRuntime(String SHADOWED, User other, Function<String, String> names) {
                        String later = "wrong";
                        later = "name";
                        var b = S2Validator.<User>builder();
                        b.field(SHADOWED).field(later).field(changing).field(UserFields.changing).field(NOT_YET)
                                .field(UserFields.COMPUTED).field(UserFields.LOOP).field(PACKAGE_ONLY).field(UserFields.MISSING)
                                .field(Missing.NAME).field(names.apply("wrong")).field(SHADOWED + "wrong").field(other.name);
                        for (String each : List.of("name", "email")) {
                            b.field(each).field("wrong" + each.length());
                        }
                        for (String step = "wrong"; step != null; step = null) {
                            b.field(step);
                        }
                        b.build();
                    }
                    interface Titles { String TITLE = "wrong"; }
                    void variableNamedLikeAType(User Titles) {
                        S2Validator.<User>builder().field(Titles.TITLE).build();
                    }
                    /** 소스가 없는 상위 클래스에 같은 이름의 상수가 있을 수 있다 */
                    static class WithLibraryParent extends lib.LibraryRules {
                        Object rules() { return S2Validator.<User>builder().field(SHADOWED).build(); }
                    }
                    /** 별표 static import 는 다른 패키지에서 보이는 static 상수만 가져온다. 타입 이름으로 고를 때도 보이는 것이 먼저다 */
                    Object visibleOnly() {
                        return S2Validator.<User>builder().field(FIRST).field(SECOND).field(Mixed.TITLE).build();
                    }
                    /** 다른 패키지의 하위 클래스는 공개하지 않은 상수를 물려받지 않는다(중간 클래스가 물려받았더라도) */
                    static final String LOCAL = "name";
                    static class InAnotherPackage extends Mixed {
                        Object rules() { return S2Validator.<User>builder().field(LOCAL).build(); }
                    }
                    /** 인터페이스 안이라도 익명 클래스의 필드는 상수가 아니다 */
                    interface WithDefault {
                        default Object rules() {
                            return new Object() {
                                String step = "wrong";
                                Object next() {
                                    step = "name";
                                    return S2Validator.<User>builder().field(step).build();
                                }
                            };
                        }
                    }
                    /** private 상수는 물려받지 않으므로 바깥 클래스의 것이다 */
                    static class WithPrivateParent extends BaseRules {
                        Object rules() { return S2Validator.<User>builder().field(OWN).build(); }
                    }
                    /** 익명 클래스와 enum 상수의 필드는 바깥의 같은 이름을 가린다 */
                    enum Kind {
                        A {
                            static final String LABEL = "name";
                            Object rules() { return S2Validator.<User>builder().field(LABEL).build(); }
                        };
                        static final String LABEL = "wrong";
                        abstract Object rules();
                    }
                    /** 생성자 인자에서는 만드는 익명 클래스·enum 상수의 필드가 보이지 않는다 */
                    static class Holder { Holder(Object rules) { } }
                    Object argument = new Holder(S2Validator.<User>builder().field(OWN).build()) {
                        static final String OWN = "wrong";
                    };
                    enum WithArgument {
                        A(S2Validator.<User>builder().field(OWN).build()) {
                            static final String OWN = "wrong";
                        };
                        WithArgument(Object rules) { }
                    }
                    /** 패턴 변수는 초기화 블록과 필드의 람다에서도 같은 이름의 상수를 가린다 */
                    static {
                        Object value = "name";
                        if (value instanceof String SHADOWED) {
                            S2Validator.<User>builder().field(SHADOWED).build();
                        }
                    }
                    Function<Object, Object> pattern = value -> value instanceof String SHADOWED
                            ? S2Validator.<User>builder().field(SHADOWED).build() : null;
                    /** JDK 인터페이스의 상수도 바깥의 같은 이름을 가린다 */
                    static final String AUTHORITATIVE = "wrong";
                    static abstract class WithJdkParent implements javax.naming.Context, Comparable<String> {
                        Object rules() { return S2Validator.<User>builder().field(AUTHORITATIVE).build(); }
                    }
                    Object anonymous = new Object() {
                        static final String SHADOWED = "name";
                        Object rules() { return S2Validator.<User>builder().field(SHADOWED).build(); }
                    };
                }
                """);

        String output = runner().build().getOutput();
        assertFalse(output.contains("Criterion Warning"), output);
    }
}
