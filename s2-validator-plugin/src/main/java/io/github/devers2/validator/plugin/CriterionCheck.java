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
package io.github.devers2.validator.plugin;

import java.io.File;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Collectors;

import com.github.javaparser.ast.CompilationUnit;
import com.github.javaparser.ast.Node;
import com.github.javaparser.ast.expr.ArrayCreationExpr;
import com.github.javaparser.ast.expr.BooleanLiteralExpr;
import com.github.javaparser.ast.expr.CharLiteralExpr;
import com.github.javaparser.ast.expr.DoubleLiteralExpr;
import com.github.javaparser.ast.expr.IntegerLiteralExpr;
import com.github.javaparser.ast.expr.LiteralExpr;
import com.github.javaparser.ast.expr.LongLiteralExpr;
import com.github.javaparser.ast.expr.NullLiteralExpr;
import com.github.javaparser.ast.expr.TextBlockLiteralExpr;
import com.github.javaparser.ast.expr.UnaryExpr;
import com.github.javaparser.ast.expr.Expression;
import com.github.javaparser.ast.expr.FieldAccessExpr;
import com.github.javaparser.ast.expr.MethodCallExpr;
import com.github.javaparser.ast.expr.NameExpr;
import com.github.javaparser.ast.expr.StringLiteralExpr;
import com.github.javaparser.ast.type.Type;

/** 소스에 리터럴로 적힌 규칙 기준값과 조건 값을 검사한다. */
final class CriterionCheck {

    /** 이름에 번호(Map 이면 키)로 적은 행: items[0].end 의 [0] */
    private static final Pattern NUMBERED_ROW = Pattern.compile("\\[[^\\[\\]]+](?=\\.)");

    private final SourceModel model;

    CriterionCheck(SourceModel model) {
        this.model = model;
    }

    /** 기준값 종류: 규칙이 받는 기준값의 형태 | Kind of criterion a rule takes */
    enum CriterionKind {
        /** 기준값 없음 ({@code null}만 허용, 메시지 키 지정용) | None; only null (to pass a message key) */
        NONE,
        /** 정수 또는 정수 문자열 | Integer or integer string */
        INTEGER,
        /** 일반 십진수 또는 숫자 문자열 | Plain decimal number or numeric string */
        NUMBER,
        /** 정규식 문자열 | Regular expression string */
        REGEX,
        /** 비교 대상 필드 이름 | Name of the field to compare with */
        FIELD,
        /** 하위 검증기 | Sub-validator */
        VALIDATOR,
        /** 선택적 검증번호 스위치 (true/false, "true"/"false") | Optional check-digit switch */
        SWITCH
    }

    /**
     * {@code S2RuleType}별 기준값 종류. s2-validator 의 {@code S2Rule} 생성·판정 규칙과 같게 유지합니다.
     * | Criterion kind per {@code S2RuleType}; keep in line with how {@code S2Rule} creates and judges rules.
     */
    static final Map<String, CriterionKind> RULE_CRITERIA = new LinkedHashMap<>();

    static {
        for (String name : List.of("REQUIRED", "ASSERT_TRUE", "ASSERT_FALSE", "NUMBER", "TEXT_INTACT", "TEXT_COMBINE",
                "MPHONE_NO", "TEL_NO", "INTERNATIONAL_TEL_NO", "EMAIL", "ZIP", "LOGIN_ID", "PASSWORD", "PASSWORD_ANSWR",
                "NWINO", "DATE")) {
            RULE_CRITERIA.put(name, CriterionKind.NONE);
        }
        for (String name : List.of("LENGTH", "MIN_LENGTH", "MAX_LENGTH", "MIN_BYTE", "MAX_BYTE", "MIN_SIZE", "MAX_SIZE")) {
            RULE_CRITERIA.put(name, CriterionKind.INTEGER);
        }
        RULE_CRITERIA.put("MIN_VALUE", CriterionKind.NUMBER);
        RULE_CRITERIA.put("MAX_VALUE", CriterionKind.NUMBER);
        RULE_CRITERIA.put("REGEX", CriterionKind.REGEX);
        for (String name : List.of("EQUALS_FIELD", "DATE_AFTER", "DATE_BEFORE")) {
            RULE_CRITERIA.put(name, CriterionKind.FIELD);
        }
        RULE_CRITERIA.put("NESTED", CriterionKind.VALIDATOR);
        RULE_CRITERIA.put("EACH", CriterionKind.VALIDATOR);
        RULE_CRITERIA.put("JUMIN", CriterionKind.SWITCH);
        RULE_CRITERIA.put("BIZRNO", CriterionKind.SWITCH);
    }

    /** 숫자 연산자와 목록 연산자 (S2Operator) | Numeric and list operators of S2Operator */
    private static final Set<String> NUMERIC_OPERATORS = Set.of("GT", "GTE", "LT", "LTE");
    private static final Set<String> LIST_OPERATORS = Set.of("IN", "NOT_IN");
    private static final Set<String> UNARY_OPERATORS = Set.of("EMPTY", "NOT_EMPTY");
    static final Set<String> ALL_OPERATORS = Set.of("EQ", "NE", "GT", "GTE", "LT", "LTE", "IN", "NOT_IN", "EMPTY",
            "NOT_EMPTY");

    /** 런타임(S2Rule.toDouble)과 같은 일반 십진수 표기 | Plain decimal notation, as S2Rule.toDouble accepts */
    private static final java.util.regex.Pattern PLAIN_NUMBER = java.util.regex.Pattern
            .compile("[+-]?(?:\\d+\\.?\\d*|\\.\\d+)(?:[eE][+-]?\\d+)?");

    /** 런타임(S2Rule)이 날짜로 보는 글자의 앞부분: yyyyMMdd, yyyy-MM-dd, yyyy.MM.dd(일 뒤의 점 포함) | Text the runtime reads as a date */
    private static final java.util.regex.Pattern DATE_TEXT = java.util.regex.Pattern
            .compile("\\d{4}[-.]?\\d{2}[-.]?\\d{2}\\.?(?:[T ].*)?");

    /**
     * 규칙 기준값과 조건 값을 검사합니다. 값이 소스에 리터럴로 적힌 경우만 판단하며, 변수·상수·메서드 호출은 런타임 검사에 맡깁니다
     * (비교 대상 필드의 이름은 {@link SourceModel#constantString} 으로 값을 아는 상수도 봅니다).
     * <ul>
     * <li>오류(빌드 실패): 기준값 타입 불일치, 필요한 기준값 누락, 기준값을 받지 않는 규칙에 준 값, 문법이 틀린 정규식,
     * 검증번호 스위치의 잘못된 값, {@code build()} 로 끝나지 않은 하위 검증기, 조건 연산자에 맞지 않는 값. 모두 실행할 때도 거부됩니다.</li>
     * <li>경고: 비교 대상 필드가 대상 DTO 에 없음. NESTED/EACH 하위 검증기는 바깥 객체 필드를 참조할 수 있어 오류로 단정하지 않습니다.
     * 이 JDK 가 모르는 정규식 문자 속성도 더 새 JDK 에서 실행하면 맞을 수 있어 경고만 합니다.</li>
     * </ul>
     * | Checks rule criteria and condition values written as literals; variables, constants and method calls are left
     * to the runtime check (the name of a comparison field may also be a constant whose value is known). Mismatches fail
     * the build; a comparison field missing from the target DTO is a warning, because a NESTED/EACH sub-validator may
     * refer to a field of an outer object.
     *
     * @param cu       분석 대상 파일 | File to analyze
     * @param errors   빌드를 실패시킬 문제 | Issues that fail the build
     * @param warnings 경고 | Warnings
     */
    void analyze(CompilationUnit cu, List<CriterionIssue> errors, List<CriterionIssue> warnings) {
        for (MethodCallExpr call : cu.findAll(MethodCallExpr.class)) {
            String name = call.getNameAsString();
            // The line of the call itself, not of the chain it continues | 이어지는 체인의 시작이 아닌 그 호출의 줄
            int line = call.getName().getBegin().map(pos -> pos.line).orElse(0);
            if ("rule".equals(name) && !call.getArguments().isEmpty()) {
                String ruleType = s2Constant(call.getArguments().get(0), "S2RuleType", RULE_CRITERIA.keySet());
                if (ruleType != null && model.mayBeRuleChain(call)) {
                    checkRuleCriterion(call, ruleType, line, errors, warnings);
                }
            } else if (("when".equals(name) || "and".equals(name)) && call.getArguments().size() >= 2) {
                if ("when".equals(name)) {
                    checkConditionScope(call, line, warnings);
                }
                String operator = s2Constant(call.getArguments().get(1), "S2Operator", ALL_OPERATORS);
                if (operator != null) {
                    if (model.mayBeRuleChain(call)) {
                        checkConditionValue(call, operator, line, errors);
                    }
                } else if (call.getArguments().size() == 2 && isList(call.getArguments().get(1)) && model.startsAtValidator(call)) {
                    errors.add(listForSingleValue(call, "EQ", line));
                }
            }
        }
    }

    /**
     * {@code S2RuleType.X}(또는 정적 import 한 {@code X}) 형태의 상수 이름을 반환합니다. 아니면 null.
     * | Returns the constant name of {@code Type.X} or a statically imported {@code X}; null otherwise.
     */
    private String s2Constant(Expression expr, String typeName, Set<String> known) {
        if (expr instanceof FieldAccessExpr access && SourceModel.isTypeName(access.getScope(), typeName)
                && known.contains(access.getNameAsString())) {
            return access.getNameAsString();
        }
        if (expr instanceof NameExpr nameExpr && known.contains(nameExpr.getNameAsString())) {
            CompilationUnit cu = SourceModel.getCU(expr);
            boolean imported = cu != null && cu.getImports().stream().anyMatch(i -> i.isStatic()
                    && i.getNameAsString().contains(typeName)
                    && (i.isAsterisk() || i.getNameAsString().endsWith("." + nameExpr.getNameAsString())));
            return imported ? nameExpr.getNameAsString() : null;
        }
        return null;
    }

    private void checkRuleCriterion(MethodCallExpr call, String ruleType, int line, List<CriterionIssue> errors,
            List<CriterionIssue> warnings) {
        CriterionKind kind = RULE_CRITERIA.get(ruleType);
        Expression value = call.getArguments().size() >= 2 ? call.getArguments().get(1) : null;
        boolean missing = value == null || value instanceof NullLiteralExpr;
        boolean chain = kind == CriterionKind.VALIDATOR && value instanceof MethodCallExpr; // 하위 검증기 체인은 길고 줄 번호로 찾을 수 있다
        String rule = "rule(" + ruleType + (value != null ? ", " + (chain ? "…" : value) : "") + ")";

        switch (kind) {
            case NONE -> {
                if (!missing && isLiteral(value)) {
                    errors.add(new CriterionIssue(line, rule + ": " + ruleType
                            + " 규칙은 기준값을 받지 않습니다(실행할 때 거부됨). 메시지 키만 지정하려면 null 을 넘기십시오."));
                }
            }
            case SWITCH -> {
                if (!missing && isLiteral(value) && !(value instanceof BooleanLiteralExpr)
                        && !(value instanceof StringLiteralExpr str && Set.of("true", "false")
                                .contains(str.getValue().trim().toLowerCase(java.util.Locale.ROOT)))) {
                    errors.add(new CriterionIssue(line, rule + ": 검증번호 검사 여부는 true/false 여야 합니다(다른 값은 실행할 때 거부됨)."));
                }
            }
            case INTEGER, NUMBER, REGEX, FIELD, VALIDATOR -> {
                if (missing) {
                    errors.add(new CriterionIssue(line, rule + ": " + ruleType + " 규칙에는 기준값이 필요합니다."));
                    return;
                }
                String target = kind == CriterionKind.FIELD ? model.constantString(value) : null;
                String problem = target != null ? comparisonNameProblem(target, value)
                        : kind == CriterionKind.VALIDATOR && !isLiteral(value) ? subValidatorProblem(value) : literalProblem(kind, value);
                String unknownProperty = kind == CriterionKind.REGEX ? unknownCharacterProperty(value) : null;
                if (problem != null) {
                    errors.add(new CriterionIssue(line, rule + ": " + problem));
                } else if (target != null) {
                    checkComparisonField(call, target, line, warnings);
                } else if (unknownProperty != null) {
                    warnings.add(new CriterionIssue(line, rule + ": 이 검사를 실행한 JDK " + Runtime.version().feature()
                            + " 가 모르는 정규식 문자 속성입니다(" + unknownProperty + "). 앱을 실행하는 JDK 에 있는 속성이면 무시해도 됩니다"));
                }
            }
        }
    }

    /** 음수 길이·개수 기준값(실행 시 규칙 생성에서 IllegalArgumentException) */
    private static final String NEGATIVE_INTEGER = "0 이상의 정수 기준값이 필요합니다. 받은 값: ";

    /** 리터럴 기준값이 규칙에 맞지 않으면 이유를, 맞거나 리터럴이 아니면 null 을 반환 | Why a literal criterion does not fit, or null */
    private String literalProblem(CriterionKind kind, Expression value) {
        if (!isLiteral(value)) {
            return null;
        }
        String text = literalText(value);
        return switch (kind) {
            case INTEGER -> {
                // 정수 리터럴은 컴파일된 값으로 본다(0x10·0b1010·010 도 실행 시에는 String.valueOf(값) 이라 정상)
                Long integral = integralValue(value);
                if (integral != null) {
                    yield integral < Integer.MIN_VALUE || integral > Integer.MAX_VALUE
                            ? "정수(int 범위) 기준값이 필요합니다. 받은 값: " + value
                            : integral < 0 ? NEGATIVE_INTEGER + value : null;
                }
                try {
                    int parsed = Integer.parseInt(text.trim());
                    yield value instanceof CharLiteralExpr ? "정수 기준값이 필요합니다."
                            : parsed < 0 ? NEGATIVE_INTEGER + value : null;
                } catch (NumberFormatException e) {
                    yield "정수 기준값이 필요합니다(예: 10 또는 \"10\"). 받은 값: " + value;
                }
            }
            case NUMBER -> isNumericLiteral(value)
                    || ((value instanceof StringLiteralExpr || value instanceof TextBlockLiteralExpr)
                            && PLAIN_NUMBER.matcher(text.trim()).matches())
                                    ? null
                                    : "숫자 기준값이 필요합니다(예: 19 또는 \"19\"). 받은 값: " + value;
            case REGEX -> {
                if (!(value instanceof StringLiteralExpr || value instanceof TextBlockLiteralExpr)) {
                    yield "정규식 문자열이 필요합니다. 받은 값: " + value;
                }
                String syntaxError = regexError(text);
                yield syntaxError == null || UNKNOWN_PROPERTY.matcher(syntaxError).find() ? null : "정규식 문법 오류: " + syntaxError;
            }
            case FIELD -> NOT_A_FIELD_NAME + value;
            case VALIDATOR -> "하위 검증기(S2Validator)가 필요합니다. 받은 값: " + value;
            default -> null;
        };
    }

    /** JDK 가 {@code \\p{…}} 의 이름을 모를 때의 문구(새 JDK 에서 늘어난 이름일 수 있다) */
    private static final java.util.regex.Pattern UNKNOWN_PROPERTY = java.util.regex.Pattern
            .compile("^Unknown (?:character|Unicode) ");

    private static String regexError(String regex) {
        try {
            java.util.regex.Pattern.compile(regex);
            return null;
        } catch (java.util.regex.PatternSyntaxException e) {
            return e.getDescription();
        }
    }

    private static String unknownCharacterProperty(Expression value) {
        String error = value instanceof StringLiteralExpr || value instanceof TextBlockLiteralExpr ? regexError(literalText(value)) : null;
        return error != null && UNKNOWN_PROPERTY.matcher(error).find() ? error : null;
    }

    /** 하위 검증기로 준 것이 완성된 검증기가 아니면 이유를, 맞거나 소스로 알 수 없으면 null 을 반환. 모두 {@code rule(S2RuleType, Object)} 라 컴파일된다 */
    private String subValidatorProblem(Expression value) {
        MethodCallExpr chain = SourceModel.chainOf(value);
        if (chain == null || !model.startsAtValidator(chain)) {
            return null;
        }
        if (!"builder".equals(SourceModel.firstCall(chain).getNameAsString())) {
            return "하위 검증기는 S2Validator.builder()…build() 로 만듭니다. of()·check() 는 값 하나를 바로 검증하는 체인입니다(실행할 때 거부됨).";
        }
        return ChainingCheck.reachesTerminal(chain, "build") ? null : "하위 검증기의 체인이 build() 로 끝나지 않았습니다(실행할 때 거부됨).";
    }

    private static final String NOT_A_FIELD_NAME = "비교 대상 필드 이름(문자열)이 필요합니다. 받은 값: ";

    /** 비교 대상으로 준 문자열이 필드 이름일 수 없으면 이유를, 아니면 null 을 반환 */
    private static String comparisonNameProblem(String name, Expression value) {
        return name.isBlank() ? NOT_A_FIELD_NAME + value
                : DATE_TEXT.matcher(name.trim()).matches()
                        ? "비교할 날짜가 아니라 그 날짜를 가진 필드의 이름이 필요합니다. 받은 값: " + value : null;
    }

    /** int·long 리터럴(부호 포함)의 값, 그 밖에는 null */
    private static Long integralValue(Expression value) {
        boolean negative = value instanceof UnaryExpr unary && unary.getOperator() == UnaryExpr.Operator.MINUS;
        Expression inner = value instanceof UnaryExpr unary ? unary.getExpression() : value;
        Number number;
        if (inner instanceof IntegerLiteralExpr intLiteral) {
            number = intLiteral.asNumber();
        } else if (inner instanceof LongLiteralExpr longLiteral) {
            number = longLiteral.asNumber();
        } else {
            return null;
        }
        long v = number.longValue();
        return negative ? -v : v;
    }

    /** 정수·실수 리터럴(부호 포함) | Integer or decimal literal, optionally signed */
    private static boolean isNumericLiteral(Expression value) {
        Expression inner = value instanceof UnaryExpr unary ? unary.getExpression() : value;
        return inner instanceof IntegerLiteralExpr || inner instanceof LongLiteralExpr || inner instanceof DoubleLiteralExpr;
    }

    private void checkConditionValue(MethodCallExpr call, String operator, int line, List<CriterionIssue> errors) {
        Expression value = call.getArguments().size() >= 3 ? call.getArguments().get(2) : null;
        String condition = call.getNameAsString() + "("
                + call.getArguments().stream().map(Node::toString).collect(Collectors.joining(", ")) + ")";
        if (UNARY_OPERATORS.contains(operator)) {
            if (value != null && !(value instanceof NullLiteralExpr) && isLiteral(value)) {
                errors.add(new CriterionIssue(line, condition + ": " + operator + " 연산자는 비교 값을 받지 않습니다."));
            }
            return;
        }
        if (value != null && ("EQ".equals(operator) || "NE".equals(operator)) && isList(value)) {
            errors.add(listForSingleValue(call, operator, line));
            return;
        }
        if (value == null || !isLiteral(value)) {
            return;
        }
        if (NUMERIC_OPERATORS.contains(operator)) {
            boolean numeric = isNumericLiteral(value) || (value instanceof StringLiteralExpr str
                    && PLAIN_NUMBER.matcher(str.asString().trim()).matches());
            String problem = numeric ? null : "숫자 비교 값이 필요합니다(예: 19). 받은 값: " + value;
            if (problem != null) {
                errors.add(new CriterionIssue(line, condition + ": " + operator + " " + problem));
            }
        } else if (LIST_OPERATORS.contains(operator)) {
            errors.add(new CriterionIssue(line, condition + ": " + operator
                    + " 연산자는 목록(List.of(...), 배열)이 필요합니다. 받은 값: " + value));
        }
    }

    /** 같음·다름 조건에 준 목록. 목록과 같은 값은 없어 런타임도 검증기를 만들 때 거부한다 */
    private static CriterionIssue listForSingleValue(MethodCallExpr call, String operator, int line) {
        return new CriterionIssue(line, call.getNameAsString() + "("
                + call.getArguments().stream().map(Node::toString).collect(Collectors.joining(", ")) + "): " + operator
                + " 는 값 하나와 비교합니다. 목록 중 하나인지 보려면 S2Operator." + ("EQ".equals(operator) ? "IN" : "NOT_IN")
                + " 을 쓰십시오.");
    }

    private static boolean isList(Expression value) {
        return value instanceof ArrayCreationExpr
                || value instanceof MethodCallExpr call && call.getScope().isPresent()
                        && ("of".equals(call.getNameAsString()) && (SourceModel.isTypeName(call.getScope().get(), "List")
                                || SourceModel.isTypeName(call.getScope().get(), "Set"))
                                || "asList".equals(call.getNameAsString()) && SourceModel.isTypeName(call.getScope().get(), "Arrays"));
    }

    /**
     * 비교 대상 필드가 대상 DTO 에 있는지 확인합니다(경고). 행 규칙({@code items[].end}, {@code items[0].end})의 비교 대상은 실행할 때처럼 행에서
     * 먼저 찾고, 없으면 대상 객체에서 찾습니다.
     * | Warns when the comparison field is not in the target DTO. For a row rule ({@code items[].end}, {@code items[0].end})
     * the row is searched first and then the target, as at runtime.
     */
    private void checkComparisonField(MethodCallExpr ruleCall, String target, int line, List<CriterionIssue> warnings) {
        String ownField = owningFieldName(ruleCall);
        String targetClass = ownField == null ? null : model.findTargetClassForCall(ruleCall);
        if (targetClass == null) {
            return;
        }
        int wildcard = target.indexOf("[].");
        // 번호를 적은 행(items[0].end)도 그 행부터 찾는다
        for (Matcher row = NUMBERED_ROW.matcher(ownField); wildcard < 0 && row.find();) {
            String rowClass = FieldPathCheck.follow(model, ownField.substring(0, row.end()), targetClass).type();
            if (rowClass == null || FieldPathCheck.follow(model, target, rowClass).missing() == null) {
                return;
            }
        }
        FieldPathCheck.PathEnd end;
        if (ownField.contains("[]")) {
            String rowClass = FieldPathCheck.rowClass(model, ownField, targetClass);
            if (rowClass == null) {
                return;
            }
            // "items[].start" 는 그 행의 start
            end = FieldPathCheck.follow(model, wildcard < 0 ? target : target.substring(wildcard + 3), rowClass);
            if (end.missing() != null && wildcard < 0 && FieldPathCheck.follow(model, target, targetClass).missing() == null) {
                return;
            }
        } else if (wildcard < 0) {
            end = FieldPathCheck.follow(model, target, targetClass);
        } else {
            return;
        }
        if (end.missing() != null) {
            warnings.add(new CriterionIssue(line, "'" + ownField + "'의 비교 대상 필드 '" + target + "'가 " + end.owner()
                    + "에 없습니다 (바깥 객체 필드를 참조하는 NESTED/EACH 하위 검증기라면 무시해도 됩니다)"));
        }
    }

    /** 규칙 호출 앞의 가장 가까운 {@code .field("이름")}의 이름, 소스로 알 수 없으면 null | Name of the nearest preceding .field("name"), or null */
    private String owningFieldName(MethodCallExpr ruleCall) {
        MethodCallExpr field = FieldPathCheck.owningField(ruleCall);
        return field == null ? null : model.constantString(field.getArguments().get(0));
    }

    /**
     * 조건은 바로 앞 규칙이 아니라 {@code field(...)} 의 규칙 전체에 걸린다. {@code rule(A).when(...).rule(B)} 처럼 앞뒤에 모두 규칙이 있으면
     * 앞 규칙에만 건 것으로 잘못 읽었을 수 있어 경고한다(같은 필드에서 한 번만).
     */
    private void checkConditionScope(MethodCallExpr when, int line, List<CriterionIssue> warnings) {
        MethodCallExpr field = FieldPathCheck.owningField(when);
        if (field == null || !model.startsAtValidator(when) && model.findTargetClassForCall(when) == null) {
            return;
        }
        boolean ruleBefore = false;
        for (Expression before = when.getScope().orElseThrow(); before != field; before = ((MethodCallExpr) before).getScope().orElseThrow()) {
            String name = ((MethodCallExpr) before).getNameAsString();
            if ("when".equals(name)) {
                return; // 앞의 when 에서 이미 보았다
            }
            ruleBefore |= "rule".equals(name);
        }
        if (!ruleBefore) {
            return;
        }
        Node after = when;
        while (after.getParentNode().orElse(null) instanceof MethodCallExpr next && next.getScope().orElse(null) == after
                && !"field".equals(next.getNameAsString())) {
            if ("rule".equals(next.getNameAsString())) {
                String name = String.valueOf(field.getArguments().get(0));
                warnings.add(new CriterionIssue(line, "when(" + when.getArguments().get(0) + ", …) 은 field(" + name
                        + ")의 규칙 전체에 걸려, 앞에 적은 규칙도 조건이 맞을 때만 실행됩니다. 일부 규칙에만 걸려면 field(" + name
                        + ")를 한 번 더 적어 나누고, 전체에 거는 것이 맞으면 when 을 field 바로 뒤로 옮기십시오"));
                return;
            }
            after = next;
        }
    }

    private static boolean isLiteral(Expression expr) {
        return expr instanceof LiteralExpr
                || (expr instanceof UnaryExpr unary && unary.getExpression() instanceof LiteralExpr);
    }

    /** 리터럴의 값 텍스트 (문자열은 내용, 숫자는 접미사 L 제외) | The literal's value text */
    private static String literalText(Expression expr) {
        if (expr instanceof StringLiteralExpr str) {
            return str.asString();
        }
        if (expr instanceof TextBlockLiteralExpr block) {
            return block.asString();
        }
        if (expr instanceof UnaryExpr unary) {
            String sign = unary.getOperator() == UnaryExpr.Operator.MINUS ? "-" : "";
            return sign + literalText(unary.getExpression());
        }
        if (expr instanceof LongLiteralExpr longLiteral) {
            return longLiteral.getValue().replaceAll("[lL]$", "").replace("_", "");
        }
        if (expr instanceof IntegerLiteralExpr intLiteral) {
            return intLiteral.getValue().replace("_", "");
        }
        if (expr instanceof DoubleLiteralExpr doubleLiteral) {
            return doubleLiteral.getValue().replaceAll("[dDfF]$", "").replace("_", "");
        }
        return expr.toString();
    }

    /** 규칙 기준값·조건 값 검사에서 발견한 오류 또는 경고 | An error or warning from the criterion check */
    static final class CriterionIssue {
        final int lineNumber;
        final String message;

        CriterionIssue(int lineNumber, String message) {
            this.lineNumber = lineNumber;
            this.message = message;
        }
    }
}
