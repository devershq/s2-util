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

import java.util.LinkedHashMap;
import java.util.Map;

/**
 * Collects the rows of a list, or the properties of an object, that a {@link Map} holds only under flattened keys. Form
 * parameters arrive this way ({@code items[0].qty}, {@code address.zip}).
 *
 * <p>
 * <b>[한국어 설명]</b>
 * </p>
 * {@link Map} 에 펼친 키로만 들어 있는 목록의 행이나 객체의 속성을 모읍니다. 폼 파라미터 맵이 이런 모양입니다({@code items[0].qty},
 * {@code address.zip}).
 */
final class S2FlatKeys {

    /** 펼친 키에서 모은 행 하나의 속성들. {@code items[0]} 키의 값(Map 일 수도 있음)과 구별한다 */
    private static final class Properties extends LinkedHashMap<String, Object> {
        private static final long serialVersionUID = 1L;
    }

    private S2FlatKeys() {
    }

    /**
     * 목록이면 행 번호({@code "0"}) → 행, 객체면 속성 → 값. 그런 키가 없거나 {@code Map} 이 아니면 null.
     * 행은 브라우저와 같이 키가 처음 나온 순서이고, 번호를 자리로 쓰는 목록을 만들지 않는다 — 요청이 {@code items[2000000000]} 을 보내면
     * 메모리가 모자라게 된다.
     *
     * @param owner 값을 읽을 객체
     * @param name  목록이나 객체의 이름(items, address)
     */
    static Map<String, Object> find(Object owner, String name) {
        if (!(owner instanceof Map<?, ?> map)) {
            return null;
        }
        Map<String, Object> rows = new LinkedHashMap<>();
        Map<String, Object> properties = new LinkedHashMap<>();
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
            if (close < 0 || !isDigits(key, end + 1, close)) {
                continue;
            }
            String row = key.substring(end + 1, close);
            if (close + 1 == key.length()) {
                // tags[0]: 행이 값 하나
                if (!(rows.get(row) instanceof Properties)) {
                    rows.put(row, entry.getValue());
                }
            } else if (key.charAt(close + 1) == '.') {
                if (!(rows.get(row) instanceof Properties)) {
                    rows.put(row, new Properties());
                }
                ((Properties) rows.get(row)).put(key.substring(close + 2), entry.getValue());
            }
        }
        if (!rows.isEmpty()) {
            return rows;
        }
        return properties.isEmpty() ? null : properties;
    }

    /** {@link #find} 가 돌려준 행의 번호. 정수로 읽을 수 없게 길면 {@code fallback} */
    static int rowNumber(Object row, int fallback) {
        String digits = String.valueOf(row);
        return digits.length() < 10 && isDigits(digits, 0, digits.length()) ? Integer.parseInt(digits) : fallback;
    }

    private static boolean isDigits(String text, int from, int to) {
        for (int i = from; i < to; i++) {
            if (text.charAt(i) < '0' || text.charAt(i) > '9') {
                return false;
            }
        }
        return from < to;
    }

}
