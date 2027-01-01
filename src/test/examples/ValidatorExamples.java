package docs;

import static org.junit.jupiter.api.Assertions.*;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.ResponseEntity;
import org.springframework.ui.ExtendedModelMap;
import org.springframework.validation.BeanPropertyBindingResult;
import org.springframework.validation.BindingResult;
import org.springframework.validation.DirectFieldBindingResult;
import org.springframework.validation.FieldError;

import io.github.devers2.s2util.core.S2Util;
import io.github.devers2.s2util.json.S2JsonUtil;
import io.github.devers2.s2util.validation.S2BeanValidation;
import io.github.devers2.s2util.validation.S2Operator;
import io.github.devers2.s2util.validation.S2RuleExecutionException;
import io.github.devers2.s2util.validation.S2RuleType;
import io.github.devers2.s2util.validation.S2ValidationException;
import io.github.devers2.s2util.validation.S2ValidationResult;
import io.github.devers2.s2util.validation.S2Validator;
import io.github.devers2.s2util.validation.S2Validator.S2ValidationError;
import io.github.devers2.s2util.validation.spring.S2BindValidator;

/** 검증기 문서(GUIDE_VALIDATOR·README·MANUAL 1~5 장·s2-validator README)의 예제. "//@" 줄이 문서의 예제로 바뀐다(build.gradle.kts 의 generateDocExamples) */
class ValidatorExamples {

    // ---- 예제가 쓰는 클래스 ----

    public static class UserDTO {
        String id = "user1";
        String name = "Hong";
        String email = "user@example.com";
        Integer age = 30;
        String password = "secret123";
    }

    public static class UserVO {
        String userId;
        String userPw;
        String email;

        void setUserId(String userId) {
            this.userId = userId;
        }

        void setUserPw(String userPw) {
            this.userPw = userPw;
        }

        void setEmail(String email) {
            this.email = email;
        }
    }

    public static class PaymentDTO {
        String paymentMethod;
        String cardNumber;
        String taxId;
        boolean isBusiness;

        public boolean isBusiness() {
            return isBusiness;
        }
    }

    public static class RegisterDTO {
        String password = "secret123";
        String confirmPassword;
        String startDate = "2027-01-10";
        String endDate;
    }

    public static class ShippingDTO {
        String address;
    }

    public static class ItemDTO {
        String name;
        Integer price;
        LocalDate deliveryDate;
        boolean giftWrap;
        String giftMessage;
    }

    public static class OrderDTO {
        String orderId = "O-1";
        LocalDate orderDate = LocalDate.of(2027, 1, 10);
        List<ItemDTO> items = List.of(new ItemDTO());
        ShippingDTO shippingInfo = new ShippingDTO();

        boolean isPayable() {
            return true;
        }
    }

    public static class AddressVO {
        String zipCode;
        String street;
    }

    public static class ItemVO {
        String itemId;
        Integer quantity = 0;
    }

    public static class OrderVO {
        String orderId;
        AddressVO shippingAddress = new AddressVO();
        List<ItemVO> items = List.of(new ItemVO());
    }

    public static class JoinForm {
        @jakarta.validation.constraints.NotBlank
        String name;
        String type = "VIP";
        String vipCode;
    }

    public static class SignupCommand {
        String userId;
    }

    static class RuleRepository {
        String findJson(String name) {
            return "{\"schemaVersion\":1,\"fields\":[{\"name\":\"userId\",\"label\":\"ID\",\"rules\":[{\"type\":\"REQUIRED\"}]}]}";
        }
    }

    static class Log {
        final List<Object> fields = new ArrayList<>();

        void warn(String format, Object field, Object message) {
            fields.add(field);
        }
    }

    // ---- 도우미 ----

    static Map<String, Object> form(Object... entries) {
        var form = new HashMap<String, Object>();
        for (int i = 0; i < entries.length; i += 2) {
            form.put((String) entries[i], entries[i + 1]);
        }
        return form;
    }

    /** 오류가 난 필드 이름(이름 순) */
    static <T> List<String> failed(S2Validator<T> validator, T target) {
        return validator.validateAll(target, Locale.KOREAN).getErrors().stream().map(S2ValidationError::fieldName).distinct().sorted().toList();
    }

    static <T> String firstMessage(S2Validator<T> validator, T target, Locale locale) {
        return validator.validateAll(target, locale).getErrors().get(0).defaultMessage();
    }

    final Locale locale = Locale.KOREAN;
    Locale before;

    @BeforeEach
    void setUp() {
        before = Locale.getDefault();
    }

    @AfterEach
    void reset() {
        Locale.setDefault(before);
        S2Validator.resetAll();
    }

    // ---- 즉시 검증 ----

    @Test
    void immediateValidation() {
        var userInput = form("email", "user@example.com", "age", 30, "name", "Hong", "phone", "010");
        {
            //@example GUIDE_VALIDATOR: // Returns true/false instead of throwing
            assertTrue(isValid);
        }
        {
            //@example MANUAL: .field("phone",
            assertTrue(isValid);
        }
    }

    @Test
    void immediateValidationInTheReadme() {
        var log = new Log();
        var command = form("name", "Hong", "birthDate", "20000101", "age", 30);
        {
            //@example README: errors.forEach(err -> log.warn(
            assertTrue(isValid);
        }
        command.remove("age"); // 나이가 비면 람다만으로는 통과하므로 REQUIRED 가 있어야 한다
        assertThrows(S2ValidationException.class, () -> {
            //@example README: errors.forEach(err -> log.warn(
        });
    }

    @Test
    void immediateValidationInTheModuleReadme() {
        var out = System.out;
        System.setOut(new java.io.PrintStream(java.io.OutputStream.nullOutputStream()));
        try {
            //@example s2-validator/README: data.put("userId", "admin");
            assertTrue(isValid);
        } finally {
            System.setOut(out);
        }
    }

    @Test
    void singleValues() {
        var userInput = "Hong";
        var order = new OrderDTO();
        {
            //@example MANUAL: order.isPayable()
            assertTrue(isValidEmail);
        }
        {
            //@example s2-validator/README: boolean isAdult =
            assertTrue(isValidEmail);
            assertTrue(isAdult);
        }
    }

    // ---- 설계도 ----

    @Test
    void blueprints() {
        var userA = new UserDTO();
        var userB = new UserDTO();
        var userC = new UserDTO();
        {
            //@example GUIDE_VALIDATOR: schema.validate(userC);
            userA.password = null;
            assertEquals(List.of("password"), failed(schema, userA));
        }
        {
            //@example MANUAL: schema.validate(userB);
            userA.id = null;
            assertEquals(List.of("id"), failed(schema, userA));
        }
        {
            //@example s2-validator/README: user.setUserPw("pass1234");
            assertTrue(isValid);
            user.setUserPw(null);
            assertEquals(List.of("userPw"), failed(userValidator, user));
        }
    }

    // ---- 규칙 ----

    @Test
    void builtInRules() {
        var rules = S2Validator.<Map<String, Object>>builder()
                //@example GUIDE_VALIDATOR: // >= 0
                .build();
        assertEquals(List.of(), failed(rules, form("email", "user@example.com", "age", 30, "password", "secret123")));
        assertEquals(List.of("age", "email", "password"), failed(rules, form("email", "", "age", -1, "password", "short")));

        var strong = S2Validator.<Map<String, Object>>builder()
                //@example MANUAL: "^(?=.*[a-z])(?=.*[A-Z])
        assertEquals(List.of(), failed(strong.build(), form("password", "Secret123!")));
        assertEquals(List.of("password"), failed(strong.build(), form("password", "secret123")));
    }

    @Test
    void paths() {
        var rules = S2Validator.<Map<String, Object>>builder()
                //@example GUIDE_VALIDATOR: .field("user.address.street"
                .build();
        var target = form("user", form("address", form("street", "")), "orders", List.of(form("totalPrice", 10)),
                "items", List.of(form("price", 1), form("price", -1)));
        assertEquals(List.of("items[1].price", "orders[0].totalPrice", "user.address.street"), failed(rules, target));
    }

    @Test
    void nestedValidators() {
        {
            //@example GUIDE_VALIDATOR: S2Validator<ShippingDTO> shippingValidator
            assertEquals(List.of("items[0].name", "shippingInfo.address"), failed(orderValidator, new OrderDTO()));
        }
        {
            var shippingValidator = S2Validator.<ShippingDTO>builder().field("address", "Address").build();
            //@example MANUAL: .rule(S2RuleType.NESTED, shippingValidator)
            assertNotNull(itemValidator);
        }
        {
            //@example s2-validator/README: S2Validator<OrderVO> orderValidator
            assertEquals(List.of("items[0].itemId", "items[0].quantity", "orderId", "shippingAddress.street", "shippingAddress.zipCode"),
                    failed(orderValidator, new OrderVO()));
            assertEquals(List.of("user.address.street", "users[0].name"), failed(dotValidator, form("users", List.of(form("name", "")))));
            var products = form("products", List.of(form("type", "NORMAL", "price", -1), form("type", "GIFT", "price", -1)));
            assertEquals(List.of("products[0].name", "products[0].price", "products[1].name"), failed(wildcardValidator, products));
        }
    }

    @Test
    void rowRulesReadTheRootToo() {
        S2Validator<OrderDTO> rules =
                //@example MANUAL: .when("giftWrap", true)
        var order = new OrderDTO();
        order.items.get(0).deliveryDate = LocalDate.of(2027, 1, 9);
        order.items.get(0).giftWrap = true;
        assertEquals(List.of("items[0].deliveryDate", "items[0].giftMessage"), failed(rules, order));
    }

    // ---- 조건 ----

    @Test
    void conditions() {
        S2Validator<PaymentDTO> payment =
                //@example MANUAL: .and("isBusiness", true)
        var target = new PaymentDTO();
        target.paymentMethod = "CARD";
        assertEquals(List.of("cardNumber"), failed(payment, target));
        target.cardNumber = "1234";
        assertEquals(List.of("cardNumber"), failed(payment, target));
        target.paymentMethod = "CASH"; // when 은 뒤에 적은 규칙까지 모두 조건부로 만든다
        assertEquals(List.of(), failed(payment, target));

        var separate = S2Validator.<Map<String, Object>>builder()
                //@example MANUAL: .field("cardNumber").rule(S2RuleType.LENGTH, 16)
                .build();
        assertEquals(List.of("cardNumber"), failed(separate, form("paymentMethod", "CASH", "cardNumber", "1234")));
        assertEquals(List.of("cardNumber"), failed(separate, form("paymentMethod", "CARD")));
        assertEquals(List.of(), failed(separate, form("paymentMethod", "CASH")));

        var operators = S2Validator.<Map<String, Object>>builder()
                //@example MANUAL: S2Operator.LT, 14
                .build();
        assertEquals(List.of("guardianName", "memo", "phone", "reason"),
                failed(operators, form("age", 13, "status", "HOLD", "type", "VIP", "amount", 1000000)));
        assertEquals(List.of(), failed(operators, form("age", 14, "status", "OK", "type", "NORMAL", "email", "a@b.kr")));
    }

    @Test
    void conditionsInTheModuleReadme() {
        //@example s2-validator/README: .when("useAdvanced", "Y").when("isTest", "true")
        assertEquals(List.of("premiumEmail"), failed(validator, form("isPremium", true)));
        assertEquals(List.of("advancedOption", "otherOption"), failed(validator, form("useAdvanced", "Y", "advancedMode", "FULL")));
        assertEquals(List.of("otherOption"), failed(validator, form("isTest", "true")));
    }

    // ---- 필드 비교와 람다: 빈 값이 통과하지 않아야 한다 ----

    @Test
    void comparedFields() {
        S2Validator<RegisterDTO> register =
                //@example MANUAL: S2Validator.<RegisterDTO>builder()
        var target = new RegisterDTO();
        assertEquals(List.of("confirmPassword"), failed(register, target));
        target.confirmPassword = "other";
        target.endDate = "2027-01-09";
        assertEquals(List.of("confirmPassword", "endDate"), failed(register, target));
        target.confirmPassword = target.password;
        target.endDate = "2027-01-11";
        assertEquals(List.of(), failed(register, target));
    }

    @Test
    void comparedFieldsInTheModuleReadme() {
        List<S2ValidationError> errors = new ArrayList<>();
        //@example s2-validator/README: form.put("startDate"
        assertEquals(List.of(), errors);
        {
            //@part s2-validator/README: S2RuleType.DATE_BEFORE, "endDate"
        }
        form.put("confirmPassword", "");
        //@part s2-validator/README: S2RuleType.DATE_BEFORE, "endDate"
        //@part s2-validator/README: .rule((value, target) -> {
        assertEquals(List.of("confirmPassword", "confirmPassword"), errors.stream().map(S2ValidationError::fieldName).toList());
    }

    @Test
    void lambdas() {
        var guide = S2Validator.<Map<String, Object>>builder()
                //@example GUIDE_VALIDATOR: S2Util.getValue(target, "primaryContact")
                .build();
        assertEquals(List.of("age", "confirmPassword", "secondaryContact"), failed(guide, form("password", "secret123")));
        assertEquals(List.of(), failed(guide, form("age", 18, "password", "a", "confirmPassword", "a", "primaryContact", "010")));
        assertEquals(List.of("age", "confirmPassword", "endDate"), failed(guide, form("age", 17, "password", "a", "confirmPassword", "b",
                "startDate", "2027-01-02", "endDate", "2027-01-01", "secondaryContact", "010")));

        var manual = S2Validator.<Map<String, Object>>builder()
                //@example MANUAL: S2Util.getValue(target, "phone")
                .build();
        assertEquals(List.of("age", "backupEmail", "deliveryDate"), failed(manual, form()));
        assertEquals(List.of(), failed(manual, form("age", 19, "phone", "010", "orderDate", LocalDate.of(2027, 1, 1),
                "deliveryDate", LocalDate.of(2027, 1, 2))));
    }

    // ---- 메시지 ----

    @Test
    void messages() {
        var defaults = S2Validator.<Map<String, Object>>builder()
                //@part GUIDE_VALIDATOR: .message("有効なメールアドレスを入力してください。"
                .build();
        var wrongEmail = form("email", "x");
        assertEquals("Please enter a valid email address.", firstMessage(defaults, wrongEmail, Locale.ENGLISH));
        assertEquals("有効なメールアドレスを入力してください。", firstMessage(defaults, wrongEmail, Locale.JAPANESE));

        var all = S2Validator.<Map<String, Object>>builder()
                //@example GUIDE_VALIDATOR: "validation.email.invalid"
                //@example GUIDE_VALIDATOR: Locale.FRANCE
                //@part MANUAL: "err.required"
                //@example MANUAL: "err.adult"
                //@example MANUAL: "#{term.email}"
                .build();
        assertFalse(all.validateAll(form(), Locale.KOREAN).isValid());
    }

    @Test
    void koreanParticles() {
        var guide = S2Validator.<Map<String, Object>>builder()
                //@part GUIDE_VALIDATOR: .field("id",
                //@part GUIDE_VALIDATOR: .field("name", "이름")
                .build();
        var messages = guide.validateAll(form(), Locale.KOREAN).getErrors().stream().map(S2ValidationError::defaultMessage).toList();
        assertTrue(messages.contains("이름은 필수입니다."), messages.toString());

        var manual = S2Validator.<Map<String, Object>>builder()
                //@example MANUAL: .ko("{0|으로} 배정할
                .build();
        messages = manual.validateAll(form(), Locale.KOREAN).getErrors().stream().map(S2ValidationError::defaultMessage).toList();
        assertEquals("총괄로 배정할 참여자를 선택해주세요.", messages.get(3));
    }

    @Test
    void messagesInTheModuleReadme() {
        //@example s2-validator/README: S2Validator.setValidationBundle("messages/validation");
        assertEquals(List.of("email", "userId", "userPw"), failed(validator, user("", "short", "x")));
    }

    static UserVO user(String id, String password, String email) {
        var user = new UserVO();
        user.userId = id;
        user.userPw = password;
        user.email = email;
        return user;
    }

    @Test
    void bundleName() {
        //@part MANUAL: S2BindValidator.setValidationBundle("messages");
        assertNotNull(S2Validator.<Map<String, Object>>builder());
    }

    // ---- 결과를 다루는 방법 ----

    ResponseEntity<?> rest(S2Validator<UserDTO> RULES, UserDTO command) {
        //@example GUIDE_VALIDATOR: result.throwIfInvalid();
        return ResponseEntity.ok().build();
    }

    ResponseEntity<?> restInTheManual(S2Validator<UserDTO> USER_RULES, UserDTO user) {
        //@example MANUAL: USER_RULES.validateAll(user, locale)
        return ResponseEntity.ok().build();
    }

    @Test
    void errorsAsAResponse() {
        var rules = S2Validator.<UserDTO>builder().field("email", "Email").rule(S2RuleType.EMAIL).build();
        var wrong = new UserDTO();
        wrong.email = "x";
        assertEquals(400, rest(rules, wrong).getStatusCode().value());
        assertEquals(200, rest(rules, new UserDTO()).getStatusCode().value());
        assertEquals(java.util.Set.of("email"), ((Map<?, ?>) restInTheManual(rules, wrong).getBody()).keySet());
    }

    @Test
    void exceptionsAndBindingResult() {
        var data = form("email", "x");
        //@example GUIDE_VALIDATOR: } catch (S2RuleExecutionException e) {
        var result = new BeanPropertyBindingResult(data, "data");
        result.addError(new FieldError("data", "email", ""));
        //@example GUIDE_VALIDATOR: result.getAllErrors().forEach(
    }

    // ---- JSON·Bean Validation ----

    @Test
    void rulesFromJson() {
        var ruleRepository = new RuleRepository();
        var command = new SignupCommand();
        BindingResult bindingResult = new DirectFieldBindingResult(command, "command");
        //@example MANUAL: S2Validator.fromJson(json);
        assertEquals(1, bindingResult.getErrorCount());
        //@example MANUAL: S2JsonUtil.Feature.JSON5);
        assertEquals(List.of("memo"), failed(v, form("memo", "x".repeat(501))));
    }

    @Test
    void rulesFromBeanValidation() {
        var model = new ExtendedModelMap();
        //@example MANUAL: S2Validator<JoinForm> withExtra
        assertTrue(model.get("rules").toString().contains("name"));
        assertEquals(List.of("name", "vipCode"), failed(withExtra, new JoinForm()));
    }
}
