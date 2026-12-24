package io.github.devers2.s2util.core;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTimeoutPreemptively;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.math.BigDecimal;
import java.time.Duration;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

import org.junit.jupiter.api.Test;

import io.github.devers2.s2util.exception.S2PropertyAccessException;

/** {@link S2Util#getValue}·{@link S2Util#setValue} 가 어떤 메서드·필드를 고르는지. */
class S2PropertyAccessTest {

    /** 이름이 setter 모양인 속성(setNo)과 그 뒷부분만 같은 속성(no) */
    public static class Match {
        private int no = 1;
        private int setNo = 1;
        public int setCount = 1;

        public int getNo() {
            return no;
        }

        public void setNo(int no) {
            this.no = no;
        }

        public int getSetNo() {
            return setNo;
        }

        public void setSetNo(int setNo) {
            this.setNo = setNo;
        }
    }

    @Test
    void propertyNamedLikeASetterIsWritten() {
        Match match = new Match();
        assertTrue(S2Util.setValue(match, "setNo", 3));
        assertTrue(S2Util.setValue(match, "setCount", 5)); // setter 없는 필드
        assertEquals(3, match.getSetNo());
        assertEquals(1, match.getNo(), "the property 'no' must stay as it was");
        assertEquals(5, match.setCount);

        Match copy = S2Copier.from(match).to(new Match());
        assertEquals(List.of(1, 3, 5), List.of(copy.getNo(), copy.getSetNo(), copy.setCount));
    }

    public static class Contact {
        private String name;

        public void setName(String name) {
            this.name = name + "!";
        }
    }

    /** 속성 이름 대신 setter 이름을 주는 방법도 그대로 된다. */
    @Test
    void setterNameItselfStillWorks() {
        Contact contact = new Contact();
        assertTrue(S2Util.setValue(contact, "setName", "홍길동"));
        assertEquals("홍길동!", contact.name);
    }

    /** setter 의 파라미터가 필드 타입보다 넓다 */
    public static class Wide {
        private String phone;
        private List<String> tags = new ArrayList<>();
        private Long amount;
        private String chosen;

        public void setPhone(CharSequence phone) {
            this.phone = phone == null ? "none" : phone.toString().replace("-", "");
        }

        public void setTags(Collection<String> tags) {
            this.tags = new ArrayList<>(tags);
        }

        public void setAmount(Number amount) {
            this.amount = amount.longValue() * 100;
        }

        public void setChosen(Object value) {
            this.chosen = "object";
        }

        public void setChosen(CharSequence value) {
            this.chosen = "text";
        }
    }

    @Test
    void setterThatTakesAWiderTypeIsCalled() {
        Wide wide = new Wide();
        assertTrue(S2Util.setValue(wide, "phone", "010-1234-5678"));
        assertEquals("01012345678", wide.phone);
        assertTrue(S2Util.setValue(wide, "phone", null));
        assertEquals("none", wide.phone);
        assertTrue(S2Util.setValue(wide, "tags", new HashSet<>(Set.of("a"))));
        assertEquals(List.of("a"), wide.tags);
        assertTrue(S2Util.setValue(wide, "amount", 5));
        assertEquals(500L, wide.amount);
        assertFalse(S2Util.setValue(wide, "amount", "5"), "no conversion");
        // 받는 것이 여럿이면 자바의 메서드 호출처럼 가장 좁은 것
        assertTrue(S2Util.setValue(wide, "chosen", "x"));
        assertEquals("text", wide.chosen);
        assertTrue(S2Util.setValue(wide, "chosen", 1));
        assertEquals("object", wide.chosen);
    }

    /** getter 없이 이름이 같은 void 메서드가 있는 필드 */
    public static class Notice {
        private boolean read = true;
        private String title = "제목";

        public void read() {
            read = false;
        }

        public String title() {
            return title;
        }
    }

    public record Job(String name) {
        static int stops;

        public void stop() {
            stops++;
        }
    }

    @Test
    void readingAPropertyDoesNotRunAVoidMethodOfTheSameName() {
        Notice notice = new Notice();
        assertEquals(true, S2Util.getValue(notice, "read"));
        assertEquals("제목", S2Util.getValue(notice, "title"));
        assertEquals(true, S2Copier.from(notice).to(new HashMap<String, Object>()).get("read"));
        assertTrue(notice.read, "reading must not change the object");

        assertNull(S2Util.getValue(new Job("batch"), "stop"));
        assertEquals(0, Job.stops);
    }

    public static class Team {
        protected Long id = 1L;
        private String name;
        private String memo;

        public Long getId() {
            return id;
        }

        public String getName() {
            return name;
        }
    }

    /** Hibernate 가 만드는 프록시 모양: 이름, 비어 있는 자기 필드, 실제 엔티티를 돌려주는 초기화 객체 */
    public static class Team$HibernateProxy$Abc extends Team {
        private final Team target;

        Team$HibernateProxy$Abc(Team target) {
            this.target = target;
        }

        @Override
        public String getName() {
            return target.getName();
        }

        public Initializer getHibernateLazyInitializer() {
            return new Initializer(target);
        }
    }

    public static class Initializer {
        private final Team target;

        Initializer(Team target) {
            this.target = target;
        }

        public Team getImplementation() {
            if (target == null) {
                throw new IllegalStateException("no session");
            }
            return target;
        }
    }

    @Test
    void fieldsBehindAProxyAreReadAndWrittenOnTheRealEntity() {
        Team team = new Team();
        team.memo = "메모";
        Team proxy = new Team$HibernateProxy$Abc(team);

        assertEquals("메모", S2Util.getValue(proxy, "memo"));
        assertTrue(S2Util.setValue(proxy, "name", "개발팀"));
        assertEquals("개발팀", team.name);
        assertEquals("개발팀", S2Util.getValue(proxy, "name"));

        // 초기화할 수 없으면(세션이 닫힘) 빈 값·성공으로 넘기지 않는다. 메서드로 읽는 속성은 초기화하지 않는다
        Team detached = new Team$HibernateProxy$Abc(null);
        assertThrows(S2PropertyAccessException.class, () -> S2Util.getValue(detached, "memo"));
        assertThrows(S2PropertyAccessException.class, () -> S2Util.setValue(detached, "name", "x"));
        assertEquals((Object) 1L, S2Util.getValue(detached, "id"));
    }

    @Test
    void convertsNumbersWithoutLossAndIgnoresHugeText() {
        assertEquals(new BigDecimal("0.1"), S2Util.getValue(Map.of("v", 0.1f), "v", BigDecimal.class));
        assertEquals(new BigDecimal("0.1"), S2Util.getValue(Map.of("v", 0.1d), "v", BigDecimal.class));
        assertNull(S2Util.getValue(Map.of("v", Float.NaN), "v", BigDecimal.class));
        Map<String, Object> request = Map.of("page", "9".repeat(2_000_000));
        assertEquals(1, assertTimeoutPreemptively(Duration.ofSeconds(1), () -> S2Util.getValue(request, "page", 1)));
    }
}
