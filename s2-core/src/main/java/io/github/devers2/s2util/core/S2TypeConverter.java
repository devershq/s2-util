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

import java.math.BigDecimal;
import java.util.Locale;

/**
 * {@link S2Util#cast(Object, Class)} 계열의 형변환 구현(숫자·불리언·열거형·문자열). 공개 API 는 {@link S2Util} 에 있다.
 */
final class S2TypeConverter {

    private S2TypeConverter() {
    }

    /**
     * Performs an intelligent, fail-safe type conversion (Casting).
     * <p>
     * Beyond standard casting, this method handles cross-type transformations:
     * </p>
     *
     * <p>
     * <b>[한국어 설명]</b>
     * </p>
     * 대상 객체를 목표 타입으로 지능적으로 형변환(Casting)합니다.
     * <p>
     * 단순 캐스팅을 넘어, 타입 간 데이터 변환 및 지능형 파싱 로직을 포함합니다.
     * </p>
     *
     * <ul>
     * <li><b>Numbers:</b> Conversion between numeric types and from numeric strings (surrounding spaces allowed).
     * Integer types ({@code Integer}, {@code Long}, {@code Short}, {@code Byte}, {@code BigInteger}) accept only values
     * that fit exactly: a fraction ({@code 3.7}) or an out-of-range value is a conversion failure, never truncated or
     * overflowed. {@code BigDecimal} is supported. | 숫자 타입 사이·숫자 문자열(앞뒤 공백 허용) 변환. 정수 타입은 정확히 맞는 값만
     * 받고, 소수({@code 3.7})·범위 초과는 잘라 내거나 넘치지 않고 변환 실패.</li>
     * <li><b>Boolean:</b> {@code true}/{@code 1}/{@code on}/{@code yes}/{@code y} and {@code false}/{@code 0}/{@code off}/{@code no}/{@code n}
     * (case-insensitive); anything else is a conversion failure. | 그 밖의 문자열은 변환 실패.</li>
     * <li><b>Enum:</b> by constant name. | 상수 이름으로.</li>
     * <li><b>String:</b> the value's {@code toString()}. Arrays, collections, maps and objects without a {@code toString()}
     * of their own are a conversion failure, never {@code "[Ljava.lang.String;@1b2c"}. | 값의 {@code toString()}. 배열·컬렉션·맵과
     * {@code toString()} 을 정하지 않은 객체는 변환 실패.</li>
     * <li><b>Optional:</b> converted from the value inside; an empty one is a conversion failure. | 안의 값을 변환하며, 비었으면 변환 실패.</li>
     * <li><b>Character:</b> from a one-character string. | 한 글자 문자열에서.</li>
     * <li><b>Default value type:</b> a {@code List}/{@code Set}/{@code Map}/{@code Queue} default accepts any value of the
     * same kind, and an enum default any constant of that enum. | 목록·집합·맵·큐 기본값은 같은 종류의 값을, 열거형 기본값은 그
     * 열거형의 모든 상수를 받음.</li>
     * <li>A conversion failure returns {@code defaultValue} ({@code null} without one). Without a default value, other
     * unrelated types throw {@link ClassCastException}. | 변환 실패는 기본값(없으면 null). 기본값이 없을 때 그 밖의 관계없는 타입은
     * ClassCastException.</li>
     * </ul>
     *
     * @param <V>          Input type
     * @param <T>          Output type
     * @param value        Input value
     * @param castClass    Target class (optional if {@code defaultValue} is provided)
     * @param defaultValue Value to return if input is empty or conversion fails
     * @return The converted value, or {@code defaultValue} | 변환된 값 또는 {@code defaultValue}
     */
    @SuppressWarnings({ "unchecked", "null" })
    static <V, T> T convert(V value, Class<T> castClass, T defaultValue, boolean emptyAsDefault) {
        // 기본값을 준 호출만 빈 값(공백 문자열·빈 컬렉션 등)을 기본값으로 바꾼다. 기본값 없는 호출은 null 만 null
        if (emptyAsDefault ? S2Util.isEmpty(value) : value == null) {
            return defaultValue;
        }

        // 대상 클래스 결정 (원본 우선순위 유지)
        Class<T> castCls = null;
        if (defaultValue != null) {
            castCls = (Class<T>) targetTypeOf(defaultValue);
        } else if (castClass != null) {
            castCls = castClass;
        } else if (value != null) {
            castCls = (Class<T>) value.getClass();
        }

        if (castCls == null) {
            return defaultValue;
        }

        try {
            // Fast-Path: 이미 타입 일치 시 즉시 반환
            if (castCls.isInstance(value)) {
                return castCls.cast(value);
            }

            if (value instanceof java.util.Optional<?> optional) {
                return optional.isPresent() ? convert(optional.get(), castCls, defaultValue, emptyAsDefault) : defaultValue;
            }

            // 정수 타입: 소수점이 있거나 범위를 넘는 값은 잘라 내거나 넘치게 하지 않고 변환 실패(기본값)로 본다 (3.7 → 3, 1e10 → 음수 방지)
            if (castCls == int.class || castCls == Integer.class) {
                Long l = toExactLong(value);
                return l != null && l >= Integer.MIN_VALUE && l <= Integer.MAX_VALUE ? (T) Integer.valueOf(l.intValue()) : defaultValue;
            }
            if (castCls == long.class || castCls == Long.class) {
                Long l = toExactLong(value);
                return l != null ? (T) l : defaultValue;
            }
            if (castCls == short.class || castCls == Short.class) {
                Long l = toExactLong(value);
                return l != null && l >= Short.MIN_VALUE && l <= Short.MAX_VALUE ? (T) Short.valueOf(l.shortValue()) : defaultValue;
            }
            if (castCls == byte.class || castCls == Byte.class) {
                Long l = toExactLong(value);
                return l != null && l >= Byte.MIN_VALUE && l <= Byte.MAX_VALUE ? (T) Byte.valueOf(l.byteValue()) : defaultValue;
            }
            // 글자는 BigDecimal 로도 읽히는 것만 받는다. Double.valueOf 는 "NaN"·"Infinity"·"10d" 도 받는데, NaN 은 모든 크기 비교가 거짓이라 요청 값이
            // 범위 검사(v < 0 || v > 100)를 빠져나간다. 범위를 넘어 무한대가 되는 값도 변환 실패(원래 NaN·무한대인 숫자는 그대로)
            if (castCls == float.class || castCls == Float.class) {
                Number n = value instanceof Number number ? number : toBigDecimal(value) == null ? null : Float.valueOf(value.toString().trim());
                return n != null && isConverted(value, n.floatValue()) ? (T) Float.valueOf(n.floatValue()) : defaultValue;
            }
            if (castCls == double.class || castCls == Double.class) {
                Number n = value instanceof Number number ? number : toBigDecimal(value) == null ? null : Double.valueOf(value.toString().trim());
                return n != null && isConverted(value, n.doubleValue()) ? (T) Double.valueOf(n.doubleValue()) : defaultValue;
            }
            if (castCls == BigDecimal.class) {
                BigDecimal d = toBigDecimal(value);
                return d != null ? (T) d : defaultValue;
            }
            if (castCls == java.math.BigInteger.class) {
                java.math.BigInteger i = toExactBigInteger(toBigDecimal(value));
                return i != null ? (T) i : defaultValue;
            }
            if (castCls == boolean.class || castCls == Boolean.class) {
                if (value instanceof Boolean b) {
                    return (T) b;
                }
                // 참: true·1·on·yes·y, 거짓: false·0·off·no·n (대소문자 무시, 체크박스 "on"·Y/N 플래그 포함). 그 밖은 변환 실패
                switch (value.toString().trim().toLowerCase(Locale.ROOT)) {
                    case "true", "1", "on", "yes", "y":
                        return (T) Boolean.TRUE;
                    case "false", "0", "off", "no", "n":
                        return (T) Boolean.FALSE;
                    default:
                        return defaultValue;
                }
            }
            if (castCls.isEnum() && value instanceof CharSequence name) {
                // 열거형은 상수 이름으로 (없는 이름은 변환 실패)
                for (T constant : castCls.getEnumConstants()) {
                    if (((Enum<?>) constant).name().equals(name.toString().trim())) {
                        return constant;
                    }
                }
                return defaultValue;
            }
            if (castCls == char.class || castCls == Character.class) {
                if (value instanceof Character) {
                    return (T) value;
                }
                return value instanceof CharSequence text && text.length() == 1 ? (T) (Character) text.charAt(0) : defaultValue;
            }
            // Common-Path: 문자열 및 기타
            if (castCls == String.class) {
                return HAS_TEXT_FORM.get(S2Cache.getRealClass(value)) ? (T) value.toString() : defaultValue;
            }

            // 기본값이 있으면 관계없는 타입도 변환 실패로 보고 기본값
            if (defaultValue != null) {
                return defaultValue;
            }

            // 기타 타입: 직접 캐스트 (불일치 시 ClassCastException throw, 원본 유지)
            return castCls.cast(value);
        } catch (NumberFormatException e) {
            // 숫자 변환 실패 시 기본값 반환 (원본 유지, 로그 없음)
            return defaultValue;
        }
    }

    /** 이 클래스의 {@code toString()} 이 값을 나타내는지. 배열·컬렉션·맵과 {@code toString()} 을 정하지 않은 객체의 것은 디버깅용 표시일 뿐이다 */
    private static final ClassValue<Boolean> HAS_TEXT_FORM = new ClassValue<>() {
        @Override
        protected Boolean computeValue(Class<?> type) {
            if (type.isArray() || java.util.Collection.class.isAssignableFrom(type) || java.util.Map.class.isAssignableFrom(type)) {
                return false;
            }
            try {
                return type.getMethod("toString").getDeclaringClass() != Object.class;
            } catch (NoSuchMethodException e) {
                return false;
            }
        }
    };

    /** 결과가 유한한지. 원래 NaN·무한대인 Double·Float 를 바꾼 것이면 그대로 받는다 */
    private static boolean isConverted(Object value, double result) {
        return Double.isFinite(result) || (value instanceof Double || value instanceof Float) && !Double.isFinite(((Number) value).doubleValue());
    }

    /**
     * 정수로 정확히 바꿀 수 있으면 long, 소수점이 있거나 long 범위를 넘거나 숫자가 아니면 null.
     */
    private static Long toExactLong(Object value) {
        if (value instanceof Integer || value instanceof Long || value instanceof Short || value instanceof Byte) {
            return ((Number) value).longValue();
        }
        BigDecimal d = toBigDecimal(value);
        if (d == null) {
            return null;
        }
        try {
            return d.longValueExact();
        } catch (ArithmeticException e) {
            return null;
        }
    }

    /** 숫자로 읽을 글자의 최대 길이. BigDecimal 은 자릿수의 제곱만큼 걸려(1만 자 약 1ms, 100만 자 약 9초) 긴 요청 값 하나가 스레드를 붙잡는다 */
    private static final int MAX_NUMBER_LENGTH = 10_000;

    /** 지수 표기로 덧붙일 수 있는 0 의 최대 개수(짧은 "1e9999999" 가 천만 자리 정수가 되지 않도록) */
    private static final int MAX_EXPONENT_ZEROS = 1000;

    /**
     * 정수로 정확히 나타낼 수 있는 값만 BigInteger 로. 소수부가 있거나 지수로 0 을 {@link #MAX_EXPONENT_ZEROS} 개보다 많이 붙이면(scale &lt; -MAX_EXPONENT_ZEROS) null.
     * toBigIntegerExact() 는 "1e-99999999" 처럼 scale 이 큰 값에서 10^scale 을 계산해 수십 초 걸리므로 scale 을 먼저 본다.
     */
    private static java.math.BigInteger toExactBigInteger(BigDecimal d) {
        if (d == null) {
            return null;
        }
        if (d.signum() == 0) {
            return java.math.BigInteger.ZERO;
        }
        // 음수 scale = 지수로 붙는 0 의 개수(지수 없이 적은 정수는 scale 이 0 이라 통과)
        if (d.scale() < -MAX_EXPONENT_ZEROS) {
            return null;
        }
        if (d.scale() > 0) {
            // 소수부의 끝 0 을 떼고도 소수부가 남으면 정수가 아님("1.50" → 1.5)
            d = d.stripTrailingZeros();
            if (d.scale() > 0) {
                return null;
            }
        }
        return d.toBigIntegerExact();
    }

    /**
     * 숫자·숫자 문자열(앞뒤 공백 허용)을 BigDecimal 로. NaN·무한대·숫자가 아니거나 {@link #MAX_NUMBER_LENGTH} 자를 넘으면 null.
     */
    private static BigDecimal toBigDecimal(Object value) {
        try {
            if (value instanceof BigDecimal d) {
                return d;
            }
            if (value instanceof java.math.BigInteger i) {
                return new BigDecimal(i);
            }
            // Double·Float 도 글자를 거친다 — float 를 double 로 넓히면 0.1f 가 0.10000000149011612 가 된다(NaN·무한대는 아래에서 null)
            String text = value.toString().trim();
            return text.length() > MAX_NUMBER_LENGTH ? null : new BigDecimal(text);
        } catch (NumberFormatException e) {
            return null;
        }
    }

    /**
     * 기본값이 뜻하는 목표 타입. 구현 클래스를 그대로 쓰면 {@code List.of()} 기본값이 {@code ArrayList} 값을, 본문 있는 열거형 상수가
     * 같은 열거형의 다른 상수를 받지 못하므로 컬렉션은 인터페이스로, 열거형은 선언한 타입으로 넓힌다.
     */
    private static Class<?> targetTypeOf(Object defaultValue) {
        if (defaultValue instanceof Enum<?> constant) {
            return constant.getDeclaringClass();
        }
        if (defaultValue instanceof java.util.List) {
            return java.util.List.class;
        }
        if (defaultValue instanceof java.util.Set) {
            return java.util.Set.class;
        }
        if (defaultValue instanceof java.util.Map) {
            return java.util.Map.class;
        }
        if (defaultValue instanceof java.util.Queue) {
            return java.util.Queue.class;
        }
        return defaultValue.getClass();
    }

}
