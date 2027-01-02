package io.github.devers2.s2util.core;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTimeoutPreemptively;

import java.time.Duration;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

/**
 * 영어로 끝나는 말 뒤의 조사 — {@code guessEnglish} 를 켰을 때만 읽는 소리를 짐작한다.
 */
class S2EnglishJosaTest {

    @ParameterizedTest(name = "{0} → {1}")
    @DisplayName("영어 뒤의 조사는 한글로 읽은 말에 붙는 조사와 같다")
    @CsvSource({
            // 글자 이름으로 읽는 약어
            "API, 에이피아이", "ID, 아이디", "URL, 유알엘", "PDF, 피디에프", "HTML, 에이치티엠엘", "SQL, 에스큐엘", "HR, 에이치알", "QR, 큐알",
            "VPN, 브이피엔", "SMS, 에스엠에스", "OTP, 오티피", "IP, 아이피", "LG, 엘지", "X, 엑스", "pdf, 피디에프", "id, 아이디", "js, 제이에스",
            // 낱말로 읽는 대문자
            "LINE, 라인", "FILE, 파일", "NAME, 네임", "TYPE, 타입", "USER, 유저", "SERVER, 서버", "GOOGLE, 구글", "APP, 앱", "WEB, 웹",
            // 받침 없음
            "Project, 프로젝트", "Server, 서버", "Microsoft, 마이크로소프트", "YouTube, 유튜브", "Password, 패스워드", "Date, 데이트", "Sheet, 시트",
            "Link, 링크", "Status, 스테이터스", "Code, 코드", "Report, 리포트", "Menu, 메뉴", "Key, 키", "Kakao, 카카오", "Help, 헬프", "Sync, 싱크",
            // ㄹ 받침
            "Google, 구글", "Apple, 애플", "File, 파일", "Title, 타이틀", "Email, 이메일", "Excel, 엑셀", "Module, 모듈",
            // 그 밖의 받침
            "Team, 팀", "Name, 네임", "Phone, 폰", "Admin, 어드민", "Spring, 스프링", "Facebook, 페이스북", "Slack, 슬랙", "TikTok, 틱톡",
            "Map, 맵", "Group, 그룹", "Tab, 탭", "Music, 뮤직", "Input, 인풋", "Layout, 레이아웃", "Ticket, 티켓", "Prototype, 프로토타입",
            // 철자대로면 틀리는 흔한 낱말
            "App, 앱", "Web, 웹", "Sign up, 사인 업", "KakaoTalk, 카카오톡", "Template, 템플릿", "Check, 체크", "GitHub, 깃허브", "Github, 깃허브",
            "32bit, 삼십이비트", "Theme, 테마", "ZIP, 집", "zip, 집", ".NET, 닷넷", "LDAP, 엘댑", "JAR, 자", "WAR, 워", "Big, 빅", "Bag, 백",
            "POSTECH, 포스텍", "KITECH, 키텍",
            // 붙여 쓰거나 이어 쓴 이름은 마지막 낱말
            "documentId, 도큐먼트 아이디", "myAPI, 마이 에이피아이", "MySQL, 마이에스큐엘", "macOS, 맥오에스", "e-mail, 이메일", "user_name, 유저 네임",
            // 숫자 뒤의 단위와 글자
            "5g, 오 그램", "5kg, 오 킬로그램", "30cm, 삼십 센티미터", "3 m, 삼 미터", "500mL, 오백 밀리리터", "5\u03BCm, 오 마이크로미터",
            "10MB, 십 메가바이트", "3M, 쓰리엠", "5G, 파이브지"
    })
    void followsKoreanReading(String english, String korean) {
        for (String josa : new String[] { "은", "이", "을", "와", "로", "로부터", "이라고", "랑", "에서" }) {
            String expected = english + S2StringUtil.appendJosa(korean, josa).substring(korean.length());
            assertEquals(expected, S2StringUtil.appendJosa(english, josa, true));
        }
    }

    @Test
    @DisplayName("켜지 않으면 지금처럼 병기형")
    void dualFormByDefault() {
        assertEquals("API은(는)", S2StringUtil.appendJosa("API", "은"));
        assertEquals("API은(는)", S2StringUtil.appendJosa("API", "은", false));
        assertEquals("URL(으)로", S2StringUtil.formatMessage("{0|로}", "URL"));
        assertEquals("URL(으)로", S2StringUtil.formatMessage(false, "{0|로}", "URL"));
    }

    @Test
    @DisplayName("기본값을 켜면 인자 없는 호출도 고르고, 호출에 적은 값이 우선한다")
    void defaultCanBeTurnedOn() {
        S2StringUtil.setGuessEnglishJosa(true);
        try {
            assertEquals("API는", S2StringUtil.appendJosa("API", "은"));
            assertEquals("URL로", S2StringUtil.formatMessage("{0|로}", "URL"));
            assertEquals("API은(는)", S2StringUtil.appendJosa("API", "은", false));
            assertEquals("URL(으)로", S2StringUtil.formatMessage(false, "{0|로}", "URL"));
        } finally {
            S2StringUtil.setGuessEnglishJosa(false);
        }
    }

    @Test
    @DisplayName("% 는 켰을 때만 받침 없이 고른다")
    void percent() {
        assertEquals("100%은(는)", S2StringUtil.appendJosa("100%", "은"));
        assertEquals("100%는", S2StringUtil.appendJosa("100%", "은", true));
        assertEquals("달성률(50%)은", S2StringUtil.appendJosa("달성률(50%)", "은", true));
        assertEquals("50%로", S2StringUtil.formatMessage(true, "{0|로}", "50%"));
    }

    @Test
    @DisplayName("한글·숫자는 켜도 같고, 기호와 다른 나라 글자는 켜도 병기형")
    void othersAreUnchanged() {
        for (String word : new String[] { "서울", "집", "차", "3", "버전 2", "서버 (API)", "C++", "50℃", "caf\u00E9", "東京", "()", " ", "" }) {
            for (String josa : new String[] { "은", "로", "의" }) {
                assertEquals(S2StringUtil.appendJosa(word, josa), S2StringUtil.appendJosa(word, josa, true));
            }
        }
        assertEquals("C++은(는)", S2StringUtil.appendJosa("C++", "은", true));
    }

    @Test
    @DisplayName("인용부호는 안쪽, 괄호는 앞말을 기준으로 고른다")
    void marks() {
        assertEquals("'Google'로", S2StringUtil.appendJosa("'Google'", "로", true));
        assertEquals("SDK(core)는", S2StringUtil.appendJosa("SDK(core)", "은", true));
        assertEquals("(Team)은", S2StringUtil.appendJosa("(Team)", "은", true));
    }

    @Test
    @DisplayName("메시지의 {0|조사} 도 고르고, true 를 값으로 넣던 호출은 그대로")
    void formatMessage() {
        assertEquals("Google로 로그인하면 Team이 보입니다.",
                S2StringUtil.formatMessage(true, "{0|로} 로그인하면 {1|이} 보입니다.", "Google", "Team"));
        assertEquals("값: true", S2StringUtil.formatMessage("값: {0}", true));
        assertEquals("값 없음", S2StringUtil.formatMessage(true, "값 없음"));
    }

    @Test
    @DisplayName("아주 긴 영문도 오래 걸리지 않는다")
    void longInput() {
        assertTimeoutPreemptively(Duration.ofSeconds(5), () -> {
            S2StringUtil.appendJosa("a".repeat(500_000), "은", true);
            S2StringUtil.appendJosa("1".repeat(500_000) + "x", "은", true);
        });
    }
}
