package io.github.devers2.s2util.core;

import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/**
 * "(이)랑" 조사 자동 완성 — 받침이 있으면 "이랑", 없으면 "랑"(ㄹ 받침도 "이랑"). 이어서 "(으)로부터"·"(이)라고".
 */
class S2JosaRangTest {

    @Test
    @DisplayName("(이)랑: 받침 유무에 맞춰 자동 완성")
    void rang() {
        Assertions.assertEquals("한마디랑", S2StringUtil.appendJosa("한마디", "이랑"));
        Assertions.assertEquals("한마디랑", S2StringUtil.appendJosa("한마디", "랑"));
        Assertions.assertEquals("멍석이랑", S2StringUtil.appendJosa("멍석", "랑"));
        Assertions.assertEquals("깃발이랑", S2StringUtil.appendJosa("깃발", "랑"));
        Assertions.assertEquals("멍석이랑 한마디랑", S2StringUtil.formatMessage("{0|랑} {1|이랑}", "멍석", "한마디"));
    }

    @Test
    @DisplayName("(이)랑: 한글이 아닌 끝 글자는 두 형태를 함께 표시")
    void rangNonHangul() {
        Assertions.assertEquals("ABC(이)랑", S2StringUtil.appendJosa("ABC", "랑"));
    }

    @Test
    @DisplayName("(으)로부터·(이)라고: 받침 유무에 맞춰 자동 완성(로부터는 ㄹ 받침도 로부터)")
    void compoundParticles() {
        Assertions.assertEquals("서울로부터 부산으로부터 대구로부터",
                S2StringUtil.formatMessage("{0|으로부터} {1|로부터} {2|으로부터}", "서울", "부산", "대구"));
        Assertions.assertEquals("멍석이라고 한마디라고", S2StringUtil.formatMessage("{0|라고} {1|이라고}", "멍석", "한마디"));
        Assertions.assertEquals("ABC(으)로부터", S2StringUtil.appendJosa("ABC", "로부터"));
        Assertions.assertEquals("ABC(이)라고", S2StringUtil.appendJosa("ABC", "이라고"));
    }
}
