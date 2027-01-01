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
package io.github.devers2.s2util.core;

import java.lang.reflect.Constructor;
import java.lang.reflect.Field;
import java.lang.reflect.Modifier;
import java.lang.reflect.ParameterizedType;
import java.lang.reflect.Proxy;
import java.lang.reflect.Type;
import java.lang.reflect.TypeVariable;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.IdentityHashMap;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.LinkedList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.SortedMap;
import java.util.SortedSet;
import java.util.TreeMap;
import java.util.TreeSet;
import java.util.concurrent.atomic.AtomicBoolean;

import io.github.devers2.s2util.exception.S2PropertyAccessException;
import io.github.devers2.s2util.exception.S2RuntimeException;
import io.github.devers2.s2util.log.S2LogManager;
import io.github.devers2.s2util.log.S2Logger;

/**
 * Object copy utility built on {@link S2Util}'s data access.
 * <p>
 * This class provides a fluent builder pattern for copying data between objects (typically DTOs/VOs)
 * with support for field mapping, field exclusion, and null-aware copying strategies. It uses
 * {@link java.lang.invoke.MethodHandle}-based field access under the hood, looked up once per class.
 * </p>
 *
 * <p>
 * <b>Usage Example:</b>
 * </p>
 *
 * <pre>{@code
 * UserDto userDto = S2Copier.from(userEntity)
 *         .map("userId", "id")
 *         .exclude("password")
 *         .ignoreNulls()
 *         .to(UserDto.class);
 * }</pre>
 *
 * <p>
 * <b>[한국어 설명]</b>
 * </p>
 * S2Util의 데이터 접근을 활용한 객체 복사 유틸리티 클래스입니다.
 * <p>
 * 유연한 빌더 패턴을 제공하여 객체 간(주로 DTO/VO) 데이터 복사를 수행하며,
 * 필드 매핑, 필드 제외, null 처리 전략 등을 지원합니다.
 * 내부적으로는 {@link java.lang.invoke.MethodHandle} 기반의 필드 접근을 사용하며,
 * 접근하는 방법은 클래스마다 한 번만 찾습니다.
 * </p>
 *
 * @author devers2
 * @version 1.0
 * @since 2026. 01. 24.
 * @see S2Util
 * @see S2Cache
 */
public class S2Copier<S> {

    private static final S2Logger logger = S2LogManager.getLogger(S2Copier.class);

    private final Object source;
    private final Map<String, String> fieldMapping = new HashMap<>();
    private final Set<String> excludedFields = new HashSet<>();
    private final Set<String> deepCopyFields = new HashSet<>();
    private boolean ignoreNulls = false;
    private boolean deepCopyAll = false;
    private static final int MAX_DEPTH = 500; // 스택이 넘치기 전에 멈추기 위한 깊이 제한(스택 512KB 인 스레드에서도 안전)

    private S2Copier(Object source) {
        this.source = source;
    }

    /**
     * Creates and initializes an S2Copier instance with the source object.
     * <p>
     * This is the entry point for the fluent copying workflow. The source object serves as the
     * data provider for the subsequent {@code to()} operations. The value of an {@link java.util.Optional} is used as the
     * source. A list, an array or a string has no properties to copy, so copy its elements one by one.
     * </p>
     *
     * <p>
     * <b>[한국어 설명]</b>
     * </p>
     * 복사할 원본 객체(Source)를 지정하여 S2Copier 인스턴스를 생성합니다.
     * <p>
     * 유연한 복사 워크플로우의 시작점이며, 원본 객체는 이후 {@code to()} 작업의
     * 데이터 제공자 역할을 합니다. {@link java.util.Optional} 이면 안의 값을 원본으로 씁니다. 목록·배열·문자열은 복사할 속성이 없으니
     * 요소를 하나씩 복사하십시오.
     * </p>
     *
     * @param <S>    Source object type | 원본 객체의 타입
     * @param source The source object to copy from (must not be null) | 복사할 원본 객체 (null이 아니어야 함)
     * @return A new S2Copier instance initialized with the source object | 초기화된 S2Copier 인스턴스
     * @throws IllegalArgumentException if source is null, an empty {@code Optional}, or a collection, array or string |
     *                                  source가 null 이거나 빈 {@code Optional}, 또는 컬렉션·배열·문자열인 경우
     */
    public static <S> S2Copier<S> from(S source) {
        Object origin = source;
        while (origin instanceof java.util.Optional<?> optional) {
            origin = optional.orElse(null);
        }
        if (origin == null) {
            throw new IllegalArgumentException("Source object cannot be null" + (source == null ? "." : ", but the Optional is empty."));
        }
        // 속성이 없는 값을 그대로 받으면 모든 칸이 빈 객체가 조용히 나온다
        if (origin.getClass().isArray() || origin instanceof CharSequence
                || origin instanceof java.util.Collection && isPlainCollection(origin.getClass())) {
            throw new IllegalArgumentException("S2Copier copies the properties of one object, but the source is a "
                    + origin.getClass().getTypeName()
                    + ". Copy its elements one by one: list.stream().map(item -> S2Copier.from(item).to(ItemDto.class)).toList()");
        }
        return new S2Copier<>(origin);
    }

    /**
     * Adds a field mapping rule between source and target field names.
     * <p>
     * Use this method when the source object's field name differs from the target object's field name.
     * Multiple mappings can be chained together. If a target field is not explicitly mapped,
     * the method will attempt to use a source field with the same name. Mapping a target field that was excluded before
     * copies it again, so {@code exclude("id").map("userId", "id")} fills {@code id} from {@code userId}.
     * </p>
     *
     * <p>
     * <b>[한국어 설명]</b>
     * </p>
     * 원본 객체의 필드명과 대상 객체의 필드명이 다를 때 매핑 규칙을 추가합니다.
     * <p>
     * 여러 매핑을 체이닝하여 추가할 수 있으며, 매핑되지 않은 대상 필드는
     * 같은 이름의 원본 필드를 자동으로 탐색합니다. 앞에서 제외한 대상 필드를 매핑하면 다시 복사합니다 —
     * {@code exclude("id").map("userId", "id")} 는 {@code userId} 를 {@code id} 에 넣습니다.
     * </p>
     *
     * @param sourceFieldName The field name in the source object, a path ({@code address.city}) or the name of a no-arg method ({@code fullName}) | 원본 객체의 필드명, 경로({@code address.city}) 또는 인자 없는 메서드 이름({@code fullName})
     * @param targetFieldName The field name in the target object | 대상 객체의 필드명
     * @return This S2Copier instance for method chaining | 메서드 체이닝을 위한 이 인스턴스
     */
    public S2Copier<S> map(String sourceFieldName, String targetFieldName) {
        this.fieldMapping.put(targetFieldName, sourceFieldName);
        this.excludedFields.remove(targetFieldName); // 나중에 적은 설정을 따른다
        return this;
    }

    /**
     * Specifies target fields to exclude from the copy operation.
     * <p>
     * This method is useful when certain fields (e.g., sensitive data like passwords or internal IDs)
     * should not be copied to the target object. Multiple exclusions can be added by chaining
     * multiple {@code exclude()} calls or by passing multiple field names as varargs. For a Map target, both the source
     * field names and the keys work. A name that looks like a typo of an existing field is logged as a warning.
     * </p>
     *
     * <p>
     * <b>[한국어 설명]</b>
     * </p>
     * 복사 작업에서 제외할 대상 필드명을 지정합니다.
     * <p>
     * 암호나 내부 ID와 같이 민감한 데이터를 대상 객체로 복사하지 않아야 할 때 유용합니다.
     * 여러 제외 필드를 추가할 수 있으며, 여러 번 체이닝하거나 가변 인자로 전달할 수 있습니다. 대상이 Map 이면 원본 필드명과 키
     * 둘 다 쓸 수 있습니다. 있는 필드의 이름을 잘못 적은 것으로 보이면 경고 로그를 남깁니다.
     * </p>
     *
     * @param fieldNames The target field names to exclude (varargs) | 제외할 필드명 목록 (가변 인자)
     * @return This S2Copier instance for method chaining | 메서드 체이닝을 위한 이 인스턴스
     */
    public S2Copier<S> exclude(String... fieldNames) {
        if (fieldNames != null) {
            for (var name : fieldNames) {
                this.excludedFields.add(name);
            }
        }
        return this;
    }

    /**
     * Configures the copier to skip fields with null values in the source object.
     * <p>
     * When enabled, any source field with a null value will not be copied to the target object,
     * allowing the target to retain its original values. This is particularly useful when performing
     * partial updates where null values should not overwrite existing target data.
     * </p>
     *
     * <p>
     * <b>[한국어 설명]</b>
     * </p>
     * 원본 객체의 값이 null인 필드를 복사하지 않도록 설정합니다.
     * <p>
     * 활성화되면 원본의 null 필드는 대상 객체로 복사되지 않으며,
     * 대상이 기존 값을 유지하게 됩니다. 부분 업데이트 시 null 값이 기존 데이터를
     * 덮어쓰지 않아야 할 때 유용합니다.
     * </p>
     *
     * @return This S2Copier instance for method chaining | 메서드 체이닝을 위한 이 인스턴스
     */
    public S2Copier<S> ignoreNulls() {
        this.ignoreNulls = true;
        return this;
    }

    /**
     * Enables deep copying for all object fields.
     * <p>
     * Deep copy creates independent copies of nested objects, records, collections, and maps,
     * preventing unintended modifications to shared reference objects. A value that cannot be recreated (a class
     * without a no-argument constructor, an {@code ArrayBlockingQueue}, ...) is shared with the source, and so is an
     * object of a JDK class ({@code AtomicInteger}) or of a class that inherits values from one, such as
     * {@code extends SimpleEntry}.
     * Circular references are automatically detected and handled to prevent infinite loops.
     * </p>
     *
     * <p>
     * <b>[한국어 설명]</b>
     * </p>
     * 모든 객체 필드에 대해 깊은 복사를 활성화합니다.
     * <p>
     * 깊은 복사는 중첩 객체, 레코드, 컬렉션, Map을 독립적으로 복사하여
     * 공유 참조 객체의 의도하지 않은 수정을 방지합니다. 새로 만들 수 없는 값(기본 생성자가 없는 클래스,
     * {@code ArrayBlockingQueue} 등)은 원본과 공유합니다. JDK 클래스의 객체({@code AtomicInteger})와 JDK 클래스에서 값을 물려받은
     * 객체({@code extends SimpleEntry} 등)도 같습니다.
     * 순환참조는 자동으로 감지되어 무한 루프를 방지합니다.
     * </p>
     *
     * @return This S2Copier instance for method chaining | 메서드 체이닝을 위한 이 인스턴스
     */
    public S2Copier<S> deep() {
        this.deepCopyAll = true;
        return this;
    }

    /**
     * Enables deep copying for specific fields only.
     * <p>
     * Only the specified fields will be deeply copied; all other fields are shallow copied.
     * This is useful when you want deep copies of collection fields while keeping reference copies
     * of simple object fields for performance reasons. An earlier {@link #deep()} no longer applies.
     * Circular references within specified fields are automatically detected and handled.
     * </p>
     *
     * <p>
     * <b>[한국어 설명]</b>
     * </p>
     * 지정된 필드에 대해서만 깊은 복사를 활성화합니다.
     * <p>
     * 지정된 필드만 깊은 복사되며, 나머지는 얕은 복사됩니다.
     * 컬렉션 필드는 깊게 복사하면서 단순 객체 필드는 참조 복사로 유지하고 싶을 때 유용합니다.
     * 앞에서 부른 {@link #deep()} 은 취소됩니다.
     * 지정된 필드 내의 순환참조는 자동으로 감지되고 처리됩니다.
     * </p>
     *
     * @param fieldNames The field names to deep copy, in the source or in the target (varargs) | 깊은 복사할 필드명 목록, 원본과 대상 어느 쪽 이름이든 됨 (가변 인자)
     * @return This S2Copier instance for method chaining | 메서드 체이닝을 위한 이 인스턴스
     */
    public S2Copier<S> deepOnly(String... fieldNames) {
        this.deepCopyAll = false;
        if (fieldNames != null) {
            for (var name : fieldNames) {
                this.deepCopyFields.add(name);
            }
        }
        return this;
    }

    /**
     * Executes the copy operation, transferring data from the source to the specified target object.
     * <p>
     * This method respects all previously configured rules (field mappings, exclusions, and null-handling).
     * Fields are accessed using {@link S2Util#getValue(Object, Object)} and {@link S2Util#setValue(Object, Object, Class, Object)},
     * ensuring optimal performance through MethodHandle caching. A target field is copied only when the source has that
     * property: a field, a {@code get}/{@code is} getter, or any no-arg method of a record or annotation. Another method of
     * the same name ({@code cancel()}) might change the source, so it is called only when named with
     * {@link #map(String, String)}. A value of a different type is converted with {@link S2Util#cast(Object, Class)} when
     * possible. Other field-level copy errors (no setter, unconvertible value) skip the field and are logged at DEBUG, while
     * getter/setter failures and an exceeded deep-copy depth are thrown.
     * </p>
     *
     * <p>
     * <b>Behavior by Target Type:</b>
     * <ul>
     * <li><b>Map Target:</b> Uses source object's fields as the basis. Iterates through source fields and copies values to Map keys.
     * If a field mapping exists for a source field, the mapped key name is used; otherwise, the source field name is used as the Map key.</li>
     * <li><b>Typed Object Target (DTO/VO/Entity):</b> Uses target object's fields as the basis. Iterates through target fields and copies values from source.
     * If a field mapping exists for a target field, the mapped source field name is used to fetch the value.</li>
     * </ul>
     * </p>
     *
     * <p>
     * <b>[한국어 설명]</b>
     * </p>
     * 원본에서 지정된 대상 객체로 데이터를 복사합니다.
     * <p>
     * 이전에 설정한 모든 규칙(필드 매핑, 제외 목록, null 처리)을 준수합니다. 대상 필드는 원본에 그 속성이 있을 때만 복사합니다.
     * 필드, {@code get}/{@code is} getter, 레코드·애너테이션의 인자 없는 메서드가 속성입니다. 이름만 같은 그 밖의 메서드({@code cancel()})는
     * 원본을 바꿀 수 있어 {@link #map(String, String)} 으로 이름을 적은 경우에만 부릅니다. 타입이 다르면 가능할 때
     * {@link S2Util#cast(Object, Class)} 로 변환합니다. 그 밖의 필드 단위 오류(쓸 곳이 없음, 변환 불가)는 그 필드를 건너뛰고
     * DEBUG 로그를 남기며, getter·setter 자체의 실패와 깊은 복사 깊이 초과는 예외로 알립니다.
     * </p>
     * <p>
     * <b>대상 타입별 동작:</b>
     * <ul>
     * <li><b>Map 대상:</b> 원본 객체의 필드를 기준으로 사용합니다. 원본의 각 필드를 읽어 Map 키에 저장합니다.
     * 필드 매핑이 있으면 매핑된 키 이름을 사용하고, 없으면 원본 필드명을 Map 키로 사용합니다.</li>
     * <li><b>일반 객체 대상 (DTO/VO/Entity):</b> 대상 객체의 필드를 기준으로 사용합니다. 대상의 각 필드에 대해 원본에서 값을 읽습니다.
     * 필드 매핑이 있으면 매핑된 원본 필드명을 사용하여 값을 가져옵니다.</li>
     * </ul>
     * </p>
     *
     * @param <T>    Target object type | 대상 객체의 타입
     * @param target The target object to populate with copied values (must not be null) | 값을 채워넣을 대상 객체 (null이 아니어야 함)
     * @return The target object with copied values | 복사된 값으로 채워진 대상 객체
     * @throws IllegalArgumentException if target is null or a record instance (use {@link #to(Class)}) | target이 null 이거나 레코드 인스턴스인 경우 ({@link #to(Class)} 사용)
     * @throws io.github.devers2.s2util.exception.S2PropertyAccessException if a source getter throws (exclude such fields with {@link #exclude(String...)}) | 원본 getter 가 예외를 던질 때 ({@link #exclude(String...)} 로 제외 가능)
     */
    public <T> T to(T target) {
        return copyTo(target, false);
    }

    /**
     * 필드마다 같이 쓰는, 복사 한 번의 조건.
     *
     * @param sameType 대상이 원본과 같은 타입(또는 그 하위 타입)인지
     * @param created  대상을 이 복사기가 방금 만들었는지. 앱이 넣어 둔 값이 없어 final 컬렉션도 원본의 내용으로 채울 수 있다
     * @param cloning  방금 만든 대상이 원본과 같은 클래스인지. getter·setter 를 거치지 않고 필드에 저장된 값을 그대로 옮긴다
     * @param types    {@link #BOUND_TYPES}
     */
    private record Copying(Object target, boolean sameType, boolean created, boolean cloning, Map<String, Class<?>> types,
            Map<Object, Object> visited) {
    }

    @SuppressWarnings("unchecked")
    private <T> T copyTo(T target, boolean created) {
        if (target == null) {
            throw new IllegalArgumentException("Target object cannot be null.");
        }

        // Map 타겟의 경우: source의 필드를 기준으로 복사
        if (target instanceof Map) {
            return toMap((Map<String, Object>) target);
        }
        if (target.getClass().isRecord()) {
            throw new IllegalArgumentException("A record cannot be modified; use to(" + target.getClass().getSimpleName()
                    + ".class) to create a copy (한국어: 레코드는 바꿀 수 없으니 to(클래스)로 새로 만드십시오)");
        }

        // 일반 객체 타겟: target의 필드(상속 필드 포함)를 기준으로 복사
        Class<?> targetClass = S2Cache.getRealClass(target);
        Class<?> sourceClass = S2Cache.getRealClass(source);
        var fields = copyFields(targetClass);
        warnUnknownNames(targetClass);
        // Create a new visited map for deep copy tracking
        var visited = new IdentityHashMap<Object, Object>();
        // 원본을 되가리키는 참조(자식의 parent 등)는 또 하나의 복사본이 아니라 대상을 가리키게 한다. 대상이 다른 타입(DTO)이면 그 자리에
        // 넣을 수 없으므로 원본 타입으로 따로 복사한다
        boolean sameType = sourceClass.isInstance(target);
        var copying = new Copying(target, sameType, created, created && sourceClass == targetClass, BOUND_TYPES.get(targetClass), visited);
        if (sameType) {
            visited.put(source, target);
        }

        // 깊은 복사할 객체·컬렉션은 나머지 값(id 등)을 다 채운 뒤에 넣는다. 먼저 넣으면 되가리키는 참조를 따라가다 아직 id 가 없는 대상이
        // Set 에 들어가 해시·정렬 위치가 어긋난다
        List<Runnable> nested = new ArrayList<>();
        if (copying.cloning() && source instanceof java.util.Collection<?> elements) {
            // 목록을 상속한 객체(쪽 정보를 담은 Page extends ArrayList)의 복제. 요소를 담는 JDK 쪽 필드 대신 요소를 옮긴다
            fields = java.util.Arrays.stream(fields).filter(field -> !S2Util.isJdkClass(field.getDeclaringClass())).toArray(Field[]::new);
            nested.add(() -> copyElements(elements, (java.util.Collection<Object>) target, visited));
        }
        for (var field : fields) {
            var targetFieldName = field.getName();

            // 1. 제외 목록에 포함된 필드인지 확인
            if (excludedFields.contains(targetFieldName)) {
                continue;
            }

            // 2. 매핑 설정 확인 (없으면 자기 이름 사용)
            var sourceFieldName = fieldMapping.getOrDefault(targetFieldName, targetFieldName);

            // 2-1. 원본에 없는 속성은 대상 값을 그대로 둔다(일부 필드만 가진 DTO 로 엔티티를 갱신할 때 id 등이 null 로 지워지지 않도록)
            boolean mapped = fieldMapping.containsKey(targetFieldName);
            if (!sourceHasProperty(sourceFieldName, mapped)) {
                continue;
            }

            try {
                // 3. Source에서 값을 그대로 가져온다(빈 문자열·빈 컬렉션을 null 로 바꾸지 않음).
                boolean stored = copying.cloning() && !mapped && field.canAccess(target);
                var value = stored ? S2Util.getStoredValue(source, field)
                        : unwrapOptional(S2Util.getValue(source, sourceFieldName), field.getType());
                // 4. Null 무시 설정 체크
                if (value == null && ignoreNulls) {
                    continue;
                }

                // 5. Deep copy 필요 여부 확인
                if (value != null && isDeep(sourceFieldName, targetFieldName) && !isSharedValue(value)) {
                    var original = value;
                    nested.add(() -> writeField(copying, field, original, true, stored));
                    continue;
                }

                // 6. Target에 값을 설정한다
                writeField(copying, field, value, false, stored);
            } catch (S2PropertyAccessException | DepthExceededException e) {
                // getter 의 실패·깊이 초과는 빠진 값으로 넘기지 않는다(읽지 못하는 필드는 exclude 로 제외)
                throw e;
            } catch (Exception e) {
                // 오류는 인지만 할 수 있도록 하며, 복사 과정이 중단되지 않게 함
                logSkipped(targetFieldName, e);
                continue;
            }
        }
        nested.forEach(Runnable::run);
        return target;
    }

    private void copyElements(java.util.Collection<?> elements, java.util.Collection<Object> target, Map<Object, Object> visited) {
        for (Object element : elementsOf(elements)) {
            try {
                target.add(element != null && deepCopyAll ? deepCopyValue(element, Object.class, visited, 1) : element);
            } catch (RuntimeException e) {
                throw e;
            } catch (Exception e) {
                throw new S2RuntimeException("Failed to copy an element of " + source.getClass().getName(), e);
            }
        }
    }

    /** 이 필드를 깊은 복사하는지. {@link #deepOnly} 의 이름은 원본과 대상 어느 쪽이든 된다 */
    private boolean isDeep(String sourceFieldName, String targetFieldName) {
        return deepCopyAll || deepCopyFields.contains(sourceFieldName) || deepCopyFields.contains(targetFieldName);
    }

    /**
     * 대상 필드 하나에 값을 쓴다(필요하면 깊은 복사). 타입이 달라 쓰지 못하면 S2Util.cast 로 변환해 다시 시도한다("12" → int 등)
     *
     * @param stored 필드에 저장된 값을 그대로 옮기는 복제인지({@link #writeStored})
     */
    private void writeField(Copying copying, Field field, Object value, boolean deep, boolean stored) {
        var name = field.getName();
        var target = copying.target();
        var visited = copying.visited();
        try {
            var written = deep ? deepCopyValue(value, field.getType(), visited, 0) : value;
            if (stored) {
                if (!writeStored(target, field, value, written, visited)) {
                    logSkipped(name, null);
                }
                return;
            }
            // 타입 변수로 선언한 필드(Base<T> 의 T id)는 아무 값이나 받으므로, 하위 클래스가 정한 타입(Long)과 다르면 바로 쓰지 않고 변환한다
            Class<?> type = copying.types().getOrDefault(name, field.getType());
            boolean fits = type == field.getType() || written == null || type.isInstance(written);
            boolean done = fits && S2Util.setValue(target, name, null, written) || setConverted(target, name, type, written);
            // 요소 타입이 다른 컬렉션(Entity 목록 → DTO 목록)은 final 필드에 넣지 않는다
            if (!done && (copying.created() || deep && copying.sameType()) && (copying.sameType() || holdsElements(field, written))) {
                done = fillFinal(target, field, value, written, visited);
            }
            if (!done) {
                logSkipped(name, null);
            }
        } catch (S2PropertyAccessException | DepthExceededException e) {
            throw e;
        } catch (Exception e) {
            logSkipped(name, e);
        }
    }

    /** 같은 클래스로 만든 복사본의 필드에 값을 바로 쓴다. {@code final} 이면 이미 가진 컬렉션·Map 을 채운다 */
    private static boolean writeStored(Object copy, Field field, Object original, Object value, Map<Object, Object> visited)
            throws IllegalAccessException {
        if (Modifier.isFinal(field.getModifiers())) {
            return fillFinal(copy, field, original, value, visited);
        }
        field.set(copy, value);
        return true;
    }

    /** 컬렉션·Map 의 내용이 이 필드에 선언한 요소 타입({@code List<ItemDto>})에 모두 맞는지. 요소 타입을 적지 않은 필드는 늘 true */
    private static boolean holdsElements(Field field, Object value) {
        if (!(field.getGenericType() instanceof ParameterizedType declared)) {
            return true;
        }
        Type[] types = declared.getActualTypeArguments();
        if (value instanceof java.util.Collection<?> elements && types.length == 1) {
            return areInstances(elements, types[0]);
        }
        return !(value instanceof Map<?, ?> map) || types.length != 2
                || areInstances(map.keySet(), types[0]) && areInstances(map.values(), types[1]);
    }

    private static boolean areInstances(java.util.Collection<?> elements, Type declared) {
        Type raw = declared instanceof ParameterizedType parameterized ? parameterized.getRawType() : declared;
        return !(raw instanceof Class<?> type) || elements.stream().allMatch(element -> element == null || type.isInstance(element));
    }

    /**
     * 바꿔 끼울 수 없는 {@code final} 컬렉션·Map 필드({@code private final List<Item> items = new ArrayList<>()})는 대상이 이미 가진 것을
     * 비우고 내용을 채운다. 대상에 컬렉션이 없거나 바꿀 수 없는 컬렉션이면 false.
     */
    @SuppressWarnings("unchecked")
    private static boolean fillFinal(Object target, Field field, Object original, Object copied, Map<Object, Object> visited) {
        if (!Modifier.isFinal(field.getModifiers()) || !(copied instanceof java.util.Collection || copied instanceof Map)) {
            return false;
        }
        try {
            // getter 는 읽기 전용 목록을 돌려줄 수 있어 필드를 직접 읽는다
            field.setAccessible(true);
            Object own = field.get(target);
            if (own == copied) {
                return true;
            }
            if (own instanceof java.util.Collection<?> collection && copied instanceof java.util.Collection<?> values) {
                collection.clear();
                ((java.util.Collection<Object>) collection).addAll(values);
            } else if (own instanceof Map<?, ?> map && copied instanceof Map<?, ?> values) {
                map.clear();
                ((Map<Object, Object>) map).putAll(values);
            } else {
                return false;
            }
            visited.put(original, own);
            return true;
        } catch (ReflectiveOperationException | RuntimeException e) {
            return false;
        }
    }

    /** 깊은 복사에서도 원본과 함께 쓰는 불변 값(문자열·숫자·날짜·enum·예외 등)인지 */
    private static boolean isSharedValue(Object value) {
        return value instanceof Enum || value instanceof Throwable
                || (S2Util.isJdkClass(value.getClass()) && !value.getClass().isArray()
                && !(value instanceof java.util.Collection) && !(value instanceof Map) && !(value instanceof java.util.Date));
    }

    /**
     * Internal helper method for copying to Map targets.
     * <p>
     * Iterates through source object's fields and copies values to the target Map.
     * If a field mapping exists that has this source field as the value, the mapped key is used.
     * Otherwise, the source field name is used as the Map key.
     * </p>
     *
     * <p>
     * <b>[한국어 설명]</b>
     * </p>
     * Map 대상으로 복사하기 위한 내부 헬퍼 메서드입니다.
     * <p>
     * 원본 객체의 필드를 반복하면서 값을 대상 Map에 복사합니다.
     * 이 원본 필드를 값으로 가지는 필드 매핑이 존재하면 매핑된 키를 사용하고,
     * 그렇지 않으면 원본 필드명을 Map 키로 사용합니다.
     * </p>
     *
     * @param targetMap The target Map to populate | 채워넣을 대상 Map
     * @return The target Map with copied values | 복사된 값으로 채워진 Map
     */
    @SuppressWarnings("unchecked")
    private <T> T toMap(Map<String, Object> targetMap) {
        // Create a new visited map for deep copy tracking
        var visited = new IdentityHashMap<Object, Object>();

        // 원본이 Map 이면 항목을, 아니면 원본의 필드(상속 필드 포함)를 기준으로 복사
        List<String> sourceNames = new ArrayList<>();
        // Map 의 값은 항목에서 바로 읽는다. 키를 경로로 다시 해석하면 "server.port"·"items[0]" 같은 키가 다른 값을 가져온다
        Map<String, Object> entries = null;
        if (source instanceof Map<?, ?> sourceMap) {
            entries = new LinkedHashMap<>();
            for (var entry : sourceMap.entrySet()) {
                var name = String.valueOf(entry.getKey());
                // 1 과 "1" 처럼 이름이 같아지면 문자열 키의 값을 쓴다
                if (entry.getKey() instanceof String || !entries.containsKey(name)) {
                    entries.put(name, entry.getValue());
                }
            }
            sourceNames.addAll(entries.keySet());
        } else if (Proxy.isProxyClass(source.getClass())) {
            sourceNames.addAll(PROXY_PROPERTIES.get(source.getClass()));
        } else {
            for (var field : copyFields(S2Cache.getRealClass(source))) {
                // 목록을 상속한 객체에서 JDK 가 요소를 담는 필드(elementData, size)는 앱의 속성이 아니다
                if (!(source instanceof java.util.Collection) || !S2Util.isJdkClass(field.getDeclaringClass())) {
                    sourceNames.add(field.getName());
                }
            }
        }
        warnUnknownNames(null);

        // fieldMapping: {targetKey -> sourceFieldName} 을 원본 이름으로 찾을 수 있게 뒤집는다(한 원본을 여러 키로 보낼 수 있음)
        Map<String, List<String>> targetKeys = new HashMap<>();
        fieldMapping.forEach((targetKey, sourceName) -> targetKeys.computeIfAbsent(sourceName, k -> new ArrayList<>()).add(targetKey));

        for (var sourceFieldName : sourceNames) {
            // 매핑이 있으면 그 키들로, 없으면 원본 이름으로 넣는다
            List<String> mapped = targetKeys.remove(sourceFieldName);
            if (mapped == null && fieldMapping.containsKey(sourceFieldName)) {
                continue; // 이 이름의 키에는 map 으로 정한 다른 속성이 들어간다
            }
            for (var mapKey : mapped != null ? mapped : List.of(sourceFieldName)) {
                putToMap(targetMap, sourceFieldName, mapKey, entries, visited);
            }
        }
        // 원본 필드가 아닌 매핑: 중첩 경로("address.city")와 getter 만 있는 속성
        targetKeys.forEach((sourceName, mapKeys) -> {
            if (sourceHasProperty(sourceName, true)) {
                for (var mapKey : mapKeys) {
                    putToMap(targetMap, sourceName, mapKey, null, visited);
                }
            }
        });
        return (T) targetMap;
    }

    /** 원본의 값 하나를 Map 에 넣는다. {@code entries} 가 있으면(원본이 Map) 그 항목의 값, 없으면 이름·경로로 읽은 값 */
    private void putToMap(Map<String, Object> targetMap, String sourceFieldName, String mapKey, Map<String, Object> entries,
            IdentityHashMap<Object, Object> visited) {
        // 1. 제외 목록에 포함된 필드인지 확인
        if (excludedFields.contains(sourceFieldName) || excludedFields.contains(mapKey)) {
            return;
        }

        try {
            // 2. Source에서 값을 그대로 가져온다(빈 문자열·빈 컬렉션을 null 로 바꾸지 않음).
            var value = entries != null ? entries.get(sourceFieldName) : S2Util.getValue(source, sourceFieldName);
            // 3. Null 무시 설정 체크
            if (value == null && ignoreNulls) {
                return;
            }

            // 4. Deep copy 필요 여부 확인
            if (value != null && isDeep(sourceFieldName, mapKey)) {
                value = deepCopyValue(value, Object.class, visited, 0);
            }

            // 5. Map에 값을 저장한다.
            targetMap.put(mapKey, value);
        } catch (S2PropertyAccessException | DepthExceededException e) {
            // getter 의 실패·깊이 초과는 빠진 값으로 넘기지 않는다(읽지 못하는 필드는 exclude 로 제외)
            throw e;
        } catch (Exception e) {
            // 오류는 인지만 할 수 있도록 하며, 복사 과정이 중단되지 않게 함
            logSkipped(sourceFieldName, e);
        }
    }

    /**
     * Creates a new instance of the target class and copies data from the source to it.
     * <p>
     * This method is a convenience overload that combines instantiation and copying in a single operation.
     * The target class must have a no-argument constructor (any access level), or be a record, which is created with its
     * canonical constructor. After instantiation, all configured copy rules are applied via the {@link #to(Object)} method.
     * </p>
     *
     * <p>
     * <b>[한국어 설명]</b>
     * </p>
     * 대상 클래스의 새 인스턴스를 생성한 후 원본에서 데이터를 복사합니다.
     * <p>
     * 인스턴스 생성과 복사를 한 번의 작업으로 수행하는 편의 메서드입니다.
     * 대상 클래스는 no-argument 생성자(접근 수준 무관)를 가지거나 레코드여야 하며(레코드는 정식 생성자로 생성),
     * 인스턴스 생성 후 설정된 모든 복사 규칙이 {@link #to(Object)} 메서드를 통해 적용됩니다.
     * </p>
     *
     * @param <T>         Target object type | 대상 객체의 타입
     * @param targetClass The target class to instantiate (must have a no-argument constructor) | 인스턴스를 생성할 대상 클래스 (no-argument 생성자 필요)
     * @return A new instance of targetClass populated with copied values | 복사된 값으로 채워진 새 인스턴스
     * @throws S2RuntimeException if instantiation fails | 인스턴스 생성 실패 시
     * @throws io.github.devers2.s2util.exception.S2PropertyAccessException if a source getter throws (exclude such fields with {@link #exclude(String...)}) | 원본 getter 가 예외를 던질 때 ({@link #exclude(String...)} 로 제외 가능)
     */
    public <T> T to(Class<T> targetClass) {
        if (targetClass == null) {
            throw new IllegalArgumentException("Target class cannot be null.");
        }
        if (targetClass.isRecord()) {
            return toRecord(targetClass);
        }
        T instance;
        try {
            instance = newInstance(targetClass);
        } catch (Exception e) {
            throw new S2RuntimeException(
                    "Failed to instantiate target class: " + targetClass.getName() + " (한국어: 대상 클래스 인스턴스 생성 실패)",
                    e);
        }
        // 복사 중의 예외(getter 실패 등)는 인스턴스 생성 실패로 감싸지 않고 그대로 알린다
        return copyTo(instance, true);
    }

    /**
     * Internal helper method for deep copying object values.
     * <p>
     * Recursively copies nested objects, collections, and maps while detecting and preventing
     * circular references using IdentityHashMap. Primitive wrappers are returned as-is.
     * Collections (List, Set) and Maps are recursively copied with deep copies of their elements.
     * Custom objects are copied by recursively copying all their fields, records through their canonical constructor.
     * A value that cannot be recreated as {@code targetType} (e.g. an {@code ArrayBlockingQueue}) is shared with the
     * source instead of being lost.
     * </p>
     *
     * <p>
     * <b>Circular Reference Handling:</b>
     * When a circular reference is detected (an object that has already been visited),
     * the previously copied instance is returned instead of attempting to copy again.
     * This prevents infinite loops and stack overflow. The MAX_DEPTH limit provides
     * a secondary safeguard against unexpectedly deep object graphs.
     * </p>
     *
     * <p>
     * <b>[한국어 설명]</b>
     * </p>
     * 객체 값을 깊게 복사하기 위한 내부 헬퍼 메서드입니다.
     * <p>
     * 중첩 객체, 컬렉션, Map을 재귀적으로 복사하면서 IdentityHashMap으로
     * 순환참조를 감지하고 방지합니다. 원시 래퍼는 그대로 반환됩니다.
     * 컬렉션(List, Set)과 Map은 요소에 대한 깊은 복사와 함께 재귀적으로 복사됩니다.
     * 사용자 정의 객체는 모든 필드를 재귀적으로 복사하여 복사되고, 레코드는 정식 생성자로 복사됩니다.
     * {@code targetType} 으로 다시 만들 수 없는 값(예: {@code ArrayBlockingQueue})은 잃지 않고 원본과 공유합니다.
     * </p>
     *
     * <p>
     * <b>순환참조 처리:</b>
     * 순환참조가 감지되면(이미 방문한 객체), 다시 복사하는 대신
     * 이전에 복사한 인스턴스를 반환합니다. 이는 무한 루프와 스택 오버플로우를 방지합니다.
     * MAX_DEPTH 제한은 예상치 못하게 깊은 객체 그래프에 대한 2차 보호를 제공합니다.
     * </p>
     *
     * @param source     The object to be deep copied | 깊게 복사할 객체
     * @param targetType Type of the place that receives the copy ({@code Object} if any) | 복사본을 넣을 자리의 타입 (제한이 없으면 {@code Object})
     * @param visited    Map tracking already-copied objects (IdentityHashMap) | 이미 복사된 객체 추적 맵
     * @param depth      Current recursion depth for circular reference safeguarding | 순환참조 보호를 위한 현재 재귀 깊이
     * @return The deep copy of the source object | 원본 객체의 깊은 복사본
     * @throws Exception if the maximum recursion depth is exceeded | 최대 재귀 깊이 초과 시
     */
    private Object deepCopyValue(Object source, Class<?> targetType, Map<Object, Object> visited, int depth)
            throws Exception {
        Object copy = deepCopy(source, visited, depth);
        // 같은 종류로 만들지 못해 자리에 맞지 않는 복사본은 넣을 때 조용히 빠지므로, 들어갈 수 있는 원본을 공유한다
        if (copy != source && !targetType.isInstance(copy) && targetType.isInstance(source)) {
            warnShared(source.getClass());
            return source;
        }
        return copy;
    }

    private Object deepCopy(Object source, Map<Object, Object> visited, int depth) throws Exception {
        if (source == null) {
            return null;
        }

        // Check depth limit to prevent infinite recursion
        if (depth > MAX_DEPTH) {
            throw new DepthExceededException(
                    "Maximum deep copy depth exceeded (MAX_DEPTH=" + MAX_DEPTH + ")" +
                            " (한국어: 최대 깊은 복사 깊이 초과)");
        }

        // Check if this object has already been copied (circular reference detection)
        if (visited.containsKey(source)) {
            return visited.get(source);
        }

        // Resolve proxies (e.g. lazily-loaded Hibernate associations) to the real entity class;
        // otherwise getDeclaredConstructor() below would try to instantiate the proxy itself.
        // 프록시(예: 지연 로딩된 Hibernate 연관 엔티티)를 실제 엔티티 클래스로 해석함 — 그렇지 않으면
        // 아래 getDeclaredConstructor()가 프록시 자체를 인스턴스화하려고 시도하게 됨.
        var sourceClass = S2Cache.getRealClass(source);

        // Primitive wrappers and immutable objects - return as-is
        if (isPrimitiveWrapper(sourceClass) || sourceClass == String.class) {
            return source;
        }

        // 배열: 새 배열에 요소를 복사(원시 타입 배열은 그대로 복제, 객체 배열은 요소도 깊은 복사)
        if (sourceClass.isArray()) {
            int length = java.lang.reflect.Array.getLength(source);
            var componentType = sourceClass.getComponentType();
            var copiedArray = java.lang.reflect.Array.newInstance(componentType, length);
            visited.put(source, copiedArray);
            if (componentType.isPrimitive()) {
                System.arraycopy(source, 0, copiedArray, 0, length);
            } else {
                for (int i = 0; i < length; i++) {
                    var element = java.lang.reflect.Array.get(source, i);
                    java.lang.reflect.Array.set(copiedArray, i,
                            element != null ? deepCopyValue(element, componentType, visited, depth + 1) : null);
                }
            }
            return copiedArray;
        }

        // java.util.Date 계열(가변): 복제
        if (source instanceof java.util.Date date) {
            var copiedDate = (java.util.Date) date.clone();
            visited.put(source, copiedDate);
            return copiedDate;
        }

        // 컬렉션: 원본과 같은 종류로 복사한다(ConcurrentHashMap·CopyOnWriteArrayList·EnumMap·ArrayDeque 등 —
        // 일반 ArrayList·LinkedHashMap 으로 바꾸면 대상 필드 타입과 맞지 않아 조용히 빠졌다). 요소는 깊은 복사
        if (source instanceof java.util.EnumSet<?> enumSet) {
            // 열거형 요소는 불변이라 복제만 하면 된다
            var copiedSet = enumSet.clone();
            visited.put(source, copiedSet);
            return copiedSet;
        }
        if (source instanceof java.util.Collection<?> sourceCollection) {
            Object[] elements = elementsOf(source);
            java.util.Collection<Object> copiedCollection = newCollectionLike(sourceCollection);
            if (losesAddedFields(sourceClass, copiedCollection)) {
                warnShared(sourceClass);
                return source;
            }
            visited.put(source, copiedCollection);
            for (var element : elements) {
                copiedCollection.add(element != null ? deepCopyValue(element, Object.class, visited, depth + 1) : null);
            }
            copyState(source, copiedCollection, ADDED_FIELDS.get(sourceClass), visited, depth);
            return copiedCollection;
        }
        if (source instanceof Map<?, ?> sourceMap) {
            Object[] entries = elementsOf(source);
            Map<Object, Object> copiedMap = newMapLike(sourceMap);
            if (losesAddedFields(sourceClass, copiedMap)) {
                warnShared(sourceClass);
                return source;
            }
            visited.put(source, copiedMap);
            for (var entry : entries) {
                var value = ((Map.Entry<?, ?>) entry).getValue();
                copiedMap.put(((Map.Entry<?, ?>) entry).getKey(),
                        value != null ? deepCopyValue(value, Object.class, visited, depth + 1) : null);
            }
            copyState(source, copiedMap, ADDED_FIELDS.get(sourceClass), visited, depth);
            return copiedMap;
        }

        // JDK 값 타입(LocalDate·BigDecimal·UUID·enum 등): 불변이므로 그대로 공유
        // (내부 필드에 접근할 수 없어 복사를 시도하면 값이 통째로 빠지던 문제 방지). 직접 만든 예외도 문구·원인이 JDK 의 Throwable 에 있어 같다
        if (source instanceof Enum || source instanceof Throwable || S2Util.isJdkClass(sourceClass)) {
            return source;
        }
        if (LOSES_JDK_STATE.get(sourceClass)) {
            warnShared(sourceClass);
            return source;
        }

        if (sourceClass.isRecord()) {
            return deepCopyRecord(source, sourceClass, visited, depth);
        }

        // Handle custom objects (상속 필드 포함)
        try {
            // Try to create a new instance (protected·private 기본 생성자 포함, 예: JPA 엔티티)
            var copiedObject = newInstance(sourceClass);
            visited.put(source, copiedObject);
            copyState(source, copiedObject, copyFields(sourceClass), visited, depth);
            return copiedObject;
        } catch (S2PropertyAccessException | DepthExceededException e) {
            visited.remove(source);
            throw e;
        } catch (ReflectiveOperationException | RuntimeException e) {
            // If instantiation fails, return the original object
            visited.remove(source);
            logShared(sourceClass, e);
            return source;
        }
    }

    /**
     * 같은 클래스로 만든 복사본에 필드 값을 깊은 복사로 옮긴다. 불변 값(id 등)을 먼저 채우고 객체·컬렉션은 그다음에 채운다(되가리키는 Set 의
     * 해시·정렬이 어긋나지 않도록 — to(Object) 참고).
     */
    private void copyState(Object source, Object copiedObject, Field[] fields, Map<Object, Object> visited, int depth) {
        Map<Field, Object> nested = new LinkedHashMap<>();
        for (var field : fields) {
            Object fieldValue;
            try {
                fieldValue = field.canAccess(copiedObject) ? S2Util.getStoredValue(source, field)
                        : unwrapOptional(S2Util.getValue(source, field.getName()), field.getType());
            } catch (S2PropertyAccessException e) {
                throw e;
            } catch (IllegalAccessException | RuntimeException e) {
                logSkipped(field.getName(), e);
                continue;
            }
            if (fieldValue != null && !isSharedValue(fieldValue)) {
                nested.put(field, fieldValue);
            } else {
                copyNestedField(copiedObject, field, fieldValue, visited, depth);
            }
        }
        for (var entry : nested.entrySet()) {
            copyNestedField(copiedObject, entry.getKey(), entry.getValue(), visited, depth);
        }
    }

    private void copyNestedField(Object copiedObject, Field field, Object fieldValue, Map<Object, Object> visited, int depth) {
        try {
            var copiedFieldValue = fieldValue != null ? deepCopyValue(fieldValue, field.getType(), visited, depth + 1) : null;
            boolean written = field.canAccess(copiedObject)
                    ? writeStored(copiedObject, field, fieldValue, copiedFieldValue, visited)
                    : S2Util.setValue(copiedObject, field.getName(), null, copiedFieldValue);
            if (!written) {
                logSkipped(field.getName(), null);
            }
        } catch (S2PropertyAccessException | DepthExceededException e) {
            throw e;
        } catch (Exception e) {
            // Skip problematic fields
            logSkipped(field.getName(), e);
        }
    }

    /**
     * 레코드는 구성요소를 깊은 복사해 정식 생성자로 새로 만든다. 구성요소가 모두 그대로면(불변 값뿐이면) 새로 만들 필요가 없어 원본을 쓴다.
     * 레코드는 구성요소가 다 있어야 만들 수 있으므로, 자기 자신을 되가리키는 참조는 원본 레코드를 가리킨다.
     */
    private Object deepCopyRecord(Object source, Class<?> recordClass, Map<Object, Object> visited, int depth) throws Exception {
        var components = recordClass.getRecordComponents();
        Class<?>[] types = new Class<?>[components.length];
        Object[] args = new Object[components.length];
        boolean changed = false;
        visited.put(source, source);
        for (int i = 0; i < components.length; i++) {
            types[i] = components[i].getType();
            Object value = S2Util.getValue(source, components[i].getName());
            args[i] = value != null ? deepCopyValue(value, types[i], visited, depth + 1) : null;
            changed |= args[i] != value;
        }
        if (!changed) {
            return source;
        }
        try {
            Constructor<?> constructor = recordClass.getDeclaredConstructor(types);
            constructor.setAccessible(true);
            Object copy = constructor.newInstance(args);
            visited.put(source, copy);
            return copy;
        } catch (ReflectiveOperationException | RuntimeException e) {
            logShared(recordClass, e);
            return source;
        }
    }

    /**
     * 컬렉션의 요소나 Map 의 항목을 꺼낸다. 세션이 닫힌 Hibernate 지연 로딩 목록처럼 읽지 못하면 빠진 값으로 넘기지 않고 알린다 —
     * getter 의 실패와 같다.
     */
    private static Object[] elementsOf(Object source) {
        try {
            return (source instanceof Map<?, ?> map ? map.entrySet() : (java.util.Collection<?>) source).toArray();
        } catch (UnsupportedOperationException e) {
            throw e; // 훑어보기를 지원하지 않는 컬렉션
        } catch (RuntimeException e) {
            throw new S2PropertyAccessException(source instanceof Map ? "entrySet()" : "toArray()", source.getClass(), e);
        }
    }

    /** 지연 로딩용 컬렉션을 넣는 JPA 구현체. 그 컬렉션의 필드는 세션 등 내부 상태다 */
    private static final List<String> PERSISTENCE_PACKAGES = List.of("org.hibernate.", "org.eclipse.persistence.",
            "org.apache.openjpa.", "org.datanucleus.");

    /** 요소만 담는 컬렉션인지(JDK 와 JPA 구현체의 것). 앱이 만든 컬렉션에는 쪽 번호 같은 속성이 있을 수 있다 */
    private static boolean isPlainCollection(Class<?> type) {
        return S2Util.isJdkClass(type) || PERSISTENCE_PACKAGES.stream().anyMatch(type.getName()::startsWith);
    }

    /**
     * 앱이 JDK 의 컬렉션·Map 구현체를 상속하며 더한 필드({@code Page extends ArrayList} 의 {@code total}). 요소는 JDK 클래스가 담으므로
     * 이 필드들만 따로 옮기면 된다. 추상 클래스({@code AbstractList})를 상속했으면 필드가 곧 요소를 담는 곳이라 옮기지 않는다.
     */
    private static final ClassValue<Field[]> ADDED_FIELDS = new ClassValue<>() {
        @Override
        protected Field[] computeValue(Class<?> type) {
            Class<?> jdkClass = type;
            while (!S2Util.isJdkClass(jdkClass)) {
                jdkClass = jdkClass.getSuperclass();
            }
            if (isPlainCollection(type) || jdkClass == Object.class || Modifier.isAbstract(jdkClass.getModifiers())) {
                return new Field[0];
            }
            return java.util.Arrays.stream(copyFields(type)).filter(field -> !S2Util.isJdkClass(field.getDeclaringClass()))
                    .toArray(Field[]::new);
        }
    };

    /** 더한 필드가 있는 컬렉션을 같은 클래스로 만들지 못했는지(기본 생성자가 없음 등) */
    private static boolean losesAddedFields(Class<?> sourceClass, Object copy) {
        return copy.getClass() != sourceClass && ADDED_FIELDS.get(sourceClass).length > 0;
    }

    /**
     * 기본 생성자로 새로 만들 수는 있지만 JDK 클래스에서 물려받은 값({@code SimpleEntry} 의 키, {@code AtomicInteger} 의 수)이 빠지는
     * 클래스인지. JDK 클래스의 필드는 모듈이 열려 있지 않아 옮길 수 없다
     */
    private static final ClassValue<Boolean> LOSES_JDK_STATE = new ClassValue<>() {
        @Override
        protected Boolean computeValue(Class<?> type) {
            if (java.util.Arrays.stream(type.getDeclaredConstructors()).noneMatch(constructor -> constructor.getParameterCount() == 0)) {
                return false; // 새로 만들지 못해 어차피 원본을 공유한다
            }
            Class<?> jdkClass = type.getSuperclass();
            while (!S2Util.isJdkClass(jdkClass)) {
                jdkClass = jdkClass.getSuperclass();
            }
            return copyFields(jdkClass).length > 0;
        }
    };

    /** 원본 공유 경고를 클래스마다 한 번만 남기기 위한 표시. ClassValue 라 클래스 언로드를 막지 않는다 */
    private static final ClassValue<java.util.concurrent.atomic.AtomicBoolean> SHARED_WARNED = new ClassValue<>() {
        @Override
        protected java.util.concurrent.atomic.AtomicBoolean computeValue(Class<?> type) {
            return new java.util.concurrent.atomic.AtomicBoolean();
        }
    };

    private static void warnShared(Class<?> type) {
        if (SHARED_WARNED.get(type).compareAndSet(false, true)) {
            boolean losesJdkState = LOSES_JDK_STATE.get(type);
            if (S2Util.isKorean()) {
                logger.warn("[S2Copier] {} 은(는) {} 깊은 복사에서 원본을 공유합니다.", type.getName(),
                        losesJdkState ? "JDK 클래스에서 물려받은 값을 옮길 수 없어" : "같은 종류로 새로 만들 수 없어");
            } else {
                logger.warn("[S2Copier] {} cannot be recreated{}; deep copy shares the original instance.", type.getName(),
                        losesJdkState ? " with the values it inherits from a JDK class" : "");
            }
        }
    }

    /** 만들 수 없어 원본을 공유하는 객체를 디버그 로그로 남긴다(불변 값 객체는 정상이므로 경고하지 않음) */
    private static void logShared(Class<?> type, Exception e) {
        if (logger.isDebugEnabled()) {
            logger.debug("[S2Copier] {} cannot be instantiated and is shared with the source: {}", type.getName(), e.toString());
        }
    }

    /**
     * Fields to copy for a class: instance fields of the class and its superclasses (subclass first, a
     * subclass field hides a superclass field of the same name), excluding static and synthetic fields and the ones
     * Hibernate adds when it enhances an entity. The fields are accessible where the module allows it.
     *
     * <p>
     * <b>[한국어 설명]</b>
     * </p>
     * 복사할 필드 목록입니다. 클래스와 상위 클래스의 인스턴스 필드(하위 클래스 먼저, 같은 이름이면 하위 클래스 필드가
     * 가림)이며 static·합성 필드와, Hibernate 가 엔티티를 강화하며 더한 필드(복제하면 원본의 영속 상태까지 옮겨져 복제본이
     * 저장되지 않음)는 제외합니다. 모듈이 허용하면 접근할 수 있게 열어 둡니다.
     */
    private static final ClassValue<Field[]> COPY_FIELDS = new ClassValue<>() {
        @Override
        protected Field[] computeValue(Class<?> type) {
            Map<String, Field> fields = new LinkedHashMap<>();
            for (Class<?> c = type; c != null && c != Object.class; c = c.getSuperclass()) {
                for (Field f : c.getDeclaredFields()) {
                    if (!Modifier.isStatic(f.getModifiers()) && !f.isSynthetic() && !f.getName().startsWith(S2Util.ENHANCED_PREFIX)
                            && fields.putIfAbsent(f.getName(), f) == null) {
                        f.trySetAccessible();
                    }
                }
            }
            return fields.values().toArray(new Field[0]);
        }
    };

    private static Field[] copyFields(Class<?> type) {
        return COPY_FIELDS.get(type);
    }

    /** 타입 변수로 선언한 필드({@code Base<T>} 의 {@code T id})에 하위 클래스가 정한 타입({@code Member extends Base<Long>} 이면 Long). 정하지 않은 것은 없음 */
    private static final ClassValue<Map<String, Class<?>>> BOUND_TYPES = new ClassValue<>() {
        @Override
        protected Map<String, Class<?>> computeValue(Class<?> type) {
            Map<Type, Type> bindings = new HashMap<>();
            for (Class<?> c = type; c != null; c = c.getSuperclass()) {
                if (c.getGenericSuperclass() instanceof ParameterizedType parent) {
                    var variables = c.getSuperclass().getTypeParameters();
                    for (int i = 0; i < variables.length; i++) {
                        bindings.put(variables[i], parent.getActualTypeArguments()[i]);
                    }
                }
            }
            Map<String, Class<?>> types = new HashMap<>();
            for (Field field : copyFields(type)) {
                Type declared = field.getGenericType();
                if (!(declared instanceof TypeVariable)) {
                    continue;
                }
                while (declared instanceof TypeVariable) {
                    declared = bindings.get(declared);
                }
                if ((declared instanceof ParameterizedType bound ? bound.getRawType() : declared) instanceof Class<?> actual) {
                    types.put(field.getName(), actual);
                }
            }
            return Map.copyOf(types);
        }
    };

    /**
     * JDK 프록시(Spring Data 의 인터페이스 프로젝션 등)의 속성 이름. 프록시에는 앱의 필드가 없어 인터페이스의 getter 로 찾는다. Spring 이 덧붙인
     * 인터페이스({@code TargetAware}, {@code Advised})는 앱의 속성이 아니라 뺀다.
     */
    private static final ClassValue<Set<String>> PROXY_PROPERTIES = new ClassValue<>() {
        @Override
        protected Set<String> computeValue(Class<?> type) {
            Set<String> names = new LinkedHashSet<>();
            for (Class<?> contract : type.getInterfaces()) {
                if (!contract.getName().startsWith("org.springframework.")) {
                    names.addAll(List.of(S2Util.getterProperties(contract)));
                }
            }
            return names;
        }
    };

    /**
     * 원본과 같은 종류의 빈 컬렉션. 정렬 기준(TreeSet·ConcurrentSkipListSet·PriorityQueue)은 유지하고, 그 밖은 원본 클래스의 기본 생성자,
     * 만들 수 없으면(List.of 같은 불변 컬렉션 등) List → ArrayList, Set → LinkedHashSet, 그 밖 → LinkedList.
     */
    private static java.util.Collection<Object> newCollectionLike(java.util.Collection<?> source) {
        if (ADDED_FIELDS.get(source.getClass()).length > 0) {
            java.util.Collection<Object> same = tryNewInstance(source.getClass(), java.util.Collection.class);
            if (same != null && (!(source instanceof SortedSet<?> sorted)
                    || java.util.Objects.equals(sorted.comparator(), ((SortedSet<?>) (Object) same).comparator()))) {
                return same;
            }
        }
        if (source instanceof java.util.concurrent.ConcurrentSkipListSet<?> sorted) {
            return new java.util.concurrent.ConcurrentSkipListSet<>(castComparator(sorted.comparator()));
        }
        if (source instanceof SortedSet<?> sorted) {
            return new TreeSet<>(castComparator(sorted.comparator()));
        }
        if (source instanceof java.util.PriorityQueue<?> queue) {
            return new java.util.PriorityQueue<>(Math.max(1, queue.size()), castComparator(queue.comparator()));
        }
        if (source instanceof java.util.concurrent.PriorityBlockingQueue<?> queue) {
            return new java.util.concurrent.PriorityBlockingQueue<>(Math.max(1, queue.size()), castComparator(queue.comparator()));
        }
        java.util.Collection<Object> same = tryNewInstance(source.getClass(), java.util.Collection.class);
        if (same != null) {
            return same;
        }
        if (source instanceof List) {
            return new ArrayList<>(source.size());
        }
        if (source instanceof Set) {
            return new LinkedHashSet<>(Math.max(16, (int) (source.size() / 0.75f) + 1));
        }
        return new LinkedList<>();
    }

    /**
     * 원본과 같은 종류의 빈 Map. 정렬 기준(TreeMap·ConcurrentSkipListMap)·키 타입(EnumMap)은 유지하고, 그 밖은 원본 클래스의 기본 생성자,
     * 만들 수 없으면 LinkedHashMap(순서 유지).
     */
    @SuppressWarnings({ "unchecked", "rawtypes" })
    private static Map<Object, Object> newMapLike(Map<?, ?> source) {
        if (ADDED_FIELDS.get(source.getClass()).length > 0) {
            Map<Object, Object> same = tryNewInstance(source.getClass(), Map.class);
            if (same != null && (!(source instanceof SortedMap<?, ?> sorted)
                    || java.util.Objects.equals(sorted.comparator(), ((SortedMap<?, ?>) (Object) same).comparator()))) {
                return same;
            }
        }
        if (source instanceof java.util.concurrent.ConcurrentNavigableMap<?, ?> sorted) {
            return new java.util.concurrent.ConcurrentSkipListMap<>(castComparator(sorted.comparator()));
        }
        if (source instanceof SortedMap<?, ?> sorted) {
            return new TreeMap<>(castComparator(sorted.comparator()));
        }
        if (source instanceof java.util.EnumMap enumMap) {
            Map<Object, Object> copied = new java.util.EnumMap(enumMap);
            copied.clear();
            return copied;
        }
        Map<Object, Object> same = tryNewInstance(source.getClass(), Map.class);
        return same != null ? same : new LinkedHashMap<>(Math.max(16, (int) (source.size() / 0.75f) + 1));
    }

    /**
     * 공개 기본 생성자가 있으면 새 인스턴스, 없거나 실패하면 null (JDK 내부 불변 컬렉션 등).
     * Hibernate 등 JPA 구현체의 컬렉션(PersistentBag 등)은 공개 기본 생성자가 있어도 세션·내용이 없는 껍데기라 쓰지 않는다(일반 컬렉션으로 복사).
     */
    @SuppressWarnings("unchecked")
    private static <T> T tryNewInstance(Class<?> type, Class<?> expected) {
        if (!S2Util.isJdkClass(type) && isPlainCollection(type)) {
            return null;
        }
        try {
            Constructor<?> constructor = type.getConstructor();
            if (!Modifier.isPublic(type.getModifiers()) || Modifier.isAbstract(type.getModifiers())) {
                return null;
            }
            Object instance = constructor.newInstance();
            return expected.isInstance(instance) ? (T) instance : null;
        } catch (ReflectiveOperationException | RuntimeException e) {
            return null;
        }
    }

    /**
     * 원본이 이 속성을 가졌는지. Map 은 키(경로 "a.b" 는 getValue 에 맡김), 객체는 필드·getter(get/is), 레코드·애너테이션은 인자 없는 메서드도.
     * 그 밖의 메서드({@code fullName()})는 {@code cancel()} 처럼 원본을 바꾸는 것과 구별할 수 없어, 이름을 직접 적은 경우에만 읽는다.
     *
     * @param mapped {@link #map} 으로 이름을 적은 속성인지. 아니면 대상 필드의 이름에서 온 것
     */
    private boolean sourceHasProperty(String name, boolean mapped) {
        // 경로("address.city")의 나머지는 getValue 가 판단한다. 첫 마디부터 없는 이름이면 대상의 값을 null 로 지우지 않는다
        int end = pathStart(name);
        String first = end > 0 ? name.substring(0, end) : name;
        if (source instanceof Map<?, ?> map) {
            return map.containsKey(name) || map.containsKey(first) || S2Util.getValue(map, name) != null;
        }
        Class<?> type = S2Cache.getRealClass(source);
        SourceNames names = SOURCE_NAMES.get(type);
        if (end == 0 || names.properties().contains(first)) {
            return true;
        }
        AtomicBoolean warned = names.methods().get(first);
        if (warned == null || mapped) {
            if (warned == null && mapped && isFirstCheck(type, "map", name)) {
                warnUnknownName(type, "map", name, similarName(first, names.properties()), false);
            }
            return warned != null;
        }
        if (warned.compareAndSet(false, true)) {
            if (S2Util.isKorean()) {
                logger.warn("[S2Copier] {}.{}() 은(는) getter 가 아니라 원본을 바꿀 수 있어 부르지 않습니다. 값을 복사하려면 map(\"{}\", \"{}\"),"
                        + " 이 안내를 끄려면 exclude(\"{}\") 를 쓰십시오.", type.getName(), name, name, name, name);
            } else {
                logger.warn("[S2Copier] {}.{}() is not a getter and may change the source, so it was not called. Use map(\"{}\", \"{}\")"
                        + " to copy its value, or exclude(\"{}\") to turn off this message.", type.getName(), name, name, name, name);
            }
        }
        return false;
    }

    /** 경로에서 첫 마디가 끝나는 곳({@code .} 이나 {@code [}). 경로가 아니면 -1 */
    private static int pathStart(String name) {
        for (int i = 0; i < name.length(); i++) {
            if (name.charAt(i) == '.' || name.charAt(i) == '[') {
                return i;
            }
        }
        return -1;
    }

    /**
     * 이름을 잘못 적어 아무 일도 하지 않는 설정을 알린다({@code exclude("passwrod")} 는 비밀번호를 그대로 복사한다). 여러 타입에 같이 쓰는
     * 공용 제외 목록도 있으므로, {@code exclude}·{@code deepOnly} 는 비슷한 이름의 속성이 있을 때만 알린다.
     *
     * @param targetClass 대상 클래스. Map 이면 null
     */
    private void warnUnknownNames(Class<?> targetClass) {
        if (excludedFields.isEmpty() && deepCopyFields.isEmpty() && (fieldMapping.isEmpty() || targetClass == null)) {
            return;
        }
        Class<?> sourceClass = S2Cache.getRealClass(source);
        Class<?> owner = targetClass == null ? sourceClass : targetClass;
        Set<String> targetNames = targetClass == null ? fieldMapping.keySet() : SOURCE_NAMES.get(targetClass).properties();
        Set<String> sourceNames = source instanceof Map ? Set.of() : SOURCE_NAMES.get(sourceClass).properties();
        excludedFields.forEach(name -> warnIfMisspelled(owner, "exclude", name, targetNames, sourceNames));
        deepCopyFields.forEach(name -> warnIfMisspelled(owner, "deepOnly", name, targetNames, sourceNames));
        if (targetClass != null) {
            fieldMapping.keySet().stream().filter(name -> !targetNames.contains(name) && isFirstCheck(targetClass, "map", name))
                    .forEach(name -> warnUnknownName(targetClass, "map", name, similarName(name, targetNames), pathStart(name) > 0));
        }
    }

    private void warnIfMisspelled(Class<?> owner, String setting, String name, Set<String> targetNames, Set<String> sourceNames) {
        if (name == null || targetNames.contains(name) || sourceNames.contains(name) || source instanceof Map<?, ?> map && map.containsKey(name)
                || !isFirstCheck(owner, setting, name)) {
            return;
        }
        int end = pathStart(name);
        String first = end > 0 ? name.substring(0, end) : name;
        boolean path = end > 0 && (targetNames.contains(first) || sourceNames.contains(first));
        String similar = similarName(name, targetNames);
        similar = similar == null ? similarName(name, sourceNames) : similar;
        if (path || similar != null) {
            warnUnknownName(owner, setting, name, similar, path);
        }
    }

    /**
     * 클래스마다 이미 살펴본 설정. 복사할 때마다 이름을 다시 비교하지 않고, 같은 경고를 되풀이하지 않게 한다. 이름이 계속 바뀌는 앱에서 끝없이
     * 쌓이지 않게 {@link #MAX_CHECKED_NAMES} 개까지만 살펴본다.
     */
    private static final ClassValue<Set<String>> CHECKED_NAMES = new ClassValue<>() {
        @Override
        protected Set<String> computeValue(Class<?> type) {
            return java.util.concurrent.ConcurrentHashMap.newKeySet();
        }
    };
    private static final int MAX_CHECKED_NAMES = 200;

    private static boolean isFirstCheck(Class<?> owner, String setting, String name) {
        Set<String> checked = CHECKED_NAMES.get(owner);
        String key = setting + ' ' + name;
        return !checked.contains(key) && checked.size() < MAX_CHECKED_NAMES && checked.add(key);
    }

    /**
     * @param similar 적으려던 것으로 보이는 이름. 없으면 null
     * @param path    필드 이름을 적을 자리에 경로({@code address.city})를 적었는지
     */
    private static void warnUnknownName(Class<?> owner, String setting, String name, String similar, boolean path) {
        if (S2Util.isKorean()) {
            logger.warn("[S2Copier] {} 에 적은 이름 \"{}\" 이(가) {} 에 없어 이 설정은 아무 일도 하지 않습니다.{}", setting, name, owner.getName(),
                    path ? " 경로가 아니라 필드 이름을 적으십시오."
                            : similar != null ? " \"" + similar + "\" 을(를) 잘못 적었는지 확인하십시오." : "");
        } else {
            logger.warn("[S2Copier] The name \"{}\" given to {} has no effect: {} has no such property.{}", name, setting, owner.getName(),
                    path ? " Use a field name, not a path." : similar != null ? " Did you mean \"" + similar + "\"?" : "");
        }
    }

    private static String similarName(String name, Set<String> names) {
        return names.stream().filter(candidate -> isMisspelled(name, candidate)).findFirst().orElse(null);
    }

    /**
     * 대소문자·밑줄만 다르거나, 한 글자를 빠뜨렸거나 더했거나 바꿨거나, 이웃한 두 글자의 순서를 바꾼 이름인지. 세 글자 이하({@code id},
     * {@code ip})와 번호({@code phone1}, {@code phone2})가 다른 것은 원래 다른 이름으로 본다.
     */
    private static boolean isMisspelled(String name, String actual) {
        String a = name.replace("_", "").toLowerCase(Locale.ROOT);
        String b = actual.replace("_", "").toLowerCase(Locale.ROOT);
        int shorter = Math.min(a.length(), b.length());
        int start = 0;
        while (start < shorter && a.charAt(start) == b.charAt(start)) {
            start++;
        }
        int tail = 0;
        while (tail < shorter - start && a.charAt(a.length() - 1 - tail) == b.charAt(b.length() - 1 - tail)) {
            tail++;
        }
        String left = a.substring(start, a.length() - tail);
        String right = b.substring(start, b.length() - tail);
        if (left.isEmpty() && right.isEmpty()) {
            return true;
        }
        if (shorter <= 3 || (left + right).chars().anyMatch(Character::isDigit)) {
            return false;
        }
        return left.length() <= 1 && right.length() <= 1
                || left.length() == 2 && right.length() == 2 && left.charAt(0) == right.charAt(1) && left.charAt(1) == right.charAt(0);
    }

    /**
     * 클래스에서 이름으로 읽을 수 있는 것.
     *
     * @param properties 속성 이름: 인스턴스 필드, 공개 getter(getX·isX 는 x 와 메서드 이름 그대로), 레코드·애너테이션의 공개 무인자 메서드
     * @param methods    속성이 아닌 공개 무인자 메서드와, 부르지 않았다고 알렸는지
     */
    private record SourceNames(Set<String> properties, Map<String, AtomicBoolean> methods) {
    }

    private static final ClassValue<SourceNames> SOURCE_NAMES = new ClassValue<>() {
        @Override
        protected SourceNames computeValue(Class<?> type) {
            // get 을 붙이지 않는 것이 관례인 타입: 인자 없는 메서드가 곧 값이다
            boolean bareNames = type.isRecord() || java.lang.annotation.Annotation.class.isAssignableFrom(type);
            Set<String> names = new HashSet<>();
            Map<String, AtomicBoolean> methods = new HashMap<>();
            for (Field f : copyFields(type)) {
                names.add(f.getName());
            }
            for (java.lang.reflect.Method m : type.getMethods()) {
                if (m.getParameterCount() != 0 || m.getReturnType() == void.class || Modifier.isStatic(m.getModifiers())) {
                    continue;
                }
                String n = m.getName();
                if (n.length() > 3 && n.startsWith("get") && !Character.isLowerCase(n.charAt(3))) {
                    names.add(n);
                    names.add(Character.toLowerCase(n.charAt(3)) + n.substring(4));
                } else if (n.length() > 2 && n.startsWith("is") && !Character.isLowerCase(n.charAt(2))) {
                    names.add(n);
                    names.add(Character.toLowerCase(n.charAt(2)) + n.substring(3));
                } else if (bareNames) {
                    names.add(n);
                } else {
                    methods.put(n, new AtomicBoolean());
                }
            }
            return new SourceNames(Set.copyOf(names), Map.copyOf(methods));
        }
    };

    /** 넣을 자리가 Optional 이 아니면 안의 값을 쓴다(비었으면 null). 필드는 그대로 두고 getter 만 Optional 로 감싼 속성이 있다 */
    private static Object unwrapOptional(Object value, Class<?> targetType) {
        while (value instanceof java.util.Optional<?> optional && !targetType.isInstance(value)) {
            value = optional.orElse(null);
        }
        return value;
    }

    /** 값 타입이 필드와 달라 쓰지 못했을 때 S2Util.cast 로 바꿔 다시 쓴다(변환할 수 없으면 false) */
    private static boolean setConverted(Object target, String fieldName, Class<?> fieldType, Object value) {
        if (value == null || fieldType.isInstance(value)) {
            return false;
        }
        Object converted;
        try {
            converted = S2Util.cast(value, fieldType);
        } catch (ClassCastException e) {
            return false;
        }
        return converted != null && S2Util.setValue(target, fieldName, null, converted);
    }

    /**
     * 레코드는 정식 생성자로 만든다: 구성요소마다 원본 값(매핑·제외·깊은 복사 적용), 없거나 변환할 수 없으면 null(기본형은 0·false).
     */
    private <T> T toRecord(Class<T> recordClass) {
        var components = recordClass.getRecordComponents();
        Class<?>[] types = new Class<?>[components.length];
        Object[] args = new Object[components.length];
        var visited = new IdentityHashMap<Object, Object>();
        warnUnknownNames(recordClass);
        for (int i = 0; i < components.length; i++) {
            String name = components[i].getName();
            Class<?> type = components[i].getType();
            types[i] = type;
            Object value = null;
            String sourceName = fieldMapping.getOrDefault(name, name);
            if (!excludedFields.contains(name) && sourceHasProperty(sourceName, fieldMapping.containsKey(name))) {
                value = unwrapOptional(S2Util.getValue(source, sourceName), type);
                try {
                    if (value != null && isDeep(sourceName, name)) {
                        value = deepCopyValue(value, type, visited, 0);
                    }
                } catch (S2PropertyAccessException | DepthExceededException e) {
                    throw e;
                } catch (Exception e) {
                    logSkipped(name, e);
                }
                if (value != null && !S2Cache.toWrapper(type).isInstance(value)) {
                    Exception failure = null;
                    try {
                        value = S2Util.cast(value, type);
                    } catch (ClassCastException e) {
                        value = null;
                        failure = e;
                    }
                    if (value == null) {
                        logSkipped(name, failure != null ? failure
                                : new IllegalArgumentException("the value cannot be converted to " + type.getName()));
                    }
                }
            }
            args[i] = value != null ? value : defaultValue(type);
        }
        try {
            Constructor<T> constructor = recordClass.getDeclaredConstructor(types);
            constructor.setAccessible(true);
            return constructor.newInstance(args);
        } catch (java.lang.reflect.InvocationTargetException e) {
            throw new S2RuntimeException("Record constructor of " + recordClass.getName() + " threw an exception"
                    + " (한국어: 레코드 생성자가 예외를 던짐)", e.getCause());
        } catch (ReflectiveOperationException e) {
            throw new S2RuntimeException("Failed to instantiate record " + recordClass.getName()
                    + " (한국어: 레코드 인스턴스 생성 실패)", e);
        }
    }

    private static Object defaultValue(Class<?> type) {
        if (!type.isPrimitive()) return null;
        if (type == boolean.class) return false;
        if (type == char.class) return '\0';
        if (type == long.class) return 0L;
        if (type == double.class) return 0d;
        if (type == float.class) return 0f;
        if (type == short.class) return (short) 0;
        if (type == byte.class) return (byte) 0;
        return 0;
    }

    /** 깊은 복사 깊이 초과 — 필드 단위 오류처럼 건너뛰지 않고 호출자에게 알린다(가이드 3-5) */
    private static final class DepthExceededException extends S2RuntimeException {
        private static final long serialVersionUID = 1L;

        DepthExceededException(String message) {
            super(message);
        }
    }

    /** 기본 생성자로 인스턴스를 만든다. public 이 아닌 생성자(예: JPA 엔티티의 protected 생성자)도 허용한다. */
    private static <T> T newInstance(Class<T> type) throws ReflectiveOperationException {
        Constructor<T> constructor = type.getDeclaredConstructor();
        if (!Modifier.isPublic(constructor.getModifiers()) || !Modifier.isPublic(type.getModifiers())) {
            constructor.setAccessible(true);
        }
        return constructor.newInstance();
    }

    @SuppressWarnings("unchecked")
    private static Comparator<Object> castComparator(Comparator<?> comparator) {
        return (Comparator<Object>) comparator;
    }

    /** 복사하지 못한 필드를 디버그 로그로 남긴다(복사는 계속 진행). */
    private static void logSkipped(String fieldName, Exception e) {
        if (logger.isDebugEnabled()) {
            logger.debug("[S2Copier] Field '{}' was not copied: {}", fieldName, e != null ? e.toString() : "no setter or field to write");
        }
    }

    /**
     * Internal helper method to determine if a class is a primitive wrapper.
     * <p>
     * Primitive wrappers (Integer, Long, Double, etc.) are immutable and don't need
     * to be deep copied; they can be safely returned as-is.
     * </p>
     *
     * @param cls The class to check | 확인할 클래스
     * @return true if the class is a primitive wrapper | 클래스가 원시 래퍼인 경우 true
     */
    private boolean isPrimitiveWrapper(Class<?> cls) {
        return cls == Integer.class ||
                cls == Long.class ||
                cls == Double.class ||
                cls == Float.class ||
                cls == Boolean.class ||
                cls == Byte.class ||
                cls == Short.class ||
                cls == Character.class;
    }
}
