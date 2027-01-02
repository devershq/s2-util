# S2Util 사용자 매뉴얼 (User Manual) 🚀

🌐 [English](./MANUAL.md) | **한국어**

> **한 번 정의하고, 어디서나 검증한다 (Write Once, Validate Anywhere).**
> S2Util은 서버(Java)와 브라우저(JavaScript)가 같은 규칙으로 검증하고, MethodHandle 기반 객체 매핑, 캐시, 스레드 유틸리티, 안전한 동적 JPQL 생성을 제공하는 유틸리티 제품군입니다.

---

## 📑 목차 (Table of Contents)

1. [설치 및 인프라 설정](#1-설치-및-인프라-설정)
   - [1-1. 의존성 및 모듈 구성](#1-1-의존성-및-모듈-구성)
   - [1-2. S2Validator 정적 분석 플러그인 & Dead Code 감지](#1-2-s2validator-정적-분석-플러그인--dead-code-감지-)
   - [1-3. 전역 메시지 번들 설정 (선택 사항)](#1-3-전역-메시지-번들-설정-선택-사항)
   - [1-4. Spring Boot 자동 설정 (선택 사항)](#1-4-spring-boot-자동-설정-선택-사항)
2. [S2Validator 4대 전략적 검증 패턴](#2-s2validator-4대-전략적-검증-패턴)
   - [A. 즉시 검증 패턴 (Immediate Mode)](#a-즉시-검증-패턴-immediate-mode)
   - [B. 설계도 재사용 패턴 (Blueprint Mode)](#b-설계도-재사용-패턴-blueprint-mode)
   - [C. 스프링 표준 통합 패턴 (권장)](#c-스프링-표준-통합-패턴-권장)
   - [D. 단일 값 및 독립 조건 검증 패턴 (Single Value & Condition Check Mode)](#d-단일-값-및-독립-조건-검증-패턴-single-value--condition-check-mode)
3. [풍부한 검증 규칙 및 조건부 검증](#3-풍부한-검증-규칙-및-조건부-검증)
   - [3-1. 30가지 이상의 내장 규칙 (S2RuleType)](#3-1-30가지-이상의-내장-규칙-s2ruletype)
   - [3-2. 조건부 검증 (when & and)](#3-2-조건부-검증-when--and)
   - [3-3. 필드 간 상호 비교 (Cross-Field Comparisons)](#3-3-필드-간-상호-비교-cross-field-comparisons)
4. [메시지 및 다국어(i18n) 처리](#4-메시지-및-다국어i18n-처리)
   - [4-1. 인라인 다국어 설정 (.ko, .en, .message)](#4-1-인라인-다국어-설정-ko-en-message)
   - [4-2. 한국어 조사 자동 완성 (은/는, 이/가, 을/를, 로/으로 등)](#4-2-한국어-조사-자동-완성-은는-이가-을를-로으로-등)
   - [4-3. 사용자에게 보여 줄 예외 문구 (S2Localizable)](#4-3-사용자에게-보여-줄-예외-문구-s2localizable)
5. [고급 검증 기법](#5-고급-검증-기법)
   - [5-1. 객체 그래프 탐색 (점, 인덱스, 와일드카드)](#5-1-객체-그래프-탐색-점-인덱스-와일드카드)
   - [5-2. 재귀 및 합성 검증 (EACH, NESTED)](#5-2-재귀-및-합성-검증-each-nested)
   - [5-3. 사용자 정의 비즈니스 람다: Predicate & BiPredicate (서버 전용)](#5-3-사용자-정의-비즈니스-람다-predicate--bipredicate-서버-전용)
   - [5-4. 규칙 JSON 으로 검증기 만들기 (fromJson)](#5-4-규칙-json-으로-검증기-만들기-fromjson)
   - [5-5. Bean Validation 어노테이션으로 규칙 만들기 (S2BeanValidation)](#5-5-bean-validation-어노테이션으로-규칙-만들기-s2beanvalidation)
6. [서버-클라이언트 통합 동기화 (Server-Client Sync)](#6-서버-클라이언트-통합-동기화-server-client-sync)
   - [6-1. 전 과정 구현 예제 (End-to-End)](#6-1-전-과정-구현-예제-end-to-end)
   - [6-2. 기술 아키텍처 (s2.validator.js)](#6-2-기술-아키텍처-s2validatorjs)
7. [S2Jpql: 안전한 동적 쿼리 빌더](#7-s2jpql-안전한-동적-쿼리-빌더)
   - [7-1. 템플릿 기반 동적 JPQL 작성](#7-1-템플릿-기반-동적-jpql-작성)
   - [7-2. 페이징 처리 (Pagination)](#7-2-페이징-처리-pagination)
   - [7-3. 보안 아키텍처: SQL Injection 원천 차단](#7-3-보안-아키텍처-sql-injection-원천-차단)
8. [S2Copier: 객체 복사](#8-s2copier-객체-복사)
   - [8-1. MethodHandle 기반 객체 매핑](#8-1-methodhandle-기반-객체-매핑)
   - [8-2. 부분 업데이트 & JPA Dirty Checking 연동](#8-2-부분-업데이트--jpa-dirty-checking-연동)
9. [S2Core 툴킷: 필수 핵심 유틸리티](#9-s2core-툴킷-필수-핵심-유틸리티)
   - [9-1. 동적 프로퍼티 접근 (S2Util)](#9-1-동적-프로퍼티-접근-s2util)
   - [9-2. 지능형 듀얼 모드 캐시 (S2Cache)](#9-2-지능형-듀얼-모드-캐시-s2cache)
   - [9-3. 버전 적응형 스레드 풀 (S2ThreadUtil)](#9-3-버전-적응형-스레드-풀-s2threadutil)
   - [9-4. 최적화된 문자열 유틸리티 (S2StringUtil)](#9-4-최적화된-문자열-유틸리티-s2stringutil)
   - [9-5. 경량 JSON (S2JsonUtil)](#9-5-경량-json-s2jsonutil)

---

## 1. 설치 및 인프라 설정

### 1-1. 의존성 및 모듈 구성

#### 🎯 **선택지 A: 통합 패키지 (All-in-One, 권장)**

단 하나의 의존성만 추가하면 모든 핵심 모듈(`s2-core`, `s2-validator`, `s2-jpa`)이 미리 통합된 상태로 제공됩니다:

**[Gradle]**

```groovy
dependencies {
    implementation 'io.github.devers2:s2-util:2.4.0'
}
```

**[Maven]**

```xml
<dependency>
    <groupId>io.github.devers2</groupId>
    <artifactId>s2-util</artifactId>
    <version>2.4.0</version>
</dependency>
```

---

#### 🧩 **선택지 B: 모듈별 선택적 경량 사용**

프로젝트 아티팩트 크기를 최소화하고 필요한 기능만 선별적으로 도입하려면 서브모듈 단위로 의존성을 선언하세요:

| 모듈                       | 의존성 좌표                      | 전이 의존성 포함 여부      | 주요 기능                                 |
| :------------------------- | :------------------------------- | :------------------------- | :---------------------------------------- |
| **S2Validator**            | `io.github.devers2:s2-validator` | `s2-core` 자동 포함        | 서버-클라이언트 동기화 검증 엔진          |
| **S2BindValidator**        | `io.github.devers2:s2-validator` | `s2-core` 자동 포함        | 스프링 표준 `BindingResult` 연동          |
| **S2Jpql**                 | `io.github.devers2:s2-jpa`       | `s2-core` 자동 포함        | 템플릿 기반 안전한 동적 JPQL 빌더         |
| **S2Copier**               | `io.github.devers2:s2-core`      | 외부 라이브러리 의존성 0개 | DTO·엔티티·Map·레코드 사이의 객체 복사    |
| **S2Cache / S2ThreadUtil** | `io.github.devers2:s2-core`      | 외부 라이브러리 의존성 0개 | 지능형 캐시 및 가상 스레드(Java 21+) 관리 |

```groovy
dependencies {
    // 1. 검증 기능만 필요한 경우
    implementation 'io.github.devers2:s2-validator:2.4.0'

    // 2. 동적 JPQL 기능만 필요한 경우
    implementation 'io.github.devers2:s2-jpa:2.4.0'

    // 3. 코어 유틸리티 및 객체 복사 기능만 필요한 경우 (가장 경량)
    implementation 'io.github.devers2:s2-core:2.4.0'
}
```

---

### 1-2. S2Validator 정적 분석 플러그인 & Dead Code 감지 ✨

**빌드 타임에 오타와 미완료 코드를 완벽 차단합니다.** 동반 Gradle 플러그인이 `compileJava` 직전에 AST(구문 트리)를 분석하여 다음과 같은 잠재적 오류를 사전에 검출합니다:

1. **컴파일 타임 필드 검증**: `.field("fieldName")`에 작성된 필드명이 대상 DTO 클래스에 실제 존재하는지 확인합니다. 상수로 준 이름(`field(UserFields.NAME)`)도 확인합니다.
2. **체이닝 완결성 검사 (Dead Code 감지)**:
   - `S2Validator.of()` 체인은 반드시 `.validate()`로 끝나야 합니다.
   - `S2Validator.builder()` 체인은 반드시 `.build()`로 끝나야 합니다.
   - `S2Validator.check()` 체인은 반드시 `.validate()`로 끝나야 합니다.
   - 종단 메서드가 누락된 체인은 검증이 전혀 실행되지 않는 **죽은 코드(Dead Code)**이므로, 플러그인이 즉시 빌드를 실패시켜 운영 배포를 차단합니다.
3. **규칙 기준값·조건 값 검사**: `.rule(MAX_LENGTH, "abc")`, `.rule(MIN_VALUE, "19살")`, 문법이 틀린 `REGEX`, `.rule(EMAIL, "...")`처럼 기준값을 받지 않는 규칙에 준 값, `when(field, GT, "abc")` 등 리터럴로 적힌 잘못된 값을 빌드에서 막습니다. 규칙마다 전용 메서드(`.maxLength(10)` 등)를 두지 않고도 컴파일 시점에 잡기 위한 기능입니다. 비교 대상 필드(`EQUALS_FIELD` 등)가 DTO 에 없으면 경고합니다.

**[settings.gradle]**

```groovy
pluginManagement {
    repositories {
        mavenCentral()
        gradlePluginPortal()   // 저장소를 적으면 기본값(Gradle Plugin Portal)이 없어지므로 함께 적습니다
    }
}
```

**[build.gradle]**

```groovy
plugins {
    id 'io.github.devers2.validator' version '2.4.0'
}
```

> [!IMPORTANT]
> 필드명 정적 분석 대상 DTO 는 `S2Validator.<UserDTO>builder()`처럼 명시한 타입 인자, 또는 `S2Validator.of(dto)` 인자의 선언 타입으로 찾습니다.
> 바뀐 소스가 없으면 태스크는 `UP-TO-DATE`로 건너뛰며 빌드 캐시도 지원합니다.

---

### 1-3. 전역 메시지 번들 설정 (선택 사항)

프로퍼티 파일의 메시지 키를 전역적으로 활용하려면 아래와 같이 번들명을 등록합니다:

```java
// messages.properties 파일의 키를 기본 에러 메시지로 사용하도록 설정
S2BindValidator.setValidationBundle("messages");

// 사용 예시:
// messages.properties -> err.required={0|은} 필수 입력 항목입니다.
.field("id", "아이디").rule(S2RuleType.REQUIRED, null, "err.required")
```

번들이 여러 개면 쉼표로 이어 적습니다(`"messages/app,messages/common"`). 같은 키가 있으면 앞의 것을 씁니다.

---

### 1-4. Spring Boot 자동 설정 (선택 사항)

Spring Boot 애플리케이션이라면 s2-validator 를 의존성에 추가하는 것만으로 자동 설정됩니다. 별도 스타터는 없습니다.

> **필수가 아닙니다.** 내장 메시지나 코드에서 지정한 메시지(`.message()`, `.ko()`, `.en()`)만 쓴다면 아무것도 설정할 필요가 없고, `messages.properties`에 검증 키가 없으면 자동 설정도 결과를 바꾸지 않습니다. 검증 메시지를 코드 밖(`messages.properties`)에서 번역·수정하거나, 번들과 대체 언어를 `application.yml`로 정하고 싶을 때 씁니다.

 Spring 이 없는 환경에서는 이 설정이 로드되지 않으며 검증기는 그대로 동작합니다(Spring Boot 는 컴파일 전용 의존성이라 배포 POM 에 포함되지 않음).

```yaml
s2:
  validator:
    bundle: messages/validation   # 검증 메시지 번들 (선택)
    default-locale: ko            # 메시지 대체 언어 (선택, 기본은 JVM 로케일)
    use-message-source: true      # Spring MessageSource 에서 메시지 키를 먼저 찾음 (기본 true)
    guess-english-josa: false    # true 면 영어 뒤의 조사도 고름: API은(는) → API는 (기본 false, 9-4절)
    enabled: true                 # false 면 자동 설정을 끔
```

- **메시지:** 메시지 키(`valid.err.required` 등 내장 키, `.rule(type, value, key)`의 키)를 Spring `MessageSource`에서 먼저 찾습니다. 그래서 `messages.properties`(`spring.messages.basename`)에 키를 정의하면 검증 메시지를 바꿀 수 있습니다. 템플릿은 `{0|은}` 같은 조사 자동 완성 토큰을 그대로 쓸 수 있습니다.
  ```properties
  # messages_ko.properties
  valid.err.required={0|을} 꼭 입력하세요.
  ```
  `th:errors`·`<form:errors>` 로 보여 주는 오류는 Spring 의 필드별 코드로도 바꿀 수 있습니다(`valid.err.required.joinForm.email`, `valid.err.required.email`). 여기에도 `{0|은}` 을 쓸 수 있습니다.
- **요청 언어:** `S2BindValidator`가 `LocaleContextHolder`를 읽으므로 Spring MVC 의 `LocaleResolver`(Accept-Language, 쿠키, 세션)를 그대로 따릅니다.
- 조회 순서: 명시 키(`.rule(type, value, key)`)를 `MessageSource` → `bundle` 에서 → 규칙에 지정한 메시지 → 내장 키(`valid.err.*`)를 `MessageSource` → `bundle` 에서 → 내장 메시지. 그래서 `valid.err.*` 는 규칙에 메시지를 달지 않은 규칙의 기본 문구만 바꿉니다.
- 설정은 검증기의 전역 설정이며, 컨텍스트가 시작될 때 적용되고 닫힐 때 초기화됩니다. `@WebMvcTest` 시험에도 적용됩니다. 컨텍스트가 여럿 살아 있으면(시험의 컨텍스트 캐시) 메시지 키를 나중에 만든 컨텍스트부터 차례로 찾습니다.
- Spring Boot 없이 다른 출처(DB 등)를 쓰려면 `S2Validator.setMessageResolver((key, locale) -> …)`로 직접 연결합니다.

---

## 2. S2Validator 4대 전략적 검증 패턴

S2Validator는 비즈니스 상황에 맞춰 선택할 수 있는 4가지 실행 패턴을 제공합니다:

```mermaid
flowchart TD
    Req["검증 요청 데이터"] --> Choice{"상황별 패턴 선택"}
    Choice -->|"메서드 내부 1회성 검증"| A["즉시 검증 모드<br>S2Validator.of()"]
    Choice -->|"재사용 가능한 검증 규칙"| B["설계도 모드<br>S2Validator.builder()"]
    Choice -->|"스프링 MVC 폼 검증"| C["스프링 표준 연동<br>S2BindValidator.bind()"]
    Choice -->|"단일 값/조건 검증"| D["단일 값 검증 모드<br>S2Validator.check()"]
```

### A. 즉시 검증 패턴 (Immediate Mode)

**사용법:** `S2Validator.of(target, [failFast])`

서비스 메서드 내부에서 들어온 파라미터를 1회성으로 빠르게 검증할 때 사용합니다.

```java
// 1. 예외 발생 모드 (기본값: 검증 실패 시 S2ValidationException 즉시 발생)
S2Validator.of(userInput)
    .field("email").rule(S2RuleType.REQUIRED).rule(S2RuleType.EMAIL)
    .validate();

// 2. 논리값 반환 모드 (예외 대신 boolean 성공 여부 반환)
boolean isValid = S2Validator.of(userInput, false)
    .field("age").rule(S2RuleType.MIN_VALUE, 20)
    .validate();

// 3. 간단한 필수 검증: 규칙을 생략하면 REQUIRED 가 적용됩니다
S2Validator.of(userInput)
    .field("name", "이름")
    .field("phone", "연락처")
    .validate();
```

#### 필수 검증 정책 (의도된 설계)

| 선언 | 빈 값일 때 | 설명 |
|---|---|---|
| `.field("name", "이름")` | **거부** | 규칙이 없으면 `REQUIRED`가 자동 적용됩니다. 간단한 필수 검증용 축약형입니다. |
| `.field("email", "이메일").rule(EMAIL)` | **통과** | 규칙을 하나라도 추가하면 추가한 규칙만 적용됩니다. 형식 규칙은 빈 값을 건너뜁니다. |
| `.field("email", "이메일").rule(REQUIRED).rule(EMAIL)` | **거부** | 값도 반드시 있어야 하면 `REQUIRED`를 명시합니다. |

- 서버와 브라우저(규칙 JSON)가 같게 동작합니다.
- 빈 값을 건너뛰지 않는 예외: `ASSERT_TRUE`/`ASSERT_FALSE`, `.includeEmpty()`를 붙인 커스텀 람다.
- 커스텀 람다만 있는 필드도 "규칙이 있는 필드"라서 `REQUIRED`가 자동 적용되지 않습니다.
- 자동 필수 검증의 메시지는 내장 문구(`{0|은} 필수 입력 항목입니다.`)입니다. 필드별로 바꾸려면 규칙을 명시하고
  (`.rule(S2RuleType.REQUIRED).ko("…")`), 전역으로 바꾸려면 [전역 메시지 번들](#1-3-전역-메시지-번들-설정-선택-사항)에
  `valid.err.required` 키를 정의합니다.

### B. 설계도 재사용 패턴 (Blueprint Mode)

**사용법:** `S2Validator.builder()`

스레드 안전(Thread-Safe)하며 불변인 검증 설계도를 정의하여 여러 객체에 반복 적용합니다.

```java
// 재사용 가능한 검증 설계도 선언
S2Validator<UserDTO> schema = S2Validator.<UserDTO>builder()
    .field("id", "아이디").rule(S2RuleType.REQUIRED)
    .field("email", "이메일").rule(S2RuleType.EMAIL)
    .build();

// 복수의 인스턴스에 반복 실행
schema.validate(userA);
schema.validate(userB);
```

### C. 스프링 표준 통합 패턴 (권장)

**사용법:** `S2BindValidator.bind(validator)` — `S2Validator.builder()`로 만든 검증기를 Spring 에 연결합니다 (객체 하나를 즉시 검증하는 `S2Validator.of(target)`과 다름)

스프링 MVC 컨트롤러에서 검증 결과를 스프링 표준 `BindingResult`에 자동으로 주입합니다. 검증기 인스턴스를 직접 전달하므로 충돌하거나 시험 사이에 초기화해야 할 전역 상태가 없습니다. 검증기 생성 비용은 일반적인 폼에서 1마이크로초 미만이라 요청마다 만들어도 되며, 규칙 정의 자체가 무거우면 상수나 Spring 빈으로 보관하십시오. GET 폼(`getRulesJson()`)과 POST 처리(`validate()`)에 같은 인스턴스(또는 같은 규칙 정의 메서드)를 쓰면 양쪽이 동일한 규칙을 적용합니다.

```java
// Controller 내 static final 또는 Spring Bean으로 선언 (권장)
private static final S2Validator<UserDTO> USER_VALIDATOR = S2Validator.<UserDTO>builder()
    .field("name", "이름").rule(S2RuleType.REQUIRED)
    .build();

@PostMapping("/join")
public String join(@ModelAttribute UserDTO user, BindingResult result) {
    S2BindValidator.bind(USER_VALIDATOR).validate(user, result);

    if (result.hasErrors()) {
        return "joinForm"; // 스프링 표준 폼 오류 처리 흐름
    }
    return "redirect:/success";
}
```

#### 바인딩 방식 고르기

| 방식 | 언제 쓰나 |
|---|---|
| **필드** `private final BoundContext<T> x = S2BindValidator.bind(rules());` | 기본. 컨트롤러 인스턴스마다 한 번 만들어 GET 폼과 POST 처리가 공유합니다. |
| **생성자** `this.x = S2BindValidator.bind(rules());` | 규칙 정의가 주입받은 의존성(예: 코드 목록 서비스)을 쓰는 경우. |
| **호출마다** `S2BindValidator.bind(rules()).validate(...)` | 규칙이 실행 중에 바뀌는 경우(예: DB 에서 선택지를 불러옴). 일반적인 폼에서 생성 비용은 약 0.5µs 입니다. |

> [!WARNING]
> 필드 초기화는 생성자 본문보다 **먼저** 실행됩니다. `rules()`가 생성자에서 넣거나 `@Autowired`로 주입받는 의존성을 읽으면 그 시점에는 아직 `null`이라 필드 초기화에서 `NullPointerException`이 납니다. 대입 뒤 생성자에서 바인딩하거나 호출마다 바인딩하십시오:
>
> ```java
> private final CodeService codeService;
> private final S2BindValidator.BoundContext<SignupCommand> signup;
>
> public SignupController(CodeService codeService) {
>     this.codeService = codeService;
>     this.signup = S2BindValidator.bind(signupRules()); // 여기서는 signupRules()가 codeService 를 써도 됨
> }
> ```

`BoundContext`는 검증기만 들고 있고 요청 로케일은 호출할 때마다 읽으므로, 필드에 두어도 스레드에 안전합니다.

#### Bean Validation 과 함께 `@Valid` 흐름에 얹기 (`S2SpringValidator`)

이미 `@NotBlank` 등 Bean Validation 을 쓰고 있다면 컨트롤러 코드를 바꾸지 않고 S2 규칙을 더할 수 있습니다. `S2SpringValidator`는 Spring `SmartValidator`라 `@InitBinder`로 등록하면 `@Valid`/`@Validated` 때 Bean Validation 과 함께 실행되고, 두 결과가 같은 `BindingResult`에 모입니다. 추가 의존성은 없습니다(`spring-context`).

```java
private static final S2Validator<JoinForm> JOIN_RULES = S2Validator.<JoinForm>builder()
    .field("bizNo", "사업자번호").rule(S2RuleType.BIZRNO, true)
    .field("vipCode", "VIP 코드").when("type", "VIP").rule(S2RuleType.REQUIRED)
    .build();

@InitBinder("joinForm")
void initBinder(WebDataBinder binder) {
    binder.addValidators(S2SpringValidator.of(JoinForm.class, JOIN_RULES)); // 기존 Bean Validation 은 그대로
}

@PostMapping("/join")
String join(@Valid @ModelAttribute JoinForm joinForm, BindingResult result) { ... } // 두 검증 오류가 함께
```

메시지는 요청 로케일을 쓰고, 검증 그룹(힌트)은 무시합니다(역할별 규칙은 `when` 조건). 화면용 규칙 JSON 은 `adapter.getValidator().getRulesJson(locale)`.

> [!WARNING]
> Spring 이 `@InitBinder` 를 쓰지 않는 곳에서는 S2 규칙이 **오류 없이 빠집니다**. 그런 곳에서는 컨트롤러에서 `JOIN_RULES.validateAll(form, locale)` 로 직접 검증하십시오.
>
> - `@InitBinder("joinForm")` 의 이름은 모델 이름입니다. `@ModelAttribute("command") JoinForm` 이면 `@InitBinder("command")` 로 맞춥니다.
> - 목록 본문(`@RequestBody List<@Valid JoinForm>`)은 Spring 이 Bean Validation 만 부릅니다.

#### 오류를 모아 반환하기 (`validateAll` — REST/JSON)

`validate(target)`은 첫 오류에서 예외를 던지지만, `validateAll`은 모든 오류를 `S2ValidationResult`로 돌려줍니다. `toMap()`은 브라우저 `s2.validator.js`의 반환값과 같은 `{필드: [메시지]}` 형식이라 그대로 응답할 수 있습니다.

```java
S2ValidationResult result = USER_RULES.validateAll(user, locale);
if (!result.isValid()) {
    return ResponseEntity.badRequest().body(result.toMap()); // {"email": ["이메일 형식이 올바르지 않습니다."]}
}
```

### D. 단일 값 및 독립 조건 검증 패턴 (Single Value & Condition Check Mode)

**사용법:** `S2Validator.check(value, [label])`

DTO나 Map 객체를 만들지 않고 개별 변수, 파라미터 값, 또는 임의의 비즈니스 조건식을 직접 검증할 때 사용합니다:

```java
// 1) 단일 값 - Boolean 모드 (예외 없이 true/false 반환)
boolean isValidEmail = S2Validator.check("user@example.com")
    .rule(S2RuleType.REQUIRED)
    .rule(S2RuleType.EMAIL)
    .validate();

// 2) 단일 값 - 라벨 지정 예외 모드 (검증 실패 시 S2ValidationException 발생)
S2Validator.check(userInput, "사용자 이름")
    .rule(S2RuleType.REQUIRED)
    .rule(S2RuleType.MIN_LENGTH, 2)
    .validate();

// 3) 순수 조건식 직접 검증 모드 (규칙을 주지 않으면 필수 검사라 false 도 통과하므로 ASSERT_TRUE 를 붙입니다)
S2Validator.check(order.isPayable(), "주문")
    .rule(S2RuleType.ASSERT_TRUE)
    .ko("결제 가능한 주문 상태가 아닙니다.")
    .en("The order is not in a payable status.")
    .validate();
```

---

## 3. 풍부한 검증 규칙 및 조건부 검증

### 3-1. 30가지 이상의 내장 규칙 (S2RuleType)

| 범주                   | 지원 규칙 목록                                                                                                               |
| :--------------------- | :--------------------------------------------------------------------------------------------------------------------------- |
| **기본 제약 조건**     | `REQUIRED`, `ASSERT_TRUE`, `ASSERT_FALSE`, `EQUALS_FIELD`                                                                    |
| **문자열 길이/바이트** | `LENGTH`, `MIN_LENGTH`, `MAX_LENGTH`, `MIN_BYTE`, `MAX_BYTE`, `MIN_SIZE`·`MAX_SIZE`(값 개수)                                                                 |
| **수치 범위 검사**     | `NUMBER`, `MIN_VALUE`, `MAX_VALUE`                                                                                           |
| **형식 및 포맷**       | `EMAIL`, `LOGIN_ID`(아이디), `INTERNATIONAL_TEL_NO`, `PASSWORD`, `REGEX`                                                     |
| **한국 특화 포맷** 🇰🇷  | `TEL_NO`(전화번호), `MPHONE_NO`(휴대폰), `ZIP`(우편번호), `BIZRNO`(사업자번호), `JUMIN`(주민번호), `NWINO`, `PASSWORD_ANSWR` |
| **날짜 및 기간**       | `DATE`, `DATE_AFTER`, `DATE_BEFORE`                                                                                          |
| **텍스트 및 컬렉션**   | `TEXT_INTACT`, `TEXT_COMBINE`, `EACH`, `NESTED`                                                                              |

#### 주요 보안 및 특화 규칙 상세 정책

- **기준값**:
  - 기준값을 받지 않는 규칙에 값을 주면(`.rule(S2RuleType.EMAIL, "err.email")`) 검증기를 만들 때 `IllegalArgumentException` 이 납니다. 메시지 키는 세 번째 인자입니다: `.rule(S2RuleType.EMAIL, null, "err.email")`.
  - `JUMIN`·`BIZRNO` 의 기준값은 `true`/`false` 만 됩니다.
- **`ASSERT_TRUE` / `ASSERT_FALSE` (체크박스·동의)**:
  - 빈 값(체크하지 않아 전송되지 않은 체크박스)도 판정합니다. 따라서 필수 동의 체크박스는 `ASSERT_TRUE` 하나로 충분합니다.
  - `REQUIRED`를 함께 붙이면 체크하지 않았을 때 메시지가 2개(필수 입력 + 선택 필요) 나갑니다.
  - `true`/`on`/`yes`/`1`(체크), `false`/`off`/`no`/`0`/빈 문자열(미체크) 문자열도 인식하므로 `Map` 바인딩이나 `value="1"` 체크박스에서도 동작합니다.
- **앞뒤 공백과 길이 상한 (`LENGTH` / `MAX_LENGTH` / `MAX_BYTE`)**:
  - 규칙은 앞뒤 공백을 뺀 값으로 판정하지만, 상한 규칙은 실제로 전송·저장되는 원래 값으로 판정합니다. 공백을 덧붙여 길이 제한을 넘기는 값(`"ab" + 공백 1000자`)을 막습니다.
  - 공백만 있는 값은 빈 값이고, `MIN_LENGTH`·`MIN_BYTE` 는 공백을 뺀 내용으로 판정합니다(공백으로 하한을 채울 수 없음).
    다만 공백만 있는 값도 그대로 저장될 수 있으므로 상한 규칙은 원래 길이로 판정합니다(`MAX_LENGTH 10` 에 공백 300자는 실패, `LENGTH` 는 기준을 넘을 때만 실패).
  - `<textarea>` 의 줄바꿈은 두 글자(CRLF)로 셉니다. 브라우저가 폼을 보낼 때 줄바꿈을 CRLF 로 바꾸므로 서버가 받는 길이와 같습니다. HTML `maxlength` 는 한 글자로 세므로, `maxlength` 안의 글도 줄바꿈이 많으면 `MAX_LENGTH` 에 걸릴 수 있습니다.
  - 길이는 서버와 브라우저 모두 Java `String.length()` 로 세므로(`@Size` 와 같음) 이모지는 대개 두 글자 이상입니다. `REGEX` 는 유니코드 문자(코드 포인트) 단위로 보므로, 이모지를 한 글자로 세려면 `.{1,10}` 처럼 정규식으로 제한하십시오.
- **여러 값 (컬렉션·배열·체크박스 그룹·다중 선택)**:
  - 길이·바이트·숫자·형식·날짜 규칙은 요소마다 판정하며 모든 요소가 통과해야 합니다(빈 요소는 건너뜀). `String[]` 파라미터 맵도 그대로 검증됩니다.
  - `REQUIRED` 는 빈 값이 아닌 요소가 하나 이상 있어야 통과합니다(`["", " "]` 은 빈 값).
  - 개수는 `MIN_SIZE`·`MAX_SIZE` 로 검사합니다(예: 관심사 2~5개 선택). 단일 값은 1개로 셉니다. 하나도 고르지 않은 것은 빈 값이라 `MIN_SIZE` 를 통과하므로, 꼭 골라야 하면 `REQUIRED` 를 함께 쓰십시오. 비워 둔 칸도 개수에 들어갑니다(고르지 않은 파일 칸은 빼고 셉니다).
  - 행을 가진 폼(`items[0].qty`, `items[1].qty`)에서 `field("items").rule(MIN_SIZE, 1)` 은 행의 수를 셉니다. 행이 하나도 없으면 브라우저는 화면에 없는 필드로 보아 건너뛰고 서버가 판정합니다.
- **폼 파라미터 `Map`**:
  - 이름을 펼친 키로 담은 `Map`(`{"items[0].qty": "3", "address.zip": "01234"}`)도 중첩한 `Map` 과 같이 `items[].qty`·`address.zip` 과 `REQUIRED`·`MIN_SIZE`·`MAX_SIZE`·`NESTED`·`EACH` 로 검증합니다. 번호 대신 키를 적은 행(`byCode[A1].qty`)도 `byCode[].qty` 로 검증합니다.
- **`MIN_VALUE` / `MAX_VALUE` (숫자 범위)**:
  - 브라우저는 세 자리마다 쉼표를 넣은 값(`1,000,000`)도 수로 읽습니다. 서버에서 `@NumberFormat(pattern = "#,###")` 필드는 이미 숫자이므로 같은 답이 나옵니다.
  - 서버의 필드가 문자열이면 `"1,000"` 은 숫자가 아니어서 거부합니다. 브라우저에서도 쉼표를 막으려면 `NUMBER` 를 함께 쓰십시오.
- **`DATE` (날짜 형식)**:
  - `yyyyMMdd`·`yyyy-MM-dd`·`yyyy.MM.dd` 와 `<input type="datetime-local">` 이 보내는 값(`2026-01-02T10:30`)을 받고, 달력에 없는 날(`2026-02-30`)은 거부합니다.
- **`DATE_AFTER` / `DATE_BEFORE` (날짜·시각 비교)**:
  - `LocalDate`·`LocalDateTime`·`ZonedDateTime`·`OffsetDateTime`·`Instant`·`java.util.Date`·`java.sql.Date`·`Timestamp`·`Calendar`·`YearMonth`·`Year`와 문자열을 서로 섞어 비교할 수 있습니다. 시간이 없는 날짜는 그날 0시, 년월은 그 달 1일, 연도는 그해 1월 1일, 시간대가 있는 값은 시스템 시간대 기준입니다.
  - 문자열은 `yyyyMMdd`(`-`·`.` 구분자 선택)와 선택적 시간(`T` 또는 공백 뒤 `HH:mm[:ss]`)을 받으므로 `<input type="datetime-local">` 값도 비교됩니다. 년월(`2026-01`), 연도(`2026`), 시간대가 붙은 일시(`2026-01-02T00:00:00Z`, `…+09:00`)도 읽습니다.
  - 시각(`LocalTime`·`java.sql.Time`·`<input type="time">` 의 `10:30`)은 시각끼리만 비교합니다. 날짜를 모르므로 자정을 넘기는 시간(`22:00`~`06:00`)은 끝이 더 이른 것으로 봅니다.
  - 어느 한쪽을 읽지 못하거나 시각과 날짜를 섞으면 비교하지 않고 통과합니다(서버·브라우저 동일). 타입이 맞지 않는 등 선언이 잘못된 것으로 보이면 서버 로그와 브라우저 콘솔에 한 번 알립니다.
  - 형식 검사는 `DATE` 규칙을 함께 쓰십시오. `DATE` 는 날짜와 일시만 받으므로, 문자열로 받는 시각·년월은 `REGEX` 로 검사하십시오.
- **`PASSWORD` (현대적 표준 보안 준수)**:
  - 영문자(`a-zA-Z`), 숫자(`0-9`), 32종 특수문자(`!@#$%^&*()_+-=[]{};':"\|,.<>/?~```)의 **3종 조합 필수**.
  - 길이: **8자 ~ 64자** (KISA 및 최신 보안 가이드라인 준수).
  - *비밀번호 정책 커스터마이징*: 기업별 특수 정책(예: 영문 대/소문자 분리 필수 등)이 필요한 경우 `S2RuleType.REGEX`를 활용하여 자유롭게 커스텀할 수 있습니다:
    ```java
    // 예: 최소 8자, 대문자/소문자/숫자/특수문자 4종 필수
    .field("password", "비밀번호")
        .rule(S2RuleType.REGEX, "^(?=.*[a-z])(?=.*[A-Z])(?=.*\\d)(?=.*[@$!%*?&])[A-Za-z\\d@$!%*?&]{8,}$")
        .ko("비밀번호는 영문 대/소문자, 숫자, 특수문자를 모두 포함해야 합니다.");
    ```
- **`MPHONE_NO` (휴대폰) / `TEL_NO` (전화번호)**:
  - 하이픈을 넣은 번호(`010-1234-5678`, `02-123-4567`)와 숫자만 적은 번호(`01012345678`, `021234567`)를 받습니다. 숫자만 적은 010 번호는 11자리여야 합니다. 통과한 값에 하이픈이 있을 수도 없을 수도 있으니 저장할 때 한 가지 모양으로 맞추십시오.
    하이픈을 꼭 넣게 하려면 `REGEX` 를 쓰십시오: `.rule(S2RuleType.REGEX, "^01[016789]-\\d{3,4}-\\d{4}$")`.
  - `TEL_NO` 는 실제로 쓰는 지역번호(02, 031~033, 041~044, 051~055, 061~064), 휴대폰, 서비스 번호(030·050·060·070·080 과 `0507-1234-5678`), 전국 대표번호(`1588-1234`)를 받습니다. 없는 지역번호(`099-…`)와 `114` 같은 특수번호는 거부합니다.
- **`PASSWORD_ANSWR` (비밀번호 찾기 답변)**: 한글·영문·숫자·공백으로 10~80자입니다. 짧은 답도 받으려면 `REGEX` 나 `MIN_LENGTH` 를 쓰십시오.
- **`JUMIN` (주민등록번호)**:
  - **기본 (`.rule(S2RuleType.JUMIN)`)**: 13자리 숫자(하이픈 허용), 캘린더 생년월일(윤년, 2월 30일 등 유효 일자, 한국 날짜로 오늘보다 늦은 날은 거부), 성별 코드(1~8, 9, 0)를 검증합니다. 검증번호(마지막 자리)는 검사하지 않습니다.
  - **검증번호 검사 (`.rule(S2RuleType.JUMIN, true)`)**: 2020년 10월 이전 출생자에 한해 기존 Modulo 11 검증번호도 검사합니다.
  - **기본값이 끔인 이유**: 2020년 10월부터 주민등록번호를 신규로 부여받거나 변경하는 경우 출생일과 무관하게 뒷자리가 임의번호로 부여됩니다. 번호만으로는 부여 시점을 알 수 없어, 검증번호 검사는 그 전에 태어나 번호를 새로 받은 사람의 정상 번호를 거부할 수 있습니다.
- **`BIZRNO` (사업자등록번호)**:
  - **기본 (`.rule(S2RuleType.BIZRNO)`)**: `000-00-00000` 또는 숫자 10자리 형식만 검사합니다.
  - **검증번호 검사 (`.rule(S2RuleType.BIZRNO, true)`)**: 10번째 자리 검증번호도 확인해 형식만 맞는 임의 번호(예: `123-45-67890`)를 거부합니다. 시험 데이터에 임의 번호를 쓰는 경우가 많아 켜야만 동작합니다.

### 3-2. 조건부 검증 (`when` & `and`)

다른 필드의 값이나 조건에 따라 동적으로 검증 규칙을 적용합니다:

```java
S2Validator.<PaymentDTO>builder()
    .field("paymentMethod").rule(S2RuleType.REQUIRED)
    // 결제수단이 'CARD'일 때만 카드번호가 필수
    .field("cardNumber")
        .when("paymentMethod", "CARD")
        .rule(S2RuleType.REQUIRED)
        .rule(S2RuleType.LENGTH, 16)
    // and()를 결합한 복합 조건 검증
    .field("taxId")
        .when("paymentMethod", "INVOICE")
        .and("isBusiness", true)
        .rule(S2RuleType.REQUIRED)
    .build();
```

- **`when`은 그 `field`의 규칙 전체에 걸립니다.** 바로 앞 규칙만의 조건이 아니며, `rule` 앞에 쓰나 뒤에 쓰나 같습니다. 일부 규칙에만 걸려면 같은 필드를 두 번 적으십시오.
  ```java
  .field("cardNumber").rule(S2RuleType.LENGTH, 16)                                  // 적었으면 늘 16자
  .field("cardNumber").when("paymentMethod", "CARD").rule(S2RuleType.REQUIRED)      // 카드 결제일 때만 필수
  ```
- **`when`을 또 쓰면 "또는"입니다.** 어느 하나라도 맞으면 실행합니다. 모두 맞아야 하면 `and`로 잇습니다.

#### 비교 연산자 (`S2Operator`)

`when(field, value)`는 "같음"입니다. 다른 비교는 연산자를 넘깁니다. 서버와 브라우저가 같은 방식으로 판정합니다.

```java
.field("guardianName").when("age", S2Operator.LT, 14).rule(S2RuleType.REQUIRED)          // 14세 미만이면 보호자 필수
.field("reason").when("status", S2Operator.IN, List.of("REJECT", "HOLD")).rule(S2RuleType.REQUIRED)
.field("memo").when("type", S2Operator.NE, "NORMAL").and("amount", S2Operator.GTE, 1000000).rule(S2RuleType.REQUIRED)
.field("phone").when("email", S2Operator.EMPTY).rule(S2RuleType.REQUIRED)                 // 이메일이 없으면 전화번호 필수
```

| 연산자 | 조건 충족 |
|---|---|
| `EQ` (기본) | 같음. 체크박스 그룹이면 해당 값을 포함. 비교 값이 숫자면 크기로 비교(`1` = `"1.0"`), 문자열이면 글자로 비교(`"01"` ≠ `"1"`), 불리언이면 체크박스가 보내는 `on`·`1` 등도 `true`로 봄. `when(field, null)`과 `when(field, "")`은 비었음 |
| `NE` | 같지 않음 (`EQ`의 반대이므로 빈 값도 충족) |
| `GT` `GTE` `LT` `LTE` | 숫자 비교. 일반 숫자와 세 자리마다 쉼표를 넣은 수(`"1,000,000"`)를 읽으며, 비었거나 숫자가 아니면 불충족 |
| `IN` / `NOT_IN` | 목록(컬렉션 또는 배열) 중 하나와 같음 / 어느 것과도 같지 않음. 체크박스 그룹은 하나라도 포함하면 `IN` |
| `EMPTY` / `NOT_EMPTY` | 비었음 / 값 있음. 공백 문자열과 체크하지 않은 그룹도 빈 값. 불리언의 `false`는 빈 값이 아니므로 `when(field, false)`로 씀 |

- 비교 값이 연산자에 맞지 않으면(`GT`에 `"abc"`, `IN`에 목록이 아닌 값, `EQ`에 목록) 검증기를 만들 때 `IllegalArgumentException`이 납니다.
  목록 밖 필드의 `when("items[].type", …)`처럼 어느 행인지 정할 수 없는 조건도 같습니다.
- 조건 필드는 현재 행/객체에서 먼저 찾고, 없으면 바깥 객체를 거쳐 루트에서 찾습니다(`items[].type` 같은 행 조건 포함).
- 객체(`address`)를 조건에 쓰면 안이 비었어도(`{}`) 값이 있는 것으로 봅니다. 안의 값을 보려면 안쪽 필드(`address.zip`)를 쓰십시오.
- 목록(`items`)을 조건에 쓰면 행이 있는지 봅니다. 폼에서는 행의 칸(`items[0].qty`)이 하나라도 전송되면 있는 것입니다. 체크하지 않은 체크박스처럼 전송되지 않는 칸은 세지 않으며, Spring 표시자(`_items[0].checked`)가 함께 있으면 셉니다.

### 3-3. 필드 간 상호 비교 (Cross-Field Comparisons)

동일 객체 내 서로 다른 두 필드의 값을 직관적으로 비교합니다:

```java
S2Validator.<RegisterDTO>builder()
    // 비밀번호 확인 일치 검증
    .field("confirmPassword", "비밀번호 확인")
        .rule(S2RuleType.REQUIRED)                  // 빈 값은 비교하지 않으므로 함께 적음
        .rule(S2RuleType.EQUALS_FIELD, "password")
        .ko("비밀번호가 일치하지 않습니다.")
    // 시작일 - 종료일 전후 관계 검증
    .field("endDate", "종료일")
        .rule(S2RuleType.DATE_AFTER, "startDate")
        .ko("종료일은 시작일 이후여야 합니다.")
    .build();
```

---

## 4. 메시지 및 다국어(i18n) 처리

### 4-1. 인라인 다국어 설정 (`.ko`, `.en`, `.message`)

체이닝 과정에서 규칙 바로 뒤에 메시지를 붙입니다. 각 호출은 바로 앞의 규칙에 적용됩니다.

| 메서드 | 의미 |
|---|---|
| `.message(문구)` | 언어별 문구가 없는 **모든 언어의 기본 메시지**. 한 언어만 쓰는 서비스는 이것 하나로 충분합니다. |
| `.message(문구, 로케일)` | 특정 언어의 메시지. 국가까지 준 것(`Locale.TAIWAN`)은 그 국가에 먼저 쓰고, 언어만 준 문구가 없으면 그 언어 전체에 씁니다. 로케일이 `null`이나 `Locale.ROOT`이면 `.message(문구)`와 같습니다. |
| `.ko(문구)` / `.en(문구)` | `.message(문구, Locale.KOREAN)` / `.message(문구, Locale.ENGLISH)`의 단축형. |
| `.rule(타입, 기준값, 메시지키)` | `S2Validator.setValidationBundle(...)`로 설정한 번들에서 키로 메시지를 조회 (1-3 참고). |

```java
// 1) 한 언어만 쓰는 서비스: 기본 메시지 하나
.field("name", "이름")
    .rule(S2RuleType.REQUIRED)
    .message("{0|은} 꼭 입력해 주세요.")

// 2) 기본 메시지 + 언어별 덮어쓰기
.field("age", "나이")
    .rule(S2RuleType.MIN_VALUE, 19)
    .message("만 19세 이상이어야 합니다.")               // 별도 문구가 없는 모든 언어
    .en("Age must be at least 19.")                    // 영어 요청
    .message("19歳以上である必要があります。", Locale.JAPAN) // 일본어 요청

// 3) 번들의 메시지 키 사용 (messages.properties: err.adult={0|은} {1}세 이상이어야 합니다.)
.field("age", "나이")
    .rule(S2RuleType.MIN_VALUE, 19, "err.adult")
```

**조회 순서** (요청 로케일 기준):

1. 규칙에 명시한 키(`.rule(타입, 기준값, 키)`)의 번들 메시지 (`setValidationBundle` + 키)
2. 요청 언어의 메시지 (`.message(문구, 로케일)`, `.ko`, `.en`). 국가까지 같은 것(`zh-TW`)을 먼저 씁니다
3. 기본 메시지 (`.message(문구)`, `Locale.ROOT`)
4. 기본 로케일 언어의 메시지 (`S2Validator.setDefaultLocale`)
5. 규칙 타입의 내장 키(`valid.err.required` 등)의 번들 메시지
6. 규칙의 내장 메시지 (한국어/영어)

치환자: `{0}`은 필드 라벨, `{1}`은 규칙 기준값입니다(예: `19`, `EQUALS_FIELD`는 대상 필드의 라벨). 메시지는 서버에서 만들어지므로 브라우저로 보내는 규칙 JSON 에는 요청 로케일의 문구가 이미 들어 있습니다.

**라벨을 메시지 키로.** 라벨을 `"#{키}"`로 쓰면 요청 로케일의 문구로 바뀝니다. 메시지 조회기(Spring `MessageSource`, 1-4)에서 먼저 찾고 없으면 검증 번들에서 찾으며, 키가 없으면 키 자체가 보입니다. 오류 메시지의 `{0}`, 필드 간 비교 대상 라벨(`{1}`), 브라우저로 보내는 규칙 JSON 의 `label` 모두 같은 문구로 바뀌고, 조사(`{0|은}`)도 바뀐 문구에 맞춰 붙습니다. `#{…}` 가 라벨 전체일 때만 키로 보며, 그 밖의 라벨은 그대로입니다.

```java
// messages.properties: term.email=이메일 / messages_en.properties: term.email=Email
.field("email", "#{term.email}").rule(S2RuleType.REQUIRED)
// ko → "이메일은 필수 입력 항목입니다."  en → "Email is required."
```

### 4-2. 한국어 조사 자동 완성 (은/는, 이/가, 을/를, 로/으로 등)

S2Util은 메시지 템플릿에 조사 하나만 지정하더라도(`{0|은}`, `{0|이}`, `{0|을}`, `{0|로}` 등), 앞 단어(필드명)의 받침(종성) 유무 및 'ㄹ' 받침 예외를 실시간으로 분석하여 문맥에 맞는 최적의 조사를 **자동으로 완성**합니다.

기존의 슬래시 쌍 표기("이/가", "을/를" 등)는 작성 중 "이/로", "을/가"처럼 엉뚱한 조합을 실수로 입력할 위험이 있습니다. S2Util에서는 관련된 조사 중 **하나의 조사만 지정**하면, 앞 단어에 맞추어 알맞은 조사(예: "이"를 지정해도 단어에 따라 "이/가" 중 알맞은 조사)를 자동으로 완성하여 붙여줍니다:

```java
// "아이디"(받침 없음) + "은" -> "은/는" 중 알맞은 조사 자동 완성: "아이디는 필수 항목입니다."
.field("id", "아이디").rule(S2RuleType.REQUIRED).ko("{0|은} 필수 항목입니다.")

// "이름"(받침 있음) + "는" -> "은/는" 중 알맞은 조사 자동 완성: "이름은 필수 항목입니다."
.field("name", "이름").rule(S2RuleType.REQUIRED).ko("{0|는} 필수 항목입니다.")

// "사과"(받침 없음) + "이" -> "이/가" 중 알맞은 조사 자동 완성: "사과가..."
// "책"(받침 있음) + "이" -> "이/가" 중 알맞은 조사 자동 완성: "책이..."
.field("item", "사과").rule(S2RuleType.REQUIRED).ko("{0|이} 선택되지 않았습니다.")

// 'ㄹ' 받침 예외 자동 처리: "총괄" -> "총괄로", "집" -> "집으로"
.field("role", "총괄").rule(S2RuleType.REQUIRED).ko("{0|으로} 배정할 참여자를 선택해주세요.") // -> "총괄로 배정할 참여자를 선택해주세요."
```

지원 조사(하나만 지정하면 짝을 자동 선택): 은/는, 이/가, 을/를, 과/와, (으)로, (으)로부터, (이)나, (이)란, 아/야, 이어/여, 이에/예, (이)며, (이)든, (이)라, (이)라고, (이)랑.
"이에요/예요"는 `{0|이에}요`로 씁니다(한마디 → 한마디예요, 멍석 → 멍석이에요). 숫자는 읽는 소리로 고르고(3은, 2는), 그 밖에 한글이 아닌 글자로 끝나면 두 형태를 함께 붙입니다(`ABC은(는)`). 영어 뒤에서도 고르게 하려면 9-4절을 보십시오.

### 4-3. 사용자에게 보여 줄 예외 문구 (`S2Localizable`)

예외 메시지(`getMessage()`)는 어느 서버에서나 로그·검색이 같도록 영어입니다. 사용자에게 보일 수 있는 실패는 **메시지
키**(`S2MessageKey`)를 함께 담을 수 있고, `getLocalizedMessage(locale)`이 **요청한 사용자**의 언어로 문구를 만듭니다.
`S2RuntimeException`이 키를 받으며, 다른 예외 종류(체크 예외라면 `IOException` 등)도 `S2Localizable`을 구현하면 됩니다.

```java
throw new S2RuntimeException("File already exists: " + path,          // 로그용 영어
        S2MessageKey.of("com.example.errors", "file.exists", fileName)); // 한국어 문구에서 {0|은} 조사 처리

// 오류 처리기: 사용자 언어로, 내부 정보는 보이지 않게
@ExceptionHandler(Exception.class)
ResponseEntity<String> handle(Exception e, Locale locale) {
    return ResponseEntity.badRequest()
            .body(S2Localizable.localizedMessageOrDefault(e, locale)); // 키가 없으면 일반 문구
}

// 검증 실패는 따로: 메시지 키가 없고, getMessage() 가 이미 사용자용 문구
@ExceptionHandler(S2ValidationException.class)
ResponseEntity<String> handle(S2ValidationException e) {
    return ResponseEntity.badRequest().body(e.getMessage());
}
```

- `S2ValidationException`을 따로 받지 않으면 검증 문구 대신 일반 문구가 나갑니다. 검증 문구의 언어는 검증할 때 정해지므로
  `validate(locale)`로 요청 로케일을 넘기십시오.
- 찾는 순서: 애플리케이션 번들(`S2ResourceBundle.setDefaultBasename`, 문구 덮어쓰기용. 여러 개면 쉼표로 이어 적음), 그다음 키의 번들. 각각 `_ko_KR`,
  `_ko`, 기본 파일 순서입니다. `ResourceBundle.getBundle`과 달리 **서버 기본 로케일로 대체하지 않으므로**, 한국어 서버에서도
  영어 요청에는 영어로 답합니다. 파일은 UTF-8 로 읽고 캐시합니다.
- 키는 사용자가 행동으로 해결할 수 있는 실패(다시 시도, 다른 파일, 더 작은 파일)에만 붙입니다. 나머지는 일반 문구
  `s2util.error.generic`이 보이며, 앱 번들에서 바꿀 수 있습니다.
- `findLocalizedMessage`는 감싼 예외 안쪽까지 찾아 가장 안쪽 문구를 씁니다(원인이 감싼 예외보다 구체적). 사용자용 문구가
  없으면 빈 값을 돌려줍니다.
- 비용: 키 저장은 참조 2개뿐이고, 문구는 `getLocalizedMessage`를 부를 때만 만듭니다.

---

## 5. 고급 검증 기법

### 5-1. 객체 그래프 탐색 (점, 인덱스, 와일드카드)

복잡하게 중첩된 객체나 컬렉션 구조를 간결한 문자열 경로로 탐색합니다:

- **점 표기법 (`.`)**: 중첩 객체 탐색 (예: `user.profile.address.zipCode`)
- **인덱스 표기법 (`[n]`)**: 특정 순번 요소 탐색 (예: `orders[0].id`). `Map` 이면 괄호에 키를 적습니다(`byCode[A1].qty`, 점이 든 키는 `settings[mail.host]`). Spring 이 폼을 바인딩하는 이름과 같습니다. `Map` 의 모든 항목을 보는 `byCode[].qty` 는 서버만 판정합니다.
- **와일드카드 (`[]`)**: 컬렉션 내 모든 요소 일괄 검증 (예: `cart.items[].price`). 행의 하위 객체·목록도 `field("items[].address").rule(NESTED, 주소검증기)`·`rule(EACH, …)` 로 검증합니다(오류 경로 `items[0].address.zip`). 이름 하나에 `[]` 는 한 번만 쓸 수 있습니다. 목록 안의 목록은 `field("orders[].items").rule(EACH, 품목검증기)` 로 검증하십시오(`orders[].items[].qty` 는 `IllegalArgumentException`). 오류는 서버·브라우저 모두 필드를 선언한 순서로 나옵니다.

### 5-2. 재귀 및 합성 검증 (EACH, NESTED)

```java
// 1. 하위 품목 검증 설계도 정의
S2Validator<ItemDTO> itemValidator = S2Validator.<ItemDTO>builder()
    .field("name", "품목명").rule(S2RuleType.REQUIRED)
    .field("price", "단가").rule(S2RuleType.MIN_VALUE, 0)
    .build();

// 2. 상위 주문 검증기에 합성
S2Validator.<OrderDTO>builder()
    .field("orderId", "주문번호").rule(S2RuleType.REQUIRED)
    .field("items", "주문 품목").rule(S2RuleType.EACH, itemValidator) // 리스트 내 모든 품목 반복 검증
    .field("shippingInfo", "배송지 정보").rule(S2RuleType.NESTED, shippingValidator) // 단일 중첩 객체 검증
    .build();
```

**바깥 필드 참조.** NESTED/EACH 하위 검증기(와 와일드카드 행) 안의 필드 간 비교 대상(`EQUALS_FIELD`, `DATE_AFTER`, `DATE_BEFORE`)과 `when` 조건은 현재 객체에서 먼저 찾고, 없으면 바깥 객체들을 거쳐 루트까지 찾습니다. 브라우저도 같은 순서이며, 메시지에는 그 필드를 가진 검증기에 선언된 라벨이 표시됩니다. 번호나 키를 적은 필드(`items[0].end`, `byCode[A1].end`)의 비교 대상도 그 행에서 먼저 찾습니다. 비교 대상의 이름이 그 필드 자신과 같으면(행의 `start` 를 `start` 와 비교) 자신은 건너뛰고 바깥의 `start` 와 비교합니다. 하위 검증기를 `field("order.items")` 처럼 점이 든 이름에 걸면 중간 객체(`order`)도 바깥 객체입니다. 하위 검증기 없이 적은 `order.items[].end` 에서는 비교 대상을 `order.start` 처럼 전체 이름으로 적으십시오.

```java
S2Validator.<OrderDTO>builder()
    .field("orderDate", "주문일")
    .field("items", "주문 품목").rule(S2RuleType.EACH, S2Validator.<ItemDTO>builder()
        .field("deliveryDate", "배송일").rule(S2RuleType.DATE_AFTER, "orderDate")   // 최상위 필드
        .field("giftMessage", "선물 메시지").when("giftWrap", true).rule(S2RuleType.REQUIRED) // 행 필드
        .build())
    .build();
// → "배송일은 주문일보다 이전일 수 없습니다." (행과 최상위에 같은 이름이 있으면 행이 우선)
```

**동적 행: 인덱스를 연속으로 유지하십시오.** 사용자가 행을 삭제하면 남은 입력칸 이름이 `items[0]`, `items[2]`처럼 될 수 있습니다. 브라우저는 실제로 있는 행만 검증하고, 서버도 `Map`/`List` 대상의 `null` 요소는 건너뜁니다. 그러나 Spring 이 DTO 목록에 바인딩할 때는 목록을 자동 확장하며 빈칸을 **빈 객체**(`new ItemDTO()`)로 채우므로, 서버는 이것을 실제로 비워 둔 행과 구분할 수 없어 화면에 없는 행의 `items[1].*` 오류를 냅니다. 행을 삭제한 뒤 `S2Validator.reindex(form, collection)`으로 인덱스가 `0..n-1`이 되도록 다시 매기십시오:

```javascript
import { S2Validator } from '/s2-util/js/s2.validator.js';

deleteButton.addEventListener('click', () => {
  row.remove();
  S2Validator.reindex(form, 'items'); // items[0], items[2], items[5] -> items[0], items[1], items[2]
});
// 중첩 컬렉션은 전체 경로를 넘깁니다. 예: S2Validator.reindex(form, 'items[0].options')
```

문서 순서대로 입력칸의 `name`(`items[2].addr.zip` 같은 하위 경로와 `{필드명}_error` 대리 요소 포함)과 `data-s2-error-for` 속성을 바꾸며, 다른 컬렉션과 `id` 속성은 그대로 둡니다. 목록 자체에 떠 있던 오류(`MAX_SIZE` 등)는 남은 행으로 풀렸으면 지웁니다. 인덱스가 의미를 가질 수 있으므로(예: Map 키나 `items[1234]` 같은 ID) 자동으로 적용하지 않습니다. 다른 스크립트가 `name`으로 입력칸을 찾는다면 재번호 이후에 찾게 하십시오.

### 5-3. 사용자 정의 비즈니스 람다: Predicate & BiPredicate (서버 전용)

내장 검증 규칙만으로 표현하기 어려운 복잡한 비즈니스 로직을 자바 람다식으로 자유롭게 작성할 수 있습니다:

```java
// 1) 단일 필드 Predicate: 필드 값 자체만을 검증
.field("age", "나이")
    .rule(S2RuleType.REQUIRED)                  // 값이 비면 람다를 실행하지 않고 통과하므로 함께 적음
    .rule((Integer val) -> val >= 19)
    .ko("만 19세 이상만 가입 가능합니다.")

// 2) 교차 필드 BiPredicate: 대상 필드 값과 전체 루트 객체를 함께 참조하여 검증
.field("deliveryDate", "배송희망일")
    .rule(S2RuleType.REQUIRED)
    .rule((val, target) -> {
        LocalDate delivery = (LocalDate) val;
        LocalDate order = S2Util.getValue(target, "orderDate");
        return order != null && delivery.isAfter(order);
    })
    .ko("배송희망일은 주문일자 이후여야 합니다.")

// 3) 빈 값 포함 검증 (.includeEmpty()): 값이 null/empty 상태여도 람다 검증을 실행 (예: 둘 중 하나는 필수)
.field("backupEmail", "비상연락 이메일")
    .rule((val, target) -> S2Util.isNotEmpty(val) || S2Util.isNotEmpty(S2Util.getValue(target, "phone")))
    .includeEmpty()
    .ko("비상연락 이메일과 전화번호 중 하나는 입력해야 합니다.")
```

> ⚠️ **서버 전용(Server-Only) 검증 주의사항**:
> Java 람다식(`Predicate`, `BiPredicate`)은 JVM 런타임 메모리 객체이므로 `getRulesJson()` 호출 시 **클라이언트(JavaScript)로 JSON 직렬화되지 않습니다**.
> 따라서 람다 커스텀 규칙은 **오직 서버 사이드 검증 시에만 동작**합니다.
> 클라이언트와 서버 양쪽에서 동일하게 교차 검증되어야 하는 규칙은 람다 대신 [`S2RuleType.REGEX`](#3-1-30가지-이상의-내장-규칙-s2ruletype) 또는 내장 규칙을 사용하십시오.
> `getRulesJson()`이 이런 규칙을 만나면 개발 중에 알 수 있도록 정의 위치마다 한 번(요청마다가 아님) `INFO` 로그로 안내합니다.

### 5-4. 규칙 JSON 으로 검증기 만들기 (`fromJson`)

규칙을 DB 나 설정 파일에 두고 재배포 없이 바꿀 때 사용합니다. `getRulesJson()`이 내보내는 형식을 그대로 읽으며, 정의용 키(`messages`, `key`)를 더 받습니다.

```java
String json = ruleRepository.findJson("signup");   // 예: DB 에 저장한 규칙
S2Validator<SignupCommand> validator = S2Validator.fromJson(json);
S2BindValidator.bind(validator).validate(command, bindingResult);   // 이후는 코드로 만든 검증기와 같음
```

```json
{"schemaVersion": 1, "fields": [
  {"name": "memo", "label": "메모",
   "rules": [{"type": "MAX_LENGTH", "value": 500,
              "messages": {"ko": "{0|은} 500자 이하로 입력하십시오.", "en": "{0} must be at most 500 characters."}}],
   "conditions": [[{"field": "type", "op": "IN", "value": ["A", "B"]}]]},
  {"name": "items", "label": "품목",
   "rules": [{"type": "EACH", "nestedRules": [{"name": "qty", "label": "수량", "rules": [{"type": "MIN_VALUE", "value": 1}]}]}]}
]}
```

| 위치 | 키 |
|---|---|
| 필드 | `name`(필수), `label`, `rules`, `conditions`. `rules`를 생략하면 필수 검증, 빈 배열이면 검사하지 않음 |
| 규칙 | `type`(필수, `S2RuleType` 이름), `value`(기준값, `REGEX`는 패턴), `message`(모든 언어), `messages`(언어 태그 → 템플릿), `key`(번들 키), `nestedRules`(`NESTED`/`EACH`) |
| 조건 | `field`, `op`(`S2Operator` 이름, 생략 시 `EQ`), `value`. 바깥 배열은 OR, 안쪽 배열은 AND |

- **엄격하게 검사합니다.** 모르는 키(예: `mesage` 오타), 모르는 규칙 타입·연산자, 맞지 않는 기준값, 지원하지 않는 `schemaVersion`은 `IllegalArgumentException`으로 거부하며 메시지에 경로(`$.fields[2].rules[0].type`)가 들어갑니다. JSON 문법 오류는 `S2JsonException`입니다.
- 커스텀 람다 규칙은 코드이므로 JSON 으로 정의할 수 없습니다.
- 설정 파일에 사람이 직접 쓰는 규칙은 `Feature.JSON5`를 넘기면 JSON5(작은따옴표, 따옴표 없는 키, 주석, 끝 쉼표)로 쓸 수 있습니다.

  ```java
  S2Validator<Map<String, Object>> v = S2Validator.fromJson("""
      { schemaVersion: 1, fields: [
        { name: 'memo', label: '메모', rules: [{ type: 'MAX_LENGTH', value: 500 }] },  // 메모 길이 제한
      ]}""", S2JsonUtil.Feature.JSON5);
  ```

---

### 5-5. Bean Validation 어노테이션으로 규칙 만들기 (`S2BeanValidation`)

이미 `@NotBlank`·`@Size`·`@Pattern` 등 Bean Validation(Jakarta Validation)을 쓰는 DTO 라면 규칙을 다시 쓰지 않고 브라우저 검증을 얻을 수 있습니다. 서버는 그대로 `@Valid`로 검증하고, 변환한 규칙은 화면용 규칙 JSON 에 씁니다.

```java
S2Validator<JoinForm> browserRules = S2BeanValidation.of(JoinForm.class)
        .labels(Map.of("name", "이름", "address.zip", "우편번호"))   // 경로 → 라벨
        .build();
model.addAttribute("rules", browserRules.getRulesJson(locale));

// Bean Validation 에 없는 규칙은 이어서 S2 로
S2Validator<JoinForm> withExtra = S2BeanValidation.of(JoinForm.class)
        .toBuilder()
        .field("vipCode", "VIP 코드").when("type", "VIP").rule(S2RuleType.REQUIRED)
        .build();
```

**대응표** — 변환한 규칙은 Bean Validation 보다 엄격하지 않습니다(서버가 받을 값을 브라우저가 막지 않음). 그렇게 바꿀 수 없는 제약은 서버 전용으로 남깁니다.

| Bean Validation | S2 규칙 | 비고 |
| :--- | :--- | :--- |
| `@NotBlank` | `REQUIRED` | |
| `@Size` (문자열) | `MIN_LENGTH` / `MAX_LENGTH` | |
| `@Size` (컬렉션·배열·Map) | `MIN_SIZE` / `MAX_SIZE` | 빈 목록은 브라우저에서 통과하고, 서버의 `@Size(min = 1)` 이 거부 |
| `@Min` `@Max`, `@DecimalMin` `@DecimalMax`(경계 포함) | `MIN_VALUE` / `MAX_VALUE` | 경계 미포함(`inclusive = false`)은 서버 전용 |
| `@PositiveOrZero` / `@NegativeOrZero` | `MIN_VALUE 0` / `MAX_VALUE 0` | `@Positive`·`@Negative`는 서버 전용 |
| `@Pattern` | `REGEX` | `flags`가 있거나 브라우저에서 같은 의미가 아닌 Java 전용 문법이면 서버 전용 |
| `@Email(regexp = ...)` | `REGEX` | 기본 `@Email`은 서버 전용(실용 모드에서 `EMAIL`) |
| `@NotNull` (숫자·날짜 등) | `REQUIRED` | 문자열·컬렉션·불리언의 `@NotNull`은 실용 모드에서만 |
| `@NotEmpty` | `REQUIRED` | 실용 모드에서만 |
| `@AssertTrue` | `ASSERT_TRUE` | `boolean` 이거나 `@NotNull`이 함께 있을 때만 (Bean Validation 은 `null`을 통과시킴) |
| `@AssertFalse` | `ASSERT_FALSE` | |
| `@Valid` 객체 / 컬렉션(`List<@Valid Item>` 포함) | `NESTED` / `EACH` | 자기 자신을 다시 참조하면 한 단계까지만. `Map` 값·목록 안의 목록·`@ConvertGroup`은 서버 전용 |
| `@Past` `@Future` `@Digits` `@Null`, 클래스 단위·커스텀 제약, `List<@NotBlank String>`, getter 의 제약 | — | 서버 전용 (`serverOnly()`로 확인, 클래스당 한 번 INFO 로그). 기본 그룹이 아닌 제약은 옮기지도 알리지도 않음 |

**옵션**

| 메서드 | 설명 |
| :--- | :--- |
| `labels(Map<String, String>)` | 필드 경로(`"name"`, `"address.zip"`, 행은 `"items.qty"`)별 라벨. Bean Validation 에는 화면 이름이 없으므로 지정을 권장합니다. |
| `labelResolver(Function<String, String>)` | `labels`에 없을 때 경로로 라벨을 찾는 함수. 예: `path -> messageSource.getMessage("joinForm." + path, null, path, locale)`. null 이면 필드명. |
| `practical()` | `@NotEmpty`, 문자열·컬렉션·불리언의 `@NotNull`, 기본 `@Email`도 변환합니다. 공백만 입력한 값이나 도메인에 점이 없는 이메일처럼 특이한 입력에서만 Bean Validation 보다 엄격합니다. |
| `toBuilder()` | 변환한 필드가 들어 있는 S2 빌더. `.field(...)`로 S2 규칙을 더한 뒤 `build()`. |
| `serverOnly()` | 변환하지 않은 제약 목록(`"birthDate @Past"` 형식). 클래스당 한 번 INFO 로그로도 남깁니다. |

**메시지**: Bean Validation 기본 메시지는 S2 내장 메시지(한국어 조사 자동 완성 포함)로 바뀝니다. 어노테이션에 직접 쓴 문구(`message = "이름은 {min}자 이상"`)는 그대로 쓰고 `{min}`·`{max}`·`{value}`·`{regexp}`를 실제 값으로 바꿉니다. 메시지 키(`{custom.key}`, 글과 섞어 쓴 것 포함)와 EL(`${...}`)은 S2 내장 메시지로 대신합니다.

**알려진 차이**: S2 는 앞뒤 공백(NBSP·전각 공백 포함)을 뺀 값으로 필수·최소 길이·형식을 판정하므로, `"a "` 같은 값의 `@Size(min = 2)`나 NBSP 만 있는 값의 `@NotBlank`는 브라우저에서만 실패할 수 있습니다. 일반 입력에서는 차이가 없고, 무작위 입력으로 Hibernate Validator 와 비교하는 시험이 이 범위를 확인합니다.

**빈 칸**은 반대로 서버만 거부할 수 있습니다. S2 규칙은 빈 값을 건너뛰지만, Bean Validation 은 빈 문자열(`""`)에도 `@Size(min = 2)`·`@Pattern`·`@Email(regexp = ...)`과 문자열 필드의 `@Min` 등을 적용합니다. 꼭 채워야 하는 칸이면 `@NotBlank`를 함께 달고, 비워도 되는 칸이면 Spring 의 `StringTrimmerEditor(true)`로 빈 문자열을 `null`로 바꾸십시오.

**서버 검증과 함께**: 서버는 Bean Validation 이 맡으므로 변환한 검증기로 서버를 다시 검증하지 마십시오(같은 오류가 두 번 납니다). Bean Validation 에 없는 규칙만 [`S2SpringValidator`](#bean-validation-과-함께-valid-흐름에-얹기-s2springvalidator)로 `@Valid` 흐름에 더합니다.

**의존성**: `jakarta.validation:jakarta.validation-api` 3.x(Spring Boot 는 `spring-boot-starter-validation`)가 필요하며 이 기능만 씁니다. 배포 POM 에는 선택 의존성(`<optional>true</optional>`)으로 표시되어 프로젝트로 끌려오지 않습니다. 없을 때 `S2BeanValidation.of()`를 부르면 추가할 의존성을 알려 주는 `IllegalStateException`이 나고, 나머지 기능은 그대로 동작합니다. `javax.validation`(Jakarta 이전)은 지원하지 않습니다.

## 6. 서버-클라이언트 통합 동기화 (Server-Client Sync)

**"서버에서 한 번 정의하고, 브라우저와 서버 양쪽에서 완벽히 실행한다."** 서버에서 작성한 검증 설계도를 JSON으로 추출하여 프론트엔드로 전달하면, 프론트엔드 추가 코드 작성 없이 동일한 검증 엔진이 구동됩니다.

```mermaid
sequenceDiagram
    autonumber
    actor User as 클라이언트 브라우저
    participant Controller as 스프링 컨트롤러
    participant Engine as S2Validator

    User->>Controller: GET /signup (페이지 요청)
    Controller->>Engine: getRulesJson() 호출
    Engine-->>Controller: 규칙 JSON 페이로드 반환
    Controller-->>User: data-s2-rules 속성이 포함된 HTML 렌더링
    Note over User: s2.validator.js 가 폼을 자동 감시<br/>입력/제출 시 브라우저 네이티브 툴팁으로 즉시 검증
    User->>Controller: POST /signup (폼 제출)
    Controller->>Engine: validate(command, bindingResult)
    Engine-->>Controller: 100% 동일한 규칙으로 서버 최종 검증 완료
```

### 6-1. 전 과정 구현 예제 (End-to-End)

#### 1. 서버: 공통 검증 설계도 정의

```java
private S2Validator<UserCommand> signupRules() {
    return S2Validator.<UserCommand>builder()
        .field("userId", "아이디").rule(S2RuleType.REQUIRED)
        .field("password", "비밀번호").rule(S2RuleType.REQUIRED).rule(S2RuleType.MIN_LENGTH, 8)
        .field("confirmPassword", "비밀번호 확인")
            .rule(S2RuleType.REQUIRED)
            .rule(S2RuleType.EQUALS_FIELD, "password")
            .ko("비밀번호 확인이 일치하지 않습니다.")
        .build();
}

// 한 번 바인딩해 GET 폼과 POST 처리에서 함께 사용
private final S2BindValidator.BoundContext<UserCommand> signup = S2BindValidator.bind(signupRules());
```

#### 2. 컨트롤러: 화면 렌더링 시 JSON 규칙 전달 (GET)

```java
@GetMapping("/signup")
public String signupPage(Model model) {
    String rules = signup.getRulesJson();
    model.addAttribute("rules", rules);
    return "signup";
}
```

#### 3. 뷰: HTML 폼에 규칙 연결 (View)

```html
<form id="signupForm" method="post" th:data-s2-rules="${rules}">
  <input name="userId" type="text" />
  <input name="password" type="password" />
  <input name="confirmPassword" type="password" />
  <button type="submit">가입하기</button>
</form>

<script type="module" th:src="@{/s2-util/js/s2.validator.js}"></script>
```

JSP 에서는 규칙을 `<c:out>` 으로 적습니다. `data-s2-rules='${rules}'` 처럼 그대로 쓰면 문구에 작은따옴표가 있을 때 속성이 거기서 끊겨 폼이 제출되지 않습니다.

```jsp
<form id="signupForm" method="post" data-s2-rules="<c:out value='${rules}'/>">
```

#### 4. 컨트롤러: 서버 사이드 최종 검증 (POST)

```java
@PostMapping("/signup")
public String signup(@ModelAttribute("command") UserCommand command, BindingResult result, Model model) {
    signup.validate(command, result);
    if (result.hasErrors()) {
        return signupPage(model); // 규칙 JSON 도 다시 담음 (빠뜨리면 다시 그린 폼에 브라우저 검증이 없음)
    }
    return "redirect:/welcome";
}
```

### 6-2. 기술 아키텍처 (`s2.validator.js`)

- **내장 정적 자원**: `s2.validator.js`는 `s2-validator.jar`의 `META-INF/resources/s2-util/js/` 경로에 내장 배포되어 별도 파일 복사 없이 웹 서버에서 즉시 로드됩니다 (Servlet 3.0+ 자동 서빙 규격 준수).
- **주석 없는 배포본**: 내려받는 크기를 줄이려고 jar 에 든 파일은 주석이 비어 있습니다. 설명(JSDoc)이 든 원본은 [GitHub](https://github.com/devershq/s2-util/blob/main/s2-validator/src/main/resources/META-INF/resources/s2-util/js/s2.validator.js)와 `-sources.jar` 에 있고, 줄 번호가 같습니다.
- **라이브러리를 올리면 JS 주소도 바뀌게 하십시오**: 서버가 캐시 기간을 알려 주지 않으면 브라우저는 받아 둔 파일을 오래 씁니다. 주소가 그대로면 라이브러리를 올린 뒤에도 옛 JS 로 검증합니다.
  - Spring Boot: `spring.web.resources.chain.strategy.content.enabled=true` 를 켜면 Thymeleaf `@{/s2-util/js/s2.validator.js}` 가 내용 해시가 붙은 주소로 바뀝니다. JSP 는 `ResourceUrlEncodingFilter` 빈도 등록하고 `<c:url>` 로 주소를 만드십시오.
  - 그 밖: `/s2-util/js/s2.validator.js?v=라이브러리버전` 처럼 직접 붙입니다.
  - 한 페이지에서는 모두 **같은 주소**로 부르십시오. 주소가 다르면 브라우저가 다른 모듈로 보아 검증이 두 번 실행됩니다. 이 문서의 `import … from '/s2-util/js/s2.validator.js'` 도 그 주소로 바꿔 씁니다(Thymeleaf 는 `<script type="module" th:inline="javascript">` 안에서 `import { S2Validator } from [[@{/s2-util/js/s2.validator.js}]];`).
- **프론트엔드 무의존성**: 순수 바닐라 ES6 자바스크립트로 구현되어 React, Vue, jQuery 등 특정 프레임워크에 종속되지 않습니다.
- **자동 바인딩 및 실시간 초기화**: `data-s2-rules` 속성이 부여된 모든 폼을 자동 감지(`MutationObserver`)하여 제출 시 검증하고, 입력(`input`/`change`) 시 즉시 오류를 리셋합니다.
  - 비밀번호 확인·종료일처럼 다른 칸을 보는 필드에 떠 있는 오류도, 그 다른 칸을 고쳐서 풀리면 바로 지웁니다. `form.reset()` 도 지난 검증의 오류를 지웁니다.
  - 규칙을 읽지 못하면(깨진 JSON 등) 제출을 막고 누른 버튼에 "입력 내용을 확인하지 못해 보내지 않았습니다." 라고 알리며, 까닭은 콘솔에 남깁니다.
- **스크립트로 보낼 때는 `form.requestSubmit()`**: `form.submit()` 과 jQuery `$('#f').submit()` 은 브라우저가 `submit` 이벤트를 내지 않아 검증 없이 제출됩니다(HTML `required` 도 마찬가지).
- **두 번 누르지 못하게 버튼을 잠글 때**: 폼에 건 `submit` 처리기는 검증보다 먼저 실행되므로, 바로 잠그면 검증에 걸린 폼의 버튼이 잠긴 채로 남습니다. 검증이 끝난 뒤에 잠그십시오:
  ```javascript
  form.addEventListener('submit', (e) => {
      setTimeout(() => { if (!e.defaultPrevented) button.disabled = true; }); // 검증이 막은 제출이면 잠그지 않음
  });
  ```
- **애플리케이션이 찾은 오류(아이디 중복 등)**: 입력칸에 `input.setCustomValidity('이미 쓰는 아이디입니다.')` 로 걸면 규칙의 오류와 함께 표시되고 제출을 막습니다. 사용자가 그 칸을 고치거나 `setCustomValidity('')` 를 부르면 사라집니다.
- **검증 없이 보내는 버튼(`formnovalidate`)**: 누른 제출 버튼에 `formnovalidate` 가 있으면 검증하지 않고 제출합니다(HTML 표준과 같음). 단계 이동·목록 행 더하기처럼 입력을 서버로 보내 화면만 다시 그리는 버튼에 씁니다: `<button type="submit" name="action" value="add" formnovalidate>`.
- **검증하는 값**: 브라우저가 실제로 보내는 값입니다.
  - 비활성(`disabled`) 입력칸(비활성 `fieldset` 안 포함)은 전송되지 않습니다. 같은 이름의 입력칸이 모두 비활성이면 화면에 없는 필드로 보아 `REQUIRED` 를 포함한 규칙을 건너뛰고, 조건과 교차 필드 규칙에서는 값이 없는 것으로 봅니다. 서버는 입력칸이 비활성이었는지 알 수 없어 그대로 검증하므로, 규칙에 같은 뜻의 `when(...)` 조건을 붙이십시오.
  - 같은 이름의 입력칸 여러 개(히든 `ids`, 반복되는 텍스트 입력칸)와 `<input type="file" multiple>`(파일 이름)은 서버의 `List` 필드처럼 목록입니다.
  - 파일 칸은 파일 이름으로 판정합니다. 서버의 `MultipartFile` 필드도 같아 `REQUIRED` 와 확장자 `REGEX` 가 양쪽에서 같은 답을 냅니다. 고르지 않은 칸은 빈 값이며, 서버는 내용이 없는(0바이트) 파일도 빈 값으로 봅니다. 크기·내용은 람다로 검사하십시오: `.rule((MultipartFile f) -> f.getSize() <= 5_000_000)`.
  - 날짜·숫자 칸에 브라우저가 값으로 읽을 수 없는 글자(`2026-02-30`, `1e`)가 남아 있으면 오류로 알립니다. 그대로 두면 브라우저가 빈 값을 보내, 사용자가 적은 값이 말없이 사라집니다.
  - `form="폼id"` 로 연결된 폼 밖의 입력칸도 포함합니다.
  - 체크하지 않은 체크박스는 전송되지 않으므로 빈 값입니다. Spring 의 `th:field`·`<form:checkbox>` 가 함께 만드는 표시자(`_필드`)가 있으면 서버의 `boolean` 필드처럼 `false` 로 봅니다. 표시자가 없는 폼에서는 `when("agree", false)` 대신 `when("agree", S2Operator.NE, true)` 를 쓰십시오(빈 값도 충족).
  - 제출 버튼은 누른 것만 값이 있으므로 조건에서 참조할 수 있습니다(`when("action", "publish")`). `validate` 를 직접 호출할 때는 버튼을 네 번째 인자로 넘기십시오: `S2Validator.validate(form, rules, data, event.submitter)`. 실시간 검증에는 누른 버튼이 없습니다.
  - 폼에 없는 값(스크립트가 모은 파일 목록 등)은 세 번째 인자로 넘기십시오: `S2Validator.validate(form, undefined, { files })`. 폼에 같은 이름의 칸이 있으면 넘긴 값이 우선합니다. 폼의 `submit` 처리기에서 부르면 뒤이어 실행되는 자동 검증도 이 값을 씁니다. 실시간 검증도 다음 `validate` 나 폼의 `reset` 까지 이 객체를 쓰며, 그 뒤에 사용자가 고친 칸은 폼의 값으로 봅니다. 첫 `validate` 전의 실시간 검증은 폼에 있는 값만 압니다.
- **히든 필드 및 커스텀 위젯 에러 프록시 (`{fieldName}_error`)**:
  숨김 입력 필드(`<input type="hidden">`)나 커스텀 드롭다운 등 브라우저 네이티브 툴팁을 띄울 수 없는 요소는 `name` 속성이 `{fieldName}_error`인 태그(`span`, `div` 등. `id`로는 찾지 않음)를 선언해두면 `s2.validator.js`가 해당 위치에 오류 메시지를 자동으로 렌더링합니다:
  ```html
  <input type="hidden" name="termsAgreed" value="" />
  <!-- 검증 실패 시 오류 메시지가 이곳에 자동 출력됩니다 -->
  <span name="termsAgreed_error" class="error-msg"></span>
  ```
- **수동 AJAX / Fetch 검증**:
  ```javascript
  import { S2Validator } from '/s2-util/js/s2.validator.js';
  const errors = S2Validator.validate('#signupForm');
  if (Object.keys(errors).length > 0) {
      // 검증 실패: 비동기 전송 중단
      return;
  }
  ```
  폼의 `submit` 이벤트에서 직접 보내는 코드(jQuery `$(form).on('submit', …)`, htmx `hx-post`)는 자동 검증보다 먼저 실행되어 잘못된 입력도 보냅니다. 그 처리기 첫머리에서 위처럼 검증하고, htmx 는 요청 직전 이벤트에서 막으십시오:
  ```javascript
  document.body.addEventListener('htmx:beforeRequest', (e) => {
      const { elt, requestConfig } = e.detail;
      const button = requestConfig.triggeringEvent?.submitter ?? elt;
      const form = elt.matches('form, button') && elt.closest('form[data-s2-rules]'); // hx-post 를 단 폼이나 폼 안의 버튼
      if (form && !button.formNoValidate && Object.keys(S2Validator.validate(form)).length > 0) e.preventDefault();
  });
  ```
  폼 안의 버튼이 저장이 아닌 일(목록 불러오기 등)을 하면 `formnovalidate` 를 붙이십시오.
- **히든 필드 자동 Fallback**:
  `{fieldName}_error` 프록시도 필드의 어떤 요소도 툴팁을 띄울 수 없는 경우(`type="hidden"`, `readonly`, `visibility:hidden`, 또는 닫힌 탭·아코디언 같은 `display:none` 컨테이너나 닫힌 `<details>`, `hidden="until-found"`, `inert` 안), S2Validator가 1px 투명 앵커 하나를 임시로 만들어 브라우저 네이티브 툴팁이 표시되도록 합니다 (폼 먹통 방지). 앵커는 히든 필드 바로 뒤, 또는 앵커 자신이 그려지도록 렌더링되지 않는 가장 바깥 컨테이너 바로 뒤에 둡니다. 라디오·체크박스 그룹은 필드당 앵커 하나입니다. 앵커는 메시지를 `aria-label`로 제공하고 `name`이 없어 전송되지 않으며, 다음 검증 시 또는 사용자 입력 시 자동으로 제거됩니다. 와일드카드 행 필드(`items[].x`)에도 적용됩니다.

- **사용자 오류 표시 (`setRenderer`)**:
  브라우저 기본 말풍선 대신 애플리케이션 방식(입력칸 아래 문구, 토스트, 탭 표시 등)으로 오류를 그릴 수 있습니다. 렌더러가 설정되어 있으면 브라우저 말풍선, `{fieldName}_error` 대리 요소, 히든 필드 앵커를 쓰지 않으므로, 숨은 필드의 메시지도 렌더러가 정한 위치에 표시됩니다. 렌더러의 예외는 기록만 하고 결과를 바꾸지 않아 오류가 있는 폼은 여전히 제출되지 않습니다. 렌더러는 전역이며 `setRenderer(null)`로 기본 UI 로 돌아갑니다.

  기본 제공 `classRenderer()`는 첫 오류 필드에 메시지 요소가 없거나 보이지 않으면 그 필드의 메시지를 브라우저 말풍선으로 보여 주고, 초점을 받을 수 없는 필드(히든 입력칸)면 메시지 요소가 보이는 곳으로 화면을 옮깁니다(`focus: false`면 둘 다 하지 않음). 서버가 같은 자리에 그려 준 오류(클래스, 메시지 요소의 글과 `aria-invalid`)는 사용자가 그 필드를 고치면 바로 지웁니다.
  ```html
  <input name="email" class="form-control" />
  <div class="invalid-feedback" data-s2-error-for="email"></div>

  <script type="module">
    import { S2Validator } from '/s2-util/js/s2.validator.js';

    // 기본 제공: 오류 필드에 `is-invalid` 와 aria-invalid="true" 추가, [data-s2-error-for]에 첫 메시지 표시, 첫 오류 필드로 초점 이동
    S2Validator.setRenderer(S2Validator.classRenderer()); // 옵션: { invalidClass, messageAttribute, focus }. invalidClass 는 여러 클래스도 가능: 'border-red ring'

    // 또는 직접 구현 (모든 메서드 선택)
    S2Validator.setRenderer({
      clear(form) { /* 검증 전마다 */ },
      show(form, errors) { showToast(Object.values(errors)[0][0]); }, // errors: { 필드명: [메시지] }
      clearField(form, fieldName) { /* 사용자가 이 필드를 수정함 (첫 검증 전에도 부름) */ },
      showField(form, fieldName, messages) { /* 실시간 검증: 필드 하나 표시 (초점 이동 금지) */ }
    });
  </script>
  ```

- **실시간 검증 (`data-s2-live`, `setLiveMode`)**:
  기본은 제출 시에만 검증합니다. 폼에 `data-s2-live="blur"`(칸을 벗어날 때, 오류가 난 칸은 고치는 즉시 해제) 또는 `"input"`(입력할 때마다)을 붙이거나 `S2Validator.setLiveMode('blur')`로 전역 기본값을 정합니다. 실시간 검증은 초점을 옮기거나 말풍선을 띄우지 않습니다. 렌더러가 있으면 `showField`/`clearField`로 그 필드만 갱신하고, 기본 UI 에서는 필드의 유효성 상태(`:invalid`/`:user-invalid` CSS)만 설정하며 말풍선은 제출 시 나타납니다. 입력칸 옆 메시지를 바로 보여 주려면 `classRenderer()`와 함께 쓰십시오. 마우스로 다른 곳을 누를 때의 검사는 버튼을 뗀 뒤에 하므로, 나타난 메시지에 버튼이 밀려 클릭이 사라지지 않습니다. 제출 시에는 지금처럼 모든 필드를 검증합니다.
  ```html
  <form th:data-s2-rules="${rules}" data-s2-live="blur"> ... </form>
  ```

- **폼 없는 검증 (`S2Validator.check(rules, data)`)**:
  `<form>` 없이 일반 데이터를 검증합니다. React·Vue 처럼 상태로 화면을 그리거나 JSON 을 보내기 전에 씁니다. 폼 검증과 같은 판정 엔진을 쓰며, 중첩 데이터(`{ items: [{ qty: 0 }] }`)와 펼친 키(`{ 'items[0].qty': 0 }`)를 모두 받습니다. 데이터에 없는 필드는 서버처럼 빈 값으로 판정하고, 없는 객체·행 아래는 검증하지 않습니다. 일반 객체와 배열만 펼치므로 클래스 인스턴스는 먼저 일반 객체로 바꾸십시오(단계마다 `{ ...instance }`). 화면에는 아무것도 표시하지 않습니다.
  ```js
  const errors = S2Validator.check(rulesJson, { name: '', items: [{ qty: 0 }] });
  // { name: ['이름은 필수 입력 항목입니다.'], 'items[0].qty': ['수량은 최소 1 이상 입력해야 합니다.'] }
  ```

---

## 7. S2Jpql: 안전한 동적 쿼리 빌더

Java Text Block(`"""`)과 템플릿 문법을 결합하여, 가독성 높은 동적 JPQL을 생성하면서도 SQL Injection을 원천 차단합니다.

### 7-1. 템플릿 기반 동적 JPQL 작성

```java
String jpql = """
    SELECT p
    FROM Product p
    WHERE 1=1
        {{=cond_name}}
        {{=cond_price}}
    {{=sort}}
""";

return S2Jpql.from(em).type(Product.class).query(jpql)
    .bindClause("cond_name", name, "AND p.name LIKE :name")
        .bindParameter("name", name, LikeMode.ANYWHERE)
    .bindClause("cond_price", price, "AND p.price >= :price")
        .bindParameter("price", price)
    .bindOrderBy("sort", sort, Map.of("name", "p.name", "price", "p.price", "id", "p.id"))
    .build().getResultList();
```

- `bindClause`의 키가 템플릿에 없으면 `IllegalArgumentException`이 납니다(조건이 빠진 채 조회하지 않음).
- 정렬 값이 요청에서 오면 위처럼 **허용할 이름과 JPQL 경로를 함께 넘기십시오**(목록에 없는 이름은 무시). `bindOrderBy("sort", sort)` 는 형식만 검사하므로, 사용자가 비밀번호 해시 같은 아무 필드로나 정렬해 값을 짐작할 수 있습니다.

### 7-2. 페이징 처리 (Pagination)

```java
// 정렬의 마지막에는 고유한 키를 둡니다. 정렬 값이 같은 행의 순서가 바뀌면 같은 행이 두 페이지에 나오거나 빠집니다.
// 1. 직접 페이징 (offset, limit)
S2Jpql.from(em).type(Product.class).query(jpql)
    .bindOrderBy("sort", "p.name, p.id")
    .limit(0, 20) // 첫 번째 페이지: 0 ~ 19번 행
    .build().getResultList();

// 2. 조건부 페이징: 조건이 true일 때만 페이징 적용
S2Jpql.from(em).type(Product.class).query(jpql)
    .bindOrderBy("sort", "p.name, p.id")
    .limit(pageable != null, pageNumber * pageSize, pageSize)
    .build().getResultList();
```

### 7-3. 보안 아키텍처: SQL Injection 원천 차단

> [!WARNING]
> **엄격한 아키텍처적 책임 분리:**
>
> - `bindClause()`는 오직 **정적 SQL 절 프래그먼트를 조건부로 포함**할 때만 사용해야 합니다.
> - `bindParameter()`는 오직 **동적 파라미터 값을 안전하게 바인딩**할 때만 사용해야 합니다.
>
> 1. **절(Clause)은 반드시 하드코딩된 문자열이어야 합니다**: 절대 사용자 입력값을 절 문자열에 직접 연결하지 마세요.
> 2. **모든 동적 값은 반드시 `bindParameter()`를 거쳐야 합니다**: `String.format`이나 `+` 연산자로 값을 절에 주입하지 마세요.

```java
// ✅ 안전한 사용: 절은 하드코딩되고, 값은 bindParameter를 통해 안전하게 바인딩됨
.bindClause("cond_name", userInput, "AND p.name LIKE :name")
    .bindParameter("name", userInput, LikeMode.ANYWHERE)

// ❌ 위험한 사용: 사용자 입력을 절 문자열에 결합하면 SQL Injection 발생!
.bindClause("cond", userInput, "AND p.name LIKE '%" + userInput + "%'")
```

---

## 8. S2Copier: 객체 복사

DTO·엔티티·Map·레코드 사이의 복사를 한 줄로 씁니다. 속성에 접근하는 방법은 클래스마다 한 번 찾아 `MethodHandle` 로 기억합니다.
필드 10개짜리 DTO 하나에 1µs 안팎이며 Spring `BeanUtils.copyProperties`(약 0.2µs)보다 느립니다(Java 17·21 에서 잰 값). 수십만 개를 한꺼번에 옮기는
반복문에서는 setter 로 직접 옮기십시오. 자세한 사용법은 [GUIDE_COPIER.ko.md](./GUIDE_COPIER.ko.md).

### 8-1. MethodHandle 기반 객체 매핑

```java
// 이름이 같은 속성을 복사
UserDTO dto = S2Copier.from(userEntity).to(UserDTO.class);
```

### 8-2. 부분 업데이트 & JPA Dirty Checking 연동

```java
// PATCH 요청에 최적화된 부분 업데이트
S2Copier.from(requestDto)
    .exclude("id", "createdAt")      // 보안/불변 필드 제외
    .map("nickName", "displayName")  // 이름이 다른 프로퍼티 매핑
    .ignoreNulls()                   // null 값 무시: JPA Dirty Checking을 깔끔하게 유도
    .to(existingEntity);
```

---

## 9. S2Core 툴킷: 필수 핵심 유틸리티

### 9-1. 동적 프로퍼티 접근 (`S2Util`)

Map, Record, Array, List, 일반 DTO 간의 계층형 프로퍼티를 자유자재로 읽고 씁니다:

```java
// 점/인덱스 표기법으로 깊은 속성 읽기
String city = S2Util.getValue(user, "address.city");
String role = S2Util.getValue(user, "roles[0].name");
String host = S2Util.getValue(user, "settings[mail.host]"); // Map 은 괄호에 키를 적음

// 동적으로 속성 값 변경
S2Util.setValue(user, "address.city", "대전");
```

기본값 없는 `getValue` 는 저장된 값을 그대로 돌려줍니다(빈 문자열·빈 컬렉션도 그대로 — 빈 값 여부는 `S2Util.isEmpty`). 기본값을 주면 빈 값·없음·변환 실패일 때 기본값을 돌려줍니다(`getValue(params, "sort", "name")`).
경로로 `class`(`getClass()`)·클래스 로더에는 닿을 수 없습니다(없는 속성으로 봄). 다만 `getValue` 는 getter 도 필드도 없으면 이름이 같은 메서드를 부르고(`getValue(file, "delete")` 는 파일을 지웁니다), `setValue`·`setValueAll` 은 setter 없는 필드에도 쓰므로, **요청에서 받은 키는 허용할 이름만 골라** 넘기세요.
없는 속성이나 경로 중간의 `null` 은 `null`(또는 기본값)이 되지만, **getter 자체가 예외를 던지면** `S2PropertyAccessException`(`getPropertyPath()`, 원인 포함)이 발생합니다. 검증·복사가 getter 실패를 빈 값으로 오인하지 않게 하기 위함입니다.

### 9-2. 지능형 듀얼 모드 캐시 (`S2Cache`)

- **기본 모드 (무의존성)**: `S2OptimisticCache`가 락 프리(Lock-free) 읽기와 원자적 쓰기를 제공합니다.
- **엔터프라이즈 모드 (Caffeine)**: 클래스패스에 Caffeine 라이브러리가 감지되면 최고 성능의 **Caffeine W-TinyLFU**로 자동 전환됩니다.
- **상태 확인**: `S2Cache.isCaffeineEnabled()`로 현재 활성화된 캐시 엔진을 확인할 수 있습니다.
- **직접 쓰는 캐시**: `S2Cache.resolve(이름, 키, 키타입.class, 값타입.class, 최대 개수, 만료 ms, 로더)` — 이름은 고정 상수로 씁니다.
  **빈 결과(`Optional.empty()`·빈 목록)도 기억**하므로, 나중에 생길 수 있는 값이면 만료를 주거나 그 값을 만들 때 `invalidate` 로 버리십시오.
  `S2Cache.invalidate(이름)` 은 그 캐시를, `S2Cache.invalidate(이름, 키)` 는 키 하나를 바로 버립니다(원본을 고쳤을 때). 애플리케이션 컨텍스트가 멈출 때(`@PreDestroy`)도 부르세요 —
  다시 시작한 뒤(Spring Boot DevTools, 재배포) 값 타입이 `List` 같은 JDK 클래스인 캐시가 이전 클래스 로더의 객체를 새 코드에 넘기는 일을 막습니다.
- **만료**: 만료 ms 는 값을 저장한 때부터 셉니다. 자주 읽어도 미뤄지지 않으므로, 원본이 바뀌면 늦어도 그 시간 뒤에는 새 값이 나옵니다
  (Caffeine 을 쓰면 캐시마다 0~2초가 더해집니다). 0 이면 만료되지 않습니다.
- **동시에 찾을 때**: 값이 없을 때 여러 스레드가 같은 키를 찾으면 하나만 로더를 실행하고 나머지는 그 결과를 같이 씁니다. 로더가 예외를 던지면
  기다리던 스레드가 직접 읽습니다. `s2.cache.dynamic.max_wait_ms`(시스템 속성, 기본 2000)보다 오래 걸리면 경고를 한 번 남기고, 한 스레드만 다시
  읽으며 나머지는 먼저 끝나는 쪽을 한 번 더 기다립니다. 원래 오래 걸리는 조회면 이 값을 늘리세요.
- **순환**: 로더들이 서로의 키를 계속 부르면(A → B → A) `IllegalStateException` 으로 끝납니다(병렬 스트림 안에서는 `StackOverflowError` 일 수
  있습니다).
- **크기**: 상한은 개수입니다(용량이 아님). 큰 객체를 담는 캐시는 최대 개수를 작게 주세요.

### 9-3. 버전 적응형 스레드 풀 (`S2ThreadUtil`)

- **Java 21+ 환경**: OS 스레드 낭비가 없는 **가상 스레드(Virtual Threads)**를 자동 감지하여 할당합니다.
- **Java 17 환경**: 최적화된 플랫폼 스레드 풀로 자동 폴백(Fallback)됩니다.
- **공용 실행기**: `S2ThreadUtil.getCommonExecutor()` 또는 `S2ThreadUtil.newExecutor(maxThreads)`.

| API | Java 21+ (가상 스레드) | Java 17 (플랫폼) |
|---|---|---|
| `getCommonExecutor()` | 동시 실행 제한 없음 (`s2.thread.virtual.max_concurrency` 로 상한 지정 가능) | 코어 수~코어 수×2 스레드, 대기열 1,000. 가득 차면 제출한 스레드가 직접 실행 |
| `newExecutor(n)` | 동시에 n개 실행 (0 이하: 제한 없음) | n개 고정 풀 (0 이하: 기본 크기) |
| `newExecutor(n, maxPending)` | 동시에 n개 실행, 대기 최대 maxPending개 | 같음 |

Java 21+ 에서는 `newExecutor(1)` 도 제출한 순서대로 실행한다는 보장이 없습니다. 순서가 중요하면 `Executors.newSingleThreadExecutor()` 를 쓰십시오.

**과부하 대비**

- `newExecutor(n)` 은 대기 작업 수에 제한이 없습니다. 처리보다 빠른 제출이 오래 이어지면 대기 작업이 쌓여 메모리가 바닥날 수 있습니다(가상·플랫폼 모두).
  요청량을 통제할 수 없는 곳에는 `newExecutor(n, maxPending)` 을 쓰십시오. 실행 중 n개 + 대기 maxPending개가 차면 **제출하는 스레드가 기다립니다**(역압).
  작업 안에서 같은 실행기에 하위 작업을 넣고 결과를 기다리면 가득 찼을 때 교착 상태가 될 수 있으므로, 하위 작업은 다른 실행기에 넣으십시오.
- DB 연결 풀·외부 API 처럼 한도가 있는 작업은 `getCommonExecutor()` 대신 `newExecutor(n[, maxPending])` 으로 동시 실행 수를 맞추십시오.
- 공용 실행기는 애플리케이션 전체가 같이 씁니다. 직접 닫지 마십시오(try-with-resources 포함).
- 공용 실행기 작업 안에서 **공용 실행기에 넣은 다른 작업을 기다리지 마십시오**(`join()`·`get()`). Java 17 에서는 대기열이 차기 전까지 스레드가 코어 수뿐이라, 스레드가 모두 기다리기만 하면 영구히 멈춥니다. Java 21+ 도 동시 실행 상한을 두면 같습니다.
  기다릴 하위 작업은 `newExecutor(n)` 으로 따로 만든 실행기에 넣으십시오. `HttpClient` 에 공용 실행기를 넘기고(`executor(...)`) 공용 실행기 작업에서 `send()` 를 부르는 것도 같은 경우입니다 — 응답 처리가 그 실행기로 들어갑니다.
- 공용 실행기(Java 17)는 대기열이 차면 제출한 스레드가 작업을 직접 실행합니다. 메모리는 안전하지만 제출한 쪽이 느려지고, 실행기가 종료된 뒤 낸 작업은 `RejectedExecutionException` 으로 거부됩니다.

**JVM 을 끄지 않는 재배포 (톰캣의 WAR 등)**

- 앱이 멈출 때(`@PreDestroy`·`contextDestroyed`) `S2ThreadUtil.shutdownCommonExecutor()` 를 부르십시오. 부르지 않으면 JVM 종료 훅이 옛 앱을 메모리에 붙듭니다. 프로세스를 다시 띄우는 배포(Spring Boot jar 등)에서는 필요 없고, s2-validator 의 Spring Boot 자동 설정을 쓰면 마지막 컨텍스트가 닫힐 때 자동으로 부릅니다.

**가상 스레드 pinning (Java 21~23)**

- Java 21~23 에서는 `synchronized` 블록 안에서 I/O 등으로 블로킹하면 가상 스레드가 실행 스레드에 묶여(pinning), 실행 스레드가 모두 묶이면 다른 가상 스레드까지 멈춥니다.
  Java 24 이상(JEP 491)에서는 해결되었으므로 가상 스레드는 **Java 24 이상을 권장**합니다. 21~23 에서는 `synchronized` 대신 `ReentrantLock` 을 쓰고, JDBC 드라이버 등은 최신 버전을 쓰십시오.

**시스템 속성**

| 속성 | 기본값 | 설명 |
|---|---|---|
| `s2.thread.virtual.enabled` | `true` | `false` 면 가상 스레드를 쓰지 않고 플랫폼 스레드로 동작(운영 중 pinning 문제 회피용) |
| `s2.thread.virtual.max_concurrency` | `0` (제한 없음) | 가상 스레드 공용 실행기의 동시 실행 상한 |
| `s2.thread.core_pool_size` / `max_pool_size` / `queue_capacity` | 코어 수 / ×2 / 1000 | 플랫폼 공용 실행기 설정(최대가 코어보다 작으면 코어를 최대에 맞춤) |

### 9-4. 최적화된 문자열 유틸리티 (`S2StringUtil`)

- **정규식 패턴 캐싱**: `S2StringUtil.replaceAll()`은 컴파일된 정규식 패턴을 캐싱하여 반복적인 `Pattern.compile()` 오버헤드를 제거합니다.
- **입력 정제**: `S2StringUtil.sanitizeInput()`으로 제어 문자(줄바꿈·탭 포함)를 지웁니다. HTML·스크립트는 지우지 않으므로 XSS 방지에는 쓸 수 없습니다.
- **조사 연산**: `S2StringUtil.appendJosa()`로 프로그램 코드에서 한국어 조사를 문맥에 맞게 덧붙입니다. 영어로 끝나는 말에는 병기형(`API은(는)`)이 붙습니다.
  - **영어 뒤에서도 고르기**: 읽는 소리를 철자로 짐작해 하나를 고르게 할 수 있습니다(`API는`, `URL은`, `Google로`, `100%는`). 짐작이므로 외래어 100개 중 3개쯤 틀려 처음에는 꺼져 있습니다. 한자·일본어 같은 다른 나라 글자와 `%` 밖의 기호에는 켜도 병기형이 붙습니다.
    - 앱 전체: 시작할 때 `S2StringUtil.setGuessEnglishJosa(true)` 를 한 번 부르거나, Spring Boot 는 `s2.validator.guess-english-josa: true`. 검증 메시지(화면 검증 포함)의 라벨 뒤에도 적용됩니다.
    - 그 호출만: `S2StringUtil.appendJosa("API", "은", true)`, `S2StringUtil.formatMessage(true, "{0|로} 로그인", "Google")`. 적은 값이 앱 전체 설정보다 우선하므로, 켠 앱에서 `false` 를 주면 그곳만 병기형입니다.

### 9-5. 경량 JSON (`S2JsonUtil`)

외부 의존성 없이 JSON 을 쓰고 읽고, 일반 Java 타입과 서로 매핑합니다. 의도적으로 작게 유지하는 유틸이며, 어노테이션·다형성·커스텀 직렬화기가 필요하면 Jackson 을 사용하십시오.

```java
String json = S2JsonUtil.toJson(order);                          // record, POJO, Map, List, java.time ...
Order parsed = S2JsonUtil.fromJson(json, Order.class);           // record 는 정식 생성자, POJO 는 인자 없는 생성자
List<Item> items = S2JsonUtil.fromJsonList(arrayJson, Item.class);
Map<String, Object> tree = S2JsonUtil.parseObject(json);         // Map / List / String / Long / Double / Boolean
Object relaxed = S2JsonUtil.parse(text, Feature.ALLOW_JAVA_COMMENTS, Feature.ALLOW_TRAILING_COMMA);
```

- **기본은 엄격한 표준 JSON**입니다. 주석, 작은따옴표, 끝 쉼표 등은 `Feature`로 켭니다.
- **사람이 쓰는 설정 파일**에는 `Feature.JSON5`를 쓰십시오. 공개 규격인 [JSON5](https://spec.json5.org/)(작은따옴표, 따옴표 없는 키, 주석, 끝 쉼표, 16진수, `.5`·`5.`·`+1`, `Infinity`/`NaN`, 줄 이어 쓰기)를 받습니다. 쓰기(`toJson`)는 항상 표준 JSON(큰따옴표)입니다.

  ```java
  Map<String, Object> config = S2JsonUtil.parseObject("{ name: '홍길동', // 이름\n retry: 0x3, }", Feature.JSON5);
  ```
- **JSON 이 잘못됐거나 매핑할 수 없으면 `S2JsonException`**입니다(글 대신 `null` 을 넘긴 것은 호출한 코드의 잘못이라 `IllegalArgumentException`). `null`이나 깨진 JSON 을 돌려주지 않으며, 파싱 오류는 문자 위치를, 매핑 오류는 경로(`$.items[1].qty`)를 담습니다.
- 뒤따르는 문자, 512단계보다 깊은 중첩, 1,000자를 넘는 숫자, 순환 참조, NaN/Infinity(`ALLOW_NON_NUMERIC_NUMBERS` 없이), 손실되는 숫자 변환(3.7 → `int`), 지원하지 않는 JDK 타입은 거부합니다. 직접 만든 예외처럼 JDK 클래스의 상태를 물려받은 객체도 그 값(예외의 문구 등)을 쓸 수 없어 거부하니, DTO 나 `Map` 으로 넘기십시오.
- 지원 타입(문자열, 숫자, 불리언, 열거형, `java.time`, `Date`, `UUID`, `URI`, `Locale`, `Optional`, 배열, 컬렉션, Map, record, POJO/DTO/VO)은 클래스 Javadoc 에 정리되어 있습니다. 매핑할 때 모르는 JSON 속성은 무시합니다.
- **제네릭:** `T data` 같은 타입 변수는 `class UserPage extends Page<User>` 처럼 타입을 정한 상위 클래스나 `Page<User>` 필드·record 구성요소로 풉니다. 정해지지 않은 타입 변수에 값이 오면(`fromJson(json, Page.class)`) `S2JsonException` 이고, `Page<?>` 필드는 파싱한 값(Map 등)을 그대로 담습니다.
- **DTO/VO 생성:** 인자 없는 생성자가 있으면 그것으로(private 도 가능), 없으면 불변 VO 로 보고 생성자 파라미터 이름과 JSON 키를 맞춰 만듭니다(`-parameters` 컴파일 필요. Spring Boot 와 s2-build-support 기본값). 생성자가 여럿이면 필드와 정확히 같은 파라미터를 가진 생성자를 씁니다. `final` 목록·`Map` 필드(`private final List<Item> items = new ArrayList<>()`)는 객체가 처음 만든 것을 비우고 채웁니다.
- **프록시:** Hibernate 지연 로딩 프록시와 Spring AOP 프록시는 실제 객체로 씁니다. 지연 로딩 엔티티는 이때 초기화되므로 세션(트랜잭션) 안에서 호출하십시오. 세션이 닫혔으면 예외입니다. 그 밖의 프록시(인터페이스로 만든 JDK 프록시 등)는 실제 객체를 알 수 없어 예외이니 DTO 로 바꿔 넘기십시오. Hibernate 바이트코드 강화 필드(`$$_hibernate_*`)는 제외합니다.

---

[//]: # 'S2_DEPS_INFO_START'

---

**선택 기능에 필요한 라이브러리** — 해당 기능을 쓸 때만 필요하고, 없어도 나머지 기능은 그대로 동작합니다. 앱에 이미 있는 라이브러리(Spring Boot 스타터나 서블릿 컨테이너가 가져온 것 포함)는 다시 추가하지 말고 그 버전을 그대로 쓰십시오. 아래 버전은 이 라이브러리를 빌드할 때 쓴 것이며, 앱의 Spring 을 여기에 맞춰 바꾸면 앱이 기동하지 못할 수 있습니다.

| 라이브러리 | 빌드에 쓴 버전 |
|---|---|
| `com.github.ben-manes.caffeine:caffeine` | 3.3.1 |
| `org.springframework:spring-context` | 6.2.19 |
| `org.springframework.boot:spring-boot-autoconfigure` | 3.5.16 |
| `jakarta.validation:jakarta.validation-api` | 3.1.1 |
| `jakarta.persistence:jakarta.persistence-api` | 3.2.0 |

[//]: # 'S2_DEPS_INFO_END'

s2-util Version: 2.4.0 (2027-01-01)
