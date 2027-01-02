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

import java.lang.invoke.MethodHandle;
import java.lang.reflect.Field;
import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Method;
import java.math.BigDecimal;
import java.math.MathContext;
import java.math.RoundingMode;
import java.util.Arrays;
import java.util.Collection;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;

import io.github.devers2.s2util.core.S2Cache.MethodHandleResolver;
import io.github.devers2.s2util.core.S2Cache.MethodHandleResolver.LookupType;
import io.github.devers2.s2util.core.S2Cache.MethodHandleResolver.MethodKey;
import io.github.devers2.s2util.exception.S2PropertyAccessException;
import io.github.devers2.s2util.log.S2LogManager;
import io.github.devers2.s2util.log.S2Logger;

/**
 * Core utility class for the S2Util library, providing object manipulation.
 * <p>
 * This class serves as the central hub for dynamic data access, intelligent type conversion,
 * and object graph traversal. How to reach a property is looked up once per class and reused,
 * so repeated access does not search for the method again.
 * </p>
 *
 * <p>
 * <b>[한국어 설명]</b>
 * </p>
 * S2Util 라이브러리의 핵심 유틸리티 클래스입니다.
 * <p>
 * 동적 데이터 접근, 지능형 타입 변환, 객체 그래프 탐색 등 프레임워크 전반의 핵심 기능을 제공합니다.
 * 속성에 접근하는 방법은 클래스마다 한 번 찾아 다시 쓰므로, 반복해서 접근해도 메서드를 다시 찾지 않습니다.
 * </p>
 *
 * <h3>Technical Excellence (기술적 장점)</h3>
 * <ul>
 * <li><b>MethodHandle-Based Execution:</b> Internally utilizes a cached {@link java.lang.invoke.MethodHandle}.
 * One access takes tens of nanoseconds; in a loop that runs millions of times, call the getter itself.</li>
 * <li><b>Intelligent Traversal:</b> Supports both Dot Notation (e.g., {@code user.addr.zip}) and
 * Bracket Notation (e.g., {@code users[0].id}) for complex object graph navigation.</li>
 * <li><b>JPA/Hibernate Compatibility:</b> Automatically detects proxy objects to ensure that
 * updates are reflected in the persistence context (enabling <b>Dirty Checking</b>).</li>
 * <li><b>Type Safe Adaptability:</b> Provides a sophisticated {@code cast()} mechanism that handles
 * primitives, wrappers, and string-to-number conversions with fail-safe defaults.</li>
 * </ul>
 *
 * @author devers2
 * @version 1.5
 * @since 1.0
 * @see S2Cache
 * @see java.lang.invoke.MethodHandle
 */
public class S2Util {

    private static final S2Logger logger = S2LogManager.getLogger(S2Util.class);

    private S2Util() {
        // Prevent instantiation
    }

    /**
     * Checks if the given locale is Korean.
     * <p>
     * If the locale is {@code null}, it is treated as Korean by default.
     * </p>
     *
     * <p>
     * <b>[한국어 설명]</b>
     * </p>
     * 현재 로케일이 한국어인지 확인하는 메서드입니다.
     * <p>
     * 로케일 정보가 {@code null}인 경우에도 한국어로 간주합니다.
     * </p>
     *
     * @param locale The locale to check | 확인할 로케일
     * @return {@code true} if Korean or null, {@code false} otherwise | 한국어이거나 null이면 true, 아니면 false
     */
    public static boolean isKorean(Locale locale) {
        return locale == null || Locale.KOREAN.getLanguage().equals(locale.getLanguage());
    }

    /**
     * Checks if the given locale is Korean.
     * <p>
     * If the locale is {@code null}, it is treated as Korean by default.
     * </p>
     *
     * <p>
     * <b>[한국어 설명]</b>
     * </p>
     * 현재 로케일이 한국어인지 확인하는 메서드입니다.
     * <p>
     * 로케일 정보가 {@code null}인 경우에도 한국어로 간주합니다.
     * </p>
     *
     * @return {@code true} if Korean, {@code false} otherwise | 한국어이면 true, 아니면 false
     */
    public static boolean isKorean() {
        return isKorean(Locale.getDefault());
    }

    /**
     * Extracts a value from the target object based on the given field name or path.
     * <p>
     * Instead of traditional reflection, this method uses cached {@link java.lang.invoke.MethodHandle}s
     * for near-native lookup performance. It intelligently handles various object types:
     * </p>
     *
     * <h3>Supported Access Patterns</h3>
     * <ul>
     * <li><b>Map/List/Array:</b> Key-based or Index-based lookup.</li>
     * <li><b>Nested Path:</b> {@code "user.address.street"} style navigation.</li>
     * <li><b>Bracket Notation:</b> {@code "items[0].name"} style navigation; for a {@code Map} the brackets hold the key, which
     * may contain dots: {@code "settings[mail.host]"}.</li>
     * <li><b>Java Records:</b> Automatic detection of record components.</li>
     * <li><b>JPA Proxies:</b> Transparent handling of lazy-loading proxies.</li>
     * </ul>
     *
     * <p>
     * <b>[한국어 설명]</b>
     * </p>
     * 대상 객체(object)에서 필드명(fieldName) 또는 경로에 해당하는 값을 추출합니다.
     * <p>
     * 표준 리플렉션 대신 캐싱된 {@link java.lang.invoke.MethodHandle}을 사용하여 네이티브 호출에 근접한 성능을 제공합니다.
     * 단순 필드뿐만 아니라 중첩 경로 및 특수 객체 타입을 지능적으로 처리합니다.
     * </p>
     *
     * <h3>지원 패턴</h3>
     * <ul>
     * <li><b>Map/List/Array:</b> Key 조회, 인덱스 조회 및 수정</li>
     * <li><b>DTO/VO:</b> Getter/Setter 메서드를 우선 호출하며, 없을 경우 필드에 직접 접근. (상속된 필드 포함)</li>
     * <li><b>Java Record:</b> Record 특유의 컴포넌트 메서드(필드명과 동일한 메서드) 자동 인식</li>
     * <li><b>JPA/Hibernate 프록시:</b> 프록시 객체를 감지하여 가상 메서드가 아닌 실제 엔티티의 로직을 타도록 처리 (Dirty Checking 보장)</li>
     * <li><b>Optional:</b> 값이 Optional로 감싸져 있는 경우 자동으로 언래핑(Unwrapping)하여 탐색</li>
     * <li><b>중첩 경로:</b> user.address.street와 같이 점(.)으로 연결된 모든 깊이의 객체 그래프 탐색</li>
     * <li><b>인덱스 지원:</b> users[0].name 또는 matrix[1][2]와 같은 대괄호([]) 문법 지원. Map 이면 괄호 안은 키이며 점이 들어도 됨:
     * settings[mail.host]</li>
     * </ul>
     *
     * @param <T>       The type of the target object | 대상 객체의 타입
     * @param <F>       The type of the field identifier (String or Number) | 필드 식별자 타입 (문자열 또는 숫자)
     * @param <R>       The expected return type | 예상되는 반환 타입
     * @param target    The object to query (Map, List, VO, Record, etc.) | 조회 대상 객체 (Map, List, VO, Record 등)
     * @param fieldName Field identifier or navigation path | 필드 식별자 또는 탐색 경로
     * @return The value as stored (an empty or blank string and an empty collection are returned unchanged; check with
     *         {@link #isEmpty(Object)}), or {@code null} if not found | 저장된 값 그대로 (빈·공백 문자열과 빈 컬렉션도 그대로이므로
     *         빈 값 여부는 {@link #isEmpty(Object)} 로 판단), 찾지 못하면 null
     * @throws S2PropertyAccessException if the getter itself throws (a missing property is not an error) | getter 자체가 예외를 던질 때 (속성이 없는 것은 오류가 아님)
     */
    @SuppressWarnings("null")
    public static <T, F, R> R getValue(T target, F fieldName) {
        return getValue(target, fieldName, null, null, false);
    }

    /**
     * Extracts a value and casts it to the specified class.
     *
     * <p>
     * <b>[한국어 설명]</b>
     * </p>
     * 대상 객체(object)에서 필드명(fieldName)에 해당하는 값을 추출하고 지정된 타입으로 형변환합니다.
     *
     * <h3>지원 패턴</h3>
     * <ul>
     * <li><b>Map/List/Array:</b> Key 조회, 인덱스 조회 및 수정</li>
     * <li><b>DTO/VO:</b> Getter/Setter 메서드를 우선 호출하며, 없을 경우 필드에 직접 접근. (상속된 필드 포함)</li>
     * <li><b>Java Record:</b> Record 특유의 컴포넌트 메서드(필드명과 동일한 메서드) 자동 인식</li>
     * <li><b>JPA/Hibernate 프록시:</b> 프록시 객체를 감지하여 가상 메서드가 아닌 실제 엔티티의 로직을 타도록 처리 (Dirty Checking 보장)</li>
     * <li><b>Optional:</b> 값이 Optional로 감싸져 있는 경우 자동으로 언래핑(Unwrapping)하여 탐색</li>
     * <li><b>중첩 경로:</b> user.address.street와 같이 점(.)으로 연결된 모든 깊이의 객체 그래프 탐색</li>
     * <li><b>인덱스 지원:</b> users[0].name 또는 matrix[1][2]와 같은 대괄호([]) 문법 지원. Map 이면 괄호 안은 키이며 점이 들어도 됨:
     * settings[mail.host]</li>
     * </ul>
     *
     * @param <T>       The type of the target object | 대상 객체의 타입
     * @param <F>       The type of the field identifier | 필드 식별자 타입
     * @param <R>       The expected return type | 예상되는 반환 타입
     * @param target    The object to query | 조회 대상 객체
     * @param fieldName Field identifier or navigation path | 필드 식별자 또는 탐색 경로
     * @param castClass The Class to cast to (no casting if {@code null}) | 형변환할 클래스 (null이면 형변환하지 않음)
     * @return The extracted value converted to {@code castClass} (an empty value is not replaced), or {@code null} if not
     *         found or not convertible | castClass 로 변환한 값 (빈 값을 바꾸지 않음), 찾지 못하거나 변환할 수 없으면 null
     * @throws S2PropertyAccessException if the getter itself throws (a missing property is not an error) | getter 자체가 예외를 던질 때 (속성이 없는 것은 오류가 아님)
     * @throws ClassCastException if there is no conversion to {@code castClass} (such as text for {@code LocalDate}) | castClass 로 바꾸는 방법이 없는 타입일 때 (예: 문자열을 {@code LocalDate} 로)
     */
    @SuppressWarnings("null")
    public static <T, F, R> R getValue(T target, F fieldName, Class<R> castClass) {
        return getValue(target, fieldName, castClass, null, false);
    }

    /**
     * Extracts a value and returns a default value if it is {@code null}, empty (blank string, empty collection/array/map),
     * cannot be found, or cannot be converted to the default value's type.
     *
     * <h3>Supported Access Patterns</h3>
     * <ul>
     * <li><b>Map/List/Array:</b> Key-based or Index-based lookup.</li>
     * <li><b>Nested Path:</b> {@code "user.address.street"} style navigation.</li>
     * <li><b>Bracket Notation:</b> {@code "items[0].name"} style navigation; for a {@code Map} the brackets hold the key, which
     * may contain dots: {@code "settings[mail.host]"}.</li>
     * <li><b>Java Records:</b> Automatic detection of record components.</li>
     * <li><b>JPA Proxies:</b> Transparent handling of lazy-loading proxies.</li>
     * </ul>
     *
     * <p>
     * <b>[한국어 설명]</b>
     * </p>
     * 대상 객체(object)에서 필드명(fieldName)에 해당하는 값을 추출하며, {@code null}·빈 값(공백 문자열, 빈 컬렉션·배열·맵)이거나, 찾을 수 없거나, 기본값 타입으로 변환할 수 없으면 기본값을 반환합니다.
     *
     * @param <T>          The type of the target object | 대상 객체의 타입
     * @param <F>          The type of the field identifier | 필드 식별자 타입
     * @param <R>          The expected return type | 예상되는 반환 타입
     * @param target       The object to query | 조회 대상 객체
     * @param fieldName    Field identifier or navigation path | 필드 식별자 또는 탐색 경로
     * @param defaultValue Default value to return if the value is null, empty, missing or not convertible | 값이 null·빈 값이거나 없거나 변환할 수 없을 때 반환할 기본값
     * @return Extracted value or default value | 추출된 값 또는 기본값
     * @throws S2PropertyAccessException if the getter itself throws (a missing property is not an error) | getter 자체가 예외를 던질 때 (속성이 없는 것은 오류가 아님)
     */
    @SuppressWarnings("null")
    public static <T, F, R> R getValue(T target, F fieldName, R defaultValue) {
        return getValue(target, fieldName, null, defaultValue, true);
    }

    /**
     * 공통 구현. {@code emptyAsDefault} 가 true(기본값을 준 호출)면 빈 값(공백 문자열·빈 컬렉션 등)도 기본값으로 바꾸고,
     * false(기본값 없는 호출)면 저장된 값 그대로 돌려준다(변환 실패·없음만 null).
     */
    @SuppressWarnings({ "null" })
    private static <T, F, R> R getValue(T target, F fieldName, Class<R> castClass, R defaultValue, boolean emptyAsDefault) {
        if (target == null || fieldName == null) {
            return defaultValue;
        }

        Object value = null;
        boolean nestedPathResolved = false;
        try {
            boolean isStringField = fieldName instanceof String;
            String fieldNameStr = isStringField ? (String) fieldName : String.valueOf(fieldName);

            // 평면 Map 의 리터럴 키("address.zip", "items[0].name"): 경로의 첫 마디("address")가 Map 에 없을 때만 그대로 사용
            // (첫 마디가 있으면 중첩 경로가 우선 — 정상적인 null 리프값이 같은 이름의 리터럴 키로 바뀌지 않도록)
            if (isStringField && target instanceof Map<?, ?> flatMap && isFlatMapLiteralKey(flatMap, fieldNameStr)
                    && containsKey(flatMap, fieldNameStr)) {
                value = flatMap.get(fieldNameStr);
                nestedPathResolved = true;
            }

            // 0. Dot Notation (Nested Access) & Bracket Notation ([0]) 처리
            else if (isStringField) {
                // 1. Bracket Notation 정규화 (S2StringUtil.replaceAll 유지)
                if (fieldNameStr.indexOf('[') > -1) {
                    fieldNameStr = normalizeBrackets(fieldNameStr);

                    // ".0" -> "0" 처리 (startsWith 대신 charAt으로 미세 최적화)
                    if (!fieldNameStr.isEmpty() && fieldNameStr.charAt(0) == '.') {
                        fieldNameStr = fieldNameStr.substring(1);
                    }
                }

                // 2. 중첩 경로 처리 (Split 제거 및 Single-pass 탐색)
                int dotIndex = nextDot(fieldNameStr, 0);
                if (dotIndex > -1) {
                    nestedPathResolved = true;
                    Object current = target;
                    int start = 0;

                    // 점(.)을 기준으로 모든 파트를 순회하며 getValue 호출
                    while (true) {
                        if (current == null)
                            return defaultValue;

                        // 현재 파트 추출 (다음 점이 있으면 그 전까지, 없으면 끝까지)
                        String part = (dotIndex > -1)
                                ? fieldNameStr.substring(start, dotIndex)
                                : fieldNameStr.substring(start);

                        try {
                            // 중간 마디는 그대로 읽고, 빈 값 처리는 마지막 값에서만 한다
                            current = getValue(current, part, null, null, false);
                        } catch (S2PropertyAccessException e) {
                            // 실패한 마디가 아니라 요청한 전체 경로("address.zip")와 시작 객체 클래스로 다시 알린다
                            throw new S2PropertyAccessException(String.valueOf(fieldName), target.getClass(), e.getCause());
                        }

                        // 더 이상 진행할 점(.)이 없으면 루프 종료
                        if (dotIndex == -1)
                            break;

                        // 다음 탐색 위치 업데이트
                        start = dotIndex + 1;
                        dotIndex = nextDot(fieldNameStr, start);
                    }

                    // 모든 경로를 탐색한 최종 결과 할당
                    value = current;
                }
            }

            // 위에서 처리되지 않은 경우 (Dot 없음). nestedPathResolved가 true라면 중첩 경로 탐색이
            // 끝까지 실행된 것이므로, 그 결과가 정상적으로 null이더라도 원본 dotted 문자열을 리터럴
            // 필드명으로 재해석하지 않는다 | If nestedPathResolved is true, the nested-path walk already
            // ran to completion — even a legitimately-null result must not fall through to being
            // reinterpreted as a literal (dotted) field name.
            if (!nestedPathResolved && value == null) {
                // 1. Optional 처리: 값이 존재하면 언래핑하여 재귀적으로 탐색함
                Object currentTarget = target;
                while (currentTarget instanceof Optional<?> opt) {
                    if (opt.isEmpty()) {
                        return defaultValue;
                    }
                    currentTarget = opt.get();
                }

                final Object finalTarget = currentTarget;

                // 괄호에 적은 Map 의 키(byCode[A1])
                BracketedKey bracketed = isStringField ? bracketedKey(finalTarget, fieldNameStr) : null;
                if (bracketed != null) {
                    value = readEntry(bracketed.map(), bracketed.key(), bracketed.key());
                }
                // 2. Map 처리: S2Cache에 사전 정의된 MAP_GET_KEY를 사용하여 하이패스(getFastHandle)를 태운다.
                else if (finalTarget instanceof Map<?, ?> mapTarget) {
                    value = readEntry(mapTarget, fieldName, fieldNameStr);
                }
                // 3. List Index 처리: fieldName이 Number이거나, 숫자형 문자열인 경우 처리(범위 밖이면 null)
                else if (finalTarget instanceof List<?> list) {
                    if (isSizeName(fieldName)) {
                        value = list.size();
                    } else {
                        int index = toIndex(isStringField ? fieldNameStr : fieldName);
                        if (index >= 0) {
                            value = index < list.size() ? list.get(index) : null;
                        } else if (!isJdkClass(list.getClass())) {
                            // 목록을 상속한 객체(쪽 정보를 담은 Page extends ArrayList)의 속성
                            value = readProperty(list, fieldNameStr);
                        }
                    }
                }
                // 4. Collection Size 처리
                else if (finalTarget instanceof Collection<?> collection && isSizeName(fieldName)) {
                    value = collection.size();
                }
                // 5. Array 처리
                else if (finalTarget.getClass().isArray()) {
                    if (fieldName instanceof String s && ("length".equals(s) || "size".equals(s))) {
                        value = java.lang.reflect.Array.getLength(finalTarget);
                    } else {
                        int index = toIndex(isStringField ? fieldNameStr : fieldName);
                        value = index >= 0 && index < java.lang.reflect.Array.getLength(finalTarget)
                                ? java.lang.reflect.Array.get(finalTarget, index)
                                : null;
                    }
                }
                // 6. Record 및 일반 VO 처리
                else {
                    value = readProperty(finalTarget, fieldNameStr);
                }
            }
        } catch (S2PropertyAccessException | VirtualMachineError e) {
            throw e;
        } catch (UnsupportedOperationException e) {
            return defaultValue; // 훑어보기를 지원하지 않는 Map — 없는 키로 본다
        } catch (RuntimeException e) {
            // 지연 로딩 목록·Map 의 초기화 실패 등 — getter 의 실패와 같이 빈 값으로 삼키지 않는다
            throw new S2PropertyAccessException(String.valueOf(fieldName), target.getClass(), e);
        } catch (Throwable e) {
            if (logger.isDebugEnabled()) {
                if (isKorean()) {
                    logger.debug(
                            "[S2Util] getValue 실행 중 오류가 발생했습니다. (Target: {}, Field: {}). 기본값 {}을(를) 반환합니다.",
                            target.getClass().getSimpleName(), fieldName, defaultValue);
                } else {
                    logger.debug(
                            "[S2Util] Error occurred during getValue. (Target: {}, Field: {}). Returning default value {}.",
                            target.getClass().getSimpleName(), fieldName, defaultValue);
                }
            }
            return defaultValue; // 실패 시 defaultValue 반환으로 변경 (원본은 value가 null이면 cast에서 처리되지만, 여기서 일관성 위해 직접 반환)
        }

        return S2TypeConverter.convert(value, castClass, defaultValue, emptyAsDefault);
    }

    /** 객체의 속성 하나를 읽는다. 없는 속성이면 null */
    private static Object readProperty(Object target, String fieldName) {
        Object source = target;
        var reader = S2Cache.getReader(source.getClass(), fieldName, S2Util::findReader);
        if (reader.isEmpty() && isHibernateProxy(source.getClass())) {
            source = entityBehind(source, fieldName, false);
            reader = source == null ? reader : S2Cache.getReader(source.getClass(), fieldName, S2Util::findReader);
        }
        Object value = reader.isPresent() && !isRuntimeInternal(source) ? invokeGetter(reader.get(), source, fieldName) : null;
        return isRuntimeInternal(value) ? null : value;
    }

    /** Record·일반 VO 에서 필드 값을 읽을 핸들을 찾는다(결과는 {@link S2Cache#getReader} 가 클래스·필드명마다 보관) */
    private static Optional<java.lang.invoke.MethodHandle> findReader(Class<?> clazz, String fieldName) {
        // 모든 객체에 있는 getClass() 는 속성으로 보지 않는다 — 바깥에서 받은 경로("class.classLoader…")로 실행 환경에 닿지 않게
        if ("class".equals(fieldName) || "getClass".equals(fieldName)) {
            return Optional.empty();
        }
        // Record는 필드명과 동일한 메서드를 가짐 (METHOD 타입 즉시 조회). 없으면 추가로 둔 getter(getFullName 등)를 아래에서 찾음
        if (clazz.isRecord()) {
            var accessor = valueMethod(clazz, fieldName);
            if (accessor.isPresent()) {
                return accessor;
            }
        }
        // 일반 VO는 Getter(get+Name)를 우선 탐색하고, 실패 시 필드명과 같은 접근자·필드로 폴백한다.
        var methodHandle = valueMethod(clazz, toGetterName(fieldName, false));

        // "get" 접두사로 못 찾으면 boolean 프로퍼티(isXxx)도 시도함. 백킹 필드 없이
        // isXxx()만 제공하는 계산된 boolean 프로퍼티는 이 시도가 없으면 항상 null로 조회됨 |
        // Falls back to the "is" prefix when "get" fails, so computed boolean properties
        // exposed only via isXxx() (no backing field of the same name) can be resolved too.
        if (methodHandle.isEmpty()) {
            methodHandle = valueMethod(clazz, toGetterName(fieldName, true));
        }

        // 필드명이 이미 getter 모양("isDeleted")이면 그 이름 그대로 찾았으므로, Lombok 이 Boolean 래퍼에 만드는
        // "get" + 필드명(getIsDeleted)도 찾는다
        if (methodHandle.isEmpty() && isGetter(fieldName)) {
            methodHandle = valueMethod(clazz, buildMethodName("get", fieldName));
        }

        // 그래도 없으면 필드명과 같은 접근자(title()) → 필드 순 — getter 모양 이름("is3d")의 필드도 읽는다.
        // 공개가 아닌 메서드는 필드가 없을 때만 부른다(필드와 이름이 같은 비공개 메서드는 접근자가 아니라 내부에서 쓰는 도우미)
        if (methodHandle.isEmpty()) {
            methodHandle = valueMethod(clazz, fieldName).filter(method -> !isChaining(method, clazz, fieldName));
            if (methodHandle.isEmpty() && ENHANCED.get(clazz)) {
                methodHandle = valueMethod(clazz, ENHANCED_READ + fieldName);
            }
            if (methodHandle.isEmpty() && !isHibernateProxy(clazz)) { // 프록시의 필드는 비어 있다 — 부르는 쪽이 실제 엔티티에서 읽는다
                var key = new MethodKey(clazz, fieldName);
                methodHandle = S2Cache.getMethodHandle(key, LookupType.FIELD)
                        .or(() -> S2Cache.getMethodHandle(key, LookupType.BOTH)).filter(S2Util::returnsValue);
            }
        }
        return methodHandle;
    }

    private static Optional<MethodHandle> valueMethod(Class<?> clazz, String methodName) {
        return S2Cache.getMethodHandle(new MethodKey(clazz, methodName), LookupType.METHOD).filter(S2Util::returnsValue);
    }

    /**
     * 값을 돌려주는 메서드만 속성으로 본다 — 이름이 같다고 void 메서드(read(), getData())를 부르면 읽기만 했는데 대상이 바뀐다.
     * 정적 메서드·필드(대상을 인자로 받지 않음)도 속성이 아니다.
     */
    private static boolean returnsValue(MethodHandle handle) {
        return handle.type().returnType() != void.class && handle.type().parameterCount() == 1;
    }

    /**
     * 단순 값 필드와 이름이 같은데 자기 자신을 돌려주는 메서드({@code Query distinct()})는 접근자가 아니라 값을 바꾸는 체이닝 메서드다.
     * 필드가 단순 값이 아니면({@code WeakReference<Node> parent} 와 {@code Node parent()}) 접근자로 본다.
     */
    private static boolean isChaining(MethodHandle method, Class<?> clazz, String fieldName) {
        Class<?> returned = method.type().returnType();
        if (!returned.isAssignableFrom(clazz)) {
            return false; // 대부분 여기서 끝나 필드를 찾지 않는다(JDK 클래스의 필드를 찾으면 접근 불가 경고가 남는다)
        }
        Class<?> type = fieldType(clazz, fieldName);
        return type != null && Comparable.class.isAssignableFrom(type) && !returned.isAssignableFrom(type);
    }

    /** 이름이 같은 필드의 타입(기본형은 래퍼), 읽을 수 있는 필드가 없으면 null */
    private static Class<?> fieldType(Class<?> clazz, String fieldName) {
        return S2Cache.getMethodHandle(new MethodKey(clazz, fieldName), LookupType.FIELD)
                .map(field -> S2Cache.toWrapper(field.type().returnType())).orElse(null);
    }

    /**
     * setter 가 없는 속성에 값을 쓸 핸들: 필드명과 같은 setter({@code title(값)}) → 필드(static·final 제외). 이름이 같은 그 밖의 메서드는
     * 필드가 없을 때만 부른다 — 비공개 {@code amount(int 증감)} 나 {@code String format(String)} 을 부르면 필드에 그 값이 들어가지 않는다.
     */
    private static Optional<MethodHandle> findWriter(Class<?> clazz, String fieldName, Class<?> valueType) {
        var setter = fluentSetter(clazz, fieldName, valueType);
        if (setter.isPresent()) {
            return setter;
        }
        var rawField = S2Cache.getMethodHandle(new MethodKey(clazz, fieldName), LookupType.FIELD_SETTER);
        var field = rawField.isPresent() && ENHANCED.get(clazz)
                ? S2Cache.getMethodHandle(new MethodKey(clazz, ENHANCED_WRITE + fieldName, rawField.get().type().parameterType(1)),
                        LookupType.METHOD).filter(S2Util::takesValue).or(() -> rawField)
                : rawField;
        Class<?> fieldType = field.isPresent() ? S2Cache.toWrapper(field.get().type().parameterType(1))
                : fieldType(clazz, fieldName);
        if (fieldType == null) {
            return S2Cache.getMethodHandle(new MethodKey(clazz, fieldName, fieldName, valueType), LookupType.BOTH)
                    .filter(S2Util::takesValue);
        }
        // 값의 타입(ArrayList)이 아니라 필드의 타입(List)을 받는 setter
        return fieldType == S2Cache.toWrapper(valueType) ? field
                : fluentSetter(clazz, fieldName, fieldType).or(() -> field);
    }

    /** 필드명과 같은 공개 setter: 돌려주는 것이 없거나 자기 자신({@code Order title(String)}) */
    private static Optional<MethodHandle> fluentSetter(Class<?> clazz, String methodName, Class<?> parameterType) {
        return S2Cache.getMethodHandle(new MethodKey(clazz, methodName, parameterType), LookupType.METHOD)
                .filter(S2Util::takesValue)
                .filter(method -> method.type().returnType() == void.class
                        || method.type().returnType().isAssignableFrom(clazz));
    }

    /** 대상과 값 하나를 받는지. 정적 메서드와 필드를 읽는 핸들은 아니다 */
    private static boolean takesValue(MethodHandle handle) {
        return handle.type().parameterCount() == 2;
    }

    /** Hibernate 가 바이트코드를 강화한 엔티티에 더하는 필드·메서드의 이름 앞부분 */
    static final String ENHANCED_PREFIX = "$$_hibernate_";
    private static final String ENHANCED_READ = ENHANCED_PREFIX + "read_";
    private static final String ENHANCED_WRITE = ENHANCED_PREFIX + "write_";

    /**
     * Hibernate 가 바이트코드를 강화한 엔티티인지(Quarkus 의 기본값, Hibernate 의 Gradle·Maven 플러그인). 이런 엔티티의 필드를 바로 읽으면 아직
     * 읽지 않은 지연 로딩 값이 null 이고, 바로 쓰면 변경 감지에 잡히지 않아 저장되지 않는다 — Hibernate 가 더한 메서드로 읽고 쓴다.
     */
    private static final ClassValue<Boolean> ENHANCED = new ClassValue<>() {
        @Override
        protected Boolean computeValue(Class<?> type) {
            return Arrays.stream(type.getMethods()).anyMatch(method -> method.getName().startsWith(ENHANCED_PREFIX));
        }
    };

    /**
     * 필드에 저장된 값을 getter 를 거치지 않고 읽는다({@link S2Copier} 의 복제용). getter 는 가린 번호나 꾸민 글자를 돌려줄 수 있다.
     *
     * @param target 필드를 가진 객체. Hibernate 프록시면 실제 엔티티에서 읽는다
     * @param field  {@code target} 의 클래스에 선언된, 접근할 수 있는 필드
     */
    static Object getStoredValue(Object target, Field field) throws IllegalAccessException {
        String name = field.getName();
        Object owner = target;
        if (S2Cache.isProxyClass(target.getClass())) {
            owner = initializedEntity(target);
            if (owner == null) {
                // getter 로 읽으며 초기화한다. 초기화하지 않고 읽히는 id 와, 자기 필드가 비어 있는 다른 프록시는 읽은 값을 그대로 쓴다
                Object value = getValue(target, name, null, null, false);
                owner = initializedEntity(target);
                if (owner == null) {
                    return value;
                }
            }
        }
        if (ENHANCED.get(owner.getClass())) {
            var reader = valueMethod(owner.getClass(), ENHANCED_READ + name);
            if (reader.isPresent()) {
                return invokeGetter(reader.get(), owner, name);
            }
        }
        return field.get(owner);
    }

    /** Hibernate 프록시가 이미 읽어 둔 실제 엔티티. 아직 읽지 않았거나 Hibernate 프록시가 아니면 null */
    private static Object initializedEntity(Object proxy) {
        if (!isHibernateProxy(proxy.getClass())) {
            return null;
        }
        try {
            Method accessor = proxy.getClass().getMethod("getHibernateLazyInitializer");
            Object initializer = accessor.invoke(proxy);
            Class<?> type = accessor.getReturnType();
            return (boolean) type.getMethod("isUninitialized").invoke(initializer) ? null
                    : type.getMethod("getImplementation").invoke(initializer);
        } catch (ReflectiveOperationException e) {
            return null;
        }
    }

    /** JDK 가 제공하는 클래스인지(부트스트랩·플랫폼 로더) */
    static boolean isJdkClass(Class<?> type) {
        ClassLoader loader = type.getClassLoader();
        return loader == null || loader == ClassLoader.getPlatformClassLoader();
    }

    /** Hibernate 지연 로딩 프록시인지(Hibernate 에 의존하지 않도록 이름으로 본다). @Configuration 클래스 등 다른 프록시는 자기 필드에 값이 있다 */
    private static boolean isHibernateProxy(Class<?> clazz) {
        if (!S2Cache.isProxyClass(clazz)) {
            return false;
        }
        try {
            clazz.getMethod("getHibernateLazyInitializer");
            return true;
        } catch (NoSuchMethodException e) {
            return false;
        }
    }

    /**
     * 프록시에 메서드가 없는 속성을 읽거나 쓸 실제 엔티티. 프록시 자신의 필드는 비어 있고(거기에 쓰면 저장되지 않음), 하위 엔티티의 속성은
     * 프록시에 없다. 초기화하므로 세션이 열려 있어야 한다. 초기화하지 못하면 엔티티에 선언된 속성은 예외, 그 밖에는 없는 속성으로 보아 null.
     */
    private static Object entityBehind(Object proxy, String fieldName, boolean write) {
        try {
            Method initializer = proxy.getClass().getMethod("getHibernateLazyInitializer");
            return initializer.getReturnType().getMethod("getImplementation").invoke(initializer.invoke(proxy));
        } catch (ReflectiveOperationException e) {
            if (S2Cache.getReader(proxy.getClass().getSuperclass(), fieldName, S2Util::findReader).isEmpty()) {
                return null;
            }
            throw new S2PropertyAccessException(fieldName, proxy.getClass(),
                    e instanceof InvocationTargetException ? e.getCause() : e, write);
        }
    }

    /**
     * 클래스 로더·모듈·보호 도메인인지. 속성 경로로 이 객체들을 읽거나 바꿀 수 있으면 경로를 바깥에서 받는 앱에서 실행 환경이
     * 바뀔 수 있어(Spring4Shell 유형) 없는 것으로 본다.
     */
    private static boolean isRuntimeInternal(Object value) {
        return value instanceof ClassLoader || value instanceof Module || value instanceof java.security.ProtectionDomain;
    }

    /** 키가 있는지. 받지 않는 타입의 키나 null 에 예외를 던지는 Map(TreeMap 등)에서는 없는 것으로 본다. */
    private static boolean containsKey(Map<?, ?> map, Object key) {
        try {
            return map.containsKey(key);
        } catch (ClassCastException | NullPointerException e) {
            return false;
        }
    }

    /** Map 에서 이름에 해당하는 값. 그 키가 없으면 글자가 같은 키를 찾는다. 없으면 null */
    private static Object readEntry(Map<?, ?> map, Object name, String text) {
        if (containsKey(map, name)) {
            return map.get(name);
        }
        // Integer, Enum 등 비문자열 키 매핑 대응
        for (Map.Entry<?, ?> entry : map.entrySet()) {
            Object k = entry.getKey();
            if (k != null && text.equals(String.valueOf(k))) {
                return entry.getValue();
            }
        }
        return null;
    }

    /**
     * 글자로 적은 이름으로 값을 넣을 키. 숫자·enum 키를 쓰는 Map 에 글자가 같은 키({@code "10"} 의 10)가 있으면 그 키다 — 글자 키를 새로 넣으면 같은
     * 자리가 둘이 되고, 꺼내 쓰는 쪽에서 ClassCastException 이 난다.
     */
    private static Object keyToWrite(Map<?, ?> map, String text) {
        try {
            for (Object key : map.keySet()) {
                if (key instanceof String) {
                    break; // 글자 키를 쓰는 Map
                }
                if (key != null && text.equals(String.valueOf(key))) {
                    return key;
                }
            }
        } catch (UnsupportedOperationException e) {
            // 훑어보기를 지원하지 않는 Map
        }
        return text;
    }

    /** 괄호에 Map 의 키를 적은 마디({@code byCode[A1]})의 Map 과 키 */
    private record BracketedKey(Map<?, ?> map, String key) {
    }

    /**
     * 끝의 괄호에 Map 의 키를 적은 마디({@code byCode[A1]}, {@code settings[mail.host]})를 푼다. 따옴표({@code byCode['A1']})는 Spring 의
     * 바인딩과 같이 뗀다. 괄호 앞이 Map 이 아니거나, 마디를 그대로 키로 가진 Map({@code "금액[원]"})이면 null.
     */
    private static BracketedKey bracketedKey(Object target, String part) {
        int open = part.endsWith("]") ? part.indexOf('[') : -1;
        if (open < 0 || target instanceof Map<?, ?> flat && containsKey(flat, part)) {
            return null;
        }
        Object holder;
        try {
            holder = open == 0 ? target : getValue(target, part.substring(0, open), null, null, false);
        } catch (S2PropertyAccessException e) {
            throw new S2PropertyAccessException(part, target.getClass(), e.getCause());
        }
        while (true) {
            while (holder instanceof Optional<?> optional) {
                holder = optional.orElse(null);
            }
            int close = part.indexOf(']', open);
            if (close == open + 1 || !(holder instanceof Map<?, ?> map)) {
                return null;
            }
            String key = part.substring(open + 1, close);
            char quote = key.charAt(0);
            if (key.length() > 1 && (quote == '\'' || quote == '"') && key.charAt(key.length() - 1) == quote) {
                key = key.substring(1, key.length() - 1);
            }
            if (close == part.length() - 1) {
                return new BracketedKey(map, key);
            }
            // deep[A][B]: 다음 괄호는 이 값의 키다
            if (part.charAt(close + 1) != '[') {
                return null;
            }
            holder = readEntry(map, key, key);
            open = close + 1;
        }
    }

    /** 마디를 나누는 다음 점, 없으면 -1. 괄호 안의 점은 Map 의 키에 든 글자다({@code settings[mail.host]}) */
    private static int nextDot(String path, int from) {
        int dot = path.indexOf('.', from);
        for (int i = from; i < dot; i++) {
            if (path.charAt(i) == '[') {
                int close = path.indexOf(']', i);
                if (close < 0) {
                    break;
                }
                if (close > dot) {
                    dot = path.indexOf('.', close);
                }
                i = close;
            }
        }
        return dot;
    }

    /** 목록·배열 인덱스. 정수가 아니거나 int 범위를 벗어나면 -1. */
    private static int toIndex(Object fieldName) {
        if (fieldName instanceof Number num) {
            long index = num.longValue();
            return index >= 0 && index <= Integer.MAX_VALUE && num.doubleValue() == index ? (int) index : -1;
        }
        return fieldName instanceof String str && isDigits(str) ? Integer.parseInt(str) : -1;
    }

    /** {@code users[0].name} 을 {@code users.0.name} 으로 바꾼다. 숫자가 아닌 대괄호는 그대로 둔다. */
    private static String normalizeBrackets(String path) {
        StringBuilder sb = new StringBuilder(path.length());
        int length = path.length();
        for (int i = 0; i < length; i++) {
            char c = path.charAt(i);
            if (c == '[') {
                int end = i + 1;
                while (end < length && path.charAt(end) >= '0' && path.charAt(end) <= '9') {
                    end++;
                }
                if (end > i + 1 && end < length && path.charAt(end) == ']') {
                    sb.append('.').append(path, i + 1, end);
                    i = end;
                    continue;
                }
            }
            sb.append(c);
        }
        return sb.toString();
    }

    private static boolean isSizeName(Object fieldName) {
        return "size".equals(fieldName) || "length".equals(fieldName);
    }

    /**
     * Sets a value to the target object's field or navigation path.
     * <p>
     * Engineered for high-throughput data binding. When dealing with JPA Entities, it
     * ensures that update operations are performed through Setter methods (where available),
     * maintaining compatibility with <b>Dirty Checking</b> mechanisms.
     * </p>
     *
     * <h3>Supported Access Patterns</h3>
     * <ul>
     * <li><b>Map/List/Array:</b> Key-based or Index-based lookup.</li>
     * <li><b>Nested Path:</b> {@code "user.address.street"} style navigation.</li>
     * <li><b>Bracket Notation:</b> {@code "items[0].name"} style navigation; for a {@code Map} the brackets hold the key, which
     * may contain dots: {@code "settings[mail.host]"}.</li>
     * <li><b>Java Records:</b> Automatic detection of record components.</li>
     * <li><b>JPA Proxies:</b> Transparent handling of lazy-loading proxies.</li>
     * </ul>
     *
     * <p>
     * <b>[한국어 설명]</b>
     * </p>
     * 대상 객체(object)의 필드(fieldName) 또는 경로에 값을 설정(주입)합니다.
     * <p>
     * 대량 데이터 바인딩 시 리플렉션 오버헤드를 제거하도록 설계되었습니다.
     * 특히 JPA 엔티티 처리 시 단순 필드 주입이 아닌 Setter 메서드를 우선 호출하여
     * <b>변경 감지(Dirty Checking)</b>가 정상적으로 동작하도록 보장합니다.
     * </p>
     *
     * <h3>지원 패턴</h3>
     * <ul>
     * <li><b>Map/List/Array:</b> Key 조회, 인덱스 조회 및 수정</li>
     * <li><b>DTO/VO:</b> Getter/Setter 메서드를 우선 호출하며, 없을 경우 필드에 직접 접근. (상속된 필드 포함)</li>
     * <li><b>Java Record:</b> Record 특유의 컴포넌트 메서드(필드명과 동일한 메서드) 자동 인식</li>
     * <li><b>JPA/Hibernate 프록시:</b> 프록시 객체를 감지하여 가상 메서드가 아닌 실제 엔티티의 로직을 타도록 처리 (Dirty Checking 보장)</li>
     * <li><b>Optional:</b> 값이 Optional로 감싸져 있는 경우 자동으로 언래핑(Unwrapping)하여 탐색</li>
     * <li><b>중첩 경로:</b> user.address.street와 같이 점(.)으로 연결된 모든 깊이의 객체 그래프 탐색</li>
     * <li><b>인덱스 지원:</b> users[0].name 또는 matrix[1][2]와 같은 대괄호([]) 문법 지원. Map 이면 괄호 안은 키이며 점이 들어도 됨:
     * settings[mail.host]</li>
     * </ul>
     *
     * @param <T>       The type of the target object | 대상 객체의 타입
     * @param <F>       The type of the field identifier (String or Number) | 필드 식별자 타입 (문자열 또는 숫자)
     * @param <V>       The type of the value to set | 설정할 값의 타입
     * @param target    The object to modify | 수정할 객체
     * @param fieldName Field identifier or navigation path | 필드 식별자 또는 탐색 경로
     * @param value     The value to inject | 주입할 값
     * @return {@code true} if the value was successfully set | 값이 성공적으로 설정되었으면 {@code true}
     * @throws io.github.devers2.s2util.exception.S2PropertyAccessException if a getter on the path or the setter itself throws (no writable target or a type mismatch returns {@code false}) | 경로의 getter 나 setter 자체가 예외를 던질 때 (쓸 곳이 없거나 타입이 맞지 않으면 false)
     */
    public static <T, F, V> boolean setValue(T target, F fieldName, V value) {
        return setValue(target, fieldName, null, value);
    }

    /**
     * 대상 객체(object)의 필드(fieldName)에 값을 설정(주입)한다.
     * <p>
     * 기존의 리플렉션(Reflection) 방식 대신 {@link java.lang.invoke.MethodHandle}을 캐싱하여 사용함으로써
     * 반복적인 호출 시 오버헤드를 최소화하고 네이티브에 가까운 처리 성능을 제공한다.
     * </p>
     *
     * <p>
     * <b>지원 대상:</b>
     * <ul>
     * <li><b>Map/List/Array:</b> Key 조회, 인덱스 조회 및 수정</li>
     * <li><b>DTO/VO:</b> Getter/Setter 메서드를 우선 호출하며, 없을 경우 필드에 직접 접근. (상속된 필드 포함)</li>
     * <li><b>Java Record:</b> Record 특유의 컴포넌트 메서드(필드명과 동일한 메서드) 자동 인식</li>
     * <li><b>JPA/Hibernate 프록시:</b> 프록시 객체를 감지하여 가상 메서드가 아닌 실제 엔티티의 로직을 타도록 처리 (Dirty Checking 보장)</li>
     * <li><b>Optional:</b> 값이 Optional로 감싸져 있는 경우 자동으로 언래핑(Unwrapping)하여 탐색</li>
     * <li><b>중첩 경로:</b> user.address.street와 같이 점(.)으로 연결된 모든 깊이의 객체 그래프 탐색</li>
     * <li><b>인덱스 지원:</b> users[0].name 또는 matrix[1][2]와 같은 대괄호([]) 문법 지원. Map 이면 괄호 안은 키이며 점이 들어도 됨:
     * settings[mail.host]</li>
     * </ul>
     * </p>
     *
     * <p>
     * <b>JPA 엔티티 지원:</b><br>
     * Hibernate 프록시 객체를 자동으로 감지하여 원본 엔티티의 Setter를 호출한다.
     * 필드에 직접 접근하지 않고 캐싱된 {@link java.lang.invoke.MethodHandle}을 통해 Setter 메서드를 실행하므로,
     * <b>JPA의 변경 감지(Dirty Checking) 메커니즘이 정상적으로 작동</b>한다.
     * </p>
     *
     * @param <T>        The type of the target object | 대상 객체의 타입
     * @param <F>        The type of the field identifier | 필드 식별자 타입
     * @param <V>        The type of the value to set | 설정할 값의 타입
     * @param target     The object to modify (Map, List/Array, Record, VO/DTO, etc.) | 수정할 객체 (Map, List/Array, Record, VO/DTO 등)
     * @param fieldName  Field identifier or navigation path | 필드 식별자 또는 탐색 경로
     * @param valueClass The Class of the value (inferred from value if null) | 값의 클래스 (null이면 value에서 추론)
     * @param value      The value to set | 설정할 값
     * @return {@code true} if the value was successfully set, {@code false} otherwise | 값이 성공적으로 설정되었으면 {@code true}, 아니면 {@code false}
     * @throws io.github.devers2.s2util.exception.S2PropertyAccessException if a getter on the path or the setter itself throws (no writable target or a type mismatch returns {@code false}) | 경로의 getter 나 setter 자체가 예외를 던질 때 (쓸 곳이 없거나 타입이 맞지 않으면 false)
     */
    @SuppressWarnings({ "null", "unused" })
    public static <T, F, V> boolean setValue(final T target, final F fieldName, Class<V> valueClass, final V value) {
        if (target == null || fieldName == null) {
            return false;
        }

        Object currentTarget = target;
        while (currentTarget instanceof java.util.Optional<?> opt) {
            if (opt.isEmpty()) {
                return false;
            }
            currentTarget = opt.get();
        }
        final Object finalTargetOrigin = currentTarget;

        try {
            boolean isStringField = fieldName instanceof String;
            String fieldNameStr = isStringField ? (String) fieldName : String.valueOf(fieldName);

            // 평면 Map 의 리터럴 키("address.zip"): getValue 와 같은 규칙 — 경로의 첫 마디("address")가 Map 에 없으면 키 그대로 쓴다
            // (첫 마디가 있으면 중첩 경로). 그래서 setValue 로 쓴 값을 getValue 로 그대로 읽을 수 있다
            if (isStringField && finalTargetOrigin instanceof Map<?, ?> flatMap && isFlatMapLiteralKey(flatMap, fieldNameStr)) {
                return putIfAccepted(flatMap, fieldNameStr, value);
            }

            // 0. Dot Notation (Nested Access) & Bracket Notation ([0]) 처리
            if (isStringField) {
                // 1. Bracket Notation Normalization: "users[0]" -> "users.0"
                if (fieldNameStr.indexOf('[') > -1) {
                    fieldNameStr = normalizeBrackets(fieldNameStr);
                    if (fieldNameStr.startsWith(".")) {
                        fieldNameStr = fieldNameStr.substring(1);
                    }
                }

                // 2. Nested Path Processing (Optimized: split 대신 indexOf 사용)
                int dotIndex = nextDot(fieldNameStr, 0);
                if (dotIndex > -1) {
                    Object current = target;
                    int start = 0;

                    // 마지막 점(.)이 나오기 전까지 계층 구조를 탐색합니다.
                    while (dotIndex > -1) {
                        if (current == null)
                            return false;

                        String part = fieldNameStr.substring(start, dotIndex);
                        // getValue를 통해 다음 단계 객체 획득
                        try {
                            current = getValue(current, part, null, null, false);
                        } catch (S2PropertyAccessException e) {
                            // getValue 처럼 실패한 마디가 아니라 요청한 전체 경로와 시작 객체 클래스로 알린다
                            throw new S2PropertyAccessException(String.valueOf(fieldName), target.getClass(), e.getCause());
                        }

                        start = dotIndex + 1;
                        dotIndex = nextDot(fieldNameStr, start);
                    }

                    // 루프 종료 후 'start'는 마지막 요소의 시작 위치를 가리킴
                    if (current == null)
                        return false;
                    String lastPart = fieldNameStr.substring(start);

                    // 마지막 요소에 대해 단일 레벨 setValue 호출 (기존 parts[parts.length - 1]과 동일)
                    try {
                        return setValue(current, lastPart, valueClass, value);
                    } catch (S2PropertyAccessException e) {
                        throw new S2PropertyAccessException(String.valueOf(fieldName), target.getClass(), e.getCause(), true);
                    }
                }
            }

            // 괄호에 적은 Map 의 키(byCode[A1])
            BracketedKey bracketed = isStringField ? bracketedKey(finalTargetOrigin, fieldNameStr) : null;
            if (bracketed != null) {
                return putIfAccepted(bracketed.map(), keyToWrite(bracketed.map(), bracketed.key()), value);
            }

            // 1. Map 처리: 받지 않는 키·값만 false, 그 밖의 예외는 그대로 던진다
            if (finalTargetOrigin instanceof Map<?, ?> map) {
                return putIfAccepted(map, isStringField && !containsKey(map, fieldName) ? keyToWrite(map, fieldNameStr) : fieldName, value);
            }

            // 2. List 처리: 수정할 수 없는 목록·범위 밖 인덱스 등은 false
            if (finalTargetOrigin instanceof List<?> list) {
                int index = toIndex(isStringField ? fieldNameStr : fieldName);
                if (index >= 0) {
                    return setElement(list, index, value);
                }
            }

            // 3. Array 처리 (패턴 매칭으로 최적화)
            if (finalTargetOrigin.getClass().isArray()) {
                int index = toIndex(isStringField ? fieldNameStr : fieldName);
                if (index >= 0) {
                    java.lang.reflect.Array.set(finalTargetOrigin, index, value);
                    return true;
                }
            }

            // 4. 일반 VO/DTO 처리: Setter(set+Name)를 우선 탐색하고, 실패 시 필드명과 같은 setter·필드로 폴백함
            if (isRuntimeInternal(finalTargetOrigin)) {
                return false;
            }
            Class<?> clazz = finalTargetOrigin.getClass();
            if (clazz.isRecord()) {
                // Records are immutable (no setters) — short-circuit to avoid expensive lookups
                // record 필드는 final 이므로 설정 불가
                return false;
            }
            Class<?> pType = (valueClass != null) ? valueClass : (value != null ? value.getClass() : Object.class);

            // 이름이 setter 모양인 속성("setNo")의 setter 는 setSetNo 다. 없으면 setter 이름을 그대로 준 것으로 본다
            Optional<MethodHandle> methodHandle = isSetter(fieldNameStr)
                    ? S2Cache.getMethodHandle(new MethodKey(clazz, buildMethodName("set", fieldNameStr), fieldNameStr, new Class<?>[] { pType }),
                            LookupType.METHOD).filter(S2Util::takesValue)
                    : Optional.empty();

            String setterName = toSetterName(fieldNameStr);
            // fieldNameStr을 MethodKey의 fieldName으로 전달해야 S2Cache의 "필드 타입 추론" 폴백이
            // 동작한다. 그렇지 않으면 value.getClass()(예: HashSet, ArrayList)가 세터의 선언된
            // 파라미터 타입(예: Set, List)과 정확히 일치하지 않을 때 항상 조회에 실패한다 | Passing
            // fieldNameStr as MethodKey's fieldName is required to activate S2Cache's "infer the
            // declared field type" fallback — otherwise, whenever value.getClass() (e.g. HashSet,
            // ArrayList) doesn't exactly match the setter's declared parameter type (e.g. Set, List),
            // the lookup always fails.
            if (methodHandle.isEmpty()) {
                methodHandle = S2Cache.getMethodHandle(
                        new MethodKey(clazz, setterName, fieldNameStr, new Class<?>[] { pType }),
                        LookupType.METHOD).filter(S2Util::takesValue);
            }

            if (methodHandle.isEmpty() && isHibernateProxy(clazz)) {
                Object entity = entityBehind(finalTargetOrigin, fieldNameStr, true);
                return entity != null && setValue(entity, fieldName, valueClass, value);
            }

            // setter 가 없으면 필드명과 같은 setter 나 필드에 쓴다
            if (methodHandle.isEmpty()) {
                methodHandle = findWriter(clazz, fieldNameStr, pType);
            }

            if (methodHandle.isPresent()) {
                // 가변 인자 setter(setTags(String...))에 준 배열을 요소 하나로 다시 감싸지 않게 한다
                var setter = methodHandle.get().asFixedArity();
                // 값 타입이 맞지 않으면(변환하지 않음) 쓸 수 없는 것으로 false. 맞는데 실패하면 setter 자체의 실패라 알린다
                if (!acceptsValue(setter.type().parameterType(1), value)) {
                    return false;
                }
                try {
                    setter.invoke(finalTargetOrigin, value);
                } catch (VirtualMachineError e) {
                    throw e;
                } catch (Throwable e) {
                    throw new S2PropertyAccessException(fieldNameStr, finalTargetOrigin.getClass(), e, true);
                }
                return true;
            }
        } catch (S2PropertyAccessException | VirtualMachineError e) {
            // getter·setter 자체의 실패는 알린다(쓸 곳이 없거나 타입이 맞지 않는 것만 false)
            throw e;
        } catch (Throwable e) {
            if (logger.isDebugEnabled()) {
                if (isKorean()) {
                    logger.debug(
                            "[S2Util] setValue 실행 중 오류가 발생했습니다. (Target: {}, Field: {}).",
                            finalTargetOrigin.getClass().getSimpleName(), fieldName);
                } else {
                    logger.debug(
                            "[S2Util] Error occurred during setValue. (Target: {}, Field: {}).",
                            finalTargetOrigin.getClass().getSimpleName(), fieldName);
                }
            }
            return false;
        }

        return false;
    }

    /**
     * 경로("address.zip", "items[0].name")의 첫 마디가 Map 에 없어 경로 전체를 평면 키로 볼지. 첫 마디가 있으면 중첩 경로가 우선
     * (정상적인 null 값이 같은 이름의 리터럴 키로 바뀌지 않도록). getValue·setValue 가 같은 규칙을 쓴다.
     */
    private static boolean isFlatMapLiteralKey(Map<?, ?> map, String path) {
        int dot = path.indexOf('.');
        int bracket = path.indexOf('[');
        int cut = dot < 0 ? bracket : (bracket < 0 ? dot : Math.min(dot, bracket));
        return cut > 0 && !containsKey(map, path.substring(0, cut));
    }

    /**
     * 인덱스로 쓸 숫자 문자열인지(0-9 만, 정규식 없이). 10자리 이상이면 int 범위를 넘을 수 있어 아니라고 본다.
     */
    private static boolean isDigits(String str) {
        int n = str.length();
        if (n == 0 || n > 9) {
            return false;
        }
        for (int i = 0; i < n; i++) {
            char c = str.charAt(i);
            if (c < '0' || c > '9') {
                return false;
            }
        }
        return true;
    }

    /**
     * 메서드 핸들의 파라미터 타입이 이 값을 변환 없이 받을 수 있는지. 기본형은 같은 래퍼 값만, null 은 참조형만 받는다.
     */
    private static boolean acceptsValue(Class<?> parameterType, Object value) {
        if (value == null) {
            return !parameterType.isPrimitive();
        }
        return S2Cache.toWrapper(parameterType).isInstance(value);
    }

    /**
     * getter(또는 레코드 접근자·필드 읽기 핸들)를 호출한다. 같은 이름의 static 메서드처럼 호출 형태가 맞지 않으면 속성이 없는 것으로 보고,
     * getter 자체의 실패는 빈 값으로 삼키지 않고 {@link S2PropertyAccessException} 으로 알린다(검증이 조용히 통과하거나 복사 값이 빠지는 것을 막음).
     */
    private static Object invokeGetter(java.lang.invoke.MethodHandle handle, Object target, String fieldName) {
        try {
            return handle.invoke(target);
        } catch (java.lang.invoke.WrongMethodTypeException e) {
            return null;
        } catch (VirtualMachineError e) {
            throw e;
        } catch (Throwable e) {
            throw new S2PropertyAccessException(fieldName, target.getClass(), e);
        }
    }

    /**
     * Checks if the given method name follows the Getter naming convention.
     * <p>
     * [한국어 설명]
     * 주어진 메서드 이름이 Getter 명명 규칙을 따르는지 확인합니다.
     * <p>
     * "get"으로 시작하고 4번째 문자가 소문자가 아니거나,
     * "is"로 시작하고 3번째 문자가 소문자가 아닌 경우를 Getter로 판단합니다.
     * </p>
     *
     * @param name Method name to check | 체크할 메서드 이름
     * @return {@code true} if it's a getter name | Getter 규칙에 맞으면 true
     */
    private static boolean isGetter(String name) {
        if (name == null || name.length() <= 2) {
            return false;
        }

        char c0 = name.charAt(0);
        char c1 = name.charAt(1);

        // 1. "is"로 시작하는 경우 (길이 최소 3 이상: is + [대문자/숫자/_])
        if (c0 == 'i' && c1 == 's') {
            char c2 = name.charAt(2);
            return (c2 < 'a' || c2 > 'z'); // 다국어 프로그래밍을 고려한다면 !Character.isLowerCase(name.charAt(3)) 로 교체 필요
        }

        // 2. "get"으로 시작하는 경우 (길이 최소 4 이상: get + [대문자/숫자/_])
        if (name.length() > 3 && c0 == 'g' && c1 == 'e' && name.charAt(2) == 't') {
            char c3 = name.charAt(3);
            return (c3 < 'a' || c3 > 'z'); // 다국어 프로그래밍을 고려한다면 !Character.isLowerCase(name.charAt(3)) 로 교체 필요
        }

        return false;
    }

    /**
     * Checks if the given method name follows the Setter naming convention.
     * <p>
     * A valid setter starts with "set" and is followed by a non-lowercase character
     * (e.g., setName, set_age, set1st).
     * </p>
     * *
     * <p>
     * [한국어 설명]
     * 주어진 메서드 이름이 Setter 명명 규칙을 따르는지 확인합니다.
     * <p>
     * "set"으로 시작하고 바로 뒤에 소문자가 아닌 문자(대문자, 숫자, 기호 등)가 오는 경우를 Setter로 판단합니다.
     * </p>
     *
     * @param name Method name to check | 체크할 메서드 이름
     * @return {@code true} if it's a setter name | Setter 규칙에 맞으면 true
     */
    private static boolean isSetter(String name) {
        if (name == null || name.length() <= 3)
            return false;
        return name.charAt(0) == 's' &&
                name.charAt(1) == 'e' &&
                name.charAt(2) == 't' &&
                (name.charAt(3) < 'a' || name.charAt(3) > 'z'); // 다국어 프로그래밍을 고려한다면 !Character.isLowerCase(name.charAt(3)) 로 교체 필요
    }

    /**
     * Converts a field name to a CamelCase getter method name.
     * <p>
     * [한국어 설명]
     * 필드 이름을 자바 빈즈 규약에 따른 Getter 메서드 이름으로 변환합니다.
     *
     * @param fieldName Field name (e.g., "name") | 필드 이름 (예: "name")
     * @param isBoolean Whether the field type is boolean | 필드 타입이 boolean인지 여부
     * @return Getter method name (e.g., "getName", "isActive") | 변환된 Getter 메서드 이름
     */
    private static String toGetterName(String fieldName, boolean isBoolean) {
        if (fieldName == null || fieldName.isBlank() || isGetter(fieldName))
            return fieldName;

        String prefix = isBoolean ? "is" : "get";
        return buildMethodName(prefix, fieldName);
    }

    /**
     * Converts a field name to a CamelCase setter method name.
     * <p>
     * [한국어 설명]
     * 필드 이름을 자바 빈즈 규약에 따른 Setter 메서드 이름으로 변환합니다.
     *
     * @param fieldName Field name (e.g., "name") | 필드 이름 (예: "name")
     * @return Setter method name (e.g., "setName") | 변환된 Setter 메서드 이름
     */
    private static String toSetterName(String fieldName) {
        if (fieldName == null || fieldName.isBlank() || isSetter(fieldName))
            return fieldName;

        return buildMethodName("set", fieldName);
    }

    /**
     * Internal helper to build method names efficiently.
     * <p>
     * Uses char array for high-speed string manipulation.
     * </p>
     */
    private static String buildMethodName(String prefix, String fieldName) {
        int prefixLen = prefix.length();
        int fieldLen = fieldName.length();
        char[] result = new char[prefixLen + fieldLen];

        // 1. 접두사 복사 (set, get, is)
        for (int i = 0; i < prefixLen; i++) {
            result[i] = prefix.charAt(i);
        }

        // 2. 첫 글자 대문자화 및 나머지 복사
        char firstChar = fieldName.charAt(0);
        result[prefixLen] = (firstChar >= 'a' && firstChar <= 'z')
                ? (char) (firstChar - 32)
                : firstChar;

        for (int i = 1; i < fieldLen; i++) {
            result[prefixLen + i] = fieldName.charAt(i);
        }

        return new String(result);
    }

    /**
     * Extracts all field values from the target object and returns them as a Map.
     * <p>
     * Uses {@link java.lang.invoke.MethodHandle} caching instead of reflection to maximize object conversion speed.
     * </p>
     *
     * <p>
     * <b>[한국어 설명]</b>
     * </p>
     * 대상 객체의 모든 필드(Property) 값을 추출하여 Map으로 반환한다.
     * <p>
     * 리플렉션 대신 {@link java.lang.invoke.MethodHandle} 캐싱을 사용하여 객체 변환 속도를 극대화했다.
     * </p>
     *
     * @param <T>    The type of the target object | 대상 객체의 타입
     * @param target The object to extract values from (Map, List/Array, Record, VO/DTO, etc.) | 값을 추출할 대상 객체 (Map, List/Array, Record, VO/DTO 등)
     * @return Map containing extracted field names (keys) and values | 추출된 필드명(Key)과 값(Value)이 담긴 Map 객체
     */
    @SuppressWarnings({ "unchecked", "null" })
    public static <T> Map<String, Object> getValueAll(T target) {
        if (target == null) {
            return new HashMap<>();
        }

        // 1. Map인 경우 복사본 반환
        if (target instanceof Map) {
            return new HashMap<>((Map<String, Object>) target);
        }

        Map<String, Object> result = new HashMap<>();
        Class<?> clazz = S2Cache.getRealClass(target); // 프록시 대응 원본 클래스 추출

        // 2. Record인 경우
        if (clazz.isRecord()) {
            var components = clazz.getRecordComponents();
            for (var component : components) {
                var fieldName = component.getName();
                Object value = getValue(target, fieldName, null, null, false);
                result.put(fieldName, value);
            }
            return result;
        }

        // 3. VO인 경우: 모든 Getter 메서드를 탐색하여 값 추출
        // 클래스의 메서드 목록 조회는 비용이 크므로 속성 이름은 클래스마다 한 번만 찾는다
        for (String fieldName : GETTER_PROPERTIES.get(clazz)) {
            // 개별 값 추출 시 이미 최적화된 getValue 활용 (MethodHandle 캐시 사용)
            Object value = getValue(target, fieldName, null, null, false);
            result.put(fieldName, value);
        }

        return result;
    }

    /** getter 로 읽는 속성 이름. 배열을 함께 쓰므로 바꾸지 말 것 */
    static String[] getterProperties(Class<?> type) {
        return GETTER_PROPERTIES.get(type);
    }

    /** 클래스마다 getter 로 읽는 속성 이름({@link #getValueAll}). 값이 문자열뿐이라 클래스 로더를 붙잡지 않는다. */
    private static final ClassValue<String[]> GETTER_PROPERTIES = new ClassValue<>() {
        @Override
        protected String[] computeValue(Class<?> type) {
            var names = new java.util.LinkedHashSet<String>();
            for (Method method : type.getMethods()) {
                String name = method.getName();
                // Getter 패턴 매칭 (getXxx, boolean 을 돌려주는 isXxx) — issue(), getaway() 처럼 접두사 뒤가 소문자인 이름은 제외
                if (method.getParameterCount() == 0 && method.getReturnType() != void.class && isGetter(name)
                        && !name.equals("getClass") && !java.lang.reflect.Modifier.isStatic(method.getModifiers())) {
                    if (name.charAt(0) == 'g') {
                        names.add(Character.toLowerCase(name.charAt(3)) + name.substring(4));
                    } else if (method.getReturnType() == boolean.class || method.getReturnType() == Boolean.class) {
                        names.add(Character.toLowerCase(name.charAt(2)) + name.substring(3));
                    }
                }
            }
            return names.toArray(String[]::new);
        }
    };

    /**
     * Sets all data from the Map to the target object's fields in batch. (Includes null or empty values.)
     *
     * <p>
     * <b>JPA Entity Support:</b><br>
     * Automatically detects Hibernate proxy objects and calls the original entity's Setter.
     * Since Setter methods are executed via cached {@link java.lang.invoke.MethodHandle} without direct field access,
     * <b>JPA's Dirty Checking mechanism works normally</b>.
     * </p>
     *
     * <p>
     * <b>[한국어 설명]</b>
     * </p>
     * Map에 담긴 데이터를 대상 객체의 필드에 일괄 설정한다. (null 또는 빈 값도 포함하여 설정된다.)
     *
     * <p>
     * <b>JPA 엔티티 지원:</b><br>
     * Hibernate 프록시 객체를 자동으로 감지하여 원본 엔티티의 Setter를 호출한다.
     * 필드에 직접 접근하지 않고 캐싱된 {@link java.lang.invoke.MethodHandle}을 통해 Setter 메서드를 실행하므로,
     * <b>JPA의 변경 감지(Dirty Checking) 메커니즘이 정상적으로 작동</b>한다.
     * </p>
     *
     * @param <T>    The type of the target object | 대상 객체의 타입
     * @param target The object to set values to (Map, List/Array, Record, VO/DTO, etc.) | 값을 설정할 대상 객체 (Map, List/Array, Record, VO/DTO 등)
     * @param data   The data Map to set | 설정할 데이터 Map
     * @return {@code true} if all values were successfully set, {@code false} otherwise | 모든 값이 성공적으로 설정되었으면 {@code true}, 아니면 {@code false}
     */
    public static <T> boolean setValueAll(T target, Map<String, Object> data) {
        return setValueAll(target, data, false);
    }

    /** 목록의 요소를 바꾼다. 목록이 받지 않으면(수정 불가, 범위 밖, 타입) false, 그 밖의 예외는 {@link #putIfAccepted} 와 같이 알린다. */
    @SuppressWarnings("unchecked")
    private static boolean setElement(List<?> list, int index, Object value) {
        try {
            ((List<Object>) list).set(index, value);
            return true;
        } catch (UnsupportedOperationException | ClassCastException | IllegalArgumentException | NullPointerException
                | IndexOutOfBoundsException e) {
            return false;
        } catch (RuntimeException e) {
            throw new S2PropertyAccessException(String.valueOf(index), list.getClass(), e, true);
        }
    }

    /**
     * Map 에 넣는다. 수정할 수 없는 Map·받지 않는 키나 값(타입, null)이면 false, 그 밖의 예외는 setter 가 던질 때와 같이
     * S2PropertyAccessException 으로 알린다.
     */
    @SuppressWarnings("unchecked")
    private static boolean putIfAccepted(Map<?, ?> map, Object key, Object value) {
        try {
            ((Map<Object, Object>) map).put(key, value);
            return true;
        } catch (UnsupportedOperationException | ClassCastException | IllegalArgumentException | NullPointerException e) {
            return false;
        } catch (RuntimeException e) {
            throw new S2PropertyAccessException(String.valueOf(key), map.getClass(), e, true);
        }
    }

    /**
     * Sets all data from the Map to the target object's fields in batch.
     *
     * <p>
     * <b>JPA Entity Support:</b><br>
     * Automatically detects Hibernate proxy objects and calls the original entity's Setter.
     * Since Setter methods are executed via cached {@link java.lang.invoke.MethodHandle} without direct field access,
     * <b>JPA's Dirty Checking mechanism works normally</b>.
     * </p>
     *
     * <p>
     * <b>[한국어 설명]</b>
     * </p>
     * Map에 담긴 데이터를 대상 객체의 필드에 일괄 설정한다.
     *
     * <p>
     * <b>JPA 엔티티 지원:</b><br>
     * Hibernate 프록시 객체를 자동으로 감지하여 원본 엔티티의 Setter를 호출한다.
     * 필드에 직접 접근하지 않고 캐싱된 {@link java.lang.invoke.MethodHandle}을 통해 Setter 메서드를 실행하므로,
     * <b>JPA의 변경 감지(Dirty Checking) 메커니즘이 정상적으로 작동</b>한다.
     * </p>
     *
     * @param <T>           The type of the target object | 대상 객체의 타입
     * @param target        The object to set values to (Map, List/Array, Record, VO/DTO, etc.) | 값을 설정할 대상 객체 (Map, List/Array, Record, VO/DTO 등)
     * @param data          The data Map to set | 설정할 데이터 Map
     * @param isIgnoreEmpty If true, skips empty values (null, "") | true일 경우 빈 값(null, "")은 건너뜀
     * @return {@code true} if every entry was set; an entry that cannot be set (no writable property, an unmodifiable
     *         Map, a key or value the Map rejects) makes it {@code false} while the other entries are still set | 모든 항목을
     *         설정했으면 {@code true}. 설정할 수 없는 항목(쓸 속성이 없음, 수정할 수 없는 Map, Map 이 받지 않는 키·값)이 있으면
     *         {@code false}이며 나머지 항목은 그대로 설정됨
     * @throws io.github.devers2.s2util.exception.S2PropertyAccessException if a setter or the Map itself throws for another
     *         reason | setter 나 Map 이 그 밖의 이유로 예외를 던질 때
     */
    public static <T> boolean setValueAll(T target, Map<String, Object> data, boolean isIgnoreEmpty) {
        if (target == null || data == null || data.isEmpty()) {
            return false;
        }

        // 1. Map 처리: 키를 경로로 해석하지 않고 그대로 넣는다. 객체와 같이 넣지 못한 항목이 있으면 false 이고 나머지는 계속 넣는다
        if (target instanceof Map<?, ?> map) {
            boolean allPut = true;
            for (Map.Entry<String, Object> entry : data.entrySet()) {
                Object value = entry.getValue();
                if (isIgnoreEmpty && isEmpty(value)) {
                    continue;
                }
                allPut &= putIfAccepted(map, entry.getKey(), value);
            }
            return allPut;
        }

        // 2. VO/DTO 처리: 각 Entry에 대해 최적화된 setValue를 호출한다.
        boolean allSuccess = true;
        for (Map.Entry<String, Object> entry : data.entrySet()) {
            Object value = entry.getValue();

            if (isIgnoreEmpty && isEmpty(value)) {
                continue;
            }

            // 개별 setValue 호출 (MethodHandle 캐시 및 Setter/Field 폴백 로직 활용)
            boolean success = setValue(target, entry.getKey(), null, value);

            if (!success) {
                allSuccess = false;
            }
        }

        return allSuccess;
    }

    /**
     * Checks if the target object is considered "empty".
     * <p>
     * Intelligent evaluation for various types:
     * </p>
     *
     * <p>
     * <b>[한국어 설명]</b>
     * </p>
     * 대상 객체(value)가 논리적으로 비어있는지 확인합니다.
     * <p>
     * 다양한 데이터 타입에 대해 지능적인 비어있음 기준을 적용합니다.
     * </p>
     * <p>
     * 문자열은 공백만 있으면 빈 값입니다. 공백은 JavaScript {@code String.prototype.trim()} 이 지우는 문자(탭·줄바꿈·VT·FF·스페이스,
     * NBSP U+00A0, U+FEFF, U+2028/2029, 유니코드 공백 구분자 전체)로, 서버와 브라우저 판정이 같습니다.
     * {@link Character#isWhitespace(char)} 와 달리 제어 문자 U+001C~U+001F 는 공백이 아닙니다.
     * </p>
     * <p>
     * 컬렉션·맵·배열은 크기 0 이면, {@code Optional} 은 비었거나 안의 값이 빈 값이면 빈 값입니다.
     * </p>
     *
     * <ul>
     * <li><b>String/CharSequence:</b> {@code null} or contains only whitespace. Whitespace is the set JavaScript
     * {@code String.prototype.trim()} removes (tab, line breaks, VT, FF, space, NBSP U+00A0, U+FEFF, U+2028/2029 and all
     * Unicode space separators), so the server and the browser agree; unlike {@link Character#isWhitespace(char)},
     * the control characters U+001C–U+001F are not whitespace.</li>
     * <li><b>Collection/Map:</b> {@code null} or {@code size == 0}.</li>
     * <li><b>Array:</b> {@code null} or {@code length == 0} (primitive arrays supported).</li>
     * <li><b>Optional:</b> {@code Optional.empty()}, or an {@code Optional} whose value is empty.</li>
     * </ul>
     *
     * @param <T>   The type of the object | 객체의 타입
     * @param value The value to check | 확인할 값
     * @return {@code true} if empty | 비어있으면 {@code true}
     */
    public static <T> boolean isEmpty(T value) {
        if (value == null)
            return true;

        // 1. 문자열 (가장 빈번)
        if (value instanceof String str)
            return isBlank(str);

        // 2. 컬렉션 & 맵
        if (value instanceof Collection<?> coll)
            return coll.isEmpty();
        if (value instanceof Map<?, ?> map)
            return map.isEmpty();

        // 3. 기타 문자열 계열
        if (value instanceof CharSequence cs)
            return isBlank(cs);

        // 4. Optional: 비었으면 빈 값, 값이 있으면 안의 값으로 판단 (getValue 가 Optional 을 풀어 보는 것과 같음)
        if (value instanceof Optional<?> opt)
            return opt.isEmpty() || isEmpty(opt.get());

        // 5. 배열 (성능 최적화 구간)
        if (value.getClass().isArray()) {
            if (value instanceof Object[] arr)
                return arr.length == 0;
            if (value instanceof int[] arr)
                return arr.length == 0;
            if (value instanceof byte[] arr)
                return arr.length == 0;
            if (value instanceof char[] arr)
                return arr.length == 0;
            if (value instanceof long[] arr)
                return arr.length == 0;
            if (value instanceof double[] arr)
                return arr.length == 0;
            if (value instanceof float[] arr)
                return arr.length == 0;
            if (value instanceof short[] arr)
                return arr.length == 0;
            if (value instanceof boolean[] arr)
                return arr.length == 0;

            return java.lang.reflect.Array.getLength(value) == 0; // 희귀 배열용 fallback
        }

        return false;
    }

    /**
     * 공백만 있는지 판단한다. " ", "\t\n ", "" → true
     * 성능: 새 문자열을 만들지 않고 처음 공백이 아닌 문자에서 바로 끝난다(String.trim().isEmpty() 보다 빠름).
     * 공백 정의는 JS trim() 과 같다(s2-validator 의 S2Whitespace 와 같은 집합 — 시험으로 고정).
     */
    private static boolean isBlank(CharSequence cs) {
        if (cs == null) {
            return true;
        }
        for (int i = 0, n = cs.length(); i < n; i++) {
            if (!isJsWhitespace(cs.charAt(i))) {
                return false;
            }
        }
        return true;
    }

    /**
     * JS trim() 이 지우는 공백인지. 흔한 ASCII 는 비교만으로 끝내고, 그 밖은 NBSP·BOM·줄/문단 구분자와 유니코드 공백 구분자(Zs).
     * Character.isWhitespace 와 달리 NBSP·U+2007·U+202F·U+FEFF 는 공백, U+001C~U+001F 는 공백이 아니다.
     */
    private static boolean isJsWhitespace(char c) {
        if (c < 0x80) {
            return c == ' ' || (c >= '\t' && c <= '\r'); // \t \n VT \f \r
        }
        return c == '\u00A0' || c == '\uFEFF' || c == '\u2028' || c == '\u2029'
                || Character.getType(c) == Character.SPACE_SEPARATOR;
    }

    /**
     * Checks if the target object is not empty. (String, List, Map, Array)
     *
     * <p>
     * <b>[한국어 설명]</b>
     * </p>
     * 대상 객체(value)가 비어있지 않은지 확인한다. (String, List, Map, Array)
     *
     * @param <T>   The type of the object to check | 확인할 객체의 타입
     * @param value The value to check | 확인할 대상 값
     * @return Whether it is not empty | 비어있지 않은지 여부
     */
    public static <T> boolean isNotEmpty(T value) {
        return !isEmpty(value);
    }

    /**
     * Gets the length of the String object.
     *
     * <p>
     * <b>[한국어 설명]</b>
     * </p>
     * String 객체의 길이를 가져온다
     *
     * @param string The string | 문자열
     * @return The string length | 문자열 길이
     */
    public static int length(String string) {
        return string != null ? string.length() : 0;
    }

    /**
     * Gets the length of the Array object.
     *
     * <p>
     * <b>[한국어 설명]</b>
     * </p>
     * Array 객체의 길이를 가져온다
     *
     * @param array The array | 배열
     * @return The array length | 배열 길이
     */
    public static int length(Object[] array) {
        return array != null ? array.length : 0;
    }

    /**
     * Gets the length of the List object.
     *
     * <p>
     * <b>[한국어 설명]</b>
     * </p>
     * List 객체의 길이를 가져온다
     *
     * @param list The list | 목록
     * @return The list length | 목록 길이
     */
    public static int length(List<?> list) {
        return list != null ? list.size() : 0;
    }

    /**
     * Gets the length of the Map object.
     *
     * <p>
     * <b>[한국어 설명]</b>
     * </p>
     * Map 객체의 길이를 가져온다
     *
     * @param map The map | 맵
     * @return The number of map entries | 맵 엔트리 개수
     */
    public static int length(Map<?, ?> map) {
        return map != null ? map.size() : 0;
    }

    /**
     * Casts the target object to the specified type.
     *
     * <p>
     * <b>[한국어 설명]</b>
     * </p>
     * 대상 객체를 형변환 한다.
     *
     * @param <V>   The type of the value | 값의 타입
     * @param <T>   The target type | 목표 타입
     * @param value The value to cast | 형변환할 값
     * @return The casted object | 형변환된 객체
     */
    @SuppressWarnings("null")
    public static <V, T> T cast(V value) {
        return S2TypeConverter.convert(value, null, null, false);
    }

    /**
     * Casts the target object to the specified class.
     *
     * <p>
     * <b>[한국어 설명]</b>
     * </p>
     * 대상 객체를 형변환 한다.
     *
     * @param <V>       The type of the value | 값의 타입
     * @param <T>       The target type | 목표 타입
     * @param value     The value to cast | 형변환할 값
     * @param castClass The class to cast to | 형변환할 클래스
     * @return The casted object | 형변환된 객체
     */
    @SuppressWarnings("null")
    public static <V, T> T cast(V value, Class<T> castClass) {
        return S2TypeConverter.convert(value, castClass, null, false);
    }

    /**
     * Casts the target object to the specified type, returning a default value if null.
     *
     * <p>
     * <b>[한국어 설명]</b>
     * </p>
     * 대상 객체를 형변환 한다.
     *
     * @param <V>          The type of the value | 값의 타입
     * @param <T>          The target type | 목표 타입
     * @param value        The value to cast | 형변환할 값
     * @param defaultValue Default value if the value is null (cast to defaultValue type) | 값이 null일 때 기본값 (defaultValue 타입으로 형변환)
     * @return The casted object | 형변환된 객체
     */
    public static <V, T> T cast(V value, T defaultValue) {
        return S2TypeConverter.convert(value, null, defaultValue, true);
    }

    /**
     * 클래스 타입을 기반으로 새 인스턴스를 생성한다. (MethodHandle 캐시 활용)
     *
     * @param clazz 생성할 클래스 타입
     * @param args  생성자에 전달할 인자 (전달하지 않으면 기본 생성자 호출)
     * @param <T>   반환할 인스턴스 타입
     * @return The created instance, or {@code null} if no public constructor accepts the arguments | 생성된 인스턴스, 인자를 받는 공개 생성자가 없으면 {@code null}
     * @throws io.github.devers2.s2util.exception.S2RuntimeException if the constructor itself throws | 생성자 자체가 예외를 던질 때
     */
    @SuppressWarnings({ "unchecked", "null" })
    public static <T> T createInstance(Class<T> clazz, Object... args) {
        if (clazz == null) {
            return null;
        }

        Class<?>[] paramTypes = null;

        // args가 전달된 경우에만 파라미터 타입 배열을 생성함 (기존 로직 유지 및 확장)
        if (args != null && args.length > 0) {
            paramTypes = new Class<?>[args.length];
            for (int i = 0; i < args.length; i++) {
                paramTypes[i] = (args[i] != null) ? args[i].getClass() : Object.class;
            }
        }

        // 생성자 조회를 위한 MethodKey (생성자 명칭은 "<init>")
        var key = new MethodKey(clazz, "<init>", null, paramTypes);

        return (T) S2Cache.getMethodHandle(key, LookupType.METHOD)
                .map(MethodHandle::asFixedArity) // setValue 와 같이, 가변 인자 생성자에 준 배열을 그대로 넘긴다
                .map(handle -> {
                    // 인자 타입이 생성자와 맞지 않으면(변환하지 않음) 맞는 생성자가 없는 것으로 null
                    Object[] actual = args == null ? new Object[0] : args;
                    boolean compatible = handle.type().parameterCount() == actual.length;
                    for (int i = 0; compatible && i < actual.length; i++) {
                        compatible = acceptsValue(handle.type().parameterType(i), actual[i]);
                    }
                    if (!compatible) {
                        return null;
                    }
                    try {
                        // args가 없으면 기존처럼 invoke()로 기본 생성자 호출, 있으면 args 주입 호출
                        return actual.length == 0 ? handle.invoke() : handle.invokeWithArguments(actual);
                    } catch (VirtualMachineError e) {
                        throw e;
                    } catch (Throwable e) {
                        // 생성자 자체의 실패는 null 로 삼키지 않고 알린다
                        throw new io.github.devers2.s2util.exception.S2RuntimeException(
                                "Constructor of " + clazz.getName() + " threw an exception (argument types: "
                                        + Arrays.toString(handle.type().parameterArray()) + ")", e);
                    }
                })
                .orElseGet(() -> {
                    if (logger.isDebugEnabled()) {
                        if (isKorean()) {
                            logger.debug("[S2Util] 일치하는 생성자를 찾을 수 없음. (Target: {}).", clazz.getSimpleName());
                        } else {
                            logger.debug("[S2Util] No matching constructor found. (Target: {}).",
                                    clazz.getSimpleName());
                        }
                    }
                    return null;
                });
    }

    /**
     * Calculates {@code cardinal / ordinal} as a percentage string.
     *
     * <p>
     * <b>[한국어 설명]</b>
     * </p>
     * 두 수의 비율을 계산하여 백분율(%)을 구함.
     *
     * @param <V1>     Numerator type | 기수(분자)의 타입
     * @param <V2>     Denominator type | 서수(분모)의 타입
     * @param cardinal Numerator | 기수, 분자
     * @param ordinal  Denominator | 서수, 분모
     * @param digits   Fraction digits, rounded HALF_UP; {@code null} keeps the computed precision (16 significant digits) | 소수점이하 자리수, 반올림(HALF_UP). null 이면 계산 정밀도(유효숫자 16자리)대로
     * @return Percentage, or an empty string if an argument is null or the denominator is zero | 백분율 (인자가 null 이거나 분모가 0 이면 빈 문자열)
     * @throws NumberFormatException if an argument is not a number | 인자가 숫자가 아닐 때
     */
    public static <V1, V2> String getPercentage(V1 cardinal, V2 ordinal, Integer digits) {
        String percentage = "";

        if (cardinal != null && ordinal != null) {
            BigDecimal denominator = new BigDecimal(ordinal.toString());
            if (denominator.signum() == 0) {
                return percentage;
            }
            // 나누어떨어지지 않는 비율(1/3 등)도 예외 없이 계산하도록 정밀도를 지정하고, 자리수는 반올림한다
            BigDecimal percent = new BigDecimal(cardinal.toString())
                    .multiply(BigDecimal.valueOf(100))
                    .divide(denominator, MathContext.DECIMAL64);
            if (digits != null) {
                percent = percent.setScale(digits, RoundingMode.HALF_UP);
            }
            percentage = percent.toPlainString();
        }

        return percentage;
    }

    /**
     * Verifies if a specific external library dependency is present in the classpath.
     * <p>
     * Useful for optional features that require third-party libraries. Throws a clear,
     * human-readable {@link NoClassDefFoundError} with dependency coordinates if missing.
     * </p>
     *
     * <p>
     * <b>[한국어 설명]</b>
     * </p>
     * 특정 선택적 기능 사용을 위한 외부 의존성이 클래스패스에 존재하는지 확인합니다.
     * <p>
     * 의존성 라이브러리가 누락된 경우, 사용자에게 해당 라이브러리의 의존성 좌표를 포함한
     * 명확한 오류 메시지를 발생시킵니다.
     * </p>
     *
     * @param featureName          Name of the feature requiring the dependency
     * @param requiredClassName    Full class name to check for presence
     * @param dependencyCoordinate Suggestion for the dependency coordinate (e.g., "org.slf4j:slf4j-api:2.0.0")
     */
    public static void checkDependency(String featureName, String requiredClassName, String dependencyCoordinate) {
        try {
            // 존재만 확인한다(클래스 초기화 부수효과 없이)
            Class.forName(requiredClassName, false, S2Util.class.getClassLoader());
        } catch (ClassNotFoundException e) {
            String msg = String.format(
                    "%s requires the dependency %s, which is missing from the classpath. Add it to your Gradle or Maven build.",
                    featureName,
                    dependencyCoordinate);
            throw new NoClassDefFoundError(msg);
        }
    }

}
