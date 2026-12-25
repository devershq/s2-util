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
package io.github.devers2.s2util.core;

import java.lang.invoke.MethodHandle;
import java.lang.invoke.MethodHandles;
import java.lang.invoke.MethodType;
import java.lang.reflect.Constructor;
import java.lang.reflect.Executable;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import io.github.devers2.s2util.core.S2Cache.MethodHandleResolver.MethodKey;
import io.github.devers2.s2util.log.S2LogManager;
import io.github.devers2.s2util.log.S2Logger;

/**
 * {@link S2Cache.MethodHandleResolver} 의 탐색 구현: 클래스 계층을 따라 메서드·필드·생성자를 찾아 MethodHandle 을 만든다.
 * 캐시와 공개 이름(MethodKey·LookupType·상수)은 MethodHandleResolver 에 있다.
 */
final class MethodHandleLookup {

    // 로그 이름은 옮기기 전과 같게 S2Cache 로 둔다
    private static final S2Logger logger = S2LogManager.getLogger(S2Cache.class);

    private MethodHandleLookup() {
    }

    /**
     * Scans for a method based on the key.
     * Performs sequential searches: normal search, type-conversion-based search, and field-type-inference-based search.
     *
     * <p>
     * <b>[한국어 설명]</b>
     * </p>
     * 키 정보를 기반으로 메서드를 스캔합니다.
     * 일반 검색, 타입 변환 기반 검색, 필드 타입 추론 기반 검색을 순차적으로 수행합니다.
     *
     * @param key          Member identification info | 메서드 식별 정보
     * @param allowPrivate Whether to allow private access | private 메서드 접근 허용 여부
     * @return Resolved MethodHandle, or null if not found | 검색된 MethodHandle, 찾지 못한 경우 null 반환
     */
    static MethodHandle scanMethod(MethodKey key, boolean allowPrivate) {
        Class<?> clazz = key.targetClass();

        // 1. 일반적인 방식으로 메서드를 검색
        MethodHandle methodHandle = findMethodRecursive(key, allowPrivate);
        if (methodHandle != null)
            return methodHandle;

        // 2. 파라미터가 있는 경우 래퍼/기본 타입 변환 후 재시도
        if (key.paramTypes().length > 0) {
            methodHandle = findWithConvertedTypes(key, allowPrivate);
            if (methodHandle != null)
                return methodHandle;

            if ("<init>".equals(key.methodName())) {
                return findAcceptingConstructor(clazz, key.paramTypes());
            }
        }

        if (key.fieldName() != null && key.paramTypes().length == 1) {
            // 3. 값 타입의 상위 타입을 받는 세터(setTags(Collection), setPhone(CharSequence))를 찾는다. 못 찾으면 부르는 쪽이
            //    필드에 직접 써서 세터가 하는 일을 건너뛴다
            Class<?> valueType = key.paramTypes()[0];
            if (!allowPrivate) {
                methodHandle = findAcceptingSetter(key, valueType);
                if (methodHandle != null)
                    return methodHandle;
            }

            // 4. 세터(Setter)의 경우 필드 타입을 추론하여 검색을 시도
            Class<?> fieldType = findFieldTypeRecursive(clazz, key.fieldName());
            if (fieldType != null && fieldType != key.paramTypes()[0]) {
                MethodKey inferredKey = new MethodKey(clazz, key.methodName(), key.fieldName(),
                        new Class<?>[] { fieldType });
                methodHandle = findMethodRecursive(inferredKey, allowPrivate);
                if (methodHandle != null)
                    return methodHandle;

                // 값이 null 이면(값 타입을 모름) 필드 타입을 받는 세터를 찾는다
                if (!allowPrivate && valueType == Object.class) {
                    return findAcceptingSetter(key, fieldType);
                }
            }
        }

        return null;
    }

    /**
     * 이름이 같은 공개 세터 중 {@code valueType} 을 받는 것을 찾는다. 여럿이면 파라미터 타입이 가장 좁은 것(메서드 호출과 같은 기준),
     * 어느 쪽이 좁은지 정할 수 없으면 null.
     */
    private static MethodHandle findAcceptingSetter(MethodKey key, Class<?> valueType) {
        List<Method> setters = new ArrayList<>();
        for (Method method : key.targetClass().getMethods()) {
            if (method.getParameterCount() == 1 && method.getName().equals(key.methodName()) && !method.isBridge()
                    && !java.lang.reflect.Modifier.isStatic(method.getModifiers())
                    && isAssignable(method.getParameterTypes()[0], valueType)) {
                setters.add(method);
            }
        }
        Method setter = narrowest(setters);
        return setter == null ? null : createHandle(setter, key.targetClass(), false);
    }

    /** 인자 타입을 받는 공개 생성자를 {@link #findAcceptingSetter} 와 같은 기준으로 찾는다. null 인자는 타입을 몰라 Object 로 온다 */
    private static MethodHandle findAcceptingConstructor(Class<?> clazz, Class<?>[] argTypes) {
        List<Constructor<?>> constructors = new ArrayList<>();
        for (Constructor<?> constructor : clazz.getConstructors()) {
            Class<?>[] types = constructor.getParameterTypes();
            boolean accepted = types.length == argTypes.length;
            for (int i = 0; accepted && i < types.length; i++) {
                accepted = argTypes[i] == Object.class ? !types[i].isPrimitive() : isAssignable(types[i], argTypes[i]);
            }
            if (accepted) {
                constructors.add(constructor);
            }
        }
        Constructor<?> constructor = narrowest(constructors);
        return constructor == null ? null : createConstructor(clazz, constructor.getParameterTypes(), false);
    }

    /** 다른 것이 모두 자기 파라미터 타입을 받는(가장 좁은) 것. 정할 수 없으면 null */
    private static <E extends Executable> E narrowest(List<E> candidates) {
        for (E candidate : candidates) {
            Class<?>[] types = candidate.getParameterTypes();
            boolean narrowest = true;
            for (E other : candidates) {
                for (int i = 0; i < types.length; i++) {
                    narrowest &= isAssignable(other.getParameterTypes()[i], types[i]);
                }
            }
            if (narrowest) {
                return candidate;
            }
        }
        return null;
    }

    private static boolean isAssignable(Class<?> parameterType, Class<?> valueType) {
        return S2Cache.toWrapper(parameterType).isAssignableFrom(S2Cache.toWrapper(valueType));
    }

    /**
     * Recursively searches for a method up the class hierarchy.
     * Handles constructor requests if methodName is {@code "<init>"}, otherwise searches for matching declared methods.
     *
     * <p>
     * <b>[한국어 설명]</b>
     * </p>
     * 클래스 계층 구조를 올라가며 재귀적으로 메서드를 조회합니다.
     * 생성자 요청 시 생성자를 생성하며, 일반 메서드는 선언된 메서드에서 매칭되는 항목을 찾습니다.
     *
     * @param key          Member identification info | 메서드 식별 정보
     * @param allowPrivate Whether to allow private access | 프라이빗 접근 허용 여부
     * @return Resolved MethodHandle, or null if lookup fails | 검색된 MethodHandle, 검색 실패 시 null 반환
     */
    private static MethodHandle findMethodRecursive(MethodKey key, boolean allowPrivate) {
        Class<?> current = key.targetClass();

        if ("<init>".equals(key.methodName()))
            // 생성자 요청 처리
            return createConstructor(current, key.paramTypes(), allowPrivate);

        if (allowPrivate) {
            /*
             * [Private Access Mode] Private/Protected 를 포함한 모든 메서드를 찾는다.
             * getDeclaredMethod(): 해당 클래스에만 선언된 메서드만 탐색하므로 상위 클래스까지 검색한다.
             *
             * private/protected 메서드는 상속 계층에서 자동으로 검색되지 않으므로
             * getDeclaredMethod를 사용하여 부모 클래스 방향으로 수동 스캔을 수행한다.
             * 성공 시 즉시 반환하여 검색 효율을 높인다.
             */
            while (current != null && current != Object.class) {
                try {
                    Method method = current.getDeclaredMethod(key.methodName(), key.paramTypes());
                    return createHandle(method, current, allowPrivate);
                } catch (NoSuchMethodException e) {
                    // 해당 클래스에 없으면 상위 클래스로 이동하여 재시도함
                    current = current.getSuperclass();
                }
            }
            return null;
        } else {
            /*
             * [Public Only Mode - false] Public 메서드만 찾는다.
             * getMethod(): 해당 클래스 및 모든 상위 클래스와 인터페이스를 탐색한다.
             *
             * 실무 환경에서는 존재하는 메서드를 호출할 확률이 압도적으로 높다.
             * 따라서 루프를 통한 수동 검색보다 JVM 네이티브 레벨에서 최적화된 getMethod()를 호출하는 것이
             * 성공 케이스(Fast-Path)에서 훨씬 유리하다.
             * 실패 시 발생하는 예외 비용은 Optional.empty() 캐싱을 통해 최초 1회로 제한한다.
             * ※ 실패할 확률이 높은 상황에서는 getMethods() 를 사용하는 것이 좋을 수 있다.
             */
            try {
                Method method = current.getMethod(key.methodName(), key.paramTypes());
                return createHandle(method, current, allowPrivate);
            } catch (NoSuchMethodException e) {
                return null;
            }
        }
    }

    /**
     * Searches for a method considering autoboxing/unboxing between primitive and wrapper types.
     * Retries the search by converting types based on mapping rules.
     *
     * <p>
     * <b>[한국어 설명]</b>
     * </p>
     * 기본형(Primitive)과 래퍼(Wrapper) 타입 간의 오토박싱/언박싱을 고려하여 메서드를 검색합니다.
     * 오토박싱/언박싱 상황에 대응하기 위해 각 맵을 기준으로 타입을 변환하여 재검색합니다.
     *
     * @param key          Member identification info | 메서드 식별 정보
     * @param allowPrivate Whether to allow private access | 프라이빗 접근 허용 여부
     * @return Resolved MethodHandle, or null if lookup fails | 변환 후 검색된 MethodHandle, 실패 시 null 반환
     */
    private static MethodHandle findWithConvertedTypes(MethodKey key, boolean allowPrivate) {
        // 래퍼 타입을 기본 타입으로 변환하여 조회를 시도함
        Class<?>[] convertType = convertTypes(key.paramTypes(), S2Cache.WRAPPER_TO_PRIMITIVE_MAP);
        MethodHandle methodHandle = findMethodRecursive(
                new MethodKey(key.targetClass(), key.methodName(), key.fieldName(), convertType), allowPrivate);
        if (methodHandle != null)
            return methodHandle;

        // 기본 타입을 래퍼 타입으로 변환하여 조회를 시도함
        convertType = convertTypes(key.paramTypes(), S2Cache.PRIMITIVE_TO_WRAPPER_MAP);
        return findMethodRecursive(new MethodKey(key.targetClass(), key.methodName(), key.fieldName(), convertType),
                allowPrivate);
    }

    /**
     * Converts an array of types to their corresponding counterparts defined in the map.
     * Keeps the original type if no mapping is found.
     *
     * <p>
     * <b>[한국어 설명]</b>
     * </p>
     * 주어진 타입 배열을 맵에 정의된 대응 타입으로 변환합니다.
     * 대응하는 타입이 맵에 없는 경우 원본 타입을 유지합니다.
     *
     * @param original Original array of class types | 원본 클래스 타입 배열
     * @param map      Mapping rules | 변환 규칙을 담은 맵
     * @return Converted array of class types | 변환이 완료된 클래스 타입 배열
     */
    private static Class<?>[] convertTypes(Class<?>[] original, Map<Class<?>, Class<?>> map) {
        Class<?>[] converted = new Class<?>[original.length];
        for (int i = 0; i < original.length; i++) {
            // 맵에서 변환 대상을 찾고 없으면 기존 타입 그대로 유지함
            converted[i] = map.getOrDefault(original[i], original[i]);
        }
        return converted;
    }

    /**
     * Traversing the class hierarchy to find the type of a specific field.
     *
     * <p>
     * <b>[한국어 설명]</b>
     * </p>
     * 클래스 계층 구조를 순회하며 특정 필드의 타입을 찾습니다.
     *
     * @param clazz     Target class | 대상 클래스
     * @param fieldName Field name | 필드 이름
     * @return Field type, or null if not found | 찾은 필드의 Class 타입, 없으면 null 반환
     */
    private static Class<?> findFieldTypeRecursive(Class<?> clazz, String fieldName) {
        Class<?> current = clazz;
        while (current != null && current != Object.class) {
            try {
                return current.getDeclaredField(fieldName).getType();
            } catch (NoSuchFieldException e) {
                current = current.getSuperclass();
            }
        }
        return null;
    }

    /**
     * Scans for a field by traversing the class hierarchy.
     *
     * <p>
     * <b>[한국어 설명]</b>
     * </p>
     * 클래스 계층 구조를 순회하며 조건에 맞는 필드를 스캔합니다.
     * 이름이 일치하는 필드를 찾을 때까지 상위 클래스로 올라가며 검색을 수행합니다.
     *
     * @param key Field identification info | 필드 식별 정보
     * @return MethodHandle for the field (getter), or null if not found | 검색된 MethodHandle(Getter), 찾지 못한 경우 null 반환
     */
    static MethodHandle scanField(MethodKey key) {
        Class<?> current = key.targetClass();

        // Object 클래스에 도달할 때까지 필드 조회를 반복
        while (current != null && current != Object.class) {
            try {
                Field f = current.getDeclaredField(key.methodName());
                return createFieldHandle(f, current);
            } catch (NoSuchFieldException e) {
                // 현재 클래스에 없으면 부모 클래스로 이동
                current = current.getSuperclass();
            }
        }
        return null;
    }

    /**
     * Finds an instance field (not static, not final) by traversing the class hierarchy and returns a
     * write handle {@code (target, value)}.
     *
     * <p>
     * <b>[한국어 설명]</b>
     * </p>
     * 클래스 계층을 따라 인스턴스 필드(static·final 제외)를 찾아 쓰기 핸들 {@code (대상, 값)}을 반환합니다.
     *
     * @param key Field identification info (methodName is the field name) | 필드 식별 정보(methodName 이 필드명)
     * @return Setter MethodHandle for the field, or null if not found or not writable | 필드 쓰기 핸들, 없거나 쓸 수 없으면 null
     */
    static MethodHandle scanFieldSetter(MethodKey key) {
        for (Class<?> current = key.targetClass(); current != null && current != Object.class; current = current
                .getSuperclass()) {
            Field f;
            try {
                f = current.getDeclaredField(key.methodName());
            } catch (NoSuchFieldException e) {
                continue;
            }
            int modifiers = f.getModifiers();
            if (java.lang.reflect.Modifier.isStatic(modifiers) || java.lang.reflect.Modifier.isFinal(modifiers)) {
                return null;
            }
            try {
                if (isPublicMember(modifiers, current)) {
                    // 읽기(createFieldHandle)와 같이, 열리지 않은 모듈의 공개 필드도 쓸 수 있다
                    return MethodHandles.publicLookup().unreflectSetter(f);
                }
            } catch (IllegalAccessException e) {
                // 아래에서 다시 시도
            }
            try {
                f.setAccessible(true);
                return MethodHandles.privateLookupIn(current, MethodHandles.lookup()).unreflectSetter(f);
            } catch (Exception e) {
                return null;
            }
        }
        return null;
    }

    /**
     * Creates a MethodHandle from a Method object.
     * Enables accessibility and performs lookup based on privacy settings.
     *
     * <p>
     * <b>[한국어 설명]</b>
     * </p>
     * Method 객체를 이용해 MethodHandle을 생성합니다.
     * 접근 권한을 활성화한 후, 설정에 따라 일반 또는 프라이빗 Lookup을 수행합니다.
     *
     * @param method       Target method object | 대상 메서드 객체
     * @param clazz        Target class | 대상 클래스
     * @param allowPrivate Whether to allow private access | 프라이빗 접근 허용 여부
     * @return Created MethodHandle, or null if creation fails | 생성된 MethodHandle, 실패 시 null 반환
     */
    private static MethodHandle createHandle(Method method, Class<?> clazz, boolean allowPrivate) {
        // 공개 클래스의 공개 메서드는 접근 권한을 바꾸지 않고 만든다 — JDK 클래스(String.length, BigDecimal.scale 등)는
        // 모듈이 열려 있지 않아 privateLookupIn·setAccessible 이 막힌다
        if (isPublicMember(method.getModifiers(), method.getDeclaringClass())) {
            try {
                return MethodHandles.publicLookup().unreflect(method);
            } catch (IllegalAccessException e) {
                // 내보내지 않은 패키지 등 — 아래에서 다시 시도
            }
        }
        try {
            // 리플렉션 접근 권한을 강제로 허용함
            method.setAccessible(true);
            var lookup = allowPrivate ? MethodHandles.privateLookupIn(clazz, MethodHandles.lookup())
                    : MethodHandles.lookup();
            return lookup.unreflect(method);
        } catch (Exception e) {
            // JDK 의 비공개 구현체(Map.Entry·Path 등)는 메서드를 선언한 공개 상위 타입으로 부를 수 있다
            MethodHandle inherited = findInPublicSupertype(method.getDeclaringClass(), method);
            if (inherited == null) {
                warnInaccessible(clazz, method.getName(), e);
            }
            return inherited;
        }
    }

    /** {@code type} 의 상위 클래스·인터페이스 가운데 같은 메서드를 가진 공개 타입에서 핸들을 만든다. 없으면 null. */
    private static MethodHandle findInPublicSupertype(Class<?> type, Method method) {
        if (type == null || java.lang.reflect.Modifier.isStatic(method.getModifiers())) {
            return null;
        }
        if (java.lang.reflect.Modifier.isPublic(type.getModifiers())) {
            try {
                return MethodHandles.publicLookup().unreflect(type.getMethod(method.getName(), method.getParameterTypes()));
            } catch (NoSuchMethodException | IllegalAccessException e) {
                // 이 타입에는 없거나 내보내지 않은 패키지 — 더 위에서 찾는다
            }
        }
        for (Class<?> parent : type.getInterfaces()) {
            MethodHandle handle = findInPublicSupertype(parent, method);
            if (handle != null) {
                return handle;
            }
        }
        return findInPublicSupertype(type.getSuperclass(), method);
    }

    /**
     * 공개 클래스의 공개 멤버인지. 바깥 클래스는 보지 않는다(getEnclosingClass 는 다른 로더로 다시 로드한 클래스에서
     * IllegalAccessError 를 낼 수 있음) — 바깥이 비공개면 publicLookup 이 IllegalAccessException 을 내고 기존 방식으로 다시 시도한다.
     */
    private static boolean isPublicMember(int memberModifiers, Class<?> declaringClass) {
        return java.lang.reflect.Modifier.isPublic(memberModifiers)
                && java.lang.reflect.Modifier.isPublic(declaringClass.getModifiers());
    }

    /** 멤버는 있지만 접근할 수 없을 때(열리지 않은 모듈 등) 알린다 — 결과가 빈 값으로 캐시되어 키마다 한 번만 기록됨 */
    private static void warnInaccessible(Class<?> clazz, String member, Exception e) {
        if (S2Util.isKorean()) {
            logger.warn("[S2Cache] {}.{} 에 접근할 수 없어 없는 것으로 처리합니다(모듈이 열려 있지 않으면 opens 가 필요): {}",
                    clazz.getName(), member, e.toString());
        } else {
            logger.warn("[S2Cache] Cannot access {}.{}; treating it as absent (open the module/package if needed): {}",
                    clazz.getName(), member, e.toString());
        }
    }

    /**
     * Creates a MethodHandle for a getter from a Field object.
     * Returns a handle that can read the field's value even with private access.
     *
     * <p>
     * <b>[한국어 설명]</b>
     * </p>
     * Field 객체를 이용해 Getter 목적의 MethodHandle을 생성합니다.
     * 프라이빗 조회를 통해 대상 필드의 값을 읽을 수 있는 핸들을 반환합니다.
     *
     * @param f     Target field object | 대상 필드 객체
     * @param clazz Target class | 대상 클래스
     * @return Getter MethodHandle, or null if creation fails | 필드 Getter 핸들, 실패 시 null 반환
     */
    private static MethodHandle createFieldHandle(Field f, Class<?> clazz) {
        if (isPublicMember(f.getModifiers(), f.getDeclaringClass())) {
            try {
                return MethodHandles.publicLookup().unreflectGetter(f);
            } catch (IllegalAccessException e) {
                // 아래에서 다시 시도
            }
        }
        try {
            // 필드 접근 권한을 강제로 허용함
            f.setAccessible(true);
            return MethodHandles.privateLookupIn(clazz, MethodHandles.lookup()).unreflectGetter(f);
        } catch (Exception e) {
            warnInaccessible(clazz, f.getName(), e);
            return null;
        }
    }

    /**
     * Creates a MethodHandle for a class constructor.
     * Constructs the method type based on parameter types and performs lookup.
     *
     * <p>
     * <b>[한국어 설명]</b>
     * </p>
     * 클래스 생성자에 접근하는 MethodHandle을 생성합니다.
     * 파라미터 타입을 기반으로 생성자 시그니처를 구성하고 적절한 Lookup을 시도합니다.
     *
     * @param clazz Target class | 대상 클래스
     * @param pts   Constructor parameter types | 생성자 파라미터 타입 배열
     * @param priv  Whether to allow private access | 프라이빗 접근 허용 여부
     * @return Constructor MethodHandle, or null if creation fails | 생성자 MethodHandle, 실패 시 null 반환
     */
    private static MethodHandle createConstructor(Class<?> clazz, Class<?>[] pts, boolean priv) {
        try {
            // 생성자는 반환 타입을 void로 지정하여 타입을 구성함
            var type = MethodType.methodType(void.class, pts);
            var lookup = priv ? MethodHandles.privateLookupIn(clazz, MethodHandles.lookup())
                    : MethodHandles.lookup();
            return lookup.findConstructor(clazz, type);
        } catch (Exception e) {
            // 생성자를 찾지 못한 경우 null을 반환함
            return null;
        }
    }
}
