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
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.IdentityHashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Collectors;
import java.util.stream.Stream;

import com.github.javaparser.ParserConfiguration;
import com.github.javaparser.JavaParser;
import com.github.javaparser.ParseProblemException;
import com.github.javaparser.ParseResult;
import com.github.javaparser.ast.CompilationUnit;
import com.github.javaparser.ast.ImportDeclaration;
import com.github.javaparser.ast.Modifier;
import com.github.javaparser.ast.Node;
import com.github.javaparser.ast.NodeList;
import com.github.javaparser.ast.body.AnnotationDeclaration;
import com.github.javaparser.ast.body.ClassOrInterfaceDeclaration;
import com.github.javaparser.ast.body.ConstructorDeclaration;
import com.github.javaparser.ast.body.EnumConstantDeclaration;
import com.github.javaparser.ast.body.EnumDeclaration;
import com.github.javaparser.ast.body.FieldDeclaration;
import com.github.javaparser.ast.body.InitializerDeclaration;
import com.github.javaparser.ast.body.MethodDeclaration;
import com.github.javaparser.ast.body.Parameter;
import com.github.javaparser.ast.body.BodyDeclaration;
import com.github.javaparser.ast.body.RecordDeclaration;
import com.github.javaparser.ast.body.TypeDeclaration;
import com.github.javaparser.ast.body.VariableDeclarator;
import com.github.javaparser.ast.expr.AssignExpr;
import com.github.javaparser.ast.expr.BinaryExpr;
import com.github.javaparser.ast.expr.CastExpr;
import com.github.javaparser.ast.expr.CharLiteralExpr;
import com.github.javaparser.ast.expr.EnclosedExpr;
import com.github.javaparser.ast.expr.Expression;
import com.github.javaparser.ast.expr.FieldAccessExpr;
import com.github.javaparser.ast.expr.LambdaExpr;
import com.github.javaparser.ast.expr.MethodCallExpr;
import com.github.javaparser.ast.expr.NameExpr;
import com.github.javaparser.ast.expr.ObjectCreationExpr;
import com.github.javaparser.ast.expr.StringLiteralExpr;
import com.github.javaparser.ast.expr.SuperExpr;
import com.github.javaparser.ast.expr.SwitchExpr;
import com.github.javaparser.ast.expr.TextBlockLiteralExpr;
import com.github.javaparser.ast.expr.ThisExpr;
import com.github.javaparser.ast.expr.TypePatternExpr;
import com.github.javaparser.ast.expr.VariableDeclarationExpr;
import com.github.javaparser.ast.nodeTypes.NodeWithImplements;
import com.github.javaparser.ast.nodeTypes.NodeWithTypeParameters;
import com.github.javaparser.ast.stmt.BlockStmt;
import com.github.javaparser.ast.stmt.CatchClause;
import com.github.javaparser.ast.stmt.ExpressionStmt;
import com.github.javaparser.ast.stmt.ForEachStmt;
import com.github.javaparser.ast.stmt.ForStmt;
import com.github.javaparser.ast.stmt.LocalClassDeclarationStmt;
import com.github.javaparser.ast.stmt.LocalRecordDeclarationStmt;
import com.github.javaparser.ast.stmt.Statement;
import com.github.javaparser.ast.stmt.SwitchEntry;
import com.github.javaparser.ast.stmt.TryStmt;
import com.github.javaparser.ast.type.ArrayType;
import com.github.javaparser.ast.type.ClassOrInterfaceType;
import com.github.javaparser.ast.type.PrimitiveType;
import com.github.javaparser.ast.type.Type;
import com.github.javaparser.ast.type.UnknownType;
import com.github.javaparser.ast.type.VarType;
import com.github.javaparser.ast.type.WildcardType;

import org.gradle.api.logging.Logger;

/**
 * 스캔 소스의 구문 트리와 타입을 읽는다: 파일 해석, DTO 의 필드 목록, 식·변수의 선언 타입 추론.
 * 검사 클래스들이 함께 쓰며, 태스크 실행 한 번 동안만 산다.
 */
final class SourceModel {

    /** 로드된 JavaParser 의 가장 높은 정식(JAVA_N, 미리보기 제외) 문법 수준 */
    static final ParserConfiguration.LanguageLevel NEWEST_LANGUAGE_LEVEL = java.util.Arrays
            .stream(ParserConfiguration.LanguageLevel.values())
            .filter(level -> level.name().matches("JAVA_\\d+"))
            .max(java.util.Comparator.comparingInt(level -> Integer.parseInt(level.name().substring(5))))
            .orElse(ParserConfiguration.LanguageLevel.CURRENT);

    /**
     * 이 분석 전용 파서. 사용자 소스는 라이브러리 기준(Java 17)보다 새 문법을 쓸 수 있으므로, 실행 시 로드된 JavaParser 가
     * 지원하는 가장 높은 정식 Java 문법 수준으로 읽는다(하위 문법도 그대로 읽음). 상수(JAVA_25 등)를 직접 쓰지 않는 것은
     * 컴파일 클래스패스 앞에 Gradle 배포판의 옛 JavaParser 가 오기 때문 — JavaParser 를 올리면 새 수준을 자동으로 쓴다.
     * 전역 StaticJavaParser 설정은 바꾸지 않는다(같은 데몬의 다른 플러그인 영향 방지)
     */
    private final JavaParser parser = new JavaParser(new ParserConfiguration().setLanguageLevel(NEWEST_LANGUAGE_LEVEL));

    private final List<File> sourceRoots;
    private final Logger logger;

    /**
     * @param sourceRoots DTO 를 찾을 소스 루트들
     * @param logger      분석 결과를 남길 로거
     */
    SourceModel(List<File> sourceRoots, Logger logger) {
        this.sourceRoots = sourceRoots;
        this.logger = logger;
    }

    /** 읽은 파일의 구문 트리. 같은 파일에 중첩된 DTO 가 여럿이어도 한 번만 해석한다 */
    private final Map<Path, CompilationUnit> parsed = new HashMap<>();

    CompilationUnit parse(Path file) throws IOException {
        CompilationUnit cu = parsed.get(file);
        if (cu == null) {
            cu = parseUncached(file);
            parsed.put(file, cu);
        }
        return cu;
    }

    private CompilationUnit parseUncached(Path file) throws IOException {
        ParseResult<CompilationUnit> result = parser.parse(file);
        if (!result.isSuccessful() || result.getResult().isEmpty()) {
            throw new ParseProblemException(result.getProblems());
        }
        return result.getResult().get();
    }

    /** Fields (name to declared type) per analyzed DTO class | 분석한 DTO 클래스별 필드 (이름 → 선언 타입) 캐시 */
    private final Map<String, Map<String, FieldRef>> fieldCache = new LinkedHashMap<>();

    /** A field's declared type; null when it leads to no checkable type | 필드의 선언 타입. 더 따라갈 타입이 없으면 null */
    record FieldRef(Type type) {
    }

    /** List of DTOs for which analysis results have already been logged to prevent log overflow | 로그 오버플로우 방지를 위해 이미 분석 결과를 출력한 DTO 목록 */
    private final Set<String> loggedDTOs = new HashSet<>();

    /** 스캔 소스에서 다른 타입의 필드(또는 그 컬렉션·배열 요소) 타입으로 쓰인 클래스들, 처음 필요할 때 만든다 */
    private Set<String> nestableClasses;

    /** 스캔 소스의 상위 타입 → 바로 아래 하위 타입들({@link #nestableClasses} 와 함께 만든다) */
    private final Map<String, Set<String>> subclasses = new HashMap<>();

    /** 스캔 소스의 제네릭 타입 선언들({@code BulkRequest<T>}) */
    private final Map<String, TypeDeclaration<?>> genericTypes = new HashMap<>();

    /** 제네릭 타입 이름 → 소스 어디서든 그 타입 인자로 쓰인 클래스들({@code BulkRequest<Item>} 의 Item) */
    private final Map<String, Set<String>> typeArguments = new HashMap<>();

    /** 해석하지 못한 소스의 내용. 어떤 필드가 있는지 모르므로 거기 나오는 이름은 필드 타입일 수 있는 것으로 본다 */
    private final List<String> unreadSources = new ArrayList<>();

    /** java.lang types usable without an import; never DTOs in the scanned sources | import 없이 쓰는 java.lang 타입. 스캔 소스의 DTO 가 아님 */
    private static final Set<String> JAVA_LANG_TYPES = Set.of(
            "Object", "String", "CharSequence", "Number", "Integer", "Long", "Short", "Byte", "Double", "Float",
            "Boolean", "Character");

    /**
     * {@code .field()} 호출이 속한 체인을 거슬러 올라가 대상 DTO 클래스명을 추론합니다.
     * <ul>
     * <li>명시적 타입 인자: {@code S2Validator.<Dto>builder()}, {@code S2Validator.<Dto>of(x)}</li>
     * <li>타입 추론: {@code S2Validator.of(dto)}는 인자의 선언 타입(메서드·람다 파라미터, 지역 변수, 필드,
     * {@code var x = new Dto()}, {@code new Dto()}, 캐스트)에서 DTO 를 찾습니다. {@code builder()}는 Java 가 체인 앞쪽의
     * 타입을 대입 대상에서 추론하지 않으므로 타입 인자가 필수입니다.</li>
     * <li>{@code ?}, {@code Object}, JDK 타입({@code Map} 등), 판별할 수 없는 타입은 검사하지 않습니다.</li>
     * </ul>
     * <p>
     * {@code S2Validator.builder()}가 변수에 담겨 여러 문장으로 나뉘어 사용된 경우
     * (예: {@code var b = S2Validator.<Dto>builder(); b.field(...)}), 체이닝이 변수에서
     * 끊긴 지점을 감지하여 같은 이름의 변수 선언을 찾아 그 초기화식으로 추적을 이어간다.
     * 이 방식이 없으면 체인이 끊기는 순간 검증이 조용히 생략된다.
     *
     * @param fieldCall 분석할 메서드 호출 표현식
     * @return 추론된 클래스의 Full Name (추론 불가 시 null 반환)
     */
    String findTargetClassForCall(MethodCallExpr fieldCall) {
        MethodCallExpr current = fieldCall;
        // 변수 추적 시 동일 이름을 반복 방문하지 않도록 하여 순환 참조로 인한 무한 루프를 방지함
        Set<String> visitedVariables = new HashSet<>();

        while (current != null) {
            String name = current.getNameAsString();
            if ("builder".equals(name) || "of".equals(name)) {
                if (startsChain(current, Library.VALIDATOR)) {
                    Optional<NodeList<Type>> typeArgs = current.getTypeArguments();
                    if (typeArgs.isPresent() && !typeArgs.get().isEmpty()) {
                        return toCheckableClassName(typeArgs.get().get(0));
                    }
                    // No type argument: of(dto) infers T from its argument. | 타입 인자 없음: of(dto)는 인자에서 T 를 추론
                    if ("of".equals(name) && !current.getArguments().isEmpty()) {
                        return toCheckableClassName(inferExpressionType(current.getArguments().get(0), 0));
                    }
                    return null;
                }
            }

            if (current.getScope().isEmpty()) {
                break;
            }

            var scope = current.getScope().get();
            if (scope instanceof MethodCallExpr scopedCall) {
                current = scopedCall;
            } else if (scope instanceof NameExpr nameExpr && visitedVariables.add(nameExpr.getNameAsString())) {
                current = findInitializerCall(nameExpr, nameExpr.getNameAsString());
            } else {
                break;
            }
        }

        return null;
    }

    /**
     * Converts a type to the class name to check, or {@code null} when it cannot be a DTO in the scanned sources
     * (wildcards, primitives, arrays, {@code Object}, JDK types). Type arguments are erased ({@code Box<Item>} → Box).
     *
     * <p>
     * <b>[한국어 설명]</b>
     * </p>
     * 타입을 검사할 클래스명으로 바꿉니다. 스캔 소스의 DTO 일 수 없는 타입(와일드카드, 기본형, 배열, {@code Object}, JDK 타입)은
     * {@code null}을 반환하며, 타입 인자는 지웁니다({@code Box<Item>} → Box).
     *
     * @param type The type as written in the source, or null | 소스에 적힌 타입 (없으면 null)
     * @return The fully qualified class name, or null | 전체 클래스명, 검사 불가 시 null
     */
    String toCheckableClassName(Type type) {
        if (!(type instanceof ClassOrInterfaceType classType)) {
            return null;
        }
        String simpleName = classType.getNameWithScope();
        CompilationUnit cu = getCU(type);
        boolean imported = cu != null && cu.getImports().stream()
                .anyMatch(importDecl -> importDecl.getNameAsString().endsWith("." + simpleName));
        if (!imported && JAVA_LANG_TYPES.contains(simpleName)) {
            return null;
        }
        String fullName = resolveFullClassName(type, simpleName);
        if (fullName == null || fullName.startsWith("java.") || fullName.startsWith("javax.")) {
            return null;
        }
        return fullName;
    }

    /**
     * Returns the declared type of an expression passed to {@code S2Validator.of(...)}, when it can be read from the
     * source alone.
     *
     * <p>
     * <b>[한국어 설명]</b>
     * </p>
     * {@code S2Validator.of(...)}에 전달된 식의 선언 타입을 소스만으로 알 수 있으면 반환합니다.
     *
     * @param expr  The argument expression | 인자 식
     * @param depth Recursion depth for {@code var} initializers | {@code var} 초기화식 추적 깊이
     * @return The type, or null when unknown | 타입, 알 수 없으면 null
     */
    private Type inferExpressionType(Expression expr, int depth) {
        if (depth > 4 || expr == null) {
            return null;
        }
        if (expr instanceof EnclosedExpr enclosed) {
            return inferExpressionType(enclosed.getInner(), depth + 1);
        }
        if (expr instanceof ObjectCreationExpr creation) {
            return creation.getType();
        }
        if (expr instanceof CastExpr cast) {
            return cast.getType();
        }
        if (expr instanceof NameExpr nameExpr) {
            return findDeclaredType(nameExpr.getNameAsString(), expr, depth);
        }
        if (expr instanceof FieldAccessExpr fieldAccess && fieldAccess.getScope() instanceof ThisExpr) {
            // this.x 는 같은 이름의 지역 변수·파라미터가 있어도 필드다
            return typeOfVariable(findField(expr, fieldAccess.getNameAsString()), depth);
        }
        return null;
    }

    /**
     * Finds the declared type of a variable visible at {@code from}: parameters and local variables of the enclosing
     * lambdas, methods and constructors (nearest scope first), then fields of the enclosing types.
     *
     * <p>
     * <b>[한국어 설명]</b>
     * </p>
     * {@code from} 위치에서 보이는 변수의 선언 타입을 찾습니다. 감싸는 람다·메서드·생성자의 파라미터와 지역 변수(가까운 순)를 먼저,
     * 그다음 감싸는 타입의 필드를 봅니다.
     *
     * @param name  The variable name | 변수 이름
     * @param from  The node that uses the variable | 변수를 사용하는 노드
     * @param depth Recursion depth for {@code var} initializers | {@code var} 초기화식 추적 깊이
     * @return The declared type, or null when not found or not explicit | 선언 타입, 없거나 명시되지 않았으면 null
     */
    private Type findDeclaredType(String name, Node from, int depth) {
        return typeOfVariable(findVariable(from, name), depth);
    }

    /** 변수를 선언한 노드에 적힌 타입, {@code var} 면 초기화식의 타입 */
    private Type typeOfVariable(Node declaration, int depth) {
        if (declaration instanceof Parameter param) {
            return param.getType() instanceof UnknownType ? null : param.getType();
        }
        if (declaration instanceof TypePatternExpr pattern) {
            return pattern.getType() instanceof VarType ? null : pattern.getType();
        }
        if (declaration instanceof VariableDeclarator declarator) {
            if (declarator.getType() instanceof VarType) {
                return declarator.getInitializer().map(init -> inferExpressionType(init, depth + 1)).orElse(null);
            }
            return declarator.getType();
        }
        return null;
    }

    /**
     * 사용 지점에서 보이는 범위에서 지정된 이름의 변수 선언을 찾아, 그 초기화식이 메서드 호출이면 반환한다.
     * {@link #findTargetClassForCall}이 변수에서 끊긴 빌더 체인을 계속 추적할 수 있도록 돕는다.
     *
     * @param from         변수를 사용하는 노드
     * @param variableName 찾을 변수 이름
     * @return 초기화식(메서드 호출), 없거나 메서드 호출이 아니면 null
     */
    private MethodCallExpr findInitializerCall(Node from, String variableName) {
        return findVariable(from, variableName) instanceof VariableDeclarator declarator
                ? declarator.getInitializer().filter(MethodCallExpr.class::isInstance).map(MethodCallExpr.class::cast).orElse(null)
                : null;
    }

    /**
     * 사용 지점에서 그 이름으로 보이는 변수의 선언을 Java 의 유효 범위대로 찾는다: 가까운 블록·반복문·람다·메서드부터 바깥으로, 그다음
     * 감싸는 타입의 필드. 같은 메서드라도 형제 블록이나 다른 반복문의 같은 이름 변수는 보지 않는다.
     *
     * @return {@link VariableDeclarator}(지역 변수·필드), {@link Parameter}, {@link TypePatternExpr} 중 하나, 못 찾으면 null
     */
    static Node findVariable(Node from, String name) {
        Node child = from;
        for (Node node = from.getParentNode().orElse(null); node != null; child = node, node = node.getParentNode().orElse(null)) {
            Node found = declaredAt(node, child, name);
            if (found != null) {
                return found;
            }
        }
        return null;
    }

    /** {@code node} 가 자기 안의 {@code child} 에 보여 주는, 그 이름의 변수 선언. 없으면 null */
    private static Node declaredAt(Node node, Node child, String name) {
        if (node instanceof BlockStmt block) {
            return declaredBefore(block.getStatements(), child, name);
        } else if (node instanceof SwitchEntry entry) {
            return declaredBefore(entry.getStatements(), child, name);
        } else if (node instanceof ForEachStmt loop) {
            return child == loop.getBody() ? declaredIn(loop.getVariable(), name) : null;
        } else if (node instanceof ForStmt loop) {
            return loop.getInitialization().stream().map(init -> declaredIn(init, name)).filter(java.util.Objects::nonNull)
                    .findFirst().orElse(null);
        } else if (node instanceof TryStmt tryStmt) {
            return child instanceof CatchClause || tryStmt.getFinallyBlock().orElse(null) == child ? null
                    : tryStmt.getResources().stream().map(resource -> declaredIn(resource, name))
                            .filter(java.util.Objects::nonNull).findFirst().orElse(null);
        } else if (node instanceof CatchClause clause) {
            return named(List.of(clause.getParameter()), name);
        } else if (node instanceof LambdaExpr lambda) {
            return named(lambda.getParameters(), name);
        } else if (node instanceof MethodDeclaration method) {
            return parameterOrPattern(method, method.getParameters(), name);
        } else if (node instanceof ConstructorDeclaration constructor) {
            return parameterOrPattern(constructor, constructor.getParameters(), name);
        } else if (node instanceof InitializerDeclaration || node instanceof FieldDeclaration) {
            return parameterOrPattern(node, List.of(), name);
        }
        // 생성자 인자(new Rules(NAME) { … }, enum 상수의 인자)에서는 그 몸체의 필드가 보이지 않는다
        return child instanceof BodyDeclaration<?> ? fieldOf(node, name) : null;
    }

    /** 있는지 없는지 소스로 알 수 없는 선언 */
    private static final Node UNKNOWN = new Parameter(new UnknownType(), "unknown");

    /** 식이 나타내는 체인: 메서드 호출 그 자체, 또는 다시 대입하지 않는 변수에 담은 메서드 호출. 그 밖에는 null */
    static MethodCallExpr chainOf(Expression expression) {
        if (expression instanceof NameExpr use && findVariable(use, use.getNameAsString()) instanceof VariableDeclarator variable
                && keepsInitialValue(variable)) {
            return variable.getInitializer().filter(MethodCallExpr.class::isInstance).map(MethodCallExpr.class::cast).orElse(null);
        }
        return expression instanceof MethodCallExpr call ? call : null;
    }

    /** 상수가 다른 상수를 가리키는 것을 따라가는 최대 횟수(서로를 가리키는 상수에서 멈추게) */
    private static final int MAX_CONSTANT_DEPTH = 8;

    /**
     * 컴파일할 때 정해지는 문자열 식의 값: 문자열, 값이 바뀌지 않는 변수·상수({@code NAME}, {@code Fields.NAME}), 이들을 {@code +} 로 이은 것.
     *
     * @return 식의 값. 실행해야 알 수 있거나(파라미터, 메서드 결과) 소스로는 확실하지 않으면 null
     */
    String constantString(Expression expr) {
        return constantString(expr, 0);
    }

    private String constantString(Expression expr, int depth) {
        if (expr instanceof StringLiteralExpr literal) {
            return literal.asString();
        }
        if (expr instanceof TextBlockLiteralExpr block) {
            return block.asString();
        }
        if (expr instanceof EnclosedExpr enclosed) {
            return constantString(enclosed.getInner(), depth);
        }
        if (expr instanceof BinaryExpr sum && sum.getOperator() == BinaryExpr.Operator.PLUS) {
            String left = constantString(sum.getLeft(), depth);
            String right = constantString(sum.getRight(), depth);
            if (left != null && sum.getRight() instanceof CharLiteralExpr character) { // PREFIX + '.'
                return left + character.asChar();
            }
            return left == null || right == null ? null : left + right;
        }
        if (depth == MAX_CONSTANT_DEPTH) {
            return null;
        }
        Node declaration = expr instanceof NameExpr use ? findConstant(use)
                : expr instanceof FieldAccessExpr use ? findConstant(use) : null;
        return declaration instanceof VariableDeclarator variable && keepsInitialValue(variable)
                ? variable.getInitializer().map(value -> constantString(value, depth + 1)).orElse(null) : null;
    }

    /** 선언할 때의 값이 바뀌지 않는 변수인지: {@code final}·인터페이스의 필드, 다시 대입하지 않는 지역 변수 */
    private static boolean keepsInitialValue(VariableDeclarator variable) {
        Node declaration = variable.getParentNode().orElse(null);
        if (declaration instanceof FieldDeclaration field) {
            // isFinal() 은 인터페이스의 메서드 안에 만든 익명 클래스의 필드에도 참이다
            return field.hasModifier(Modifier.Keyword.FINAL) || isInterface(field.getParentNode().orElse(null));
        }
        Node block = declaration;
        while (block != null && !(block instanceof BlockStmt)) {
            block = block.getParentNode().orElse(null);
        }
        return block != null && block.findFirst(AssignExpr.class,
                assign -> assign.getTarget().toString().equals(variable.getNameAsString())).isEmpty();
    }

    private static boolean isInterface(Node type) {
        return type instanceof ClassOrInterfaceDeclaration clazz && clazz.isInterface() || type instanceof AnnotationDeclaration;
    }

    /**
     * 이름만 적은 상수({@code NAME})의 선언을 Java 의 순서대로 찾는다: 보이는 변수, 감싸는 타입의 필드(물려받은 것 포함), static import.
     *
     * @return 찾은 선언. 소스가 없는 상위 타입에 같은 이름이 있을 수 있으면 {@link #UNKNOWN}, 못 찾으면 null
     */
    private Node findConstant(NameExpr use) {
        String name = use.getNameAsString();
        Node child = use;
        for (Node node = use.getParentNode().orElse(null); node != null; child = node, node = node.getParentNode().orElse(null)) {
            Node found = declaredAt(node, child, name);
            if (found == null && child instanceof BodyDeclaration<?>) {
                // 여러 상위 타입에 있으면 이름이 모호해 컴파일되지 않으므로, 소스에서 찾은 것이 있으면 그것이 맞다
                found = inheritedFields(node, name).stream().max(Comparator.comparing(field -> field != UNKNOWN)).orElse(null);
            }
            if (found != null) {
                return found;
            }
        }
        CompilationUnit cu = getCU(use);
        List<ImportDeclaration> imports = cu == null ? List.of() : cu.getImports().stream().filter(ImportDeclaration::isStatic).toList();
        for (ImportDeclaration single : imports) {
            String imported = single.getNameAsString();
            if (!single.isAsterisk() && imported.endsWith("." + name)) {
                Node found = fieldOfType(imported.substring(0, imported.length() - name.length() - 1), name, use);
                if (found == UNKNOWN || isImportable(found, use)) {
                    return found;
                }
            }
        }
        return imports.stream().filter(ImportDeclaration::isAsterisk).map(all -> fieldOfType(all.getNameAsString(), name, use))
                .filter(found -> isImportable(found, use)).findFirst().orElse(null);
    }

    /** static import 로 가져올 수 있는 필드인지: 보이는 static 필드 */
    private static boolean isImportable(Node variable, Node user) {
        return variable instanceof VariableDeclarator && isAccessible(variable, user)
                && variable.getParentNode().orElse(null) instanceof FieldDeclaration field && field.isStatic();
    }

    /** 타입 이름을 붙인 상수({@code Fields.NAME}, {@code com.example.Fields.NAME})의 선언 */
    private Node findConstant(FieldAccessExpr use) {
        Expression scope = use.getScope();
        while (scope instanceof FieldAccessExpr qualified) {
            scope = qualified.getScope();
        }
        Node variable = scope instanceof NameExpr first ? findConstant(first) : scope;
        if (variable != null && variable != UNKNOWN) {
            return null; // 변수가 가리키는 객체의 필드, 그리고 this.x·call().x
        }
        String typeName = resolveFullClassName(use, use.getScope().toString());
        return typeName == null ? null : fieldOfType(typeName, use.getNameAsString(), use);
    }

    /**
     * 타입 이름으로 고른 필드({@code Fields.NAME}, static import). 물려받은 것도 본다.
     *
     * @param user 필드를 쓰는 곳
     * @return 타입의 소스가 없으면 {@link #UNKNOWN}, 그런 필드가 없으면 null
     */
    private Node fieldOfType(String canonicalName, String name, Node user) {
        TypeDeclaration<?> type = declarationOf(canonicalName);
        if (type == null) {
            return UNKNOWN;
        }
        Node own = fieldOf(type, name);
        if (own != null) {
            return own;
        }
        // 쓰는 곳에서 보이는 것이 먼저다. 다른 패키지의 protected 필드는 그것뿐일 때만(하위 타입 안에서 쓴 것)
        List<Node> inherited = inheritedFields(type, name);
        return inherited.stream().filter(field -> field != UNKNOWN && isAccessible(field, user)).findFirst()
                .orElseGet(() -> inherited.stream().filter(field -> field == UNKNOWN || isInherited(field, user))
                        .min(Comparator.comparing(field -> field != UNKNOWN)).orElse(null));
    }

    /** 상위 타입에서 물려받는 그 이름의 필드들. 소스가 없는 상위 타입에 있을 수 있으면 {@link #UNKNOWN} 도 든다 */
    private List<Node> inheritedFields(Node type, String name) {
        return inheritedFields(type, name, Collections.newSetFromMap(new IdentityHashMap<>()));
    }

    private List<Node> inheritedFields(Node type, String name, Set<Node> visited) {
        List<Node> inherited = new ArrayList<>();
        for (ClassOrInterfaceType superType : visited.add(type) ? superTypesOf(type) : List.<ClassOrInterfaceType>of()) {
            String superName = superType.getNameWithScope();
            String fullName = resolveFullClassName(superType, superName);
            TypeDeclaration<?> declaration = fullName == null ? null : declarationOf(fullName);
            if (declaration == null) {
                Class<?> jdkType = jdkType(getCU(superType), superName);
                if (jdkType == null || hasField(jdkType, name)) {
                    inherited.add(UNKNOWN);
                }
                continue;
            }
            Node own = fieldOf(declaration, name);
            (own != null ? List.of(own) : inheritedFields(declaration, name, visited)).stream()
                    .filter(field -> isInherited(field, type)).forEach(inherited::add);
        }
        return inherited;
    }

    /** 하위 타입이 물려받는 필드인지: {@code private} 필드와 다른 패키지의 공개하지 않은 필드는 아니다 */
    private static boolean isInherited(Node variable, Node heir) {
        return isAccessible(variable, heir)
                || variable.getParentNode().orElse(null) instanceof FieldDeclaration field && field.isProtected();
    }

    /** 다른 타입에서 이름으로 쓸 수 있는 필드인지(하위 타입에서만 되는 다른 패키지의 {@code protected} 필드는 빼고) */
    private static boolean isAccessible(Node variable, Node user) {
        return !(variable.getParentNode().orElse(null) instanceof FieldDeclaration field)
                || field.isPublic() || isInterface(field.getParentNode().orElse(null))
                || !field.isPrivate() && packageOf(field).equals(packageOf(user));
    }

    private static String packageOf(Node node) {
        CompilationUnit cu = getCU(node);
        return cu == null ? "" : cu.getPackageDeclaration().map(declaration -> declaration.getNameAsString()).orElse("");
    }

    /** 상속하거나 구현한다고 적은 타입들. 익명 클래스면 만드는 타입 */
    private static List<ClassOrInterfaceType> superTypesOf(Node type) {
        List<ClassOrInterfaceType> superTypes = new ArrayList<>();
        if (type instanceof ClassOrInterfaceDeclaration clazz) {
            superTypes.addAll(clazz.getExtendedTypes());
        }
        if (type instanceof NodeWithImplements<?> implementing) {
            superTypes.addAll(implementing.getImplementedTypes());
        }
        if (type instanceof ObjectCreationExpr creation) {
            superTypes.add(creation.getType());
        }
        return superTypes;
    }

    /** 감싸는 타입들에서 그 이름의 필드(레코드는 구성 요소) 선언 */
    private static Node findField(Node from, String name) {
        for (Node node = from.getParentNode().orElse(null); node != null; node = node.getParentNode().orElse(null)) {
            Node found = fieldOf(node, name);
            if (found != null) {
                return found;
            }
        }
        return null;
    }

    private static Node fieldOf(Node node, String name) {
        List<BodyDeclaration<?>> members = node instanceof TypeDeclaration<?> type ? type.getMembers()
                : node instanceof EnumConstantDeclaration constant ? constant.getClassBody()
                : node instanceof ObjectCreationExpr creation ? creation.getAnonymousClassBody().orElseGet(NodeList::new) : List.of();
        for (BodyDeclaration<?> member : members) {
            if (member instanceof FieldDeclaration field) {
                for (VariableDeclarator declarator : field.getVariables()) {
                    if (name.equals(declarator.getNameAsString())) {
                        return declarator;
                    }
                }
            }
        }
        return node instanceof RecordDeclaration recordDecl ? named(recordDecl.getParameters(), name) : null;
    }

    /** 사용 지점이 든 문장보다 앞에 선언된 지역 변수 */
    private static Node declaredBefore(List<Statement> statements, Node user, String name) {
        for (Statement statement : statements) {
            if (statement == user) {
                break;
            }
            Node found = statement instanceof ExpressionStmt expression ? declaredIn(expression.getExpression(), name) : null;
            if (found != null) {
                return found;
            }
        }
        return null;
    }

    private static Node declaredIn(Expression expression, String name) {
        if (expression instanceof VariableDeclarationExpr declaration) {
            for (VariableDeclarator declarator : declaration.getVariables()) {
                if (name.equals(declarator.getNameAsString())) {
                    return declarator;
                }
            }
        }
        return null;
    }

    private static Node named(List<Parameter> parameters, String name) {
        return parameters.stream().filter(param -> name.equals(param.getNameAsString())).findFirst().orElse(null);
    }

    /**
     * 파라미터, 없으면 {@code instanceof Foo f}·{@code case Foo f} 의 패턴 변수. 패턴 변수의 유효 범위는 흐름을 따라가야 알 수 있으므로
     * 메서드 안에 그 이름이 하나뿐이고 같은 이름의 필드도 없을 때만 쓰고, 그 밖에는 타입을 모르는 것으로 둔다.
     */
    private static Node parameterOrPattern(Node callable, List<Parameter> parameters, String name) {
        Node parameter = named(parameters, name);
        if (parameter != null) {
            return parameter;
        }
        List<TypePatternExpr> patterns = callable.findAll(TypePatternExpr.class, pattern -> name.equals(pattern.getNameAsString()));
        if (patterns.isEmpty()) {
            return null;
        }
        return patterns.size() == 1 && findField(callable, name) == null ? patterns.get(0) : new Parameter(new UnknownType(), name);
    }

    /**
     * 식의 값이 버려지는지: 그 식이 문장 전체일 때. JavaParser 는 식 람다의 몸체({@code () -> expr})와 switch 식의 화살표
     * 결과({@code case A -> expr;})도 문장으로 만들지만, 그 값은 쓰이므로 버려지는 것이 아니다.
     */
    static boolean isDiscarded(Expression expression) {
        if (!(expression.getParentNode().orElse(null) instanceof ExpressionStmt statement)) {
            return false;
        }
        Node owner = statement.getParentNode().orElse(null);
        return !(owner instanceof LambdaExpr)
                && !(owner instanceof SwitchEntry entry && entry.getType() == SwitchEntry.Type.EXPRESSION
                        && entry.getParentNode().orElse(null) instanceof SwitchExpr);
    }

    /** 해당 노드가 속한 CompilationUnit(파일 전체 구조)을 획득하는 헬퍼 메서드 */
    static CompilationUnit getCU(Node node) {
        Node current = node;
        while (current != null && !(current instanceof CompilationUnit)) {
            current = current.getParentNode().orElse(null);
        }
        return (CompilationUnit) current;
    }

    /** 주어진 노드를 감싸는 가장 가까운 메서드/생성자/람다 본문을 찾습니다(변수 사용처 탐색 범위 결정용). */
    static Node findEnclosingCallableBody(Node node) {
        Node current = node;
        while (current != null) {
            if (current instanceof MethodDeclaration || current instanceof ConstructorDeclaration
                    || current instanceof LambdaExpr) {
                return current;
            }
            current = current.getParentNode().orElse(null);
        }
        return null;
    }

    /**
     * Returns the field names a validator may use for a DTO: its own fields and record components, plus those of the
     * superclasses found in the scanned sources. A nested DTO ({@code Outer.Form}) is read from its outer type's file.
     *
     * <p>
     * <b>[한국어 설명]</b>
     * </p>
     * DTO 에서 검증기가 쓸 수 있는 필드명을 반환합니다. 그 타입 자신의 필드와 레코드 컴포넌트, 스캔 소스에서 찾은 상위 클래스의 필드를 모읍니다.
     * 중첩 DTO({@code Outer.Form})는 바깥 타입의 파일에서 읽습니다. 같은 파일의 다른 타입 필드는 섞지 않습니다.
     *
     * @param fullClassName The canonical class name | 정식 클래스명 (중첩이면 {@code com.example.Outer.Form})
     * @return The field names, or null when the source is not found | 필드명 집합, 소스를 찾지 못하면 null
     */
    Set<String> getAllFieldNames(String fullClassName) {
        Map<String, FieldRef> fields = getFields(fullClassName);
        return fields == null ? null : fields.keySet();
    }

    /** The fields of a DTO with their declared types ({@link #getAllFieldNames}) | DTO 의 필드와 선언 타입 */
    Map<String, FieldRef> getFields(String fullClassName) {
        if (fieldCache.containsKey(fullClassName)) {
            return fieldCache.get(fullClassName);
        }
        // Also stops a cyclic extends chain | 순환 상속도 여기서 멈춤
        fieldCache.put(fullClassName, null);

        TypeDeclaration<?> type;
        try {
            type = findTypeDeclaration(fullClassName);
        } catch (Exception e) {
            logger.debug("DTO 분석 실패: {}", fullClassName);
            return null;
        }
        if (type == null) {
            return null;
        }

        CompilationUnit cu = type.findCompilationUnit().orElse(null);
        Map<String, FieldRef> names = new LinkedHashMap<>();
        // Inherited fields first, so the class's own declarations win | 상속 필드를 먼저 넣어 자신의 선언이 우선하게 함
        // 인터페이스의 default getter 도 실행 시 S2Util.getValue 가 읽으므로 함께 모은다
        if (type instanceof NodeWithImplements<?> implementing) {
            implementing.getImplementedTypes().forEach(implemented -> addInherited(fullClassName, cu, implemented, true, names));
        }
        if (type instanceof ClassOrInterfaceDeclaration clazz) {
            for (ClassOrInterfaceType extendedType : clazz.getExtendedTypes()) {
                addInherited(fullClassName, cu, extendedType, clazz.isInterface(), names);
            }
            if (clazz.isInterface() || clazz.isAbstract()) {
                abstractClasses.add(fullClassName);
            }
        }
        // 이 클래스에 선언한 것은 따로 모아 상속분 위에 덮어쓴다: 재정의한 getter 는 상위 타입보다 좁은 타입을 돌려줄 수 있다
        Map<String, FieldRef> own = new LinkedHashMap<>();
        type.getFields().forEach(field -> field.getVariables()
                .forEach(v -> own.put(v.getNameAsString(), new FieldRef(v.getType()))));
        // Record components are not FieldDeclarations but are accessible fields of the DTO. | 레코드 컴포넌트는 FieldDeclaration 이 아니지만 DTO 의 필드로 접근 가능
        if (type instanceof RecordDeclaration recordDecl) {
            recordDecl.getParameters().forEach(param -> own.put(param.getNameAsString(), new FieldRef(param.getType())));
        }

        // enum 은 name()·ordinal() 을 모든 상수가 물려받는다
        if (type instanceof EnumDeclaration) {
            own.putIfAbsent("name", new FieldRef(null));
            own.putIfAbsent("ordinal", new FieldRef(null));
        }

        // getter 만 있는 속성(계산 속성)도 실행 시 S2Util.getValue 가 읽으므로 필드로 인정한다(필드 선언이 우선).
        // 실행 시 조회 규칙과 같게: get/is + 첫 글자 대문자 이름, 그리고 이름이 같은 인자 없는 메서드(name())
        type.getMethods().forEach(method -> {
            if (method.isStatic() || !method.getParameters().isEmpty() || method.getType().isVoidType()) {
                return;
            }
            FieldRef ref = new FieldRef(method.getType());
            for (String property : getterProperties(method.getNameAsString())) {
                FieldRef known = own.putIfAbsent(property, ref);
                if (known != null && known.type() != null && !known.type().asString().equals(method.getType().asString())) {
                    // 실행할 때는 getter 가 먼저라 필드의 타입(Optional<Address> 등)을 따라가면 있는 필드를 없다고 한다
                    own.put(property, new FieldRef(null));
                }
            }
        });
        // Lombok 은 boolean isActive 필드에 isActive()·setActive() 를 만들어 속성 이름이 active 가 된다(소스에는 메서드가 없음)
        type.getFields().forEach(field -> field.getVariables().forEach(v -> {
            String name = v.getNameAsString();
            if (PrimitiveType.booleanType().equals(v.getType()) && name.startsWith("is") && name.length() > 2
                    && Character.isUpperCase(name.charAt(2))) {
                own.putIfAbsent(Character.toLowerCase(name.charAt(2)) + name.substring(3), new FieldRef(v.getType()));
            }
        }));
        // Lombok 이 만드는 이름을 다 알 수 없다: @Accessors(prefix) 는 앞글자를 뗀 이름, @Delegate 는 다른 클래스의 메서드
        if (type.getAnnotationByName("Accessors").filter(a -> a.toString().contains("prefix")).isPresent() || type.getFields().stream()
                .anyMatch(f -> f.getAnnotationByName("Accessors").isPresent() || f.getAnnotationByName("Delegate").isPresent())) {
            incompleteClasses.add(fullClassName);
        }
        names.putAll(own);
        fieldCache.put(fullClassName, names);
        if (loggedDTOs.add(fullClassName)) {
            logger.lifecycle(CheckS2ValidatorsTask.ANSI_GREEN + "✅ DTO 분석 완료:" + CheckS2ValidatorsTask.ANSI_RESET + " {} (필드: {}개)", fullClassName,
                    names.size());
        }
        return names;
    }

    /** 소스에서 찾지 못한 상위 타입이 있어 필드 목록이 완전하지 않은 클래스 */
    private final Set<String> incompleteClasses = new HashSet<>();

    /** 추상 클래스와 인터페이스 */
    private final Set<String> abstractClasses = new HashSet<>();

    /** 상위 타입의 필드를 더하고, 상위 타입의 필드를 다 알 수 없으면 이 클래스도 완전하지 않은 것으로 표시한다. */
    private void addInherited(String className, CompilationUnit cu, ClassOrInterfaceType superType, boolean isInterface,
            Map<String, FieldRef> names) {
        String superName = resolveFullClassName(superType, superType.getNameWithScope());
        Map<String, FieldRef> superFields = getFields(superName);
        if (superFields != null) {
            names.putAll(superFields);
            if (incompleteClasses.contains(superName)) {
                incompleteClasses.add(className);
            }
        } else if (!isJdkTypeWithoutFields(cu, superType.getNameWithScope(), isInterface)) {
            incompleteClasses.add(className);
        }
    }

    /**
     * {@code Object} 와 JDK 인터페이스({@code Serializable}, {@code Comparable} 등)는 소스가 없어도 더할 필드가 없다. {@code Map} 은 키를 필드로 읽는다.
     */
    private static boolean isJdkTypeWithoutFields(CompilationUnit cu, String name, boolean isInterface) {
        Class<?> type = jdkType(cu, name);
        return type == Object.class || isInterface && type != null && type.isInterface() && !Map.class.isAssignableFrom(type);
    }

    /** 그 파일에서 이름이 가리키는 JDK 타입. JDK 타입이 아니면 null */
    private static Class<?> jdkType(CompilationUnit cu, String name) {
        List<String> candidates = new ArrayList<>();
        List<ImportDeclaration> imports = cu == null ? List.of()
                : cu.getImports().stream().filter(importDecl -> !importDecl.isStatic()).toList();
        imports.stream().filter(importDecl -> !importDecl.isAsterisk() && importDecl.getNameAsString().endsWith("." + name))
                .forEach(importDecl -> candidates.add(importDecl.getNameAsString()));
        if (candidates.isEmpty()) { // import com.example.Comparable 이면 java.lang.Comparable 이 아니다
            candidates.addAll(List.of(name, "java.lang." + name));
            imports.stream().filter(ImportDeclaration::isAsterisk)
                    .forEach(importDecl -> candidates.add(importDecl.getNameAsString() + "." + name));
        }
        for (String candidate : candidates) {
            try {
                return Class.forName(candidate, false, ClassLoader.getPlatformClassLoader());
            } catch (ClassNotFoundException | LinkageError e) {
                // JDK 에 없는 이름이면 다음 후보를 본다
            }
        }
        return null;
    }

    /** 그 이름의 필드(물려받은 것 포함)가 있는 타입인지 */
    private static boolean hasField(Class<?> type, String name) {
        for (Class<?> c = type; c != null; c = c.getSuperclass()) {
            if (Arrays.stream(c.getDeclaredFields()).anyMatch(field -> name.equals(field.getName()))) {
                return true;
            }
        }
        return Arrays.stream(type.getFields()).anyMatch(field -> name.equals(field.getName()));
    }

    /**
     * 소스에서 보이는 것보다 필드가 더 있을 수 있는 클래스인지: 상위 타입의 소스를 찾지 못했거나, 실제 값이 하위 타입인 추상
     * 클래스·인터페이스. 이런 클래스에 없는 필드는 실행 시에는 있을 수 있어 빌드를 막지 않는다. {@link #getFields} 를 부른 뒤에 쓴다.
     */
    boolean mayHaveMoreFields(String className) {
        return incompleteClasses.contains(className) || abstractClasses.contains(className);
    }

    /**
     * 인자 없는 인스턴스 메서드 이름으로 읽을 수 있는 속성 이름들. 실행 시 {@code field("xCoord")} 는 {@code getXCoord()} 로,
     * {@code field("URL")} 은 {@code getURL()} 로 찾으므로 첫 글자만 소문자로 바꾼 이름과 그대로인 이름을 모두 인정하고,
     * 메서드 이름 자체(레코드식 접근자 {@code name()})도 인정한다
     */
    private static List<String> getterProperties(String name) {
        List<String> properties = new ArrayList<>();
        properties.add(name);
        String rest = name.startsWith("get") && name.length() > 3 ? name.substring(3)
                : name.startsWith("is") && name.length() > 2 ? name.substring(2) : null;
        if (rest != null && Character.isUpperCase(rest.charAt(0))) {
            properties.add(Character.toLowerCase(rest.charAt(0)) + rest.substring(1));
            properties.add(rest);
        }
        return properties;
    }

    /**
     * Finds the declaration of a canonical type name in the scanned sources. A nested type lives in the file of its
     * outermost type, so {@code a.b.Outer.Form} is looked for in {@code a/b/Outer/Form.java}, then {@code a/b/Outer.java}.
     *
     * <p>
     * <b>[한국어 설명]</b>
     * </p>
     * 정식 타입 이름의 선언을 스캔 소스에서 찾습니다. 중첩 타입은 가장 바깥 타입의 파일에 있으므로 {@code a.b.Outer.Form}은
     * {@code a/b/Outer/Form.java}, 그다음 {@code a/b/Outer.java}에서 찾습니다.
     */
    private TypeDeclaration<?> findTypeDeclaration(String canonicalName) throws IOException {
        String[] parts = canonicalName.split("\\.");
        for (int fileEnd = parts.length; fileEnd >= 1; fileEnd--) {
            String relativePath = String.join(File.separator, Arrays.copyOfRange(parts, 0, fileEnd)) + ".java";
            for (File sourceRoot : sourceRoots) {
                File file = new File(sourceRoot, relativePath);
                if (!file.isFile()) {
                    continue;
                }
                for (TypeDeclaration<?> type : parse(file.toPath()).findAll(TypeDeclaration.class)) {
                    if (canonicalName.equals(type.getFullyQualifiedName().orElse(null))) {
                        return type;
                    }
                }
            }
        }
        return null;
    }

    /**
     * Resolves a type name as written in a file ({@code Form}, {@code Outer.Form}, {@code com.example.Outer.Form}) to
     * its canonical name in Java's order: the enclosing types and their member types (inherited ones included) from the
     * inside out, the file's top-level types, imports, the package, and wildcard imports ({@code import com.example.dto.*}).
     *
     * <p>
     * <b>[한국어 설명]</b>
     * </p>
     * 파일에 적힌 타입 이름을 Java 와 같은 순서로 정식 이름으로 바꿉니다. 감싸는 타입과 그 멤버 타입(상속한 것 포함)을 안쪽부터, 그다음 파일의
     * 최상위 타입, import, 패키지, 별표 import({@code import com.example.dto.*}) 순으로 찾습니다.
     */
    private String resolveFullClassName(Node from, String name) {
        CompilationUnit cu = getCU(from);
        if (name == null || cu == null) {
            return name;
        }
        int dot = name.indexOf('.');
        String first = dot < 0 ? name : name.substring(0, dot);
        String rest = dot < 0 ? "" : name.substring(dot);

        // extends·implements 에 적은 이름은 그 타입의 바깥에서 찾는다(자기 멤버 타입은 아직 보이지 않음)
        Node start = from.getParentNode().orElse(null) instanceof TypeDeclaration<?> declaring && from instanceof ClassOrInterfaceType
                ? declaring.getParentNode().orElse(null) : from;
        for (Node node = start; node != null; node = node.getParentNode().orElse(null)) {
            if (node instanceof BlockStmt block && block.getStatements().stream().anyMatch(st -> declaresLocalType(st, first))) {
                return null; // 메서드 안에 선언한 타입은 전체 이름이 없어 검사하지 않는다
            }
            if (node instanceof NodeWithTypeParameters<?> generic
                    && generic.getTypeParameters().stream().anyMatch(param -> first.equals(param.getNameAsString()))) {
                return null; // 타입 변수(<T>)는 같은 이름의 클래스보다 먼저이고, 실제 타입을 알 수 없다
            }
            if (node instanceof TypeDeclaration<?> type) {
                TypeDeclaration<?> found = first.equals(type.getNameAsString()) ? type : findMemberType(type, first, new HashSet<>());
                if (found != null) {
                    return found.getFullyQualifiedName().map(fullName -> fullName + rest).orElse(null);
                }
            }
        }
        for (TypeDeclaration<?> type : cu.getTypes()) {
            if (first.equals(type.getNameAsString()) && type.getFullyQualifiedName().isPresent()) {
                return type.getFullyQualifiedName().get() + rest;
            }
        }
        for (var importDecl : cu.getImports()) {
            String importedName = importDecl.getNameAsString();
            if (!importDecl.isAsterisk() && importedName.endsWith("." + first)) {
                return importedName + rest;
            }
        }
        // Already qualified: a package name starts in lower case | 이미 전체 이름: 패키지 이름은 소문자로 시작
        if (dot > 0 && Character.isLowerCase(first.charAt(0))) {
            return name;
        }
        String samePackage = cu.getPackageDeclaration().map(pkg -> pkg.getNameAsString() + "." + name).orElse(name);
        if (isInSources(samePackage)) {
            return samePackage;
        }
        for (var importDecl : cu.getImports()) {
            if (importDecl.isAsterisk() && !importDecl.isStatic() && isInSources(importDecl.getNameAsString() + "." + name)) {
                return importDecl.getNameAsString() + "." + name;
            }
        }
        return samePackage;
    }

    /** 타입이 선언했거나 상위 타입에서 물려받은 멤버 타입 */
    private TypeDeclaration<?> findMemberType(TypeDeclaration<?> type, String name, Set<TypeDeclaration<?>> visited) {
        if (!visited.add(type)) {
            return null;
        }
        for (BodyDeclaration<?> member : type.getMembers()) {
            if (member instanceof TypeDeclaration<?> memberType && name.equals(memberType.getNameAsString())) {
                return memberType;
            }
        }
        for (ClassOrInterfaceType superType : superTypesOf(type)) {
            String superName = resolveFullClassName(superType, superType.getNameWithScope());
            TypeDeclaration<?> superDeclaration = superName == null ? null : declarationOf(superName);
            TypeDeclaration<?> found = superDeclaration == null ? null : findMemberType(superDeclaration, name, visited);
            if (found != null) {
                return found;
            }
        }
        return null;
    }

    private static boolean declaresLocalType(Statement statement, String name) {
        return statement instanceof LocalClassDeclarationStmt local && name.equals(local.getClassDeclaration().getNameAsString())
                || statement instanceof LocalRecordDeclarationStmt record && name.equals(record.getRecordDeclaration().getNameAsString());
    }

    /** 식이 이 이름의 타입을 가리키는지({@code S2Validator}, {@code io…S2Validator}). 이름이 같은 글자로 끝나는 다른 클래스는 아니다 */
    static boolean isTypeName(Expression expression, String typeName) {
        return expression instanceof NameExpr nameExpr && typeName.equals(nameExpr.getNameAsString())
                || expression instanceof FieldAccessExpr access && typeName.equals(access.getNameAsString());
    }

    private static final String LIBRARY_PACKAGE = "io.github.devers2.s2util.";

    /** 검사하는 라이브러리 클래스와, 그 클래스에서 체인을 시작하는 static 메서드 */
    enum Library {
        VALIDATOR("validation", "S2Validator", "of", "builder", "check"),
        BIND_VALIDATOR("validation.spring", "S2BindValidator", "bind");

        private final String simpleName;
        private final String fullName;
        private final Set<String> starters;

        Library(String subPackage, String simpleName, String... starters) {
            this.simpleName = simpleName;
            this.fullName = LIBRARY_PACKAGE + subPackage + "." + simpleName;
            this.starters = Set.of(starters);
        }
    }

    /**
     * 체인을 시작하는 라이브러리 호출인지: {@code S2Validator.of(…)}, 전체 이름을 적은 것, static import 한 {@code of(…)}.
     * 프로젝트에 있는 같은 이름의 클래스({@code common.S2Validator})나 직접 만든 {@code of(…)} 는 아니다.
     */
    boolean startsChain(MethodCallExpr call, Library library) {
        return library.starters.contains(call.getNameAsString())
                && call.getScope().map(scope -> isLibraryType(scope, library)).orElseGet(() -> isStaticImport(call, library));
    }

    /** {@code S2Validator} 의 체인인지: 변수나 다른 메서드의 결과가 아니라 {@code S2Validator.of(…)} 등에서 바로 이어진 호출 */
    boolean startsAtValidator(MethodCallExpr call) {
        return startsChain(firstCall(call), Library.VALIDATOR);
    }

    /** 체인의 맨 앞 호출: {@code S2Validator.of(a).field("b").validate()} 의 {@code S2Validator.of(a)} */
    static MethodCallExpr firstCall(MethodCallExpr call) {
        MethodCallExpr first = call;
        while (first.getScope().orElse(null) instanceof MethodCallExpr scope) {
            first = scope;
        }
        return first;
    }

    /**
     * 규칙 체인의 호출일 수 있는지. {@code rule(S2RuleType.REQUIRED, "문구")} 처럼 이름과 첫 인자가 같아도 프로젝트가 만든 메서드면 아니다:
     * 앞에 아무것도 없이 부른 것({@code this.} 포함), 클래스 이름이나 스캔 소스에 있는 타입의 변수에서 바로 부른 것.
     */
    boolean mayBeRuleChain(MethodCallExpr call) {
        Expression scope = call.getScope().orElse(null);
        if (scope == null || scope instanceof ThisExpr || scope instanceof SuperExpr) {
            return false;
        }
        Node variable = scope instanceof NameExpr name ? findVariable(name, name.getNameAsString()) : null;
        if (variable != null) {
            String type = toCheckableClassName(typeOfVariable(variable, 0));
            return type == null || !isInSources(type);
        }
        String name = scope instanceof NameExpr simple ? simple.getNameAsString()
                : scope instanceof FieldAccessExpr qualified ? qualified.getNameAsString() : "";
        return name.isEmpty() || !Character.isUpperCase(name.charAt(0)); // 소문자면 물려받은 필드일 수 있다
    }

    private boolean isLibraryType(Expression expression, Library library) {
        if (!isTypeName(expression, library.simpleName)) {
            return false;
        }
        String resolved = resolveFullClassName(expression, expression.toString());
        if (library.fullName.equals(resolved)) {
            return true;
        }
        // import 도 선언도 못 찾은 이름은 라이브러리 패키지의 별표 import 로 본다
        return resolved != null && expression instanceof NameExpr && !isInSources(resolved)
                && getCU(expression).getImports().stream().noneMatch(i -> !i.isAsterisk() && resolved.equals(i.getNameAsString()));
    }

    /** 이름만 적은 호출이 라이브러리에서 static import 한 것인지. 감싸는 타입에 같은 이름의 메서드가 있으면 Java 는 그쪽을 부른다 */
    private boolean isStaticImport(MethodCallExpr call, Library library) {
        CompilationUnit cu = getCU(call);
        List<ImportDeclaration> imports = cu == null ? List.of() : cu.getImports().stream().filter(ImportDeclaration::isStatic).toList();
        String method = "." + call.getNameAsString();
        List<String> single = imports.stream().filter(i -> !i.isAsterisk()).map(ImportDeclaration::getNameAsString)
                .filter(name -> name.endsWith(method)).toList();
        boolean imported = single.isEmpty()
                ? imports.stream().anyMatch(i -> i.isAsterisk() && library.fullName.equals(i.getNameAsString()))
                        && imports.stream().filter(ImportDeclaration::isAsterisk).map(ImportDeclaration::getNameAsString)
                                .noneMatch(type -> !type.startsWith(LIBRARY_PACKAGE) && mayHaveMethod(declarationOf(type), method.substring(1)))
                : single.equals(List.of(library.fullName + method));
        if (!imported) {
            return false;
        }
        for (Node node = call.getParentNode().orElse(null); node != null; node = node.getParentNode().orElse(null)) {
            if (node instanceof TypeDeclaration<?> || node instanceof ObjectCreationExpr creation && creation.getAnonymousClassBody().isPresent()) {
                if (declaresMethod(node, method.substring(1), new HashSet<>())) {
                    return false;
                }
            }
        }
        return true;
    }

    private boolean mayHaveMethod(TypeDeclaration<?> type, String name) {
        return type == null || declaresMethod(type, name, new HashSet<>());
    }

    /** 타입이 선언했거나 소스가 있는 상위 타입에서 물려받은, 그 이름의 메서드가 있는지 */
    private boolean declaresMethod(Node type, String name, Set<Node> visited) {
        if (!visited.add(type)) {
            return false;
        }
        List<BodyDeclaration<?>> members = type instanceof TypeDeclaration<?> declaration ? declaration.getMembers()
                : ((ObjectCreationExpr) type).getAnonymousClassBody().orElseGet(NodeList::new);
        if (members.stream().anyMatch(member -> member instanceof MethodDeclaration method && name.equals(method.getNameAsString()))) {
            return true;
        }
        for (ClassOrInterfaceType superType : superTypesOf(type)) {
            String superName = resolveFullClassName(superType, superType.getNameWithScope());
            TypeDeclaration<?> declaration = superName == null ? null : declarationOf(superName);
            if (declaration != null && declaresMethod(declaration, name, visited)) {
                return true;
            }
        }
        return false;
    }

    private final Map<String, Boolean> inSources = new HashMap<>();

    /** 스캔 소스에 선언된 타입인지 */
    private boolean isInSources(String canonicalName) {
        Boolean known = inSources.get(canonicalName);
        if (known == null) {
            known = declarationOf(canonicalName) != null;
            inSources.put(canonicalName, known);
        }
        return known;
    }

    /** 스캔 소스에 있는 타입의 선언. 없거나 그 파일을 해석하지 못하면 null */
    private TypeDeclaration<?> declarationOf(String canonicalName) {
        try {
            return findTypeDeclaration(canonicalName);
        } catch (IOException | RuntimeException e) {
            logger.debug("타입 선언 조회 실패: {}", canonicalName, e);
            return null;
        }
    }

    /** 다른 DTO 의 필드 타입으로 쓰여 하위 검증기(NESTED/EACH) 대상이 될 수 있는 클래스인지. 필드 타입은 상위 타입이고 값이 이 클래스일 수도 있다 */
    boolean isNestableClass(String className) {
        scanAllSources();
        Set<String> seen = new HashSet<>();
        List<String> queue = new ArrayList<>(List.of(className));
        while (!queue.isEmpty()) {
            String name = queue.remove(queue.size() - 1);
            if (!seen.add(name)) {
                continue;
            }
            if (nestableClasses.contains(name)) {
                return true;
            }
            subclasses.forEach((superName, names) -> {
                if (names.contains(name)) {
                    queue.add(superName);
                }
            });
        }
        String simpleName = className.substring(className.lastIndexOf('.') + 1);
        return unreadSources.stream()
                .anyMatch(source -> java.util.regex.Pattern.compile("\\b" + java.util.regex.Pattern.quote(simpleName) + "\\b").matcher(source).find());
    }

    /**
     * 스캔 소스의 하위 클래스 중 이 필드를 가졌거나 필드를 다 알 수 없는 것이 있는지. 선언 타입이 상위 클래스여도 실제 값은 하위 클래스일 수
     * 있어 실행 시에는 읽힌다.
     */
    boolean subclassMayHaveField(String className, String fieldName) {
        scanAllSources();
        Set<String> seen = new HashSet<>();
        List<String> queue = new ArrayList<>(subclasses.getOrDefault(className, Set.of()));
        while (!queue.isEmpty()) {
            String subclass = queue.remove(queue.size() - 1);
            if (!seen.add(subclass)) {
                continue;
            }
            Set<String> names = getAllFieldNames(subclass);
            if (names == null || names.contains(fieldName) || incompleteClasses.contains(subclass)) {
                return true;
            }
            queue.addAll(subclasses.getOrDefault(subclass, Set.of()));
        }
        return false;
    }

    /** 필드 타입으로 쓰인 클래스와 상속 관계를 모은다. 모든 소스를 해석하므로 못 찾은 필드가 있을 때만 부른다 */
    private void scanAllSources() {
        if (nestableClasses == null) {
            nestableClasses = new HashSet<>();
            for (File root : sourceRoots) {
                if (!root.isDirectory()) {
                    continue;
                }
                try (Stream<Path> paths = Files.walk(root.toPath())) {
                    for (Path file : paths.filter(p -> p.toString().endsWith(".java")).collect(Collectors.toList())) {
                        collectFieldTypes(file);
                    }
                } catch (IOException e) {
                    logger.debug("필드 타입 수집 실패: {}", root, e);
                }
            }
            // BulkRequest<T> 가 T 를 필드로 담으면 BulkRequest<Item> 의 Item 도 필드 타입이다
            typeArguments.forEach((generic, arguments) -> {
                if (holdsTypeVariable(generic, new HashSet<>())) {
                    nestableClasses.addAll(arguments);
                }
            });
        }
    }

    /** 제네릭 타입이 자기 타입 변수의 값을 필드로(목록·맵·다른 제네릭 타입 안, 물려받은 필드 포함) 담는지 */
    private boolean holdsTypeVariable(String generic, Set<String> visited) {
        TypeDeclaration<?> type = genericTypes.get(generic);
        if (type == null || !visited.add(generic)) {
            return false;
        }
        Set<String> variables = ((NodeWithTypeParameters<?>) type).getTypeParameters().stream().map(p -> p.getNameAsString())
                .collect(Collectors.toSet());
        if (valueTypes(type).stream().anyMatch(value -> holdsVariable(value, variables, visited))) {
            return true;
        }
        // 소스가 없는 상위 타입은 어떤 필드가 있는지 모른다
        return type instanceof ClassOrInterfaceDeclaration clazz && clazz.getExtendedTypes().stream()
                .anyMatch(superType -> holdsVariable(superType, variables, visited)
                        || mentions(superType, variables) && !isInSources(resolveFullClassName(superType, superType.getNameWithScope())));
    }

    private boolean holdsVariable(Type type, Set<String> variables, Set<String> visited) {
        for (Type current = type; current != null; current = containedType(current)) {
            if (!(current instanceof ClassOrInterfaceType named)) {
                continue;
            }
            if (variables.contains(named.getNameWithScope())) {
                return true;
            }
            if (mentions(named, variables) && containedType(named) == null) {
                String name = resolveFullClassName(named, named.getNameWithScope());
                return name != null && holdsTypeVariable(name, visited);
            }
        }
        return false;
    }

    /** 타입 인자에 이 타입 변수가 나오는지 */
    private static boolean mentions(ClassOrInterfaceType type, Set<String> variables) {
        return type.getTypeArguments().stream().flatMap(NodeList::stream)
                .flatMap(argument -> argument.findAll(ClassOrInterfaceType.class).stream())
                .anyMatch(name -> variables.contains(name.getNameWithScope()));
    }

    /** DTO 의 값으로 읽히는 타입들: 필드, 레코드 구성 요소, getter 의 반환값 */
    private static List<Type> valueTypes(TypeDeclaration<?> type) {
        List<Type> types = new ArrayList<>();
        type.getFields().forEach(f -> f.getVariables().forEach(v -> types.add(v.getType())));
        if (type instanceof RecordDeclaration record) {
            record.getParameters().forEach(p -> types.add(p.getType()));
        }
        type.getMethods().stream().filter(m -> !m.isStatic() && m.getParameters().isEmpty() && m.getNameAsString().startsWith("get"))
                .forEach(m -> types.add(m.getType()));
        return types;
    }

    /** 목록·배열·맵·{@code Optional} 이 담는 타입, 그 밖에는 null */
    private static Type containedType(Type type) {
        return type instanceof ClassOrInterfaceType optional && "Optional".equals(optional.getNameAsString())
                ? optional.getTypeArguments().filter(arguments -> arguments.size() == 1).map(arguments -> arguments.get(0)).orElse(null)
                : elementType(type);
    }

    private void collectFieldTypes(Path file) {
        try {
            // 모든 소스를 훑으므로 보관하지 않는다(메모리)
            CompilationUnit cu = parsed.containsKey(file) ? parsed.get(file) : parseUncached(file);
            for (TypeDeclaration<?> type : cu.findAll(TypeDeclaration.class)) {
                collectSuperTypes(type);
                // List<Item>·Item[]·Map<String, Item> 은 요소 타입까지 내려간다
                valueTypes(type).forEach(value -> addContained(value, nestableClasses));
                if (type instanceof NodeWithTypeParameters<?> generic && !generic.getTypeParameters().isEmpty()) {
                    type.getFullyQualifiedName().ifPresent(name -> genericTypes.put(name, type));
                    // T extends Item 이면 실제 값은 Item 이다
                    generic.getTypeParameters().forEach(variable -> variable.getTypeBound().forEach(bound -> addContained(bound,
                            typeArguments.computeIfAbsent(type.getFullyQualifiedName().orElse(""), key -> new HashSet<>()))));
                }
                // 소스가 없는 제네릭 클래스를 상속하면 그 클래스가 타입 인자를 필드로 담을 수 있다
                if (type instanceof ClassOrInterfaceDeclaration clazz && !clazz.isInterface()) {
                    clazz.getExtendedTypes().stream().filter(superType -> superType.getTypeArguments().isPresent())
                            .filter(superType -> !isInSources(resolveFullClassName(superType, superType.getNameWithScope())))
                            .forEach(superType -> superType.getTypeArguments().get().forEach(argument -> addContained(argument, nestableClasses)));
                }
            }
            for (ClassOrInterfaceType use : cu.findAll(ClassOrInterfaceType.class)) {
                if (use.getTypeArguments().isPresent() && containedType(use) == null) {
                    String generic = toCheckableClassName(use);
                    if (generic != null) {
                        use.getTypeArguments().get().forEach(argument -> addContained(argument,
                                typeArguments.computeIfAbsent(generic, key -> new HashSet<>())));
                    }
                }
            }
        } catch (Exception e) {
            logger.debug("필드 타입 수집 실패: {}", file, e);
            try {
                unreadSources.add(new String(Files.readAllBytes(file), java.nio.charset.StandardCharsets.UTF_8));
            } catch (IOException unreadable) {
                logger.debug("파일 읽기 실패: {}", file, unreadable);
            }
        }
    }

    private void addContained(Type type, Set<String> names) {
        for (Type current = type; current != null; current = containedType(current)) {
            String name = toCheckableClassName(current);
            if (name != null) {
                names.add(name);
            }
        }
    }

    private void collectSuperTypes(TypeDeclaration<?> type) {
        String name = type.getFullyQualifiedName().orElse(null);
        for (ClassOrInterfaceType superType : superTypesOf(type)) {
            String superName = resolveFullClassName(superType, superType.getNameWithScope());
            if (name != null && superName != null) {
                subclasses.computeIfAbsent(superName, key -> new HashSet<>()).add(name);
            }
        }
    }

    /** Collection types whose element is their only type argument | 유일한 타입 인자가 요소인 컬렉션 타입 */
    private static final Set<String> COLLECTION_TYPES = Set.of("Iterable", "Collection", "List", "ArrayList", "LinkedList",
            "Set", "HashSet", "LinkedHashSet", "SortedSet", "NavigableSet", "TreeSet", "Queue", "Deque", "ArrayDeque");

    /** Map types, indexed by key, whose element is the value type | 키로 꺼내며 값 타입이 요소인 맵 타입 */
    private static final Set<String> MAP_TYPES = Set.of("Map", "HashMap", "LinkedHashMap", "SortedMap", "NavigableMap",
            "TreeMap", "ConcurrentMap", "ConcurrentHashMap");

    /** 번호로만 요소를 꺼내는 타입(배열·컬렉션)인지 */
    static boolean isSequence(Type type) {
        return type instanceof ArrayType
                || type instanceof ClassOrInterfaceType classType && COLLECTION_TYPES.contains(classType.getNameAsString());
    }

    /** The element type of an array, collection or map type, or null | 배열·컬렉션·맵 타입의 요소 타입 (모르면 null) */
    static Type elementType(Type type) {
        if (type instanceof ArrayType array) {
            return array.getComponentType();
        }
        if (!(type instanceof ClassOrInterfaceType classType) || classType.getTypeArguments().isEmpty()) {
            return null;
        }
        NodeList<Type> args = classType.getTypeArguments().get();
        Type element = COLLECTION_TYPES.contains(classType.getNameAsString()) && args.size() == 1 ? args.get(0)
                : MAP_TYPES.contains(classType.getNameAsString()) && args.size() == 2 ? args.get(1) : null;
        // List<? extends Item> holds Items | List<? extends Item> 의 요소는 Item
        if (element instanceof WildcardType wildcard) {
            return wildcard.getExtendedType().map(Type.class::cast).orElse(null);
        }
        return element;
    }
}
