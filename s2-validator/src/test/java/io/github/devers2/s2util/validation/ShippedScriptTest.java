package io.github.devers2.s2util.validation;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;

import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.Test;

/**
 * The {@code s2.validator.js} in the jar is the source with its comment lines blanked out, at the same line numbers.
 *
 * <p>
 * <b>[한국어 설명]</b>
 * </p>
 * jar 에 든 {@code s2.validator.js} 는 원본에서 주석 줄만 비운 것이고 줄 번호가 같은지 확인합니다. 코드가 그대로 동작하는지는 이 파일을 읽는 다른 시험들이 봅니다.
 */
class ShippedScriptTest {

    private static final String SCRIPT = "META-INF/resources/s2-util/js/s2.validator.js";

    @Test
    void onlyCommentLinesAreBlanked() throws IOException {
        String shipped;
        try (InputStream is = ShippedScriptTest.class.getResourceAsStream("/" + SCRIPT)) {
            shipped = new String(is.readAllBytes(), StandardCharsets.UTF_8);
        }
        String[] copy = shipped.split("\n", -1);
        String[] source = Files.readString(Path.of("src/main/resources", SCRIPT)).split("\n", -1);
        Assertions.assertEquals(source.length, copy.length, "줄 수");
        boolean inComment = false;
        for (int i = 0; i < source.length; i++) {
            String line = source[i].trim();
            boolean comment = inComment || line.startsWith("//") || line.startsWith("/*");
            if (!copy[i].equals(source[i]) && !copy[i].contains("Documented source")) {
                Assertions.assertTrue(comment && copy[i].isEmpty(), (i + 1) + "번째 줄: " + source[i]);
            }
            inComment = (inComment || line.startsWith("/*")) && !line.endsWith("*/");
        }
        Assertions.assertTrue(shipped.contains("Licensed under the Apache License"), "저작권 주석은 남는다");
        Assertions.assertTrue(shipped.contains("https://github.com/devershq/s2-util"), "원본 주소");
        Assertions.assertTrue(shipped.length() < String.join("\n", source).length() * 0.6, "주석이 비워지지 않음");
    }
}
