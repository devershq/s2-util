/**
 * S2Util Library
 *
 * Copyright 2020 - 2026 devers2 (이승수, Daejeon, Korea)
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
package io.github.devers2.validator.plugin;

import java.util.ArrayList;
import java.util.List;
import java.util.Set;

import com.github.javaparser.ast.CompilationUnit;
import com.github.javaparser.ast.Node;
import com.github.javaparser.ast.body.VariableDeclarator;
import com.github.javaparser.ast.expr.AssignExpr;
import com.github.javaparser.ast.expr.MethodCallExpr;
import com.github.javaparser.ast.expr.NameExpr;
import com.github.javaparser.ast.stmt.ExpressionStmt;

/** {@code S2BindValidator.bind(...)} 의 결과가 검증에 쓰이지 않는 것으로 보이는 곳을 찾는다. */
final class BindUsageCheck {

    private BindUsageCheck() {
    }

    /**
     * 검증기 바인딩 호출({@code S2BindValidator.bind(...)}) 뒤에 이어져도 정상으로 취급하는 메서드 이름들.
     * {@code validate}뿐 아니라 {@code getRulesJson}(클라이언트 공유용 JSON 규칙 조회)도 문서화된 정상
     * 사용 패턴이라 포함한다 — 이걸 빠뜨리면 GET 폼 렌더링에서 흔히 쓰는
     * {@code S2BindValidator.bind(...).getRulesJson()} 패턴이 오탐 처리된다.
     */
    private static final Set<String> TERMINAL_CALL_NAMES = Set.of("validate", "getRulesJson");

    /**
     * 검증기 바인딩 호출 지점({@code S2BindValidator.bind(...)})을 찾아, 그 결과에서 {@code validate()}나
     * {@code getRulesJson()}이 호출되는지 확인합니다.
     * <p>
     * 다음 세 가지 경우를 구분합니다:
     * </p>
     * <ol>
     * <li>{@code .bind(...).validate(...)}처럼 바로 체이닝됨 → 정상.</li>
     * <li>변수에 담긴 뒤 같은 메서드/생성자/람다 안에서 {@code 변수.validate(...)}가 호출됨 → 정상.</li>
     * <li>그 외(반환값을 그냥 버림, 변수에 담고 다시는 참조하지 않음, 변수에 담았지만 validate() 호출을 못 찾음)
     * → 경고 대상.</li>
     * </ol>
     * 결과가 다른 메서드의 인자로 전달되거나 {@code return}되는 경우는 호출된 곳에서 검증할 수도 있어
     * 판단하지 않고 건너뜁니다(과잉 오탐 방지). 파일 하나를 벗어난 연결까지는 추적하지 않습니다.
     *
     * @param cu 탐색 대상 파일의 CompilationUnit
     * @return 발견된 경고 목록 (없으면 빈 목록)
     */
    static List<BindValidatorWarning> analyze(CompilationUnit cu) {
        List<BindValidatorWarning> warnings = new ArrayList<>();

        List<MethodCallExpr> acquisitionCalls = cu.findAll(MethodCallExpr.class, BindUsageCheck::isValidatorAcquisitionCall);

        for (MethodCallExpr acquisitionCall : acquisitionCalls) {
            String target = describeBoundValidator(acquisitionCall);
            String calledAs = acquisitionCall.getNameAsString() + "(...)";
            int line = acquisitionCall.getBegin().map(pos -> pos.line).orElse(0);
            Node parent = acquisitionCall.getParentNode().orElse(null);

            if (parent instanceof MethodCallExpr outerCall
                    && outerCall.getScope().isPresent()
                    && outerCall.getScope().get() == acquisitionCall) {
                // 직접 체이닝: .bind(...) 뒤에 뭔가 더 호출됨
                if (!TERMINAL_CALL_NAMES.contains(outerCall.getNameAsString())) {
                    warnings.add(
                            new BindValidatorWarning(
                                    target, line,
                                    calledAs + " 뒤에 validate()/getRulesJson()이 아닌 " + outerCall.getNameAsString()
                                            + "()가 호출되었습니다."));
                }
                continue;
            }

            String variableName = null;
            if (parent instanceof VariableDeclarator declarator) {
                variableName = declarator.getNameAsString();
            } else if (parent instanceof AssignExpr assignExpr
                    && assignExpr.getTarget() instanceof NameExpr targetName) {
                variableName = targetName.getNameAsString();
            }

            if (variableName != null) {
                checkVariableValidated(variableName, acquisitionCall, target, calledAs, line, warnings);
                continue;
            }

            if (parent instanceof ExpressionStmt) {
                // 체이닝도, 변수 할당도 아닌 단독 구문 -> 반환값이 그냥 버려짐 (항상 의도치 않은 실수)
                warnings.add(
                        new BindValidatorWarning(
                                target, line,
                                calledAs + "의 반환값이 사용되지 않고 버려졌습니다. validate()를 호출해야 실제로 검증이 수행됩니다."));
            }
            // 그 외(다른 메서드의 인자로 전달, return 등)는 호출된 곳에서 검증할 수 있어 판단하지 않고 건너뜀
        }

        return warnings;
    }

    /**
     * 검증기를 Spring 환경에 바인딩하는 지점({@code S2BindValidator.bind(...)})인지 확인합니다.
     *
     * @param call 검사할 메서드 호출 표현식
     * @return 검증기 바인딩 호출이면 true
     */
    private static boolean isValidatorAcquisitionCall(MethodCallExpr call) {
        if (call.getScope().isEmpty()) {
            return false;
        }
        return "bind".equals(call.getNameAsString()) && call.getScope().get().toString().endsWith("S2BindValidator");
    }

    /**
     * 지정된 변수 이름이 속한 메서드/생성자/람다 본문 안에서 {@code 변수.validate(...)} 호출을 찾습니다.
     * 없으면, 그 변수가 아예 다시 참조되지 않는지(확실한 실수) 아니면 다른 방식으로 쓰이는지(위임 가능성 있음)에
     * 따라 다른 문구의 경고를 추가합니다.
     *
     * @param variableName    검증기 획득 호출 결과가 담긴 변수 이름
     * @param acquisitionCall 원본 검증기 획득 호출 (탐색 범위 결정용)
     * @param target          바인딩한 검증기 표현식(표시용)
     * @param calledAs        원본 호출의 표시용 문자열 (예: {@code "bind(...)"})
     * @param line            원본 호출의 소스 라인 번호
     * @param warnings        경고를 누적할 리스트
     */
    private static void checkVariableValidated(String variableName, MethodCallExpr acquisitionCall, String target,
            String calledAs, int line, List<BindValidatorWarning> warnings) {
        Node scopeNode = SourceModel.findEnclosingCallableBody(acquisitionCall);
        if (scopeNode == null) {
            return;
        }

        boolean validated = !scopeNode.findAll(
                MethodCallExpr.class,
                call -> TERMINAL_CALL_NAMES.contains(call.getNameAsString())
                        && call.getScope().isPresent()
                        && call.getScope().get() instanceof NameExpr scopeName
                        && variableName.equals(scopeName.getNameAsString()))
                .isEmpty();
        if (validated) {
            return;
        }

        boolean referencedElsewhere = scopeNode.findAll(NameExpr.class).stream()
                .anyMatch(nameExpr -> variableName.equals(nameExpr.getNameAsString()));

        if (!referencedElsewhere) {
            warnings.add(
                    new BindValidatorWarning(
                            target, line,
                            calledAs + " 결과가 변수 '" + variableName + "'에 저장된 후 어디에서도 사용되지 않았습니다."));
        } else {
            warnings.add(
                    new BindValidatorWarning(
                            target, line,
                            "변수 '" + variableName + "'(" + calledAs + ")에서 validate()/getRulesJson() 호출을 찾지 못했습니다. "
                                    + "(다른 메서드/파일에 위임했다면 무시해도 됩니다)"));
        }
    }

    /** {@code bind(...)} 호출의 첫 번째 인자(바인딩한 검증기 표현식)를 표시용 문자열로 반환합니다. 없으면 "?"를 반환합니다. */
    private static String describeBoundValidator(MethodCallExpr bindCall) {
        if (bindCall.getArguments().isEmpty()) {
            return "?";
        }
        String text = bindCall.getArguments().get(0).toString();
        return text.length() > 60 ? text.substring(0, 57) + "..." : text;
    }

    /** 검증기 바인딩 호출({@code S2BindValidator.bind(...)})이 validate() 없이 버려진 것으로 의심되는 지점의 경고 정보 */
    static class BindValidatorWarning {
        final String target;
        final int lineNumber;
        final String reason;

        BindValidatorWarning(String target, int lineNumber, String reason) {
            this.target = target;
            this.lineNumber = lineNumber;
            this.reason = reason;
        }
    }
}
