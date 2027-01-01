package io.github.devers2.s2util.validation;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;

import java.io.ByteArrayInputStream;
import java.io.File;
import java.io.InputStream;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.web.multipart.MultipartFile;

/** 올린 파일(MultipartFile)을 브라우저의 파일 칸과 같은 값(파일 이름, 고르지 않았으면 빈 값)으로 판정하는지 확인한다. */
public class UploadedFileTest {

    /** Spring 의 구현(StandardMultipartFile)처럼 공개되지 않은 클래스 */
    private record Upload(String fileName, byte[] bytes) implements MultipartFile {

        @Override
        public String getName() {
            return "file";
        }

        @Override
        public String getOriginalFilename() {
            return fileName;
        }

        @Override
        public String getContentType() {
            return null;
        }

        @Override
        public boolean isEmpty() {
            return bytes.length == 0;
        }

        @Override
        public long getSize() {
            return bytes.length;
        }

        @Override
        public byte[] getBytes() {
            return bytes;
        }

        @Override
        public InputStream getInputStream() {
            return new ByteArrayInputStream(bytes);
        }

        @Override
        public void transferTo(File dest) {
            throw new UnsupportedOperationException();
        }
    }

    /** 파일을 고르지 않고 제출하면 Spring 은 null 이 아니라 이 객체를 넣는다 */
    private static final MultipartFile NOT_CHOSEN = new Upload("", new byte[0]);

    private static MultipartFile file(String name) {
        return new Upload(name, new byte[] { 1 });
    }

    private static List<String> failed(S2Validator<Map<String, Object>> validator, Object value) {
        List<String> rules = new ArrayList<>();
        validator.validate(Map.of("file", value), error -> rules.add(error.errorCode()), Locale.KOREAN);
        return rules;
    }

    private static S2Validator<Map<String, Object>> rule(S2RuleType type, Object criterion) {
        return S2Validator.<Map<String, Object>>builder().field("file", "첨부 파일").rule(type, criterion).build();
    }

    private static S2Validator<Map<String, Object>> required() {
        return S2Validator.<Map<String, Object>>builder().field("file", "첨부 파일").rule(S2RuleType.REQUIRED).build();
    }

    @Test
    @DisplayName("고르지 않은 파일은 REQUIRED 를 통과하지 못하고, 다른 규칙은 빈 값으로 보아 통과한다")
    void aFileThatWasNotChosenIsNoValue() {
        assertEquals(1, failed(required(), NOT_CHOSEN).size());
        assertEquals(1, failed(required(), List.of(NOT_CHOSEN)).size());
        assertEquals(1, failed(required(), new MultipartFile[] { NOT_CHOSEN }).size());
        assertEquals(1, failed(required(), Optional.of(NOT_CHOSEN)).size());
        assertEquals(List.of(), failed(rule(S2RuleType.REGEX, ".*\\.png"), NOT_CHOSEN));

        assertEquals(List.of(), failed(required(), file("a.png")));
        assertEquals(List.of(), failed(required(), List.of(NOT_CHOSEN, file("a.png"))));
        // 규칙이 없는 필드의 기본 필수 검사도 같다
        assertEquals(1, failed(S2Validator.<Map<String, Object>>builder().field("file", "첨부 파일").build(), NOT_CHOSEN).size());
    }

    @Test
    @DisplayName("형식·길이 규칙은 파일 이름으로 판정한다(목록은 파일마다)")
    void textRulesSeeTheFileName() {
        S2Validator<Map<String, Object>> images = rule(S2RuleType.REGEX, ".*\\.(png|jpg)");
        assertEquals(List.of(), failed(images, file("a.png")));
        assertEquals(1, failed(images, file("a.exe")).size());
        assertEquals(List.of(), failed(images, List.of(file("a.png"), file("b.jpg"))));
        assertEquals(1, failed(images, List.of(file("a.png"), file("b.exe"))).size());
        assertEquals(List.of(), failed(rule(S2RuleType.MAX_LENGTH, 5), file("a.png")));
        assertEquals(1, failed(rule(S2RuleType.MAX_LENGTH, 4), file("a.png")).size());
        // 이름 없이 내용만 보낸 요청은 빈 값이 아니다 — 빈 값으로 보면 확장자 규칙을 그냥 통과한다
        assertEquals(1, failed(images, file("")).size());
        assertEquals(1, failed(images, file(" ")).size());
        assertEquals(List.of(), failed(required(), file("")));
    }

    @Test
    @DisplayName("개수 규칙은 고른 파일만 센다")
    void sizeRulesCountChosenFilesOnly() {
        assertEquals(List.of(), failed(rule(S2RuleType.MAX_SIZE, 1), List.of(file("a.png"), NOT_CHOSEN)));
        assertEquals(1, failed(rule(S2RuleType.MIN_SIZE, 2), List.of(file("a.png"), NOT_CHOSEN)).size());
        assertEquals(1, failed(rule(S2RuleType.MAX_SIZE, 1), List.of(file("a.png"), file("b.png"))).size());
        // 하나도 고르지 않은 칸 둘은 0개다
        assertEquals(List.of(), failed(rule(S2RuleType.MAX_SIZE, 1), List.of(NOT_CHOSEN, NOT_CHOSEN)));
    }

    @Test
    @DisplayName("조건도 고르지 않은 파일을 빈 값으로 본다")
    void conditionsSeeTheFileName() {
        S2Validator<Map<String, Object>> validator = S2Validator.<Map<String, Object>>builder()
                .field("caption", "설명").rule(S2RuleType.REQUIRED).when("file", S2Operator.NOT_EMPTY).build();
        List<String> errors = new ArrayList<>();
        validator.validate(Map.of("file", NOT_CHOSEN), error -> errors.add(error.fieldName()), Locale.KOREAN);
        assertEquals(List.of(), errors);
        validator.validate(Map.of("file", file("a.png")), error -> errors.add(error.fieldName()), Locale.KOREAN);
        assertEquals(List.of("caption"), errors);
    }

    @Test
    @DisplayName("람다는 파일 객체를 그대로 받는다(고르지 않은 파일도)")
    void lambdasReceiveTheFileItself() {
        List<Object> received = new ArrayList<>();
        S2Validator<Map<String, Object>> validator = S2Validator.<Map<String, Object>>builder()
                .field("file", "첨부 파일").rule((MultipartFile f) -> {
                    received.add(f);
                    return !f.isEmpty();
                }).build();
        assertEquals(1, failed(validator, NOT_CHOSEN).size());
        assertSame(NOT_CHOSEN, received.get(0));
    }
}
