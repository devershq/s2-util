# s2-validator-plugin — Gradle Build Plugin (s2-util)

🌐 **English** | [한국어](./README.ko.md)

[![Maven Central](https://img.shields.io/maven-central/v/io.github.devers2/s2-validator-plugin?color=brightgreen&label=Maven%20Central)](https://central.sonatype.com/artifact/io.github.devers2/s2-validator-plugin)
[![Java 17+](https://img.shields.io/badge/Java-17%2B-blue?logo=openjdk)](https://openjdk.org/)
[![License](https://img.shields.io/badge/License-Apache%202.0-orange.svg)](../LICENSE)

> 📦 Part of the **[s2-util suite](../README.md)**.

---

## 📖 Overview

The **s2-validator-plugin** is a Gradle build plugin that performs static source code analysis to validate field names used in `s2-validator` configurations. While `s2-validator` leverages dot notation and array indexing for powerful nested object validation, it cannot verify at compile-time whether specified field names actually exist in target DTO classes. This plugin fills that gap by detecting typos, non-existent fields, and incorrect field references **before runtime**, preventing misconfiguration errors and enabling early error detection during the build process. Furthermore, the plugin validates **chaining completeness** — ensuring every `S2Validator.of()`, `builder()`, or `check()` chain is properly terminated with the required terminal method (`.validate()` or `.build()`). Incomplete chains are dead code: the validation logic is defined but **never executed**.

---

## ✨ Key Features

1. **Static Source Code Analysis with JavaParser**
   - AST (Abstract Syntax Tree) parsing for accurate code analysis
   - Detects all `.field("fieldName")` calls in S2Validator configurations
   - Zero runtime overhead: Analysis happens only at build-time

2. **Compile-Time Field Validation**
   - Verifies that specified field names actually exist in target DTO classes
   - Identifies typos in field names before they cause runtime errors
   - Supports inheritance: Validates fields from parent classes and `default` getters of interfaces as well
   - Only a warning when the sources cannot show every field: a superclass without source, or a path through an interface or
     abstract class whose implementation may have the field
   - Properties with only a getter (`getFullName()`, `isAdult()`, `code()`) count as fields, as at runtime
   - Reads the newest Java syntax its bundled JavaParser supports (Java 26 in 2.4.0). A file that uses S2Validator but cannot
     be parsed (e.g. an `enum` declared inside a method) is not checked, and every build warns until it can be
   - Paths: `address.city`, `items[0].name` and `products[].price` are checked part by part, following the declared
     types into nested objects and the elements of arrays, collections (`List`, `Set`, ...) and map values (stops where
     the sources cannot tell the type: `Map`, type variables, JDK types). A name with a missing dot or an unclosed bracket
     (`items[0]name`, `items[0.name`), or with something other than a number on a list (`items[x].name`), is an error too
   - Nested DTOs: a `record` or static class declared inside another class (`Join.Form`) is checked too
   - A name with more than one `[]` (`orders[].items[].qty`) is an error, as it is rejected at runtime; validate the inner
     list with `EACH`
   - Names given by constants are checked too: `field(UserFields.NAME)`, `field(ADDRESS + ".city")`. Names only known at
     runtime (parameters, method results, `"a" + i`) and constants of classes without source are skipped

3. **Multi-Project Support**
   - Checks the sources of the module it is applied to, so **apply it to every module** that uses a validator
     ([Multi-module builds](#multi-module-builds)). Applied to the root only, it does not check the subprojects
   - Finds DTO classes in every module of the build

4. **Zero Configuration Required**
   - Automatically applies validation during standard Gradle build tasks
   - Executes before `compileJava` task: Prevents compilation of invalid code
   - Integrates with `check` task for CI/CD pipelines
   - Tasks that run the application, such as `bootRun` and `run`, compile first, so the check runs before them too
   - How to turn it off, and what to do when a task generates sources: [Task configuration](#task-configuration)

5. **Incremental Build & Build Cache**
   - Scans each project's `src/main/java` (extra source folders added to sourceSets and generated code are not checked)
   - The `src/main/java` trees of all projects are task inputs: skipped as `UP-TO-DATE` when no source changed
   - `@CacheableTask`: restores the previous result as `FROM-CACHE` with `--build-cache`
   - Within one run, analyzed DTO field information is cached in memory
   - `bind(...)` usage warnings are also kept in `build/s2-validator/checkS2Validators.txt` (not logged again when `UP-TO-DATE`)

6. **Target DTO Inference**
   - Explicit type argument: `S2Validator.<UserDTO>builder()`, `S2Validator.<UserDTO>of(dto)`
   - Inference: `S2Validator.of(dto)` finds the DTO from the argument's declared type (method/lambda parameter, local
     variable, field, `var x = new UserDTO()`, `new UserDTO()`, cast)
   - `builder()` needs the type argument because Java does not infer it from the assignment target
   - Skips `?`, `Object`, JDK types (`Map`, ...) and unknown types (a class without source is reported once)

7. **Detailed Error Reporting**
   - Clear error messages with color-coded output
   - Shows file paths, line numbers, and problematic field names
   - Identifies which target DTO class lacks the specified field
   - Example: `'address' 필드가 UserDTO에 없습니다` (Field 'address' not found in UserDTO)
   - In a path, the missing part and its class: `'address.ctiy'의 'ctiy' 필드가 Address에 없습니다` ('ctiy' of 'address.ctiy' not found in Address)
   - In a chain written over several lines, the line of the failing `.field(...)` is shown

8. **Build Failure on Errors**
   - Strict validation mode: Build fails immediately if errors detected
   - Prevents invalid code from progressing through the build pipeline
   - Ensures only properly configured validators reach production

9. **Chaining Completeness Check (Dead Code Detection)**
   - Detects incomplete validator chains where terminal methods are missing
   - `S2Validator.of()` chains **must** end with `.validate()` — missing it creates silent dead code where validation is **never executed**
   - `S2Validator.builder()` chains **must** end with `.build()` — missing it creates silent dead code where the validator is **never created**
   - `S2Validator.check()` chains **must** end with `.validate()` — missing it creates silent dead code where the check is **never performed**
   - A chain that calls its terminal method and goes on (`.build().validate(dto)`), is returned from a lambda or a `switch`
     expression, or is stored in a field is not reported
   - Reports offending file, line number, starter method, and expected terminal method
   - Build fails immediately: Prevents dead code from reaching production
   - Statically imported `of(...)`, `builder()` and `check(...)` are checked too; a class of the project with the same name
     (`common.S2Validator`) is not

10. **Rule Criterion and Condition Value Check**
   - Checks that criteria written as literals fit the rule, catching them at compile time without per-rule methods
   - Fails the build: `.rule(MAX_LENGTH, "abc")`/`10.5`, `.rule(MIN_VALUE, "19살")`, a missing criterion
     (`.rule(MAX_LENGTH)`), an invalid `REGEX`, a date instead of a field name for `DATE_AFTER`/`DATE_BEFORE`, a string or a
     sub-validator that does not end with `build()` for `NESTED`/`EACH`, `when(field, GT, "abc")`, a non-list for `IN`,
     `when(field, List.of(...))` (use `IN`), a value for `EMPTY`, a value for a rule that takes none (`.rule(EMAIL, "...")`;
     `null` for a message key is fine), and a `JUMIN`/`BIZRNO` value other than true/false — the runtime rejects all of them
   - Warning: the comparison field of `EQUALS_FIELD`/`DATE_AFTER`/`DATE_BEFORE` (paths such as `period.from` included) is
     not in the DTO (a NESTED/EACH sub-validator may refer to an outer field, so this is only a warning)
   - Warning: a `when`/`and` condition field is missing from a DTO that another DTO holds (it can be a sub-validator target)
     — on a top-level DTO a condition-field typo still fails the build. Held DTOs are field types, elements of lists, maps
     and `Optional`, type arguments such as `Item` in `BulkRequest<Item>`, and classes whose supertype is a field type
   - Warning: a regular expression character property unknown to the JDK that runs the check (`\p{IsEmoji}` needs JDK 21)
     — the JDK that runs the application may know it
   - The condition and comparison fields of a row rule (`items[].end`) are looked up in the row and in the DTO, as at runtime
   - Warning: a field has `.rule(...)`, then `.when(...)`, then another `.rule(...)` — the condition applies to every rule
     of the field, so the earlier rule runs only when the condition holds too. Put a rule that must always run in a
     separate `.field(...)` of the same name
   - Values passed as variables, constants or method calls are skipped (the name of a comparison field may be a constant) and checked by the runtime when the validator is built

---

## 🔧 Installation

### settings.gradle

```groovy
pluginManagement {
    repositories {
        mavenCentral()
        gradlePluginPortal()   // listing repositories drops the default (Gradle Plugin Portal), so list it too
    }
}
```

### build.gradle

```groovy
plugins {
    id 'io.github.devers2.validator' version '2.4.0'
}
```

### Multi-module builds

Apply the plugin to every module that uses a validator. To do that from the root:

```groovy
// root build.gradle
plugins {
    id 'io.github.devers2.validator' version '2.4.0' apply false
}

subprojects {
    plugins.withId('java') {
        apply plugin: 'io.github.devers2.validator'
    }
}
```

### Task configuration

```groovy
tasks.named('checkS2Validators') {
    // Turn the check off
    enabled = false

    // Or: a task generates sources into src/main/java, so check after it
    dependsOn 'generateSources'
}
```

The check reads `src/main/java` in every module of the build. When a task generates sources there and `dependsOn` is missing, Gradle stops the build with an implicit dependency error ("uses this output of task … without declaring an explicit or implicit dependency"), even if the task is in another module. Generating into `build/` needs none of this.

---

## ⚙️ Requirements

- This project is built with **JDK 21**, but it can be used reliably in all environments running **Java 17 or higher**.
- **Gradle 8.0 or higher** is recommended.

---

## 🔄 Compatibility

This plugin is built **against s2-validator 2.4.0** (rule list and criterion checks). With s2-validator 2.0.0 or later every check works; with 1.1.0 or later the field name check works. Rules added to s2-validator after this plugin are not reported as errors — they are just not checked.

The plugin does not depend on the s2-validator library (it reads your source code), so the two versions do not have to be upgraded together.

---

## 📜 License & Copyright

This library is provided under the **Apache License 2.0**. You are free to use, modify, and distribute this software, provided that you comply with the obligations of the license (such as copyright notice and source code disclosure requirements). For detailed terms and conditions, please refer to the **[LICENSE](./LICENSE)** file.

- **Copyright 2020 - 2027 devers2 (이승수, Daejeon, Korea)**
- Contact: [eseungsu.dev@gmail.com](mailto:eseungsu.dev@gmail.com)

**Third-party Notice:** This project uses external libraries. For detailed third-party license notices, please refer to the **[licenses/NOTICE](./licenses/NOTICE)** file.

---

s2-validator-plugin Version: 2.4.0
