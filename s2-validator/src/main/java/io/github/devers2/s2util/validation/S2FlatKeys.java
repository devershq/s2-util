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

import java.util.HashMap;
import java.util.IdentityHashMap;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Optional;

/**
 * Collects the rows of a list, or the properties of an object, that a {@link Map} holds only under flattened keys. Form
 * parameters arrive this way ({@code items[0].qty}, {@code address.zip}). One instance serves one validation run.
 *
 * <p>
 * <b>[한국어 설명]</b>
 * </p>
 * {@link Map} 에 펼친 키로만 들어 있는 목록의 행이나 객체의 속성을 모읍니다. 폼 파라미터 맵이 이런 모양입니다({@code items[0].qty},
 * {@code address.zip}). 검증을 한 번 실행할 때마다 새로 만들어 씁니다.
 */
final class S2FlatKeys {

    /** 목록의 행(번호 → 행)이나 Map 의 항목(키 → 값) */
    private static final class Rows extends LinkedHashMap<String, Object> {
        private static final long serialVersionUID = 1L;
    }

    /** 객체나 행의 속성들. {@code items[0]} 키의 값(Map 일 수도 있음)과 구별한다 */
    private static final class Properties extends LinkedHashMap<String, Object> {
        private static final long serialVersionUID = 1L;
    }

    /** 키가 이보다 많은 Map 은 모은 것을 담아 둔다. 행마다 모든 키를 다시 훑으면 요청이 보낸 키 수의 제곱으로 느려진다 */
    private static final int MANY_KEYS = 16;

    /** Map(같은 객체) → 이름 → 모은 것 */
    private final Map<Object, Map<String, Optional<Map<String, Object>>>> collected = new IdentityHashMap<>();

    /**
     * 목록이면 행 번호({@code "0"}) → 행, {@code Map} 이면 괄호에 적은 키({@code "A1"}) → 값, 객체면 속성 → 값. 그런 키가 없거나 {@code owner} 가
     * {@code Map} 이 아니면 null.
     * 행은 브라우저와 같이 키가 처음 나온 순서이고, 번호를 자리로 쓰는 목록을 만들지 않는다 — 요청이 {@code items[2000000000]} 을 보내면
     * 메모리가 모자라게 된다.
     *
     * @param owner 값을 읽을 객체
     * @param name  목록이나 객체의 이름(items, address)
     */
    Map<String, Object> find(Object owner, String name) {
        if (!(owner instanceof Map<?, ?> map)) {
            return null;
        }
        try {
            if (map.size() <= MANY_KEYS) {
                return collect(map, name);
            }
            return collected.computeIfAbsent(map, m -> new HashMap<>())
                    .computeIfAbsent(name, n -> Optional.ofNullable(collect(map, n))).orElse(null);
        } catch (UnsupportedOperationException e) {
            return null; // 훑어보기를 지원하지 않는 Map
        }
    }

    /**
     * 조건이 목록이나 객체 자체를 볼 때({@code when("items", EMPTY)})의 값: 목록이면 행들, 객체나 {@code Map} 이면 그 속성들. 안쪽 키가 없으면 null.
     * 이름의 마디를 하나씩 따라간다 — 이름 전체로 찾으면 행마다 다른 이름({@code others[3].type})이 모든 키를 다시 훑는다.
     */
    Object valueOf(Object owner, String name) {
        if (!(owner instanceof Map)) {
            return null;
        }
        int end = 0;
        while (end < name.length() && name.charAt(end) != '.' && name.charAt(end) != '[') {
            end++;
        }
        Map<String, Object> found = find(owner, name.substring(0, end));
        if (found == null) {
            return null;
        }
        if (end == name.length()) {
            return found instanceof Rows && isNumber(found.keySet().iterator().next()) ? found.values() : found;
        }
        if (name.charAt(end) == '.') {
            return valueOf(found, name.substring(end + 1));
        }
        int close = name.indexOf(']', end);
        if (close < 0 || !(found.get(name.substring(end + 1, close)) instanceof Properties row)) {
            return null; // 값 하나인 행은 이름 그대로 읽힌다
        }
        String rest = name.substring(close + 1);
        return rest.isEmpty() ? row : valueOf(row, rest.startsWith(".") ? rest.substring(1) : rest);
    }

    private static Map<String, Object> collect(Map<?, ?> map, String name) {
        Map<String, Object> rows = new Rows();
        Map<String, Object> properties = new Properties();
        int end = name.length();
        for (Map.Entry<?, ?> entry : map.entrySet()) {
            if (!(entry.getKey() instanceof String key) || key.length() <= end + 1 || !key.startsWith(name)) {
                continue;
            }
            if (key.charAt(end) == '.') {
                properties.put(key.substring(end + 1), entry.getValue());
                continue;
            }
            int close = key.charAt(end) == '[' ? key.indexOf(']', end) : -1;
            if (close <= end + 1) {
                continue;
            }
            String row = key.substring(end + 1, close);
            if (close + 1 == key.length()) {
                // tags[0]: 행이 값 하나
                if (!(rows.get(row) instanceof Properties)) {
                    rows.put(row, entry.getValue());
                }
            } else if (key.charAt(close + 1) == '.' || key.charAt(close + 1) == '[') {
                if (!(rows.get(row) instanceof Properties)) {
                    rows.put(row, new Properties());
                }
                ((Properties) rows.get(row)).put(key.substring(key.charAt(close + 1) == '.' ? close + 2 : close + 1), entry.getValue());
            }
        }
        if (!rows.isEmpty()) {
            return rows;
        }
        return properties.isEmpty() ? null : properties;
    }

    /** {@link #find} 가 돌려준 행의 번호. 번호가 아니거나 정수로 읽을 수 없게 길면 {@code fallback} */
    static int rowNumber(Object row, int fallback) {
        String digits = String.valueOf(row);
        return digits.length() < 10 && isNumber(digits) ? Integer.parseInt(digits) : fallback;
    }

    private static boolean isNumber(String text) {
        return !text.isEmpty() && text.chars().allMatch(c -> c >= '0' && c <= '9');
    }

}
