# Changelog

**English** | [한국어](./CHANGELOG.ko.md)

All notable changes to `s2-util` (`s2-core`, `s2-validator`, `s2-jpa`) and `s2-validator-plugin` are recorded here.

## [2.4.0] - Unreleased

### Added

- `S2StringUtil.appendJosa(word, josa, true)` and `formatMessage(true, template, …)`: also pick the particle after a word that ends in English, guessing how it is read (`API는`, `URL은`, `Google로`, `Facebook으로`). It also picks one after `%` (`100%는`). The guess is made from the spelling and is wrong for about 3 in 100 loanwords (manual 9-4).
- `S2StringUtil.setGuessEnglishJosa(true)`, or `s2.validator.guess-english-josa: true` with Spring Boot: turns that choice on for the whole application, labels in validation messages included. It is off by default, so the dual form (`API은(는)`) stays, and a `true` or `false` passed to a call takes precedence.

### Changed

- **`S2DateUtil` reports a blank date or pattern with the same exceptions as an invalid one.** `parseToLocalDate`, `parseToLocalDateTime`, `parseToOffsetDateTime` and `compareDates` throw `DateTimeParseException` for a blank date, and `IllegalArgumentException` for a blank pattern or a `null` reference date of `compareDates`. Previously all of these were `S2RuntimeException`, so code that catches `DateTimeParseException` as documented missed only blank values. With `isThrowException` set to `false` the result is still `null`.
- `S2Copier.to(Class)` throws `S2RuntimeException`, a subtype of the previous `RuntimeException`, when it cannot create the target object or record. Code that catches `RuntimeException` keeps working.
- **`S2Jpql.bindClause` throws `IllegalArgumentException` when its key is not in the template**, even if the condition is false. Previously a mistyped key ran the query without that condition and returned rows that should have been filtered out. `bindOrderBy` is unchanged, so it can still be shared with a count query that has no place for sorting.
- **An uploaded file (`MultipartFile`) is judged by its file name, as in the browser.** A file that was not chosen or has no content (0 bytes) is an empty value. Previously the server's `REQUIRED` passed even when no file was chosen, and a `REGEX` for the extension rejected valid files. `s2.validator.js` also drops `C:\fakepath\` from the value of a single-file input.
- **`s2.validator.js`: text in a date or number input that the browser cannot read as a value (`2026-02-30`, `1e`) is now an error.** Previously it was submitted as an empty value, so in an optional field the user's input was lost silently.
- **`S2Copier` and `S2Util.cast` no longer turn arrays, collections, maps and objects without a `toString()` of their own into text.** This counts as a failed conversion and leaves the target field as it is (`cast` returns the default value). Previously the field received text such as `[I@1b2c3d` or `[a, b]`. An `Optional` is copied as the value inside, or `null` when empty. Previously a text field received `Optional[kim]`.
- A field used in a condition (`when`, `and`) or as a comparison target (`EQUALS_FIELD`, `DATE_AFTER`, `DATE_BEFORE`) that the validated object does not have is reported once in a WARN log. Previously a mistyped name was read as an empty value, and nothing showed that the conditional rules never ran.
- **A field name with a missing dot or an unclosed bracket (`items[0]name`, `items[0.name`), or with something other than a number on a list (`items[x].name`), is now reported**: in a WARN log at runtime, and as an error that stops the build by s2-validator-plugin. Such a field always read as empty, so all its non-required rules passed.
- s2-validator-plugin: warns about `.rule(…).when(…).rule(…)` on one field. The condition applies to every rule of the field, so the earlier rule runs only when the condition holds too (manual 3-2). Comparison fields given as a path (`period.from`) or used in row rules (`items[].end`) are checked as well.
- **`S2DateUtil.isValidDate(value, pattern)` returns `false` for an invalid value instead of throwing.** Previously it threw, so it could not be used in an `if` as its name suggests. Code that relied on the exception and ignored the result now continues silently; pass `true` as the third argument there. An invalid pattern still throws `IllegalArgumentException`.
- `S2DateUtil.parseToZonedDateTime` throws `DateTimeException` for an unknown zone name (`"Asia/Soul"`). Previously it returned `null`, which looked the same as an invalid date-time. A date-time that cannot be parsed still gives `null`.
- **`MPHONE_NO` and `TEL_NO` also accept digits only (`01012345678`, `0212345678`).** A value that passed may have no hyphens, so store the numbers in one form. To require hyphens use `REGEX` (manual 3-1). `TEL_NO` also accepts nationwide numbers (`1588-1234`) and numbers such as `0507-1234-5678`, and rejects area codes that do not exist (`099-999-9999`). For both rules, digits starting with 010 must be 11 long.
- **A rule given a criterion it does not use throws `IllegalArgumentException` when the validator is built.** That is a value for a rule that takes none (`rule(EMAIL, "err.email")` — the message key is the third argument) or a value other than `true`/`false` for `JUMIN` and `BIZRNO`. It used to be dropped silently. A message set on a `NESTED` or `EACH` rule is not used and is now logged as a WARN.
- **`s2.validator.js`: an error the application set with `setCustomValidity` stops the submission.** It used to be cleared and the form submitted. It goes away when the user edits that input; clear one that is settled in another way with `setCustomValidity('')`.
- **`s2.validator.js`: a number with a comma every three digits (`1,000,000`) is read as a number** (`MIN_VALUE`, `MAX_VALUE` and numeric `when` comparisons). The browser used to stop amounts that the server accepts in a `@NumberFormat` field. `when` reads them on the server too. `MIN_VALUE` and `MAX_VALUE` on the server still reject the string `"1,000"`, so add `NUMBER` to stop it in the browser too.
- `DATE` also accepts what `<input type="datetime-local">` sends (`2026-01-02T10:30`), and `JUMIN` rejects a birth date that has not come yet (by the date in Korea). `INTERNATIONAL_TEL_NO` accepts spaces and hyphens between the digits (`+82 10-1234-5678`); it used to reject the example in its own message. The message of `PASSWORD_ANSWR` states the length (10 to 80).
- **`S2Copier.from(…)` throws `IllegalArgumentException` for a list, an array, a string or an empty `Optional`.** It used to return an object with every field empty. Copy a list element by element. For an `Optional` with a value, the value is copied.
- **`S2Copier` copies the stored field values as they are when it creates a new object of the same class.** It used to go through getters and setters, so a getter that hides part of a value (`010-****-5678`) put the hidden form into the copy. `final` collection fields are filled too, and such a copy is 2 to 3 times faster.
- For the same field, the later setting of `S2Copier` wins. `deepOnly(…)` after `deep()` deep-copies only the listed fields (before: everything), and `exclude("id").map("userId", "id")` puts `userId` into `id` (before: `null`). A setting whose name looks like a typo of an existing field is logged once as a WARN.
- A deep copy by `S2Copier` throws `S2PropertyAccessException` for a lazy collection whose session is closed. It used to copy an empty list, as if there were no data.
- s2-validator-plugin: a sub-validator without `build()` (`rule(NESTED, S2Validator.builder()…)`) is an error (it is rejected at run time). Statically imported `of`, `builder`, `check` and `bind` are checked too, and a file that could not be parsed is reported on every build (before: on the first one only).
- **`s2.validator.js` changed in this version.** To keep browsers from using the old file they have stored, turn on content-hash addresses or change `?v=` in the address (manual 6-2). Load it from the same address everywhere on a page.
- The comments in the `s2.validator.js` inside the jar are blanked out (gzip 49 KB → 18 KB). Its address, behavior and line numbers stay the same; the source with JSDoc is in the repository and in `-sources.jar`.

### Removed

- **The checked exception `S2Exception`**: the library never threw it. Use `S2RuntimeException`, or, when you need a checked exception, extend `IOException` or similar and implement `S2Localizable`. For `S2Exception.getStackTrace(e, bytes)`, cut the text written by `e.printStackTrace(new PrintWriter(stringWriter))` with `S2StringUtil.substringByBytes(text, 0, bytes)`.
- The six `S2Template.bindWhen` methods that took the condition as `boolean`. With a primitive content (`bindWhen("n", true, 10)`) the compiler could not choose between two methods. The remaining methods accept a `boolean` condition with the same result, so recompiling is enough; no source change is needed.

### Fixed

- **Error Prone no longer reports `CheckReturnValue` for `S2Validator.of(target)…validate()`** when the result is not used. This call throws on failure (or passes the errors to the handler), so ignoring the result is correct. The same applies to `check(value, label)…validate()`. A chain that never calls `validate()` and `check(value)…validate()`, which only returns `false`, are still reported. With `of(target, false)` nothing is thrown, so always check the result. Runtime behavior is unchanged.
- `S2DateUtil.isValidDate`: a nonexistent month or day passed when the pattern did not have year, month and day (`2024-13` with `yyyy-MM`, `02-30` with `MM-dd`).
- **In a `Map` with flattened keys (form parameters, `{"items[0].qty": "3"}`), `items[].qty` and the `MIN_SIZE`, `NESTED` and `EACH` rules of `items` did not run**, so invalid values passed.
- **The browser judged a condition on a list or an object itself (`when("items", EMPTY)`) the wrong way round.** It saw no rows even when there were some (`items[0].qty`), so a rule such as "a reason is required when there are no items" blocked a valid submission, and a `NOT_EMPTY` rule never ran. The server validating a `Map` with flattened keys and `S2Validator.check` did the same. Both now agree with the server that receives a DTO. In a form only controls that are actually submitted count, so a row with nothing but an unchecked checkbox does not exist (Manual 3-2).
- **The server could not read a name with the key of a `Map` in brackets (`byCode[A1].qty`, `settings[mail.host]`)**: a required rule always failed and the other rules always passed. Such names are now read the way Spring binds a form, including keys with a dot, number and enum keys, and quoted keys (`byCode['A1']`). The same applies to the paths of `S2Util.getValue`, `setValue` and `S2Copier`, and to nested data given to `S2Validator.check`. In a `Map` with flattened keys, `byCode[A1].qty` is also validated by `byCode[].qty` and `EACH` rules.
- `S2Util.setValue` on a `Map` with number or enum keys (`byNo[10]`, `byNo.10`) added a new text key `"10"`, which caused a `ClassCastException` when it was read. It now replaces the value of the existing key. A name that is only brackets (`[0]`) is read from lists and arrays too.
- **`MAX_SIZE` did not count a list that held only empty values.** `["", "", ""]` passed `MAX_SIZE 2` on both the server and the browser; it now counts as 3. File inputs with nothing chosen are still not counted.
- **With the body received as a `Map`, the `NESTED` rule did not run for an empty object (`{"address": {}}`)**, so the server accepted it even when required values inside were missing. The inside is now validated, as with a DTO and in the browser. A missing or `null` `address` is still skipped. A condition (`when("address", NOT_EMPTY)`) also sees an empty object as present.
- **`DATE_AFTER` and `DATE_BEFORE` passed a time of day, a month, a year and text with a time zone without comparing them.** `LocalTime`, `YearMonth`, `Year` and `Calendar` fields and text such as `10:30`, `2026-01` and `2026-01-02T00:00:00Z` are now compared on both the server and the browser. A time of day is compared only with another one, and for hours past midnight (`22:00` to `06:00`) the end counts as earlier. A declaration that still compares nothing, such as a time of day with a date, is reported once in the log and the console (manual 3-1). A time, a month or a year given instead of the name of the field to compare with is an `IllegalArgumentException` when the rule is created, as a date already was. `DATE` also accepts a `Calendar` value.
- **For a field with a row number (`items[0].end`) compared with `start`, the server and the browser judged differently.** The browser compared with the `start` of that row, the server with the `start` at the root. The server now looks in that row first, as for `items[].end`, and so do the label in the message and the warning of `checkS2Validators`. Comparing `items[].subs[0].end` with `items[].start`, the browser could also read the `start` of another row.
- **A rule that compares a field of a row with the outer field of the same name (`items[].start` with `start`) compared the field with itself and always passed.** So did the fields of `EACH` and `NESTED` sub-validators. Both the server and the browser now compare with the outer `start`. When the outer value is empty, a date comparison passes and `EQUALS_FIELD` fails, as with any empty target.
- **On the server, a sub-validator on a name with a dot (`order.items`) did not see the fields of the object in between (`order`).** When a comparison or a `when` condition used a field of `order`, only the browser read it; the server skipped the rule or read the field of the same name at the root.
- The message of a comparison inside a sub-validator showed the written name instead of the label (`… start …`) when the outer field was declared as `items[].start` or `order.start`. It now uses the label of that field.
- `{0|은}` in a per-field code of `messages.properties` (`valid.err.required.joinForm.email`) made a `th:errors` page fail with a 500 error.
- `s2.validator.js`:
  - In a form with an input named `elements`, `matches` or `dataset`, validation was skipped or the form was never submitted.
  - When a form's `submit` handler sent the data itself and called `form.reset()`, "required" errors appeared (also with `data-s2-live`), and `reset()` after a stopped submission did not clear the errors.
  - The error on a password confirmation stayed after the password was changed to match. The same goes for every rule that looks at another field, such as end dates and conditional rules.
  - With `data-s2-live="blur"`, an error message that appeared pushed the submit button away and the first click was lost.
  - Calling `validate()` in a form's `submit` handler ran the renderer of `setRenderer` twice.
  - With broken rules JSON the form was stopped without any sign on the page. The clicked button now shows a message.
  - With the browser's own bubbles, the form was stopped without any message when the wrong field was inside an `inert`, `hidden="until-found"` or `content-visibility: hidden` element, or when its `{fieldName}_error` proxy was not visible.
  - The count rules of a list did not run in a form with rows (`items[0].qty`).
  - Live validation (`data-s2-live`) did not know the values passed with `validate(form, rules, data)`, so it showed an error on a right input or removed an error that should stay. A field the user edited afterwards was also still judged by the passed value, which left the error on a field compared with it.
  - A field named like something every JavaScript object has (`constructor`, `toString`): a wrong value stopped the form without any message, and a `when` condition took the field as filled in even when it was empty.
- `S2Copier`:
  - A field with a varargs setter (`setTags(String... tags)`) caused an exception.
  - A field of a generic superclass (`T id` of `Base<Long>`) received an unconverted value and failed later with `ClassCastException`.
  - The copy of an entity whose bytecode Hibernate enhanced (the default in Quarkus) was not saved, nor was a value written to a field without a setter. The same applies to `S2Util.setValue`.
  - Fields added to an object that extends a list (`class Page extends ArrayList`) were not read and were lost in a deep copy. The same applies to `S2Util.getValue`.
  - Copying a proxy made from an interface (a Spring Data projection) to a `Map` gave only the key `h`.
  - A deep copy failed for a tree of child lists deeper than 50 levels. The depth limit is now 500 instead of 100, which allows about 250 levels.
- `S2JsonUtil.fromJson` replaced a `final` collection or `Map` field (`private final List<Item> items = new ArrayList<>()`), which prints a warning on JDK 26 and fails with `--illegal-final-field-mutation=deny`. The one the object created is now emptied and filled, so a `TreeMap` or `LinkedList` keeps its type.
- `S2DateUtil.dateFormat` read digits that start with a two-digit year as a four-digit year (`900105` → `9001-05-01`). They are now returned as they are.
- The Korean postpositions `(으)로부터` and `(이)라고` were not chosen automatically.
- `S2ResourceBundle.setDefaultBasename` and `setValidationBundle` did not find bundles separated by commas (`"messages/app,messages/common"`).
- `S2ThreadUtil.getCommonExecutor()` (Java 17): `get()` of a task submitted after the shutdown never returned. As on Java 21 and later, it now throws `RejectedExecutionException`.
- `S2Cache.getRealClass(X.class)` returned `Class` instead of `X`.
- The Javadoc was missing the 28 usage examples written in `@apiNote`.
- s2-validator-plugin: the `when`/`and` condition of a row rule (`items[].price`) may name a field of the row without failing the build. Previously condition fields were looked up only in the DTO, so a validator that works at runtime was reported as an error.
- s2-validator-plugin: other working code was reported as an error.
  - Methods of your own class with the same name (`S2Validator`), and helper methods named `rule(…)` or `when(…)`
  - A sub-validator condition on a field of the outer object, when that object holds the inner one through a generic parent, a supertype, an `Optional` or a getter
  - A DTO whose field and getter have different types, a DTO that implements `Map`, and Lombok `@Accessors(prefix = …)`
  - A `JavaExec` task that generates sources in `src/main/java` caused a circular task dependency (the README explains the setup)
- **Corrected examples in the docs. If you copied any of them, check your code.** The build now compiles and runs the examples in the docs.
  - `GUIDE_COPIER` 6-3 and 6-4 (update APIs): the `id` of the request body was copied into the loaded entity. Saving usually fails with an error, but with `spring.jpa.open-in-view=false` and outside a transaction **it overwrites the other row that the `id` in the body points to**. Add `.exclude("id")`.
  - Age and password-confirmation examples: an empty value passed because `REQUIRED` was missing. Lambdas and `EQUALS_FIELD` do not run on an empty value.
  - Page examples: the form drawn again after an error had no rules JSON, which turned off browser validation, or the script was not found under a context path.
  - Paging examples: without a unique key in the sort, rows could be skipped or repeated between pages.
- Added guidance the docs lacked: disabling the submit button, `form.submit()` skipping validation, the rules attribute in JSP, htmx `hx-post` on a button (manual chapter 6), when rules added with `@InitBinder` do not run (manual 2-C), the allow list for a sort that comes from a request (manual 7-1), private fields ending up in a `Map` copy (`GUIDE_COPIER` 2-4), and the plugin's multi-module setup and how to turn it off (plugin README).
- The description of `S2Copier` performance ("zero-reflection", "maximum throughput") now follows measurements: about 1µs for a DTO with 10 fields, slower than Spring's `BeanUtils`.
- The dependency section of the docs is now a table of "libraries for optional features". The previous `implementation` code looked as if all of them were required, and copying it could mix Spring versions and keep the app from starting.
- Docs (manual 3-1): added that a list with nothing chosen passes `MIN_SIZE` (the behavior is unchanged).
- Docs (manual 4-3): the example handler for user-facing exception messages now has a separate handler for `S2ValidationException`. With the previous example alone, users got the generic message instead of the validation message.

## [2.3.0] - 2026-12-31

### Added

- **Field labels can be message keys** — `.field("email", "#{term.email}")`. The label becomes the text for the request locale (Spring `MessageSource` → validation bundle, otherwise the key) in error messages, cross-field target labels and the `label` of the rules JSON. Korean postpositions (`{0|은}`) follow the resolved text (manual 4-1). Existing labels are unchanged. Added `S2Field.getLabel(Locale)`.
- `S2Cache.invalidate(name)`: drops a dynamic cache at once — when its source changed, and when an application
  context stops, so that a hot restart (Spring Boot DevTools) does not reuse values of the old class loader (manual 9-2).
- Added "(이)랑" to `S2StringUtil.appendJosa` and the `{0|…}` postposition auto-completion (멍석 → 멍석이랑, 한마디 → 한마디랑).
- `s2.validator.js`: a submit button with `formnovalidate` submits without validation (same as HTML). Use it for buttons that only send the input to the server to re-render the form, such as step navigation or adding a row.

### Changed

- **`S2Cache.resolve` runs the loader once when several threads miss the same key at the same time**; the others wait and share the result. Previously every one of them ran it, so an expired entry sent all concurrent requests to the database. A waiting thread loads by itself if the loader throws; if it takes longer than `s2.cache.dynamic.max_wait_ms` (2 seconds by default), only one thread loads again (manual 9-2).
- **`expiryMs` of `S2Cache.resolve` now counts from when the value was stored** (Caffeine and the lightweight cache). Previously it counted from the last read, so a value read more often than its expiry never expired and stayed stale after its source changed. Frequently read values are now reloaded once per expiry period. The expiry of `S2OptimisticCache(int, long)`, `SimpleCacheAdapter(int, long, boolean)` and `CaffeineCacheAdapter.createBuilder`/`createCache` changed the same way. Caches without expiry (0) are unchanged.
- **A numeric condition value (`when`) compares by magnitude** — `when("rate", 1)` equals `1`, `1.0` and `"1.00"` on the server and in the browser. Previously it compared text, so with a server value of `Double 1.0` or `BigDecimal 1.00` the server skipped a conditional `REQUIRED` that the browser enforced. Text values still compare as text (`"01"` and `"1"` differ).
- When `S2Copier` copies into a `Map`, `exclude` also applies to target keys renamed with `map`. Previously only the source name was checked, so an excluded key was copied.
- **Rule objects of a built validator can no longer be changed** — `getFields().get(i).getRules().get(j).storeMessage(…)`/`ko(…)` and `setIncludeEmpty`/`setFieldName` of lambda rules throw `IllegalStateException`. Previously they changed the messages and the empty-value handling of a shared validator for every request. Set messages before `build()`.
- `s2.validator.js`: validating a large form with lists inside lists no longer takes time proportional to the square of the row count (1,000 rows: about 80 ms → 6 ms). Live validation (`data-s2-live`) judges only the rules that lead to the edited field. The results are the same.
- Validation that only asks for the result (`S2Validator.of(target, false)…validate()`) stops at the first error in `items[].x` rows too, like plain fields. Previously it ran every rule, including lambdas, of the remaining rows after the result was decided.
- `S2Util.getValue` reads values of plain objects and records 3 to 6 times faster (the getter found for each class and field name is kept).
- **`S2Jpql.limit` throws `IllegalArgumentException` for a negative row count.** Previously it read every row, so a request value of `size=-1` was enough to load the whole table. To read every row, leave out `limit` or pass a condition, as in `limit(size > 0, offset, size)`.
- **A negative length, byte or size criterion is rejected when the rule is created** (`IllegalArgumentException`, also from `fromJson`). Previously `rule(MAX_LENGTH, -1)` was accepted and rejected every value, and a negative `MIN_…` checked nothing. The build plugin reports negative literals too.
- **A field name with more than one `[]` is rejected when the rule is created** (`orders[].items[].qty`, also in `when` and `fromJson`; `IllegalArgumentException`). Previously the inner list was not expanded, so rules such as `MAX_LENGTH` passed without checking anything and `REQUIRED` always failed. Use `field("orders[].items").rule(EACH, itemValidator)`. The build plugin reports it as an error too.
- `s2.validator.js`: a line break in a form counts as two characters (CRLF), the way browsers submit it, so the length matches what the server receives. Previously it counted as one, and text with line breaks passed in the browser but failed `MAX_LENGTH` on the server.
- `S2Validator.fromJson` reads decimal numbers as `BigDecimal`. Previously it read them as `double`, so `1.50` became `1.5` in messages and values with more than 15-16 significant digits changed.
- `S2Cache.WRAPPER_TO_PRIMITIVE_MAP` and `PRIMITIVE_TO_WRAPPER_MAP` are read-only (`put` throws `UnsupportedOperationException`). Previously any code could change them and with them every type conversion of the library.
- **`S2Copier` no longer calls methods of the source that are not getters.** Previously a target field of the same name was enough to run `cancel()` or `approve()`, which changed the source (and, for a JPA entity, possibly the database). Fields, `get`/`is` getters, accessors named after a field and the methods of records and annotations are copied as before. For a method that computes a value without a field, such as `fullName()`, name it with `map("fullName", "fullName")` or make it `getFullName()`. A method that was not called is reported once in a WARN log.
- **`S2JsonUtil.toJson` throws `S2JsonException` for an object that inherits state from a JDK class (your own exceptions, a subclass of `SimpleEntry` and so on).** Previously values such as the exception message were left out (`{"code":7}`). Pass a DTO or a `Map` instead.
- `S2JsonUtil.toJson` throws `S2JsonException` for a map whose keys of different types write the same JSON key (`1` and `"1"`). Previously it wrote the key twice.
- **A `REGEX` rule with invalid syntax is rejected when it is created** (`IllegalArgumentException`). Previously it logged one warning and rejected every input.
- Server validation of list rows with conditions is about 2.5 times faster and `S2Util.getValueAll` about 3 times. Validation that only asks for the result no longer builds error messages.
- `S2Util.createInstance` failure messages list argument types instead of values, so passwords and the like do not reach the logs. `S2OptimisticCache` rejects a negative size.
- **`S2JsonUtil` resolves generic type variables from the superclass, field or record component that binds them (`class UserPage extends Page<User>`).** A value for an unbound type variable (`fromJson(json, Page.class)`) now fails with `S2JsonException` instead of leaving a `Map` that later throws `ClassCastException`. `Page<?>` still gives a `Map`.
- `S2JsonUtil` parses strings and maps through constructors faster, and supports date/time, URI, Locale, Boolean, Character and Date `Map` keys.
- `S2DateUtil.compareDates` compares instants when the pattern has an offset, and `getValidatedOrMaximumDateString` accepts time patterns.
- `S2Jpql` sorting uses only the first occurrence of a repeated field. `S2Template` keeps whitespace-only prefixes and suffixes and strips binding keys.
- **`s2.validator.js` validates exactly the values the browser submits.** Disabled inputs are skipped, `REQUIRED` included; repeated names and multiple files are lists; inputs linked with `form="id"` are included; and only the clicked submit button counts (`validate(form, rules, data, submitter)`). Give the server rule a `when` condition when a field may be disabled.
- `classRenderer` no longer rescans the form per error, accepts several classes, and sets and restores `aria-invalid`.
- s2-validator-plugin: DTOs from wildcard imports are checked (a hidden typo may now fail the build). A field not found in an abstract type, or in a DTO whose supertype source is missing, is a warning instead of an error.
- **s2-validator-plugin: field names given by constants are checked** — `field(UserFields.NAME)`, `field(ADDRESS + ".city")`, and likewise the condition field of `when` and the comparison field of `EQUALS_FIELD`/`DATE_AFTER`/`DATE_BEFORE`. Previously only names written as string literals were checked, so a typo in a constant went unreported (a hidden typo may now fail the build). Names only known at runtime are still skipped.
- When a `S2Cache.resolve` loader is slower than the wait limit (2 seconds), only one waiting thread loads again instead of all of them, and a warning is logged once. Loaders that keep asking for each other's keys fail with an `IllegalStateException` naming the cache instead of a `StackOverflowError`.
- The Spring Boot auto-configuration of s2-validator calls `S2ThreadUtil.shutdownCommonExecutor()` when the last context closes, so a redeploy without a JVM restart does not keep the old application in memory.
- Spring Boot: the auto-configuration now applies in `@WebMvcTest` tests too (Boot 3 and 4). Validation messages changed in `messages.properties` used to come out as the built-in ones only in these tests.

### Deprecated

- `S2Jpql.SupplierBindStep`: no method returns this interface. Use `Executor`.

### Removed

- `S2DateUtil.getYearList(Integer, Integer)`: it silently clamped both years to [this year − 100, 9999] (`getYearList(1900, 1905)` returned `[1926]`). Use `IntStream.rangeClosed(start, end).boxed().toList()`.
- `S2DateUtil.getBirthDayFromResdNo(String, boolean)`: it did not check the date (`991399-…` returned `"991399"`).
- `S2DateUtil.toInstantString(OffsetDateTime, String)`: despite its name it did not convert to UTC, and `toDateTimeString(OffsetDateTime, String)` did the same thing. Use `toDateTimeString`, whose documentation now describes it correctly (the offset is kept).

### Fixed

- `S2Cache.invalidate(name, key)` during a load no longer leaves the value read before the change in the cache, including when the load took longer than `s2.cache.dynamic.max_wait_ms` and another thread took over.
- `S2Cache.resolve` always threw when the key or value type was a primitive such as `int.class`.
- A `null` element in a condition field's collection no longer ends validation with a `NullPointerException`.
- `EQUALS_FIELD` treated equal numbers of different types (`Integer` and `Long`) as different, and `DATE` always rejected `Instant` values.
- The field path of an exception thrown by a lambda in a `NESTED`/`EACH` sub-validator (`S2RuleExecutionException`) lacked the parent path (`zip` → `address.zip`).
- Converting a short number with a large exponent to `BigInteger` tied up a thread: `S2Util.cast("1e-99999999", BigInteger.class)` took about 20 seconds and `cast("1e9999999", BigInteger.class)` built a 10-million-digit number. `S2JsonUtil.convert`/`fromJson` (with `USE_BIG_DECIMAL_FOR_FLOATS`) had the same delay. A value with a fraction now fails at once, and `cast` accepts at most 1,000 zeros added by an exponent (integers written out in full may have up to 10,000 characters).
- `S2DateUtil.toMaxPrecisionTemporal` returned `null` for `java.util.Date`, which its documentation lists. `Date` and `Timestamp` now become a `ZonedDateTime` in the system time zone, `java.sql.Date` the start of its day and `java.sql.Time` a `LocalTime`.
- `S2JsonUtil.toJson` wrote unpaired surrogates as they were, so they became `?` when the JSON was sent as UTF-8; they are now escaped (`\ud800`).
- `S2StringUtil.decodeUnicode` read full-width digits as hex digits (`\u００４１` → `A`).
- With `spring.messages.always-use-message-format=true`, a `MessageSource` message using the postposition syntax (`{0|은}`) ended validation with `IllegalArgumentException`. That message is now skipped (the validation bundle or built-in message is used) and a warning is logged once.
- `S2Util.setValueAll` on a `Map` stopped at the first entry the Map rejected and swallowed every error, even `Error`s; `setValue` on a `Map` did the same. Now an entry the Map rejects (unmodifiable Map, a key or value it does not take) only makes the result `false` while the other entries are still put, as with objects, and any other failure throws `S2PropertyAccessException`.
- `S2JsonUtil.fromJson`/`convert` could not map `Queue` and `Deque` fields (`Unsupported collection type`). They now become an `ArrayDeque`; a `null` element fails with its path.
- `S2Copier.deep()`/`deepOnly()` lost the collections of an entity read from the database (Hibernate `PersistentBag`, `PersistentSet`, `PersistentMap`): lists became `null` or empty, and reading a `Set` or `Map` threw `LazyInitializationException`. They are now copied into ordinary collections.
- After `S2Copier.deep()` into the same type, references back to the source (a child's `parent`) point to the target. Previously they pointed to another copy of the source.
- When copying into a record, a value that cannot be converted (`"abc"` → `int`) is written to the debug log as for other targets. Previously it silently became `0` or `null`.
- The platform-thread common executor could not be created (`IllegalArgumentException`) when only `s2.thread.max_pool_size` was set below the number of cores, or when a pool or queue size was 0. The core size is now lowered to the maximum, and the maximum and queue are at least 1.
- `S2DateUtil.dateFormat` turned text with a single-digit month or day into another date (`2024-1-15` → `2024-11-01`), and threw for a `LocalDate` with a time pattern (now 00:00).
- `S2Util.getValue` returned `null` for `size`/`length` of a `List` (`items.size`).
- `S2Copier` into a `Map` dropped nested paths (`map("address.city", "city")`) and all but one key when one source was mapped to several keys.
- `S2ThreadUtil`: `getCommonExecutor()` returned the closed executor while its shutdown was waiting, and `Future.get()` of tasks waiting in a concurrency-limited executor never returned after `shutdownNow()` (they are now cancelled).
- The old application stayed in memory when a web application was redeployed without restarting the JVM (a WAR on Tomcat). `S2ThreadUtil.shutdownCommonExecutor()` now also removes the JVM shutdown hook, so call it as the application stops. The maintenance thread of the built-in cache (`S2OptimisticCache`) ends by itself after 10 idle seconds.
- `S2StringUtil.clearNewline` kept the line breaks of a value with only whitespace, and `isNaN` accepted `"NaN"` and `"10d"` as numbers.
- `S2Jpql.bindOrderBy` silently ignored `-field` (descending), which the guide documents. The guide no longer says the alias is added for you; write `p.name`.
- Passing a variable such as `Supplier<String>` to `S2Jpql.bindParameter` or `S2Template.bindWhen` used the `Supplier` object itself as the value. An `Optional` is now unwrapped as well.
- `S2JsonUtil.fromJsonList` threw exceptions other than `S2JsonException` when mapping failed, unlike `fromJson`.
- **Security: `S2Util.setValue`, `setValueAll` and `getValue` followed paths such as `class.module.classLoader…`.** An application passing request keys through could have class loader internals changed. The `class` property and any `ClassLoader`, `Module` or `ProtectionDomain` are now treated as missing.
- **Security: long input could tie up a server thread.** 50,000 digits followed by a letter took over 30 seconds in `MIN_VALUE`/`MAX_VALUE`, and about 4,000 characters of `a.a.a…` caused a `StackOverflowError` in `EMAIL`. Numeric strings over 1,000 characters and emails over 320 characters are now invalid.
- `S2Util.getValue` and `cast` threw `ClassCastException` when the default was `List.of()`, `new ArrayList<>()` or an enum constant with a body. Values of the same kind are returned, and unconvertible values give the default as documented.
- `S2Util.getValue` could not read `"1"` from a `TreeMap<Integer, …>`, `1` from a string-keyed Map, extra record getters (`getFullName()`), or non-public JDK implementations (`Map.Entry`, `Path`). Conversion to `char` is supported too.
- `when("items[].type", …)` was always false when the rows were a `Set`, so validation was skipped; primitive array condition values such as `long[]` were not compared by element.
- `Optional` properties were judged by the text `"Optional[…]"`, rejecting valid emails.
- `EACH` passed a `Map` without validating it. Each value is now validated, with paths like `items[key].name`.
- A missing property (typo) in `items[].x` is now warned about once, like plain fields.
- `S2BeanValidation` silently dropped the second `@Pattern` on a field. Constraints on superclass getters and superclasses are now listed in `serverOnly()`.
- Cache names beyond the cap (`s2.cache.dynamic.max_caches`) kept piling up in the registry. Message bundles were not found from threads whose context loader cannot see the application (e.g. the common pool in a Spring Boot executable jar).
- `S2JsonUtil` took quadratic time on over-long numeric `Map` keys (now rejected immediately). Long values are shortened in error messages, and line comments also end at `\r`.
- `S2Copier.deep()` turned collections that cannot be recreated (`ArrayBlockingQueue`, ...) into `null` and shared nested records with the source. Records are now copied, `ConcurrentSkipListSet/Map` are kept, and collections that cannot be recreated are shared with a one-time WARN.
- `S2DateUtil.dateFormat` mishandled `LocalTime`, `OffsetTime`, `java.sql.Time` and `Calendar`.
- `S2StringUtil`: control-character-only text threw an exception, particles after nested or repeated brackets were wrong, and `formatMessage` was slow with many unclosed placeholders.
- `S2MessageKey` remembered missing files for every requested locale without limit.
- `S2ThreadUtil.newExecutor` did not return the submission permit when submission failed with an `Error` (e.g. a thread cannot be created).
- Submits were blocked without any message for `readonly`, `visibility:hidden` and closed `<details>` fields, and forms without `novalidate` stayed blocked after the input was corrected.
- `classRenderer`: when the first invalid field had no message element (`[data-s2-error-for]`), or none that was visible, the submit was blocked without a reason (a radio group showed nothing at all). Its message is now shown in a native bubble. The message of a field that cannot take the focus (a hidden input, a `textarea` hidden by a rich text editor) could stay off screen; it is now scrolled into view (neither with `focus: false`).
- `s2.validator.js`: an error rendered by the server (the class, the text in the message element or in `{field}_error`) stayed until the next submit even after the user corrected the field. It now goes away on the edit; a renderer's `clearField` is therefore also called before the first validation. Leaving a text field also removed an error the application had shown there, such as the answer of an availability check.
- `reindex` cleared selected radio buttons when rows were reordered.
- Client judgement differed from the server for times skipped by daylight saving, `EQUALS_FIELD` on lists and dates, and regular expressions with `\-`. `S2RegexCompatibility` also reports `a{2}{3}`-style quantifiers.
- s2-validator-plugin: the build cache returned another module's passing result, skipping the check.
- s2-validator-plugin: correct code failed the build (chains continued after `.build()` or returned from lambdas, same-named variables in sibling blocks, `default` getters, external superclasses).
- Message bundles were looked up with the requested locale as is, so every new language and region (`Accept-Language`) used memory that was never freed. The lookup is now narrowed to locales that have a bundle file.
- After the JVM default locale changed at runtime, the message bundle cache kept returning the bundle chosen with the previous default.
- A page with `th:errors`/`form:errors` failed (500) when a validation message in `messages.properties` used the postposition syntax (`{0|은}`): Spring looked the S2 key up again and parsed it as a `MessageFormat`. The message completed by S2 is now shown as it is. This also fixes apostrophes disappearing from messages, numbers gaining grouping commas, and a rule's own message (`.ko(…)`) being replaced by the bundle text. Field-specific Spring codes (`valid.err.required.member.name`) can still override it.
- A field that failed type conversion (`typeMismatch`) also got an S2 "required" error; errors on nested paths became an exception with Spring 6.1's `validateObject(…)`; and the parent path was missing from errors on unreadable properties when validating under `pushNestedPath`.
- s2-validator-plugin: the plugin could not be applied when Gradle ran on an older Java (`UnsupportedClassVersionError`), because it was compiled for the JDK of the publishing machine (Java 21 for 2.0.0–2.2.0). It is now always built for Java 17.
- `S2Copier.deep()` broke the parent's `Set` when copying objects that point at each other: a `HashSet` could not find the child with `contains`/`remove`, and a `TreeSet` came out empty. Plain values such as the id are now filled before objects and collections.
- `S2Copier.deep()` recreated your own exceptions without their message and cause. They are now shared with the source, like exceptions of the JDK.
- `S2Copier.deep()` recreated an object that extends a JDK class holding a value (`SimpleEntry`, `BigDecimal`, `AtomicInteger`, ...) without the inherited value: the key became `null`, the amount `0`. It is now shared with the source, like objects of JDK classes, and a WARN is logged once per class. Changing such an object in the copy changes the source too.
- `S2Util.setValue` could not write a public field of a module that is not open (such as the JDK's). Reading already worked.
- `S2Copier.deep()` lost the content of `final` collection/map fields (`private final List<Item> items = new ArrayList<>()`). When copying to the same type, the copy's own collection is now filled.
- Copying a `Map` to a `Map` with `S2Copier` changed the values of keys containing dots or brackets (`server.port`, `items[0]`) to `null` or another value. Copying a map with many non-string keys no longer takes quadratic time.
- s2-validator-plugin: correct code failed the build when DTOs share a name in one file or across modules (fields of the wrong one were used), for Lombok's `boolean isActive` (property `active`), an enum's `name`/`ordinal`, a field only a subclass has (now a warning), calls on user classes whose name ends with `S2Validator`, a getter that a subclass overrides with a narrower type, a type variable (`<T>`) that shares its name with a class, and a chain ended with `chain::build`.
- s2.validator.js: `\s-` inside a regex character class (e.g. `[^\s-_]+`) was read as a range, so only the browser rejected valid values (since 2.2.0). `\d-` and `\w-` also differed from the server: `[\d-a-z]+` rejected lowercase letters, and patterns such as `[\w-.]` counted an emoji as two characters (as did patterns with an unpaired `}` or `]`).
- s2.validator.js: a form whose validator exports no rules (`"fields":[]`) could never be submitted, with nothing shown.
- `S2Validator.reindex` left Spring's checkbox markers (`_items[n].x`) behind, creating empty rows, and moved a deleted row's error state to the next row.
- s2.validator.js: `{field}_error` proxies — text of fields without an input was never cleared, `<label>` proxies stayed empty, and `output`, read-only or hidden proxies blocked the submit without showing anything.
- Booleans: `ASSERT_TRUE`, `ASSERT_FALSE` and `when(field, true)` now judge what a checkbox sends (`on`, `1`, `yes` / `off`, `0`, `no`) the same on the server and in the browser; an unchecked box with Spring's `_field` marker counts as `false`.
- `when("type", …)` on a wildcard row did not look at the row's own field as documented (server and browser).
- `Double`/`Float` values: text rules judged `5.0` or `1.2345678E7`, and a `Float` 0.1 compared as 0.10000000149…. Integer criteria beyond 2^53 were rounded in the browser.
- `NESTED`/`EACH` given something other than a validator (such as a chain without `.build()`) silently validated nothing; it now throws `IllegalArgumentException`. A misspelled collection in a wildcard field is also logged.
- `S2BeanValidation`: `@NotNull` on booleans and `@ConvertGroup` were stricter than Bean Validation, `serverOnly()` missed `@Valid` on map values and nested lists and constraints on interface getters, and message keys mixed with text were shown as is.
- `fromJson` turned a lambda-only field (`"rules":[]`) into a required one; an error argument kept an unresolved `#{key}` target label; date comparison of `java.sql.Time` threw.
- `S2Util.setValue` and `S2Copier` skipped a property named `set` + a capital letter (`setNo`). When a setter takes a wider type than the field (`setTags(Collection)`, `setPhone(CharSequence)`), they wrote the field directly or returned `false` instead of calling it.
- Reading or writing a field without a getter or setter through `S2Util.getValue`, `setValue` or `S2Copier` ran another method that only shared its name, which gave a wrong value and changed the object: a method that returns nothing (`read()`, `getData()`), a non-public method (`private int total()`, `private void amount(int delta)`), a method that returns the object itself (`Query distinct()`) or one that does not write the field (`String format(String)`). A static method of the same name also made the value read as `null`. The field is now read and written; a public accessor `title()` and setter `title(value)` are called as before.
- On a Hibernate lazy proxy, writing a property without a setter through `S2Util.setValue` or `S2Copier` returned `true` but was never saved, and a property without a getter, or one of a sub-entity, was read as `null`. The real entity is now read and written; if the session is closed, `S2PropertyAccessException` is thrown.
- **Security: converting a long run of digits to a number (`S2Util.getValue(request, "page", 1)`) took time proportional to the square of its length** — about 38 seconds for 2 million digits. Text over 10,000 characters now counts as a failed conversion. The request values `"NaN"`, `"Infinity"`, `"10d"` and `"1e400"` no longer become a `Double` or `Float` that slips past a range check (`v < 0 || v > 100`); they fail to convert. A `Float` of `0.1` no longer becomes `0.10000000149011612` as a `BigDecimal`.
- After an application closed `S2ThreadUtil.getCommonExecutor()` itself (for example with try-with-resources), the closed executor was returned from then on, so tasks were rejected (virtual threads) or silently dropped (platform threads). A new one is now created.
- The documented examples of `S2LogManager.setLoggerFactory` did not compile. `S2LoggerFactory.getLogger(Class)` is now a default method, so a factory can also be a lambda (`name -> …`).
- `S2DateUtil.dateFormat` silently misread times in strings: a trailing offset was read as seconds or a time (`2024-01-05T10:20+09:00` → 10:20:09), AM/PM was ignored (`오후 3:30` → 03:30), and so was a one-digit hour after a compact date (`20240105 1:30` → 13:00). A string that does not start with a year (`24-01-05`, `10:30:05`) now returns the original value instead of an unrelated date. Offset patterns (`XXX`) also work for `Date` and `Timestamp`.
- `S2DateUtil.getValidatedOrMaximumDateString` threw for offset patterns. `formatRelativeTime` showed the first minute of the 10- and 30-minute steps as the previous one ("just now", "10 minutes ago").
- `S2JsonUtil.fromJson` read decimals for `BigDecimal` and `Long` fields through `double`, which changed them (`12345678901234567.89` → `12345678901234568`, `10.10` → `10.1`). Untyped places (`Object`, `Map`) still get a `Double`.
- `S2JsonUtil`: a JDK proxy made from an interface was written as `{}` (a Spring AOP proxy is now written from its real object, any other fails); an `Optional` record component missing from the JSON was `null` (now empty); `"ko_KR"` was read as an empty `Locale`; a `Date` field turned a decimal or a number beyond `long` into another date (now fails); `Float.MAX_VALUE` could not be read back; and the error for a value refused by a collection had no path.
- `S2Jpql`: a parameter given as a `Supplier` was not bound when the colon had no space before it or a space after it (`LIKE:name`, `= : name`), which threw (since 2.2.0). A number with a `LikeMode` got no wildcards, so the search found nothing.
- Reading a lazy list or `Map` of a closed session through `S2Util.getValue(o, "tags[0]")` or `"tags.size"` returned `null` or the default value, and writing returned `false` (now `S2PropertyAccessException`, as when a getter fails). When writing a nested path failed, `getPropertyPath()` returned only its last part.
- `S2Util.createInstance` did not find a constructor when its parameter was a wider type than the argument (`Order(List)` with an `ArrayList`) or when an argument was `null`.
- Conditions and rules that by mistake were always false or checked nothing now fail with `IllegalArgumentException` when they are created: `when("type", List.of(…))` (use `S2Operator.IN`), an empty field name, `when("items[].type", …)` on a field outside the list, a date instead of a field name for `DATE_AFTER`/`DATE_BEFORE`, `EQUALS_FIELD` without a criterion, and a `Pattern` with flags (they cannot be moved to the browser). The build plugin reports a list or a date written directly in the source first. `when("type", "")` now means "when empty", like `null`.
- Messages of the same language but another country (`message(text, Locale.SIMPLIFIED_CHINESE)` and `TRADITIONAL_CHINESE`) overwrote each other, and a message for `Locale.ROOT` was ignored. The message of the same country is now used first, and `Locale.ROOT` sets the message for every language.
- Spring: the message of a lambda rule without a message key was replaced by an application message (such as a label) whose key was `member.age` or `age`.
- Spring Boot: with `spring.main.lazy-initialization=true`, the `s2.validator.*` settings and the `MessageSource` were silently not applied.
- Spring Boot: with several live contexts in one JVM, as in tests, a message key missing from the most recently created context was not found, so the label key (`label.email`) or the built-in message came out. Every live context is now searched, the most recently created first.
- Browser: when a field was declared twice (rules per condition, `toBuilder().field(…)`), only the messages of the later declaration remained, and with a list's own rules next to `EACH` the errors came in another order than on the server.
- Browser `check()`: when `address` was missing, a dotted field such as `address.zip` skipped its required check, and a `tags[]` rule reported `null` elements, both unlike the server.
- Browser: `reindex()` did not rename the attribute set with `classRenderer({ messageAttribute })`, so after deleting a row the message appeared in another row. Removing `data-s2-rules` now turns native validation back on (the form used to be submitted without any validation).
- `DATE` refused `20250101` received as a number and `DATE_AFTER`/`DATE_BEFORE` did not compare it; `S2ValidationException.getFieldName()` returned a message key label as the raw `#{term.name}`; and the `{1}` of a regular expression inside a message from rules JSON or Bean Validation (`[A-Z]{1}`) was substituted once more.

## [2.2.0] - 2026-11-21

### ⚠️ Compatibility

- **`S2Validator`, `S2Field`, `S2Rule` and `S2Condition` are no longer `Serializable`.** With any lambda rule, serialization always failed with `NotSerializableException` because of an internal lambda, so the contract could not be kept.
  A validator is configuration: share it as a `static final` constant (or a Spring bean) instead of serializing it into a session.
  If an object stored in a session, or a view/session-scoped bean (JSF, Vaadin, …), holds a validator in an instance field, session persistence or replication fails with `NotSerializableException`; make that field `static final` or mark it `transient`.

### ⚠️ Behavior changes

- **Validation errors come in field declaration order on both the server and the browser.** Wildcard fields (`items[].name`) used to be processed before regular fields, so fail-fast `validate()` reported a row error instead of an earlier-declared field, and the order of `validateAll().toMap()` and JS `validate()` differed from the declarations.
- **`S2StringUtil.substringByBytes` begins at the right byte.** It used to start one character early (`("abc", 1, 3)` → `"abc"`, `("한글", 3, 6)` → `"한글"`); it now starts at the first character beginning at or after the start byte and skips a straddling character (`"bc"`, `"글"`).
  `toPascalCase`/`toCamelCase`/`toSnakeCase`/`toKebabCase` split at the end of an uppercase acronym (`HTTPServer` → `HttpServer`, `getHTTPResponseCode` → `get_http_response_code`). `clearNewline` writes `<` as `\u003C` (so it cannot close an inline `<script>`) and removes U+2028/U+2029.
- **`S2Copier` leaves properties that the source does not have untouched.** It used to read a source value for every target field and overwrote missing ones (`id`, `createdBy`, ...) with `null`, wiping values when updating an entity from a partial DTO.
  Values of a different type are converted with `S2Util.cast` (`"30"` → `int`; previously skipped). Exceeding the deep-copy depth (`MAX_DEPTH`) now throws instead of silently skipping the field (as GUIDE 3-5 describes).
- **`S2Util.cast` (and `getValue(…, Class)`) converts exactly.** Integer types accept only values that fit exactly — previously `3.7` became `3` and `10000000000` became `1410065408`; now it is a conversion failure (the default, or `null`).
  Numeric strings may have surrounding spaces (`"12 "` → 12), and `BigDecimal`, `BigInteger`, `Short`, `Byte` and enums (by constant name) are supported (previously `ClassCastException`). Booleans recognize only `true/1/on/yes/y` and `false/0/off/no/n`; anything else is a conversion failure (previously always `false`).
- **Exceptions thrown by a setter, constructor or record accessor itself are no longer swallowed.** `setValue` throws `S2PropertyAccessException` (write) and `createInstance` throws `S2RuntimeException`; a missing target or a value of the wrong type still yields `false`/`null`. `S2Copier` reports setter failures too.
- `S2Util.isEmpty` treats `Optional.empty()` and an `Optional` holding an empty value as empty (a `REQUIRED` rule on an `Optional` field used to pass).
- **`S2Util.isEmpty` now uses the same whitespace as JavaScript `trim()`.** Strings of only NBSP (U+00A0), U+2007, U+202F or BOM (U+FEFF) are empty, and the control characters U+001C–U+001F are not whitespace (the opposite of the previous `Character.isWhitespace` rule).
  Previously a value of only U+001F was empty on the server (`EMAIL` passed, `REQUIRED` failed) but a value in the browser, so verdicts differed.
- **Upper-limit rules (`LENGTH`, `MAX_LENGTH`, `MAX_BYTE`) also judge whitespace-only values by their original length.** Such values were skipped as empty, so 300 spaces passed `MAX_LENGTH 10` and could be stored as is.
  `LENGTH` fails only when exceeded; other rules, `REQUIRED` and lambda rules still treat the value as empty. Both the server and `s2.validator.js` changed.
- **`S2Util.getValue(target, field)`, `getValue(target, field, Class)`, `cast(value)`, `cast(value, Class)` (no default) and `getValueAll` return the stored value as is.** Previously empty and blank strings and empty collections became `null`.
  Check emptiness with `S2Util.isEmpty` (a blank string is empty); code that tested `getValue(...) == null` for emptiness must change. `getValue(target, field, default)` and `cast(value, default)` still return the default for empty, missing or unconvertible values.
- **Server/browser verdicts for user regexes (`REGEX`, converted `@Pattern`) agree more closely.** The browser evaluates with the `u` flag when possible, so emoji and other astral characters count as one character as in Java, and `.` no longer matches U+0085 (as in Java).
  More syntax that means different things in Java and JS is now refused for rules JSON (`IllegalStateException`; BV conversion keeps it server-only): `\x{…}`, `\v`, `\N{…}`, `\b{g}`, `]` right after `[` (`[]a]`, `[^]a]`), octal `\0…`, multi-digit or missing-group backreferences (`\12`), and patterns Java cannot compile (`a{,3}`, `\y`).
- **`S2Util.getValue` no longer swallows exceptions thrown by the getter itself; it throws `S2PropertyAccessException` (with the property path and cause).** A missing property or a `null` along the path still yields `null` (or the default value).
  Previously a getter failure (lazy-loading failure, NPE in a computed getter, …) became an empty value, so in the validator `REQUIRED` failed with a misleading message and the other rules (`EMAIL`, `MAX_LENGTH`, …) **silently passed**.
  For the same reason `S2Copier`, `setValue` (nested paths) and `getValueAll` report getter failures too. JVM errors such as `OutOfMemoryError` are no longer swallowed.
- **Upper-limit rules (`LENGTH`, `MAX_LENGTH`, `MAX_BYTE`) judge the original value including surrounding spaces.** Previously the
  trimmed value was judged, so a value padded with spaces could pass the limit and be stored as is. Both the server and
  `s2.validator.js` changed; the browser now reads form values without trimming.
- **Multiple values (collections, arrays, checkbox groups, multi-selects) are judged per element.** Previously the server judged
  `toString()` (`"[a, b]"`, `"[Ljava.lang.String;@…"`) and the browser `"a,b"`, so length and format rules misbehaved for `String[]`
  parameter maps. `REQUIRED` fails when every element is empty (`["", " "]`).
- **Message priority: a message set on the rule (`.ko()`, `.en()`, `.message()`) now wins over the bundle/`MessageSource` message for the
  built-in key (`valid.err.*`).** Previously an application-wide key such as `valid.err.required` in `messages.properties` overrode every
  per-rule message. A key given with `.rule(type, value, key)` is still looked up first.
- Calling `storeMessage()` on the shared `S2Rule.required()` instance throws `UnsupportedOperationException`. Previously it changed the
  implicit required message for the whole JVM.
- **`DATE_AFTER`/`DATE_BEFORE`**: a value that is not a readable date now passes in the browser too (same as the server).
  Previously only the browser failed it, blocking values the server accepts.
- **`S2ThreadUtil.newExecutor(maxThreads)`: a positive `maxThreads` now limits concurrency on virtual threads (Java 21+) too.**
  It was honored only on Java 17 (platform pool) and ignored on Java 21+, so upgrading Java alone could exceed a database pool or external API limit.
  Each task still gets its own virtual thread, and a semaphore lets at most `maxThreads` run at once. Values of 0 or less stay unbounded on virtual threads.
- **`S2DateUtil` parsing and validation (`isValidDate`, `parseToLocalDate`, `parseToLocalDateTime`, `compareDates`, ...) reject nonexistent dates.**
  They used to adjust `2024-02-30` or `2023-02-29` to the last day of the month, so `isValidDate` returned `true` (the JDK default SMART resolution). They now resolve STRICTly.
- **The fallback console logger (used without SLF4J) logs from INFO.** DEBUG was always on, so every debug log was printed in production too.
  Change it with `-Ds2.log.level=DEBUG`; WARN and ERROR go to standard error (`System.err`).
- **`S2Copier` copies inherited fields and keeps empty strings and empty collections instead of turning them into `null`.** Static fields are not copied.
- **`S2Template.render()` no longer re-expands `{{=…}}` inside binding values.** They used to be replaced by other bindings or removed, with results depending on binding order.
- `S2StringUtil.clearNewline` escapes backslashes too. Before, a `\'` in the input closed the JS string and allowed script injection.
- `S2JsonUtil.toJson` writes `<`, `>` and `&` in strings as `\u003c`, `\u003e` and `\u0026`, so the output can be placed inside an HTML `<script>` block as is without being closed by `</script>` (the parsed value is the same).
- **A built validator can no longer be changed.** Calling `field()`, `rule()`, ... on the same builder chain after `build()` throws `IllegalStateException`.
  Fields could silently be added to a validator already in use, and the field list was not safe across threads. Start a new `builder()` for another validator.
- List validation (`EACH`) reports a circular reference when an element is the same object as an ancestor on the validation path (as `NESTED` does). It used to pass silently.
- `S2JsonUtil.toJson` writes `java.sql.Date` as a date (`2024-02-01`) and `java.sql.Time` as a time (`09:30`). They were written as UTC instants, shifting the date by a day in Korea (`2024-01-31T15:00:00Z`). `fromJson` reads them back.
- `S2Jpql` DEBUG logs no longer include bound parameter values, only names and types (personal data).
- **`S2Jpql` Supplier `bindParameter` runs in `build()`, only when the rendered JPQL references the parameter (`:name`).** It used to depend on the condition of the preceding `bindClause`,
  so calling it after another clause could leave an included clause's parameter unbound (error at execution) or run the Supplier of an excluded clause. Call order relative to `bindClause` no longer matters.
- **`S2Template.bindIn` writes only numbers and booleans as-is and quotes other values (dates, enums, …) as string literals. Strings containing a backslash are rejected with `IllegalArgumentException`.**
  Previously a value such as `a\'` could break the quote escaping and inject SQL on MySQL/MariaDB (default settings), and non-numeric objects were inserted via `toString()`. Bind user input as query parameters.
- `S2Jpql` rendering keeps blank lines, trailing spaces and line terminators inside JPQL string literals (`'…'`); multi-line literal values used to change. Plain `S2Template` still cleans every line (an apostrophe in a message is not a literal).
- **`MIN_VALUE`/`MAX_VALUE` and numeric conditions (`GT`, `GTE`, `LT`, `LTE`) compare decimals exactly on both the server and the browser.**
  They compared doubles, so values beyond 15-16 significant digits (e.g. `9007199254740993` vs `9007199254740992`, `0.1000000000000000001` vs `0.1`) were treated as equal.
  The server uses `BigDecimal` and `s2.validator.js` compares decimal strings directly, so both sides still judge the same.
- System messages shown by `s2.validator.js` (form or rules JSON errors) follow the page language (`<html lang>`, then the browser language): Korean or English. When it cannot be determined (outside a browser) they stay Korean as before.

### Added

- User-facing exception messages: `S2MessageKey` and `S2Localizable` (`io.github.devers2.s2util.message`).
  `S2RuntimeException` and `S2Exception` accept a message key; `getLocalizedMessage(locale)` renders it in the request's
  language while `getMessage()` stays English. Lookup never falls back to the server's default locale (MANUAL 4-3).
  `S2Localizable.localizedMessageOrDefault` returns a generic message for failures without a key.
- A fixed `Automatic-Module-Name` in the jar manifests (`io.github.devers2.s2util`, `.core`, `.jpa`, `.validation`), so JPMS users can `requires` the same name regardless of the jar file name.
- The published POMs list Caffeine (s2-core) and the Jakarta Persistence API (s2-jpa) as `optional` dependencies, like Spring and Bean Validation (not transitive; shows what each feature needs).
- `S2Util.setValue` writes literal keys of a flat `Map` (`"address.zip"`, `"items[0].name"`) by the same rule as `getValue` (the whole path is the key when its first segment is not in the map), so written values read back as is. It used to return `false` without writing.
- **`S2BeanValidation`: builds S2 rules from Bean Validation annotations (`@NotBlank`, `@Size`, `@Pattern`, `@Min`, `@Valid`, ...).** Existing DTOs get browser validation unchanged, and `toBuilder()` adds S2 rules. Only constraints never stricter than Bean Validation are converted; the rest are reported by `serverOnly()` and a log line (`practical()` widens the range). Includes a test comparing against Hibernate Validator with random input. MANUAL 5-5.
- The published POM lists Spring and `jakarta.validation-api` as optional dependencies (`<optional>true</optional>`): not transitive, but visible as what each feature needs.
- Rules `MIN_SIZE`/`MAX_SIZE`: check the number of values (collections, arrays, checkbox groups, multi-selects; a single value counts as one). Same on server and browser; the build plugin checks their criteria.
- `S2SpringValidator`: wraps an `S2Validator` as a Spring `SmartValidator`; registered with `@InitBinder`, it runs with Bean Validation on `@Valid`/`@Validated` and writes to the same `BindingResult` (MANUAL 2-C). No extra dependency.
- `S2Validator.validateAll(target[, locale])` → `S2ValidationResult`: collects every error without throwing; `toMap()` has the same `{field: [messages]}` shape as `s2.validator.js` (for REST responses).
- A WARN log (once per class and field) when a validated field name does not exist on the target class (e.g. a typo). Such a field always reads as empty, so its non-required rules never run. Results are unchanged.
- `S2ThreadUtil.newExecutor(maxThreads, maxPending)`: an executor that also bounds waiting tasks. Once running + waiting tasks reach the limit, the submitting thread waits (backpressure),
  so sustained over-submission cannot exhaust memory. Behaves the same on virtual and platform threads (MANUAL 9-3).
- System properties `s2.thread.virtual.enabled=false` (turn off virtual threads, e.g. to avoid pinning on Java 21-23) and `s2.thread.virtual.max_concurrency` (concurrency cap of the virtual-thread common executor).
- `S2Jpql.escapeLike()`: escapes LIKE wildcards (`%`, `_`) in a keyword, used with `ESCAPE '\'` in the JPQL (GUIDE_JPQL 3-2).
- `S2Jpql.bindOrderBy(key, sortExpression, allowedFields)`: translates a sort string from the request (`name desc`) to JPQL paths in an allow list (`m.name DESC`) and drops unknown keys, so clients cannot sort by hidden columns (such as a password hash) to infer their values.
- `S2Validator.getValidationBundle()`, `getDefaultLocale()` and `getMessageResolver()` are public (to check the current global settings).

### Performance

- `s2.validator.js` validation cost grew with the square of the form's input count; it is now linear — instead of rescanning the form with `querySelectorAll` per field and error proxy, it uses a name index built once per validation (measured in Chromium: 1,000 inputs 42 ms → 2 ms, 2,500 inputs 222 ms → 5 ms). Noticeable on large grid forms with input-mode live validation.
- The Caffeine backend now runs loaders outside any cache lock, like the lightweight cache. Caffeine's `get(key, loader)` (an internal `computeIfAbsent`) let a slow loader block other keys in the same bin and pinned virtual threads on Java 21-23 (2,000 loads of a 20 ms loader: Java 21 2.2 s → 0.19 s, Java 25 1.4 s → 0.23 s). Concurrent misses on the same key may compute twice; the first stored value wins.
- s2-core lightweight cache (`S2OptimisticCache`): reads no longer bump a shared counter; recency is tracked as an epoch-based approximate LRU, so reads perform no shared writes
  and throughput scales with the number of cores under concurrent reads. Eviction still runs asynchronously on its dedicated platform thread and now trims to 75% of the maximum size instead of half.
- `S2Cache` method handle, field (`getFields`) and proxy real-class caches moved to a per-class `ClassValue`. Previous class loaders are no longer pinned by a static cache
  after a redeploy or DevTools restart. JDK and parent-loader classes use a bounded shared cache, and at most `s2.cache.method.max_per_class` (default 512)
  method handles are cached per class (guards against memory growth from member names taken from external input).
- The Caffeine backend uses Caffeine's default executor for maintenance. It used the `S2ThreadUtil` common executor before,
  so every cache write logged a `RejectedExecutionException` warning after `S2ThreadUtil.shutdownCommonExecutor()`.
- `S2StringUtil.replaceChars` / `removeChars` no longer allocate a 64 KB array per call, only up to the largest target character (the validator's `DATE` and resident number rules call them every time).
- `S2DateUtil` caches parsing formatters per pattern.
- `s2.validator.js` caches compiled regular expressions instead of converting and compiling the pattern on every check.

### Docs & examples

- Public demo site (GitHub Pages, `s2-validator/browser-test/site`): sign-up, order rows, Bean Validation conversion and a `check()` playground in Korean/English, with rules made by the server validators. Covered by Playwright tests.
- Example app `examples/spring-boot-thymeleaf`: runs with one `./gradlew -p examples/spring-boot-thymeleaf bootRun`; S2 rules, Bean Validation on top, REST error responses. Tested in CI.

### Fixed

- Cases where the build plugin (`checkS2Validators`) failed the build on valid code:
  - Properties with only a getter (`getFullName()`, `isAdult()`, `code()`) were reported as missing fields — they now count as fields, as at runtime.
  - A builder kept in a variable and finished later (`b.field(..).build()`) or handed on (`return b`) was reported as an incomplete chain.
  - A same-named variable in another method could be used to infer the validator's target class.
  - `when`/`and` in a sub-validator (a DTO that can be a NESTED/EACH target) referring to an outer-object field was an error — it is now a warning (condition-field typos on top-level DTOs are still errors).
  - Hexadecimal, binary and octal integer criteria (`0x10`) were reported as invalid.
- The build plugin could not parse files using syntax newer than Java 17 (switch and record patterns) and silently skipped them — it now reads the newest syntax its JavaParser supports (Java 25) and warns when a file that uses S2Validator cannot be parsed.
- `EQUALS_FIELD` on multi-selects and checkbox groups compared order on the server but not in the browser — the server now compares the values regardless of order.
- When a cross-field target was empty in the nearest object, the server kept looking in outer objects while the browser stopped — the browser now continues outward, like the server and condition lookups.
- For cross-field rules (`DATE_AFTER`, `EQUALS_FIELD`, ...) inside a nested object of a row or list, the browser looked up a same-named target in the row before the object itself, so its verdict differed from the server — it now looks in the object, then outer objects, then the root, as the server does (forms and `check()`).
- An unexpected error during browser validation escaped the submit listener and **the form was submitted without validation** — the error is logged and the submission blocked (fail-closed).
- A built validator could still be changed through `getFields().get(i).rule(…)`/`when(…)` or `getRules().clear()` (bypassing the shared-validator lock) — now rejected, and a field's rule and condition lists are returned read-only. `S2Field.build()` seals as well.
- `NESTED`/`EACH` on a wildcard field (`field("items[].address").rule(NESTED, …)`) was silently ignored on both the server and the browser — each row is now validated with the sub-validator (which looks up outer fields row first, then root).
- The default logger (without SLF4J) always prefixed levels with ANSI color codes, leaving control characters in log files, Docker and CI logs — colors are now used only on an interactive terminal (`-Ds2.log.color=true/false` and the `NO_COLOR` environment variable are honored).
- Resource bundles were looked up only with the library's class loader, so deployments sharing the library jar across web apps (Tomcat `lib/`, ...) could miss a web app's bundle or cache another app's — bundles are now looked up with the thread context class loader (still cached when it is the library's loader).
- The lightweight cache (without Caffeine) ignored the `expiryMs` of `S2Cache.resolve`, so values never expired — entries now expire after the last access like the Caffeine backend (`S2OptimisticCache(int, long)` and `SimpleCacheAdapter(int, long, boolean)` added). Caches without expiry perform as before.
- `S2Template`: a key with surrounding spaces (`{{= name }}`) was silently removed even when bound (now the same key). Javadoc examples corrected — `bindIn` quotes string lists as literals (the `ORDER BY` example was wrong), and the `bindWhen` examples that joined values into the query with `String.join` (an SQL injection pattern) or inserted the request's sort as is now use a query parameter or an allow-list.
- `S2StringUtil`: `replaceChars(…, " ", …)` removed instead of replacing with a space; `replaceChars`, `replaceAll` and `substringByBytes` ignored whitespace-only input (including the regex cache rejecting the pattern `" "`); `decodeUnicode` doubled the backslash of an invalid `\uZZZZ` and accepted signs such as `\u-001`; `formatMessage` indexes beyond the int range.
- `S2DateUtil`: `compareDates` threw for date-only patterns (`yyyy-MM-dd`; now compared at 00:00); `dateFormat(Instant)` printed the UTC digits instead of the system time zone; `parseToZonedDateTime` missed the `x`/`O` offset letters (shifting the instant) and mistook quoted literals (`'z'`) for a zone; `toDateTimeString(OffsetDateTime, …)` dropped the offset and threw `UnsupportedTemporalTypeException` for `XXX` (now formats with the offset; unsupported fields return null); `parseToLocalDate`/`parseToLocalDateTime` threw on blank input even with `isThrowException=false` (now null). Exception messages are in English and output formatters are cached.
- `S2Copier` deep copy dropped `ConcurrentHashMap`, `CopyOnWriteArrayList`, `EnumMap` and `EnumSet` fields entirely (it built a `LinkedHashMap`/`ArrayList` that did not fit the field type) and shared `ArrayDeque` instead of copying it — collections are now copied into the same kind (`PriorityQueue`, `TreeSet`, `TreeMap` keep their comparator).
- `S2Copier.to(Record.class)` failed with "Failed to instantiate" — records are now created with the canonical constructor. Passing a record instance as the target, which silently did nothing, now throws `IllegalArgumentException`.
- `S2ThreadUtil`: logged an initialization ERROR on Java 19/20 (virtual threads in preview) — now treated as unsupported. Platform threads are named `s2-util-N`.
- `S2Util.getValue` could not read public methods of JDK classes (`String.length`, `BigDecimal.scale`, ...), returning `null` with an ERROR log — public members of public classes are now read without changing access. Inaccessible members are reported once at WARN.
- `S2Cache.getFields` threw `InaccessibleObjectException` for JDK classes (modules not open). `S2Cache.resolve` checked the value type only when DEBUG logging was on (now always); exception messages are in English.
- `S2Util.getValue` could not read Lombok's `getIsXxx()` for a `Boolean isXxx` field or a field whose name looks like a getter (`is3d`), always returning `null`. `getValueAll` no longer lists static getters as properties.
- `S2Util.checkDependency` threw a Korean-only message (now English) and no longer initializes the checked class.
- `S2Jpql.limit(condition, offsetSupplier, limitSupplier)` threw `NullPointerException` when a Supplier returned `null` — that value is now left unset.
- `S2Jpql` `LikeMode` was not applied to `CharSequence` values other than `String` (e.g. `StringBuilder`).
- The `S2Template` class Javadoc example inserted the value as-is (`bind("name_cond", name, "AND m.name = ")`, an SQL injection pattern) — now uses a query parameter, with a security note.
- In user regular expressions (`REGEX`, including converted `@Pattern`), the browser read `\s`/`\S` with JS meaning (including Unicode spaces such as NBSP), judging differently from the server; the browser now evaluates them with Java meaning. `\S` inside a character class cannot be translated and is not exported to the rules JSON (`IllegalStateException`).
- GUIDE_JPQL referred to a nonexistent `LikeMode.EXACT`.
- `DATE_AFTER`/`DATE_BEFORE` always passed for `java.util.Date` (and `java.sql.Date`, `Timestamp`, `Instant`) fields.
- `DATE_AFTER`/`DATE_BEFORE` threw `ClassCastException` when comparing values of different types (e.g. a `LocalDate` field and a string).
- `<input type="datetime-local">` values (`2024-01-01T09:00`) were not compared on the server and always failed in the browser; both now compare including the time.
- A `BiPredicate` on a wildcard row (`items[].qty`) received the row instead of the root object as its second argument and always failed.
- `S2BindValidator` failed with `NotReadablePropertyException` for errors on paths the target cannot read (missing property, `null` intermediate path); they are now recorded as a `FieldError`.
- Browser mismatches: a multi-select with nothing selected (empty array) was not treated as empty, failing non-required rules; `DATE` accepted values such as `"1a240101"`.
- `TEXT_COMBINE` and `PASSWORD_ANSWR` now list their whitespace characters explicitly, so the browser no longer accepts Unicode spaces such as NBSP that the server rejects.
- `S2Util.getValue` resolved keys with dots or brackets (`"address.zip"`) in a flat Map only as nested paths and missed them; the literal key is now used when the first path segment is not in the Map.
- The rules JSON (`getRulesJson`) did not escape `<`, `>` and `&`, so a `</script>` in a label or message could end the script when the JSON was placed inside `<script>` as is (e.g. JSP); they are now escaped as `\u003c` etc. (same JSON value).
- `s2.validator.js` stopped validating on fields whose name contains a quote or backslash (CSS selector error), and blocked submission without any sign when the rules JSON was missing or invalid (a console error is now logged).
- The server `DATE` rule accepted signed values such as `"+2020101"`.
- The server did not treat Unicode spaces such as NBSP (U+00A0) and the ideographic space (U+3000) as whitespace (Java `String.trim()`), judging padded values differently from the browser; the server now uses the JavaScript `trim()` definition. Found by a differential fuzz test that feeds the same random inputs to Java and JS.
- s2-core lightweight cache (`S2OptimisticCache`, used when Caffeine is absent): when eviction overlapped with reads at capacity,
  values changed during sorting and `IllegalArgumentException: Comparison method violates its general contract!` was thrown, reaching callers of `get()`.
- A burst of distinct keys (all misses) outran eviction and the cache kept growing far past its bound. New values are now returned without caching once the cache holds twice its maximum size.
- `S2Cache.getMethodHandle` did not include the lookup type (`LookupType`) in its cache key, so whichever type was looked up first stuck
  (looking up `BOTH` first made the public-only `METHOD` lookup return a private method; the reverse made `BOTH` miss private members).
- s2-core log messages (cache engine notice, virtual thread notice) contained ANSI color codes, leaving control characters in log files and log collectors.
- Lightweight cache statistics (`-Ds2.cache.stats.enabled=true`) looked up the cache twice per call and used contended counters. They now look up once and count with `LongAdder`.
- `S2Copier.deep()`: fields of JDK value types such as `LocalDate` and `BigDecimal` were dropped instead of copied, and arrays were shared with the source. `Date` is now cloned,
  `TreeSet`/`TreeMap` keep their ordering, `LinkedHashMap` keeps insertion order, and objects with a `protected` constructor (e.g. JPA entities) are deep-copied.
- `S2Util.setValue`: the fallback that writes a field directly when there is no setter always failed (it tried to write through a field read handle). Static and final fields are not written.
- `S2Util.getPercentage`: non-terminating ratios (1/3, ...) threw `ArithmeticException`. Digits are rounded HALF_UP, and a zero denominator returns an empty string.
- `S2Util.getValueAll`: methods such as `issue()` and `getaway()` were read as properties `sue` and `away`.
- `S2StringUtil.substringByBytes`: 4-byte characters such as emoji were counted as 6 bytes and could be cut in half, returning a broken string.
- `S2StringUtil` case conversion (`toCamelCase`, `toSnakeCase`, ...) followed the system locale and produced `userİd` under Turkish.
- The JSON parser accepted non-ASCII characters such as Arabic-Indic digits and fullwidth letters as hex digits in `\u` escapes.
- `S2DateUtil` parsing read text fields such as AM/PM (`a`), month names (`MMM`) and day names (`E`) only in the default locale, so `11:30 PM` failed on a Korean JVM. English is now tried after the default locale, case-insensitively.
- `S2JsonUtil.toJson`: a field redeclared in a subclass with the same name as a superclass field produced the key twice (now only the subclass value), and `java.sql.Timestamp` lost its nanoseconds.
- Spring Boot auto-configuration: with several contexts in one JVM (test context cache, parent/child), closing the first context cleared the bundle, locale and `MessageSource` link set by another context.
  Each setting now takes the value of the most recent live context that set it, or the default when none does. Settings a context does not configure are left untouched.

## [2.1.0]

- **Korean Postposition Auto-Completion**:
  - Automatically completes Korean particles from single postposition notation (`{0|은}`, `{0|이}`, `{0|을}`, `{0|로}`) by analyzing the final consonant (batchim) of the preceding word.
  - Replaced paired slash notation (`{0|은/는}`) to eliminate pairing typos (e.g., `이/로`).

## [2.0.0] - 2026-10-02

Compared with 1.1.8. This is a **major release** that does not keep backward compatibility and contains behavior changes; read [Upgrade notes](#upgrade-notes) before upgrading.

### ⚠️ Compatibility

- **`s2-support` 1.x is not compatible with `s2-core` 2.0.0.** `S2AutoConfiguration` in `s2-support` 1.1.3 calls the removed
  `S2LogManager.touch()`, so a Spring Boot application fails at startup with
  `NoSuchMethodError: 'void io.github.devers2.s2util.log.S2LogManager.touch()'`. Move to `s2-kit` 1.0.0, the new name of `s2-support`. `S2JsonUtil`
  was removed from `s2-support`; use `io.github.devers2.s2util.json.S2JsonUtil` in `s2-core`.
- **Removed public API** (compared with the 1.1.8 artifacts):
  - `S2LogManager.touch()`
  - `DefaultS2Logger.printWarningBannerOnce()`, `DefaultS2Logger.markAdapterConfigured()` (the warning banner and its thread were removed)
  - `io.github.devers2.s2util.validation.annotation.CheckReturnValue` (replaced by Error Prone's `@CheckReturnValue`)
  - `message(Locale, String)` → replaced by `message(String, Locale)` (template first, like `message(String)`); `.ko()`
    and `.en()` are unchanged
- **The global validator registry and `S2ValidatorFactory` are removed.** `S2BindValidator.context(key, supplier)` and
  the whole `S2ValidatorFactory` class (`getOrRegister`, `getValidator`, `getRulesJson(key, locale)`,
  `getRulesJson(validator, locale)`) no longer exist. A key was bound to the first validator built for it, so rule sets
  that differed by role were silently shared, and caching saved only ~0.5µs per request (the rules JSON for the GET
  form, ~15µs, was never cached). Use `S2BindValidator.bind(validator)` with Spring, and `validator.getRulesJson(locale)`
  to export rules without Spring; see Upgrade notes.

### Changed (behavior)

- **Whitespace**: built-in rules judge string values (and cross-field target values) after trimming leading/trailing
  whitespace, matching the browser. Only the judgment changes; the stored value is not modified. Custom lambdas still
  receive the raw value.
- **Numbers**: `MIN_VALUE`/`MAX_VALUE` accept only plain decimal notation on both server and client. `"1,000"`, `"25abc"`,
  `"25d"`, `"NaN"` are invalid (the browser previously read `"1,000"` as `1`).
- **Regex**: the browser always evaluates regex rules as a full match (`^(?:…)$`), like Java `matcher.matches()`. Patterns
  with a one-sided anchor (`^\d+`) or an anchor on a single alternative (`^a|b$`) no longer partially match.
- **`ASSERT_TRUE` / `ASSERT_FALSE`**: an empty value is now judged instead of skipped, so an unchecked required consent
  checkbox is rejected. `"true"`/`"on"` and `"false"`/`"off"`/`""` strings are recognized.
- **Custom lambdas**: skipped when the value is empty (no `NullPointerException`); add `.includeEmpty()` to run them on
  empty values. Exceptions thrown inside a lambda are wrapped in `S2RuleExecutionException` (see below).
- **`PASSWORD`**: 8–64 characters with at least one letter, one digit, and one ASCII special character (was 9–32
  characters with the special characters `!@#$%^&*` only).
- **`JUMIN`**: the check digit is **not verified by default**. Since October 2020, any newly issued or changed number gets
  random digits regardless of birth date, so the check digit rejected valid numbers. Use `.rule(S2RuleType.JUMIN, true)`
  to verify the legacy check digit for people born before October 2020.
- **`DATE`**: no longer rejects dates older than "current year − 100" (e.g. birth dates of people over 100). Accepts
  `java.util.Date` / `java.sql.Date` (previously always invalid).
- **`MIN_BYTE` / `MAX_BYTE`**: count UTF-8 bytes regardless of the platform charset (Java 17 on Korean Windows used MS949).
- **Rule criteria are validated at creation**: `MIN_VALUE`/`MAX_VALUE` require a finite number (NaN/Infinity/`"abc"` throw
  `IllegalArgumentException`); length and byte rules require an integer
  (surrounding whitespace is ignored at both creation and validation, like the browser).
- **Cross-field messages** (`EQUALS_FIELD`, `DATE_AFTER`, `DATE_BEFORE`) show the target field's label instead of its
  internal name when the target is declared in the same validator.
- **Exception mode**: validation failures throw `S2ValidationException` (with `getFieldName()` / `getErrorCode()`), and
  errors inside custom rules throw `S2RuleExecutionException` (the original exception only via `getCause()`, not in the
  message). Both extend `S2RuntimeException`, so existing `catch (S2RuntimeException e)` code keeps working.
- **Messages**:
  - Korean particles are no longer dropped for words whose final consonant cannot be determined (Latin letters, symbols):
    `[documentId]은(는) 필수 입력 항목입니다.` instead of `[documentId] 필수 입력 항목입니다.`
  - `ASSERT_TRUE`: "{0|을} 선택(동의)해야 합니다." / "{0} must be checked." (was "must be true");
    `ASSERT_FALSE`: "{0|은} 선택할 수 없습니다." / "{0} must not be checked."
  - A relative cross-field target in wildcard rows (`items[].end` → `"start"`) shows the label (`시작일`), not `start`.
  - The circular reference error uses the bundle key `valid.err.circular` (was `ERR_CIRCULAR_REFERENCE`) and is
    localized ("Circular reference detected at {0}."); it was Korean-only.
- **NESTED/EACH and outer fields**: cross-field targets and `when` conditions inside NESTED/EACH sub-validators and
  wildcard rows are looked up in the current object, then in each outer object up to the root (the browser uses the same
  order). Previously a sub-validator could not see outer fields, so e.g. `items[].end DATE_AFTER "globalStart"` inside
  EACH or `when("globalType", "X")` inside NESTED was silently skipped. Target labels are resolved the same way
  ("…전체 시작일보다" instead of "…globalStart보다").
- **Index gaps**: `null` elements in wildcard/EACH collections (e.g. rows 0 and 2 submitted, row 1 deleted) are not
  validated as rows, matching the browser.
- **Conditions**: a blank string counts as empty, like an empty form field in the browser (`when(field, null)`).
- **Server-only notice**: `getRulesJson()` logs an `INFO` notice once per definition site when a field has custom
  lambda rules, which are not exported to the browser (previously they were dropped silently).
- **Nesting depth**: `NESTED`/`EACH` stop at depth 64 and report `valid.err.maxdepth` instead of risking a
  `StackOverflowError`.
- **`check(value, label)`**: exceptions report the label as the field name (was the internal key `"value"`).
- **`EMAIL`**: top-level domains of 2–63 letters are accepted (was 2–6, rejecting e.g. `.technology`); empty labels
  (`b..com`) and labels starting/ending with `-` are rejected.
- **Browser, hidden fields**: the 1px anchor also works for wildcard rows, for fields inside `display:none` containers
  (closed tabs/accordions; the anchor is placed after the outermost hidden container), uses one anchor per radio/checkbox
  group, exposes the message via `aria-label` instead of `aria-hidden`, and no longer treats rendered `position:fixed`
  fields as hidden.
- **Rules JSON format**: `getRulesJson()` returns `{"schemaVersion":1,"fields":[…]}` instead of a bare array.
  `s2.validator.js` accepts both, and warns once in the console when `schemaVersion` is newer than the script (server and
  browser script from different releases). If you parse the JSON yourself, read `fields`.
- **Client export**: `getRulesJson()` throws `IllegalStateException` if a `REGEX` rule uses Java-only syntax (`(?i)`,
  possessive quantifiers, atomic groups, `\p{…}`, `\A`/`\z`, `\Q…\E`, class intersection, …). Server-only validators are
  not affected.
- **Locale**: validators no longer snapshot the default locale at creation. `S2Validator.setDefaultLocale(null)` resets to
  the JVM default (was ignored).
- **Logging**: `System.out`/`System.err` are no longer replaced and no banner thread is started. The SLF4J bridge
  resolves methods once on the `org.slf4j.Logger` interface and calls them through bound `MethodHandle`s instead of
  `Method.invoke` on every log call; without SLF4J on the class path the built-in logger is used as before.

### Added

- Browser: form-free validation `S2Validator.check(rules, data)` (nested or flat data, judged like the server) and live
  validation (`data-s2-live="blur"|"input"`, `S2Validator.setLiveMode`). Live validation never moves focus and uses the
  renderer hook `showField` (implemented by `classRenderer`). Form validation shares the same judgment engine.
- Spring Boot auto-configuration: with s2-validator on the classpath, message keys are looked up in Spring's
  `MessageSource` first (override validation messages in `messages.properties`), and `s2.validator.bundle`,
  `s2.validator.default-locale`, `s2.validator.use-message-source` and `s2.validator.enabled` are supported. Spring Boot
  is a compile-only dependency, so applications without Spring are unaffected.
- `S2Validator.setMessageResolver(S2MessageResolver)`: plug in a message source (a database, for example) consulted
  before the validation bundle.
- `s2-core`: dependency-free lightweight JSON utility `io.github.devers2.s2util.json.S2JsonUtil` (`toJson`, `parse`,
  `parseObject`, `parseArray`, `fromJson`, `fromJsonList`, `convert`) and `S2JsonException`. Strict standard JSON by default,
  with relaxed syntax through `Feature`. Trailing content, deep nesting (512) and malformed or overlong (1,000 characters) numbers are rejected with the
  position; unsupported types, circular references, NaN and lossy number conversions throw (never `null` or broken JSON).
  `Feature.JSON5` accepts the published JSON5 standard for hand-written files.
  The supported types are listed in the class Javadoc; use Jackson for anything beyond them. Replaces the class of the same
  name in `s2-support`. Immutable value objects without a no-arg constructor are created through their constructor by
  parameter name, and Hibernate/Spring AOP proxies are written from their real object (never from their empty proxy fields).
- `S2Validator.fromJson(json)`: builds a validator from rules JSON (the `getRulesJson()` shape plus the definition keys
  `messages` and `key`), so rules can live in a database or configuration and change without a redeploy. Unknown keys,
  rule types or operators, bad criteria and unsupported `schemaVersion` fail with `IllegalArgumentException` naming the
  JSON path. Hand-written rule files can use JSON5 with `fromJson(json, Feature.JSON5)`.
- Condition operators `S2Operator`: `when(field, operator, value)` / `and(...)` support `NE`, `GT`/`GTE`/`LT`/`LTE` (numeric),
  `IN`/`NOT_IN` and `EMPTY`/`NOT_EMPTY`, judged the same on the server and in the browser. `when(field, value)` stays
  equality (`EQ`). Conditions in the rules JSON carry `"op"` only when it is not `EQ`.
- `BIZRNO` check digit: `.rule(S2RuleType.BIZRNO, true)` also verifies the 10th (check) digit, on the server and in the
  browser. The default `.rule(S2RuleType.BIZRNO)` still checks the format only.
- `S2Validator.resetAll()`, `resetDefaultLocale()`, `resetValidationBundle()`,
  `S2ResourceBundle.resetDefaultBasename()` for resetting global state (e.g. in tests).
- `S2BindValidator.bind(validator)`: bind a validator instance for `validate(target, bindingResult)` and `getRulesJson()`.
- `S2Validator.getRulesJson()` / `getRulesJson(locale)`: export the validator's rules as JSON for the browser (replaces
  `S2ValidatorFactory.getRulesJson(validator, locale)`).
- `.includeEmpty()` modifier for custom lambda rules.
- `.message(template)`: a default message for every language without a language-specific one. Lookup order: bundle key →
  request language → default message → default locale's language → built-in.
- `S2ValidationException`, `S2RuleExecutionException`.
- Browser: `S2Validator.setRenderer({ show, clear, clearField })` to draw errors the application's way instead of native
  bubbles, and `S2Validator.classRenderer()` (adds `is-invalid`, writes messages into `[data-s2-error-for]`, focuses the
  first error).
- Browser: `S2Validator.reindex(form, collection)` renumbers row indices to `0..n-1` after a row is deleted (explicit
  call only; never automatic).
- Browser: a 1px anchor next to hidden/non-rendered fields without a `{field}_error` proxy, so the native message is shown.

### Fixed

- The rules JSON exports enum condition values and criteria by `name()` instead of `toString()`. The server compares by
  `name()`, so an enum overriding `toString()` was judged differently in the browser. Rules JSON is now written with
  `S2JsonUtil`.
- Browser: a condition such as `when("hobbies", "a")` was not satisfied when several boxes of a checkbox group were
  checked (the values were joined into `"a,b"`); it now means "contains", as on the server. The server treats an empty
  collection as empty, like an unchecked group in the browser.
- Wildcard rows report rule execution errors with the concrete path (`items[1].qty`).
- `field(Object)` without a label no longer throws `ClassCastException` for non-String keys.
- The common executor is recreated after shutdown.
- `S2DateUtil.dateFormat` logs a value it cannot read as a date at debug level instead of printing it to `System.err`
  (it still returns the original value).
- `S2ValidationError` compares its `errorArgs` array by content, not by reference (`equals`/`hashCode`/`toString`), so
  equal errors are equal and deduplicate in a `Set`.
- License files in the jars: `s2-jpa` now ships `LICENSE-EPL-2.0` and `LICENSE-EDL-1.0` for Jakarta Persistence (its
  NOTICE names both licenses); `s2-validator` no longer lists license files it does not have, and its NOTICE names Spring
  Boot.

### Upgrade notes

1. Replace `s2-support` with `s2-kit` 1.0.0 and upgrade it together with `s2-core` (see Compatibility).
2. Replace the registry with `S2BindValidator.bind(...)`. Both the GET form and the POST handler keep using the same rule
   definition, so they still apply identical rules:
   ```java
   // Before
   S2BindValidator.context("signup", this::signupRules).getRulesJson();    // GET
   S2BindValidator.context("signup", this::signupRules).validate(cmd, r);  // POST
   // After
   S2BindValidator.bind(signupRules()).getRulesJson();    // GET
   S2BindValidator.bind(signupRules()).validate(cmd, r);  // POST
   ```
   Keep the validator in a field or Spring bean (`S2BindValidator.bind(signupValidator)`) only if building the rules is
   itself expensive. Without Spring, replace `S2ValidatorFactory.getRulesJson(validator, locale)` with
   `validator.getRulesJson(locale)`.
3. If you copied `s2.validator.js` into your application, replace the copy (or serve it from the jar at
   `/s2-util/js/s2.validator.js`); the browser behavior above lives in that file.
4. To keep the previous `PASSWORD` policy, use
   `.rule(S2RuleType.REGEX, "^(?=.*[0-9])(?=.*[!@#$%^&*])(?=.*[a-zA-Z]).{9,32}$")`.
5. To keep the previous `JUMIN` check digit verification, use `.rule(S2RuleType.JUMIN, true)`.
6. Custom lambdas that must run on empty values (e.g. "one of two fields is required") need `.includeEmpty()`.
7. If exception-mode failures are handled as `S2RuntimeException`, consider handling `S2ValidationException`
   (input error → 400) and `S2RuleExecutionException` (bug → 500) separately.
8. Swap the arguments of `.message(Locale, "…")` to `.message("…", Locale)`.
9. If your server code or scripts parse the rules JSON directly, read the `fields` array instead of a top-level array.

## s2-validator-plugin [2.1.0]

- **Nested DTOs**: DTOs declared inside another type (a `record Form` in a controller, a static nested class) are
  checked. `Form` in the same file, `Join.Form`, `import ...Join.Form` and `S2Validator.of(form)` are all found;
  before, the check was skipped with "DTO 소스를 찾을 수 없어 검증을 건너뜁니다". A DTO's fields are its own fields,
  record components and superclass fields only (before, the fields of every type in the file were mixed, so an outer
  class's field name passed).
- **Paths**: `address.city`, `items[0].name`, `products[].price` and `byCode[A1].qty` are checked part by part,
  following the declared types into nested objects and the elements of arrays, collections and map values, and
  stopping where the sources cannot tell the type (`Map`, type variables, JDK types). Before, only the first part
  (`address`, `items`) was checked, so a typo later in the path (`address.ctiy`) passed. An error names the missing
  part and the class it was looked up in.
- **Error lines**: in a chain written over several lines, field and criterion errors point at the line of the
  `.field(...)` or `.rule(...)` call instead of the start of the chain.

## s2-validator-plugin [2.0.0] - 2026-10-02

- **Configuration cache**: `checkS2Validators` no longer calls `getProject()` at execution time and works with
  `--configuration-cache`.
- **Binding check**: warns when `S2BindValidator.bind(...)` is neither validated nor exported (`validate`/`getRulesJson`);
  the checks for the removed `context`/`getOrRegister`/`getValidator` are gone.
- **Record DTOs**: record components are recognized as fields; sources are parsed at the Java 17 language level.
- **Target DTO inference**: `S2Validator.of(dto)` without a type argument is now checked, using the argument's declared
  type (parameter, local variable, field, `var`, `new`, cast); previously it was silently skipped. JDK types (`Map`, ...)
  are skipped, and a class without source is reported once.
- **Incremental build & build cache**: `checkS2Validators` is a `@CacheableTask` with the `src/main/java` trees of all
  projects as inputs and `build/s2-validator/checkS2Validators.txt` as output, so unchanged sources are not re-parsed on
  every compile.
- **Rule criterion and condition value check**: literal criteria that do not fit the rule (`.rule(MAX_LENGTH, "abc")`, a
  missing criterion, a string for `NESTED`, `when(f, GT, "abc")`, ...) fail the build, as do mistakes the runtime gets
  silently wrong: an invalid `REGEX`, a value for a rule that takes none, and a bad `JUMIN`/`BIZRNO` switch. A comparison
  field missing from the DTO is a warning. This provides compile-time safety instead of per-rule methods.
