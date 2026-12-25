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
 * 타입 이름을 Java 와 같은 순서로 찾아, 이름이 같은 다른 타입의 필드로 정상 코드를 막지 않는지 확인한다. 각 시험은 바로 옆의 실제 오타가
 * 여전히 오류인지도 함께 본다.
 */
public class TypeResolutionTest {

    @TempDir
    Path projectDir;

    @BeforeEach
    void setUp() throws IOException {
        Files.writeString(projectDir.resolve("settings.gradle"), "rootProject.name = 'types'\n");
        Files.writeString(projectDir.resolve("build.gradle"),
                "plugins {\n    id 'java'\n    id 'io.github.devers2.validator'\n}\n");
    }

    private void write(String path, String content) throws IOException {
        Path file = projectDir.resolve(path);
        Files.createDirectories(file.getParent());
        Files.writeString(file, content);
    }

    private String check(boolean fails, String... args) {
        String[] arguments = args.length > 0 ? args : new String[] { "checkS2Validators" };
        GradleRunner runner = GradleRunner.create().withProjectDir(projectDir.toFile()).withPluginClasspath().withArguments(arguments);
        return (fails ? runner.buildAndFail() : runner.build()).getOutput();
    }

    /** 정상 필드만 쓴 코드는 통과하고, 같은 자리의 오타는 오류여야 한다 */
    private void passesButCatchesTypo(String path, String source, String goodField, String typo) throws IOException {
        write(path, source);
        check(false);
        write(path, source.replace("\"" + goodField + "\"", "\"" + typo + "\""));
        assertTrue(check(true).contains("'" + typo.substring(typo.lastIndexOf('.') + 1) + "'"));
    }

    @Test
    void siblingNestedTypesWithTheSameNameAreNotMixed() throws IOException {
        passesButCatchesTypo("src/main/java/app/OrderForms.java", """
                package app;
                import java.util.List;
                class OrderForms {
                    static class CreateForm { List<Item> items; static class Item { String name; } }
                    static class UpdateForm { List<Item> items; static class Item { Long id; String name; } }
                    Object rules() { return S2Validator.<UpdateForm>builder().field("items[].id").build(); }
                }
                """, "items[].id", "items[].idd");
    }

    @Test
    void importedTypeWinsOverAnUnrelatedNestedType() throws IOException {
        write("src/main/java/app/dto/Address.java", "package app.dto;\npublic class Address { String city; }\n");
        passesButCatchesTypo("src/main/java/app/MemberService.java", """
                package app;
                import app.dto.Address;
                class MemberService {
                    Object rules() { return S2Validator.<Address>builder().field("city").build(); }
                    static class Legacy { static class Address { String line1; } }
                }
                """, "city", "citi");
    }

    @Test
    void memberTypeInheritedFromASuperclassWinsOverTheSamePackage() throws IOException {
        write("src/main/java/app/BaseForm.java", "package app;\nclass BaseForm { static class Item { String name; } }\n");
        write("src/main/java/app/Item.java", "package app;\nclass Item { String other; }\n");
        write("src/main/java/app/OrderForm.java",
                "package app;\nimport java.util.List;\nclass OrderForm extends BaseForm { List<Item> items; }\n");
        passesButCatchesTypo("src/main/java/app/Rules.java", """
                package app;
                class Rules { Object rules() { return S2Validator.<OrderForm>builder().field("items[].name").build(); } }
                """, "items[].name", "items[].other");
    }

    @Test
    void localRecordIsNotCheckedAgainstAnotherType() throws IOException {
        write("src/main/java/app/Form.java", "package app;\nclass Form { String other; }\n");
        write("src/main/java/app/Rules.java", """
                package app;
                class Rules {
                    Object rules() {
                        record Form(String name) { }
                        return S2Validator.<Form>builder().field("name").build();
                    }
                }
                """);
        check(false);
    }

    @Test
    void classesWhoseNameEndsWithS2ValidatorAreNotTheLibrary() throws IOException {
        write("src/main/java/app/OrderS2Validator.java", """
                package app;
                class OrderS2Validator {
                    static void check(Object order) { }
                    void use(Object order) { OrderS2Validator.check(order); }
                }
                """);
        check(false);
        write("src/main/java/app/Dead.java",
                "package app;\nclass Dead { void use(Object v) { io.github.devers2.s2util.validation.S2Validator.check(v); } }\n");
        assertTrue(check(true).contains("죽은 코드"));
    }

    @Test
    void propertyNamesMadeByLombokAndEnumsAreKnown() throws IOException {
        write("src/main/java/app/UserForm.java",
                "package app;\nimport lombok.Data;\n@Data class UserForm { private boolean isActive; Status status; }\n");
        write("src/main/java/app/Status.java", "package app;\nenum Status { READY; String label; }\n");
        passesButCatchesTypo("src/main/java/app/Rules.java", """
                package app;
                class Rules {
                    Object rules() {
                        return S2Validator.<UserForm>builder().field("active").field("isActive").field("status.name").build();
                    }
                }
                """, "active", "actve");
    }

    @Test
    void fieldOfASubclassIsAWarningButATypoIsAnError() throws IOException {
        write("src/main/java/app/Payment.java", "package app;\nclass Payment { String type; }\n");
        write("src/main/java/app/CardPayment.java", "package app;\nclass CardPayment extends Payment { String cardNo; }\n");
        write("src/main/java/app/Order.java", "package app;\nclass Order { Payment payment; }\n");
        passesButCatchesTypo("src/main/java/app/Rules.java", """
                package app;
                class Rules { Object rules() { return S2Validator.<Order>builder().field("payment.cardNo").build(); } }
                """, "payment.cardNo", "payment.cardNoo");
    }

    /** 하위 클래스가 재정의한 getter 는 더 좁은 타입을 돌려줄 수 있고, 실행 시에는 그 타입의 값이 읽힌다 */
    @Test
    void getterOverriddenWithANarrowerTypeIsFollowed() throws IOException {
        write("src/main/java/app/Address.java", "package app;\nclass Address { String city; }\n");
        write("src/main/java/app/DetailAddress.java", "package app;\nclass DetailAddress extends Address { String zip; }\n");
        write("src/main/java/app/BaseForm.java",
                "package app;\nclass BaseForm { protected Address address; Address getAddress() { return address; } }\n");
        write("src/main/java/app/OrderForm.java", """
                package app;
                class OrderForm extends BaseForm {
                    @Override DetailAddress getAddress() { return (DetailAddress) address; }
                }
                """);
        String source = """
                package app;
                class Rules { Object rules() { return S2Validator.<OrderForm>builder().field("address.zip").field("address.city").build(); } }
                """;
        passesButCatchesTypo("src/main/java/app/Rules.java", source, "address.zip", "address.zipp");
        write("src/main/java/app/Rules.java", source);
        assertFalse(check(false).contains("'zip'"));
    }

    /** 타입 변수와 이름이 같은 클래스가 있어도 그 클래스로 검사하지 않는다 */
    @Test
    void typeVariablesAreNotClassesOfTheSameName() throws IOException {
        write("src/main/java/app/T.java", "package app;\nclass T { String other; }\n");
        write("src/main/java/app/Page.java", "package app;\nimport java.util.List;\nclass Page<T> { int size; List<T> rows; }\n");
        write("src/main/java/app/Item.java", "package app;\nclass Item { String name; }\n");
        passesButCatchesTypo("src/main/java/app/Rules.java", """
                package app;
                class Rules {
                    static <T extends Item> Object base() { return S2Validator.<T>builder().field("name").build(); }
                    Object page() { return S2Validator.<Page<Item>>builder().field("rows[].name").field("size").build(); }
                }
                """, "size", "sise");
    }

    @Test
    void theModulesOwnClassIsUsedWhenModulesShareAName() throws IOException {
        Files.writeString(projectDir.resolve("settings.gradle"), "rootProject.name = 'multi'\ninclude 'a-api', 'b-admin'\n");
        for (String module : new String[] { "a-api", "b-admin" }) {
            write(module + "/build.gradle", "plugins {\n    id 'java'\n    id 'io.github.devers2.validator'\n}\n");
        }
        write("a-api/src/main/java/app/MemberForm.java", "package app;\nclass MemberForm { String name; }\n");
        write("b-admin/src/main/java/app/MemberForm.java", "package app;\nclass MemberForm { String name; String adminMemo; }\n");
        write("b-admin/src/main/java/app/Rules.java", """
                package app;
                class Rules { Object rules() { return S2Validator.<MemberForm>builder().field("adminMemo").build(); } }
                """);

        assertFalse(check(false, ":b-admin:checkS2Validators").contains("'adminMemo'"));
    }
}
