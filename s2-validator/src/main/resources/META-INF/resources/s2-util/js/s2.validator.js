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

/**
 * Initializes automatic S2Validator binding.
 * <p>
 * Listens for document-level submit events and automatically validates forms
 * with the data-s2-rules attribute. Automatically executed when the library loads,
 * so no manual invocation is required.
 * </p>
 *
 * <p>
 * <b>[한국어 설명]</b>
 * </p>
 * S2Validator 자동 바인딩 초기화.
 * <p>
 * document 레벨에서 제출(submit) 이벤트를 감지하여, data-s2-rules 속성이 정의된
 * 폼에 대해 자동으로 검증을 수행합니다. 라이브러리 로드 시 기본적으로 자동 실행되므로,
 * 별도로 호출할 필요가 없습니다.
 * </p>
 *
 * @function initS2Validator
 * @example
 * // ⚠️ Both forms below assume the consuming app hasn't disabled/overridden its framework's
 * // default "serve static files from classpath:/META-INF/resources/" behavior (e.g. Spring
 * // Boot's default static resource handling) — that's what actually serves this file.
 * // ⚠️ 아래 두 방식 모두, 소비 프로젝트가 프레임워크의 기본 "classpath:/META-INF/resources/
 * // 정적 파일 서빙"(예: Spring Boot 기본 정적 리소스 핸들링)을 끄거나 오버라이드하지 않았다는
 * // 전제가 있습니다 — 이 파일이 실제로 서빙되는 것도 그 기본 동작 덕분입니다.
 * //
 * // Import only - absolute path. Only works if the app is deployed at the server ROOT
 * // context path ("/"); breaks under any other context path (e.g. "/app").
 * // 임포트만 하면 되지만 절대경로라서, 앱이 서버 루트 컨텍스트 경로("/")로 배포된 경우에만
 * // 동작한다. "/app"처럼 컨텍스트 경로가 있으면 깨진다.
 * import '/s2-util/js/s2.validator.js';
 *
 * // With Thymeleaf (recommended) - @{...} resolves the actual context path at render time,
 * // so this works regardless of the deployment's context path.
 * // With Thymeleaf (권장) - @{...}가 렌더링 시점에 실제 컨텍스트 경로를 채워주므로,
 * // 배포 컨텍스트 경로와 무관하게 항상 동작한다.
 * const contextPath = \/*[[@{/}]]*\/ '';
 * import(`${contextPath.endsWith('/') ? contextPath : contextPath + '/'}s2-util/js/s2.validator.js`);
 *
 * <form id="myForm" th:data-s2-rules="${rules}">
 *   ...
 * </form>
 */
export const initS2Validator = () => {
  if (typeof document === 'undefined' || isS2ValidatorInitialized) return;

  // 네이티브 제약(required, pattern, type="email" 등)이 하나라도 걸려 있으면, 브라우저가 submit
  // 이벤트 자체를 발생시키지 않고(스펙상 "제약 조건 대화형 검증" 단계에서 자체 차단) 자체 기본
  // 메시지만 띄운 뒤 끝나버린다. 그러면 아래 submit 리스너가 아예 실행되지 않아 S2Validator의
  // 커스텀 메시지는커녕 같은 폼의 다른 필드 검증까지 통째로 건너뛰게 된다. data-s2-rules가 붙은
  // 폼은 noValidate를 강제하여 네이티브 검증이 끼어들지 못하게 하고, 이 라이브러리가 검증을 전담한
  // 뒤 setCustomValidity()+reportValidity()로 동일한 네이티브 UI를 그대로 활용한다. |
  // If a field carries any native constraint (required, pattern, type="email", ...), the browser
  // blocks the submit event entirely during its own "interactively validate the constraints" step
  // and shows only its own default message — so the submit listener below never runs at all,
  // silently skipping validation for every other field in the form too, not just that one. Forms
  // with data-s2-rules get noValidate forced on so native validation can never intercept; this
  // library then owns validation end-to-end while still reusing the same native UI via
  // setCustomValidity()+reportValidity().
  const turnedOff = new WeakSet(); // 여기서 네이티브 검증을 끈 폼(처음부터 novalidate 인 폼은 제외)
  const disableNativeValidation = (form) => {
    if (form instanceof HTMLFormElement && !formMember(form, 'noValidate')) {
      setNoValidate(form, true);
      turnedOff.add(form);
    }
  };
  // data-s2-rules 를 뗀 폼은 더 검증하지 않으므로 네이티브 검증을 되돌린다(아무 검증 없이 제출되지 않게)
  const restoreNativeValidation = (form) => {
    if (turnedOff.delete(form)) setNoValidate(form, false);
  };

  // 페이지 로드 시점에 이미 존재하는 폼 처리
  document.querySelectorAll('form[data-s2-rules]').forEach(disableNativeValidation);

  // 이후 동적으로 추가되거나(SPA/AJAX) data-s2-rules 속성이 나중에 붙는 폼까지 확실하게 커버함.
  // "사용자가 제출 전 필드를 먼저 포커스한다"처럼 상호작용 타이밍에 기대는 방식은, 필드를 한 번도
  // 건드리지 않고 곧장 제출 버튼만 누르는 극단적인 경우 놓칠 수 있어 채택하지 않는다. 대신
  // MutationObserver로 DOM 삽입/속성 변경 시점에 직접, 확정적으로 처리한다. | Also reliably covers
  // forms added dynamically (SPA/AJAX) or that get data-s2-rules set later. A timing-based
  // approach (e.g. "the user focuses a field before submitting") can miss the case where the user
  // never touches any field and goes straight for the submit button, so a MutationObserver is used
  // instead to react deterministically to DOM insertion / attribute changes.
  const scanAndDisable = (root) => {
    if (isRulesForm(root)) disableNativeValidation(root);
    queryAll(root, 'form[data-s2-rules]').forEach(disableNativeValidation);
  };

  const observer = new MutationObserver((mutations) => {
    for (const mutation of mutations) {
      if (mutation.type === 'childList') {
        mutation.addedNodes.forEach((node) => {
          if (node instanceof Element) scanAndDisable(node);
        });
      } else if (mutation.type === 'attributes' && mutation.target instanceof HTMLFormElement) {
        if (isRulesForm(mutation.target)) disableNativeValidation(mutation.target);
        else restoreNativeValidation(mutation.target);
      }
    }
  });
  observer.observe(document.documentElement, {
    childList: true,
    subtree: true,
    attributes: true,
    attributeFilter: ['data-s2-rules']
  });

  // 폼의 처리기가 이번 제출에서 한 일을 아래에서 알 수 있게, 처리기보다 먼저 지난 상태를 적어 둔다
  const runsBefore = new WeakMap();
  const resetWhileSubmitting = new WeakSet();
  document.addEventListener(
    'submit',
    (e) => {
      if (!isRulesForm(e.target)) return;
      runsBefore.set(e.target, lastRuns.get(e.target));
      resetWhileSubmitting.delete(e.target);
    },
    true
  );

  document.addEventListener('submit', (e) => {
    const form = e.target;

    // 선택자에 매칭되는 폼인 경우 자동 검증 수행
    if (isRulesForm(form)) {
      // 제출 버튼에 formnovalidate 가 있으면 검증하지 않는다(HTML 표준과 같음) — 단계 이동, 목록 행 더하기·빼기처럼 입력을
      // 서버로 보내 화면만 다시 그리는 버튼 | A submitter with formnovalidate skips validation (same as HTML) — e.g. step
      // navigation or add/remove-row buttons that only re-render the form on the server
      if (e.submitter && e.submitter.hasAttribute('formnovalidate')) return;
      // 처리기가 직접 보내고(preventDefault) 폼을 비웠다. 지금 검증하면 잘 보낸 사용자에게 "필수 입력" 오류가 뜬다
      if (e.defaultPrevented && resetWhileSubmitting.has(form)) return;
      let errors;
      try {
        // 처리기가 이 폼의 규칙으로 이미 validate() 를 불렀으면 그 추가 데이터로 판정하고, 결과가 같으면 다시 표시하지 않는다
        // (알림창을 띄우는 렌더러가 두 번 뜬다)
        const last = lastRuns.get(form);
        const run = last && last !== runsBefore.get(form) && !last.rulesSource ? last : null;
        const additionalData = run ? run.additionalData : undefined;
        errors = run && run.errors ? judgeForm(form, readRules(form), e.submitter, additionalData) : null;
        if (!errors || JSON.stringify(errors) !== JSON.stringify(run.errors)) {
          // 누른 버튼의 name·value 도 함께 전송되므로 넘긴다
          errors = S2Validator.validate(form, undefined, additionalData, e.submitter);
        }
      } catch (err) {
        // 검증 중 예상하지 못한 오류가 나도 검증 없이 제출되지 않게 막는다(fail-closed) — 이전에는 예외가 그대로 나가
        // preventDefault 가 불리지 않아 폼이 제출됐다
        console.error('[S2Validator] 검증 중 오류가 나서 제출을 막았습니다. | Submission blocked: validation failed with an error.', err);
        e.preventDefault();
        reportSystemError(form, e.submitter);
        return;
      }

      // 검증 에러가 존재할 경우 전송 중단
      if (Object.keys(errors).length > 0) {
        e.preventDefault();
      }
    }
  });

  // noValidate 가 아닌 폼(규칙을 validate() 에 직접 넘기는 폼)은 지난 검증의 오류가 남아 있으면 브라우저가 submit 이벤트를 막아
  // 다시 검증할 기회가 없다. 제출 버튼을 누를 때(Enter 제출도 버튼 click 이 먼저 난다) 이 라이브러리가 건 오류를 먼저 지운다
  document.addEventListener(
    'click',
    (e) => {
      const button = e.target && typeof e.target.closest === 'function' ? e.target.closest('button, input') : null;
      if (!button || (button.type !== 'submit' && button.type !== 'image')) return;
      if (button.form && !formMember(button.form, 'noValidate')) clearNativeErrors(button.form);
    },
    true
  );

  // 폼을 처음 값으로 되돌리면 지난 검증의 오류도 지운다. 이 라이브러리가 표시한 적 없으면 서버가 그려 준 오류일 수 있어 그대로 둔다
  // (처음 값이 그 오류를 낸 값이다)
  document.addEventListener('reset', (e) => {
    const form = e.target;
    if (e.defaultPrevented || !(form instanceof HTMLFormElement)) return;
    resetWhileSubmitting.add(form);
    lastRuns.delete(form); // 새로 쓰는 폼을 지난 추가 데이터로 판정하지 않게
    // 초기화 버튼을 누르느라 벗어난 칸의 검사는 버린다. 버튼을 뗀 뒤에 하면 막 비운 칸에 "필수 입력" 이 뜬다
    heldChecks.forEach((el) => {
      if (el.form === form) heldChecks.delete(el);
    });
    if (liveInvalid(form).size === 0) return;
    clearErrors(form);
    liveInvalid(form).clear();
  });

  // Live validation (opt-in: data-s2-live or setLiveMode) | 실시간 검증 (선택: data-s2-live 또는 setLiveMode)
  document.addEventListener('focusout', onLiveEvent);
  document.addEventListener('change', onLiveEvent);
  document.addEventListener('input', onLiveEvent);

  // 첫 검증 전에 고친 칸의 오류(서버가 그려 준 것) 지우기. capture 로 먼저 받아, 같은 이벤트에 실시간 검증이나 애플리케이션이 띄우는 오류는 남긴다
  document.addEventListener('change', onEditBeforeValidation, true);
  document.addEventListener('input', onEditBeforeValidation, true);
  document.addEventListener('pointerdown', onFormTouch, true);
  document.addEventListener('keydown', onFormTouch, true);

  // 마우스를 누르고 있는 동안의 실시간 검증 미루기
  document.addEventListener('mousedown', holdLiveChecks, true);
  document.addEventListener('mouseup', releaseLiveChecks, true);

  isS2ValidatorInitialized = true;
};

/**
 * Client-side validation library.
 * <p>
 * Validates form fields based on JSON rules received from the server.
 * Provides comprehensive validation support for various data types and formats.
 * </p>
 *
 * <p>
 * <b>[한국어 설명]</b>
 * </p>
 * 클라이언트 측 유효성 검증 라이브러리.
 * <p>
 * 서버에서 받은 JSON 규칙을 기반으로 폼 필드를 검증합니다.
 * 다양한 데이터 타입과 형식에 대한 포괄적인 검증 기능을 제공합니다.
 * </p>
 *
 * @module S2Validator
 */
export const S2Validator = {
  /**
   * Validates the entire form and returns an error object.
   * <p>
   * Can validate based on JSON rules received from the server, or can be used
   * for form validation by passing rule objects directly without server JSON.
   * Integrates with browser's native validation UI via HTML5 Constraint Validation API.
   * </p>
   *
   * <p>
   * <b>[한국어 설명]</b>
   * </p>
   * 전체 폼을 검증하고 에러 객체를 반환합니다.
   * <p>
   * 서버에서 받은 JSON 규칙을 기반으로 검증할 수 있으며, 서버 JSON 없이도 직접 규칙 객체를
   * 전달하여 폼 검증 용도로 사용할 수 있습니다. HTML5 Constraint Validation API를 통해
   * 브라우저의 기본 검증 UI와 통합됩니다.
   * </p>
   *
   * <h3>Supported RuleTypes (지원되는 규칙 타입)</h3>
   * <ul>
   * <li><b>REQUIRED:</b> Required field | 필수 입력</li>
   * <li><b>LENGTH:</b> Exact length | 정확한 길이</li>
   * <li><b>MIN_LENGTH:</b> Minimum length | 최소 길이</li>
   * <li><b>MAX_LENGTH:</b> Maximum length | 최대 길이</li>
   * <li><b>MIN_BYTE:</b> Minimum byte size | 최소 바이트</li>
   * <li><b>MAX_BYTE:</b> Maximum byte size | 최대 바이트</li>
   * <li><b>MIN_VALUE:</b> Minimum value (numeric) | 최소 값 (숫자)</li>
   * <li><b>MAX_VALUE:</b> Maximum value (numeric) | 최대 값 (숫자)</li>
   * <li><b>REGEX:</b> Regular expression (value: regex string) | 정규식 (value: regex 문자열)</li>
   * <li><b>NUMBER:</b> Numeric format | 숫자 형식</li>
   * <li><b>TEXT_INTACT:</b> Text as-is | 텍스트 그대로</li>
   * <li><b>TEXT_COMBINE:</b> Combined text | 텍스트 결합</li>
   * <li><b>MPHONE_NO:</b> Mobile phone number | 휴대폰 번호</li>
   * <li><b>TEL_NO:</b> Telephone number | 전화번호</li>
   * <li><b>INTERNATIONAL_TEL_NO:</b> International telephone number | 국제 전화번호</li>
   * <li><b>EMAIL:</b> Email address | 이메일</li>
   * <li><b>ZIP:</b> Postal code | 우편번호</li>
   * <li><b>LOGIN_ID:</b> Login identifier | 로그인 ID</li>
   * <li><b>PASSWORD:</b> Password | 비밀번호</li>
   * <li><b>PASSWORD_ANSWR:</b> Password answer | 비밀번호 답변</li>
   * <li><b>BIZRNO:</b> Business registration number | 사업자 번호</li>
   * <li><b>NWINO:</b> Workplace management number | 사업장관리번호</li>
   * <li><b>JUMIN:</b> Resident registration number | 주민번호</li>
   * <li><b>DATE:</b> Date format | 날짜 형식</li>
   * <li><b>DATE_AFTER:</b> Date after (value: target field name) | 날짜 이후 (value: targetField 이름)</li>
   * <li><b>DATE_BEFORE:</b> Date before (value: target field name) | 날짜 이전 (value: targetField 이름)</li>
   * <li><b>EQUALS_FIELD:</b> Field equality (value: target field name) | 필드 동등 (value: targetField 이름)</li>
   * <li><b>NESTED:</b> Nested object validation (nestedRules: field rules) | 중첩 객체 검증 (nestedRules: 하위 필드 규칙)</li>
   * <li><b>EACH:</b> List/array element iteration validation (nestedRules: field rules) | 리스트/배열 요소 반복 검증 (nestedRules: 하위 필드 규칙)</li>
   * </ul>
   * <p>
   * Format rules (NUMBER to NWINO except DATE and JUMIN) are judged by the <code>regex</code> the server puts in the rules;
   * rules written by hand need it too, and without it every value fails.
   * <br>
   * 형식 규칙(DATE·JUMIN 을 뺀 NUMBER ~ NWINO)은 서버가 규칙에 넣어 준 <code>regex</code>로 판정합니다. 손으로 쓴 규칙에도 넣어야 하며, 없으면 모든
   * 값이 실패합니다.
   * </p>
   *
   * <h3>JSON Structure Example (JSON 구조 예시)</h3>
   * <pre>
   * [
   *   {
   *     "name": "userId",
   *     "label": "아이디",
   *     "rules": [
   *       { "type": "REQUIRED", "value": null, "regex": null, "message": "아이디는 필수입니다." },
   *       { "type": "MIN_LENGTH", "value": 5, "regex": null, "message": "최소 5자 이상 입력하세요." }
   *     ]
   *   },
   *   {
   *     "name": "password",
   *     "label": "비밀번호",
   *     "rules": [
   *       { "type": "PASSWORD", "value": null, "regex": "^(?=.*\\d)(?=.*[a-zA-Z]).{8,}$", "message": "비밀번호 형식이 올바르지 않습니다." },
   *       { "type": "EQUALS_FIELD", "value": "confirmPassword", "regex": null, "message": "비밀번호가 일치하지 않습니다." }
   *     ]
   *   }
   * ]
   * </pre>
   *
   * <p>
   * <b>Note:</b> validationRules can be passed as rulesSource argument or set on the form/child element.
   * </p>
   * <p>
   * <b>참고:</b> validationRules 은 JSON 구조로 rulesSource 인자로 넘겨주거나 폼 또는 하위 엘리먼트에 설정할 수 있습니다.
   * </p>
   * <pre>
   * &lt;form id="saveForm" th:data-s2-rules="${validationRules}"&gt; ... &lt;/form&gt;
   * </pre>
   * <p>
   * <b>Proxy Error Element: (프록시 에러 엘리먼트)</b><br>
   * If validation fails for a hidden field or a field where browser tooltips cannot be shown,
   * you can provide a proxy element with the name <code>"{fieldName}_error"</code> to display the error
   * at the exact UI location you want. This is useful for file uploads or custom UI widgets
   * where the actual input is hidden.
   * <br>
   * 히든 필드나 브라우저 툴팁을 표시할 수 없는 필드의 경우, <code>"{fieldName}_error"</code> 라는 이름의
   * 프록시 엘리먼트를 두어 원하는 화면 위치에 에러를 정확하게 표시할 수 있습니다.
   * 파일 업로드나 커스텀 UI 위젯 등 실제 input이 숨겨진 경우 유용합니다.
   * </p>
   * <pre>
   * &lt;!-- Example: Hidden file input with proxy error element --&gt;
   * &lt;input type="hidden" name="files" ...&gt;
   * &lt;!-- Tooltip: use a transparent input / Text: use span or div --&gt;
   * &lt;input name="files_error" style="width: 1px; opacity: 0;" /&gt;
   * </pre>
   * <p>
   * <b>Auto-Fallback for Hidden Fields: (히든 필드 자동 Fallback)</b><br>
   * If no <code>"{fieldName}_error"</code> proxy is found and no element of the field is rendered (hidden
   * input, or inside a <code>display:none</code> container), S2Validator creates one temporary 1px anchor
   * (see <code>showNativeErrors</code>) so that the browser can display a native tooltip instead of failing
   * silently. This anchor is automatically removed on the next validation or when the user interacts with the form.
   * <br>
   * <code>"{fieldName}_error"</code> 프록시가 없고 필드의 어떤 요소도 렌더링되지 않는 경우(히든 입력칸,
   * 또는 <code>display:none</code> 컨테이너 안), S2Validator가 1px 앵커 하나를 임시로 만들어
   * (<code>showNativeErrors</code> 참고) 브라우저 네이티브 툴팁이 표시되도록 합니다 (폼 먹통 방지).
   * 이 앵커는 다음 검증 시 또는 사용자 입력 시 자동으로 제거됩니다.
   * </p>
   * <p>
   * <b>Errors set by the application: (애플리케이션이 직접 건 오류)</b><br>
   * An error the application set with <code>setCustomValidity</code> ("this name is taken") is kept and returned with the
   * other errors, so the form is not submitted. It goes away when the application clears it or the user edits that field.
   * <br>
   * 애플리케이션이 <code>setCustomValidity</code>로 건 오류("이미 쓰는 이름")는 지우지 않고 다른 오류와 함께 돌려주므로 폼이 제출되지 않습니다.
   * 애플리케이션이 지우거나 사용자가 그 칸을 고치면 사라집니다.
   * </p>
   *
   * @function validate
   * @param {string|HTMLFormElement} formSource - Form element selector or HTMLFormElement object | 검증할 폼 요소의 셀렉터 또는 HTMLFormElement 객체
   * @param {string|Object} [rulesSource] - Validation rules (JSON/Object). If omitted, searches element's data-s2-rules | 검증 규칙(JSON/Object). 생략 시 엘리먼트의 data-s2-rules를 탐색
   * @param {Object} [additionalData] - Additional data for validation (priority: additionalData > DOM). Use this to validate data not present in the form DOM (e.g., file arrays). Live validation uses the same object until the next <code>validate</code> or a form reset, except for fields the user has edited since. | 검증을 위한 추가 데이터 (우선순위: additionalData > DOM). 폼 DOM에 없는 데이터(예: 파일 배열)를 검증할 때 사용합니다. 실시간 검증도 다음 <code>validate</code> 나 폼의 reset 까지 같은 객체를 쓰며, 그 뒤에 사용자가 고친 칸은 폼의 값으로 봅니다.
   * @param {HTMLElement} [submitter] - The clicked submit button; only its name and value are submitted, so conditions can refer to it. Passed automatically for <code>data-s2-rules</code> forms | 누른 제출 버튼. 그 버튼의 이름·값만 전송되므로 조건에서 참조할 수 있습니다. <code>data-s2-rules</code> 폼은 자동으로 넘깁니다
   * @returns {Object} Error object {fieldName: [errorMessages]} – empty object if valid | 에러 객체 {fieldName: [errorMessages]} – 빈 객체 시 유효
   * @example
   * // ⚠️ Absolute path. Only works if the app is deployed at the server ROOT context path
   * // ("/"); breaks under any other context path (e.g. "/app"). Also assumes the consuming
   * // app hasn't disabled/overridden its framework's default static-resource-from-JAR serving.
   * // ⚠️ 절대경로라서 앱이 서버 루트 컨텍스트 경로("/")로 배포된 경우에만 동작하며, 그 외
   * // 컨텍스트 경로(예: "/app")에서는 깨진다. 또한 프레임워크의 기본 JAR 정적 리소스 서빙을
   * // 끄거나 오버라이드하지 않았다는 전제도 필요하다.
   * import { S2Validator } from '/s2-util/js/s2.validator.js';
   *
   * // With Thymeleaf (recommended) - @{...} resolves the actual context path at render time,
   * // so this works regardless of the deployment's context path.
   * // With Thymeleaf (권장) - @{...}가 렌더링 시점에 실제 컨텍스트 경로를 채워주므로,
   * // 배포 컨텍스트 경로와 무관하게 항상 동작한다.
   * <script type="importmap" th:inline="javascript">
   *   {
   *     "imports": {
   *       "s2-validator": [[@{/s2-util/js/s2.validator.js}]]
   *     }
   *   }
   * </script>
   * <script type="module">
   *   import { S2Validator } from 's2-validator';
   *   // S2Validator 사용
   * </script>
   *
   * // 1. Basic usage (automatically searches HTML's data-s2-rules attribute)
   * // 1. 기본 사용 (HTML의 data-s2-rules 속성 자동 탐색)
   * const errors = S2Validator.validate('#myForm');
   *
   * <form id="myForm" th:data-s2-rules="${rules}">
   *   ...
   * </form>
   *
   * // 2. Passing custom rules directly
   * // 2. 커스텀 규칙을 직접 전달하는 경우
   * // Format rules such as EMAIL or ZIP need the regex, which the server's getRulesJson() fills in
   * // EMAIL·ZIP 같은 형식 규칙에는 regex 가 필요하다(서버의 getRulesJson() 은 넣어 준다)
   * const myRules = [
   *   { name: 'zip', rules: [{ type: 'ZIP', regex: '^[0-9]{5}$', message: '우편번호는 숫자 5자리입니다.' }] }
   * ];
   * const errors = S2Validator.validate('#myForm', myRules);
   *
   * // 3. With additional data (prioritizes additionalData over form fields)
   * // 3. 추가 데이터와 함께 사용 (폼 필드보다 additionalData 우선)
   * const additionalData = { 'files': myFilesArray };
   * const errors = S2Validator.validate('#myForm', rules, additionalData);
   */
  validate(formSource, rulesSource, additionalData, submitter = null) {
    const form = typeof formSource === 'string' ? document.querySelector(formSource) : formSource;
    if (!form || !(form instanceof HTMLFormElement)) {
      return { __system_error__: [systemMessage('유효한 폼 요소를 찾을 수 없습니다.', 'No valid form element was found.')] };
    }

    // 이름 → 요소 색인을 한 번만 만든다(필드마다 querySelectorAll 로 폼을 다시 훑으면 요소 수의 제곱으로 느려짐)
    const byName = elementsByName(form);
    clearErrors(form, byName);

    // HTML5 Validation 연동: 사용자가 입력을 시작하면 즉시 에러 상태를 해제
    controlsOf(form).forEach((el) => {
      if (typeof el.setCustomValidity !== 'function' || el.__s2_val_bound__) return;
      const onEdit = (type) => {
        if (isRepeatedEdit(el, type)) return;
        clearEditedField(form, el);
        recheckShownErrors(form, el.name);
      };
      // capture 로 먼저 받아, 같은 이벤트에 애플리케이션이 거는 오류(중복 확인의 "이미 쓰는 이름")는 남긴다
      el.addEventListener('input', () => onEdit('input'), true);
      el.addEventListener('change', () => onEdit('change'), true); // 라디오/체크박스 대응
      el.__s2_val_bound__ = true;
    });

    const rules = readRules(form, rulesSource);
    lastRuns.set(form, { rulesSource, additionalData, submitter, errors: null, editedFields: new Set() });
    if (!rules) {
      // 제출은 계속 막되(fail-closed) 화면에 아무 표시가 없으므로 원인을 콘솔에 남김
      console.error(
        '[S2Validator] 검증 규칙 JSON 이 없거나 올바르지 않아 제출을 막았습니다. data-s2-rules 값을 확인하세요. | ' +
          'Submission blocked: the rules JSON is missing or invalid. Check the data-s2-rules value.',
        form
      );
      reportSystemError(form, submitter);
      return {
        __system_error__: [
          systemMessage(
            '검증 규칙 데이터(JSON) 형식이 올바르지 않거나 존재하지 않습니다.',
            'The validation rules (JSON) are missing or malformed.'
          )
        ]
      };
    }

    const errors = { ...judgeForm(form, rules, submitter, additionalData) }; // 애플리케이션에 주는 값이라 일반 객체로 바꾼다
    lastRuns.get(form).errors = errors;

    // Native UI: attach the first message of each field, in validation order (anchors keep field order) | 기본 UI: 필드마다 첫 메시지를 검증 순서대로 설정 (앵커가 필드 순서를 유지)
    if (!activeRenderer) {
      showNativeErrors(form, errors, byName);
    }
    // Fields with errors are re-checked while typing in live "blur" mode | 오류가 난 필드는 실시간 "blur" 모드에서 입력 중에도 다시 검사
    form.__s2_live_invalid__ = new Set(Object.keys(errors));

    // 에러 발생 시 표시: 사용자 렌더러가 있으면 위임, 없으면 브라우저 에러 메시지 즉시 표시 (HTML5 Validation 연동)
    if (Object.keys(errors).length > 0) {
      if (activeRenderer) {
        callRenderer('show', form, errors);
      } else {
        try {
          formMember(form, 'reportValidity').call(form);
        } catch (e) {
          console.warn(
            'S2Validator: 브라우저가 에러 메시지를 표시할 수 없습니다. 비표시 필드 설정을 확인하세요.',
            e
          );
        }
      }
    }

    return errors;
  },

  /**
   * Validates plain data against rules without a form: the pure judgment used by <code>validate</code>, for
   * applications that render from state (React, Vue) or validate before sending JSON.
   * <p>
   * <code>data</code> may be nested (<code>{ name, items: [{ qty }] }</code>) or flat
   * (<code>{ 'items[0].qty': 1 }</code>); arrays of objects are rows (<code>items[0].qty</code>), other arrays are values
   * (a checkbox group). A field missing from <code>data</code> is judged as empty, like the server treats a missing key
   * (the form-based <code>validate</code> instead skips fields that are not on the page). Nothing is displayed.
   * </p>
   *
   * <p>
   * <b>[한국어 설명]</b>
   * </p>
   * 폼 없이 일반 데이터를 규칙으로 검증합니다. <code>validate</code>가 쓰는 판정 그 자체이며, 상태로 화면을 그리는 애플리케이션(React, Vue)이나
   * JSON 을 보내기 전 검증에 씁니다.
   * <p>
   * <code>data</code>는 중첩(<code>{ name, items: [{ qty }] }</code>)이거나 펼친 형태(<code>{ 'items[0].qty': 1 }</code>)일 수 있습니다. 객체 배열은
   * 행(<code>items[0].qty</code>), 그 밖의 배열은 값(체크박스 그룹)입니다. <code>data</code>에 없는 필드는 서버가 없는 키를 다루듯 빈 값으로 판정합니다
   * (폼 기반 <code>validate</code>는 화면에 없는 필드를 건너뜀). 화면에는 아무것도 표시하지 않습니다.
   * </p>
   *
   * @param {string|Object|Array} rulesSource - Rules JSON (as from the server's getRulesJson) or parsed rules | 규칙 JSON 또는 파싱한 규칙
   * @param {Object} data - Data to validate | 검증할 데이터
   * @returns {Object} Error object {fieldName: [messages]}, empty if valid | 에러 객체, 유효하면 빈 객체
   * @example
   * const errors = S2Validator.check(rules, { name: '', email: 'a@b', items: [{ qty: 0 }] });
   * // { name: ['이름은 필수 입력 항목입니다.'], email: [...], 'items[0].qty': [...] }
   */
  check(rulesSource, data) {
    const rules = parseRules(rulesSource);
    if (!rules) {
      return {
        __system_error__: [
          systemMessage(
            '검증 규칙 데이터(JSON) 형식이 올바르지 않거나 존재하지 않습니다.',
            'The validation rules (JSON) are missing or malformed.'
          )
        ]
      };
    }
    const flat = flattenData(data && typeof data === 'object' ? data : {}, bracketedKeys(rules));
    // Objects and rows that exist, including those only implied by flat keys such as 'items[0].qty' | 존재하는 객체·행 ('items[0].qty' 같은 펼친 키로만 드러나는 것 포함)
    // → 그 바로 안의 이름들
    const existing = indexParts(Object.keys(flat));
    const readField = (name, owner) => {
      // Like the server: a missing field is empty, but nothing under a missing (or null) object or row is validated | 서버처럼 없는 필드는 빈 값이지만, 없거나 null 인 객체·행 아래는 검증하지 않음
      if (owner && (flat[owner] === null || (flat[owner] === undefined && !existing.has(owner)))) {
        return { present: false };
      }
      return { present: true, value: Object.prototype.hasOwnProperty.call(flat, name) ? flat[name] : null, parts: existing.get(name) };
    };
    return { ...collectErrors(rules, flat, readField, () => existing) };
  },

  /**
   * Sets the default live validation mode for forms with <code>data-s2-rules</code> (global); a form's
   * <code>data-s2-live</code> attribute overrides it.
   * <ul>
   * <li><code>'blur'</code>: validate a field when it loses focus (and on <code>change</code> for checkboxes, radios and
   * selects); a field that shows an error is re-checked while typing, so the error disappears as soon as it is fixed.</li>
   * <li><code>'input'</code>: validate a field on every input.</li>
   * <li><code>null</code> or <code>'submit'</code>: only on submit (default).</li>
   * </ul>
   * <p>
   * Live validation never moves focus or pops up bubbles: with a renderer it calls <code>showField</code> (or
   * <code>show</code>) and <code>clearField</code>; with the native UI it only sets the field's validity (for
   * <code>:invalid</code>/<code>:user-invalid</code> styles) and the bubble appears on submit. Use
   * <code>classRenderer()</code> for inline messages. Other fields that refer to the edited one (e.g. a password
   * confirmation) are checked on their own events and on submit; an error they already show goes away as soon as the edit
   * settles it. A check caused by pressing the mouse elsewhere runs after the button is released, so a message that appears
   * does not move the button away from the click.
   * </p>
   *
   * <p>
   * <b>[한국어 설명]</b>
   * </p>
   * <code>data-s2-rules</code> 폼의 기본 실시간 검증 모드를 설정합니다(전역). 폼의 <code>data-s2-live</code> 속성이 우선합니다.
   * <ul>
   * <li><code>'blur'</code>: 필드가 초점을 잃을 때 검증합니다(체크박스·라디오·셀렉트는 <code>change</code> 시). 오류가 표시된 필드는 입력하는 동안
   * 다시 검사하므로 고치는 즉시 오류가 사라집니다.</li>
   * <li><code>'input'</code>: 입력할 때마다 검증합니다.</li>
   * <li><code>null</code> 또는 <code>'submit'</code>: 제출 시에만 검증합니다(기본값).</li>
   * </ul>
   * <p>
   * 실시간 검증은 초점을 옮기거나 말풍선을 띄우지 않습니다. 렌더러가 있으면 <code>showField</code>(없으면 <code>show</code>)와
   * <code>clearField</code>를 호출하고, 기본 UI 에서는 필드의 유효성 상태만 설정하며(<code>:invalid</code>/<code>:user-invalid</code> 스타일용)
   * 말풍선은 제출 시 나타납니다. 입력칸 옆 메시지에는 <code>classRenderer()</code>를 쓰십시오. 고친 필드를 참조하는 다른 필드(예: 비밀번호
   * 확인)는 자신의 이벤트와 제출 시 검사됩니다. 다만 이미 표시된 오류는 고쳐서 풀리면 바로 지웁니다. 다른 곳을 마우스로 눌러 생긴 검사는 버튼을
   * 뗀 뒤에 하므로, 나타난 메시지에 버튼이 밀려 클릭이 사라지지 않습니다.
   * </p>
   *
   * @param {'blur'|'input'|'submit'|null} mode - Live validation mode | 실시간 검증 모드
   * @example
   * S2Validator.setLiveMode('blur');
   * // or per form: <form data-s2-rules="..." data-s2-live="input">
   */
  setLiveMode(mode) {
    if (mode === null || mode === undefined || mode === 'submit') {
      liveMode = null;
    } else if (mode === 'blur' || mode === 'input') {
      liveMode = mode;
    } else {
      console.warn(`[S2Validator] Unknown live mode "${mode}" (use 'blur', 'input' or null).`);
    }
  },

  /**
   * Replaces the browser's native error UI with an application renderer (global).
   * <p>
   * The renderer is an object with optional methods: <code>clear(form)</code> before each validation,
   * <code>show(form, errors)</code> when there are errors (<code>{ fieldName: [messages] }</code>), and
   * <code>clearField(form, fieldName)</code> when the user edits a field, and <code>showField(form, fieldName, messages)</code>
   * for live validation (without it, <code>show</code> is called with that one field). <code>clearField</code> is also called
   * before the first validation, so an error rendered by the server goes away when the user edits the field. While a renderer
   * is set, native bubbles, <code>{fieldName}_error</code> proxies and hidden-field anchors are not used, except for the
   * bubble <code>classRenderer</code> shows for a field without a visible message element. Exceptions thrown by the renderer
   * are logged and do not change the result, so a form with errors still is not submitted. Pass <code>null</code> to
   * restore the native UI.
   * </p>
   *
   * <p>
   * <b>[한국어 설명]</b>
   * </p>
   * 브라우저 기본 오류 UI 를 애플리케이션 렌더러로 바꿉니다 (전역).
   * <p>
   * 렌더러는 선택 메서드를 가진 객체입니다: 검증 전 <code>clear(form)</code>, 오류가 있을 때 <code>show(form, errors)</code>
   * (<code>{ 필드명: [메시지] }</code>), 사용자가 필드를 고칠 때 <code>clearField(form, fieldName)</code>, 실시간 검증 시
   * <code>showField(form, fieldName, messages)</code>(없으면 해당 필드만 담아 <code>show</code> 호출). <code>clearField</code>는 첫 검증
   * 전에도 불러, 서버가 그려 준 오류도 사용자가 그 필드를 고치면 지워집니다. 렌더러가 설정되어 있으면 브라우저 말풍선,
   * <code>{필드명}_error</code> 대리 요소, 히든 필드 앵커를 쓰지 않습니다(<code>classRenderer</code>가 메시지 요소가 보이지 않는 필드에 띄우는
   * 말풍선은 예외). 렌더러가 던진 예외는 기록만 하고 결과를 바꾸지 않으므로
   * 오류가 있는 폼은 여전히 제출되지 않습니다. <code>null</code>을 넘기면 기본 UI 로 돌아갑니다.
   * </p>
   *
   * @param {{show?: Function, clear?: Function, clearField?: Function, showField?: Function}|null} renderer - Renderer or null | 렌더러 또는 null
   * @example
   * S2Validator.setRenderer(S2Validator.classRenderer()); // is-invalid + [data-s2-error-for]
   * S2Validator.setRenderer({
   *   show(form, errors) { showToast(Object.values(errors)[0][0]); },
   *   clear(form) {}
   * });
   * S2Validator.setRenderer(null); // back to native bubbles
   */
  setRenderer(renderer) {
    activeRenderer = renderer || null;
  },

  /**
   * Creates a renderer that marks invalid fields with a CSS class and writes the first message into
   * <code>[data-s2-error-for="fieldName"]</code> elements (Bootstrap-style <code>is-invalid</code> by default).
   * Invalid fields also get <code>aria-invalid="true"</code> for assistive technology; the original value is restored
   * when the error is cleared. <code>invalidClass</code> may hold several classes separated by spaces.
   * <p>
   * On <code>show</code> it also focuses the first invalid field; <code>showField</code> (live validation) marks one field
   * without moving focus. <code>clear</code> removes the class and empties the message elements; <code>clearField</code>
   * does the same for one field. Both also remove an error the server rendered the same way (the class, or
   * <code>aria-invalid</code> with text in the message element).
   * </p>
   * <p>
   * The user can always see why the form was not submitted: if the first invalid field has no message element, or none that is
   * visible, its message is shown in a native bubble, and if the field cannot take the focus (a hidden input), its message
   * element is scrolled into view. With <code>focus: false</code> neither happens, because the browser moves the focus to
   * show a bubble.
   * </p>
   *
   * <p>
   * <b>[한국어 설명]</b>
   * </p>
   * 오류 필드에 CSS 클래스를 붙이고 <code>[data-s2-error-for="필드명"]</code> 요소에 첫 메시지를 넣는 렌더러를 만듭니다
   * (기본값은 Bootstrap 방식의 <code>is-invalid</code>). 보조기술을 위해 오류 필드에 <code>aria-invalid="true"</code>도 붙이고, 오류를
   * 지울 때 원래 값으로 되돌립니다. <code>invalidClass</code>에는 공백으로 구분한 여러 클래스를 쓸 수 있습니다.
   * <p>
   * <code>show</code> 시 첫 오류 필드로 초점을 옮기고, <code>showField</code>(실시간 검증)는 초점을 옮기지 않고 필드 하나를 표시합니다.
   * <code>clear</code>는 클래스를 제거하고 메시지 요소를 비우며,
   * <code>clearField</code>는 필드 하나에 대해 같은 일을 합니다. 둘 다 서버가 같은 방식으로 그려 준 오류(클래스, 또는 메시지 요소의 글과
   * <code>aria-invalid</code>)도 지웁니다.
   * </p>
   * <p>
   * 제출이 막힌 이유가 항상 보이게 합니다. 첫 오류 필드에 메시지 요소가 없거나 보이지 않으면 그 메시지를 브라우저 말풍선으로 보여 주고,
   * 필드가 초점을 받을 수 없으면(히든 입력칸) 메시지 요소가 보이는 곳으로 화면을 옮깁니다. <code>focus: false</code>면 둘 다 하지
   * 않습니다(브라우저가 말풍선을 띄우려면 초점을 옮기기 때문).
   * </p>
   *
   * @param {{invalidClass?: string, messageAttribute?: string, focus?: boolean}} [options] - Options | 옵션
   * @returns {{show: Function, clear: Function, clearField: Function, showField: Function, messageAttribute: string}}
   *   Renderer; <code>reindex</code> renames its <code>messageAttribute</code> too | 렌더러. <code>reindex</code>는 이
   *   <code>messageAttribute</code> 속성도 함께 바꿈
   * @example
   * <input name="email" /> <div class="invalid-feedback" data-s2-error-for="email"></div>
   * S2Validator.setRenderer(S2Validator.classRenderer({ invalidClass: 'is-invalid' }));
   */
  classRenderer({ invalidClass = 'is-invalid', messageAttribute = 'data-s2-error-for', focus = true } = {}) {
    const classes = String(invalidClass).split(/\s+/).filter(Boolean); // 'border-red ring' 처럼 여러 클래스도 받는다
    const classSelector = classes.map((name) => `.${cssAttr(name)}`).join('');
    const markedByForm = new WeakMap(); // 폼 → 표시한 요소들(form 속성으로 연결된 폼 밖 요소 포함)
    const originalAria = new WeakMap(); // 요소 → 표시하기 전의 aria-invalid 값(없었으면 null)

    const mark = (form, el) => {
      classes.forEach((name) => el.classList?.add(name));
      if (!originalAria.has(el)) originalAria.set(el, el.getAttribute('aria-invalid'));
      el.setAttribute('aria-invalid', 'true');
      if (!markedByForm.has(form)) markedByForm.set(form, new Set());
      markedByForm.get(form).add(el);
    };
    // shown: 이 칸의 메시지 요소에 글이 떠 있었는지
    const unmark = (form, el, shown = false) => {
      const saved = originalAria.has(el);
      // 표시한 적 없는 요소의 aria-invalid 는 건드리지 않는다. 표시된 행을 복제한 요소와 서버가 그려 준 오류는 기록이 없으므로 클래스나 떠 있는 글로 알아본다
      if (!saved && !shown && !(classes.length > 0 && classes.every((name) => el.classList?.contains(name)))) return;
      classes.forEach((name) => el.classList?.remove(name));
      const original = saved ? originalAria.get(el) : null;
      if (original === null) el.removeAttribute('aria-invalid');
      else el.setAttribute('aria-invalid', original);
      originalAria.delete(el);
      markedByForm.get(form)?.delete(el);
    };
    const messageElements = (form, name) => queryAll(form, `[${messageAttribute}="${cssAttr(name)}"]`);
    const hasText = (el) => el.textContent.trim() !== '';
    const clearField = (form, name) => {
      const targets = Array.from(messageElements(form, name));
      const shown = targets.some(hasText);
      (elementsByName(form).get(name) || []).forEach((el) => unmark(form, el, shown));
      targets.forEach((el) => {
        el.textContent = '';
      });
    };
    const display = (form, fields, targets, message) => {
      fields.forEach((el) => mark(form, el));
      targets.forEach((el) => {
        el.textContent = message;
      });
    };
    const showField = (form, name, messages) => {
      const fields = elementsByName(form).get(name) || [];
      display(form, fields, messageElements(form, name), messages[0]);
      return fields;
    };
    return {
      messageAttribute,
      clear(form) {
        const targets = queryAll(form, `[${messageAttribute}]`);
        const shown = new Set(targets.filter(hasText).map((el) => el.getAttribute(messageAttribute)));
        if (shown.size > 0) {
          elementsByName(form).forEach((fields, name) => {
            if (shown.has(name)) fields.forEach((el) => unmark(form, el, true));
          });
        }
        Array.from(markedByForm.get(form) || []).forEach((el) => unmark(form, el));
        if (classSelector) queryAll(form, classSelector).forEach((el) => unmark(form, el));
        targets.forEach((el) => {
          el.textContent = '';
        });
        clearNativeErrors(form);
      },
      clearField,
      showField,
      show(form, errors) {
        // 오류마다 폼을 다시 훑지 않도록 필드와 메시지 요소의 색인을 한 번만 만든다(오류 수 × 요소 수로 늘던 비용 제거)
        const fieldsByName = elementsByName(form);
        const targetsByName = new Map();
        queryAll(form, `[${messageAttribute}]`).forEach((el) => pushTo(targetsByName, el.getAttribute(messageAttribute), el));
        const shown = Object.entries(errors).map(([name, messages]) => {
          const fields = fieldsByName.get(name) || [];
          const targets = targetsByName.get(name) || [];
          display(form, fields, targets, messages[0]);
          return { name, messages, fields, targets };
        });
        // 입력칸이 있는 첫 오류로 간다. 하나도 없으면(additionalData 로 넘긴 값만 틀림) 첫 오류의 메시지로
        const first = shown.find((error) => error.fields.length > 0) || shown[0];
        if (!focus || !first) return;
        first.fields[0]?.focus?.();
        const target = first.targets.find((el) => !isNotRendered(el));
        if (!target) {
          // 메시지 요소가 없거나 보이지 않으면 왜 막혔는지 알 수 없으므로 말풍선으로 보여 준다(다른 오류는 이 칸을 고친 뒤 제출할 때 차례가 온다)
          reportNativeError(form, first.name, first.messages, first.fields);
        } else if (!first.fields.includes(document.activeElement)) {
          // 초점을 받지 못하는 칸(히든, 서식 편집기가 감춘 textarea 등)은 화면이 따라가지 않아 메시지가 화면 밖에 있을 수 있다
          bringIntoView(target);
        }
      }
    };
  },

  /**
   * Renumbers the rows of a collection so the indices are contiguous (<code>0..n-1</code>), in document order.
   * <p>
   * Call it after removing a row. Deleting a row can leave names such as <code>items[0]</code> and
   * <code>items[2]</code>; Spring's DTO list binding then auto-grows the list and fills the gap with an empty object
   * that the server validates as a real (empty) row. This renames the <code>name</code> of inputs (including sub-paths
   * such as <code>items[2].addr.zip</code> and <code>{fieldName}_error</code> proxies) and
   * <code>data-s2-error-for</code> attributes. Other collections, <code>id</code> attributes and elements outside
   * the form are not changed. An error shown on the list itself (too many rows) is removed once the rows left satisfy it.
   * For a nested collection pass its full path, e.g. <code>'items[0].options'</code>.
   * It is never applied automatically: indices may be meaningful (e.g. map keys or IDs such as <code>items[1234]</code>).
   * </p>
   *
   * <p>
   * <b>[한국어 설명]</b>
   * </p>
   * 컬렉션 행의 인덱스를 문서 순서대로 연속 번호(<code>0..n-1</code>)로 다시 매깁니다.
   * <p>
   * 행을 삭제한 뒤 호출합니다. 행을 삭제하면 <code>items[0]</code>, <code>items[2]</code> 같은 이름이 남을 수 있고, Spring 의 DTO 목록 바인딩은
   * 목록을 자동 확장하며 빈칸을 빈 객체로 채워 서버가 이를 실제(빈) 행으로 검증합니다. 입력칸의 <code>name</code>(<code>items[2].addr.zip</code>
   * 같은 하위 경로와 <code>{필드명}_error</code> 대리 요소 포함)과 <code>data-s2-error-for</code> 속성을 바꿉니다. 다른 컬렉션, <code>id</code>
   * 속성, 폼 밖의 요소는 바꾸지 않습니다. 목록 자체에 떠 있던 오류(행이 너무 많음)는 남은 행으로 풀렸으면 지웁니다. 중첩 컬렉션은 전체 경로를
   * 넘깁니다(예: <code>'items[0].options'</code>). 인덱스가 의미를 가질 수 있으므로(예: Map 키나 <code>items[1234]</code> 같은 ID) 자동으로
   * 적용하지 않습니다.
   * </p>
   *
   * @param {HTMLFormElement|string} formSource - Form element or selector | 폼 요소 또는 선택자
   * @param {string} collection - Collection path, e.g. 'items' or 'items[0].options' | 컬렉션 경로
   * @returns {number} Number of rows after renumbering | 재번호 후 행 수
   * @example
   * row.remove();
   * S2Validator.reindex(form, 'items'); // items[0], items[2] -> items[0], items[1]
   */
  reindex(formSource, collection) {
    const form = typeof formSource === 'string' ? document.querySelector(formSource) : formSource;
    if (!form || !collection) return 0;

    // '_'·'!' 는 Spring 의 체크박스·다중 선택 표시자와 기본값 이름(_items[0].agree). 함께 바꾸지 않으면 표시자만으로 빈 행이 생긴다
    const pattern = new RegExp(`^([_!]?)${escapeRegExp(collection)}\\[(\\d+)\\]`);
    const attributes = ['name', 'data-s2-error-for'];
    const messageAttribute = activeRenderer && activeRenderer.messageAttribute;
    if (messageAttribute && !attributes.includes(messageAttribute)) attributes.push(messageAttribute);
    const elements = queryAll(form, attributes.map((attr) => `[${attr}]`).join(', '));

    // Old index -> new index, in order of first appearance in the document | 문서에 처음 나타나는 순서대로 이전 인덱스 -> 새 인덱스
    const mapping = new Map();
    elements.forEach((el) => {
      attributes.forEach((attr) => {
        const match = el.getAttribute(attr)?.match(pattern);
        if (match && !mapping.has(match[2])) mapping.set(match[2], mapping.size);
      });
    });

    const renamed = (value) => value.replace(pattern, (whole, mark, index) => (mapping.has(index) ? `${mark}${collection}[${mapping.get(index)}]` : whole));
    const changes = [];
    elements.forEach((el) => {
      attributes.forEach((attr) => {
        const value = el.getAttribute(attr);
        if (value && renamed(value) !== value) changes.push({ el, attr, value: renamed(value) });
      });
    });
    // 행 순서가 바뀐 경우 이름을 하나씩 바꾸면 도중에 다른 행의 라디오와 같은 그룹이 되어 선택이 풀린다.
    // 라디오는 겹치지 않는 임시 이름을 거쳐 바꾼다
    changes.forEach(({ el, attr, value }) => {
      if (attr === 'name' && el.type === 'radio') el.setAttribute(attr, `__s2_reindex__${value}`);
    });
    changes.forEach(({ el, attr, value }) => el.setAttribute(attr, value));
    if (form.__s2_live_invalid__) {
      // 지운 행의 오류 기록이 같은 번호를 이어받은 행에 붙지 않게 버린다
      const kept = Array.from(form.__s2_live_invalid__).filter((name) => {
        const match = name.match(pattern);
        return !match || mapping.has(match[2]);
      });
      form.__s2_live_invalid__ = new Set(kept.map(renamed));
      recheckShownErrors(form, `${collection}[]`);
    }
    return mapping.size;
  }
};

/**
 * Currently active error renderer (see <code>S2Validator.setRenderer</code>); null means the native browser UI.
 */
let activeRenderer = null;

/**
 * Calls a renderer hook, isolating its exceptions so validation results and submit blocking are unaffected.
 *
 * @function callRenderer
 * @param {string} hook - Hook name (show, clear, clearField) | 훅 이름
 * @param {...*} args - Hook arguments | 훅 인자
 */
const callRenderer = (hook, ...args) => {
  const fn = activeRenderer && activeRenderer[hook];
  if (typeof fn !== 'function') return;
  try {
    fn.apply(activeRenderer, args);
  } catch (e) {
    console.error(`[S2Validator] renderer.${hook}() 실행 중 오류가 발생했습니다.`, e);
  }
};

/** 사용자가 고친 필드의 표시를 렌더러가 지우게 하고, classRenderer 가 띄운 말풍선도 지운다 */
const clearRenderedField = (form, name) => {
  callRenderer('clearField', form, name);
  clearNativeErrors(form);
};

/**
 * Reads a property or method of a form. Through the form itself a control named <code>elements</code>, <code>matches</code>
 * or <code>dataset</code> comes back instead (HTML standard), so the prototypes are searched.
 * <p>
 * <b>[한국어 설명]</b>
 * </p>
 * 폼의 속성이나 메서드를 읽습니다. 폼에서 바로 읽으면 이름이 <code>elements</code>·<code>matches</code>·<code>dataset</code> 인 입력칸이 대신
 * 나오므로(HTML 표준) 프로토타입에서 찾습니다.
 *
 * @function formMember
 * @param {HTMLFormElement} form - Form | 폼
 * @param {string} name - Member name | 멤버 이름
 * @returns {*} The property value, or the method (call it with the form) | 속성의 값 또는 메서드(폼으로 불러야 함)
 */
const formMember = (form, name) => {
  for (let proto = Object.getPrototypeOf(form); proto; proto = Object.getPrototypeOf(proto)) {
    const member = Object.getOwnPropertyDescriptor(proto, name);
    if (member) return member.get ? member.get.call(form) : member.value;
  }
  return form[name];
};

const controlsOf = (form) => Array.from(formMember(form, 'elements'));
const queryAll = (root, selector) => Array.from(formMember(root, 'querySelectorAll').call(root, selector));
const isRulesForm = (form) => form instanceof HTMLFormElement && formMember(form, 'hasAttribute').call(form, 'data-s2-rules');
const setNoValidate = (form, on) => {
  if (on) formMember(form, 'setAttribute').call(form, 'novalidate', '');
  else formMember(form, 'removeAttribute').call(form, 'novalidate');
};

// 폼 → 마지막 validate() 의 인자와 결과, 그 뒤에 사용자가 고친 필드(editedFields)
const lastRuns = new WeakMap();

/** 지난 검증의 오류 표시를 모두 지운다. 애플리케이션이 직접 건 오류(setCustomValidity)는 남긴다 */
const clearErrors = (form, byName = elementsByName(form)) => {
  clearNativeErrors(form);

  // 지난 검증에서 글자를 넣은 대리 요소를 비운다(additionalData 필드처럼 입력칸이 없는 것 포함)
  (errorTextsByForm.get(form) || []).forEach((el) => {
    el.textContent = '';
  });
  errorTextsByForm.delete(form);

  // Custom renderer: clear the previous error display before validating | 사용자 렌더러: 검증 전 이전 오류 표시 제거
  callRenderer('clear', form);

  // 커스텀 에러 엘리먼트 초기화
  controlsOf(form).forEach((el) => {
    const errorEl = (byName.get(el.name + '_error') || [])[0];
    if (!errorEl) return;
    if (typeof errorEl.setCustomValidity === 'function') setNativeError(form, errorEl, '');
    errorEl.textContent = '';
  });
};

/**
 * 사용자가 고친 칸의 오류 표시를 지운다. 애플리케이션이 이 이벤트 전에 걸어 둔 오류도 고치기 전의 값에 대한 것이라 함께 지운다.
 * 추가 데이터가 이 칸을 덮지 않도록 고쳤음을 적어 둔다
 */
const clearEditedField = (form, el) => {
  lastRuns.get(form)?.editedFields.add(el.name);
  // 라디오/체크박스는 그룹 전체의 에러를 해제해야 함
  const edited = el.type === 'radio' || el.type === 'checkbox' ? elementsByName(form).get(el.name) || [el] : [el];
  edited.forEach((control) => {
    if (typeof control.setCustomValidity === 'function') control.setCustomValidity('');
  });
  if (activeRenderer) {
    // Custom renderer owns the display; let it clear this field | 사용자 렌더러가 표시를 담당하므로 해당 필드 해제를 위임
    clearRenderedField(form, errorKey(el));
    return;
  }
  // 커스텀 에러 엘리먼트 및 임시 더미 앵커 초기화
  const errorEl = (elementsByName(form).get(el.name + '_error') || [])[0];
  if (errorEl) {
    if (typeof errorEl.setCustomValidity === 'function') errorEl.setCustomValidity('');
    errorEl.textContent = '';
  }
  removeAnchors(form);
  // 다른 필드에 남은 오류가 브라우저의 제출 차단으로 이어지는 폼이면 함께 지운다(제출 때 다시 검증됨)
  if (!formMember(form, 'noValidate')) clearNativeErrors(form);
};

/** 입력칸의 오류를 담을 이름: 이름이 없는 칸(전송하지 않는 비밀번호 확인 등)은 id */
const errorKey = (el) => el.name || el.id || '';

/** 필드 하나의 표시만 바꾼다. messages 가 없으면 지운다 */
const showFieldErrors = (form, name, messages) => {
  if (activeRenderer) {
    callRenderer('clearField', form, name);
    if (messages) {
      if (typeof activeRenderer.showField === 'function') {
        callRenderer('showField', form, name, messages);
      } else {
        callRenderer('show', form, { [name]: messages });
      }
    }
    return;
  }
  const byName = elementsByName(form);
  const message = messages ? messages[0] : '';
  (byName.get(name) || []).forEach((el) => {
    if (typeof el.setCustomValidity === 'function') setNativeError(form, el, message);
  });
  const proxy = (byName.get(name + '_error') || [])[0];
  if (proxy) {
    if (isTextProxy(proxy)) setErrorText(form, proxy, message);
    else setNativeError(form, proxy, message);
  }
};

/**
 * Judges the errors shown on fields that depend on the edited one again (a password confirmation, an end date, a field
 * with a condition, the size of the list the row belongs to) and removes those the edit has settled. It never shows a new
 * error.
 * <p>
 * <b>[한국어 설명]</b>
 * </p>
 * 고친 칸에 기대는 다른 필드(비밀번호 확인, 종료일, 조건이 걸린 필드, 그 행이 든 목록의 개수)에 떠 있는 오류를 다시 판정해 풀린 것을 지웁니다.
 * 새 오류는 띄우지 않습니다.
 *
 * @function recheckShownErrors
 * @param {HTMLFormElement} form - Form | 폼
 * @param {string} edited - Name of the edited field, or <code>items[]</code> when the rows of a list changed | 고친 필드의 이름. 목록의 행이
 *   바뀌었으면 <code>items[]</code>
 */
const recheckShownErrors = (form, edited) => {
  const shown = Array.from(liveInvalid(form)).filter((name) => name !== edited);
  if (shown.length === 0 || !edited) return;
  const { rulesSource, submitter, additionalData, editedFields } = lastRuns.get(form) || {};
  const rules = readRules(form, rulesSource);
  if (!rules || !(refersTo(rules, new Set(segmentsOf(edited))) || shown.some((name) => edited.startsWith(`${name}[`)))) return;
  const errors = judgeForm(form, rules, submitter, additionalData, null, editedFields);
  shown.forEach((name) => {
    if (errors[name]) return;
    showFieldErrors(form, name, null);
    liveInvalid(form).delete(name);
  });
};

// 경로의 이름들: items[0].start → [items, start], settings[mail.host] → [settings]
const segmentsOf = (path) => String(path).replace(/\[[^[\]]*\]/g, '').split('.');
const lastSegment = (path) => segmentsOf(path).pop();
const FIELD_COMPARISONS = new Set(['EQUALS_FIELD', 'DATE_AFTER', 'DATE_BEFORE']);

/** 이 이름들의 필드를 보는 조건이나 비교 규칙이 있는지(행·중첩 객체 안의 필드는 마지막 이름으로 본다) */
const refersTo = (rules, names) =>
  rules.some(
    (rule) =>
      (rule.conditions || []).some((group) => group.some((cond) => names.has(lastSegment(cond.field)))) ||
      (rule.rules || []).some(
        (check) =>
          (FIELD_COMPARISONS.has(check.type) && names.has(lastSegment(check.value))) || refersTo(check.nestedRules || [], names)
      )
  );

/** 검증하지 못해 제출을 막았음을 누른 버튼(없으면 첫 칸)의 말풍선으로 알린다. 콘솔에만 남기면 사용자는 버튼이 고장 난 줄 안다 */
const reportSystemError = (form, submitter) => {
  const el = [submitter, ...controlsOf(form)].find(
    (control) => control && typeof control.reportValidity === 'function' && canShowBubble(control)
  );
  if (!el) return;
  setNativeError(
    form,
    el,
    systemMessage(
      '입력 내용을 확인하지 못해 보내지 않았습니다. 페이지를 새로 고친 뒤 다시 시도하십시오.',
      'The form could not be checked, so it was not submitted. Reload the page and try again.'
    )
  );
  el.reportValidity();
};

/**
 * Default live validation mode (see <code>S2Validator.setLiveMode</code>); null means submit only.
 */
let liveMode = null;

/**
 * Parses rules given as JSON text, a parsed object or an array; an empty array when they cannot be read.
 * <p>
 * <b>[한국어 설명]</b>
 * </p>
 * JSON 문자열, 파싱한 객체, 배열로 받은 규칙을 읽습니다. 읽을 수 없으면 null 입니다. 서버가 내보낼 규칙이 없는 검증기(서버 전용 제약만 있는
 * 경우)의 <code>{"fields":[]}</code>는 읽을 수 있는 빈 규칙입니다.
 *
 * @function parseRules
 * @param {string|Object|Array} rulesSource - Rules | 규칙
 * @returns {Array|null} Field rules, or null when unreadable | 필드 규칙, 읽을 수 없으면 null
 */
const parseRules = (rulesSource) => {
  if (!rulesSource) return null;
  try {
    return toFieldRules(typeof rulesSource === 'string' ? JSON.parse(rulesSource) : rulesSource);
  } catch {
    return null;
  }
};

/**
 * Reads a form's rules: the explicit source, else the form's <code>data-s2-rules</code>, else a descendant's.
 * <p>
 * <b>[한국어 설명]</b>
 * </p>
 * 폼의 규칙을 읽습니다: 명시한 규칙, 없으면 폼의 <code>data-s2-rules</code>, 없으면 하위 요소의 것.
 *
 * @function readRules
 * @param {HTMLFormElement} form - Form | 폼
 * @param {string|Object|Array} [rulesSource] - Explicit rules | 명시한 규칙
 * @returns {Array|null} Field rules, or null when unreadable | 필드 규칙, 읽을 수 없으면 null
 */
const readRules = (form, rulesSource) => {
  const explicit = parseRules(rulesSource);
  if (explicit) return explicit;
  const own = formMember(form, 'dataset').s2Rules;
  if (own) return parseRules(own);
  const holder = formMember(form, 'querySelector').call(form, '[data-s2-rules]');
  return holder ? parseRules(holder.dataset.s2Rules) : null;
};

/**
 * Indexes the form's elements that have a {@code name} attribute by that name: its controls (including those outside the
 * form linked with the {@code form} attribute) and other named elements inside it such as {@code {fieldName}_error}
 * proxies. One pass instead of one scan per field.
 * <p>
 * <b>[한국어 설명]</b>
 * </p>
 * 폼의 name 속성이 있는 요소를 이름별로 모읍니다: 입력칸({@code form} 속성으로 연결된 폼 밖의 것 포함)과 폼 안의
 * {@code {fieldName}_error} 대리 요소 등. 이름마다 폼을 다시 훑지 않고 한 번만 훑습니다(요소 수의 제곱으로 늘던 검증 비용 제거).
 *
 * @param {HTMLFormElement} form - Form | 폼
 * @returns {Map<string, Element[]>} Elements by name | 이름별 요소
 */
const elementsByName = (form) => {
  const map = new Map();
  const seen = new Set();
  const add = (el) => {
    if (seen.has(el)) return;
    seen.add(el);
    // 폼 안에 있어도 form 속성으로 다른 폼에 속한 입력칸은 이 폼의 것이 아니다
    // (label·legend 의 form 은 연결된 입력칸의 폼이라 비어 있을 수 있어 보지 않는다)
    if (el.form !== undefined && el.form !== form && el.tagName !== 'LABEL' && el.tagName !== 'LEGEND') return;
    const name = typeof el.getAttribute === 'function' ? el.getAttribute('name') : el.name;
    if (name) pushTo(map, name, el);
  };
  // form.elements 에는 form="id" 로 연결된 폼 밖의 입력칸도 들어 있다
  controlsOf(form).forEach(add);
  queryAll(form, '[name]').forEach(add);
  return map;
};

/** Appends to the list stored under a key | 키에 묶인 목록에 더함 */
const pushTo = (map, key, value) => {
  const list = map.get(key);
  if (list) list.push(value);
  else map.set(key, [value]);
};

/**
 * Field reader over collected form values: a name without a submitted value is absent, so its rules are skipped.
 * <p>
 * <b>[한국어 설명]</b>
 * </p>
 * 모아 둔 폼 값에서 필드를 읽습니다. 전송되는 값이 없는 이름은 없는 필드로 보아 규칙을 건너뜁니다.
 *
 * @function formFieldReader
 * @param {Object} formData - Values from getFormData, with additional data merged | getFormData 의 값(추가 데이터 포함)
 * @param {Map} unreadable - Inputs from unreadableInputs | unreadableInputs 의 입력칸
 * @returns {Function} name → {present, value, unreadable} | 이름 → {present, value, unreadable}
 */
const formFieldReader = (formData, unreadable) => (name) => {
  if (!Object.prototype.hasOwnProperty.call(formData, name)) return { present: false };
  return { present: true, value: formData[name], unreadable: unreadable.has(name) ? unreadableMessage(unreadable.get(name)) : null };
};

/**
 * Returns the inputs whose text the browser could not turn into a value ({@code 2026-02-30} in a date input, {@code 1-2}
 * in a number input), by name. They are submitted empty, so without an error the input would be lost silently.
 * <p>
 * <b>[한국어 설명]</b>
 * </p>
 * 입력한 글자를 브라우저가 값으로 읽지 못한 입력칸(날짜 칸의 {@code 2026-02-30}, 숫자 칸의 {@code 1-2})을 이름별로 반환합니다.
 * 빈 값으로 전송되므로, 오류로 알리지 않으면 입력한 내용이 조용히 사라집니다(네이티브 검증은 막지만 {@code noValidate} 로 꺼져 있음).
 *
 * @function unreadableInputs
 * @param {HTMLFormElement} form - Form element | 폼 요소
 * @param {HTMLElement} [submitter] - The clicked submit button | 누른 제출 버튼
 * @returns {Map} Field name → input | 필드 이름 → 입력칸
 */
const unreadableInputs = (form, submitter) => {
  const inputs = new Map();
  controlsOf(form).forEach((el) => {
    if (el.name && el.validity && el.validity.badInput && !inputs.has(el.name) && isSubmitted(el, submitter)) inputs.set(el.name, el);
  });
  return inputs;
};

/** 읽지 못한 입력칸에 대한 브라우저의 문구. 직접 건 오류(setCustomValidity)가 있으면 그 문구가 대신 나오므로 잠시 지우고 읽는다 */
const unreadableMessage = (el) => {
  const custom = el.validity.customError ? el.validationMessage : '';
  if (custom) el.setCustomValidity('');
  const message = el.validationMessage;
  if (custom) el.setCustomValidity(custom);
  return message || systemMessage('올바른 값을 입력하십시오.', 'Please enter a valid value.');
};

/**
 * Judges a form's submitted values, for <code>validate</code> and live validation.
 * <p>
 * <b>[한국어 설명]</b>
 * </p>
 * 폼이 전송할 값을 판정합니다. <code>validate</code> 와 실시간 검증이 함께 씁니다.
 *
 * @function judgeForm
 * @param {HTMLFormElement} form - Form element | 폼 요소
 * @param {Array} rules - Field rules | 필드 규칙
 * @param {HTMLElement} [submitter] - The clicked submit button | 누른 제출 버튼
 * @param {Object} [additionalData] - Values that replace the form's | 폼 값 대신 쓸 값
 * @param {string} [onlyField] - Judge only this field | 이 필드만 판정
 * @param {Set<string>} [editedFields] - Fields edited after the additional data was passed: the form's value is the newer one |
 *   추가 데이터를 받은 뒤에 고친 필드. 폼의 값이 더 새것이다
 * @returns {Object} Error object {fieldName: [messages]}, without a prototype | 에러 객체(프로토타입 없음)
 */
const judgeForm = (form, rules, submitter, additionalData, onlyField = null, editedFields = new Set()) => {
  const formData = getFormData(form, submitter); // 전송되는 필드 값 맵 (cross-field용)
  const unreadable = unreadableInputs(form, submitter);
  const added = [];
  if (additionalData && typeof additionalData === 'object') {
    // 중첩 데이터({ items: [{ qty: 1 }] })의 행도 check() 처럼 판정한다
    Object.entries(flattenData(additionalData, bracketedKeys(rules))).forEach(([name, value]) => {
      if (isWithin(name, editedFields)) return;
      formData[name] = value;
      unreadable.delete(name);
      added.push(name);
    });
  }
  const readParts = () => indexParts(sentNames(form, submitter).concat(added));
  const errors = collectErrors(rules, formData, formFieldReader(formData, unreadable), readParts, onlyField);
  // 규칙이 없거나 조건이 맞지 않아 판정하지 않은 칸도 알린다. 그중 보이지 않는 칸은 사용자가 고칠 수 없으므로 그냥 둔다
  unreadable.forEach((el, name) => {
    if (!errors[name] && (onlyField === null || name === onlyField) && !isNotRendered(el)) errors[name] = [unreadableMessage(el)];
  });
  // 애플리케이션이 건 오류(중복 확인의 "이미 쓰는 이름" 등). 폼의 noValidate 로 꺼 둔 네이티브 검증이 막던 것이라, 빼면 그 오류가 있어도 제출된다
  controlsOf(form).forEach((el) => {
    const name = errorKey(el);
    const message = onlyField === null || name === onlyField ? applicationError(el) : '';
    if (message && !(errors[name] || []).includes(message)) errors[name] = [message, ...(errors[name] || [])];
  });
  return errors;
};

// 프로토타입이 없는 객체(Object.create(null), 쿼리 문자열 파서의 결과 등)도 일반 데이터로 본다
const isPlainObject = (value) => {
  if (value === null || typeof value !== 'object') return false;
  const prototype = Object.getPrototypeOf(value);
  return prototype === Object.prototype || prototype === null;
};

/**
 * Path of the object or row that contains a field: <code>items[0].qty</code> → <code>items[0]</code>,
 * <code>tags[1]</code> → <code>tags</code>, <code>name</code> → <code>''</code>.
 *
 * @function parentPath
 * @param {string} name - Field path | 필드 경로
 * @returns {string} Parent path, or '' for a top-level field | 부모 경로, 최상위 필드면 ''
 */
const parentPath = (name) => {
  // 괄호 안의 점은 Map 의 키에 든 글자다(settings[mail.host])
  const open = name.endsWith(']') ? name.lastIndexOf('[') : -1;
  const cut = open > 0 ? open : Math.max(name.lastIndexOf('.'), name.lastIndexOf('['));
  return cut > 0 ? name.substring(0, cut) : '';
};

/**
 * Indexes the lists and objects implied by field names: <code>items[0].qty</code> → <code>items</code>:
 * <code>items[0]</code>, <code>items[0]</code>: <code>items[0].qty</code>.
 * <p>
 * <b>[한국어 설명]</b>
 * </p>
 * 필드 이름들에서 드러나는 목록·객체를 그 바로 안의 이름들과 함께 모읍니다.
 *
 * @function indexParts
 * @param {string[]} names - Field names | 필드 이름들
 * @returns {Map<string, Set<string>>} Path of a list or object → the names right inside it | 목록·객체의 경로 → 그 바로 안의 이름들
 */
const indexParts = (names) => {
  const parts = new Map();
  names.forEach((name) => {
    for (let child = name, path = parentPath(name); path; child = path, path = parentPath(path)) {
      const children = parts.get(path);
      if (children && children.has(child)) break; // 바깥 경로들도 이미 들었다
      if (children) children.add(child);
      else parts.set(path, new Set([child]));
    }
  });
  return parts;
};

/** 경로 자신이나 그것을 담은 목록·객체가 names 에 있는지: tags[0] 은 tags 안에 있다 */
const isWithin = (path, names) => {
  for (let p = path; p; p = parentPath(p)) if (names.has(p)) return true;
  return false;
};

/**
 * Collects the keys that the rules write in brackets (<code>byCode[A1].qty</code>, <code>settings['mail.host']</code>),
 * without quotes as the server reads them, with the way each is written.
 * <p>
 * <b>[한국어 설명]</b>
 * </p>
 * 규칙에 괄호로 적은 키를 적힌 모양과 함께 모읍니다(따옴표는 서버가 읽을 때처럼 뗌).
 *
 * @function bracketedKeys
 * @param {Array} rules - Field rules | 필드 규칙
 * @param {Map} [keys] - Output map | 결과 맵
 * @returns {Map<string, Set<string>>} Key → brackets as written | 키 → 적힌 괄호들(<code>mail.host</code> → <code>['mail.host']</code>)
 */
const bracketedKeys = (rules, keys = new Map()) => {
  const collect = (path) =>
    (String(path).match(/\[[^[\]]+\]/g) || []).forEach((bracket) => {
      const key = bracket.slice(1, -1).replace(/^(['"])(.*)\1$/, '$2');
      if (!keys.has(key)) keys.set(key, new Set());
      keys.get(key).add(bracket);
    });
  rules.forEach((rule) => {
    collect(rule.name);
    (rule.conditions || []).forEach((group) => group.forEach((cond) => collect(cond.field)));
    (rule.rules || []).forEach((check) => {
      if (FIELD_COMPARISONS.has(check.type)) collect(check.value);
      bracketedKeys(check.nestedRules || [], keys);
    });
  });
  return keys;
};

/**
 * Flattens nested data into form-style paths: <code>{ a: { b: 1 }, items: [{ qty: 2 }], tags: ['x'] }</code> →
 * <code>{ a, 'a.b': 1, items, 'items[0]', 'items[0].qty': 2, tags, 'tags[0]': 'x' }</code>. Arrays of objects are
 * rows (null rows are skipped, like the server); arrays of other values stay a value (a checkbox group) and are also
 * indexed for <code>tags[]</code> rules. Flat keys pass through. Only plain objects are expanded; convert class instances
 * to plain data first. A key that the rules write in brackets is also put under that name (<code>byCode[A1].qty</code>).
 * <p>
 * <b>[한국어 설명]</b>
 * </p>
 * 중첩 데이터를 폼 방식 경로로 펼칩니다. 객체 배열은 행이며(null 행은 서버처럼 건너뜀), 그 밖의 배열은 값(체크박스 그룹)으로 두면서
 * <code>tags[]</code> 규칙을 위해 요소별로도 펼칩니다. 이미 펼친 키는 그대로 둡니다. 일반 객체만 펼치므로 클래스 인스턴스는 먼저 일반
 * 데이터로 바꿔 넘기십시오. 규칙이 괄호로 적은 키는 그 이름(<code>byCode[A1].qty</code>)으로도 둡니다.
 *
 * @function flattenData
 * @param {Object} data - Data | 데이터
 * @param {Map} keys - Keys written in brackets, from bracketedKeys | bracketedKeys 가 모은 괄호로 적은 키
 * @param {string} [prefix] - Path prefix | 경로 접두사
 * @param {Object} [out] - Output map | 결과 맵
 * @returns {Object} Flat map, without a prototype (see collectErrors) | 펼친 맵(프로토타입 없음, collectErrors 참고)
 */
const flattenData = (data, keys, prefix = '', out = Object.create(null)) => {
  const put = (path, value) => {
    out[path] = value;
    if (isPlainObject(value)) {
      flattenData(value, keys, path, out);
    } else if (
      Array.isArray(value) &&
      value.some(isPlainObject) &&
      value.every((item) => item === null || item === undefined || isPlainObject(item))
    ) {
      value.forEach((item, i) => {
        if (isPlainObject(item)) {
          out[`${path}[${i}]`] = item;
          flattenData(item, keys, `${path}[${i}]`, out);
        }
      });
    } else if (Array.isArray(value)) {
      // A null element is an empty row, skipped like the server does | null 요소는 빈 행이라 서버처럼 건너뜀
      value.forEach((item, i) => {
        if (item !== null && item !== undefined) out[`${path}[${i}]`] = item;
      });
    }
  };
  Object.entries(data).forEach(([key, value]) => {
    put(prefix ? `${prefix}.${key}` : key, value);
    if (keys.has(key)) keys.get(key).forEach((bracket) => put(prefix + bracket, value));
  });
  return out;
};

/**
 * Indexes the row numbers of every collection found in the field names, in order of first appearance:
 * <code>items[0].tags[2].t</code> → <code>items</code>: 0, <code>items[0].tags</code>: 2. One pass over the names
 * replaces one pass per collection and row.
 * <p>
 * <b>[한국어 설명]</b>
 * </p>
 * 필드 이름에 나오는 모든 컬렉션의 행 번호를 처음 나타난 순서로 모읍니다. 컬렉션·행마다 전체 이름을 다시 훑는 대신 한 번만
 * 훑습니다(행 수의 제곱으로 늘던 비용 제거).
 *
 * @function indexRows
 * @param {string[]} names - Field names | 필드 이름들
 * @returns {Map<string, Set<string>>} Collection path → row numbers | 컬렉션 경로 → 행 번호
 */
const indexRows = (names) => {
  const rows = new Map();
  let row = ''; // 바로 앞 이름의 첫 행("items[0]") — 같은 행의 이름이 이어지므로 이미 넣은 행을 다시 찾지 않는다
  names.forEach((name) => {
    const sameRow = row !== '' && name.startsWith(row);
    if (!sameRow) row = '';
    for (let open = name.indexOf('[', sameRow ? row.length : 0); open >= 0; open = name.indexOf('[', open + 1)) {
      let close = open + 1;
      while (name[close] >= '0' && name[close] <= '9') close++;
      if (close === open + 1 || name[close] !== ']') continue;
      const path = name.substring(0, open);
      const indices = rows.get(path);
      if (indices) indices.add(name.substring(open + 1, close));
      else rows.set(path, new Set([name.substring(open + 1, close)]));
      if (row === '') row = name.substring(0, close + 1);
    }
  });
  return rows;
};

const NO_ROWS = new Set();
const PRESENCE_OR_SIZE_RULES = new Set(['REQUIRED', 'MIN_SIZE', 'MAX_SIZE']);

/**
 * Judges rules against a field-value map without touching the page: the shared engine of <code>validate</code>,
 * <code>check</code> and live validation.
 * <p>
 * <b>[한국어 설명]</b>
 * </p>
 * 화면을 건드리지 않고 필드-값 맵에 대해 규칙을 판정합니다. <code>validate</code>, <code>check</code>, 실시간 검증이 함께 쓰는 판정 엔진입니다.
 *
 * @function collectErrors
 * @param {Array} rules - Field rules | 필드 규칙
 * @param {Object} formData - Field name → value (for cross-field rules, conditions and row discovery) | 필드 이름 → 값
 * @param {Function} readField - (name, owner path) → {present, value}; absent fields are skipped. The owner is the
 *   nested object or row whose rules are judged ('' at the top). {@code unreadable} is the message for an input the
 *   browser could not read, {@code parts} the names inside a list or object that exists only under flat keys
 *   | (이름, 소유 객체 경로) → {present, value}, 없는 필드는 건너뜀.
 *   소유 객체는 지금 규칙을 판정하는 중첩 객체·행(맨 위는 ''). {@code unreadable} 은 브라우저가 값으로 읽지 못한 입력칸의 문구,
 *   {@code parts} 는 펼친 키로만 있는 목록·객체 안의 이름들
 * @param {Function} readParts - () → lists and objects that exist only through the names inside them, from indexParts; for
 *   conditions on the list or object itself | () → 안쪽 이름으로만 있는 목록·객체(indexParts). 목록·객체 자체에 건 조건이 본다
 * @param {string} [onlyField] - Judge only this field, skipping rules that cannot lead to it (live validation) |
 *   이 필드만 판정하고 이 필드로 이어지지 않는 규칙은 건너뜀(실시간 검증)
 * @returns {Object} Error object {fieldName: [messages]}, without a prototype | 에러 객체(프로토타입 없음)
 */
const collectErrors = (rules, formData, readField, readParts, onlyField = null) => {
  // 일반 객체에는 constructor·toString 이 이미 있어, 이름이 같은 필드에 오류나 값이 있는 것으로 읽힌다
  const errors = Object.create(null);
  let rowsByPath = null; // 목록 규칙이 있을 때만 만든다
  let parts = null; // 값이 빈 조건이 있을 때만 만든다
  const valuesByPath = new Map();

  // 목록 자체에 건 조건이 볼 값들. 속성이 있는 행이나 객체는 어떤 값과도 같지 않은 것({})으로 둔다(서버 S2FlatKeys.valueOf 와 같음)
  const valuesInside = (path) => {
    if (!parts) parts = readParts();
    if (!parts.has(path)) return null;
    if (!valuesByPath.has(path)) {
      const valueOf = (name) => (/\[\d+\]$/.test(name) && !parts.has(name) ? normalizeConditionValue(formData[name] ?? '') : {});
      valuesByPath.set(path, Array.from(parts.get(path), valueOf).flat()); // 체크박스의 값은 배열이다
    }
    return valuesByPath.get(path);
  };
  const isTarget = (path) => onlyField === null || path === onlyField;
  const leadsToTarget = (path) => onlyField === null || onlyField.startsWith(path);

  /**
   * 규칙들을 재귀적으로 검증한다.
   * @param {Array} currentRules - 현재 레벨의 규칙 리스트
   * @param {string} prefix - 필드명 접두사 (중첩 경로용)
   */
  const validateRules = (currentRules, prefix = '') => {
    // 와일드카드 필드(products[].name)를 컬렉션별로 묶는다
    const wildcardGroups = new Map();
    currentRules.forEach((rule) => {
      const fullPath = prefix + rule.name;
      if (fullPath.includes('[]')) {
        const collectionPrefix = fullPath.substring(0, fullPath.indexOf('[]'));
        pushTo(wildcardGroups, collectionPrefix, rule);
      }
    });

    // 폼에 있는 이 경로의 행 번호들(products[0]… → "0"…)
    const rowIndices = (collectionPath) => {
      if (!leadsToTarget(collectionPath + '[')) return NO_ROWS;
      if (onlyField !== null && Object.prototype.hasOwnProperty.call(formData, onlyField)) {
        // 한 필드만 볼 때는 그 필드가 든 행 하나면 된다
        const match = /^\[(\d+)\]/.exec(onlyField.substring(collectionPath.length));
        return match ? [match[1]] : NO_ROWS;
      }
      if (!rowsByPath) rowsByPath = indexRows(Object.keys(formData));
      return rowsByPath.get(collectionPath) || NO_ROWS;
    };

    // NESTED·EACH: 하위 규칙을 이 경로 아래에서 검증(일반 필드와 와일드카드 행이 함께 씀)
    const validateNested = (check, path) => {
      if (check.type === 'NESTED') {
        if (!leadsToTarget(path + '.')) return;
        validateRules(check.nestedRules || [], path + '.');
      } else {
        rowIndices(path).forEach((idx) => {
          if (leadsToTarget(`${path}[${idx}].`)) validateRules(check.nestedRules || [], `${path}[${idx}].`);
        });
      }
    };

    // 필드 하나의 규칙을 선언 순서대로 판정한다(일반 필드와 와일드카드 행이 함께 씀). owner 는 이 필드를 가진 객체·행의 경로.
    // 같은 필드를 두 번 선언했으면(조건별 규칙 등) 서버처럼 앞 선언의 오류 뒤에 잇는다
    const judgeField = (checks, name, owner) => {
      let field = null;
      checks.forEach((check) => {
        if (check.type === 'NESTED' || check.type === 'EACH') {
          validateNested(check, name);
          return;
        }
        if (!isTarget(name)) return;
        field = field || readField(name, owner);
        if (field.unreadable) {
          // 값은 비었지만 입력한 글자가 있으므로 "필수 입력" 대신 형식 규칙의 문구로, 그런 규칙이 없으면 브라우저의 문구로 알린다
          if (check.type === 'DATE' || check.type === 'NUMBER') errors[name] = [check.message];
          else if (!errors[name]) errors[name] = [field.unreadable];
          return;
        }
        // 목록이나 객체가 펼친 이름(items[0].qty)으로만 있으면 그 자체의 값은 없다. 있는지·몇 개인지 묻는 규칙은 행으로 본다(서버 S2FlatKeys 와
        // 같음). 폼에 행이 하나도 없으면 화면에 없는 필드와 구별할 수 없으므로 서버에 맡긴다
        const absent = field.value === null || field.value === undefined;
        const parts = absent && PRESENCE_OR_SIZE_RULES.has(check.type) ? field.parts || rowIndices(name) : NO_ROWS;
        if (!field.present && parts.size === 0) return;
        if (!validateCheck(parts.size > 0 ? Array.from(parts) : field.value, check, formData, prefix, name, checks)) {
          (errors[name] = errors[name] || []).push(check.message);
        }
      });
    };

    // 와일드카드 그룹 하나를 행별로 검증
    const validateWildcardGroup = (collectionPrefix, groupRules) => {
      rowIndices(collectionPrefix).forEach((idx) => {
        if (!leadsToTarget(`${collectionPrefix}[${idx}]`)) return;
        groupRules.forEach((rule) => {
          // 조건 체크 (조건 필드명에 '[]'가 있으면 현재 아이템 인덱스로 치환하여 평가)
          if (!isConditionSatisfied(rule, formData, prefix, idx, valuesInside)) return;

          const fullPath = prefix + rule.name;
          // "products[].name" -> ".name" 추출 → 실제 필드명: products[0].name
          const suffix = fullPath.substring(fullPath.indexOf('[]') + 2);
          const actualFieldName = collectionPrefix + '[' + idx + ']' + suffix;

          // 행의 하위 객체·목록(products[].address 등)도 하위 규칙으로 검증한다(서버와 같음 — 이전에는 건너뜀)
          judgeField(rule.rules, actualFieldName, `${collectionPrefix}[${idx}]`);
        });
      });
    };

    // 선언 순서대로 처리한다 — 와일드카드 그룹은 그 그룹의 첫 규칙 위치에서 행별로(서버와 같은 오류 순서)
    const processedGroups = new Set();
    currentRules.forEach((rule) => {
      const fullPath = prefix + rule.name;

      if (fullPath.includes('[]')) {
        const collectionPrefix = fullPath.substring(0, fullPath.indexOf('[]'));
        if (!processedGroups.has(collectionPrefix)) {
          processedGroups.add(collectionPrefix);
          validateWildcardGroup(collectionPrefix, wildcardGroups.get(collectionPrefix));
        }
        return;
      }

      if (!leadsToTarget(fullPath)) return;

      // 1. 조건부 검증 로직 가동
      if (!isConditionSatisfied(rule, formData, prefix, null, valuesInside)) return;

      // 2. 규칙 판정
      judgeField(rule.rules, fullPath, prefix.replace(/\.$/, ''));
    });
  };

  validateRules(rules);
  return errors;
};

/** Field names with a displayed error in a form | 폼에서 오류가 표시된 필드 이름 */
const liveInvalid = (form) => {
  if (!form.__s2_live_invalid__) form.__s2_live_invalid__ = new Set();
  return form.__s2_live_invalid__;
};

/**
 * Validates one field of a form and updates only that field's display, without moving focus (live validation).
 * <p>
 * <b>[한국어 설명]</b>
 * </p>
 * 폼의 필드 하나를 검증하고 그 필드의 표시만 초점 이동 없이 갱신합니다(실시간 검증).
 *
 * @function validateLiveField
 * @param {HTMLFormElement} form - Form | 폼
 * @param {string} name - Field name | 필드 이름
 */
const validateLiveField = (form, name) => {
  const rules = readRules(form);
  if (!rules || rules.length === 0) return;
  const { additionalData, editedFields } = lastRuns.get(form) || {};
  const messages = judgeForm(form, rules, null, additionalData, name, editedFields)[name];
  showFieldErrors(form, name, messages);
  if (messages) liveInvalid(form).add(name);
  else liveInvalid(form).delete(name);
};

/**
 * Handles focusout/change/input for live validation (see <code>S2Validator.setLiveMode</code>).
 * <p>
 * <b>[한국어 설명]</b>
 * </p>
 * 실시간 검증용 focusout/change/input 처리기입니다.
 *
 * @function onLiveEvent
 * @param {Event} e - Event | 이벤트
 */
const onLiveEvent = (e) => {
  const el = e.target;
  const form = el && el.form;
  if (!isRulesForm(form)) return;
  if (!el.name || el.name.endsWith('_error')) return;
  const mode = formMember(form, 'dataset').s2Live || liveMode;
  if (mode !== 'blur' && mode !== 'input') return;
  const committed = e.type === 'focusout' || e.type === 'change';
  if (mode === 'input' || committed || liveInvalid(form).has(el.name)) {
    // 다른 곳을 누르는 중에 메시지가 나타나면 누르던 버튼이 밀려 click 이 나지 않는다
    if (committed && pressed && pressed !== el) heldChecks.add(el);
    else validateLiveField(form, el.name);
  }
};

// 마우스로 누르고 있는 요소와, 뗄 때까지 검사를 미룬 칸들. 누른 버튼이 행을 지우고 번호를 다시 매기면 이름이 바뀌므로 이름이 아니라 칸을 기억한다
let pressed = null;
let releaseTimer = 0;
const heldChecks = new Set();
const holdLiveChecks = (e) => {
  pressed = e.target;
  clearTimeout(releaseTimer);
  // 떼는 이벤트가 오지 않는 경우(끌어다 놓기, 목록 상자의 펼친 창)에 대비한다
  releaseTimer = setTimeout(releaseLiveChecks, 1000);
};
const releaseLiveChecks = () => {
  pressed = null;
  clearTimeout(releaseTimer);
  // click 은 mouseup 바로 뒤에 온다
  if (heldChecks.size > 0) setTimeout(runHeldChecks, 0);
};
const runHeldChecks = () => {
  const held = Array.from(heldChecks);
  heldChecks.clear();
  held.forEach((el) => {
    // 그 사이 화면에서 지운 칸은 폼이 없다
    if (isRulesForm(el.form)) validateLiveField(el.form, el.name);
  });
};

// 칸 → 마지막 input 때의 값
const typedValues = new WeakMap();

/**
 * Returns whether a <code>change</code> only repeats an edit already handled on <code>input</code>: a text field fires it
 * again when the user leaves it. Clearing the error a second time would also remove one the application showed in
 * between, such as "this name is taken" from an availability check.
 * <p>
 * <b>[한국어 설명]</b>
 * </p>
 * <code>input</code> 때 이미 처리한 고침을 되풀이하는 <code>change</code> 인지 반환합니다(글자 칸은 벗어날 때 한 번 더 냄). 오류를 또
 * 지우면 그 사이 애플리케이션이 띄운 오류(중복 확인의 "이미 있는 이름" 등)까지 사라집니다.
 *
 * @function isRepeatedEdit
 * @param {Element} el - Edited control | 고친 입력칸
 * @param {string} type - Event type (input, change) | 이벤트 종류
 * @returns {boolean} true if already handled | 이미 처리했으면 true
 */
const isRepeatedEdit = (el, type) => {
  if (type === 'input') {
    typedValues.set(el, el.value);
    return false;
  }
  const repeated = typedValues.has(el) && typedValues.get(el) === el.value;
  typedValues.delete(el);
  return repeated;
};

// 사용자가 누르거나 글쇠를 친 적이 있는 폼
const touchedForms = new WeakSet();
const onFormTouch = (e) => {
  const el = e.target;
  const form = el.form instanceof HTMLFormElement ? el.form : typeof el.closest === 'function' && el.closest('form');
  if (form) touchedForms.add(form);
};

/**
 * Clears the error of a field the user edits before the first validation, that is, one rendered by the server; after
 * that the handlers added by <code>validate</code> do it.
 * <p>
 * Events sent before the user has touched the form (scripts restoring a draft, browser autofill) do not count, so the
 * error is not gone before it has been read.
 * </p>
 *
 * <p>
 * <b>[한국어 설명]</b>
 * </p>
 * 첫 검증 전에 사용자가 고친 필드의 오류, 곧 서버가 그려 준 오류를 지웁니다. 그 뒤로는 <code>validate</code>가 단 처리기가 합니다.
 * <p>
 * 사용자가 폼을 만지기 전에 온 이벤트(쓰던 글을 되살리는 스크립트, 브라우저 자동 채움)는 고친 것으로 보지 않으므로, 오류를 읽기도 전에
 * 사라지지 않습니다.
 * </p>
 *
 * @function onEditBeforeValidation
 * @param {Event} e - Event (input, change) | 이벤트
 */
const onEditBeforeValidation = (e) => {
  const el = e.target;
  const form = el && el.form;
  if (!isRulesForm(form) || el.__s2_val_bound__) return;
  if (!errorKey(el) || errorKey(el).endsWith('_error')) return;
  if (!touchedForms.has(form) || isRepeatedEdit(el, e.type)) return;
  clearEditedField(form, el);
  recheckShownErrors(form, el.name);
};

/**
 * Collects the values the browser would submit for a form (for the rules, conditions and cross-field validation).
 * <p>
 * Same as the HTML form submission: disabled controls (also inside a disabled <code>fieldset</code>) are left out, controls
 * linked with the <code>form</code> attribute are included, and of the buttons only the clicked one counts. A name whose
 * controls are all left out is not in the map, so it is treated as a field that is not on the page.
 * </p>
 *
 * <p>
 * <b>[한국어 설명]</b>
 * </p>
 * 브라우저가 폼을 제출할 때 보내는 값을 모읍니다 (규칙·조건·교차 필드 검증용).
 * <p>
 * HTML 폼 제출과 같습니다: 비활성 입력칸(비활성 <code>fieldset</code> 안 포함)은 빼고, <code>form</code> 속성으로 연결된 입력칸은
 * 넣으며, 버튼은 누른 것만 봅니다. 입력칸이 모두 빠진 이름은 결과에 없으므로 화면에 없는 필드로 다룹니다.
 * </p>
 *
 * @function getFormData
 * @param {HTMLFormElement} form - Form element | 폼 요소
 * @param {HTMLElement} [submitter] - The clicked submit button | 누른 제출 버튼
 * @returns {Object} Field name to value map, without a prototype | 필드 이름: 값 맵(프로토타입 없음)
 */
const getFormData = (form, submitter = null) => {
  const controls = new Map();
  controlsOf(form).forEach((el) => {
    if (el.name && isSubmitted(el, submitter)) pushTo(controls, el.name, el);
  });
  const data = Object.create(null); // collectErrors 의 errors 와 같은 까닭
  controls.forEach((elements, name) => {
    data[name] = getFieldValue(elements);
  });
  return data;
};

const typeOf = (el) => String(el.type || '').toLowerCase();

// form.elements 에 들지만 값이 전송되지 않는 종류(버튼은 누른 것만 전송)
const UNSUBMITTED_TYPES = new Set(['submit', 'button', 'reset', 'image', 'fieldset', 'output']);

const isSubmitted = (el, submitter) => {
  if (submitter && el === submitter) return true;
  if (UNSUBMITTED_TYPES.has(typeOf(el)) || el.tagName === 'OBJECT') return false;
  return typeof el.matches === 'function' ? !el.matches(':disabled') : !el.disabled;
};

/**
 * Returns the names the browser would submit. Unlike getFormData it leaves out a checkbox, radio or select with nothing
 * chosen, whose name is not sent either, and adds the field behind a Spring marker (<code>_items[0].picked</code>,
 * <code>!items[0].picked</code>), which the server binds even then.
 * <p>
 * <b>[한국어 설명]</b>
 * </p>
 * 브라우저가 전송할 이름들을 반환합니다. getFormData 와 달리, 고른 것이 없어 이름도 전송되지 않는 체크박스·라디오·선택 목록은 빼고, 그래도 서버가
 * 바인딩하는 Spring 표시자의 필드는 넣습니다.
 *
 * @function sentNames
 * @param {HTMLFormElement} form - Form element | 폼 요소
 * @param {HTMLElement} [submitter] - The clicked submit button | 누른 제출 버튼
 * @returns {string[]} Field names | 필드 이름들
 */
const sentNames = (form, submitter) => {
  const isChosen = (el) => {
    const type = typeOf(el);
    if (type === 'checkbox' || type === 'radio') return el.checked;
    return !type.startsWith('select-') || !el.options || Array.from(el.options).some(isSelectable);
  };
  const names = [];
  controlsOf(form).forEach((el) => {
    if (!el.name || !isSubmitted(el, submitter) || !isChosen(el)) return;
    names.push(el.name);
    if (/^[_!]/.test(el.name)) names.push(el.name.slice(1));
  });
  return names;
};

/**
 * Determines whether the conditions set in the rule are satisfied by comparing with current form data.
 * <p>
 * Each condition compares with its operator ({@code op}, default EQ; see evaluateCondition). For array data
 * (checkboxes, etc.), EQ/IN check for inclusion.
 * Implements OR logic between condition groups and AND logic within each group.
 * Normalizes Boolean, Enum, Number, and String values for consistent comparison.
 * </p>
 *
 * <p>
 * <b>[한국어 설명]</b>
 * </p>
 * 규칙에 설정된 조건(conditions)을 현재 폼 데이터와 비교하여 만족 여부를 판단합니다.
 * <p>
 * 각 조건은 연산자({@code op}, 기본 EQ, evaluateCondition 참고)로 비교하며, 배열(체크박스 등) 데이터에서 EQ/IN 은 포함 여부를
 * 확인합니다.
 * 조건 그룹 간에는 OR 로직을, 각 그룹 내에서는 AND 로직을 적용합니다.
 * Boolean, Enum, Number, String 값을 정규화하여 일관된 비교를 수행합니다.
 * </p>
 *
 * @param {Object} rule - Validation rule object | 검증 규칙 객체
 * @param {Object} formData - Current form data object | 현재 폼의 데이터 객체
 * @param {string} prefix - Field name prefix (for nested paths) | 필드명 접두사 (중첩 경로용)
 * @param {string|number} [wildcardIndex] - Current wildcard item's index. When given, a condition
 *   field name containing "[]" (e.g. "items[].type") is resolved against this item (e.g.
 *   "items[3].type") instead of being looked up as a literal, always-undefined key. | 현재
 *   와일드카드 아이템의 인덱스. 지정되면 조건의 필드명에 포함된 "[]"(예: "items[].type")를 해당
 *   아이템 기준으로 치환하여(예: "items[3].type") 조회합니다.
 * @param {Function} [valuesInside] - path → the values of a list or object that has no value under its own name, only names
 *   inside it (<code>items[0].qty</code>); null if there are none | 경로 → 그 이름의 값 없이 안쪽 이름만 있는 목록·객체의 값들. 없으면 null
 * @returns {boolean} True if conditions are satisfied or no conditions exist, false otherwise | 조건을 만족하거나 조건이 없으면 true, 만족하지 않으면 false
 */
const isConditionSatisfied = (rule, formData, prefix = '', wildcardIndex = null, valuesInside = () => null) => {
  // 조건이 없으면 항상 검증 수행
  if (!rule.conditions || rule.conditions.length === 0) return true;

  // OR 연산: 하나라도 만족하는 그룹(AND 그룹)이 있으면 true
  return rule.conditions.some((group) => {
    // AND 연산: 그룹 내 모든 조건이 일치해야 함
    return group.every((cond) => {
      let condField = cond.field;
      if (wildcardIndex !== null && condField.includes('[]')) {
        const bracketIndex = condField.indexOf('[]');
        condField =
          condField.substring(0, bracketIndex) +
          '[' +
          wildcardIndex +
          ']' +
          condField.substring(bracketIndex + 2);
      }
      // Look the field up in the current object, then in each outer object up to the root, while empty (same order as
      // the server's S2Condition). | 값이 비어 있으면 현재 객체 → 바깥 객체들 → 루트 순서로 조회 (서버 S2Condition 과 같은 순서)
      let actual = null;
      // 와일드카드 행에서 이름만 쓴 조건은 그 행(items[0].)부터 찾는다(비교 대상 필드와 같은 순서)
      const inRow = wildcardIndex !== null && !cond.field.includes('[]');
      let scope = inRow ? `${prefix}${rule.name.substring(0, rule.name.indexOf('[]'))}[${wildcardIndex}].` : prefix;
      let isRow = inRow;
      for (;;) {
        const candidate = normalizeConditionValue(formData[scope + condField]);
        if (!isEmptyConditionValue(candidate)) {
          actual = candidate;
          break;
        }
        // 체크하지 않은 체크박스는 전송되지 않지만 Spring 표시자(_agree)가 함께 있으면 서버에서 false 가 된다
        if (isBooleanCriterion(cond.value) && Object.prototype.hasOwnProperty.call(formData, `_${scope}${condField}`)) {
          actual = 'false';
          break;
        }
        // 폼에는 목록(items)이라는 이름의 칸이 없고 행의 칸(items[0].qty)만 있다
        actual = valuesInside(scope + condField);
        if (actual || !scope) break;
        scope = isRow ? prefix : parentPrefix(scope);
        isRow = false;
      }
      return evaluateCondition(cond.op || 'EQ', actual, cond.value);
    });
  });
};

const isBooleanCriterion = (value) => typeof value === 'boolean' || (Array.isArray(value) && value.some((v) => typeof v === 'boolean'));

/**
 * Empty for conditions: null, '' or an empty array (unchecked group), same as the server's S2Condition.
 * <p>
 * <b>[한국어 설명]</b>
 * </p>
 * 조건에서의 빈 값: null, '' 또는 빈 배열(체크 안 한 그룹). 서버 S2Condition 과 같습니다.
 *
 * @param {*} value - Normalized value | 정규화한 값
 * @returns {boolean} Whether the value is empty | 빈 값 여부
 */
const isEmptyConditionValue = (value) =>
  value === null || value === undefined || value === '' || (Array.isArray(value) && value.length === 0);

/**
 * Compares one field value with one condition value. A numeric condition value compares by magnitude, so "1", "1.0" and
 * 1 are equal; anything else compares as text, so "01" and "1" differ (same as the server's S2Condition).
 * <p>
 * <b>[한국어 설명]</b>
 * </p>
 * 필드 값 하나를 조건 값 하나와 비교합니다. 조건 값이 숫자면 크기로 비교하여 "1", "1.0", 1 이 같고, 그 밖은 글자로 비교하여
 * "01" 과 "1" 은 다릅니다 (서버 S2Condition 과 같음).
 *
 * @param {string|null} actual - Normalized field value | 정규화한 필드 값
 * @param {*} criterion - The condition value from the rules JSON | 규칙 JSON 의 조건 값
 * @returns {boolean} Whether they are equal | 같은지 여부
 */
const matchesCondition = (actual, criterion) => {
  if (typeof criterion === 'boolean') {
    // 체크박스가 보내는 글자(on 등)를 Spring 의 불리언 변환과 같게 본다
    return (criterion ? TRUE_TEXTS : FALSE_TEXTS).includes(String(actual).toLowerCase());
  }
  if (typeof criterion === 'number') {
    const cmp = compareExactDecimal(actual, criterion);
    if (!Number.isNaN(cmp)) return cmp === 0;
  }
  return actual === normalizeConditionValue(criterion);
};

const TRUE_TEXTS = ['true', 'on', 'yes', '1'];
const FALSE_TEXTS = ['false', 'off', 'no', '0'];

/**
 * Judges one condition operator (replicates server S2Condition, see S2Operator).
 * <p>
 * <b>[한국어 설명]</b>
 * </p>
 * 조건 연산자 하나를 판정합니다 (서버 S2Condition 복제, S2Operator 참고).
 *
 * @param {string} op - EQ, NE, GT, GTE, LT, LTE, IN, NOT_IN, EMPTY, NOT_EMPTY
 * @param {*} actual - Normalized field value, null when empty; an array for groups | 정규화한 필드 값 (비면 null, 그룹은 배열)
 * @param {*} criterion - The condition value from the rules JSON | 규칙 JSON 의 조건 값
 * @returns {boolean} Whether the condition is satisfied | 충족 여부
 */
const evaluateCondition = (op, actual, criterion) => {
  const values = Array.isArray(actual) ? actual : [actual];
  const isEqual = () => {
    // Blank text means an empty field, like null | 빈 글자는 null 처럼 빈 필드를 뜻함
    const empty = criterion === null || criterion === undefined || (typeof criterion === 'string' && criterion.trim() === '');
    if (actual === null || empty) return actual === null && empty;
    return values.some((v) => matchesCondition(v, criterion));
  };
  const isIn = () => {
    if (actual === null || !Array.isArray(criterion)) return false;
    return values.some((v) => criterion.some((c) => matchesCondition(v, c)));
  };
  switch (op) {
    case 'EQ':
      return isEqual();
    case 'NE':
      return !isEqual();
    case 'IN':
      return isIn();
    case 'NOT_IN':
      return !isIn();
    case 'EMPTY':
      return actual === null;
    case 'NOT_EMPTY':
      return actual !== null;
    case 'GT':
    case 'GTE':
    case 'LT':
    case 'LTE': {
      if (actual === null || Array.isArray(actual)) return false;
      // 정확한 십진 비교(서버 S2Condition 과 같은 방식)
      const cmp = compareExactDecimal(actual, criterion);
      if (Number.isNaN(cmp)) return false;
      if (op === 'GT') return cmp > 0;
      if (op === 'GTE') return cmp >= 0;
      if (op === 'LT') return cmp < 0;
      return cmp <= 0;
    }
    default:
      // Unknown operator (newer server): not satisfied, so conditional rules are skipped; the server still validates. | 모르는 연산자(더 새 서버): 불충족으로 보아 조건부 규칙을 건너뜀. 서버 검증은 그대로 수행됨
      return false;
  }
};

/**
 * Returns the prefix of the enclosing object: {@code "order.lines[0]."} → {@code "order."} → {@code ""}.
 *
 * @function parentPrefix
 * @param {string} prefix - A nested prefix ending with "." | "."로 끝나는 중첩 접두사
 * @returns {string} The parent prefix | 부모 접두사
 */
const parentPrefix = (prefix) => {
  const trimmed = prefix.endsWith('.') ? prefix.slice(0, -1) : prefix;
  const dot = trimmed.lastIndexOf('.');
  return dot < 0 ? '' : trimmed.slice(0, dot + 1);
};

/**
 * Normalizes condition values for consistent comparison (Boolean, String, etc.).
 * <p>
 * Boolean values are normalized to "true"/"false" (lowercase).
 * String values are trimmed and Boolean strings are normalized.
 * Other values are converted to string.
 * </p>
 *
 * <p>
 * <b>[한국어 설명]</b>
 * </p>
 * 조건 비교를 위해 Boolean, String 등의 값을 정규화합니다.
 * <p>
 * Boolean 값은 "true"/"false" (소문자)로 정규화되고,
 * String 값은 공백이 제거되며 Boolean 문자열은 소문자로 정규화됩니다.
 * 다른 타입은 문자열로 변환됩니다.
 * </p>
 *
 * @function normalizeConditionValue
 * @param {any} val - Value to normalize | 정규화할 값
 * @returns {string|null} Normalized value | 정규화된 값
 */
const normalizeConditionValue = (val) => {
  if (val === null || val === undefined) {
    return null;
  }

  // Arrays (checkbox group, multi-select) keep their elements for "contains" checks; joining them into "a,b" broke
  // conditions when several boxes were checked. | 배열(체크박스 그룹, 다중 선택)은 "포함" 판정을 위해 요소를 유지. "a,b"로 합치면 여러 개를
  // 체크했을 때 조건이 깨졌음
  if (Array.isArray(val)) {
    return val.map(normalizeConditionValue);
  }

  // Boolean 처리: true -> "true", false -> "false"
  if (typeof val === 'boolean') {
    return val ? 'true' : 'false';
  }

  // String 처리: 공백 제거, Boolean 문자열 정규화
  if (typeof val === 'string') {
    const trimmed = val.trim();
    if (trimmed.toLowerCase() === 'true') {
      return 'true';
    }
    if (trimmed.toLowerCase() === 'false') {
      return 'false';
    }
    return trimmed;
  }

  // Number 및 기타: 문자열로 변환
  return String(val);
};

/**
 * Extracts the submitted value of a field from its controls (all of the same name, already without unsubmitted ones).
 * <p>
 * Radio: the checked value. Checkbox: an array of the checked values. When none is checked, a hidden input of the same
 * name (the "unchecked" default) is used. Multiple select: an array. <code>&lt;input type="file" multiple&gt;</code>: an
 * array of file names. Several other inputs of the same name: an array of all their values. A single input: its value, or
 * null when empty. Line breaks are returned as CRLF (two characters), the way a form submits them.
 * </p>
 *
 * <p>
 * <b>[한국어 설명]</b>
 * </p>
 * 필드의 입력칸들(같은 이름 전부, 전송되지 않는 것은 이미 제외)에서 전송되는 값을 꺼냅니다.
 * <p>
 * 라디오: 선택한 값. 체크박스: 체크한 값의 배열. 아무것도 고르지 않았으면 같은 이름의 히든 입력칸(미체크 기본값)의 값을 씁니다. 다중 선택:
 * 배열. <code>&lt;input type="file" multiple&gt;</code>: 파일 이름 배열. 그 밖의 같은 이름 입력칸 여러 개: 모든 값의 배열. 입력칸 하나:
 * 그 값, 비었으면 null. 여러 줄 입력의 줄바꿈은 폼 제출과 같이 CRLF(두 글자)로 돌려줍니다.
 * </p>
 *
 * @function getFieldValue
 * @param {Array} elements - Field elements | 필드 요소들
 * @returns {string|Array|null} Field value | 필드 값
 */
const getFieldValue = (elements) => {
  if (!elements || elements.length === 0) return null;

  const isChoice = (el) => typeOf(el) === 'radio' || typeOf(el) === 'checkbox';
  const choices = elements.filter(isChoice);
  const others = elements.filter((el) => !isChoice(el));
  if (choices.length > 0) {
    // 그룹 내에 하나의 라디오 버튼이라도 있으면 전체를 라디오 그룹으로 처리
    const radio = choices.some((el) => typeOf(el) === 'radio');
    const checked = choices.filter((el) => el.checked && (!radio || typeOf(el) === 'radio')).map((el) => el.value);
    if (checked.length > 0) return radio ? checked[0] : checked;
    if (others.length === 0) return null;
  }
  if (others.length === 1) return getControlValue(others[0]);
  // 같은 이름의 입력칸이 여럿이면 모두 전송된다(서버의 목록) — 빈 칸도 빈 문자열로 전송됨
  const values = [];
  others.forEach((el) => {
    const value = getControlValue(el);
    if (Array.isArray(value)) values.push(...value);
    else if (value !== null || typeOf(el) !== 'file') values.push(value === null ? '' : value);
  });
  return values;
};

const isSelectable = (option) => option.selected && !option.disabled && !(option.parentElement && option.parentElement.disabled);

/** 라디오·체크박스가 아닌 입력칸 하나의 값. 비었으면 null, 여러 값을 고르는 입력칸은 배열 */
const getControlValue = (el) => {
  const type = typeOf(el);
  if (type === 'select-multiple') {
    return Array.from(el.options).filter(isSelectable).map((option) => option.value);
  }
  // 비활성 option 이 선택돼 있으면(안내 문구 등) 전송되는 값이 없다
  if (type === 'select-one' && el.options && el.selectedIndex >= 0 && !isSelectable(el.options[el.selectedIndex])) return null;
  // 파일 칸은 서버와 같이 파일 이름으로 판정한다(한 개짜리 칸의 value 에는 "C:\fakepath\" 가 앞에 붙는다)
  if (type === 'file' && el.files) {
    const names = Array.from(el.files, (file) => file.name);
    if (names.length === 0) return null;
    return el.multiple ? names : names[0];
  }
  // text, password, email, number, tel, select-one 등 일반 입력 필드
  // 전송되는 원래 값을 유지 (상한 규칙이 공백 포함 길이로 판정하도록). 공백만인 값도 그대로 두고 validateCheck 가 빈 값으로 판정
  // 브라우저는 줄바꿈을 CRLF 로 바꿔 보내므로(HTML 표준) 같은 값으로 판정한다 — '\n' 한 글자로 세면 서버에서만 길이를 넘는다
  const val = el.value;
  if (val === undefined || val === null || val === '') return null;
  return typeof val === 'string' ? val.replace(/\r\n|\r|\n/g, '\r\n') : val;
};

/**
 * Resolves the target field value from formData for cross-field comparison rules
 * (DATE_AFTER, DATE_BEFORE, EQUALS_FIELD).
 * <p>
 * Supports:
 * 1. Relative field names within the same array item (e.g., targetKey="start" for field="items[0].end")
 * 2. Wildcard array paths (e.g., targetKey="items[].start" -> resolved to "items[0].start")
 * 3. Exact indexed paths (e.g., targetKey="items[0].start")
 * 4. Nested object prefix paths (e.g., prefix="user." + targetKey="password")
 * 5. Fallback to root-level form fields
 * </p>
 *
 * <p>
 * <b>[한국어 설명]</b>
 * </p>
 * 교차 필드 검증 규칙(DATE_AFTER, DATE_BEFORE, EQUALS_FIELD)을 위해 formData에서 기준 필드 값을 조회합니다.
 * 같은 행 내부의 상대 필드명("start"), 와일드카드 표기("items[].start"), 중첩 객체 접두사 및 루트 필드를 모두 지원합니다.
 *
 * @function getTargetFieldValue
 * @param {string} targetKey - The target field name or wildcard path | 기준 필드명 또는 와일드카드 경로
 * @param {Object} formData - Form data map | 전체 폼 데이터 맵
 * @param {string} prefix - Current path prefix | 현재 경로 접두사
 * @param {string} currentFieldName - Full name of the field currently being validated | 현재 검증 중인 필드의 전체 이름
 * @returns {any} Target field value, or undefined if not found | 기준 필드 값 (없으면 undefined)
 */
/** 비교 대상으로 쓸 수 없는 빈 값: null·undefined, 공백만인 문자열, 빈 배열 */
const isEmptyTargetValue = (value) =>
  value === null || value === undefined || (typeof value === 'string' && value.trim() === '') ||
  (Array.isArray(value) && value.length === 0);

const getTargetFieldValue = (targetKey, formData, prefix = '', currentFieldName = '') => {
  // Trim the looked-up string, matching the server (S2Rule.resolveTargetValue). | 서버(S2Rule.resolveTargetValue)와 같도록 조회한 문자열 값의 앞뒤 공백 제거
  const found = lookupTargetFieldValue(targetKey, formData, prefix, currentFieldName);
  return typeof found === 'string' ? found.trim() : found;
};

const lookupTargetFieldValue = (targetKey, formData, prefix = '', currentFieldName = '') => {
  if (!targetKey || !formData) return undefined;

  // 서버(S2Rule.lookupTargetValue)·조건 조회와 같이, 키가 있어도 값이 비어 있으면 다음(바깥) 후보로 넘어간다
  const has = (key) =>
    Object.prototype.hasOwnProperty.call(formData, key) && !isEmptyTargetValue(formData[key]);

  const keyStr = String(targetKey);

  // 1. 현재 필드가 컬렉션/배열 인덱스를 포함하는지 확인 (예: "items[0].end" -> itemPrefix: "items[0].", currentIndex: "0")
  let itemPrefix = '';
  let currentIndex = null;
  if (currentFieldName) {
    const match = currentFieldName.match(/^(.*\[([^[\]]+)\])(?:\.|$)/);
    if (match) {
      itemPrefix = match[1] + '.';
      currentIndex = match[2];
    }
  }

  // 2. targetKey가 "[]" 와일드카드를 포함하는 경우 (예: "items[].start")
  if (keyStr.includes('[]')) {
    // 검증 중인 이름이 그 컬렉션의 행이면(items[1].subs[0].end) 그 행에서만 찾는다
    const rowStart = prefix + keyStr.slice(0, keyStr.indexOf('[]') + 1);
    if (currentFieldName.startsWith(rowStart)) {
      const index = currentFieldName.slice(rowStart.length, currentFieldName.indexOf(']', rowStart.length));
      const inRow = prefix + keyStr.replace('[]', `[${index}]`);
      return has(inRow) ? formData[inRow] : null;
    }
    if (currentIndex !== null) {
      // "items[].start" -> "items[0].start"로 치환
      const resolvedWithIndex = keyStr.replace('[]', `[${currentIndex}]`);
      if (has(resolvedWithIndex)) {
        return formData[resolvedWithIndex];
      }
      if (prefix && has(prefix + resolvedWithIndex)) {
        return formData[prefix + resolvedWithIndex];
      }
    }
    // 동일 컬렉션 내 상대 경로로 변환 (예: "items[].start" -> "start" -> "items[0].start")
    const bracketIndex = keyStr.indexOf('[]');
    let suffix = keyStr.substring(bracketIndex + 2);
    if (suffix.startsWith('.')) suffix = suffix.substring(1);
    if (itemPrefix && has(itemPrefix + suffix)) {
      return formData[itemPrefix + suffix];
    }
  }

  // 3. 서버(S2Rule.lookupTargetValue)와 같은 순서로 찾는다: 가장 가까운 객체부터 바깥으로(자기 객체 → 행 → 그 위 부모 …).
  //    이전에는 행(itemPrefix)을 자기 객체(prefix)보다 먼저 봐서, 행 안 중첩 객체(items[0].period.end 의 "start")가
  //    같은 이름의 행 필드(items[0].start)를 골라 서버와 판정이 갈렸다
  const scopes = [];
  const addScope = (scope) => {
    if (scope && !scopes.includes(scope)) scopes.push(scope);
  };
  // 와일드카드 행(items[0].)이 자기 객체보다 안쪽이면 행이 가장 가깝다(예: prefix "a.", 필드 "a.items[0].x").
  // 이름에 번호로 적은 행이 더 있으면(items[0].subs[1].x) 안쪽 행부터 바깥 행으로
  let row = itemPrefix;
  while (row.length > prefix.length && row.startsWith(prefix)) {
    addScope(row);
    const outer = /^(.*\[[^[\]]+\]\.)./.exec(row);
    row = outer ? outer[1] : '';
  }
  // 자기 객체에서 바깥으로: "items[0].period." → "items[0]." → …
  for (let scope = prefix; scope; scope = parentPrefix(scope)) addScope(scope);
  addScope(itemPrefix);
  // 짧게 적은 이름이 검증 중인 필드 자신이면 건너뛴다(행의 start 를 바깥의 start 와 비교).
  // 번호까지 적은 경로(items[0].start)와 바깥 객체에서부터 적은 경로(sub.start)는 자신을 가리킬 수 있다
  const isSelf = (scope) =>
    scope !== '' && scope.length >= prefix.length && !keyStr.includes('[') && scope + keyStr === currentFieldName;
  for (const scope of scopes) {
    if (!isSelf(scope) && has(scope + keyStr)) {
      return formData[scope + keyStr];
    }
  }

  // 5. 루트 레벨 필드 직접 탐색
  if (has(keyStr)) {
    return formData[keyStr];
  }

  // 6. 폴백
  // 폴백: 일반 객체가 아닌 데이터(hasOwnProperty 가 통하지 않는 호스트 객체 등)는 직접 읽는다.
  // 모든 후보가 비어 있으면 대상 값이 없는 것(서버와 같이 null)
  const fallback = (isSelf(prefix) ? null : formData[prefix + keyStr]) ?? formData[keyStr];
  return isEmptyTargetValue(fallback) ? null : fallback;
};

/**
 * Validates an individual check.
 * <p>
 * Executes validation logic based on rule type. Supports numeric comparison,
 * string length/pattern matching, date comparison, cross-field validation, and more.
 * Empty values pass all checks except REQUIRED, ASSERT_TRUE, and ASSERT_FALSE.
 * </p>
 *
 * <p>
 * <b>[한국어 설명]</b>
 * </p>
 * 개별 체크를 검증합니다.
 * <p>
 * 규칙 타입에 따라 검증 로직을 실행합니다. 숫자 비교, 문자열 길이/패턴 매칭,
 * 날짜 비교, 필드 간 교차 검증 등을 지원합니다.
 * 빈 값은 REQUIRED, ASSERT_TRUE, ASSERT_FALSE를 제외한 모든 검사를 통과합니다.
 * </p>
 *
 * @function validateCheck
 * @param {any} value - Field value | 필드 값
 * @param {Object} rule - Rule object {type, value, regex, message} | 규칙 객체 {type, value, regex, message}
 * @param {Object} formData - Complete form data map | 전체 폼 데이터 맵
 * @param {string} prefix - Field name prefix (for nested paths) | 필드명 접두사 (중첩 경로용)
 * @param {string} [fieldName] - Full field name, used only for the "unsupported rule type" diagnostic log | 전체 필드명, "미지원 규칙 타입" 진단 로그에만 사용
 * @param {Array} [fieldRules] - All rules of the field, used only for diagnostic logs | 그 필드의 모든 규칙, 진단 로그에만 사용
 * @returns {boolean} Validity status | 유효 여부
 */
const validateCheck = (value, rule, formData, prefix = '', fieldName = '', fieldRules = []) => {
  // Trim string values before judging, matching the server (S2Rule.trimIfString). | 서버(S2Rule.trimIfString)와 같도록 판정 전 문자열 값의 앞뒤 공백 제거
  // 상한 규칙(LENGTH·MAX_LENGTH·MAX_BYTE)은 서버와 같이 전송될 원래 값으로 판정
  const rawValue = value;
  if (typeof value === 'string') {
    value = value.trim();
  }

  // 여러 값(체크박스 그룹·다중 선택 등 배열)은 서버(S2Rule)와 같이 요소별로 판정. 빈 값이 아닌 요소가 있어야 값이 있는 것
  if (Array.isArray(value) && rule.type !== 'ASSERT_TRUE' && rule.type !== 'ASSERT_FALSE') {
    const present = value.filter((v) => !isBlankValue(v));
    if (rule.type === 'REQUIRED') {
      return present.length > 0;
    }
    if (ELEMENT_WISE_RULES.has(rule.type)) {
      // 공백만인 요소도 상한 규칙은 원래 길이로 판정하므로 null 이 아닌 모든 요소를 본다(서버 S2Rule 과 같음)
      return value
        .filter((v) => v !== null && v !== undefined)
        .every((v) => validateCheck(v, rule, formData, prefix, fieldName));
    }
    if (present.length === 0) {
      // 빈 요소만 들었어도 개수는 그대로다(서버 S2Rule 과 같음)
      return rule.type !== 'MAX_SIZE' || value.length <= parseInt(rule.value);
    }
  }

  // ASSERT_TRUE, ASSERT_FALSE는 null이나 빈 값이어도 검증을 수행해야 함 (체크 안 된 상태를 잡아야 하므로)
  // 빈 배열(아무것도 고르지 않은 다중 선택)도 서버(S2Util.isEmpty)와 같이 빈 값
  if (
    (value === null || value === '' || value === undefined || (Array.isArray(value) && value.length === 0)) &&
    rule.type !== 'ASSERT_TRUE' &&
    rule.type !== 'ASSERT_FALSE'
  ) {
    if (rule.type === 'REQUIRED') return false; // REQUIRED만 실패, 나머지 empty 무시
    // 공백만인 문자열은 그대로 저장될 수 있으므로 상한 규칙은 원래 길이가 기준을 넘는지 본다(서버 S2Rule 과 같음)
    if (typeof rawValue === 'string' && rawValue !== '') {
      if (rule.type === 'LENGTH' || rule.type === 'MAX_LENGTH') return rawValue.length <= parseInt(rule.value);
      if (rule.type === 'MAX_BYTE') return new Blob([rawValue]).size <= parseInt(rule.value);
    }
    return true;
  }

  // ASSERT_TRUE, ASSERT_FALSE는 단일 값(체크박스 하나 등)에 대해서만 유효함
  // 여러 개가 선택된 경우(배열 길이가 1보다 큰 경우)는 불리언 판단이 부적절하므로 실패(false) 처리
  if (
    Array.isArray(value) &&
    value.length > 1 &&
    (rule.type === 'ASSERT_TRUE' || rule.type === 'ASSERT_FALSE')
  ) {
    return false;
  }

  // 배열인 경우 (체크박스 그룹 등) 첫 번째 값을 기준으로 판단
  const firstValue = Array.isArray(value) ? (value.length > 0 ? value[0] : null) : value;

  switch (rule.type) {
    case 'REQUIRED':
      // 서버(S2Util.isEmpty)와 동일하게 숫자 0과 boolean false는 "값 있음"으로 취급함(단순 truthy
      // 판단(!!value)은 0/false를 falsy로 봐서 additionalData로 원시값이 들어오면 오판했었음) |
      // Matches the server (S2Util.isEmpty): numeric 0 and boolean false count as "present", unlike
      // a plain truthy check (!!value) which treats them as falsy and misjudges raw additionalData values.
      if (Array.isArray(value)) return value.length > 0;
      if (typeof value === 'string') return value.trim().length > 0;
      return value !== null && value !== undefined;
    case 'ASSERT_TRUE':
      // 체크박스는 'on' 또는 'true' (문자열/불리언) 일 때 통과. value="1"·"yes" 도 Spring 이 true 로 바꾸므로 통과
      if (firstValue === true) return true;
      if (typeof firstValue === 'string') {
        return TRUE_TEXTS.includes(firstValue.trim().toLowerCase());
      }
      return false;
    case 'ASSERT_FALSE':
      // 체크박스가 체크되지 않았거나 (null/undefined/빈문자열), 명시적 false/off일 때 통과
      if (firstValue === false || firstValue === null || firstValue === undefined) return true;
      if (typeof firstValue === 'string') {
        const trimmed = firstValue.trim().toLowerCase();
        return trimmed === '' || FALSE_TEXTS.includes(trimmed);
      }
      return false;
    case 'LENGTH':
      return String(rawValue).length === parseInt(rule.value);
    case 'MIN_LENGTH':
      return String(value).length >= parseInt(rule.value);
    case 'MAX_LENGTH':
      return String(rawValue).length <= parseInt(rule.value);
    case 'MIN_BYTE':
      return new Blob([String(value)]).size >= parseInt(rule.value);
    case 'MAX_BYTE':
      return new Blob([String(rawValue)]).size <= parseInt(rule.value);
    case 'MIN_SIZE':
      return sizeOfValue(value) >= parseInt(rule.value);
    case 'MAX_SIZE':
      return sizeOfValue(value) <= parseInt(rule.value);
    case 'MIN_VALUE':
      // 정확한 십진 비교(서버 BigDecimal 과 같음). 숫자가 아니면 NaN 이라 항상 false
      return compareExactDecimal(value, rule.value) >= 0;
    case 'MAX_VALUE':
      return compareExactDecimal(value, rule.value) <= 0;
    case 'EMAIL':
      if (String(value).length > EMAIL_MAX_LENGTH) return false;
    // 형식은 아래에서 정규식으로 검사
    case 'REGEX':
    case 'NUMBER':
    case 'TEXT_INTACT':
    case 'TEXT_COMBINE':
    case 'MPHONE_NO':
    case 'TEL_NO':
    case 'INTERNATIONAL_TEL_NO':
    case 'ZIP':
    case 'LOGIN_ID':
    case 'PASSWORD':
    case 'PASSWORD_ANSWR':
    case 'NWINO': {
      const rawRegex = rule.regex || rule.value; // REGEX는 value, 나머지 regex
      if (!rawRegex) return false;
      try {
        // Always wrap to mirror Java matcher.matches(): one-sided anchors (^\d+) or anchors on a single alternative (^a|b$) would otherwise allow partial matches. | Java matcher.matches()와 같도록 항상 감쌈: 한쪽 앵커(^\d+)나 대체 한 갈래에만 걸린 앵커(^a|b$)는 부분 일치를 허용하기 때문
        return fullMatchRegExp(String(rawRegex)).test(String(value));
      } catch (e) {
        console.error(
          `[S2Validator] 정규식 패턴 평가 중 오류가 발생했습니다: "${rawRegex}" (필드: "${fieldName}")`,
          e
        );
        return false;
      }
    }
    case 'BIZRNO': {
      const text = String(value);
      if (!rule.regex || !fullMatchRegExp(rule.regex).test(text)) return false;
      // Check digit only when the rule criterion is true, same as server S2Rule.isChecksumEnabled. | 검증번호 검사는 규칙 기준값이 true 일 때만 수행 (서버 S2Rule.isChecksumEnabled 와 동일)
      return !isChecksumEnabled(rule.value) || isBizrnoChecksumValid(text);
    }
    case 'JUMIN':
      // Check digit only when the rule criterion is true, same as server S2Rule.isChecksumEnabled. | 검증번호 검사는 규칙 기준값이 true 일 때만 수행 (서버 S2Rule.isChecksumEnabled 와 동일)
      return validateJumin(String(value), isChecksumEnabled(rule.value));
    case 'DATE':
      return validateDate(value); // 문자열/날짜 객체 지원
    case 'DATE_AFTER':
    case 'DATE_BEFORE': {
      const targetRaw = getTargetFieldValue(rule.value, formData, prefix, fieldName);
      if (!targetRaw) return true;
      const moment = momentOf(value);
      const target = momentOf(targetRaw);
      // 날짜로 볼 수 없으면 서버와 같이 형식 검사(DATE)에 맡기고 통과
      if (!moment || !target || moment.timeOnly !== target.timeOnly) {
        // 비교 대상만 잘못 적힌 글자이거나, 잘못 적힌 글자를 DATE 가 오류로 알리면 선언은 맞다
        if (moment ? target : !fieldRules.some((each) => each.type === 'DATE')) warnNotCompared(rule, fieldName);
        return true;
      }
      return rule.type === 'DATE_AFTER' ? moment.at >= target.at : moment.at <= target.at;
    }
    case 'EQUALS_FIELD': {
      const eqValue = getTargetFieldValue(rule.value, formData, prefix, fieldName);
      return (
        value === eqValue ||
        (Array.isArray(value) && Array.isArray(eqValue) && hasSameValues(value, eqValue)) ||
        (value instanceof Date && eqValue instanceof Date && value.getTime() === eqValue.getTime())
      );
    }
    default:
      // 모르는 규칙 타입은 무조건 통과(fail-open)시키지 않고 실패 처리함 — 조용히 통과되면 서버가
      // 거부하는 값이 클라이언트에서만 통과된 것처럼 보여서 더 위험함. 대신 개발자가 바로 원인을 알고
      // s2.validator.js에 케이스를 추가할 수 있도록 console.error로 필드명/타입을 명확히 남긴다. |
      // Unknown rule types now fail closed instead of silently passing (fail-open) — a silent pass would
      // let data through client-side that the server rejects. console.error surfaces the exact field and
      // rule type so a developer can immediately add the missing case to s2.validator.js.
      console.error(
        `[S2Validator] 지원하지 않는 규칙 타입입니다: "${rule.type}" (필드: "${fieldName}"). ` +
          's2.validator.js의 validateCheck()에 해당 case를 추가해야 클라이언트 검증이 정상 동작합니다.'
      );
      return false;
  }
};

// 이메일 최대 길이 (서버 S2Rule 과 같음). 로컬 64 + '@' + 도메인 255
const EMAIL_MAX_LENGTH = 320;

// 여러 값이 순서와 관계없이 같은지: 앞뒤 공백을 뺀 글자로 비교 (서버 S2Rule.sortedTexts 와 같음)
const hasSameValues = (a, b) => {
  const texts = (values) => values.map((v) => (v === null || v === undefined ? '' : String(v).trim())).sort();
  const x = texts(a);
  const y = texts(b);
  return x.length === y.length && x.every((v, i) => v === y[i]);
};

// CSS 속성 선택자 값(따옴표 안)으로 쓸 수 있게 이스케이프 — name 에 따옴표·역슬래시가 있으면 선택자 오류로 submit 처리가 중단되던 문제
const cssAttr = (value) =>
  typeof CSS !== 'undefined' && typeof CSS.escape === 'function'
    ? CSS.escape(String(value))
    : String(value).replace(/["\\]/g, '\\$&');

// 여러 값이면 요소마다 판정하는 규칙 (서버 S2Rule.ELEMENT_WISE 와 같음)
const ELEMENT_WISE_RULES = new Set([
  'LENGTH', 'MIN_LENGTH', 'MAX_LENGTH', 'MIN_BYTE', 'MAX_BYTE', 'MIN_VALUE', 'MAX_VALUE', 'DATE', 'REGEX', 'NUMBER',
  'TEXT_INTACT', 'TEXT_COMBINE', 'MPHONE_NO', 'TEL_NO', 'INTERNATIONAL_TEL_NO', 'EMAIL', 'ZIP', 'LOGIN_ID', 'PASSWORD',
  'PASSWORD_ANSWR', 'BIZRNO', 'NWINO', 'JUMIN'
]);

// Java 정규식의 \s 와 같은 공백 문자 (JS \s 는 NBSP 등 유니코드 공백도 포함해 서버보다 엄격·느슨해짐)
const JAVA_SPACE = '\\t\\n\\x0B\\f\\r ';

// 정규식의 \s·\S·. 를 Java 의미로 바꿈. 문자 클래스 안의 \S 는 서버가 내보내지 않음(S2RegexCompatibility)
// Java 의 '.' 은 줄 끝 문자(\n \r U+0085 U+2028 U+2029)와 일치하지 않지만 JS 는 U+0085 와 일치하므로 클래스 밖의 '.' 을 바꿈
const JAVA_DOT = '[^\\n\\r\\u0085\\u2028\\u2029]';
const javaWhitespace = (pattern) => {
  let out = '';
  let inClass = false;
  for (let i = 0; i < pattern.length; i++) {
    const c = pattern[i];
    if (c === '\\' && i + 1 < pattern.length) {
      const next = pattern[i + 1];
      if (next === 's') out += inClass ? JAVA_SPACE : `[${JAVA_SPACE}]`;
      else if (next === 'S' && !inClass) out += `[^${JAVA_SPACE}]`;
      else if (!/[A-Za-z0-9^$\\.*+?()[\]{}|/]/.test(next) && !(inClass && next === '-')) out += next; // \- 처럼 뜻이 같은 이스케이프는 u 플래그에서 문법 오류라 뺀다
      else out += c + next;
      i++;
      // [\w-.]·[\d-a-z] 의 '-' 는 Java 에서 글자다. 그대로 두면 u 플래그에서 문법 오류이고, 플래그 없이는 a-z 가 범위가 되지 않으며,
      // 펼친 \s 뒤에서는 마지막 글자(공백)와 범위가 되므로 이스케이프한다
      if (inClass && 'sdwDW'.includes(next) && pattern[i + 1] === '-' && pattern[i + 2] !== ']') {
        out += '\\-';
        i++;
      }
      continue;
    }
    if (inClass) {
      if (c === ']') inClass = false;
    } else if (c === '[') {
      inClass = true;
    } else if (c === '.') {
      out += JAVA_DOT;
      continue;
    } else if (c === '{' && pattern.includes('}', i)) {
      const end = pattern.indexOf('}', i); // 수량자 {2,3} 은 그대로 옮긴다
      out += pattern.slice(i, end + 1);
      i = end;
      continue;
    } else if (c === '}' || c === ']') {
      out += `\\${c}`; // 짝 없는 } ] 는 Java 에서 글자지만 u 플래그에서는 문법 오류다
      continue;
    }
    out += c;
  }
  return out;
};

// 전체 일치용 RegExp 캐시: 검사할 때마다 패턴 변환·컴파일을 반복하지 않도록 원래 패턴을 키로 보관한다.
// g 플래그가 없는 RegExp 의 test() 는 상태(lastIndex)를 남기지 않으므로 재사용해도 안전하다.
// 규칙 수만큼만 쌓이지만, 패턴이 계속 바뀌는 비정상 상황에 대비해 상한을 넘으면 비운다.
const FULL_MATCH_CACHE = new Map();
const FULL_MATCH_CACHE_LIMIT = 500;

const fullMatchRegExp = (rawRegex) => {
  let regExp = FULL_MATCH_CACHE.get(rawRegex);
  if (!regExp) {
    // Java matcher.matches() 와 같도록 항상 전체를 감싼다(잘못된 패턴이면 SyntaxError 를 그대로 던짐 — 호출부가 처리)
    const source = `^(?:${javaWhitespace(rawRegex)})$`;
    try {
      // u 플래그: Java 처럼 코드 포인트 단위로 본다('.' 이 이모지 한 글자와 일치, [\uD83D\uDE00] 이 한 문자)
      regExp = new RegExp(source, 'u');
    } catch (e) {
      // u 에서만 문법 오류인 패턴(수량자가 붙은 (?=a)+ 등 Java 가 허용하는 것)은 플래그 없이 평가한다
      regExp = new RegExp(source);
    }
    if (FULL_MATCH_CACHE.size >= FULL_MATCH_CACHE_LIMIT) FULL_MATCH_CACHE.clear();
    FULL_MATCH_CACHE.set(rawRegex, regExp);
  }
  return regExp;
};

// 값의 개수: 배열은 길이, 일반 객체는 키 수, 단일 값은 1 (서버 S2Rule.sizeOf 와 같음)
const sizeOfValue = (value) => {
  if (Array.isArray(value)) return value.length;
  if (isPlainObject(value)) return Object.keys(value).length;
  return 1;
};

// 빈 요소: null·undefined·공백뿐인 문자열
const isBlankValue = (v) => v === null || v === undefined || (typeof v === 'string' && v.trim() === '');

/**
 * Returns whether the check digit is requested for JUMIN/BIZRNO (true or "true"), same as server S2Rule.isChecksumEnabled.
 * <p>
 * <b>[한국어 설명]</b>
 * </p>
 * JUMIN/BIZRNO 검증번호 검사 요청 여부(true 또는 "true"). 서버 S2Rule.isChecksumEnabled 와 동일합니다.
 *
 * @function isChecksumEnabled
 * @param {*} criterion - The rule criterion | 규칙 기준값
 * @returns {boolean} Whether checksum verification is enabled | 검증번호 검사 사용 여부
 */
const isChecksumEnabled = (criterion) => criterion === true || String(criterion).trim().toLowerCase() === 'true';

/** Check digit weights of the business registration number | 사업자등록번호 검증번호 가중치 */
const BIZRNO_WEIGHTS = [1, 3, 7, 1, 3, 7, 1, 3, 5];

/**
 * Verifies the business registration number check digit (replicates server S2Rule.isBizrnoChecksumValid).
 * <p>
 * <b>[한국어 설명]</b>
 * </p>
 * 사업자등록번호 검증번호를 확인합니다 (서버 S2Rule.isBizrnoChecksumValid 복제).
 *
 * @function isBizrnoChecksumValid
 * @param {string} text - A number that already matched the BIZRNO format | BIZRNO 형식을 통과한 번호
 * @returns {boolean} Whether the check digit matches | 검증번호 일치 여부
 */
const isBizrnoChecksumValid = (text) => {
  const digits = text.replace(/-/g, '');
  let sum = 0;
  for (let i = 0; i < BIZRNO_WEIGHTS.length; i++) {
    sum += Number(digits[i]) * BIZRNO_WEIGHTS[i];
  }
  sum += Math.floor((Number(digits[8]) * 5) / 10);
  return (10 - (sum % 10)) % 10 === Number(digits[9]);
};

/**
 * JUMIN (Resident Registration Number) validation (replicates server logic).
 * <p>
 * Validates Korean resident registration numbers using a smart hybrid algorithm:
 * - Checks calendar date validity (YYMMDD) and gender code (0~9).
 * - For born before October 2020: Evaluates legacy Modulo 11 checksum.
 * - For born on or after October 2020: Bypasses checksum due to MOIS revision (randomized digits).
 * </p>
 * <p>
 * <b>Notice:</b> Adults who had their number reissued after October 2020 may fail checksum verification.
 * </p>
 *
 * <p>
 * <b>[한국어 설명]</b>
 * </p>
 * JUMIN 검증 (서버 로직 복제).
 * <p>
 * 주민등록번호의 유효성을 검증합니다:
 * - 기본: 13자리 숫자(하이픈 허용), 생년월일 달력 유효성(윤년 포함), 성별 코드(0~9)만 검증.
 * - checksumEnabled=true(규칙 기준값 true): 2020년 10월 이전 출생자에 한해 기존 Modulo 11 검증번호도 검사.
 * </p>
 * <p>
 * <b>참고:</b> 2020년 10월 이후 번호를 새로 부여·변경받은 사람은 출생일과 무관하게 임의번호라 검증번호 검사에 실패할 수 있어 기본값은 끔입니다.
 * </p>
 *
 * @function validateJumin
 * @param {string} jumin - Resident registration number string | 주민번호 문자열
 * @returns {boolean} Validity status | 유효 여부
 */
const validateJumin = (jumin, checksumEnabled = false) => {
  if (typeof jumin !== 'string') jumin = String(jumin);
  jumin = jumin.replace(/-/g, '');
  if (!/^\d{13}$/.test(jumin)) return false;

  const yy = parseInt(jumin.substring(0, 2), 10);
  const mm = parseInt(jumin.substring(2, 4), 10);
  const dd = parseInt(jumin.substring(4, 6), 10);
  const flag = parseInt(jumin.charAt(6), 10);

  let year;
  if (flag === 9 || flag === 0) {
    year = 1800 + yy;
  } else if (flag === 1 || flag === 2 || flag === 5 || flag === 6) {
    year = 1900 + yy;
  } else if (flag === 3 || flag === 4 || flag === 7 || flag === 8) {
    year = 2000 + yy;
  } else {
    return false;
  }

  // 달력 날짜 유효성 검증 (윤년 포함)
  if (mm < 1 || mm > 12 || dd < 1 || dd > 31) return false;
  const birth = utcDate(year, mm, dd);
  // 아직 오지 않은 날(한국 시각)은 뒷자리 첫 숫자를 잘못 적은 것이다 — 서버와 같음
  if (!birth || birth.getTime() > Date.now() + 9 * 60 * 60 * 1000) return false;

  // Checksum is opt-in: numbers issued or changed from Oct 2020 carry random digits regardless of birth date. | 검증번호 검사는 선택: 2020-10 이후 부여·변경된 번호는 출생일과 무관하게 임의번호
  if (!checksumEnabled) {
    return true;
  }

  // 2020년 10월 이후 출생자: 행정안전부 개정(뒷자리 6자리 임의번호 부여)으로 체크섬 생략
  if (year > 2020 || (year === 2020 && mm >= 10)) {
    return true;
  }

  // 2020년 10월 이전 출생자: 기존 Modulo 11 체크섬 검증
  const isKorean = flag < 5 || flag > 8;
  let check = 0;

  for (let i = 0; i < 12; i++) {
    if (isKorean) {
      check += ((i % 8) + 2) * parseInt(jumin.charAt(i), 10);
    } else {
      check += (9 - (i % 8)) * parseInt(jumin.charAt(i), 10);
    }
  }

  if (isKorean) {
    check = 11 - (check % 11);
    check %= 10;
  } else {
    const remainder = check % 11;
    if (remainder === 0) check = 1;
    else if (remainder === 10) check = 0;
    else check = remainder;

    const check2 = check + 2;
    check = check2 > 9 ? check2 - 10 : check2;
  }

  return check === parseInt(jumin.charAt(12), 10);
};

/**
 * Date from calendar parts, or null when that date does not exist. Calculated in UTC so the result does not depend on the
 * browser's time zone: in local time an hour skipped by daylight saving moves forward and compares wrongly with the server.
 * <p>
 * <b>[한국어 설명]</b>
 * </p>
 * 달력 값으로 날짜를 만들고, 없는 날짜면 null 을 반환합니다. 브라우저 시간대의 영향을 받지 않도록 UTC 로 계산합니다. 현지 시간으로 만들면
 * 서머타임으로 건너뛴 시각이 뒤로 밀려 서버와 비교 결과가 달라집니다.
 *
 * @function utcDate
 */
const utcDate = (year, month, day, hour = 0, minute = 0, second = 0, millisecond = 0) => {
  // setUTCFullYear 는 0~99년을 그대로 둠 (Date.UTC(50, 0, 1)은 1950년). 굴러간(rolled-over) 날짜는 되짚어 걸러냄
  const date = new Date(0);
  date.setUTCFullYear(year, month - 1, day);
  date.setUTCHours(hour, minute, second, millisecond);
  return date.getUTCFullYear() === year && date.getUTCMonth() === month - 1 && date.getUTCDate() === day ? date : null;
};

/**
 * DATE validation (string yyyyMMdd or yyyy-MM-dd, or Date object).
 * <p>
 * Validates the date format and that the date exists on the calendar (leap years included).
 * There is no year lower bound, same as the server. Supports both string and Date object inputs.
 * A time is accepted only the way a <code>datetime-local</code> input sends it (<code>2026-01-02T10:30</code>).
 * </p>
 *
 * <p>
 * <b>[한국어 설명]</b>
 * </p>
 * DATE 검증 (문자열 yyyyMMdd or yyyy-MM-dd, or Date 객체).
 * <p>
 * 날짜 형식과 달력상 존재하는 날짜인지(윤년 포함)를 검증합니다.
 * 서버와 같이 연도 하한은 없습니다. 문자열과 Date 객체 입력을 모두 지원합니다.
 * 시각은 <code>datetime-local</code> 입력칸이 보내는 모양(<code>2026-01-02T10:30</code>)만 받습니다.
 * </p>
 *
 * @function validateDate
 * @param {string|Date} value - Value to validate | 검증 값
 * @returns {boolean} Validity status | 유효 여부
 */
const validateDate = (value) => {
  // No year lower bound, same as the server (a fixed "current year - 100" limit rejected valid birth dates). | 서버와 같이 연도 하한 없음 ("현재 연도 - 100" 고정 하한은 정상 생년월일을 거부했음)
  return !(typeof value === 'string' && value.includes(' ')) && parseDate(value) !== null;
};

/**
 * Date parsing for DATE and DATE_AFTER/DATE_BEFORE (yyyyMMdd with optional '-'/'.' separators and an optional dot after
 * the day, optionally followed by 'T' or a space and HH:mm[:ss[.fraction]], e.g. a datetime-local value).
 * <p>
 * Converts string date formats or Date objects into standardized Date objects, the same way as the server
 * (S2Rule.toComparableDateTime). A date without time is midnight; the fraction is ignored.
 * Returns null if the input cannot be parsed.
 * </p>
 *
 * <p>
 * <b>[한국어 설명]</b>
 * </p>
 * DATE 와 DATE_AFTER/DATE_BEFORE 용 날짜 파싱 (yyyyMMdd, '-'/'.' 구분자와 일 뒤의 점 선택, 뒤에 'T' 또는 공백과 HH:mm[:ss[.소수]] 선택 — 예: datetime-local 값).
 * <p>
 * 문자열 날짜 형식 또는 Date 객체를 서버(S2Rule.toComparableDateTime)와 같은 방식으로 Date 객체로 변환합니다.
 * 시간이 없으면 0시, 소수 초는 무시합니다. 입력을 파싱할 수 없는 경우 null을 반환합니다.
 * </p>
 *
 * @function parseDate
 * @param {string|Date} value - Value to parse | 파싱 값
 * @returns {Date|null} Date object or null | Date 객체 or null
 */
const parseDate = (value) => {
  if (typeof value === 'number') value = String(value); // 20260101 — 서버와 같이 글자로 읽는다
  if (typeof value === 'string') {
    const m = DATE_TIME_TEXT.exec(value.trim());
    if (!m) return null;
    const [year, month, day] = [Number(m[1]), Number(m[2]), Number(m[3])];
    const [hour, minute, second] = [Number(m[4] || 0), Number(m[5] || 0), Number(m[6] || 0)];
    if (hour > 23 || minute > 59 || second > 59) return null;
    return utcDate(year, month, day, hour, minute, second);
  } else if (value instanceof Date) {
    // 서버(시스템 시간대의 LocalDateTime)처럼 현지 달력·시계 값으로 비교
    return isNaN(value.getTime())
      ? null
      : utcDate(value.getFullYear(), value.getMonth() + 1, value.getDate(), value.getHours(), value.getMinutes(), value.getSeconds(), value.getMilliseconds());
  }
  return null;
};

// 날짜·일시 문자열: yyyyMMdd(구분자 '-'/'.' 와 일 뒤의 점 선택) + 선택적 (T|공백)HH:mm[:ss[.소수]] — 서버 S2Rule.DATE_TIME_TEXT 와 같음
const DATE_TIME_TEXT = /^(\d{4})[-.]?(\d{2})[-.]?(\d{2})\.?(?:[T ](\d{2}):(\d{2})(?::(\d{2})(?:\.\d{1,9})?)?)?$/;

// 년월(2026-01)·연도(2026) 글자와 시간대가 붙은 일시 글자(2026-01-02T00:00:00Z) — 서버 S2Rule 의 같은 이름과 같음
const MONTH_OR_YEAR_TEXT = /^\d{4}([-.]\d{2})?$/;
const ZONED_TEXT = /^([-.\d]+[T ][\d:.]+)(?:Z|([+-])(\d{2}):?(\d{2}))$/;

/**
 * Reads a value for DATE_AFTER/DATE_BEFORE, the same way as the server (S2Rule.momentOf). On top of what
 * <code>parseDate</code> reads: a time of day, a month (its first day), a year (January 1) and date-time text with a time
 * zone. They are kept apart because the DATE rule must not accept them.
 * <p>
 * <b>[한국어 설명]</b>
 * </p>
 * DATE_AFTER/DATE_BEFORE 가 비교할 값을 서버(S2Rule.momentOf)와 같이 읽습니다. <code>parseDate</code> 가 읽는 것에 더해 시각, 년월(그 달
 * 1일), 연도(그해 1월 1일), 시간대가 붙은 일시 글자를 읽습니다. DATE 규칙이 이런 글자를 받으면 안 되므로 따로 둡니다.
 *
 * @function momentOf
 * @param {string|number|Date} value - Value to read | 읽을 값
 * @returns {{at: Date, timeOnly: boolean}|null} The moment (<code>timeOnly</code>: a time without a date), or null |
 *   비교할 때(<code>timeOnly</code>: 날짜가 없는 시각), 읽을 수 없으면 null
 */
const momentOf = (value) => {
  const moment = (at, timeOnly = false) => (at ? { at, timeOnly } : null);
  const date = parseDate(value);
  if (date || (typeof value !== 'string' && typeof value !== 'number')) return moment(date);

  const text = String(value).trim();
  if (MONTH_OR_YEAR_TEXT.test(text)) return moment(parseDate(text + (text.length === 4 ? '-01-01' : '-01')));
  const zoned = ZONED_TEXT.exec(text);
  if (zoned) {
    const local = parseDate(zoned[1]);
    const minutes = Number(zoned[3] || 0) * 60 + Number(zoned[4] || 0);
    if (!local || minutes > 18 * 60 || Number(zoned[4] || 0) > 59) return null; // 없는 시간대(+19:00)
    return moment(parseDate(new Date(local.getTime() - (zoned[2] === '-' ? -minutes : minutes) * 60000)));
  }
  return moment(parseDate(`2000-01-01T${text}`), true);
};

// 이미 알린, 비교하지 못한 날짜 규칙
const notCompared = new Set();

/** DATE_AFTER·DATE_BEFORE 가 비교하지 못하고 통과했음을 규칙마다 한 번 알린다(행 번호는 구별하지 않음, 서버 S2PropertyCheck 와 같음) */
const warnNotCompared = (rule, fieldName) => {
  const name = fieldName.replace(/\[\d+\]/g, '[]');
  const key = `${name} ${rule.type} ${rule.value}`;
  if (notCompared.has(key)) return;
  notCompared.add(key);
  console.warn(
    systemMessage(
      `[S2Validator] 필드 "${name}" 의 ${rule.type} 규칙이 "${rule.value}" 와 비교하지 못하고 통과시켰습니다. 날짜·일시·년월·연도끼리나 시각끼리만 비교합니다. 글자로 받는 날짜는 DATE 규칙을 함께 달면 형식을 검사합니다.`,
      `[S2Validator] Field "${name}": ${rule.type} passed without comparing with "${rule.value}". Only dates, date-times, months and years, or two times of day, can be compared. For dates received as text, add the DATE rule to check the format.`
    )
  );
};

/**
 * Shows the first message of each field using the browser's native constraint validation UI.
 * <p>
 * Priority: the <code>{fieldName}_error</code> proxy element, then the field elements that can show a bubble, then a single
 * 1px anchor input when no element of the field can (hidden input, inside a <code>display:none</code> container or a closed
 * <code>details</code>, <code>visibility:hidden</code>, <code>readonly</code>, or inside an <code>inert</code> or
 * <code>hidden="until-found"</code> container). The anchor is placed after the outermost ancestor inside the form that is not rendered or is inert, so that it is rendered
 * and the browser can focus it. It carries the message as <code>aria-label</code> instead of being hidden from
 * assistive technology, and has no <code>name</code> so it is never submitted.
 * </p>
 *
 * <p>
 * <b>[한국어 설명]</b>
 * </p>
 * 브라우저 기본 제약 검증 UI 로 필드마다 첫 오류 메시지를 표시합니다.
 * <p>
 * 우선순위: <code>{필드명}_error</code> 대리 요소 → 말풍선을 띄울 수 있는 필드 요소 → 그런 요소가 없을 때(히든 입력칸,
 * <code>display:none</code> 컨테이너나 닫힌 <code>details</code> 안, <code>visibility:hidden</code>, <code>readonly</code>, <code>inert</code> 나
 * <code>hidden="until-found"</code> 컨테이너 안) 1px 앵커 입력칸 하나. 앵커는 폼 안에서 렌더링되지 않거나 <code>inert</code> 인 가장 바깥 조상 바로 뒤에 두어 실제로 그려지고
 * 브라우저가 초점을 줄 수 있게 합니다. 보조기술에서 숨기지 않고 메시지를 <code>aria-label</code>로 제공하며, <code>name</code>이 없어
 * 전송되지 않습니다.
 * </p>
 *
 * @function showNativeErrors
 * @param {HTMLFormElement} form - The form | 폼
 * @param {Object} errors - Error object {fieldName: [messages]} | 에러 객체
 * @param {Map<string, Element[]>} byName - Elements by name | 이름별 요소
 */
const showNativeErrors = (form, errors, byName) => {
  // 표시할 곳을 먼저 모두 정한 뒤 화면을 바꾼다 — 측정과 변경을 번갈아 하면 필드마다 화면 배치를 다시 계산한다
  const places = Object.entries(errors).map(([name, messages]) => ({ message: messages[0], ...errorPlace(form, name, byName) }));
  const lastAnchors = new Map();
  places.forEach(({ message, text, targets, host, linkTo }) => {
    if (text) {
      setErrorText(form, text, message);
    } else if (targets) {
      targets.forEach((el) => setNativeError(form, el, message));
    } else if (host) {
      const anchor = createAnchor(message, linkTo);
      // Go after anchors already placed there so the bubble order follows the field order | 이미 놓인 앵커 뒤에 두어 말풍선 순서가 필드 순서를 따르도록 함
      (lastAnchors.get(host) || host).insertAdjacentElement('afterend', anchor);
      lastAnchors.set(host, anchor);
      if (!anchorsByForm.has(form)) anchorsByForm.set(form, new Set());
      anchorsByForm.get(form).add(anchor);
      setNativeError(form, anchor, message);
    }
  });
};

/** 글자를 넣어 표시하는 대리 요소인지(입력칸이 아닌 요소와 output) */
const isTextProxy = (proxy) => typeof proxy.setCustomValidity !== 'function' || proxy.tagName === 'OUTPUT';

/** 필드의 오류를 표시할 곳: 글자를 넣을 대리 요소(text), 말풍선을 띄울 요소들(targets), 앵커를 뒤에 둘 요소(host)와 연결할 폼 id(linkTo). 요소가 없으면 빈 객체 */
const errorPlace = (form, fieldName, byName) => {
  const proxy = (byName.get(fieldName + '_error') || [])[0];
  if (proxy && isTextProxy(proxy)) return { text: proxy };
  // hidden·readonly 이거나 보이지 않는 대리 입력칸에는 브라우저가 말풍선을 띄우지 않으므로 필드 자신이나 앵커에 표시한다
  if (proxy && canShowBubble(proxy)) return { targets: [proxy] };

  const elements = (byName.get(fieldName) || []).filter((el) => typeof el.setCustomValidity === 'function');
  if (elements.length === 0 && proxy) elements.push(proxy);
  if (elements.length === 0) elements.push(...standInControls(form, fieldName));
  if (elements.length === 0) return {};
  const targets = elements.filter(canShowBubble);
  if (targets.length > 0) return { targets };

  // Climb out of non-rendered containers (closed tab, accordion) so the anchor itself is rendered | 렌더링되지 않는 컨테이너(닫힌 탭·아코디언) 밖으로 올라가 앵커가 그려지도록 함
  let host = elements[0];
  while (host.parentElement && host.parentElement !== form && blocksChildren(host.parentElement)) {
    host = host.parentElement;
  }
  // 폼 밖의 입력칸 뒤에 두는 앵커는 form 속성으로 연결해야 폼이 말풍선을 띄운다. 이름이 id 인 입력칸이 있으면 form.id 가 그 요소라 속성으로 읽는다
  const contains = formMember(form, 'contains');
  const outside = typeof contains === 'function' && !contains.call(form, host);
  return { host, linkTo: outside ? formMember(form, 'getAttribute').call(form, 'id') : null };
};

/** 같은 이름의 칸이 없는 오류를 대신 보여 줄 칸: 목록 자체의 오류(개수 등)는 그 행의 칸, 이름 없는 칸에 애플리케이션이 건 오류는 그 칸 */
const standInControls = (form, name) => {
  const controls = controlsOf(form).filter(
    (el) =>
      typeof el.setCustomValidity === 'function' &&
      (el.name ? el.name.startsWith(`${name}[`) : errorKey(el) === name && applicationError(el) !== '')
  );
  const visible = controls.find(canShowBubble);
  return visible ? [visible] : controls.slice(0, 1);
};

/** 브라우저가 말풍선을 띄울 수 있는 칸인지. readonly·disabled 요소(willValidate 가 false)와 inert 안의 칸은 그려져 있어도 띄우지 않는다 */
const canShowBubble = (el) => el.willValidate !== false && !isNotRendered(el) && !isInert(el);

/** 초점을 받지 못하는 inert 안의 요소인지 */
const isInert = (el) => typeof el.closest === 'function' && Boolean(el.closest('[inert]'));

/** 안에 둔 앵커에 말풍선이 뜨지 않는 컨테이너: 보이지 않거나 inert 인 것, 자신은 보이지만 안에 둔 앵커는 보이지 않거나 비활성이 되는 것 */
const blocksChildren = (el) =>
  isNotRendered(el) ||
  isInert(el) ||
  (typeof el.matches === 'function' && el.matches('details:not([open]), fieldset:disabled')) ||
  (typeof getComputedStyle === 'function' && getComputedStyle(el).contentVisibility === 'hidden');

/** 1px 앵커 입력칸을 만든다: 필드당 하나(라디오/체크박스도) */
const createAnchor = (message, linkTo) => {
  const dummy = document.createElement('input');
  dummy.type = 'text';
  dummy.tabIndex = -1;
  dummy.setAttribute('aria-label', message);
  dummy.className = '__s2_dummy_anchor__';
  dummy.style.cssText =
    'position:absolute;width:1px;height:1px;opacity:0;' +
    'pointer-events:none;border:0;padding:0;margin:0;outline:none;';
  if (linkTo) dummy.setAttribute('form', linkTo);
  return dummy;
};

// 폼 → 임시 앵커들, 폼 → 이 라이브러리가 오류를 건 요소들
const anchorsByForm = new WeakMap();
const nativeErrorsByForm = new WeakMap();
// 폼 → 오류 글자를 넣은 대리 요소들
const errorTextsByForm = new WeakMap();

const setErrorText = (form, el, message) => {
  el.textContent = message;
  if (!message) return;
  if (!errorTextsByForm.has(form)) errorTextsByForm.set(form, new Set());
  errorTextsByForm.get(form).add(el);
};

const removeAnchors = (form) => {
  (anchorsByForm.get(form) || []).forEach((anchor) => anchor.remove());
  anchorsByForm.delete(form);
  // 행을 복제하면서 함께 복제된 앵커
  queryAll(form, '.__s2_dummy_anchor__').forEach((anchor) => anchor.remove());
};

// 입력칸 → 이 라이브러리가 건 오류 문구(브라우저가 돌려주는 글자 그대로)
const ownMessages = new WeakMap();

/** 애플리케이션이 setCustomValidity 로 건 오류의 문구, 없으면 ''. 브라우저가 검증하지 않는 칸(readonly·disabled·hidden)의 것은 네이티브 검증처럼 뺀다 */
const applicationError = (el) => {
  const message = el.validity && el.validity.customError && el.willValidate !== false ? el.validationMessage : '';
  return message && message !== ownMessages.get(el) ? message : '';
};

/** 입력칸에 오류를 건다. 문구가 비었으면 지운다. 애플리케이션이 건 오류는 덮어쓰거나 지우지 않는다 */
const setNativeError = (form, el, message) => {
  if (!applicationError(el)) {
    el.setCustomValidity(message);
    ownMessages.set(el, el.validationMessage || message);
  }
  if (!message) return;
  if (!nativeErrorsByForm.has(form)) nativeErrorsByForm.set(form, new Set());
  nativeErrorsByForm.get(form).add(el);
};

/** 이 라이브러리가 건 브라우저 오류 상태를 모두 지운다(애플리케이션이 직접 건 오류는 그대로) */
const clearNativeErrors = (form) => {
  (nativeErrorsByForm.get(form) || []).forEach((el) => setNativeError(form, el, ''));
  nativeErrorsByForm.delete(form);
  removeAnchors(form);
};

/** 요소가 화면 밖이거나 고정된 머리글·아래 줄에 가려 있으면 화면 가운데로 옮긴다 */
const bringIntoView = (el) => {
  const box = el.getBoundingClientRect();
  const hit = document.elementFromPoint(box.left + box.width / 2, box.top + box.height / 2);
  if (!hit || !el.contains(hit)) el.scrollIntoView({ block: 'center' });
};

/** 필드 하나의 첫 오류를 브라우저 말풍선으로 보여 준다(말풍선을 띄울 수 없는 필드는 앵커에) */
const reportNativeError = (form, name, messages, fields) => {
  clearNativeErrors(form);
  showNativeErrors(form, { [name]: messages }, new Map([[name, fields]]));
  const [el] = nativeErrorsByForm.get(form) || [];
  if (el) el.reportValidity();
};

/**
 * Returns whether an element is not visible: it produces no box (hidden input or <code>display:none</code> itself or in an
 * ancestor), is <code>visibility:hidden</code>, or is inside a closed <code>details</code> or an element with
 * <code>content-visibility:hidden</code> (<code>hidden="until-found"</code>).
 * <p>
 * Uses <code>getClientRects()</code> rather than <code>offsetParent</code>, which is also null for rendered
 * <code>position:fixed</code> elements.
 * </p>
 *
 * <p>
 * <b>[한국어 설명]</b>
 * </p>
 * 요소가 보이지 않는지 반환합니다: 박스를 만들지 않거나(히든 입력칸, 또는 자신·조상이 <code>display:none</code>),
 * <code>visibility:hidden</code> 이거나, 닫힌 <code>details</code> 나 <code>content-visibility:hidden</code>(<code>hidden="until-found"</code>)
 * 안에 있는 경우.
 * <p>
 * 렌더링된 <code>position:fixed</code> 요소에서도 null 인 <code>offsetParent</code> 대신 <code>getClientRects()</code>를 씁니다.
 * </p>
 *
 * @function isNotRendered
 * @param {Element} el - The element | 요소
 * @returns {boolean} true if not rendered | 렌더링되지 않으면 true
 */
const isNotRendered = (el) => {
  if (el.type === 'hidden') return true;
  if (typeof el.getClientRects === 'function') {
    if (el.getClientRects().length === 0) return true;
    if (typeof getComputedStyle === 'function' && getComputedStyle(el).visibility !== 'visible') return true;
    // content-visibility:hidden(hidden="until-found" 도 이것으로 숨긴다) 안의 요소는 박스가 있는 것으로 나온다
    if (typeof el.checkVisibility === 'function' && !el.checkVisibility()) return true;
    return isInClosedDetails(el);
  }
  return !el.offsetParent;
};

// 닫힌 details 의 내용은 브라우저에 따라 박스가 있는 것으로 나온다. summary 안은 닫혀 있어도 보인다
const isInClosedDetails = (el) => {
  const closest = (from) => (from && typeof from.closest === 'function' ? from.closest('details:not([open])') : null);
  for (let details = closest(el.parentElement); details; details = closest(details.parentElement)) {
    const summary = details.querySelector(':scope > summary');
    if (!summary || !summary.contains(el)) return true;
  }
  return false;
};

/**
 * Escapes special characters for use in a regular expression.
 * <p>
 * Ensures that characters like ., *, +, ?, ^, $, {, }, (, ), |, [, ], and \ are treated as literals.
 * </p>
 *
 * @function escapeRegExp
 * @param {string} string - The string to escape
 * @returns {string} The escaped string
 */
const escapeRegExp = (string) => {
  return string.replace(/[.*+?^${}()|[\]\\]/g, '\\$&'); // $& means the whole matched string
};

/**
 * Picks the Korean or English text of a system message (shown to users, not from the rules JSON) by the page
 * language: {@code <html lang>} first, then the browser language. Korean when it cannot be determined (outside a
 * browser), as before.
 *
 * @function systemMessage
 * @param {string} ko - Korean text
 * @param {string} en - English text
 * @returns {string} The text for the page language
 */
const systemMessage = (ko, en) => {
  let lang = '';
  try {
    lang =
      (typeof document !== 'undefined' && document.documentElement && document.documentElement.lang) ||
      (typeof navigator !== 'undefined' && navigator.language) ||
      '';
  } catch (e) {
    lang = '';
  }
  return !lang || String(lang).toLowerCase().startsWith('ko') ? ko : en;
};

/**
 * Plain decimal number notation shared with the server validator (S2Rule.NUMERIC_PATTERN).
 */
const NUMERIC_PATTERN = /^[+-]?(?:\d+(?:\.\d*)?|\.\d+)(?:[eE][+-]?\d+)?$/;

// 이보다 긴 문자열은 숫자로 읽지 않는다 (서버 S2Rule 과 같음)
const NUMERIC_TEXT_MAX_LENGTH = 1000;

// 세 자리마다 쉼표를 넣은 수(1,000,000)
const GROUPED_NUMBER = /^[+-]?\d{1,3}(?:,\d{3})+(?:\.\d+)?$/;

/**
 * Parses a plain decimal number exactly as { sign, digits, exp } (value = sign × digits × 10^exp, digits without
 * leading/trailing zeros), or returns null if the value is not a finite plain decimal number. Thousands separators
 * ({@code 1,000,000}) are read too: a field with {@code @NumberFormat} reaches the server's rules as a number.
 *
 * @function toExactDecimal
 * @param {*} value - The value to parse
 * @returns {{sign: number, digits: string, exp: number}|null} The exact decimal, or null
 */
const toExactDecimal = (value) => {
  let str;
  if (typeof value === 'number') {
    if (!Number.isFinite(value)) return null;
    str = String(value); // 가장 짧은 십진 표기(서버 BigDecimal.valueOf(double) 과 같은 값)
  } else if (typeof value === 'bigint') {
    str = value.toString();
  } else {
    if (value === null || value === undefined) return null;
    str = String(value).trim();
    if (str.length > NUMERIC_TEXT_MAX_LENGTH) return null;
    if (GROUPED_NUMBER.test(str)) str = str.replace(/,/g, '');
  }
  if (!NUMERIC_PATTERN.test(str)) return null;
  const m = /^([+-]?)(\d*)(?:\.(\d*))?(?:[eE]([+-]?\d+))?$/.exec(str);
  if (!m) return null;
  const fraction = m[3] || '';
  let exp = (m[4] ? Number(m[4]) : 0) - fraction.length;
  // 서버 BigDecimal 이 표현할 수 없는 지수(scale 범위 초과)는 숫자가 아닌 것으로 봄
  if (!Number.isSafeInteger(exp) || Math.abs(exp) > 2147483647) return null;
  const all = ((m[2] || '') + fraction).replace(/^0+/, '');
  if (all === '') return { sign: 0, digits: '', exp: 0 };
  const digits = all.replace(/0+$/, '');
  exp += all.length - digits.length;
  return { sign: m[1] === '-' ? -1 : 1, digits, exp };
};

/**
 * Compares two plain decimal numbers exactly, like the server's BigDecimal.compareTo: unlike Number, values with
 * more than 15-16 significant digits (9007199254740993 vs 9007199254740992) are told apart.
 *
 * @function compareExactDecimal
 * @param {*} a - First value
 * @param {*} b - Second value
 * @returns {number} -1, 0 or 1, or NaN if either value is not a finite plain decimal number
 */
const compareExactDecimal = (a, b) => {
  const x = toExactDecimal(a);
  const y = toExactDecimal(b);
  if (!x || !y) return NaN;
  if (x.sign !== y.sign) return x.sign < y.sign ? -1 : 1;
  if (x.sign === 0) return 0;
  // 크기 비교: 가장 높은 자리의 위치가 같으면 숫자열을 같은 길이로 맞춰 사전 순 비교
  const topX = x.digits.length + x.exp;
  const topY = y.digits.length + y.exp;
  let magnitude;
  if (topX !== topY) {
    magnitude = topX < topY ? -1 : 1;
  } else {
    const length = Math.max(x.digits.length, y.digits.length);
    const dx = x.digits.padEnd(length, '0');
    const dy = y.digits.padEnd(length, '0');
    magnitude = dx === dy ? 0 : dx < dy ? -1 : 1;
  }
  return x.sign > 0 ? magnitude : -magnitude;
};

/**
 * Rules JSON format version this script reads (S2RulesJsonWriter.SCHEMA_VERSION on the server).
 * <p>
 * <b>[한국어 설명]</b>
 * </p>
 * 이 스크립트가 읽는 규칙 JSON 형식 버전 (서버의 S2RulesJsonWriter.SCHEMA_VERSION).
 */
const SCHEMA_VERSION = 1;

// Versions already warned about, so a mismatch is logged once per version. | 이미 경고한 버전 (버전당 한 번만 기록)
const warnedSchemaVersions = new Set();

/**
 * Returns the field rules array from parsed rules JSON: {@code {schemaVersion, fields}} or the pre-2.0.0 bare array.
 * <p>
 * A newer {@code schemaVersion} means the server and this script come from different releases; it is logged once and
 * the rules are still applied as far as they are understood (the server validates on submit regardless).
 * </p>
 *
 * <p>
 * <b>[한국어 설명]</b>
 * </p>
 * 파싱한 규칙 JSON 에서 필드 규칙 배열을 꺼냅니다. {@code {schemaVersion, fields}} 형식과 2.0.0 이전의 배열 형식을 모두 받습니다.
 * <p>
 * 더 높은 {@code schemaVersion}은 서버와 이 스크립트의 릴리스가 다르다는 뜻이며, 한 번 기록하고 이해하는 범위에서 규칙을 적용합니다
 * (제출 시 서버 검증은 그대로 수행됨).
 * </p>
 *
 * @function toFieldRules
 * @param {*} parsed - Parsed rules JSON | 파싱한 규칙 JSON
 * @returns {Array|null} The field rules, or null when the shape is unknown | 필드 규칙 배열, 형식을 모르면 null
 */
const toFieldRules = (parsed) => {
  if (Array.isArray(parsed)) return parsed.length > 0 ? parsed : null;
  if (!parsed || typeof parsed !== 'object' || !Array.isArray(parsed.fields)) return null;
  const version = parsed.schemaVersion;
  if (typeof version === 'number' && version > SCHEMA_VERSION && !warnedSchemaVersions.has(version)) {
    warnedSchemaVersions.add(version);
    console.warn(
      `[S2Validator] Rules schemaVersion ${version} is newer than this script supports (${SCHEMA_VERSION}); ` +
        'update s2.validator.js to the server release. | 규칙 schemaVersion 이 이 스크립트보다 높습니다. ' +
        's2.validator.js 를 서버 릴리스와 맞추십시오.'
    );
  }
  return parsed.fields;
};

// 초기화 상태 관리용 (중복 리스너 등록 방지)
let isS2ValidatorInitialized = false;

// 라이브러리 로드 시 기본 초기화
initS2Validator();
