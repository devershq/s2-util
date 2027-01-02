package io.github.devers2.s2util.validation;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.Test;
import org.springframework.boot.autoconfigure.AutoConfiguration;
import org.springframework.boot.context.annotation.ImportCandidates;
import org.springframework.context.annotation.AnnotationConfigApplicationContext;
import org.springframework.context.support.StaticMessageSource;
import org.springframework.core.env.MapPropertySource;

import io.github.devers2.s2util.core.S2StringUtil;
import io.github.devers2.s2util.core.S2ThreadUtil;
import io.github.devers2.s2util.validation.spring.S2ValidatorAutoConfiguration;

/**
 * The Spring Boot auto-configuration applies {@code s2.validator.*}, looks messages up in Spring's MessageSource, and
 * resets the global settings when the context closes.
 *
 * <p>
 * <b>[한국어 설명]</b>
 * </p>
 * Spring Boot 자동 설정이 {@code s2.validator.*}를 적용하고, Spring MessageSource 에서 메시지를 찾으며, 컨텍스트가 닫히면 전역 설정을
 * 초기화하는지 확인합니다.
 */
public class SpringBootAutoConfigurationTest {

    @AfterEach
    void reset() {
        S2Validator.resetAll();
    }

    private static AnnotationConfigApplicationContext context(Map<String, Object> properties, StaticMessageSource messages) {
        AnnotationConfigApplicationContext context = new AnnotationConfigApplicationContext();
        context.getEnvironment().getPropertySources().addFirst(new MapPropertySource("test", properties));
        if (messages != null) {
            context.getBeanFactory().registerSingleton("messageSource", messages);
        }
        context.register(S2ValidatorAutoConfiguration.class);
        context.refresh();
        return context;
    }

    private static StaticMessageSource koreanRequiredMessage() {
        StaticMessageSource messages = new StaticMessageSource();
        messages.addMessage("valid.err.required", Locale.KOREAN, "{0|을} 꼭 입력하세요.");
        return messages;
    }

    private static List<String> messages(Locale locale) {
        List<String> result = new ArrayList<>();
        S2Validator.<Map<String, Object>>builder().field("name", "이름").build()
                .validate(Map.of(), e -> result.add(e.defaultMessage()), locale);
        return result;
    }

    @Test
    void messageSourceOverridesBuiltInMessagesUntilTheContextCloses() {
        try (AnnotationConfigApplicationContext ignored = context(Map.of(), koreanRequiredMessage())) {
            Assertions.assertEquals(List.of("이름을 꼭 입력하세요."), messages(Locale.KOREAN));
            // Only a Korean message is defined, so English keeps the built-in text | 한국어 메시지만 있으므로 영어는 내장 문구 유지
            Assertions.assertEquals(List.of("이름 is required."), messages(Locale.ENGLISH));
        }
        Assertions.assertEquals(List.of("이름은 필수 입력 항목입니다."), messages(Locale.KOREAN), "reset after close");
    }

    /** 마지막 컨텍스트가 닫힐 때만 공용 실행기를 정리한다. 다시 쓰면 새로 만들어진다. */
    @Test
    void closingTheLastContextShutsDownTheCommonExecutor() {
        AnnotationConfigApplicationContext first = context(Map.of(), null);
        AnnotationConfigApplicationContext second = context(Map.of(), null);
        var executor = S2ThreadUtil.getCommonExecutor();
        first.close();
        Assertions.assertFalse(executor.isShutdown(), "another context is alive");
        second.close();
        Assertions.assertTrue(executor.isShutdown());
        var renewed = S2ThreadUtil.getCommonExecutor();
        Assertions.assertFalse(renewed.isShutdown());
        S2ThreadUtil.shutdownCommonExecutor();
    }

    /** 공용 실행기에서 작업을 돌리다가 자기가 정리될 때 멈추는 빈 */
    static class Worker implements org.springframework.beans.factory.DisposableBean {
        private final java.util.concurrent.CountDownLatch stopped = new java.util.concurrent.CountDownLatch(1);

        Worker() {
            S2ThreadUtil.getCommonExecutor().execute(() -> {
                try {
                    stopped.await();
                } catch (InterruptedException e) {
                    Thread.currentThread().interrupt();
                }
            });
        }

        @Override
        public void destroy() {
            stopped.countDown();
        }
    }

    /** 앱의 빈을 먼저 정리해야 작업이 멈춘다 — 실행기부터 기다리면 닫는 데 최대 60초가 걸린다. */
    @Test
    void beansAreDestroyedBeforeWaitingForTheCommonExecutor() {
        AnnotationConfigApplicationContext context = new AnnotationConfigApplicationContext();
        context.registerBean(Worker.class);
        context.register(S2ValidatorAutoConfiguration.class);
        context.refresh();
        var executor = S2ThreadUtil.getCommonExecutor();
        Assertions.assertTimeoutPreemptively(java.time.Duration.ofSeconds(10), context::close);
        Assertions.assertTrue(executor.isShutdown());
    }

    /** spring.main.lazy-initialization=true: 모든 빈을 지연 초기화로 바꿔도 설정은 시작할 때 적용된다. */
    @Test
    void settingsAreAppliedWithLazyInitialization() {
        AnnotationConfigApplicationContext context = new AnnotationConfigApplicationContext();
        context.getEnvironment().getPropertySources()
                .addFirst(new MapPropertySource("test", Map.of("s2.validator.default-locale", "ja")));
        context.addBeanFactoryPostProcessor(new org.springframework.boot.LazyInitializationBeanFactoryPostProcessor());
        context.register(S2ValidatorAutoConfiguration.class);
        try (context) {
            context.refresh();
            Assertions.assertEquals(Locale.JAPANESE, S2Validator.getDefaultLocale());
        }
    }

    @Test
    void alwaysUseMessageFormatDoesNotBreakValidation() {
        // spring.messages.always-use-message-format=true 면 Spring 이 {0|을} 을 MessageFormat 으로 읽다 실패한다.
        // 이전에는 검증이 IllegalArgumentException 으로 끝났다 — 이제 그 메시지만 건너뛰고 내장 문구를 쓴다
        StaticMessageSource josa = koreanRequiredMessage();
        josa.setAlwaysUseMessageFormat(true);
        try (AnnotationConfigApplicationContext ignored = context(Map.of(), josa)) {
            Assertions.assertEquals(List.of("이름은 필수 입력 항목입니다."), messages(Locale.KOREAN));
        }
        // 조사 문법이 없는 템플릿은 MessageFormat 을 지나도 그대로 쓰인다
        StaticMessageSource plain = new StaticMessageSource();
        plain.addMessage("valid.err.required", Locale.KOREAN, "{0} 항목을 꼭 입력하세요.");
        plain.setAlwaysUseMessageFormat(true);
        try (AnnotationConfigApplicationContext ignored = context(Map.of(), plain)) {
            Assertions.assertEquals(List.of("이름 항목을 꼭 입력하세요."), messages(Locale.KOREAN));
        }
    }

    @Test
    void closingOneContextKeepsTheSettingsOfAnotherLiveContext() {
        // 한 JVM 에 컨텍스트가 여럿(시험 컨텍스트 캐시·부모/자식)일 때, 먼저 만든 컨텍스트를 닫아도
        // 나중 컨텍스트가 설정한 전역 값은 지워지지 않아야 한다
        AnnotationConfigApplicationContext first = context(Map.of("s2.validator.default-locale", "en",
                "s2.validator.bundle", "first_messages"), null);
        AnnotationConfigApplicationContext second = context(Map.of("s2.validator.default-locale", "ja",
                "s2.validator.bundle", "second_messages"), koreanRequiredMessage());

        first.close();
        Assertions.assertEquals(Locale.JAPANESE, S2Validator.getDefaultLocale());
        Assertions.assertEquals("second_messages", S2Validator.getValidationBundle());
        Assertions.assertEquals(List.of("이름을 꼭 입력하세요."), messages(Locale.KOREAN));

        second.close();
        Assertions.assertEquals(Locale.getDefault(), S2Validator.getDefaultLocale(), "no live context → defaults");
        Assertions.assertNull(S2Validator.getValidationBundle());
        Assertions.assertEquals(List.of("이름은 필수 입력 항목입니다."), messages(Locale.KOREAN));
    }

    /**
     * 시험 컨텍스트 캐시에서는 나중에 만든 컨텍스트가 살아 있는 채로 먼저 만든 컨텍스트를 다시 쓴다. 나중 것에 앱의 MessageSource 가
     * 없으면({@code @WebMvcTest} 는 {@code @Configuration} 을 훑지 않음) 먼저 것의 화면에 메시지 키가 그대로 나왔다.
     */
    @Test
    void messagesMissingInANewerContextComeFromAnotherLiveContext() {
        StaticMessageSource other = new StaticMessageSource();
        other.addMessage("valid.err.required", Locale.KOREAN, "{0|은} 비울 수 없어요.");
        try (AnnotationConfigApplicationContext first = context(Map.of(), koreanRequiredMessage());
                AnnotationConfigApplicationContext ignoredWithoutMessages = context(Map.of(), null)) {
            Assertions.assertEquals(List.of("이름을 꼭 입력하세요."), messages(Locale.KOREAN));
            // 둘 다 아는 키는 나중에 만든 컨텍스트의 문구
            try (AnnotationConfigApplicationContext ignoredLatest = context(Map.of(), other)) {
                Assertions.assertEquals(List.of("이름은 비울 수 없어요."), messages(Locale.KOREAN));
            }
            Assertions.assertEquals(List.of("이름을 꼭 입력하세요."), messages(Locale.KOREAN));
            first.close();
            Assertions.assertEquals(List.of("이름은 필수 입력 항목입니다."), messages(Locale.KOREAN), "a closed context is not consulted");
        }
        Assertions.assertNull(S2Validator.getMessageResolver());
    }

    @Test
    void contextDoesNotTouchSettingsItDoesNotConfigure() {
        // 앱이 직접 설정한 번들은 번들을 설정하지 않는 컨텍스트가 열고 닫혀도 그대로
        S2Validator.setValidationBundle("app_messages");
        try (AnnotationConfigApplicationContext ignored = context(Map.of("s2.validator.default-locale", "en"), null)) {
            Assertions.assertEquals("app_messages", S2Validator.getValidationBundle());
        }
        Assertions.assertEquals("app_messages", S2Validator.getValidationBundle());
    }

    @Test
    void propertiesSetTheDefaultLocale() {
        try (AnnotationConfigApplicationContext ignored = context(Map.of("s2.validator.default-locale", "en"), null)) {
            Assertions.assertEquals(Locale.ENGLISH, S2Validator.getDefaultLocale());
        }
        Assertions.assertEquals(Locale.getDefault(), S2Validator.getDefaultLocale(), "reset after close");
    }

    /** 켜면 서버의 문구와 화면으로 보내는 규칙 JSON 의 문구가 함께 바뀌고, 닫으면 되돌아간다 */
    @Test
    void propertyPicksParticlesAfterEnglishLabels() {
        S2Validator<Map<String, Object>> validator = S2Validator.<Map<String, Object>>builder()
                .field("url", "URL").rule(S2RuleType.REQUIRED).build();
        try (AnnotationConfigApplicationContext ignored = context(Map.of("s2.validator.guess-english-josa", "true"), null)) {
            List<String> messages = new ArrayList<>();
            validator.validate(Map.of(), e -> messages.add(e.defaultMessage()), Locale.KOREAN);
            Assertions.assertEquals(List.of("URL은 필수 입력 항목입니다."), messages);
            Assertions.assertTrue(validator.getRulesJson(Locale.KOREAN).contains("URL은 필수"), validator.getRulesJson(Locale.KOREAN));
            try (AnnotationConfigApplicationContext inner = context(Map.of(), null)) {
                Assertions.assertTrue(S2StringUtil.isGuessEnglishJosa(), "left as it is when unset");
            }
            Assertions.assertTrue(S2StringUtil.isGuessEnglishJosa());
        }
        Assertions.assertTrue(validator.getRulesJson(Locale.KOREAN).contains("URL은(는) 필수"), "reset after close");
    }

    @Test
    void messageSourceCanBeTurnedOffOrTheWholeAutoConfigurationDisabled() {
        try (AnnotationConfigApplicationContext ignored = context(Map.of("s2.validator.use-message-source", "false"),
                koreanRequiredMessage())) {
            Assertions.assertEquals(List.of("이름은 필수 입력 항목입니다."), messages(Locale.KOREAN));
        }
        try (AnnotationConfigApplicationContext context = context(
                Map.of("s2.validator.enabled", "false", "s2.validator.default-locale", "en"), koreanRequiredMessage())) {
            Assertions.assertEquals(0, context.getBeanNamesForType(S2ValidatorAutoConfiguration.Settings.class).length);
            Assertions.assertEquals(List.of("이름은 필수 입력 항목입니다."), messages(Locale.KOREAN));
        }
    }

    @Test
    void useCodeAsDefaultMessageIsNotMistakenForATemplate() {
        StaticMessageSource messages = new StaticMessageSource();
        messages.setUseCodeAsDefaultMessage(true);
        try (AnnotationConfigApplicationContext ignored = context(Map.of(), messages)) {
            Assertions.assertEquals(List.of("이름은 필수 입력 항목입니다."), messages(Locale.KOREAN));
        }
    }

    @Test
    void autoConfigurationIsRegisteredForSpringBoot() {
        List<String> candidates = new ArrayList<>();
        ImportCandidates.load(AutoConfiguration.class, getClass().getClassLoader()).forEach(candidates::add);
        Assertions.assertTrue(candidates.contains(S2ValidatorAutoConfiguration.class.getName()), candidates.toString());
    }

    /** {@code @WebMvcTest} 는 이 목록에 적힌 자동 설정만 불러온다. 없으면 시험의 문구가 운영과 다르다(messages.properties 를 안 봄) */
    @Test
    void autoConfigurationIsRegisteredForTheWebMvcTestSlice() throws IOException {
        for (String annotation : List.of(
                "org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureWebMvc", // Boot 3
                "org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureWebMvc")) { // Boot 4
            try (InputStream list = getClass().getResourceAsStream("/META-INF/spring/" + annotation + ".imports")) {
                Assertions.assertEquals(S2ValidatorAutoConfiguration.class.getName(),
                        new String(list.readAllBytes(), StandardCharsets.UTF_8).trim(), annotation);
            }
        }
    }
}
