package io.github.devers2.validator.plugin;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.io.DataInputStream;
import java.io.IOException;

import org.junit.jupiter.api.Test;

/**
 * 플러그인 클래스가 Java 17 용인지 확인한다. 빌드 파일에서 버전을 정하지 않으면 Gradle 을 띄운 JDK 버전으로 컴파일되어, 그보다 낮은 JDK 로
 * Gradle 을 돌리는 프로젝트가 플러그인을 적용할 때 {@code UnsupportedClassVersionError} 로 실패한다.
 */
public class PluginBytecodeVersionTest {

    private static final int JAVA_17 = 61;

    @Test
    void pluginRunsOnJava17() throws IOException {
        try (var in = new DataInputStream(S2ValidatorPlugin.class.getResourceAsStream("S2ValidatorPlugin.class"))) {
            assertEquals(0xCAFEBABE, in.readInt());
            in.readUnsignedShort(); // 부 버전
            assertEquals(JAVA_17, in.readUnsignedShort());
        }
    }
}
