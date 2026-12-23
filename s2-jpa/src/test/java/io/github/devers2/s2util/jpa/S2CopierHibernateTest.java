package io.github.devers2.s2util.jpa;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotSame;
import static org.junit.jupiter.api.Assertions.assertSame;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

import jakarta.persistence.ElementCollection;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.OneToMany;

import org.hibernate.jpa.HibernatePersistenceConfiguration;
import org.junit.jupiter.api.Test;

import io.github.devers2.s2util.core.S2Copier;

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
}
