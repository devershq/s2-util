package io.github.devers2.s2util.jpa;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotSame;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

import jakarta.persistence.ElementCollection;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.Id;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.OneToMany;

import org.hibernate.jpa.HibernatePersistenceConfiguration;
import org.junit.jupiter.api.Test;

import io.github.devers2.s2util.core.S2Copier;
import io.github.devers2.s2util.core.S2Util;
import io.github.devers2.s2util.exception.S2PropertyAccessException;

/** DB 에서 읽은 엔티티(Hibernate 컬렉션)의 깊은 복사. s2-core 에는 Hibernate 가 없어 여기서 확인한다. */
class S2CopierHibernateTest {

    @Entity(name = "CopyTeam")
    public static class Team {
        @Id
        public Long id;
        @OneToMany(mappedBy = "team")
        public List<Member> members = new ArrayList<>();
        @ElementCollection
        public Set<String> tags = new HashSet<>();
        @ElementCollection
        public Map<String, String> attributes = new HashMap<>();
    }

    @Entity(name = "CopyMember")
    public static class Member {
        @Id
        public Long id;
        @ManyToOne
        public Team team;
    }

    public static class TeamDto {
        public List<Member> members;
        public Set<String> tags;
        public Map<String, String> attributes;
    }

    @Test
    void deepCopyKeepsHibernateCollections() {
        TeamDto dto;
        Team copy;
        Team loaded;
        try (var factory = new HibernatePersistenceConfiguration("s2-copier-test").managedClasses(Team.class, Member.class)
                .property("jakarta.persistence.jdbc.url", "jdbc:h2:mem:s2copier")
                .property("jakarta.persistence.schema-generation.database.action", "create")
                .createEntityManagerFactory(); var em = factory.createEntityManager()) {
            em.getTransaction().begin();
            Team team = new Team();
            team.id = 1L;
            team.tags.add("x");
            team.attributes.put("k", "v");
            em.persist(team);
            Member member = new Member();
            member.id = 7L;
            member.team = team;
            em.persist(member);
            em.flush();
            em.clear();

            loaded = em.find(Team.class, 1L);
            dto = S2Copier.from(loaded).deep().to(TeamDto.class);
            copy = S2Copier.from(loaded).deep().to(Team.class);
            em.getTransaction().rollback();
        }
        // 세션이 닫힌 뒤에도 읽을 수 있는 일반 컬렉션이어야 한다
        assertEquals(1, dto.members.size());
        assertEquals(7L, dto.members.get(0).id);
        assertEquals(Set.of("x"), dto.tags);
        assertEquals(Map.of("k", "v"), dto.attributes);
        assertFalse(dto.members.getClass().getName().startsWith("org.hibernate."));
        assertFalse(dto.tags.getClass().getName().startsWith("org.hibernate."));

        assertEquals(Set.of("x"), copy.tags);
        assertNotSame(loaded.members.get(0), copy.members.get(0));
        assertSame(copy, copy.members.get(0).team, "자식의 부모는 원본이 아니라 복사한 대상");
    }

    @Entity(name = "LazyDept")
    public static class Dept {
        @Id
        private Long id;
        private String name;

        public String readName() {
            return name;
        }

        public boolean close() {
            name = "폐지";
            return true;
        }
    }

    public static class DeptDto {
        public String name;
        public boolean close;
    }

    @Entity(name = "LazyStaff")
    public static class Staff {
        @Id
        private Long id;
        @ManyToOne(fetch = FetchType.LAZY)
        private Dept dept;

        public Dept getDept() {
            return dept;
        }
    }

    /** 지연 로딩 프록시의 필드는 비어 있다 — setter 가 없는 속성도 실제 엔티티에 써야 DB 에 저장된다. */
    @Test
    void fieldsOfALazyEntityAreReadAndSaved() {
        try (var factory = new HibernatePersistenceConfiguration("s2-proxy-test").managedClasses(Dept.class, Staff.class)
                .property("jakarta.persistence.jdbc.url", "jdbc:h2:mem:s2proxy")
                .property("jakarta.persistence.schema-generation.database.action", "create")
                .createEntityManagerFactory(); var em = factory.createEntityManager()) {
            em.getTransaction().begin();
            Dept dept = new Dept();
            dept.id = 1L;
            dept.name = "개발팀";
            em.persist(dept);
            Staff staff = new Staff();
            staff.id = 2L;
            staff.dept = dept;
            em.persist(staff);
            em.flush();
            em.clear();

            Dept lazy = em.find(Staff.class, 2L).getDept();
            assertNotSame(Dept.class, lazy.getClass());
            assertEquals("개발팀", S2Util.getValue(lazy, "name"));
            assertEquals("개발팀", S2Copier.from(lazy).to(new HashMap<String, Object>()).get("name"));
            // 대상에 이름이 같은 필드가 있어도 close() 는 부르지 않는다 — 부르면 복사만 했는데 바뀐 값이 DB 에 저장된다
            assertEquals("개발팀", S2Copier.from(lazy).to(DeptDto.class).name);
            em.flush();
            assertEquals("개발팀", em.createNativeQuery("select name from LazyDept", String.class).getSingleResult());
            assertTrue(S2Util.setValue(lazy, "name", "운영팀"));
            assertEquals("운영팀", lazy.readName());
            em.flush();
            em.clear();
            assertEquals("운영팀", em.find(Dept.class, 1L).readName());
            em.getTransaction().rollback();
        }
    }

    /** 세션이 닫힌 지연 로딩 목록·Map 의 요소를 "없음"으로 읽거나 성공한 것처럼 쓰지 않는다. */
    @Test
    void lazyCollectionOfAClosedSessionFails() {
        Team team;
        try (var factory = new HibernatePersistenceConfiguration("s2-lazy-test").managedClasses(Team.class, Member.class)
                .property("jakarta.persistence.jdbc.url", "jdbc:h2:mem:s2lazy")
                .property("jakarta.persistence.schema-generation.database.action", "create")
                .createEntityManagerFactory()) {
            try (var em = factory.createEntityManager()) {
                em.getTransaction().begin();
                Team saved = new Team();
                saved.id = 1L;
                saved.attributes.put("색", "빨강");
                em.persist(saved);
                em.getTransaction().commit();
            }
            try (var em = factory.createEntityManager()) {
                team = em.find(Team.class, 1L);
            }
        }
        for (String path : List.of("members[0]", "members.size", "tags.size", "attributes.색")) {
            assertThrows(S2PropertyAccessException.class, () -> S2Util.getValue(team, path, "기본값"), path);
        }
        assertThrows(S2PropertyAccessException.class, () -> S2Util.setValue(team, "members[0]", null));
    }
}
