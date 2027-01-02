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
package io.github.devers2.s2util.validation;

import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.lang.reflect.Modifier;
import java.lang.reflect.RecordComponent;
import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import io.github.devers2.s2util.core.S2Util;
import io.github.devers2.s2util.log.S2LogManager;
import io.github.devers2.s2util.log.S2Logger;

/**
 * Warns once when a validated field name does not exist on the target class (e.g. a typo), since such a field always
 * reads as {@code null} and its non-required rules never run.
 *
 * <p>
 * <b>[한국어 설명]</b>
 * </p>
 * 검증 필드명이 대상 클래스에 없을 때(오타 등) 한 번 경고합니다. 그런 필드는 항상 {@code null}로 읽혀 필수 외 규칙이 실행되지 않기 때문입니다.
 */
final class S2PropertyCheck {

    private static final S2Logger logger = S2LogManager.getLogger(S2PropertyCheck.class);

    /** 클래스별로 이미 확인한 필드명 (ClassValue 라 클래스가 언로드되면 함께 정리됨) */
    private static final ClassValue<Set<String>> CHECKED = namesByClass();

    /** 클래스별로 이미 확인한, 조건·비교 대상으로 적은 필드명 */
    private static final ClassValue<Set<String>> CHECKED_REFERENCES = namesByClass();

    /** 클래스별로 이미 알린, 비교하지 못한 날짜 규칙 */
    private static final ClassValue<Set<String>> NOT_COMPARED = namesByClass();

    private static ClassValue<Set<String>> namesByClass() {
        return new ClassValue<>() {
            @Override
            protected Set<String> computeValue(Class<?> type) {
                return ConcurrentHashMap.newKeySet();
            }
        };
    }

    private S2PropertyCheck() {
    }

    /**
     * Logs a warning (once per class and field) if the first segment of {@code fieldName} is not a readable property
     * of {@code target}, or a segment has a shape that is never readable, such as {@code items[0]name} or
     * {@code items[x]}. Maps, collections, arrays and {@code Optional} are not checked.
     *
     * <p>
     * <b>[한국어 설명]</b>
     * </p>
     * {@code fieldName}의 첫 마디가 {@code target}의 읽을 수 있는 속성이 아니거나 {@code items[0]name}·{@code items[x]} 처럼 읽을 수 없는
     * 모양의 마디가 있으면 경고를 남깁니다(클래스·필드당 한 번). Map·컬렉션·배열·{@code Optional}은 확인하지 않습니다.
     *
     * @param target    The validated object | 검증 대상
     * @param fieldName The declared field name | 선언한 필드명
     */
    static void warnIfMissing(Object target, String fieldName) {
        if (target == null || isOpaque(target)) {
            return;
        }
        Class<?> type = target.getClass();
        Set<String> checked = CHECKED.get(type);
        // 이미 본 이름이 대부분이다 — add 는 있는 값이어도 락을 잡을 수 있어 먼저 본다
        if (checked.contains(fieldName) || !checked.add(fieldName)) {
            return;
        }
        if (firstSegment(fieldName).isEmpty() || mayHave(target, fieldName)) {
            return;
        }
        if (S2Util.isKorean()) {
            logger.warn("검증 필드 '{}'를 {} 에서 찾을 수 없습니다. 항상 빈 값으로 처리되어 필수 외 규칙이 실행되지 않습니다(필드명 오타 확인).",
                    fieldName, type.getName());
        } else {
            logger.warn("Validated field '{}' was not found on {}. It always reads as empty, so its non-required rules never "
                    + "run (check the field name).", fieldName, type.getName());
        }
    }

    /**
     * Logs a warning (once per class and name) if a condition or a {@code DATE_AFTER}/{@code DATE_BEFORE}/
     * {@code EQUALS_FIELD} criterion names a field that neither {@code owner} nor any outer object has.
     *
     * <p>
     * <b>[한국어 설명]</b>
     * </p>
     * 조건이나 비교 대상으로 적은 필드가 {@code owner} 에도 바깥 객체에도 없으면 경고를 남깁니다(클래스·이름당 한 번). 늘 빈 값으로 읽혀
     * 조건부 규칙이나 날짜 비교가 조용히 빠지기 때문입니다.
     *
     * @param reference    The name as declared | 선언한 이름
     * @param owner        The object holding the field being judged (a row, for a wildcard field) | 판정하는 필드를 가진 객체(와일드카드면 행)
     * @param parent       The object holding the rows, or {@code null} | 행들을 가진 객체, 행이 아니면 null
     * @param outerTargets Outer objects | 바깥 객체들
     */
    static void warnIfNowhere(Object reference, Object owner, Object parent, List<Object> outerTargets) {
        if (owner == null) {
            return;
        }
        String name = String.valueOf(reference);
        Set<String> checked = CHECKED_REFERENCES.get(owner.getClass());
        if (checked.contains(name) || !checked.add(name)) {
            return;
        }
        if (firstSegment(name).isEmpty() || mayHave(owner, name) || mayHave(parent, name)
                || outerTargets.stream().anyMatch(outer -> mayHave(outer, name))) {
            return;
        }
        if (S2Util.isKorean()) {
            logger.warn("조건이나 비교 대상으로 쓴 필드 '{}'를 {} 에서 찾을 수 없습니다. 항상 빈 값으로 처리되어 조건부 규칙이나 날짜 비교가 "
                    + "실행되지 않을 수 있습니다(필드명 오타 확인).", name, owner.getClass().getName());
        } else {
            logger.warn("Field '{}' used in a condition or comparison was not found on {}. It always reads as empty, so the "
                    + "conditional rules or the date comparison may never run (check the field name).", name, owner.getClass().getName());
        }
    }

    /**
     * Logs a warning (once per class and rule) that a {@code DATE_AFTER}/{@code DATE_BEFORE} rule passed without comparing,
     * because a value has a type that is not a date or time, or a time of day met a date. Only the types are logged, not the values.
     *
     * <p>
     * <b>[한국어 설명]</b>
     * </p>
     * {@code DATE_AFTER}/{@code DATE_BEFORE} 규칙이 비교하지 못하고 통과했음을 알립니다(클래스·규칙당 한 번). 날짜·시각이 아닌 타입이거나
     * 시각과 날짜를 섞은 경우입니다. 값은 남기지 않고 타입만 적습니다.
     *
     * @param rule        The rule | 규칙
     * @param owner       The object holding the field | 필드를 가진 객체
     * @param value       The field value | 필드 값
     * @param targetValue The value to compare with | 비교 대상 값
     */
    static void warnNotCompared(S2Rule rule, Object owner, Object value, Object targetValue) {
        String name = rule.field != null ? String.valueOf(rule.field.getName()) : "";
        if (owner == null || !NOT_COMPARED.get(owner.getClass()).add(name + ' ' + rule.getRuleType() + ' ' + rule.getCheckValue())) {
            return;
        }
        String types = value.getClass().getSimpleName() + ", " + targetValue.getClass().getSimpleName();
        if (S2Util.isKorean()) {
            logger.warn("필드 '{}' 의 {} 규칙이 '{}' 와 비교하지 못하고 통과시켰습니다(타입: {}). 날짜·일시·년월·연도끼리나 시각끼리만 비교합니다. "
                    + "글자로 받는 날짜는 DATE 규칙을 함께 달면 형식을 검사합니다.", name, rule.getRuleType(), rule.getCheckValue(), types);
        } else {
            logger.warn("Field '{}': {} passed without comparing with '{}' (types: {}). Only dates, date-times, months and years, or "
                    + "two times of day, can be compared. For dates received as text, add the DATE rule to check the format.",
                    name, rule.getRuleType(), rule.getCheckValue(), types);
        }
    }

    /** 클래스만 보고는 어떤 속성이 있는지 알 수 없는 객체 */
    private static boolean isOpaque(Object target) {
        return target instanceof Map || target instanceof Collection || target instanceof Optional || target.getClass().isArray();
    }

    /** 이 객체에서 이름을 읽을 수 있을지. 첫 마디의 속성이 있는지와 마디의 모양만 본다 */
    private static boolean mayHave(Object target, String name) {
        return target != null
                && (isOpaque(target) || hasProperty(target.getClass(), firstSegment(name)) && !hasUnreadablePart(target, name));
    }

    /** 점으로 나눈 마디: 이름 뒤에 괄호(번호 {@code [0]}, Map 의 키 {@code [mail.host]}, 비교 대상이면 {@code []})만 올 수 있다 */
    private static final Pattern READABLE_PART = Pattern.compile("[^.\\[\\]]*(?:\\[[^\\[\\]]*\\])*");

    /** 번호가 아닌 것을 적은 괄호. Map 에서만 읽는다 */
    private static final Pattern MAP_KEY = Pattern.compile("\\[(?!\\d*\\])");

    /**
     * 점이 빠지거나({@code items[0]name}) 괄호가 닫히지 않거나({@code items[0.name}) 번호가 아닌 것을 적어({@code items[x].name}) 늘 빈
     * 값으로 읽히는 마디가 있는지. Map 은 어떤 글자든 키가 될 수 있으므로, 그 마디나 괄호를 가진 객체가 Map 이거나 아직 없으면 false.
     */
    private static boolean hasUnreadablePart(Object target, String name) {
        Matcher part = READABLE_PART.matcher(name);
        for (int start = 0; start <= name.length(); start = part.end() + 1) {
            part.region(start, name.length()).lookingAt(); // 이름이 빈 마디도 맞으므로 늘 찾는다
            if (part.end() < name.length() && name.charAt(part.end()) != '.') {
                Object holder = start == 0 ? target : S2Util.getValue(target, name.substring(0, start - 1));
                return holder != null && !isOpaque(holder);
            }
        }
        for (Matcher key = MAP_KEY.matcher(name); key.find();) {
            Object holder = S2Rule.unwrapOptional(S2Util.getValue(target, name.substring(0, key.start())));
            if (holder != null && !(holder instanceof Map)) {
                return true;
            }
        }
        return false;
    }

    private static String firstSegment(String fieldName) {
        int end = fieldName.length();
        int dot = fieldName.indexOf('.');
        int bracket = fieldName.indexOf('[');
        if (dot >= 0) {
            end = dot;
        }
        if (bracket >= 0 && bracket < end) {
            end = bracket;
        }
        return fieldName.substring(0, end);
    }

    static boolean hasProperty(Class<?> type, String property) {
        if (type.isRecord()) {
            for (RecordComponent component : type.getRecordComponents()) {
                if (component.getName().equals(property)) {
                    return true;
                }
            }
        }
        String suffix = Character.toUpperCase(property.charAt(0)) + property.substring(1);
        for (Method method : type.getMethods()) {
            if (method.getParameterCount() == 0 && !Modifier.isStatic(method.getModifiers())
                    && (method.getName().equals("get" + suffix) || method.getName().equals("is" + suffix)
                            || method.getName().equals(property))) {
                return true;
            }
        }
        for (Class<?> c = type; c != null && c != Object.class; c = c.getSuperclass()) {
            for (Field field : c.getDeclaredFields()) {
                if (field.getName().equals(property)) {
                    return true;
                }
            }
        }
        return false;
    }
}
