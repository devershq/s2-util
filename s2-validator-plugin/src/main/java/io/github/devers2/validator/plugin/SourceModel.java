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

import java.io.File;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.HashSet;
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
import com.github.javaparser.ast.Node;
import com.github.javaparser.ast.NodeList;
import com.github.javaparser.ast.body.ClassOrInterfaceDeclaration;
import com.github.javaparser.ast.body.ConstructorDeclaration;
import com.github.javaparser.ast.body.FieldDeclaration;
import com.github.javaparser.ast.body.MethodDeclaration;
import com.github.javaparser.ast.body.Parameter;
import com.github.javaparser.ast.body.RecordDeclaration;
import com.github.javaparser.ast.body.TypeDeclaration;
import com.github.javaparser.ast.body.VariableDeclarator;
import com.github.javaparser.ast.expr.CastExpr;
import com.github.javaparser.ast.expr.EnclosedExpr;
import com.github.javaparser.ast.expr.Expression;
import com.github.javaparser.ast.expr.FieldAccessExpr;
import com.github.javaparser.ast.expr.LambdaExpr;
import com.github.javaparser.ast.expr.MethodCallExpr;
import com.github.javaparser.ast.expr.NameExpr;
import com.github.javaparser.ast.expr.ObjectCreationExpr;
import com.github.javaparser.ast.expr.ThisExpr;
import com.github.javaparser.ast.type.ArrayType;
import com.github.javaparser.ast.type.ClassOrInterfaceType;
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

    /** A field's declared type and the file it is declared in (to resolve the type name) | 필드의 선언 타입과 선언 파일 */
    record FieldRef(Type type, CompilationUnit cu) {
    }

    /** List of DTOs for which analysis results have already been logged to prevent log overflow | 로그 오버플로우 방지를 위해 이미 분석 결과를 출력한 DTO 목록 */
    private final Set<String> loggedDTOs = new HashSet<>();

    /** 스캔 소스에서 다른 타입의 필드(또는 그 컬렉션·배열 요소) 타입으로 쓰인 클래스들, 처음 필요할 때 만든다 */
    private Set<String> nestableClasses;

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
                if (current.getScope().isPresent() && current.getScope().get().toString().endsWith("S2Validator")) {
                    CompilationUnit cu = getCU(fieldCall);
                    Optional<NodeList<Type>> typeArgs = current.getTypeArguments();
                    if (typeArgs.isPresent() && !typeArgs.get().isEmpty()) {
                        return toCheckableClassName(cu, typeArgs.get().get(0));
                    }
                    // No type argument: of(dto) infers T from its argument. | 타입 인자 없음: of(dto)는 인자에서 T 를 추론
                    if ("of".equals(name) && !current.getArguments().isEmpty()) {
                        return toCheckableClassName(cu, inferExpressionType(current.getArguments().get(0), 0));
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
     * @param cu   The file that uses the type | 타입을 사용하는 파일
     * @param type The type, or null | 타입 (없으면 null)
     * @return The fully qualified class name, or null | 전체 클래스명, 검사 불가 시 null
     */
    String toCheckableClassName(CompilationUnit cu, Type type) {
        if (!(type instanceof ClassOrInterfaceType classType)) {
            return null;
        }
        String simpleName = classType.getNameWithScope();
        boolean imported = cu != null && cu.getImports().stream()
                .anyMatch(importDecl -> importDecl.getNameAsString().endsWith("." + simpleName));
        if (!imported && JAVA_LANG_TYPES.contains(simpleName)) {
            return null;
        }
        String fullName = resolveFullClassName(cu, simpleName);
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
            return findDeclaredType(fieldAccess.getNameAsString(), expr, depth);
        }
        return null;
    }

    /**
     * Finds the declared type of a variable visible at {@code from}: parameters and local variables of the enclosing
     * lambdas, methods and constructors (nearest first), then fields of the enclosing types.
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
        for (Node node = from.getParentNode().orElse(null); node != null; node = node.getParentNode().orElse(null)) {
            if (node instanceof LambdaExpr || node instanceof MethodDeclaration
                    || node instanceof ConstructorDeclaration) {
                NodeList<Parameter> params = node instanceof LambdaExpr lambda ? lambda.getParameters()
                        : node instanceof MethodDeclaration method ? method.getParameters()
                                : ((ConstructorDeclaration) node).getParameters();
                for (Parameter param : params) {
                    if (name.equals(param.getNameAsString())) {
                        return param.getType() instanceof UnknownType ? null : param.getType();
                    }
                }
                for (VariableDeclarator declarator : node.findAll(VariableDeclarator.class)) {
                    if (name.equals(declarator.getNameAsString())) {
                        return declaredOrInitializerType(declarator, depth);
                    }
                }
            } else if (node instanceof TypeDeclaration<?> typeDecl) {
                for (FieldDeclaration field : typeDecl.getFields()) {
                    for (VariableDeclarator declarator : field.getVariables()) {
                        if (name.equals(declarator.getNameAsString())) {
                            return declaredOrInitializerType(declarator, depth);
                        }
                    }
                }
                if (typeDecl instanceof RecordDeclaration recordDecl) {
                    for (Parameter component : recordDecl.getParameters()) {
                        if (name.equals(component.getNameAsString())) {
                            return component.getType();
                        }
                    }
                }
            }
        }
        return null;
    }

    /** Returns the declared type, or for {@code var} the type of its initializer. | 선언 타입, {@code var}면 초기화식의 타입 */
    private Type declaredOrInitializerType(VariableDeclarator declarator, int depth) {
        if (declarator.getType() instanceof VarType) {
            return declarator.getInitializer().map(init -> inferExpressionType(init, depth + 1)).orElse(null);
        }
        return declarator.getType();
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
        // 그 이름이 보이는 가장 가까운 범위(람다·메서드·생성자, 그다음 타입의 필드)의 선언만 본다 — 다른 메서드의 같은 이름 변수 제외
        for (Node node = from.getParentNode().orElse(null); node != null; node = node.getParentNode().orElse(null)) {
            List<VariableDeclarator> candidates;
            if (node instanceof LambdaExpr || node instanceof MethodDeclaration || node instanceof ConstructorDeclaration) {
                candidates = node.findAll(VariableDeclarator.class);
            } else if (node instanceof TypeDeclaration<?> typeDecl) {
                candidates = typeDecl.getFields().stream().flatMap(f -> f.getVariables().stream()).collect(Collectors.toList());
            } else {
                continue;
            }
            for (VariableDeclarator declarator : candidates) {
                if (variableName.equals(declarator.getNameAsString())) {
                    return declarator.getInitializer().filter(MethodCallExpr.class::isInstance)
                            .map(MethodCallExpr.class::cast).orElse(null);
                }
            }
        }
        return null;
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
        if (type instanceof ClassOrInterfaceDeclaration clazz) {
            for (ClassOrInterfaceType extendedType : clazz.getExtendedTypes()) {
                String superClassName = resolveFullClassName(cu, extendedType.getNameWithScope());
                if (!"Object".equals(superClassName) && !"java.lang.Object".equals(superClassName)) {
                    Map<String, FieldRef> superFields = getFields(superClassName);
                    if (superFields != null) {
                        names.putAll(superFields);
                    }
                }
            }
        }
        type.getFields().forEach(field -> field.getVariables()
                .forEach(v -> names.put(v.getNameAsString(), new FieldRef(v.getType(), cu))));
        // Record components are not FieldDeclarations but are accessible fields of the DTO. | 레코드 컴포넌트는 FieldDeclaration 이 아니지만 DTO 의 필드로 접근 가능
        if (type instanceof RecordDeclaration recordDecl) {
            recordDecl.getParameters().forEach(param -> names.put(param.getNameAsString(), new FieldRef(param.getType(), cu)));
        }

        // getter 만 있는 속성(계산 속성)도 실행 시 S2Util.getValue 가 읽으므로 필드로 인정한다(필드 선언이 우선).
        // 실행 시 조회 규칙과 같게: get/is + 첫 글자 대문자 이름, 그리고 이름이 같은 인자 없는 메서드(name())
        type.getMethods().forEach(method -> {
            if (method.isStatic() || !method.getParameters().isEmpty() || method.getType().isVoidType()) {
                return;
            }
            FieldRef ref = new FieldRef(method.getType(), cu);
            for (String property : getterProperties(method.getNameAsString())) {
                names.putIfAbsent(property, ref);
            }
        });
        fieldCache.put(fullClassName, names);
        if (loggedDTOs.add(fullClassName)) {
            logger.lifecycle(CheckS2ValidatorsTask.ANSI_GREEN + "✅ DTO 분석 완료:" + CheckS2ValidatorsTask.ANSI_RESET + " {} (필드: {}개)", fullClassName,
                    names.size());
        }
        return names;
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
     * its canonical name: types declared in the same file (nested ones included) first, then imports, then the package.
     *
     * <p>
     * <b>[한국어 설명]</b>
     * </p>
     * 파일에 적힌 타입 이름을 정식 이름으로 바꿉니다. 같은 파일에 선언된 타입(중첩 포함)을 먼저, 그다음 import, 그다음 패키지 순으로 찾습니다.
     */
    private String resolveFullClassName(CompilationUnit cu, String name) {
        if (name == null || cu == null) {
            return name;
        }
        int dot = name.indexOf('.');
        String first = dot < 0 ? name : name.substring(0, dot);
        String rest = dot < 0 ? "" : name.substring(dot);

        for (TypeDeclaration<?> type : cu.findAll(TypeDeclaration.class)) {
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
        return cu.getPackageDeclaration().map(pkg -> pkg.getNameAsString() + "." + name).orElse(name);
    }

    /** 다른 DTO 의 필드 타입으로 쓰여 하위 검증기(NESTED/EACH) 대상이 될 수 있는 클래스인지 */
    boolean isNestableClass(String className) {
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
        }
        return nestableClasses.contains(className);
    }

    private void collectFieldTypes(Path file) {
        try {
            // 모든 소스를 훑으므로 보관하지 않는다(메모리)
            CompilationUnit cu = parsed.containsKey(file) ? parsed.get(file) : parseUncached(file);
            for (TypeDeclaration<?> type : cu.findAll(TypeDeclaration.class)) {
                List<Type> types = new ArrayList<>();
                type.getFields().forEach(f -> f.getVariables().forEach(v -> types.add(v.getType())));
                if (type instanceof RecordDeclaration record) {
                    record.getParameters().forEach(p -> types.add(p.getType()));
                }
                for (Type t : types) {
                    // List<Item>·Item[]·Map<String, Item> 은 요소 타입까지 내려간다
                    for (Type current = t; current != null; current = elementType(current)) {
                        String name = toCheckableClassName(cu, current);
                        if (name != null) {
                            nestableClasses.add(name);
                        }
                    }
                }
            }
        } catch (Exception e) {
            logger.debug("필드 타입 수집 실패: {}", file, e);
        }
    }

    /** Collection types whose element is their only type argument | 유일한 타입 인자가 요소인 컬렉션 타입 */
    private static final Set<String> COLLECTION_TYPES = Set.of("Iterable", "Collection", "List", "ArrayList", "LinkedList",
            "Set", "HashSet", "LinkedHashSet", "SortedSet", "NavigableSet", "TreeSet", "Queue", "Deque", "ArrayDeque");

    /** Map types, indexed by key, whose element is the value type | 키로 꺼내며 값 타입이 요소인 맵 타입 */
    private static final Set<String> MAP_TYPES = Set.of("Map", "HashMap", "LinkedHashMap", "SortedMap", "NavigableMap",
            "TreeMap", "ConcurrentMap", "ConcurrentHashMap");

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
