# S2Util User Manual 🚀

🌐 **English** | [한국어](./MANUAL.ko.md)

> **Write Once, Validate Anywhere.**
> S2Util is a unified utility ecosystem that validates on the server (Java) and in the browser (JavaScript) with the same rules, and provides MethodHandle-based object mapping, caching, thread utilities and safe dynamic JPQL generation.

---

## 📑 Table of Contents

1. [Installation & Infrastructure](#1-installation--infrastructure)
   - [1-1. Dependencies & Components](#1-1-dependencies--components)
   - [1-2. S2Validator Static Analysis Plugin & Dead Code Detection](#1-2-s2validator-static-analysis-plugin--dead-code-detection-)
   - [1-3. Global Configuration (ResourceBundle)](#1-3-global-configuration-resourcebundle---optional)
   - [1-4. Spring Boot Auto-Configuration](#1-4-spring-boot-auto-configuration---optional)
2. [S2Validator: Strategic Validation Patterns](#2-s2validator-strategic-validation-patterns)
   - [A. Pattern: Immediate Mode](#a-pattern-immediate-mode)
   - [B. Pattern: Blueprint Mode](#b-pattern-blueprint-mode)
   - [C. Pattern: Spring Standard Alignment (Recommended)](#c-pattern-spring-standard-alignment-recommended)
   - [D. Pattern: Single Value & Condition Check Mode](#d-pattern-single-value--condition-check-mode)
3. [Comprehensive Rules & Conditional Logic](#3-comprehensive-rules--conditional-logic)
   - [3-1. 30+ Built-in Rules (S2RuleType)](#3-1-30-built-in-rules-s2ruletype)
   - [3-2. Conditional Validation (when & and)](#3-2-conditional-validation-when--and)
   - [3-3. Cross-Field Comparisons](#3-3-cross-field-comparisons)
4. [Messaging & Internationalization (i18n)](#4-messaging--internationalization-i18n)
   - [4-1. Inline Localization (.en, .ko, .message)](#4-1-inline-localization-en-ko-message)
   - [4-2. Smart Korean Postposition Auto-Completion](#4-2-smart-korean-postposition-auto-completion)
   - [4-3. User-facing Exception Messages (S2Localizable)](#4-3-user-facing-exception-messages-s2localizable)
5. [Advanced Validation Mechanics](#5-advanced-validation-mechanics)
   - [5-1. Object Graph Navigation (Dot, Bracket, Wildcard)](#5-1-object-graph-navigation-dot-bracket-wildcard)
   - [5-2. Recursive & Compositional Validation (EACH, NESTED)](#5-2-recursive--compositional-validation-each-nested)
   - [5-3. Custom Logic: Predicate & BiPredicate (Server-Only)](#5-3-custom-logic-predicate--bipredicate-server-only)
   - [5-4. Building a Validator from Rules JSON (fromJson)](#5-4-building-a-validator-from-rules-json-fromjson)
   - [5-5. Rules from Bean Validation Annotations (S2BeanValidation)](#5-5-rules-from-bean-validation-annotations-s2beanvalidation)
6. [Unified Integration: Server-Client Synchronization](#6-unified-integration-server-client-synchronization)
   - [6-1. End-to-End Implementation Example](#6-1-end-to-end-implementation-example)
   - [6-2. Technical Architecture (s2.validator.js)](#6-2-technical-architecture-s2validatorjs)
7. [S2Jpql: Secure Dynamic Query Builder](#7-s2jpql-secure-dynamic-query-builder)
   - [7-1. Template-Based Dynamic JPQL](#7-1-template-based-dynamic-jpql)
   - [7-2. Pagination Support](#7-2-pagination-support)
   - [7-3. Security Architecture: SQL Injection Prevention](#7-3-security-architecture-sql-injection-prevention)
8. [S2Copier: Object Mapping](#8-s2copier-object-mapping)
   - [8-1. MethodHandle-Powered Mapping](#8-1-methodhandle-powered-mapping)
   - [8-2. Selective Updates & JPA Dirty Checking](#8-2-selective-updates--jpa-dirty-checking)
9. [S2Core Toolkit: Essential Utilities](#9-s2core-toolkit-essential-utilities)
   - [9-1. Dynamic Property Access (S2Util)](#9-1-dynamic-property-access-s2util)
   - [9-2. Intelligent Dual-Mode Caching (S2Cache)](#9-2-intelligent-dual-mode-caching-s2cache)
   - [9-3. Version-Adaptive Threading (S2ThreadUtil)](#9-3-version-adaptive-threading-s2threadutil)
   - [9-4. Optimized String Utilities (S2StringUtil)](#9-4-optimized-string-utilities-s2stringutil)
   - [9-5. Lightweight JSON (S2JsonUtil)](#9-5-lightweight-json-s2jsonutil)

---

## 1. Installation & Infrastructure

### 1-1. Dependencies & Components

#### 🎯 **Option A: All-in-One Distribution (Recommended)**

Add a single dependency to access all modules (`s2-core`, `s2-validator`, and `s2-jpa`) pre-integrated:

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

#### 🧩 **Option B: Selective & Lightweight Modules**

For minimal footprint, declare only the specific sub-modules your application requires:

| Module                     | Dependency Coordinate            | Transitive Inclusion             | Key Capabilities                              |
| :------------------------- | :------------------------------- | :------------------------------- | :-------------------------------------------- |
| **S2Validator**            | `io.github.devers2:s2-validator` | Automatically includes `s2-core` | Server-client synchronized validation engine  |
| **S2BindValidator**        | `io.github.devers2:s2-validator` | Automatically includes `s2-core` | Seamless mapping to Spring `BindingResult`    |
| **S2Jpql**                 | `io.github.devers2:s2-jpa`       | Automatically includes `s2-core` | Safe template-based dynamic query builder     |
| **S2Copier**               | `io.github.devers2:s2-core`      | Zero external dependencies       | Object copy between DTOs, entities, maps      |
| **S2Cache / S2ThreadUtil** | `io.github.devers2:s2-core`      | Zero external dependencies       | High-performance cache & virtual thread tools |

```groovy
dependencies {
    // 1. Validation only
    implementation 'io.github.devers2:s2-validator:2.4.0'

    // 2. JPA dynamic queries only
    implementation 'io.github.devers2:s2-jpa:2.4.0'

    // 3. Core utilities & copier only (lightest)
    implementation 'io.github.devers2:s2-core:2.4.0'
}
```

---

### 1-2. S2Validator Static Analysis Plugin & Dead Code Detection ✨

**Catch Typos & Dead Code at Build Time.** The companion Gradle plugin analyzes AST (Abstract Syntax Tree) during Gradle build tasks before `compileJava`:

1. **Compile-Time Field Validation**: Checks if `.field("fieldName")` actually exists in target DTO classes. Names given by constants (`field(UserFields.NAME)`) are checked too.
2. **Chaining Completeness Check (Dead Code Detection)**:
   - `S2Validator.of()` chains **must** end with `.validate()`
   - `S2Validator.builder()` chains **must** end with `.build()`
   - `S2Validator.check()` chains **must** end with `.validate()`
   - Incomplete chains are flagged as build failures because incomplete validation is silent **dead code**.
3. **Rule Criterion and Condition Value Check**: literal mistakes such as `.rule(MAX_LENGTH, "abc")`, `.rule(MIN_VALUE, "19살")`, an invalid `REGEX`, a value for a rule that takes none (`.rule(EMAIL, "...")`) or `when(field, GT, "abc")` fail the build. This catches criterion mistakes at compile time without per-rule methods such as `.maxLength(10)`. A comparison field (`EQUALS_FIELD` etc.) missing from the DTO is a warning.

**[settings.gradle]**

```groovy
pluginManagement {
    repositories {
        mavenCentral()
        gradlePluginPortal()   // listing repositories drops the default (Gradle Plugin Portal), so list it too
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
> Field name static analysis finds the target DTO from an explicit type argument (e.g., `S2Validator.<UserDTO>builder()`) or from the declared type of the `S2Validator.of(dto)` argument.
> The task is skipped as `UP-TO-DATE` when no source changed, and supports the build cache.

---

### 1-3. Global Configuration (ResourceBundle) - [Optional]

Register a global resource bundle for centralized error messages:

```java
// Configure bundle name from messages.properties
S2BindValidator.setValidationBundle("messages");

// Usage with message keys:
// messages.properties -> err.required={0} is required.
.field("id", "User ID").rule(S2RuleType.REQUIRED, null, "err.required")
```

Separate several bundles with commas (`"messages/app,messages/common"`). When more than one has the key, the first is used.

---

### 1-4. Spring Boot Auto-Configuration - [Optional]

In a Spring Boot application, adding s2-validator as a dependency is enough; there is no separate starter.

> **Not required.** If you only use built-in messages or messages set in code (`.message()`, `.ko()`, `.en()`), nothing needs to be configured, and without validation keys in `messages.properties` the auto-configuration changes nothing. Use it to translate or reword validation messages outside the code (`messages.properties`), or to set the bundle and fallback language in `application.yml`.

 Without Spring this configuration is never loaded and the validator works as before (Spring Boot is a compile-only dependency and does not appear in the published POM).

```yaml
s2:
  validator:
    bundle: messages/validation   # validation message bundle (optional)
    default-locale: ko            # fallback language for messages (optional, JVM locale by default)
    use-message-source: true      # look message keys up in Spring's MessageSource first (default true)
    guess-english-josa: false    # true picks a particle after English too: API은(는) → API는 (default false, section 9-4)
    enabled: true                 # false turns the auto-configuration off
```

- **Messages:** message keys (built-in keys such as `valid.err.required`, and keys given with `.rule(type, value, key)`) are looked up in Spring's `MessageSource` first, so defining them in `messages.properties` (`spring.messages.basename`) overrides validation messages. Templates may use postposition auto-completion tokens such as `{0|은}`.
  ```properties
  # messages_ko.properties
  valid.err.required={0|을} 꼭 입력하세요.
  ```
  Errors shown by `th:errors` or `<form:errors>` can also be changed through Spring's per-field codes (`valid.err.required.joinForm.email`, `valid.err.required.email`). `{0|은}` works there too.
- **Request language:** `S2BindValidator` reads `LocaleContextHolder`, so it follows Spring MVC's `LocaleResolver` (Accept-Language, cookie, session).
- Lookup order: an explicit key (`.rule(type, value, key)`) in `MessageSource` → `bundle`, then the message set on the rule, then the built-in key (`valid.err.*`) in `MessageSource` → `bundle`, then the built-in message. So `valid.err.*` only changes the default text of rules without their own message.
- The settings are the validator's global settings; they apply when the context starts and are reset when it closes. `@WebMvcTest` tests get them too. With several live contexts (the test context cache), message keys are looked up in each of them, the most recently created first.
- To use another source (a database, for example) without Spring Boot, plug it in with `S2Validator.setMessageResolver((key, locale) -> …)`.

---

## 2. S2Validator: Strategic Validation Patterns

S2Validator provides 4 execution patterns tailored for various scenarios:

```mermaid
flowchart TD
    Req["Incoming Data"] --> Choice{"Validation Scenario"}
    Choice -->|"One-off method logic"| A["Immediate Mode<br>S2Validator.of()"]
    Choice -->|"Reusable instance rules"| B["Blueprint Mode<br>S2Validator.builder()"]
    Choice -->|"Spring MVC Form"| C["Spring Standard<br>S2BindValidator.bind()"]
    Choice -->|"Simple value/condition"| D["Single Value Mode<br>S2Validator.check()"]
```

### A. Pattern: Immediate Mode

**Usage:** `S2Validator.of(target, [failFast])`

Ideal for quick, one-off validation within service or controller methods.

```java
// 1. Exception Mode (Default: throws S2ValidationException upon failure)
S2Validator.of(userInput)
    .field("email").rule(S2RuleType.REQUIRED).rule(S2RuleType.EMAIL)
    .validate();

// 2. Boolean Mode (Returns boolean instead of throwing exception)
boolean isValid = S2Validator.of(userInput, false)
    .field("age").rule(S2RuleType.MIN_VALUE, 20)
    .validate();

// 3. Simple required check: omitting rules applies REQUIRED
S2Validator.of(userInput)
    .field("name", "Name")
    .field("phone", "Phone")
    .validate();
```

#### Required-check policy (intended design)

| Declaration | Empty value | Notes |
|---|---|---|
| `.field("name", "Name")` | **Rejected** | With no rules, `REQUIRED` is applied. Shorthand for a simple required check. |
| `.field("email", "Email").rule(EMAIL)` | **Accepted** | Once any rule is added, only the added rules apply. Format rules skip empty values. |
| `.field("email", "Email").rule(REQUIRED).rule(EMAIL)` | **Rejected** | State `REQUIRED` when the value must also be present. |

- The server and the browser (rules JSON) behave the same.
- Rules that do not skip empty values: `ASSERT_TRUE`/`ASSERT_FALSE`, and custom lambdas with `.includeEmpty()`.
- A field with only custom lambda rules counts as a field with rules, so `REQUIRED` is not applied.
- The implicit check uses the built-in message (`{0} is required.`). To change it per field, state the rule
  (`.rule(S2RuleType.REQUIRED).en("…")`); to change it globally, define the `valid.err.required` key in the
  [global message bundle](#1-3-global-configuration-resourcebundle---optional).

### B. Pattern: Blueprint Mode

**Usage:** `S2Validator.builder()`

Defines a reusable, immutable, thread-safe validator schema.

```java
// Define reusable validation schema once
S2Validator<UserDTO> schema = S2Validator.<UserDTO>builder()
    .field("id", "User ID").rule(S2RuleType.REQUIRED)
    .field("email", "Email").rule(S2RuleType.EMAIL)
    .build();

// Execute repeatedly on multiple instances
schema.validate(userA);
schema.validate(userB);
```

### C. Pattern: Spring Standard Alignment (Recommended)

**Usage:** `S2BindValidator.bind(validator)` — binds a validator built with `S2Validator.builder()` to Spring (unlike `S2Validator.of(target)`, which validates one object immediately)

Seamlessly integrates with Spring MVC and automatically populates `BindingResult`. The validator instance is passed directly, so there is no global state to collide or reset between tests. Building a validator is cheap (well under a microsecond for a typical form), so it may also be built per request; keep it in a constant or Spring bean when the rule definition itself is expensive. Use the same instance (or the same rule-definition method) for the GET form (`getRulesJson()`) and the POST handler (`validate()`) so both apply identical rules.

```java
// Recommended: Define as a static constant or Spring Bean in controller
private static final S2Validator<UserDTO> USER_VALIDATOR = S2Validator.<UserDTO>builder()
    .field("name").rule(S2RuleType.REQUIRED)
    .build();

@PostMapping("/join")
public String join(@ModelAttribute UserDTO user, BindingResult result) {
    S2BindValidator.bind(USER_VALIDATOR).validate(user, result);

    if (result.hasErrors()) {
        return "joinForm"; // Native Spring MVC error handling
    }
    return "redirect:/success";
}
```

#### Choosing how to bind

| Approach | When to use |
|---|---|
| **Field** `private final BoundContext<T> x = S2BindValidator.bind(rules());` | Default. Built once per controller instance and shared by the GET form and the POST handler. |
| **Constructor** `this.x = S2BindValidator.bind(rules());` | The rule definition uses injected dependencies (e.g. a code-list service). |
| **Per call** `S2BindValidator.bind(rules()).validate(...)` | Rules change at runtime (e.g. options loaded from a DB). Building costs ~0.5µs for a typical form. |

> [!WARNING]
> Field initializers run **before** the constructor body. If `rules()` reads a dependency assigned in the constructor or injected with `@Autowired`, it is still `null` there and a field initializer throws `NullPointerException`. Bind in the constructor after the assignment, or bind per call:
>
> ```java
> private final CodeService codeService;
> private final S2BindValidator.BoundContext<SignupCommand> signup;
>
> public SignupController(CodeService codeService) {
>     this.codeService = codeService;
>     this.signup = S2BindValidator.bind(signupRules()); // signupRules() may use codeService here
> }
> ```

`BoundContext` only holds the validator and reads the request locale on every call, so keeping it in a field is thread-safe.

#### Adding to the `@Valid` flow with Bean Validation (`S2SpringValidator`)

If you already use Bean Validation (`@NotBlank` etc.), you can add S2 rules without changing controller code. `S2SpringValidator` is a Spring `SmartValidator`: register it with `@InitBinder` and it runs with Bean Validation on `@Valid`/`@Validated`, and both write to the same `BindingResult`. No extra dependency (`spring-context`).

```java
private static final S2Validator<JoinForm> JOIN_RULES = S2Validator.<JoinForm>builder()
    .field("bizNo", "Business No.").rule(S2RuleType.BIZRNO, true)
    .field("vipCode", "VIP code").when("type", "VIP").rule(S2RuleType.REQUIRED)
    .build();

@InitBinder("joinForm")
void initBinder(WebDataBinder binder) {
    binder.addValidators(S2SpringValidator.of(JoinForm.class, JOIN_RULES)); // Bean Validation stays as is
}

@PostMapping("/join")
String join(@Valid @ModelAttribute JoinForm joinForm, BindingResult result) { ... } // errors from both
```

Messages use the request locale, and validation groups (hints) are ignored (use `when` conditions for role-specific rules). For the page's rules JSON use `adapter.getValidator().getRulesJson(locale)`.

> [!WARNING]
> Where Spring does not use `@InitBinder`, the S2 rules are **left out without any error**. Validate there in the controller yourself, with `JOIN_RULES.validateAll(form, locale)`.
>
> - The name in `@InitBinder("joinForm")` is the model name. For `@ModelAttribute("command") JoinForm` write `@InitBinder("command")`.
> - For a list body (`@RequestBody List<@Valid JoinForm>`) Spring runs Bean Validation only.

#### Collecting errors (`validateAll` — REST/JSON)

`validate(target)` throws on the first error, while `validateAll` returns every error as an `S2ValidationResult`. `toMap()` has the same `{field: [messages]}` shape as the browser `s2.validator.js` returns, so it can be sent as is.

```java
S2ValidationResult result = USER_RULES.validateAll(user, locale);
if (!result.isValid()) {
    return ResponseEntity.badRequest().body(result.toMap()); // {"email": ["Invalid email format for email."]}
}
```

### D. Pattern: Single Value & Condition Check Mode

**Usage:** `S2Validator.check(value, [label])`

Validates individual variables, values, or arbitrary business conditions without needing an enclosing DTO or Map:

```java
// 1) Single Value - Boolean Mode (returns true/false without throwing exceptions)
boolean isValidEmail = S2Validator.check("user@example.com")
    .rule(S2RuleType.REQUIRED)
    .rule(S2RuleType.EMAIL)
    .validate();

// 2) Single Value - Exception Mode with Label (throws S2ValidationException on failure)
S2Validator.check(userInput, "User Name")
    .rule(S2RuleType.REQUIRED)
    .rule(S2RuleType.MIN_LENGTH, 2)
    .validate();

// 3) Pure Condition Expression Mode (without a rule only REQUIRED is checked, which false passes, so add ASSERT_TRUE)
S2Validator.check(order.isPayable(), "Order")
    .rule(S2RuleType.ASSERT_TRUE)
    .en("The order is not in a payable status.")
    .ko("결제 가능한 주문 상태가 아닙니다.")
    .validate();
```

---

## 3. Comprehensive Rules & Conditional Logic

### 3-1. 30+ Built-in Rules (S2RuleType)

| Category               | Available Rule Types                                                                  |
| :--------------------- | :------------------------------------------------------------------------------------ |
| **Basic Constraints**  | `REQUIRED`, `ASSERT_TRUE`, `ASSERT_FALSE`, `EQUALS_FIELD`                             |
| **Length & Bounds**    | `LENGTH`, `MIN_LENGTH`, `MAX_LENGTH`, `MIN_BYTE`, `MAX_BYTE`, `MIN_SIZE`/`MAX_SIZE` (count)                          |
| **Numeric Checks**     | `NUMBER`, `MIN_VALUE`, `MAX_VALUE`                                                    |
| **Format Validation**  | `EMAIL`, `LOGIN_ID`, `INTERNATIONAL_TEL_NO`, `PASSWORD`, `REGEX`                      |
| **Region-Specific** 🇰🇷 | `TEL_NO`, `MPHONE_NO`, `ZIP`, `BIZRNO`, `JUMIN`, `NWINO`, `PASSWORD_ANSWR`            |
| **Date & Time**        | `DATE`, `DATE_AFTER`, `DATE_BEFORE`                                                   |
| **Text & Content**     | `TEXT_INTACT`, `TEXT_COMBINE`, `EACH`, `NESTED`                                       |

#### Key Security & Formatting Rules

- **Criterion values**:
  - A value given to a rule that takes none (`.rule(S2RuleType.EMAIL, "err.email")`) throws `IllegalArgumentException` when the validator is built. The message key is the third argument: `.rule(S2RuleType.EMAIL, null, "err.email")`.
  - `JUMIN` and `BIZRNO` take only `true` or `false`.
- **`ASSERT_TRUE` / `ASSERT_FALSE` (checkboxes and consent)**:
  - Empty values (an unchecked checkbox is not submitted) are judged too, so `ASSERT_TRUE` alone is enough for a required consent checkbox.
  - Adding `REQUIRED` as well produces two messages (required + must be checked) when unchecked.
  - The strings `true`/`on`/`yes`/`1` (checked) and `false`/`off`/`no`/`0`/empty (unchecked) are recognized, so `Map` binding and `value="1"` checkboxes work as well.
- **Surrounding spaces and upper limits (`LENGTH` / `MAX_LENGTH` / `MAX_BYTE`)**:
  - Rules judge the value with surrounding spaces trimmed, but upper-limit rules judge the original value that is actually submitted and stored. This rejects values padded past the limit (`"ab"` + 1,000 spaces).
  - A value of only spaces is empty, and `MIN_LENGTH`/`MIN_BYTE` judge the trimmed content (spaces cannot fill a minimum).
    Because such a value can still be stored as is, upper-limit rules judge its original length (300 spaces fail `MAX_LENGTH 10`; `LENGTH` fails only when exceeded).
  - A line break in a `<textarea>` counts as two characters (CRLF), because browsers submit it that way and the server receives that length. HTML `maxlength` counts it as one, so text within `maxlength` can still fail `MAX_LENGTH` when it has many line breaks.
  - Both the server and the browser count length like Java's `String.length()` (as `@Size` does), so an emoji usually counts as two or more. `REGEX` works on Unicode characters (code points); to count an emoji as one, limit the text with a pattern such as `.{1,10}`.
- **Multiple values (collections, arrays, checkbox groups, multi-selects)**:
  - Length, byte, numeric, format and date rules are judged per element and every element must pass (empty elements are skipped). `String[]` parameter maps are validated as is.
  - `REQUIRED` passes only if at least one element is not empty (`["", " "]` is empty).
  - Check the count with `MIN_SIZE`/`MAX_SIZE` (e.g. pick 2 to 5 interests). A single value counts as one. Choosing nothing is an empty value and passes `MIN_SIZE`, so add `REQUIRED` when a choice is mandatory. Inputs left empty are counted too (a file input with nothing chosen is not).
  - In a form with rows (`items[0].qty`, `items[1].qty`), `field("items").rule(MIN_SIZE, 1)` counts the rows. With no row at all the browser treats the field as one that is not on the page and skips it, and the server judges it.
- **Form parameter `Map`**:
  - A `Map` with flattened keys (`{"items[0].qty": "3", "address.zip": "01234"}`) is validated like a nested one: `items[].qty`, `address.zip`, and `REQUIRED`, `MIN_SIZE`, `MAX_SIZE`, `NESTED` and `EACH`. Rows written with a key instead of a number (`byCode[A1].qty`) are validated by `byCode[].qty`.
- **`MIN_VALUE` / `MAX_VALUE` (numeric range)**:
  - The browser also reads a value with a comma every three digits (`1,000,000`) as a number. On the server a `@NumberFormat(pattern = "#,###")` field already holds a number, so both give the same answer.
  - If the field is a string on the server, `"1,000"` is not a number and is rejected. To stop commas in the browser too, add `NUMBER`.
- **`DATE` (date format)**:
  - Accepts `yyyyMMdd`, `yyyy-MM-dd`, `yyyy.MM.dd` and what `<input type="datetime-local">` sends (`2026-01-02T10:30`), and rejects days that do not exist (`2026-02-30`).
- **`DATE_AFTER` / `DATE_BEFORE` (date and time comparison)**:
  - `LocalDate`, `LocalDateTime`, `ZonedDateTime`, `OffsetDateTime`, `Instant`, `java.util.Date`, `java.sql.Date`, `Timestamp`, `Calendar`, `YearMonth`, `Year` and strings can be compared with each other. A date without time is midnight, a month is its first day and a year is January 1; zoned values use the system time zone.
  - Strings accept `yyyyMMdd` (optional `-`/`.` separators) with an optional time (`T` or a space, then `HH:mm[:ss]`), so `<input type="datetime-local">` values are compared too. A month (`2026-01`), a year (`2026`) and a date-time with a time zone (`2026-01-02T00:00:00Z`, `…+09:00`) are read as well.
  - A time of day (`LocalTime`, `java.sql.Time`, the `10:30` of `<input type="time">`) is compared only with another time of day. The day is not known, so for hours past midnight (`22:00` to `06:00`) the end counts as earlier.
  - If either side cannot be read, or a time of day meets a date, the comparison is skipped and passes (same on server and browser). When the declaration looks wrong, such as a type that does not fit, this is reported once in the server log and the browser console.
  - Add the `DATE` rule for format checks. `DATE` accepts dates and date-times only, so check a time of day or a month received as a string with `REGEX`.
- **`PASSWORD` (Modern Standard Compliance)**:
  - Requires a 3-way combination: English letters (`a-zA-Z`), numbers (`0-9`), and special characters (`!@#$%^&*()_+-=[]{};':"\|,.<>/?~```).
  - Length: **8 to 64 characters** (aligned with KISA and modern security guidelines).
  - *Custom Password Policy*: For alternative rules (e.g., requiring uppercase), use `S2RuleType.REGEX`:
    ```java
    // Example: Min 8 chars, at least 1 uppercase, 1 lowercase, 1 number, 1 special char
    .field("password", "Password")
        .rule(S2RuleType.REGEX, "^(?=.*[a-z])(?=.*[A-Z])(?=.*\\d)(?=.*[@$!%*?&])[A-Za-z\\d@$!%*?&]{8,}$")
        .en("Password must include uppercase, lowercase, numbers, and special characters.");
    ```
- **`MPHONE_NO` (mobile) / `TEL_NO` (phone number)**:
  - Accept numbers with hyphens (`010-1234-5678`, `02-123-4567`) and digits only (`01012345678`, `021234567`). Digits starting with 010 must be 11 long. A value that passed may have hyphens or not, so store the numbers in one form.
    To require hyphens use `REGEX`: `.rule(S2RuleType.REGEX, "^01[016789]-\\d{3,4}-\\d{4}$")`.
  - `TEL_NO` accepts the area codes in use (02, 031-033, 041-044, 051-055, 061-064), mobile numbers, service numbers (030, 050, 060, 070, 080 and `0507-1234-5678`) and nationwide numbers (`1588-1234`). It rejects area codes that do not exist (`099-…`) and special numbers such as `114`.
- **`PASSWORD_ANSWR` (password recovery answer)**: 10 to 80 characters of Korean or English letters, digits and spaces. To accept shorter answers use `REGEX` or `MIN_LENGTH`.
- **`JUMIN` (Resident Registration Number)**:
  - **Default (`.rule(S2RuleType.JUMIN)`)**: Validates 13 digits (hyphen allowed), a real calendar birth date (leap years, month/day validity, not later than today in Korea), and the gender code (1–8, 9, 0). The check digit (last digit) is not verified.
  - **Checksum (`.rule(S2RuleType.JUMIN, true)`)**: Additionally verifies the legacy Modulo 11 check digit for people born before October 2020.
  - **Why checksum is off by default**: Since October 2020, any newly issued or changed number gets random suffix digits regardless of birth date. A number cannot reveal when it was issued, so the check digit would reject valid numbers of people born earlier who were reissued a number.
- **`BIZRNO` (Business Registration Number)**:
  - **Default (`.rule(S2RuleType.BIZRNO)`)**: Checks the format only: `000-00-00000` or 10 digits.
  - **Check digit (`.rule(S2RuleType.BIZRNO, true)`)**: Also verifies the 10th (check) digit, rejecting made-up numbers that only match the format (e.g., `123-45-67890`). Opt-in because test data often uses made-up numbers.

### 3-2. Conditional Validation (`when` & `and`)

Apply rules conditionally based on other field values:

```java
S2Validator.<PaymentDTO>builder()
    .field("paymentMethod").rule(S2RuleType.REQUIRED)
    // Field 'cardNumber' is required ONLY WHEN paymentMethod == "CARD"
    .field("cardNumber")
        .when("paymentMethod", "CARD")
        .rule(S2RuleType.REQUIRED)
        .rule(S2RuleType.LENGTH, 16)
    // Multiple conditions with and()
    .field("taxId")
        .when("paymentMethod", "INVOICE")
        .and("isBusiness", true)
        .rule(S2RuleType.REQUIRED)
    .build();
```

- **`when` applies to every rule of its `field`**, not just to the rule before it, and means the same before or after `rule`. To make only some rules conditional, declare the field twice.
  ```java
  .field("cardNumber").rule(S2RuleType.LENGTH, 16)                                  // always 16 characters if given
  .field("cardNumber").when("paymentMethod", "CARD").rule(S2RuleType.REQUIRED)      // required only when paying by card
  ```
- **Another `when` means "or"**: the rules run if any of them matches. Use `and` when all must match.

#### Comparison Operators (`S2Operator`)

`when(field, value)` means "equal". For other comparisons pass an operator. The server and the browser judge them the same way.

```java
.field("guardianName").when("age", S2Operator.LT, 14).rule(S2RuleType.REQUIRED)          // guardian required under 14
.field("reason").when("status", S2Operator.IN, List.of("REJECT", "HOLD")).rule(S2RuleType.REQUIRED)
.field("memo").when("type", S2Operator.NE, "NORMAL").and("amount", S2Operator.GTE, 1000000).rule(S2RuleType.REQUIRED)
.field("phone").when("email", S2Operator.EMPTY).rule(S2RuleType.REQUIRED)                 // phone required without email
```

| Operator | Satisfied when |
|---|---|
| `EQ` (default) | Equal. For a checkbox group, it contains the value. A numeric value compares by magnitude (`1` = `"1.0"`), a string as text (`"01"` ≠ `"1"`), and a boolean also accepts what a checkbox sends (`on`, `1`, ...). `when(field, null)` and `when(field, "")` mean empty |
| `NE` | Not equal (the negation of `EQ`, so an empty value also satisfies it) |
| `GT` `GTE` `LT` `LTE` | Numeric comparison. Reads plain numbers and numbers with a comma every three digits (`"1,000,000"`); empty or non-numeric values do not satisfy it |
| `IN` / `NOT_IN` | Equal to one of the listed values (collection or array) / to none of them. A checkbox group satisfies `IN` if it contains any |
| `EMPTY` / `NOT_EMPTY` | Empty / present. Blank strings and unchecked groups are empty. A boolean `false` is not, so write `when(field, false)` |

- A value that does not fit the operator (`"abc"` for `GT`, a non-list for `IN`, a list for `EQ`) throws `IllegalArgumentException` when the validator is built.
  So does a condition that cannot tell which row is meant, such as `when("items[].type", …)` on a field outside the list.
- The condition field is looked up in the current row/object first, then outer objects up to the root (including row conditions such as `items[].type`).
- An object (`address`) used in a condition counts as present even when nothing is set inside it (`{}`). To look at a value inside, use the inner field (`address.zip`).
- A list (`items`) used in a condition is present when it has rows. In a form, it has rows when any control of a row (`items[0].qty`) is submitted. Controls that are not submitted, such as an unchecked checkbox, do not count unless a Spring marker (`_items[0].checked`) accompanies them.

### 3-3. Cross-Field Comparisons

Easily compare two fields within the same target object:

```java
S2Validator.<RegisterDTO>builder()
    // Password confirmation match
    .field("confirmPassword")
        .rule(S2RuleType.REQUIRED)                  // an empty value is not compared, so require it too
        .rule(S2RuleType.EQUALS_FIELD, "password")
        .en("Passwords do not match.")
    // Date range verification
    .field("endDate")
        .rule(S2RuleType.DATE_AFTER, "startDate")
        .en("End date must be after start date.")
    .build();
```

---

## 4. Messaging & Internationalization (i18n)

### 4-1. Inline Localization (`.en`, `.ko`, `.message`)

Attach messages right after a rule in the builder chain. Each call applies to the rule just before it.

| Method | Meaning |
|---|---|
| `.message(template)` | **Default message for every language** that has no language-specific message. Enough for a single-language service. |
| `.message(template, locale)` | Message for one language. One given with a country (`Locale.TAIWAN`) is used first for that country, and for the whole language when there is no language-only message. A `null` or `Locale.ROOT` locale = `.message(template)`. |
| `.ko(template)` / `.en(template)` | Shortcuts for `.message(template, Locale.KOREAN)` / `.message(template, Locale.ENGLISH)`. |
| `.rule(type, value, messageKey)` | Look the message up by key in the bundle set with `S2Validator.setValidationBundle(...)` (see 1-3). |

```java
// 1) Single-language service: one default message
.field("name", "이름")
    .rule(S2RuleType.REQUIRED)
    .message("{0|은} 꼭 입력해 주세요.")

// 2) Default message + per-language overrides
.field("age", "나이")
    .rule(S2RuleType.MIN_VALUE, 19)
    .message("만 19세 이상이어야 합니다.")               // any language without its own message
    .en("Age must be at least 19.")                    // English requests
    .message("19歳以上である必要があります。", Locale.JAPAN) // Japanese requests

// 3) Message key from the bundle (messages.properties: err.adult={0} must be at least {1}.)
.field("age", "Age")
    .rule(S2RuleType.MIN_VALUE, 19, "err.adult")
```

**Lookup order** (for the request locale):

1. Bundle message for a key given on the rule (`.rule(type, value, key)`) (`setValidationBundle` + key)
2. Message for the request language (`.message(template, locale)`, `.ko`, `.en`); one of the same country (`zh-TW`) is used first
3. Default message (`.message(template)`, `Locale.ROOT`)
4. Message for the default locale's language (`S2Validator.setDefaultLocale`)
5. Bundle message for the rule type's built-in key (`valid.err.required` etc.)
6. Built-in message of the rule (Korean/English)

Placeholders: `{0}` is the field label and `{1}` the rule criterion (e.g. `19`, or the target field's label for `EQUALS_FIELD`). Messages are rendered on the server, so the rules JSON sent to the browser already contains the text for the request locale.

**Labels as message keys.** Write a label as `"#{key}"` and it becomes the text for the request locale. The key is looked up in the message resolver (Spring `MessageSource`, 1-4), then in the validation bundle; if not found, the key itself is shown. The `{0}` of error messages, the target label of cross-field rules (`{1}`) and the `label` in the rules JSON sent to the browser all use the resolved text, and Korean postpositions (`{0|은}`) follow it. Only a label that is entirely `#{…}` is treated as a key; any other label is used as is.

```java
// messages.properties: term.email=이메일 / messages_en.properties: term.email=Email
.field("email", "#{term.email}").rule(S2RuleType.REQUIRED)
// ko → "이메일은 필수 입력 항목입니다."  en → "Email is required."
```

### 4-2. Smart Korean Postposition Auto-Completion

S2Util automatically completes and attaches the grammatically correct Korean postposition (`{0|은}`, `{0|이}`, `{0|을}`, `{0|로}`, etc.) by analyzing the final consonant (batchim) of the preceding field label as well as the 'ㄹ' batchim exception.

Paired slash notations (such as `이/가`) often lead to typos and pairing errors (e.g., `이/로`). With S2Util, simply specifying **any single postposition** from the group will automatically determine and complete the appropriate particle matching the preceding word (e.g., specifying "이" completes to "가" for words without batchim, and "이" for words with batchim):

```java
// "아이디" (no batchim) + "은" -> completes to "는": "아이디는 필수입니다."
.field("id", "아이디").rule(S2RuleType.REQUIRED).ko("{0|은} 필수입니다.")

// "이름" (with batchim) + "는" -> completes to "은": "이름은 필수입니다."
.field("name", "이름").rule(S2RuleType.REQUIRED).ko("{0|는} 필수입니다.")

// "사과" (no batchim) + "이" -> completes to "가": "사과가..."
// "책" (with batchim) + "이" -> completes to "이": "책이..."
.field("item", "사과").rule(S2RuleType.REQUIRED).ko("{0|이} 선택되지 않았습니다.")

// 'ㄹ' batchim exception handled automatically: "총괄로", "집으로"
.field("role", "총괄").rule(S2RuleType.REQUIRED).ko("{0|으로} 배정할 참여자를 선택해주세요.") // -> "총괄로 배정할 참여자를 선택해주세요."
```

Supported postpositions (give one, its pair is chosen automatically): 은/는, 이/가, 을/를, 과/와, (으)로, (으)로부터, (이)나, (이)란, 아/야, 이어/여, 이에/예, (이)며, (이)든, (이)라, (이)라고, (이)랑.
Write "이에요/예요" as `{0|이에}요` (한마디 → 한마디예요, 멍석 → 멍석이에요). A digit is judged by how it is read (3은, 2는); any other character that is not Hangul gets both forms (`ABC은(는)`). To pick one after English too, see section 9-4.

### 4-3. User-facing Exception Messages (`S2Localizable`)

Exception messages (`getMessage()`) are English so that logs and searches look the same on every server. A failure a
user may see can also carry a **message key** (`S2MessageKey`); `getLocalizedMessage(locale)` renders it in the
**request's** language. `S2RuntimeException` takes a key, and any other exception type (for a checked one, `IOException`
or similar) can implement `S2Localizable`.

```java
throw new S2RuntimeException("File already exists: " + path,          // English, for logs
        S2MessageKey.of("com.example.errors", "file.exists", fileName)); // {0|은} josa works in Korean text

// Error handler: the user's language, never internal details
@ExceptionHandler(Exception.class)
ResponseEntity<String> handle(Exception e, Locale locale) {
    return ResponseEntity.badRequest()
            .body(S2Localizable.localizedMessageOrDefault(e, locale)); // no key: a generic message
}

// Validation failures separately: they have no key, and getMessage() is already the user's text
@ExceptionHandler(S2ValidationException.class)
ResponseEntity<String> handle(S2ValidationException e) {
    return ResponseEntity.badRequest().body(e.getMessage());
}
```

- Without a separate `S2ValidationException` handler the user gets the generic message instead of the validation message.
  The language of a validation message is fixed when validating, so pass the request locale: `validate(locale)`.
- Lookup: the application bundle (`S2ResourceBundle.setDefaultBasename`, to override any text; separate several with commas), then the key's bundle;
  `_ko_KR`, `_ko`, then the base file. It **never falls back to the server's default locale**, so an English request gets
  English even on a Korean server (unlike `ResourceBundle.getBundle`). Files are read as UTF-8 and cached.
- Keys go only on failures a user can act on (retry, another file, a smaller file). Others get the generic
  `s2util.error.generic` text, which the application bundle can override.
- `findLocalizedMessage` looks through wrapped exceptions and uses the innermost message (the cause is more specific
  than its wrapper); it returns empty when nothing is user-facing.
- Cost: storing the key is two references; text is rendered only when `getLocalizedMessage` is called.

---

## 5. Advanced Validation Mechanics

### 5-1. Object Graph Navigation (Dot, Bracket, Wildcard)

Navigate deeply nested DTOs and collections effortlessly:

- **Dot Notation (`.`)**: Object traversal (e.g., `user.profile.address.zipCode`)
- **Bracket Indexing (`[n]`)**: Specific collection/array item (e.g., `orders[0].id`). For a `Map` the brackets hold the key (`byCode[A1].qty`, or `settings[mail.host]` for a key with a dot), the same names Spring binds from a form. `byCode[].qty`, which looks at every entry of a `Map`, is judged only by the server.
- **Wildcard (`[]`)**: Validate every item in a list (e.g., `cart.items[].price`). A row's nested object or list is validated with `field("items[].address").rule(NESTED, addressValidator)` or `rule(EACH, …)` (error path `items[0].address.zip`). A name can have only one `[]`; validate a list inside a list with `field("orders[].items").rule(EACH, itemValidator)` (`orders[].items[].qty` throws `IllegalArgumentException`). Errors come in declaration order on both the server and the browser.

### 5-2. Recursive & Compositional Validation (EACH, NESTED)

```java
// 1. Sub-validator blueprint
S2Validator<ItemDTO> itemValidator = S2Validator.<ItemDTO>builder()
    .field("name").rule(S2RuleType.REQUIRED)
    .field("price").rule(S2RuleType.MIN_VALUE, 0)
    .build();

// 2. Composed in parent validator
S2Validator.<OrderDTO>builder()
    .field("orderId").rule(S2RuleType.REQUIRED)
    .field("items").rule(S2RuleType.EACH, itemValidator) // Validates every list item
    .field("shippingInfo").rule(S2RuleType.NESTED, shippingValidator) // Validates nested object
    .build();
```

**Referring to outer fields.** Inside a NESTED/EACH sub-validator (and in wildcard rows), a cross-field target (`EQUALS_FIELD`, `DATE_AFTER`, `DATE_BEFORE`) and a `when` condition are looked up in the current object first, then in each outer object up to the root. The browser uses the same order, and the message shows the label declared in the validator that owns the field. The target of a field with a row number or a key (`items[0].end`, `byCode[A1].end`) is also looked up in that row first. A target with the same name as the field itself (the `start` of a row compared with `start`) skips the field and means the outer `start`. For a sub-validator on a dotted name such as `field("order.items")`, the object in between (`order`) is an outer object too. For a field written without a sub-validator (`order.items[].end`), write the target in full: `order.start`.

```java
S2Validator.<OrderDTO>builder()
    .field("orderDate", "Order date")
    .field("items", "Items").rule(S2RuleType.EACH, S2Validator.<ItemDTO>builder()
        .field("deliveryDate", "Delivery date").rule(S2RuleType.DATE_AFTER, "orderDate") // root field
        .field("giftMessage", "Gift message").when("giftWrap", true).rule(S2RuleType.REQUIRED) // row field
        .build())
    .build();
// → "Delivery date cannot be earlier than Order date." (a field with the same name in the row wins over the root)
```

**Dynamic rows: keep indices contiguous.** When the user deletes a row, the remaining inputs may be named `items[0]` and `items[2]`. The browser validates only the rows that exist, and a `null` element in a `Map`/`List` target is skipped on the server too. But Spring's data binding to a DTO list auto-grows the list and fills the gap with an **empty object** (`new ItemDTO()`), which the server cannot tell apart from a real empty row, so the server reports `items[1].*` errors for a row that is not on the screen. Renumber the rows after deleting one so the indices stay `0..n-1`, with `S2Validator.reindex(form, collection)`:

```javascript
import { S2Validator } from '/s2-util/js/s2.validator.js';

deleteButton.addEventListener('click', () => {
  row.remove();
  S2Validator.reindex(form, 'items'); // items[0], items[2], items[5] -> items[0], items[1], items[2]
});
// Nested collection: pass its full path, e.g. S2Validator.reindex(form, 'items[0].options')
```

It renames, in document order, the `name` of inputs (including sub-paths such as `items[2].addr.zip` and `{fieldName}_error` proxies) and `data-s2-error-for` attributes; other collections and `id` attributes are left as they are. An error shown on the list itself (such as `MAX_SIZE`) is removed once the rows left satisfy it. It is never applied automatically, because indices can be meaningful (e.g. map keys or IDs such as `items[1234]`). If other scripts look inputs up by `name`, let them do so after renumbering.

### 5-3. Custom Logic: Predicate & BiPredicate (Server-Only)

Inject custom business lambdas when built-in rule types are not sufficient:

```java
// 1) Single-field Predicate: validates only the field value
.field("age", "Age")
    .rule(S2RuleType.REQUIRED)                  // an empty value skips the lambda and passes, so require it too
    .rule((Integer val) -> val >= 19)
    .en("Must be 19 or older.")

// 2) Cross-field BiPredicate: inspects both the field value and the root object
.field("deliveryDate", "Delivery Date")
    .rule(S2RuleType.REQUIRED)
    .rule((val, target) -> {
        LocalDate delivery = (LocalDate) val;
        LocalDate order = S2Util.getValue(target, "orderDate");
        return order != null && delivery.isAfter(order);
    })
    .en("Delivery date must be later than order date.")

// 3) Include empty values: runs lambda even when the value is null or empty (e.g. one of two is required)
.field("backupEmail", "Backup Email")
    .rule((val, target) -> S2Util.isNotEmpty(val) || S2Util.isNotEmpty(S2Util.getValue(target, "phone")))
    .includeEmpty()
    .en("Enter a backup email or a phone number.")
```

> ⚠️ **Server-Only Validation Rule**:
> Java lambdas (`Predicate`, `BiPredicate`) are JVM runtime bytecode objects and **cannot be serialized to JSON** for `s2.validator.js`.
> Therefore, custom lambda rules **execute exclusively on the server side**.
> If a rule must be enforced on both client and server, use [`S2RuleType.REGEX`](#3-1-30-built-in-rules-s2ruletype) or built-in rules.
> When `getRulesJson()` meets such a rule, it logs an `INFO` notice once per definition site (not per request) so this is visible during development.

### 5-4. Building a Validator from Rules JSON (`fromJson`)

Use it to keep rules in a database or configuration and change them without a redeploy. It reads the shape `getRulesJson()` writes, plus the definition keys `messages` and `key`.

```java
String json = ruleRepository.findJson("signup");   // e.g. rules stored in a database
S2Validator<SignupCommand> validator = S2Validator.fromJson(json);
S2BindValidator.bind(validator).validate(command, bindingResult);   // same as a validator built in code
```

```json
{"schemaVersion": 1, "fields": [
  {"name": "memo", "label": "Memo",
   "rules": [{"type": "MAX_LENGTH", "value": 500,
              "messages": {"ko": "{0|은} 500자 이하로 입력하십시오.", "en": "{0} must be at most 500 characters."}}],
   "conditions": [[{"field": "type", "op": "IN", "value": ["A", "B"]}]]},
  {"name": "items", "label": "Items",
   "rules": [{"type": "EACH", "nestedRules": [{"name": "qty", "label": "Qty", "rules": [{"type": "MIN_VALUE", "value": 1}]}]}]}
]}
```

| Level | Keys |
|---|---|
| Field | `name` (required), `label`, `rules`, `conditions`. Without `rules` it is a required check; an empty array checks nothing |
| Rule | `type` (required, `S2RuleType` name), `value` (criterion; the pattern for `REGEX`), `message` (any language), `messages` (language tag → template), `key` (bundle key), `nestedRules` (`NESTED`/`EACH`) |
| Condition | `field`, `op` (`S2Operator` name, default `EQ`), `value`. The outer array is OR, each inner array is AND |

- **Strict:** unknown keys (a `mesage` typo), unknown rule types or operators, criteria that do not fit and an unsupported `schemaVersion` fail with `IllegalArgumentException`; the message names the path (`$.fields[2].rules[0].type`). JSON syntax errors are `S2JsonException`.
- Custom lambda rules are code and cannot be defined in JSON.
- For rules written by hand in a configuration file, pass `Feature.JSON5` to write them in JSON5 (single quotes, unquoted keys, comments, trailing commas).

  ```java
  S2Validator<Map<String, Object>> v = S2Validator.fromJson("""
      { schemaVersion: 1, fields: [
        { name: 'memo', label: 'Memo', rules: [{ type: 'MAX_LENGTH', value: 500 }] },  // memo length limit
      ]}""", S2JsonUtil.Feature.JSON5);
  ```

---

### 5-5. Rules from Bean Validation Annotations (`S2BeanValidation`)

DTOs that already use Bean Validation (Jakarta Validation) — `@NotBlank`, `@Size`, `@Pattern` and so on — get browser validation without writing the rules again. The server keeps validating with `@Valid`; the converted rules go into the rules JSON for the page.

```java
S2Validator<JoinForm> browserRules = S2BeanValidation.of(JoinForm.class)
        .labels(Map.of("name", "Name", "address.zip", "ZIP code"))   // path → label
        .build();
model.addAttribute("rules", browserRules.getRulesJson(locale));

// Add rules Bean Validation lacks as S2 rules
S2Validator<JoinForm> withExtra = S2BeanValidation.of(JoinForm.class)
        .toBuilder()
        .field("vipCode", "VIP code").when("type", "VIP").rule(S2RuleType.REQUIRED)
        .build();
```

**Mapping** — converted rules are never stricter than Bean Validation (the browser never blocks a value the server accepts). Constraints that cannot be converted that way stay server-only.

| Bean Validation | S2 rule | Notes |
| :--- | :--- | :--- |
| `@NotBlank` | `REQUIRED` | |
| `@Size` (text) | `MIN_LENGTH` / `MAX_LENGTH` | |
| `@Size` (collection, array, map) | `MIN_SIZE` / `MAX_SIZE` | An empty list passes in the browser; `@Size(min = 1)` rejects it on the server |
| `@Min` `@Max`, `@DecimalMin` `@DecimalMax` (inclusive) | `MIN_VALUE` / `MAX_VALUE` | Exclusive bounds (`inclusive = false`) stay server-only |
| `@PositiveOrZero` / `@NegativeOrZero` | `MIN_VALUE 0` / `MAX_VALUE 0` | `@Positive`/`@Negative` stay server-only |
| `@Pattern` | `REGEX` | Server-only with `flags` or Java-only syntax the browser cannot evaluate the same way |
| `@Email(regexp = ...)` | `REGEX` | Plain `@Email` is server-only (`EMAIL` in practical mode) |
| `@NotNull` (numbers, dates, ...) | `REQUIRED` | `@NotNull` on text, collections or booleans only in practical mode |
| `@NotEmpty` | `REQUIRED` | Practical mode only |
| `@AssertTrue` | `ASSERT_TRUE` | Only on `boolean` or with `@NotNull` (Bean Validation accepts `null`) |
| `@AssertFalse` | `ASSERT_FALSE` | |
| `@Valid` object / collection (incl. `List<@Valid Item>`) | `NESTED` / `EACH` | A self-reference is expanded one level. Map values, lists of lists and `@ConvertGroup` stay server-only |
| `@Past` `@Future` `@Digits` `@Null`, class-level and custom constraints, `List<@NotBlank String>`, constraints on getters | — | Server-only (see `serverOnly()`; logged once per class at INFO). Constraints outside the default group are neither converted nor listed |

**Options**

| Method | Description |
| :--- | :--- |
| `labels(Map<String, String>)` | Labels by field path (`"name"`, `"address.zip"`, rows as `"items.qty"`). Bean Validation has no display names, so setting them is recommended. |
| `labelResolver(Function<String, String>)` | Finds a label by path when `labels` has none, e.g. `path -> messageSource.getMessage("joinForm." + path, null, path, locale)`. Null falls back to the field name. |
| `practical()` | Also converts `@NotEmpty`, `@NotNull` on text, collections and booleans, and plain `@Email`. Stricter than Bean Validation only for unusual input such as only spaces or an e-mail domain without a dot. |
| `toBuilder()` | An S2 builder that already has the converted fields; add S2 rules with `.field(...)`, then `build()`. |
| `serverOnly()` | The constraints that were not converted (`"birthDate @Past"`). Also logged once per class at INFO. |

**Messages**: Bean Validation's default messages become the S2 built-in messages (with Korean particle auto-completion). A message written on the annotation (`message = "at least {min} characters"`) is used as is, with `{min}`, `{max}`, `{value}` and `{regexp}` replaced by the actual values. Message keys (`{custom.key}`, also when mixed with text) and EL (`${...}`) fall back to the S2 built-in message.

**Known differences**: S2 judges required, minimum length and format on the value with surrounding spaces (including NBSP and the ideographic space) trimmed, so `@Size(min = 2)` on a value like `"a "`, or `@NotBlank` on a value of only NBSP, can fail in the browser only. Ordinary input behaves the same, and a test comparing against Hibernate Validator with random input checks this scope.

**A blank field**, on the other hand, can be rejected by the server only. S2 rules skip an empty value, but Bean Validation also applies `@Size(min = 2)`, `@Pattern`, `@Email(regexp = ...)`, and `@Min` and the like on a text field, to an empty string (`""`). Add `@NotBlank` when the field must be filled in; when it may stay blank, turn empty strings into `null` with Spring's `StringTrimmerEditor(true)`.

**With server validation**: the server is validated by Bean Validation, so do not validate it again with the converted validator (the same error would appear twice). Add only the rules Bean Validation lacks to the `@Valid` flow with [`S2SpringValidator`](#adding-to-the-valid-flow-with-bean-validation-s2springvalidator).

**Dependency**: needs `jakarta.validation:jakarta.validation-api` 3.x (Spring Boot: `spring-boot-starter-validation`), used by this feature only. The published POM lists it as optional (`<optional>true</optional>`), so it is not pulled into your project. Without it, `S2BeanValidation.of()` throws an `IllegalStateException` naming the dependency to add, and everything else keeps working. `javax.validation` (pre-Jakarta) is not supported.

## 6. Unified Integration: Server-Client Synchronization

**"Define on the server once, enforce everywhere."** Export your server-side ruleset to JSON and let the frontend validate forms natively.

```mermaid
sequenceDiagram
    autonumber
    actor User as Client Browser
    participant Controller as Spring Controller
    participant Engine as S2Validator

    User->>Controller: GET /signup
    Controller->>Engine: getRulesJson()
    Engine-->>Controller: JSON Rules Payload
    Controller-->>User: Render HTML with data-s2-rules
    Note over User: s2.validator.js monitors form<br/>Validates on submit/input natively
    User->>Controller: POST /signup (Form submission)
    Controller->>Engine: validate(command, bindingResult)
    Engine-->>Controller: Verified (100% Identical logic)
```

### 6-1. End-to-End Implementation Example

#### 1. Define Shared Rules on Server

```java
private S2Validator<UserCommand> signupRules() {
    return S2Validator.<UserCommand>builder()
        .field("userId", "User ID").rule(S2RuleType.REQUIRED)
        .field("password", "Password").rule(S2RuleType.REQUIRED).rule(S2RuleType.MIN_LENGTH, 8)
        .field("confirmPassword", "Confirm Password")
            .rule(S2RuleType.REQUIRED)
            .rule(S2RuleType.EQUALS_FIELD, "password")
            .en("Passwords do not match.")
        .build();
}

// Bind once; the GET form and the POST handler share it
private final S2BindValidator.BoundContext<UserCommand> signup = S2BindValidator.bind(signupRules());
```

#### 2. Pass JSON in Controller (GET)

```java
@GetMapping("/signup")
public String signupPage(Model model) {
    String rules = signup.getRulesJson();
    model.addAttribute("rules", rules);
    return "signup";
}
```

#### 3. Attach to HTML Form in View

```html
<form id="signupForm" method="post" th:data-s2-rules="${rules}">
  <input name="userId" type="text" />
  <input name="password" type="password" />
  <input name="confirmPassword" type="password" />
  <button type="submit">Register</button>
</form>

<script type="module" th:src="@{/s2-util/js/s2.validator.js}"></script>
```

In JSP write the rules with `<c:out>`. Written as is (`data-s2-rules='${rules}'`), an apostrophe in a message ends the attribute there and the form is never submitted.

```jsp
<form id="signupForm" method="post" data-s2-rules="<c:out value='${rules}'/>">
```

#### 4. Validate on Server (POST)

```java
@PostMapping("/signup")
public String signup(@ModelAttribute("command") UserCommand command, BindingResult result, Model model) {
    signup.validate(command, result);
    if (result.hasErrors()) {
        return signupPage(model); // adds the rules JSON again (without it the re-rendered form has no browser validation)
    }
    return "redirect:/welcome";
}
```

### 6-2. Technical Architecture (`s2.validator.js`)

- **Built-in Resource**: `s2.validator.js` is packaged directly inside `s2-validator.jar` at `META-INF/resources/s2-util/js/` (Servlet 3.0+ static resource auto-discovery).
- **Shipped without comments**: to keep the download small, the comments in the file inside the jar are blanked out. The source with its JSDoc is on [GitHub](https://github.com/devershq/s2-util/blob/main/s2-validator/src/main/resources/META-INF/resources/s2-util/js/s2.validator.js) and in `-sources.jar`, at the same line numbers.
- **Let the JS URL change with the library version**: when the server sends no cache lifetime, browsers keep using the file they already have for a long time. With an unchanged URL, forms are still validated by the old JS after an upgrade.
  - Spring Boot: set `spring.web.resources.chain.strategy.content.enabled=true`, and Thymeleaf's `@{/s2-util/js/s2.validator.js}` becomes a URL with a content hash. For JSP, also register a `ResourceUrlEncodingFilter` bean and build the URL with `<c:url>`.
  - Otherwise: append the version yourself, as in `/s2-util/js/s2.validator.js?v=LIBRARY_VERSION`.
  - Use the **same URL** everywhere on a page. The browser treats different URLs as different modules, and validation runs twice. Replace the `import … from '/s2-util/js/s2.validator.js'` lines in this document with that URL too (in Thymeleaf, `import { S2Validator } from [[@{/s2-util/js/s2.validator.js}]];` inside `<script type="module" th:inline="javascript">`).
- **Zero Frontend Dependencies**: Vanilla ES6 JavaScript without requiring external libraries (No jQuery/React/Vue lock-in).
- **Auto-binding**: Automatically observes forms marked with `data-s2-rules` and handles validation on submit and real-time input.
  - An error shown on a field that looks at another one (a password confirmation, an end date) also goes away as soon as editing that other field settles it. `form.reset()` clears the errors of the last validation too.
  - If the rules cannot be read (broken JSON), the form is not submitted, the clicked button says "The form could not be checked, so it was not submitted.", and the reason is in the console.
- **Submit from a script with `form.requestSubmit()`**: for `form.submit()` and jQuery's `$('#f').submit()` the browser fires no `submit` event, so the form is sent without validation (the same goes for HTML `required`).
- **Disabling the button against double clicks**: a `submit` handler on the form runs before the validation, so a button disabled right away stays disabled when the validation stops the form. Disable it after the validation:
  ```javascript
  form.addEventListener('submit', (e) => {
      setTimeout(() => { if (!e.defaultPrevented) button.disabled = true; }); // not when the validation stopped it
  });
  ```
- **Errors the application finds (a taken user name)**: `input.setCustomValidity('This name is taken.')` shows the error together with those of the rules and stops the submission. It goes away when the user edits that input or you call `setCustomValidity('')`.
- **Submitting without validation (`formnovalidate`)**: if the clicked submit button has `formnovalidate`, the form is submitted without validation (same as HTML). Use it for buttons that only send the input to the server to re-render the form, such as step navigation or adding a row: `<button type="submit" name="action" value="add" formnovalidate>`.
- **Which values are validated**: the values the browser would submit.
  - Disabled inputs (also inside a disabled `fieldset`) are not submitted. If every input of a name is disabled, the field is treated like one that is not on the page: its rules, `REQUIRED` included, are skipped, and conditions and cross-field rules see no value. The server cannot know that the input was disabled and still validates the field, so give the rule a matching `when(...)` condition.
  - Several inputs with the same name (hidden `ids`, repeated text inputs) and `<input type="file" multiple>` (file names) are lists, as in the server's `List` field.
  - A file input is judged by its file name, and so is a `MultipartFile` field on the server, so `REQUIRED` and an extension `REGEX` give the same answer on both sides. Nothing chosen is empty, and the server also treats a file without content (0 bytes) as empty. Check size and content with a lambda: `.rule((MultipartFile f) -> f.getSize() <= 5_000_000)`.
  - Text in a date or number input that the browser cannot read as a value (`2026-02-30`, `1e`) is an error. Otherwise the browser would send an empty value and what the user typed would silently disappear.
  - Inputs outside the form linked with `form="formId"` are included.
  - An unchecked checkbox is not submitted, so it is empty. With the marker that Spring's `th:field` and `<form:checkbox>` add (`_field`), it counts as `false`, like a `boolean` field on the server. In a form without the marker write `when("agree", S2Operator.NE, true)`, which an empty value also satisfies, instead of `when("agree", false)`.
  - Of the submit buttons, only the clicked one has a value, so a condition can refer to it (`when("action", "publish")`). When you call `validate` yourself, pass the button as the fourth argument: `S2Validator.validate(form, rules, data, event.submitter)`. Live validation runs without a clicked button.
  - Pass values that are not in the form (such as a file list collected by a script) as the third argument: `S2Validator.validate(form, undefined, { files })`. They take precedence over a form field of the same name. When you call it in the form's `submit` handler, the automatic validation that follows uses them too. Live validation also uses this object until the next `validate` or a form `reset`, except that a field the user has edited since is read from the form. Before the first `validate`, live validation knows only the values in the form.
- **Hidden Input & Custom Widget Error Proxy (`{fieldName}_error`)**:
  Hidden inputs (`<input type="hidden">`) or custom UI elements cannot display native browser tooltips. Adding a proxy element whose `name` attribute is `{fieldName}_error` (e.g., `<span name="termsAgreed_error" class="error"></span>`; an `id` is not looked up) enables `s2.validator.js` to automatically inject the error message text into it:
  ```html
  <input type="hidden" name="termsAgreed" value="" />
  <!-- Error message will be automatically populated here upon validation failure -->
  <span name="termsAgreed_error" class="error-msg"></span>
  ```
- **Manual AJAX / Fetch Validation**:
  ```javascript
  import { S2Validator } from '/s2-util/js/s2.validator.js';
  const errors = S2Validator.validate('#signupForm');
  if (Object.keys(errors).length > 0) {
      // Abort submission and handle errors
      return;
  }
  ```
  Code that sends the form from its own `submit` event (jQuery `$(form).on('submit', …)`, htmx `hx-post`) runs before the automatic validation, so it sends invalid input too. Validate as above at the top of that handler; for htmx, stop the request in the event fired just before it:
  ```javascript
  document.body.addEventListener('htmx:beforeRequest', (e) => {
      const { elt, requestConfig } = e.detail;
      const button = requestConfig.triggeringEvent?.submitter ?? elt;
      const form = elt.matches('form, button') && elt.closest('form[data-s2-rules]'); // hx-post on the form or on a button in it
      if (form && !button.formNoValidate && Object.keys(S2Validator.validate(form)).length > 0) e.preventDefault();
  });
  ```
  Give a button in the form that does something other than saving (loading a list, for example) `formnovalidate`.
- **Auto-Fallback for Hidden Fields**:
  If neither a `{fieldName}_error` proxy nor any element of the field can show a tooltip (`type="hidden"`, `readonly`, `visibility:hidden`, or inside a `display:none` container such as a closed tab or accordion, a closed `<details>`, `hidden="until-found"` or `inert`), S2Validator creates one temporary 1px transparent anchor so the browser can display a native tooltip instead of failing silently. The anchor is placed right after the hidden field, or after the outermost non-rendered container so that it is itself rendered. Radio/checkbox groups get one anchor per field. The anchor carries the message as `aria-label`, has no `name` (never submitted), and is removed on the next validation or user interaction. This applies to wildcard row fields (`items[].x`) as well.

- **Custom Error Rendering (`setRenderer`)**:
  Instead of the browser's native bubbles, errors can be drawn the application's way (inline messages, toasts, a tab badge). While a renderer is set, native bubbles, `{fieldName}_error` proxies, and hidden-field anchors are not used, so messages for hidden fields appear wherever the renderer puts them. Renderer exceptions are logged and do not change the result: a form with errors is still not submitted. The renderer is global; `setRenderer(null)` restores the native UI.

  If the first invalid field has no message element, or none that is visible, the built-in `classRenderer()` shows its message in a native bubble; if the field cannot take the focus (a hidden input), its message element is scrolled into view (neither with `focus: false`). An error the server rendered in the same place (the class, the text in the message element and `aria-invalid`) goes away as soon as the user edits the field.
  ```html
  <input name="email" class="form-control" />
  <div class="invalid-feedback" data-s2-error-for="email"></div>

  <script type="module">
    import { S2Validator } from '/s2-util/js/s2.validator.js';

    // Built-in: adds `is-invalid` and aria-invalid="true" to invalid fields, writes the first message into [data-s2-error-for], focuses the first error
    S2Validator.setRenderer(S2Validator.classRenderer()); // options: { invalidClass, messageAttribute, focus }; invalidClass may be several classes: 'border-red ring'

    // Or a custom renderer (all methods optional)
    S2Validator.setRenderer({
      clear(form) { /* before each validation */ },
      show(form, errors) { showToast(Object.values(errors)[0][0]); }, // errors: { fieldName: [messages] }
      clearField(form, fieldName) { /* the user edited this field (also called before the first validation) */ },
      showField(form, fieldName, messages) { /* live validation: show one field (do not move focus) */ }
    });
  </script>
  ```

- **Live validation (`data-s2-live`, `setLiveMode`)**:
  By default forms are validated on submit only. Add `data-s2-live="blur"` (validate when a field loses focus; a field with an error clears as soon as it is fixed) or `"input"` (on every input) to a form, or set the global default with `S2Validator.setLiveMode('blur')`. Live validation never moves focus or pops up bubbles: with a renderer it updates just that field through `showField`/`clearField`; with the native UI it only sets the field's validity (for `:invalid`/`:user-invalid` CSS) and the bubble appears on submit. Combine it with `classRenderer()` to show messages next to the fields right away. A check caused by pressing the mouse elsewhere runs after the button is released, so a message that appears does not push a button away from the click. Submit still validates every field.
  ```html
  <form th:data-s2-rules="${rules}" data-s2-live="blur"> ... </form>
  ```

- **Form-free validation (`S2Validator.check(rules, data)`)**:
  Validates plain data without a `<form>`, for apps that render from state (React, Vue) or before sending JSON. It uses the same judgment engine as form validation and accepts nested data (`{ items: [{ qty: 0 }] }`) and flat keys (`{ 'items[0].qty': 0 }`). A field missing from the data is judged as empty, like on the server, and nothing under a missing object or row is validated. Only plain objects and arrays are expanded, so convert class instances first (`{ ...instance }`, at each level). Nothing is displayed.
  ```js
  const errors = S2Validator.check(rulesJson, { name: '', items: [{ qty: 0 }] });
  // { name: ['...is required.'], 'items[0].qty': ['...'] }
  ```

---

## 7. S2Jpql: Secure Dynamic Query Builder

Build clean, dynamic JPA queries using Java Text Blocks (`"""`), with strict separation between SQL clauses and parameter values.

### 7-1. Template-Based Dynamic JPQL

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

- A `bindClause` key that is not in the template throws `IllegalArgumentException`, so the query never runs without that condition.
- When the sort comes from a request, **pass the allowed names with their JPQL paths** as above (other names are ignored). `bindOrderBy("sort", sort)` checks the form only, so a user could sort by any field, such as a password hash, and infer its values.

### 7-2. Pagination Support

```java
// End the sort with a unique key. If rows with the same sort value change order, a row appears on two pages or on none.
// Direct pagination (offset, limit)
S2Jpql.from(em).type(Product.class).query(jpql)
    .bindOrderBy("sort", "p.name, p.id")
    .limit(0, 20) // First page: rows 0..19
    .build().getResultList();

// Conditional pagination: applies only when condition is true
S2Jpql.from(em).type(Product.class).query(jpql)
    .bindOrderBy("sort", "p.name, p.id")
    .limit(pageable != null, pageNumber * pageSize, pageSize)
    .build().getResultList();
```

### 7-3. Security Architecture: SQL Injection Prevention

> [!WARNING]
> **Strict Architectural Separation:**
>
> - `bindClause()` is **EXCLUSIVELY** for conditionally including static SQL clause fragments.
> - `bindParameter()` is **EXCLUSIVELY** for binding dynamic parameter values safely.
>
> 1. **Clauses MUST be hardcoded**: Never concatenate user input into clause strings.
> 2. **Values go through bindParameter()**: Never inject dynamic variables via `String.format` or `+`.

```java
// ✅ SAFE: Clause is hardcoded string, value is bound via bindParameter
.bindClause("cond_name", userInput, "AND p.name LIKE :name")
    .bindParameter("name", userInput, LikeMode.ANYWHERE)

// ❌ DANGEROUS: Concatenating input into clause creates SQL Injection!
.bindClause("cond", userInput, "AND p.name LIKE '%" + userInput + "%'")
```

---

## 8. S2Copier: Object Mapping

Copies between DTOs, entities, maps and records in one line. How to reach a property is looked up once per class and kept as a `MethodHandle`.
One DTO with 10 fields takes about 1µs, slower than Spring's `BeanUtils.copyProperties` (about 0.2µs; measured on Java 17 and 21). In a loop that moves hundreds of
thousands of objects, call the setters yourself. Details: [GUIDE_COPIER.md](./GUIDE_COPIER.md).

### 8-1. MethodHandle-Powered Mapping

```java
// Copy the properties with the same name
UserDTO dto = S2Copier.from(userEntity).to(UserDTO.class);
```

### 8-2. Selective Updates & JPA Dirty Checking

```java
// Partial update for PATCH requests
S2Copier.from(requestDto)
    .exclude("id", "createdAt")      // Exclude sensitive fields
    .map("nickName", "displayName")  // Map differing property names
    .ignoreNulls()                   // Skip nulls: triggers JPA Dirty Checking cleanly
    .to(existingEntity);
```

---

## 9. S2Core Toolkit: Essential Utilities

### 9-1. Dynamic Property Access (`S2Util`)

Access and mutate fields across Maps, Records, Arrays, Lists, and DTOs:

```java
// Read values via dot/bracket notation
String city = S2Util.getValue(user, "address.city");
String role = S2Util.getValue(user, "roles[0].name");
String host = S2Util.getValue(user, "settings[mail.host]"); // for a Map, the key in brackets

// Mutate properties dynamically
S2Util.setValue(user, "address.city", "Seoul");
```

`getValue` without a default returns the stored value as is (empty strings and collections included — check emptiness with `S2Util.isEmpty`). With a default, it returns the default for empty, missing or unconvertible values (`getValue(params, "sort", "name")`).
Paths cannot reach `class` (`getClass()`) or class loaders; they are treated as missing. However, `getValue` calls a method of that name when there is neither a getter nor a field (`getValue(file, "delete")` deletes the file), and `setValue` and `setValueAll` write fields without a setter, so **pass only allowed names** when keys come from a request.
A missing property or a `null` along the path yields `null` (or the default value), but **if the getter itself throws**, `S2PropertyAccessException` (with `getPropertyPath()` and the cause) is thrown, so validation and copying never mistake a getter failure for an empty value.

### 9-2. Intelligent Dual-Mode Caching (`S2Cache`)

- **Default (Zero-Dependency)**: `S2OptimisticCache` provides lock-free reads and optimistic atomic writes.
- **Enterprise Mode (Caffeine)**: Seamlessly enables **Caffeine W-TinyLFU** when present on the classpath.
- **Verification**: Check active cache engine via `S2Cache.isCaffeineEnabled()`.
- **Your own caches**: `S2Cache.resolve(name, key, KeyType.class, ValueType.class, maxSize, expiryMs, loader)` with a fixed
  constant `name`. **An empty result (`Optional.empty()`, an empty list) is remembered too**, so give an expiry to a value that
  may appear later, or call `invalidate` when it is created. `S2Cache.invalidate(name)` drops that cache and `S2Cache.invalidate(name, key)` a single key at once
  (when the source was edited). Also call `invalidate(name)` when the
  application context stops (`@PreDestroy`): after a hot restart (Spring Boot DevTools, redeploy) a cache whose value
  type is a JDK class such as `List` would otherwise hand objects of the old class loader to the new code.
- **Expiry**: `expiryMs` counts from when the value was stored. Reading does not extend it, so a change of the source shows
  up after that time at the latest (with Caffeine, 0 to 2 seconds are added per cache). `0` means no expiry.
- **Concurrent misses**: when several threads miss the same key, one runs the loader and the others share its result. A
  waiting thread loads by itself if that loader throws. If it takes longer than `s2.cache.dynamic.max_wait_ms` (system
  property, 2000 by default), a warning is logged once, one thread loads again and the others wait once more for
  whichever finishes first. Raise the value when a lookup is normally that slow.
- **Circular loaders**: loaders that keep asking for each other's keys (A → B → A) fail with `IllegalStateException`
  (inside a parallel stream it may be a `StackOverflowError`).
- **Size**: the limit is a number of entries, not bytes. Give caches of large objects a small maximum.

### 9-3. Version-Adaptive Threading (`S2ThreadUtil`)

- **Java 21+**: Automatically provisions **Virtual Threads** for maximum I/O concurrency without OS thread overhead.
- **Java 17**: Automatically provisions optimized platform thread pools.
- **Unified API**: `S2ThreadUtil.getCommonExecutor()` or `S2ThreadUtil.newExecutor(maxThreads)`.

| API | Java 21+ (virtual threads) | Java 17 (platform) |
|---|---|---|
| `getCommonExecutor()` | Unbounded concurrency (cap with `s2.thread.virtual.max_concurrency`) | cores to cores×2 threads, queue of 1,000; when full, the submitting thread runs the task |
| `newExecutor(n)` | n tasks at once (&le; 0: unbounded) | Fixed pool of n (&le; 0: default size) |
| `newExecutor(n, maxPending)` | n tasks at once, at most maxPending waiting | Same |

On Java 21+, even `newExecutor(1)` does not promise to run tasks in the order they were submitted. Use `Executors.newSingleThreadExecutor()` when the order matters.

**Overload protection**

- `newExecutor(n)` does not bound waiting tasks. If tasks are submitted faster than they finish for a long time, waiting tasks pile up until memory runs out (virtual and platform alike).
  Where request volume is not under your control, use `newExecutor(n, maxPending)`: once n running + maxPending waiting tasks are in flight, **the submitting thread waits** (backpressure).
  A task that submits subtasks to the same executor and waits for them can deadlock when it is full, so submit subtasks to a different executor.
- For work bound by a limited resource (database pool, external API), use `newExecutor(n[, maxPending])` instead of `getCommonExecutor()` to match its concurrency.
- The common executor is shared by the whole application. Do not close it yourself (try-with-resources included).
- A task running in the common executor **must not wait for another task submitted to it** (`join()`, `get()`). On Java 17 it has only as many threads as cores until its queue fills, so once every thread is waiting, nothing ever runs again. Java 21+ behaves the same when a concurrency cap is set.
  Submit the subtasks you wait for to a separate executor from `newExecutor(n)`. Passing the common executor to an `HttpClient` (`executor(...)`) and calling `send()` from a common-executor task is the same case: the responses are handled in that executor.
- The Java 17 common executor runs tasks on the submitting thread when its queue is full. Memory stays safe but the submitter slows down, and tasks submitted after shutdown are rejected with a `RejectedExecutionException`.

**Redeploying without restarting the JVM (a WAR on Tomcat, etc.)**

- Call `S2ThreadUtil.shutdownCommonExecutor()` as the application stops (`@PreDestroy`, `contextDestroyed`). Otherwise the JVM shutdown hook keeps the old application in memory. Deployments that restart the process (a Spring Boot jar) do not need it, and the Spring Boot auto-configuration of s2-validator calls it when the last context closes.

**Virtual thread pinning (Java 21-23)**

- On Java 21-23, blocking (I/O etc.) inside a `synchronized` block pins the virtual thread to its carrier; once all carriers are pinned, other virtual threads stall too.
  Java 24+ (JEP 491) fixes this, so **Java 24 or later is recommended** for virtual threads. On 21-23, prefer `ReentrantLock` over `synchronized` and keep JDBC drivers and similar libraries up to date.

**System properties**

| Property | Default | Description |
|---|---|---|
| `s2.thread.virtual.enabled` | `true` | `false` runs on platform threads instead of virtual threads (to avoid pinning issues in production) |
| `s2.thread.virtual.max_concurrency` | `0` (unbounded) | Concurrency cap of the virtual-thread common executor |
| `s2.thread.core_pool_size` / `max_pool_size` / `queue_capacity` | cores / ×2 / 1000 | Platform common executor settings (the core size is lowered to the maximum when it is larger) |

### 9-4. Optimized String Utilities (`S2StringUtil`)

- **Pattern Caching**: `S2StringUtil.replaceAll()` caches compiled regex patterns to eliminate repeated `Pattern.compile()` overhead.
- **Sanitization**: `S2StringUtil.sanitizeInput()` strips control characters, line breaks and tabs included. It does not remove HTML or scripts, so it is no protection against XSS.
- **Korean Particles**: `S2StringUtil.appendJosa()` programmatically appends proper Korean grammar particles. A word that ends in English gets the dual form (`API은(는)`).
  - **Picking one after English too**: the library can guess how the word is read from its spelling (`API는`, `URL은`, `Google로`, `100%는`). It is a guess, wrong for about 3 in 100 loanwords, so it is off by default. Other scripts such as Chinese characters or Japanese, and symbols other than `%`, keep the dual form even when it is on.
    - Whole application: call `S2StringUtil.setGuessEnglishJosa(true)` once at startup, or set `s2.validator.guess-english-josa: true` with Spring Boot. It also applies after labels in validation messages, browser validation included.
    - One call: `S2StringUtil.appendJosa("API", "은", true)`, `S2StringUtil.formatMessage(true, "{0|로} 로그인", "Google")`. The value passed takes precedence, so `false` keeps the dual form there in an application that turned it on.

### 9-5. Lightweight JSON (`S2JsonUtil`)

Writes and reads JSON and maps it to and from plain Java types without external dependencies. It is deliberately small; use Jackson for annotations, polymorphism or custom serializers.

```java
String json = S2JsonUtil.toJson(order);                          // records, POJOs, maps, lists, java.time ...
Order parsed = S2JsonUtil.fromJson(json, Order.class);           // canonical constructor for records, no-arg for POJOs
List<Item> items = S2JsonUtil.fromJsonList(arrayJson, Item.class);
Map<String, Object> tree = S2JsonUtil.parseObject(json);         // Map / List / String / Long / Double / Boolean
Object relaxed = S2JsonUtil.parse(text, Feature.ALLOW_JAVA_COMMENTS, Feature.ALLOW_TRAILING_COMMA);
```

- **Strict standard JSON by default.** Comments, single quotes, trailing commas and so on are enabled through `Feature`.
- **For hand-written configuration** use `Feature.JSON5`, which accepts the published [JSON5](https://spec.json5.org/) standard (single quotes, unquoted keys, comments, trailing commas, hexadecimal, `.5`/`5.`/`+1`, `Infinity`/`NaN`, line continuations). Writing (`toJson`) always produces standard JSON (double quotes).

  ```java
  Map<String, Object> config = S2JsonUtil.parseObject("{ name: 'Hong', // name\n retry: 0x3, }", Feature.JSON5);
  ```
- **JSON that is broken or cannot be mapped throws `S2JsonException`** (passing `null` instead of text is an error of the calling code: `IllegalArgumentException`). You never get `null` or broken JSON; parse errors carry the character position and mapping errors the path (`$.items[1].qty`).
- Trailing content, nesting deeper than 512, numbers longer than 1,000 characters, circular references, NaN/Infinity (without `ALLOW_NON_NUMERIC_NUMBERS`), lossy number conversions (3.7 → `int`) and unsupported JDK types are rejected. So is an object that inherits state from a JDK class, such as your own exception, because that state (its message, for example) cannot be written; pass a DTO or a `Map`.
- The supported types (strings, numbers, booleans, enums, `java.time`, `Date`, `UUID`, `URI`, `Locale`, `Optional`, arrays, collections, maps, records, POJOs/DTOs/VOs) are listed in the class Javadoc. Unknown JSON properties are ignored when mapping.
- **Generics:** a type variable such as `T data` is resolved from a superclass that binds it (`class UserPage extends Page<User>`) or from a `Page<User>` field or record component. A value for an unbound type variable (`fromJson(json, Page.class)`) fails with `S2JsonException`; a `Page<?>` field keeps the parsed values (maps and so on).
- **Creating DTOs/VOs:** with the no-arg constructor when there is one (private is fine), otherwise as an immutable value object through its constructor, matching parameter names to JSON keys (needs `-parameters`, the default in Spring Boot and s2-build-support). With several constructors, the one whose parameters are exactly the fields is used. A `final` collection or `Map` field (`private final List<Item> items = new ArrayList<>()`) keeps the one the object created, emptied and filled.
- **Proxies:** Hibernate lazy proxies and Spring AOP proxies are written from their real object. A lazy entity is initialized at that point, so call it inside the session (transaction); a closed session fails. Any other proxy (such as a JDK proxy made from an interface) fails because its real object is unknown; convert it to a DTO first. Hibernate bytecode enhancement fields (`$$_hibernate_*`) are skipped.

---

[//]: # 'S2_DEPS_INFO_START'

---

**Libraries for optional features** — each one is needed only when you use a feature that depends on it; everything else works without it. If your application already has the library (including through a Spring Boot starter or the servlet container), keep that version instead of adding it again. The versions below are the ones this library was built with; changing your application's Spring to match them can keep the application from starting.

| Library | Built with |
|---|---|
| `com.github.ben-manes.caffeine:caffeine` | 3.3.1 |
| `org.springframework:spring-context` | 6.2.19 |
| `org.springframework.boot:spring-boot-autoconfigure` | 3.5.16 |
| `jakarta.validation:jakarta.validation-api` | 3.1.1 |
| `jakarta.persistence:jakarta.persistence-api` | 3.2.0 |

[//]: # 'S2_DEPS_INFO_END'

s2-util Version: 2.4.0 (2027-01-01)
