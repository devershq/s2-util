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

import java.lang.reflect.Method;
import java.util.Arrays;
import java.util.Collection;
import java.util.Objects;
import java.util.Optional;

/**
 * Reads an uploaded file (Spring's {@code MultipartFile}) the way the browser sees a file input: as its file name, or
 * as no value when nothing was chosen.
 *
 * <p>
 * <b>[한국어 설명]</b>
 * </p>
 * 올린 파일(Spring 의 {@code MultipartFile})을 브라우저의 파일 칸과 같은 값(파일 이름, 고르지 않았으면 빈 값)으로 읽습니다.
 * 이 모듈은 {@code spring-web} 에 의존하지 않으므로 인터페이스 이름으로 찾습니다.
 */
final class S2UploadedFile {

    private static final String TYPE_NAME = "org.springframework.web.multipart.MultipartFile";

    private S2UploadedFile() {}

    /** {@code MultipartFile} 의 공개 메서드. 구현 클래스는 비공개일 수 있어 인터페이스에서 찾는다 */
    private record Methods(Method isEmpty, Method fileName) {
    }

    private static final ClassValue<Optional<Methods>> METHODS = new ClassValue<>() {
        @Override
        protected Optional<Methods> computeValue(Class<?> type) {
            for (Class<?> c = type; c != null; c = c.getSuperclass()) {
                for (Class<?> each : c.getInterfaces()) {
                    Class<?> found = find(each);
                    if (found != null) {
                        try {
                            return Optional.of(new Methods(found.getMethod("isEmpty"), found.getMethod("getOriginalFilename")));
                        } catch (NoSuchMethodException e) {
                            return Optional.empty();
                        }
                    }
                }
            }
            return Optional.empty();
        }

        private Class<?> find(Class<?> type) {
            if (TYPE_NAME.equals(type.getName())) {
                return type;
            }
            for (Class<?> each : type.getInterfaces()) {
                Class<?> found = find(each);
                if (found != null) {
                    return found;
                }
            }
            return null;
        }
    };

    private static boolean isFile(Object value) {
        return value != null && METHODS.get(value.getClass()).isPresent();
    }

    /**
     * 내장 규칙·조건이 판정할 값. 파일이면 이름(고르지 않았거나 내용이 없으면 null), 파일 목록이면 고른 파일의 이름 목록, 그 밖은 그대로.
     */
    static Object nameOf(Object value) {
        Collection<?> elements = value instanceof Collection<?> collection ? collection
                : value instanceof Object[] array ? Arrays.asList(array) : null;
        if (elements == null) {
            return isFile(value) ? read(value) : value;
        }
        if (elements.stream().noneMatch(S2UploadedFile::isFile)) {
            return value;
        }
        // 고르지 않은 칸은 브라우저가 세지 않으므로 뺀다(빈 칸 하나만 와도 Spring 은 빈 파일이 든 목록을 만든다)
        return elements.stream().map(e -> isFile(e) ? read(e) : e).filter(Objects::nonNull).toList();
    }

    private static Object read(Object file) {
        try {
            Methods methods = METHODS.get(file.getClass()).orElseThrow();
            if ((boolean) methods.isEmpty().invoke(file)) {
                return null;
            }
            // 내용은 있는데 이름이 빈 요청(직접 만든 것)은 객체 그대로 둔다 — 빈 값으로 보면 확장자 규칙을 그냥 통과한다
            return methods.fileName().invoke(file) instanceof String name && !S2Whitespace.isBlank(name) ? name : file;
        } catch (ReflectiveOperationException e) {
            return file;
        }
    }
}
