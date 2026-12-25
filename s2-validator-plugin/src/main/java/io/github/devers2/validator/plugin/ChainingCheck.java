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

import com.github.javaparser.ast.CompilationUnit;
import com.github.javaparser.ast.Node;
import com.github.javaparser.ast.body.FieldDeclaration;
import com.github.javaparser.ast.body.VariableDeclarator;
import com.github.javaparser.ast.expr.AssignExpr;
import com.github.javaparser.ast.expr.MethodCallExpr;
import com.github.javaparser.ast.expr.MethodReferenceExpr;
import com.github.javaparser.ast.expr.NameExpr;

/** {@code S2Validator} 체인이 종단 메서드 없이 끝나는 곳을 찾는다. */
final class ChainingCheck {

    private ChainingCheck() {
    }

    /**
     * 파일 내의 모든 {@code S2Validator} 체인 시작점({@code of()}, {@code builder()}, {@code check()})을 찾아
     * 종단 메서드({@code validate()} / {@code build()})로 끝나지 않는 불완전 체이닝을 감지합니다.
     *
     * <p>
     * <b>탐지 전략:</b>
     * </p>
     * <ol>
     * <li>파일 전체에서 {@code S2Validator.of(...)}, {@code S2Validator.builder()},
     *     {@code S2Validator.check(...)} 호출을 찾는다.</li>
     * <li>각 시작 호출의 "최상위 체이닝 호출"을 찾는다.
     *     (예: {@code S2Validator.of(x).field("a").validate()} 에서 {@code validate()} 가 최상위)</li>
     * <li>체인 안에 종단 메서드 호출이 있으면 정상으로 판정한다.</li>
     * <li>최상위 호출이 문장(ExpressionStmt)에 직접 포함되어 있고 종단 메서드가 아니면 불완전 체이닝으로 간주한다.</li>
     * <li>체인이 변수에 저장된 경우, 같은 스코프 안에서 해당 변수에 대해 종단 메서드 호출이 있는지 확인한다.</li>
     * </ol>
     *
     * @param cu 분석 대상 파일의 CompilationUnit
     * @return 발견된 불완전 체이닝 오류 목록 (없으면 빈 목록)
     */
    static List<ChainingError> analyze(CompilationUnit cu) {
        List<ChainingError> errors = new ArrayList<>();

        // S2Validator.of / S2Validator.builder / S2Validator.check 호출 찾기
        List<MethodCallExpr> starterCalls = cu.findAll(MethodCallExpr.class, ChainingCheck::isChainingStarterCall);

        for (MethodCallExpr starterCall : starterCalls) {
            String starterName = starterCall.getNameAsString();
            String expectedTerminal = "builder".equals(starterName) ? "build" : "validate";

            // 이 시작 호출의 최상위(Outermost) 체이닝 호출을 찾는다
            MethodCallExpr outermost = findOutermostChainedCall(starterCall);

            // 체인 안에서 종단 메서드를 호출한 경우 → 정상 (builder()….build().validate(dto) 처럼 뒤에 더 이어져도 완결된 체인)
            if (reachesTerminal(outermost, expectedTerminal)) {
                continue;
            }

            // 최상위 호출이 ExpressionStmt (독립 구문)에 직접 속하는지 확인
            Node parent = outermost.getParentNode().orElse(null);
            if (SourceModel.isDiscarded(outermost)) {
                int line = starterCall.getBegin().map(pos -> pos.line).orElse(0);
                errors.add(new ChainingError(starterName, expectedTerminal, line));
                continue;
            }

            // 체인이 변수에 저장된 경우 (VariableDeclarator 또는 AssignExpr)
            String variableName = null;
            if (parent instanceof VariableDeclarator declarator && !(declarator.getParentNode().orElse(null) instanceof FieldDeclaration)) {
                variableName = declarator.getNameAsString();
            } else if (parent instanceof AssignExpr assignExpr
                    && assignExpr.getTarget() instanceof NameExpr targetExpr
                    && SourceModel.isDiscarded(assignExpr) && isLocalVariable(targetExpr)) {
                // 필드에 담은 체인은 다른 메서드에서 끝낼 수 있으므로 지역 변수만 본다
                variableName = targetExpr.getNameAsString();
            }

            if (variableName != null) {
                // 같은 스코프(메서드/생성자/람다) 안에서 변수.validate() 또는 변수.build()가 호출되는지 확인
                Node scopeNode = SourceModel.findEnclosingCallableBody(starterCall);
                if (scopeNode != null && !isVariableTerminalCalled(scopeNode, variableName, expectedTerminal)) {
                    int line = starterCall.getBegin().map(pos -> pos.line).orElse(0);
                    errors.add(new ChainingError(starterName, expectedTerminal, line));
                }
            }
        }

        return errors;
    }

    /**
     * 주어진 메서드 호출이 {@code S2Validator} 체이닝의 시작점인지 확인합니다.
     * ({@code S2Validator.of(...)}, {@code S2Validator.builder()}, {@code S2Validator.check(...)})
     *
     * @param call 검사할 메서드 호출 표현식
     * @return 체이닝 시작점이면 true
     */
    private static boolean isChainingStarterCall(MethodCallExpr call) {
        if (call.getScope().isEmpty()) {
            return false;
        }
        String name = call.getNameAsString();
        return SourceModel.isTypeName(call.getScope().get(), "S2Validator") && ("of".equals(name) || "builder".equals(name) || "check".equals(name));
    }

    /**
     * 주어진 체이닝 시작 호출로부터 체인 최상위(최외곽) {@link MethodCallExpr}를 찾습니다.
     *
     * @param startCall 체인 시작 호출
     * @return 최상위 체이닝 호출
     */
    private static MethodCallExpr findOutermostChainedCall(MethodCallExpr startCall) {
        MethodCallExpr current = startCall;
        while (true) {
            Node parent = current.getParentNode().orElse(null);
            if (parent instanceof MethodCallExpr parentCall && parentCall.getScope().orElse(null) == current) {
                current = parentCall;
            } else {
                break;
            }
        }
        return current;
    }

    /** 최상위 호출에서 체인을 거슬러 올라가며 종단 메서드 호출이 있는지 확인합니다. */
    private static boolean reachesTerminal(MethodCallExpr outermost, String expectedTerminal) {
        MethodCallExpr current = outermost;
        while (current != null) {
            if (expectedTerminal.equals(current.getNameAsString())) {
                return true;
            }
            current = current.getScope().orElse(null) instanceof MethodCallExpr scope ? scope : null;
        }
        return false;
    }

    private static boolean isLocalVariable(NameExpr variable) {
        return SourceModel.findVariable(variable, variable.getNameAsString()) instanceof VariableDeclarator declarator
                && !(declarator.getParentNode().orElse(null) instanceof FieldDeclaration);
    }

    /**
     * 지정된 스코프 노드 안에서 변수의 체인이 종단 메서드로 끝나거나({@code b.field(..).build()}) 변수가 다른 곳으로
     * 넘겨지는지({@code return b}, 인자 전달 등) 확인합니다.
     *
     * @param scopeNode        탐색할 스코프 (메서드/생성자/람다 본문)
     * @param variableName     변수명
     * @param expectedTerminal 기대하는 종단 메서드 이름 (validate 또는 build)
     * @return 종단 메서드 호출이 있거나 변수가 넘겨지면 true
     */
    private static boolean isVariableTerminalCalled(Node scopeNode, String variableName, String expectedTerminal) {
        // 변수의 쓰임 중 하나라도 체인을 끝내거나(b.field(..).build()) 값을 다른 곳으로 넘기면(return b, 인자, 다른 변수) 완결로 본다.
        // 빌드를 막는 판정이므로, 확실히 버려지는 경우(쓰이지 않음, 종단 없이 끝나는 단독 구문뿐)만 오류로 남긴다
        for (NameExpr ref : scopeNode.findAll(NameExpr.class, n -> variableName.equals(n.getNameAsString()))) {
            Node parent = ref.getParentNode().orElse(null);
            if (parent instanceof AssignExpr assign && assign.getTarget() == ref) {
                continue;
            }
            if (!(parent instanceof MethodCallExpr call && call.getScope().orElse(null) == ref)) {
                return true;
            }
            MethodCallExpr outermost = findOutermostChainedCall(call);
            if (reachesTerminal(outermost, expectedTerminal) || !SourceModel.isDiscarded(outermost)) {
                return true;
            }
        }
        // f::build 의 f 는 변수여도 JavaParser 가 타입 이름으로 읽어 위에서 찾지 못한다
        return !scopeNode.findAll(MethodReferenceExpr.class, ref -> variableName.equals(ref.getScope().toString())).isEmpty();
    }

    /**
     * {@code S2Validator} 체이닝이 종단 메서드 없이 중단된 오류 정보를 담는 내부 클래스.
     * <p>
     * 예: {@code S2Validator.of(...).field(...)} — 마지막에 {@code .validate()}가 없는 경우<br>
     * 예: {@code S2Validator.builder().field(...)} — 마지막에 {@code .build()}가 없는 경우
     * </p>
     */
    static class ChainingError {
        /** 체인 시작 메서드 이름 (of / builder / check) */
        final String starterMethod;
        /** 기대되는 종단 메서드 이름 (validate / build) */
        final String expectedTerminal;
        /** 체인 시작 줄 번호 */
        final int lineNumber;

        ChainingError(String starterMethod, String expectedTerminal, int lineNumber) {
            this.starterMethod = starterMethod;
            this.expectedTerminal = expectedTerminal;
            this.lineNumber = lineNumber;
        }
    }
}
