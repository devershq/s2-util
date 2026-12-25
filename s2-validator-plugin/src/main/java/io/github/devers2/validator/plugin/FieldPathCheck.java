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

import java.nio.file.Path;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

import com.github.javaparser.ast.CompilationUnit;
import com.github.javaparser.ast.expr.Expression;
import com.github.javaparser.ast.expr.MethodCallExpr;
import com.github.javaparser.ast.expr.StringLiteralExpr;
import com.github.javaparser.ast.type.Type;

import org.gradle.api.logging.Logger;

/** {@code field}·{@code when}·{@code and} 에 적은 필드 경로가 대상 DTO 에 있는지 검사한다. */
final class FieldPathCheck {

    private final SourceModel model;
    private final Logger logger;

    /** Target classes whose source was not found, logged once each | 소스를 찾지 못해 한 번씩만 기록한 대상 클래스 */
    private final Set<String> skippedDTOs = new HashSet<>();

    FieldPathCheck(SourceModel model, Logger logger) {
        this.model = model;
        this.logger = logger;
    }

    /**
     * @param cu       분석 대상 파일
     * @param javaFile 로그에 적을 파일
     * @param errors   빌드를 실패시킬 문제
     * @param warnings 경고
     */
    void analyze(CompilationUnit cu, Path javaFile, List<ValidationError> errors, List<CriterionCheck.CriterionIssue> warnings) {
        // 모든 .field/.when/.and("fieldName") 호출 찾기
        List<MethodCallExpr> fieldCalls = cu.findAll(
                MethodCallExpr.class, call -> ("field".equals(call.getNameAsString())
                        || "when".equals(call.getNameAsString())
                        || "and".equals(call.getNameAsString()))
                        && !call.getArguments().isEmpty());

        for (MethodCallExpr fieldCall : fieldCalls) {
            Expression written = fieldCall.getArguments().get(0);
            String path = model.constantString(written);
            if (path == null) {
                continue; // 실행해야 알 수 있는 이름
            }
            String targetClassName = model.findTargetClassForCall(fieldCall);
            // field·when 은 다른 라이브러리에도 있는 이름이라 S2Validator 에서 이어진 것만 본다
            if (targetClassName == null && !CriterionCheck.startsAtValidator(fieldCall)) {
                continue;
            }
            // 상수로 준 이름은 틀린 값만으로 찾기 어려우므로 적힌 식도 알린다: field(UserFields.NAME)
            String method = fieldCall.getNameAsString() + (written instanceof StringLiteralExpr ? "" : "(" + written + ")");
            int wildcard = path.indexOf("[]");
            int second = wildcard < 0 ? -1 : path.indexOf("[]", wildcard + 2);
            // 실행할 때 거부하는 이름(S2Field.requireSingleWildcard). 대상이 Map 이어도 이름만으로 안다
            if (second >= 0) {
                errors.add(new ValidationError(path, method,
                        fieldCall.getName().getBegin().map(pos -> pos.line).orElse(0),
                        "이름에는 []를 한 번만 쓸 수 있습니다(실행할 때 거부됨). 안쪽 목록은 field(\"" + path.substring(0, second)
                                + "\").rule(S2RuleType.EACH, 행 검증기)로 검증하십시오"));
                continue;
            }
            if (targetClassName == null || "Object".equals(targetClassName)) {
                continue;
            }

            Set<String> validFieldNames = model.getAllFieldNames(targetClassName);
            if (validFieldNames == null) {
                // Log once per class; inferred of(dto) targets make repeats common. | of(dto) 추론으로 반복이 잦으므로 클래스당 한 번만 기록
                if (skippedDTOs.add(targetClassName)) {
                    logger.lifecycle("⚠️ DTO 소스를 찾을 수 없어 검증을 건너뜁니다: {} (파일: {})", targetClassName,
                            javaFile.getFileName());
                }
                continue;
            }

            ValidationError error = checkPath(path, targetClassName, method,
                    fieldCall.getName().getBegin().map(pos -> pos.line).orElse(0));
            if (error != null) {
                if (model.mayHaveMoreFields(error.targetClass)
                        || model.subclassMayHaveField(error.targetClass, error.missingField)) {
                    // 소스에 보이지 않는 필드가 실행 시에는 있을 수 있으므로 빌드를 막지 않고 경고만 한다
                    warnings.add(new CriterionCheck.CriterionIssue(error.lineNumber, fieldCall.getNameAsString() + "(" + written
                            + "): '" + error.missingField + "' 필드를 " + error.targetClass
                            + "에서 찾지 못했습니다 (상위 타입의 소스가 없거나, 추상 타입이거나, 이 필드를 가진 하위 클래스가 있습니다. 실제 값에 있는 필드라면 무시해도 됩니다)"));
                } else if ("field".equals(fieldCall.getNameAsString()) || !model.isNestableClass(targetClassName)) {
                    errors.add(error);
                } else {
                    // when/and 조건 필드는 실행 시 바깥 객체까지 찾는다. 다른 DTO 의 필드 타입이라 NESTED/EACH 하위 검증기 대상이
                    // 될 수 있는 클래스면 바깥 필드일 수 있으므로 빌드를 막지 않고 경고만 한다(최상위 DTO 의 오타는 그대로 오류)
                    warnings.add(new CriterionCheck.CriterionIssue(error.lineNumber, fieldCall.getNameAsString() + "(" + written
                            + "): 조건 필드 '" + error.missingField + "'가 " + error.targetClass
                            + "에 없습니다 (바깥 객체 필드를 참조하는 NESTED/EACH 하위 검증기라면 무시해도 됩니다)"));
                }
            }
        }
    }

    /**
     * Checks a field path ({@code name}, {@code address.city}, {@code items[0].name}, {@code products[].price},
     * {@code matrix[1][2]}) part by part, following each field's declared type and, for {@code [..]}, the element type
     * of arrays, collections and maps. Checking stops quietly where a type cannot be read from the sources (JDK types,
     * type variables, classes without source), so it never reports a path it cannot see.
     *
     * <p>
     * <b>[한국어 설명]</b>
     * </p>
     * 필드 경로를 부분마다 검사합니다. 각 필드의 선언 타입을 따라가고, {@code [..]}이면 배열·컬렉션·맵의 요소 타입으로 들어갑니다. 소스에서 타입을
     * 알 수 없는 지점(JDK 타입, 타입 변수, 소스 없는 클래스)에서는 조용히 멈춰, 볼 수 없는 경로를 오류로 보고하지 않습니다.
     *
     * @return The error for the first missing part, or null | 처음 없는 부분의 오류, 없으면 null
     */
    private ValidationError checkPath(String path, String targetClass, String methodName, int line) {
        String currentClass = targetClass;
        for (String part : path.split("\\.", -1)) {
            int bracket = part.indexOf('[');
            String name = bracket < 0 ? part : part.substring(0, bracket);
            Map<String, SourceModel.FieldRef> fields = model.getFields(currentClass);
            if (fields == null) {
                return null;
            }
            SourceModel.FieldRef field = fields.get(name);
            if (field == null) {
                return new ValidationError(path, name, currentClass, methodName, line);
            }
            Type type = field.type();
            for (int i = 0; type != null && bracket >= 0 && i < part.length(); i++) {
                if (part.charAt(i) == '[') {
                    type = SourceModel.elementType(type);
                }
            }
            currentClass = type == null ? null : model.toCheckableClassName(type);
            if (currentClass == null) {
                return null;
            }
        }
        return null;
    }

    /** 발견된 유효성 점검 오류 정보를 담는 내부 클래스 */
    static class ValidationError {
        /** The whole path as written | 적힌 경로 전체 */
        final String fieldName;
        /** The part of the path that is missing | 경로 중 없는 부분 */
        final String missingField;
        /** The class the missing part was looked up in | 없는 부분을 찾은 클래스 */
        final String targetClass;
        final String methodName;
        final int lineNumber;
        /** What is wrong with the name itself, or null when a field is missing | 이름 자체의 문제, 없는 필드의 오류면 null */
        final String problem;

        ValidationError(String fieldName, String missingField, String targetClass, String methodName, int lineNumber) {
            this.fieldName = fieldName;
            this.missingField = missingField;
            this.targetClass = targetClass;
            this.methodName = methodName;
            this.lineNumber = lineNumber;
            this.problem = null;
        }

        ValidationError(String fieldName, String methodName, int lineNumber, String problem) {
            this.fieldName = fieldName;
            this.missingField = null;
            this.targetClass = null;
            this.methodName = methodName;
            this.lineNumber = lineNumber;
            this.problem = problem;
        }
    }
}
