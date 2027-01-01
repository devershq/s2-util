package io.github.devers2.s2util.jpa;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Method;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Consumer;

import jakarta.persistence.Basic;
import jakarta.persistence.Entity;
import jakarta.persistence.EntityManager;
import jakarta.persistence.EntityManagerFactory;
import jakarta.persistence.FetchType;
import jakarta.persistence.Id;

import org.hibernate.boot.registry.BootstrapServiceRegistryBuilder;
import org.hibernate.bytecode.enhance.spi.DefaultEnhancementContext;
import org.hibernate.bytecode.enhance.spi.UnloadedClass;
import org.hibernate.bytecode.enhance.spi.UnloadedField;
import org.hibernate.bytecode.internal.BytecodeProviderInitiator;
import org.hibernate.cfg.Configuration;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import io.github.devers2.s2util.core.S2Copier;
import io.github.devers2.s2util.core.S2Util;

/**
 * 바이트코드를 강화한 엔티티(Quarkus 의 기본값, Hibernate 의 Gradle·Maven 플러그인)의 복사와 필드 쓰기. Hibernate 는 이런 클래스에
 * {@code $$_hibernate_} 로 시작하는 필드·메서드를 더해 영속 상태와 바뀐 필드를 기록한다.
 */
class S2CopierEnhancedEntityTest {

    private static final String NOTE = "io.github.devers2.s2util.jpa.EnhancedNote";
    private static final String SCENARIOS = NOTE + "Scenarios";

    @ParameterizedTest
    @ValueSource(strings = { "aCopiedEntityIsSavedAsANewRow", "aFieldWithoutASetterIsSaved", "aLazyFieldWithoutAGetterIsLoaded" })
    void enhancedEntity(String name) throws Throwable {
        Method scenario = new EnhancingLoader().loadClass(SCENARIOS).getDeclaredMethod(name);
        scenario.setAccessible(true);
        try {
            scenario.invoke(null);
        } catch (InvocationTargetException e) {
            throw e.getCause();
        }
    }

    /**
     * 빌드 때 하는 강화를 그대로 해서 {@link EnhancedNote} 를 정의한다. 시험 실행기가 강화하지 않은 것을 먼저 로드할 수 있으므로, 그것을 쓰는
     * {@link EnhancedNoteScenarios} 와 함께 이 로더에 따로 둔다.
     */
    private static class EnhancingLoader extends ClassLoader {
        EnhancingLoader() {
            super(S2CopierEnhancedEntityTest.class.getClassLoader());
        }

        @Override
        protected Class<?> loadClass(String name, boolean resolve) throws ClassNotFoundException {
            if (!name.equals(NOTE) && !name.equals(SCENARIOS)) {
                return super.loadClass(name, resolve);
            }
            synchronized (getClassLoadingLock(name)) {
                Class<?> loaded = findLoadedClass(name);
                if (loaded != null) {
                    return loaded;
                }
                try (var in = getResourceAsStream(name.replace('.', '/') + ".class")) {
                    byte[] bytes = in.readAllBytes();
                    bytes = name.equals(NOTE) ? enhance(bytes) : bytes;
                    return defineClass(name, bytes, 0, bytes.length);
                } catch (IOException e) {
                    throw new ClassNotFoundException(name, e);
                }
            }
        }

        private static byte[] enhance(byte[] original) {
            var context = new DefaultEnhancementContext() {
                @Override
                public boolean isEntityClass(UnloadedClass type) {
                    return type.getName().equals(NOTE);
                }

                @Override
                public boolean hasLazyLoadableAttributes(UnloadedClass type) {
                    return true;
                }

                @Override
                public boolean isLazyLoadable(UnloadedField field) {
                    return true;
                }
            };
            return BytecodeProviderInitiator.buildDefaultBytecodeProvider().getEnhancer(context).enhance(NOTE, original);
        }
    }
}

class EnhancedNoteScenarios {
    static void aCopiedEntityIsSavedAsANewRow() {
        withSavedNote("s2enhcopy", factory -> {
            inTransaction(factory, em -> {
                EnhancedNote copy = S2Copier.from(em.find(EnhancedNote.class, 1L)).exclude("id").to(EnhancedNote.class);
                assertFalse(em.contains(copy), "원본의 영속 상태까지 복사하면 복제본이 저장되지 않는다");
                S2Util.setValue(copy, "id", 2L);
                em.persist(copy);
            });
            inTransaction(factory, em -> {
                assertEquals(List.of(1L, 2L), em.createQuery("select n.id from EnhancedNote n order by n.id", Long.class).getResultList());
                assertEquals(Map.of("id", 2L, "title", "제목", "memo", "메모"),
                        S2Copier.from(em.find(EnhancedNote.class, 2L)).to(new HashMap<String, Object>()));
            });
        });
    }

    static void aFieldWithoutASetterIsSaved() {
        withSavedNote("s2enhwrite", factory -> {
            inTransaction(factory, em -> {
                EnhancedNote note = em.find(EnhancedNote.class, 1L);
                S2Copier.from(Map.of("title", "새 제목")).to(note);
                assertTrue(S2Util.setValue(note, "memo", "새 메모"));
            });
            inTransaction(factory, em -> assertEquals("새 제목/새 메모",
                    em.createQuery("select concat(n.title, '/', n.memo) from EnhancedNote n", String.class).getSingleResult()));
        });
    }

    static void aLazyFieldWithoutAGetterIsLoaded() {
        withSavedNote("s2enhread", factory -> inTransaction(factory, em -> {
            EnhancedNote note = em.find(EnhancedNote.class, 1L);
            assertFalse(org.hibernate.Hibernate.isPropertyInitialized(note, "memo"));
            assertEquals("메모", S2Util.getValue(note, "memo"));
        }));
    }

    private static void withSavedNote(String database, Consumer<EntityManagerFactory> scenario) {
        // Hibernate 가 클래스를 이름으로 다시 찾을 때도 강화한 것이 나오게 한다
        var registry = new BootstrapServiceRegistryBuilder().applyClassLoader(EnhancedNote.class.getClassLoader()).build();
        try (var factory = new Configuration(registry).addAnnotatedClass(EnhancedNote.class)
                .setProperty("hibernate.connection.url", "jdbc:h2:mem:" + database)
                .setProperty("hibernate.hbm2ddl.auto", "create")
                .buildSessionFactory()) {
            inTransaction(factory, em -> em.persist(new EnhancedNote(1L, "제목", "메모")));
            scenario.accept(factory);
        }
    }

    private static void inTransaction(EntityManagerFactory factory, Consumer<EntityManager> work) {
        try (var em = factory.createEntityManager()) {
            em.getTransaction().begin();
            work.accept(em);
            em.getTransaction().commit();
        }
    }
}

@Entity(name = "EnhancedNote")
class EnhancedNote {
    @Id
    private Long id;
    private String title;
    @Basic(fetch = FetchType.LAZY)
    private String memo;

    protected EnhancedNote() {
    }

    EnhancedNote(Long id, String title, String memo) {
        this.id = id;
        this.title = title;
        this.memo = memo;
    }
}
