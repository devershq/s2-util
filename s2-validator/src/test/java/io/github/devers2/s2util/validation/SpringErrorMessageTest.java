package io.github.devers2.s2util.validation;

import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.MutablePropertyValues;
import org.springframework.context.i18n.LocaleContextHolder;
import org.springframework.context.support.StaticMessageSource;
import org.springframework.validation.BeanPropertyBindingResult;
import org.springframework.validation.BindingResult;
import org.springframework.validation.DataBinder;
import org.springframework.validation.FieldError;
import org.springframework.validation.SimpleErrors;

import io.github.devers2.s2util.validation.spring.S2BindValidator;
import io.github.devers2.s2util.validation.spring.S2SpringValidator;

/**
 * Spring 이 화면에 보여 주는 문구 시험. {@code th:errors}·{@code form:errors} 는 {@code MessageSource.getMessage(오류, 로케일)} 로 문구를
 * 만들므로 여기서도 같은 호출로 확인한다.
 */
class SpringErrorMessageTest {

    public static class Address {
        private String zip;

        public String getZip() {
            return zip;
        }

        public void setZip(String zip) {
            this.zip = zip;
        }
    }

    public static class Member {
        private String name;
        private Integer age;
        private Address address = new Address();

        public String getName() {
            return name;
        }

        public void setName(String name) {
            this.name = name;
        }

        public Integer getAge() {
            return age;
        }

        public void setAge(Integer age) {
            this.age = age;
        }

        public Address getAddress() {
            return address;
        }

        public void setAddress(Address address) {
            this.address = address;
        }
    }

    private final StaticMessageSource messages = new StaticMessageSource();

    @BeforeEach
    void useMessageSource() {
        LocaleContextHolder.setLocale(Locale.KOREAN);
        // 자동 설정(S2ValidatorAutoConfiguration)이 연결하는 방식과 같다: 인자 없이 템플릿 원문을 가져온다
        S2Validator.setMessageResolver((key, locale) -> Optional.ofNullable(messages.getMessage(key, null, null, locale)));
    }

    @AfterEach
    void reset() {
        S2Validator.resetAll();
        LocaleContextHolder.resetLocaleContext();
    }

    private static BindingResult validate(S2Validator<Member> rules, Member member) {
        BindingResult result = new BeanPropertyBindingResult(member, "member");
        S2BindValidator.bind(rules).validate(member, result);
        return result;
    }

    private String shown(FieldError error) {
        return messages.getMessage(error, Locale.KOREAN);
    }

    @Test
    @DisplayName("메시지 번들의 조사 템플릿은 화면에서도 S2 가 완성한 문구로 나온다(예전에는 MessageFormat 예외로 화면이 죽음)")
    void josaTemplateFromMessageSourceIsShownAsCompletedByS2() {
        messages.addMessage("valid.err.required", Locale.KOREAN, "{0|을} 꼭 입력하세요.");
        messages.addMessage("err.adult", Locale.KOREAN, "{0|은} {1}세부터 가능합니다.");
        Member member = new Member();
        member.setAge(3);

        BindingResult result = validate(S2Validator.<Member>builder()
                .field("name", "이름").rule(S2RuleType.REQUIRED)
                .field("age", "나이").rule(S2RuleType.MIN_VALUE, 19, "err.adult")
                .build(), member);

        Assertions.assertEquals("이름을 꼭 입력하세요.", shown(result.getFieldError("name")));
        Assertions.assertEquals("나이는 19세부터 가능합니다.", shown(result.getFieldError("age")));
        Assertions.assertEquals("valid.err.required", result.getFieldError("name").getCode());
        Assertions.assertEquals(3, result.getFieldError("age").getRejectedValue());
    }

    @Test
    @DisplayName("문구의 작은따옴표·중괄호·큰 수가 화면에서도 그대로 나온다")
    void messageTextIsNotParsedAgain() {
        Member member = new Member();
        member.setAge(3);

        BindingResult result = validate(S2Validator.<Member>builder()
                .field("name", "Member's name").rule(S2RuleType.REQUIRED).message("{0} can't be empty. Use '{' to start.")
                .field("age", "나이").rule(S2RuleType.MIN_VALUE, 10000).message("{0} >= {1}")
                .build(), member);

        Assertions.assertEquals("Member's name can't be empty. Use '{' to start.", shown(result.getFieldError("name")));
        Assertions.assertEquals("나이 >= 10000", shown(result.getFieldError("age")));
    }

    @Test
    @DisplayName("규칙에 단 메시지는 같은 키의 번들 문구로 바뀌지 않고, 필드를 정한 Spring 코드로는 바꿀 수 있다")
    void ruleMessageWinsOverBuiltInKeyButSpecificCodeStillWorks() {
        messages.addMessage("valid.err.required", Locale.KOREAN, "번들 문구");
        S2Validator<Member> rules = S2Validator.<Member>builder()
                .field("name", "이름").rule(S2RuleType.REQUIRED).ko("규칙 문구")
                .build();

        Assertions.assertEquals("규칙 문구", shown(validate(rules, new Member()).getFieldError("name")));

        messages.addMessage("valid.err.required.member.name", Locale.KOREAN, "회원 이름은 필수입니다.");
        FieldError error = validate(rules, new Member()).getFieldError("name");
        Assertions.assertEquals("회원 이름은 필수입니다.", shown(error));
        Assertions.assertFalse(Arrays.asList(error.getCodes()).contains("valid.err.required"));
    }

    @Test
    @DisplayName("필드를 정한 Spring 코드의 문구에도 조사 문법을 쓸 수 있고(예전에는 화면이 500), 다른 문구는 Spring 이 완성한다")
    void specificCodeMayUseThePostpositionSyntax() {
        messages.addMessage("valid.err.required.member.name", Locale.KOREAN, "{0|은} 회원에게 꼭 필요합니다.");
        messages.addMessage("valid.err.required.name", Locale.KOREAN, "쓰이지 않는 문구 {0|은}");
        messages.addMessage("valid.err.minvalue.age", Locale.KOREAN, "{0}: {1,number,#,##0} 이상");
        messages.addMessage("valid.err.required.java.lang.String", Locale.KOREAN, "{0|을} 적으십시오.");
        Member member = new Member();
        member.setAge(3);

        BindingResult result = validate(S2Validator.<Member>builder()
                .field("name", "이름").rule(S2RuleType.REQUIRED)
                .field("age", "나이").rule(S2RuleType.MIN_VALUE, 10000)
                .field("address.zip", "우편번호").rule(S2RuleType.REQUIRED)
                .build(), member);

        Assertions.assertEquals("이름은 회원에게 꼭 필요합니다.", shown(result.getFieldError("name")));
        Assertions.assertEquals("valid.err.required", result.getFieldError("name").getCode());
        Assertions.assertEquals("나이: 10,000 이상", shown(result.getFieldError("age")));
        Assertions.assertEquals("우편번호를 적으십시오.", shown(result.getFieldError("address.zip")));
    }

    @Test
    @DisplayName("메시지 키가 없는 람다 규칙의 문구가 같은 키(member.age)로 등록한 라벨로 바뀌지 않는다")
    void labelKeyDoesNotReplaceTheMessageOfALambdaRule() {
        messages.addMessage("member.age", Locale.KOREAN, "나이(라벨)");
        messages.addMessage("age", Locale.KOREAN, "나이(라벨)");
        Member member = new Member();
        member.setAge(3);

        FieldError error = validate(S2Validator.<Member>builder()
                .field("age", "나이").rule((Integer age) -> age >= 19).ko("{0|은} 만 19세 이상이어야 합니다.")
                .build(), member).getFieldError("age");

        Assertions.assertEquals("나이는 만 19세 이상이어야 합니다.", shown(error));
    }

    @Test
    @DisplayName("형식 변환에 실패한 칸에는 Spring 이 남긴 typeMismatch 만 두고 S2 오류를 겹치지 않는다")
    void bindingFailureIsNotReportedTwice() {
        S2Validator<Member> rules = S2Validator.<Member>builder()
                .field("name", "이름").rule(S2RuleType.REQUIRED)
                .field("age", "나이").rule(S2RuleType.REQUIRED)
                .build();
        DataBinder binder = new DataBinder(new Member(), "member");
        binder.addValidators(S2SpringValidator.of(Member.class, rules));

        binder.bind(new MutablePropertyValues(Map.of("age", "스무살")));
        binder.validate();

        List<FieldError> errors = binder.getBindingResult().getFieldErrors();
        Assertions.assertEquals(1, errors.stream().filter(e -> e.getField().equals("age")).count());
        Assertions.assertTrue(binder.getBindingResult().getFieldError("age").isBindingFailure());
        Assertions.assertNotNull(binder.getBindingResult().getFieldError("name"));
    }

    @Test
    @DisplayName("중첩 경로로 검증하면 읽을 수 없는 속성의 오류에도 앞 경로가 붙는다")
    void nestedPathIsKeptForUnreadableProperty() {
        BindingResult result = new BeanPropertyBindingResult(new Member(), "member");
        S2Validator<Address> rules = S2Validator.<Address>builder()
                .field("zip", "우편번호").rule(S2RuleType.REQUIRED)
                .field("zipp", "오타").rule(S2RuleType.REQUIRED)
                .build();

        result.pushNestedPath("address");
        S2SpringValidator.of(Address.class, rules).validate(new Address(), result);
        result.popNestedPath();

        Assertions.assertEquals(List.of("address.zip", "address.zipp"),
                result.getFieldErrors().stream().map(FieldError::getField).toList());
    }

    @Test
    @DisplayName("BindingResult 가 아닌 Errors(SimpleErrors)에서 중첩 경로 오류는 예외 대신 객체 오류로 남는다")
    void simpleErrorsRecordNestedPathAsObjectError() {
        S2Validator<Member> rules = S2Validator.<Member>builder()
                .field("name", "이름").rule(S2RuleType.REQUIRED)
                .field("address.zip", "우편번호").rule(S2RuleType.REQUIRED)
                .build();
        Member member = new Member();
        SimpleErrors errors = new SimpleErrors(member, "member");

        S2SpringValidator.of(Member.class, rules).validate(member, errors);

        Assertions.assertNotNull(errors.getFieldError("name"));
        Assertions.assertEquals(1, errors.getGlobalErrorCount());
        Assertions.assertEquals("우편번호는 필수 입력 항목입니다.", errors.getGlobalError().getDefaultMessage());
    }
}
