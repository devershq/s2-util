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
package io.github.devers2.s2util.validation.spring;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Optional;

import org.springframework.beans.factory.DisposableBean;
import org.springframework.beans.factory.InitializingBean;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.config.BeanFactoryPostProcessor;
import org.springframework.beans.factory.config.ConfigurableListableBeanFactory;
import org.springframework.boot.autoconfigure.AutoConfiguration;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.MessageSource;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Lazy;

import io.github.devers2.s2util.core.S2StringUtil;
import io.github.devers2.s2util.core.S2ThreadUtil;
import io.github.devers2.s2util.core.S2Util;
import io.github.devers2.s2util.log.S2LogManager;
import io.github.devers2.s2util.log.S2Logger;
import io.github.devers2.s2util.validation.S2MessageResolver;
import io.github.devers2.s2util.validation.S2Validator;

/**
 * Spring Boot auto-configuration for s2-validator: adding s2-validator to a Spring Boot application is enough.
 * <p>
 * <b>Optional.</b> Nothing needs to be configured to use the validator: built-in messages and messages set in code
 * ({@code .message()}, {@code .ko()}, {@code .en()}) work as they are. When {@code messages.properties} defines none of
 * the validation keys and no {@code s2.validator.*} property is set, this configuration changes nothing, because
 * missing keys fall back to those messages.
 * </p>
 * <p>
 * <b>Purpose:</b> manage validation messages outside the code. Use it when messages should be translated or reworded in
 * {@code messages.properties} (the files the application already uses for its other messages) without touching the
 * rule definitions, or when the bundle and fallback language should come from {@code application.yml} instead of
 * {@code S2Validator.setValidationBundle(...)}/{@code setDefaultLocale(...)} calls at startup.
 * </p>
 * <ul>
 * <li>Message keys ({@code valid.err.required}, rule keys) are looked up in Spring's {@code MessageSource} first, so
 * {@code messages.properties} (and {@code spring.messages.*}) can override validation messages. Disable with
 * {@code s2.validator.use-message-source=false}.</li>
 * <li>{@code s2.validator.bundle} and {@code s2.validator.default-locale} set the validation bundle and fallback
 * language.</li>
 * <li>The request language already follows Spring MVC's {@code LocaleResolver}: {@link S2BindValidator} reads
 * {@code LocaleContextHolder}.</li>
 * </ul>
 * <p>
 * The validator itself has no Spring dependency. This class is only loaded by Spring Boot (through
 * {@code META-INF/spring/org.springframework.boot.autoconfigure.AutoConfiguration.imports}), and Spring Boot is a
 * compile-only dependency, so applications without Spring are unaffected. The settings are the validator's global
 * settings; they are applied when the context starts and reset when it closes.
 * </p>
 *
 * <p>
 * <b>[한국어 설명]</b>
 * </p>
 * s2-validator 의 Spring Boot 자동 설정입니다. Spring Boot 애플리케이션에 s2-validator 를 추가하기만 하면 됩니다.
 * <p>
 * <b>선택 사항입니다.</b> 검증기를 쓰는 데 설정할 것은 없습니다. 내장 메시지와 코드에서 지정한 메시지({@code .message()}, {@code .ko()},
 * {@code .en()})는 그대로 동작합니다. {@code messages.properties}에 검증 키가 없고 {@code s2.validator.*} 설정도 없으면, 없는 키는 그 메시지로
 * 넘어가므로 이 설정은 아무것도 바꾸지 않습니다.
 * </p>
 * <p>
 * <b>목적:</b> 검증 메시지를 코드 밖에서 관리하는 것입니다. 규칙 정의를 건드리지 않고 애플리케이션이 이미 쓰는 {@code messages.properties}에서
 * 메시지를 번역하거나 문구를 바꾸고 싶을 때, 또는 검증 번들과 대체 언어를 시작 코드의
 * {@code S2Validator.setValidationBundle(...)}/{@code setDefaultLocale(...)} 호출 대신 {@code application.yml}로 정하고 싶을 때 씁니다.
 * </p>
 * <ul>
 * <li>메시지 키({@code valid.err.required}, 규칙 키)를 Spring {@code MessageSource}에서 먼저 찾으므로 {@code messages.properties}
 * ({@code spring.messages.*})로 검증 메시지를 바꿀 수 있습니다. {@code s2.validator.use-message-source=false}로 끕니다.</li>
 * <li>{@code s2.validator.bundle}, {@code s2.validator.default-locale}로 검증 번들과 대체 언어를 설정합니다.</li>
 * <li>요청 언어는 이미 Spring MVC 의 {@code LocaleResolver}를 따릅니다({@link S2BindValidator}가 {@code LocaleContextHolder}를 읽음).</li>
 * </ul>
 * <p>
 * 검증기 자체는 Spring 에 의존하지 않습니다. 이 클래스는 Spring Boot 만 로드하며(AutoConfiguration.imports 경유), Spring Boot 는 컴파일
 * 전용 의존성이라 Spring 이 없는 애플리케이션에는 영향이 없습니다. 설정은 검증기의 전역 설정으로, 컨텍스트가 시작될 때 적용되고 닫힐 때
 * 초기화됩니다.
 * </p>
 *
 * @author devers2
 * @since 2.0.0
 */
@AutoConfiguration
@ConditionalOnProperty(prefix = "s2.validator", name = "enabled", havingValue = "true", matchIfMissing = true)
@EnableConfigurationProperties(S2ValidatorProperties.class)
public class S2ValidatorAutoConfiguration {

    /**
     * Applies the {@code s2.validator.*} settings to the validator for the lifetime of the context.
     *
     * <p>
     * <b>[한국어 설명]</b>
     * </p>
     * 컨텍스트가 살아 있는 동안 {@code s2.validator.*} 설정을 검증기에 적용합니다.
     *
     * @param properties    The bound properties | 바인딩된 설정
     * @param messageSource Spring's message source, if unique | Spring 메시지 소스 (유일할 때)
     * @return The settings lifecycle bean | 설정 생명주기 빈
     */
    @Bean
    @Lazy(false) // 이 빈을 주입받는 곳이 없어 spring.main.lazy-initialization=true 면 만들어지지 않는다
    public Settings s2ValidatorSettings(S2ValidatorProperties properties, ObjectProvider<MessageSource> messageSource) {
        return new Settings(properties, properties.isUseMessageSource() ? messageSource.getIfUnique() : null);
    }

    @Bean
    static CommonExecutorCleanup s2CommonExecutorCleanup() {
        return new CommonExecutorCleanup();
    }

    /**
     * 마지막 컨텍스트가 닫히면 공용 실행기와 그 JVM 종료 훅을 정리한다 — JVM 을 끄지 않는 재배포에서 옛 앱이 메모리에 남지 않게. 쓰지
     * 않았으면 아무 일도 없고, 다시 쓰면 새로 만들어진다.
     * <p>
     * 작업이 끝나기를 기다리므로 앱의 빈이 모두 정리된 뒤여야 한다(자기 destroy() 에서 작업을 멈추는 빈). Spring 은 만든 순서의 반대로
     * 정리하므로, 다른 빈보다 먼저 만들어지는 BeanFactoryPostProcessor 로 둔다.
     */
    static final class CommonExecutorCleanup implements BeanFactoryPostProcessor, DisposableBean {

        @Override
        public void postProcessBeanFactory(ConfigurableListableBeanFactory beanFactory) {
            // 정리만 한다
        }

        @Override
        public void destroy() {
            if (Settings.noneLive()) {
                S2ThreadUtil.shutdownCommonExecutor();
            }
        }
    }

    /**
     * Applies the settings on start and resets what it set on close, so contexts started one after another (tests) do
     * not leak settings.
     *
     * <p>
     * <b>[한국어 설명]</b>
     * </p>
     * 시작 시 설정을 적용하고 종료 시 자신이 설정한 것만 초기화합니다. 차례로 시작되는 컨텍스트(시험)에 설정이 남지 않습니다.
     */
    public static final class Settings implements InitializingBean, DisposableBean {

        private final S2ValidatorProperties properties;
        private final MessageSource messageSource;

        Settings(S2ValidatorProperties properties, MessageSource messageSource) {
            this.properties = properties;
            this.messageSource = messageSource;
        }

        // 이 컨텍스트가 적용할 값(설정하지 않은 항목은 null)
        private String bundle;
        private Locale locale;
        private S2MessageResolver resolver;
        private Boolean guessEnglishJosa;

        // 한 JVM 에 살아 있는 컨텍스트들(만든 순서). 전역 값은 항목마다 "그 값을 설정한 가장 최근의 살아 있는 컨텍스트" 것으로
        // 맞추고, 없으면 기본값으로 되돌린다 — 시험 컨텍스트 캐시·부모/자식처럼 컨텍스트가 여럿이어도 서로의 값을 지우지 않는다.
        // 메시지는 최근 컨텍스트가 모르는 키면 그 앞의 컨텍스트에서도 찾는다(inOrder)
        private static final List<Settings> LIVE = new ArrayList<>();

        @Override
        public void afterPropertiesSet() {
            if (properties.getBundle() != null && !properties.getBundle().isBlank()) {
                bundle = properties.getBundle().trim();
            }
            locale = properties.getDefaultLocale();
            guessEnglishJosa = properties.getGuessEnglishJosa();
            if (messageSource != null) {
                resolver = messageSourceResolver(messageSource);
            }
            synchronized (LIVE) {
                LIVE.add(this);
                apply(this);
            }
        }

        @Override
        public void destroy() {
            synchronized (LIVE) {
                if (LIVE.remove(this)) {
                    apply(this);
                }
            }
        }

        private static boolean noneLive() {
            synchronized (LIVE) {
                return LIVE.isEmpty();
            }
        }

        // changed 가 설정한 항목만 다시 맞춘다(설정하지 않은 항목은 건드리지 않음 — 앱이 직접 설정한 값을 지우지 않도록)
        private static void apply(Settings changed) {
            String latestBundle = null;
            Locale latestLocale = null;
            Boolean latestGuess = null;
            List<S2MessageResolver> resolvers = new ArrayList<>(); // 최근 컨텍스트부터
            for (Settings settings : LIVE) {
                latestBundle = settings.bundle != null ? settings.bundle : latestBundle;
                latestLocale = settings.locale != null ? settings.locale : latestLocale;
                latestGuess = settings.guessEnglishJosa != null ? settings.guessEnglishJosa : latestGuess;
                if (settings.resolver != null) {
                    resolvers.add(0, settings.resolver);
                }
            }
            if (changed.bundle != null) {
                if (latestBundle != null) {
                    S2Validator.setValidationBundle(latestBundle);
                } else {
                    S2Validator.resetValidationBundle();
                }
            }
            if (changed.locale != null) {
                if (latestLocale != null) {
                    S2Validator.setDefaultLocale(latestLocale);
                } else {
                    S2Validator.resetDefaultLocale();
                }
            }
            if (changed.guessEnglishJosa != null) {
                S2StringUtil.setGuessEnglishJosa(Boolean.TRUE.equals(latestGuess));
            }
            if (changed.resolver != null) {
                if (!resolvers.isEmpty()) {
                    S2Validator.setMessageResolver(inOrder(resolvers));
                } else {
                    S2Validator.resetMessageResolver();
                }
            }
        }

        // 앞의 것부터 키를 아는 조회기를 쓴다. 시험에서는 앱의 MessageSource 설정이 빠진 컨텍스트(@WebMvcTest)가 나중에 만들어진 채로 먼저
        // 만든 컨텍스트를 다시 쓰므로, 최근 것만 보면 화면에 메시지 키가 그대로 나온다
        private static S2MessageResolver inOrder(List<S2MessageResolver> resolvers) {
            if (resolvers.size() == 1) {
                return resolvers.get(0);
            }
            return (key, locale) -> {
                for (S2MessageResolver resolver : resolvers) {
                    Optional<String> found = resolver.resolve(key, locale);
                    if (found.isPresent()) {
                        return found;
                    }
                }
                return Optional.empty();
            };
        }

        /**
         * Returns the raw template without MessageFormat processing (no arguments are passed). A result equal to the key
         * is treated as missing, because {@code spring.messages.use-code-as-default-message} returns the key itself.
         */
        private static S2MessageResolver messageSourceResolver(MessageSource messageSource) {
            return (key, locale) -> {
                String message;
                try {
                    message = messageSource.getMessage(key, null, null, locale);
                } catch (IllegalArgumentException e) {
                    // spring.messages.always-use-message-format=true 면 Spring 이 템플릿을 MessageFormat 으로 읽어 {0|은} 에서 실패한다.
                    // 검증이 예외로 끝나지 않도록 이 메시지는 건너뛰고 검증 번들·기본 메시지를 쓴다
                    warnUnparsableMessage(key, e);
                    return Optional.empty();
                }
                return message == null || message.equals(key) ? Optional.empty() : Optional.of(message);
            };
        }

        private static final java.util.concurrent.atomic.AtomicBoolean UNPARSABLE_WARNED = new java.util.concurrent.atomic.AtomicBoolean();

        private static void warnUnparsableMessage(String key, IllegalArgumentException e) {
            if (!UNPARSABLE_WARNED.compareAndSet(false, true)) {
                return;
            }
            S2Logger logger = S2LogManager.getLogger(S2ValidatorAutoConfiguration.class);
            if (S2Util.isKorean()) {
                logger.warn("MessageSource 가 검증 메시지 '{}' 를 MessageFormat 으로 읽지 못해 검증 번들·기본 메시지를 씁니다({}). "
                        + "spring.messages.always-use-message-format=true 이면 {0|은} 같은 조사 문법을 쓸 수 없습니다 — 이 설정을 끄거나 "
                        + "검증 메시지를 s2.validator.bundle 로 분리하십시오. (이 경고는 한 번만 출력)", key, e.getMessage());
            } else {
                logger.warn("MessageSource could not read validation message '{}' as a MessageFormat, so the validation bundle or "
                        + "default message is used ({}). With spring.messages.always-use-message-format=true the postposition "
                        + "syntax such as {0|은} cannot be used; turn that setting off or move validation messages to "
                        + "s2.validator.bundle. (logged once)", key, e.getMessage());
            }
        }
    }
}
