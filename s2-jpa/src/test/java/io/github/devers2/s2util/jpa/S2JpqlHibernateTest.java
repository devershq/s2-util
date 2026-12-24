package io.github.devers2.s2util.jpa;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.function.Supplier;

import jakarta.persistence.Entity;
import jakarta.persistence.EntityManager;
import jakarta.persistence.EntityManagerFactory;
import jakarta.persistence.Id;

import org.hibernate.jpa.HibernatePersistenceConfiguration;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

/** 가짜 EntityManager 가 아니라 실제 Hibernate·H2 로 결과를 확인한다({@link S2JpqlTest} 는 호출만 확인). */
public class S2JpqlHibernateTest {

    @Entity(name = "Product")
    static class Product {
        @Id
        Long id;
        String name;
        Integer price;
        Boolean active;
    }

    private static final String JPQL = """
            SELECT p.name
            FROM Product p
            WHERE 1=1
                {{=cond}}
            {{=sort}}
            """;

    private static EntityManagerFactory factory;
    private static EntityManager em;

    @BeforeAll
    static void open() {
        factory = new HibernatePersistenceConfiguration("s2-jpa-test").managedClasses(Product.class)
                .property("jakarta.persistence.jdbc.url", "jdbc:h2:mem:s2jpql")
                .property("jakarta.persistence.schema-generation.database.action", "create")
                .createEntityManagerFactory();
        em = factory.createEntityManager();
        em.getTransaction().begin();
        String[] names = { "100% 면", "100원 면", "a_b", "axb" };
        for (int i = 0; i < names.length; i++) {
            Product product = new Product();
            product.id = i + 1L;
            product.name = names[i];
            product.price = 40 - i * 10;
            product.active = i % 2 == 0;
            em.persist(product);
        }
        em.flush();
    }

    @AfterAll
    static void close() {
        em.getTransaction().rollback();
        em.close();
        factory.close();
    }

    private static Executor<String> query() {
        return S2Jpql.from(em).type(String.class).query(JPQL);
    }

    private static List<String> names(Executor<String> query) {
        return query.build().getResultList();
    }

    @Test
    void sortAcceptsDirectionAndMinusPrefix() {
        assertEquals(List.of("axb", "a_b", "100원 면", "100% 면"), names(query().bindOrderBy("sort", "p.price")));
        assertEquals(List.of("100% 면", "100원 면", "a_b", "axb"), names(query().bindOrderBy("sort", "-p.price")));
        assertEquals(List.of("a_b", "100% 면", "axb", "100원 면"), names(query().bindOrderBy("sort", "-p.active, p.price asc")));
        Map<String, String> allowed = Map.of("price", "p.price", "active", "p.active");
        assertEquals(List.of("100% 면", "a_b", "100원 면", "axb"),
                names(query().bindOrderBy("sort", "-active,-price,-name,secret DESC", allowed)));
    }

    @Test
    void sortIgnoresAnythingButTheDocumentedForms() {
        for (String sort : List.of("- p.price", "--p.price", "-p.price DESC", "p.price DESC NULLS LAST", "lower(p.name)", "-", "p.price; DROP")) {
            assertEquals("", S2Jpql.parseSort(sort, java.util.function.UnaryOperator.identity()), sort);
        }
    }

    @Test
    void aRepeatedSortFieldIsUsedOnce() {
        assertEquals("p.price DESC, p.name", S2Jpql.parseSort("-price,price,name,price ASC",
                Map.of("price", "p.price", "name", "p.name")::get));
        assertEquals(List.of("100% 면", "100원 면", "a_b", "axb"), names(query().bindOrderBy("sort", "-p.price, p.price")));
    }

    @Test
    void escapedKeywordMatchesLiterally() {
        Supplier<Executor<String>> like = () -> query().bindClause("cond", true, "AND p.name LIKE :name ESCAPE '\\'")
                .bindOrderBy("sort", "p.id");
        assertEquals(List.of("100% 면"), names(like.get().bindParameter("name", S2Jpql.escapeLike("100%"), LikeMode.ANYWHERE)));
        assertEquals(List.of("a_b"), names(like.get().bindParameter("name", S2Jpql.escapeLike("a_b"), LikeMode.START)));
        assertEquals(List.of("a_b", "axb"), names(like.get().bindParameter("name", "a_b", LikeMode.START)));
    }

    @Test
    void typedSupplierAndOptionalAreBoundByTheirValue() {
        Supplier<String> supplier = () -> "axb";
        Supplier<String> clause = () -> "AND p.name = :name";
        assertEquals(List.of("axb"), names(query().bindClause("cond", true, clause).bindParameter("name", supplier)));
        assertEquals(List.of("axb"), names(query().bindClause("cond", Optional.of("axb"), clause)
                .bindParameter("name", Optional.of("axb"))));
        assertEquals(List.of("axb"), names(query().bindClause("cond", true, "AND p.name LIKE :name")
                .bindParameter("name", () -> Optional.of("xb"), LikeMode.END)));
        assertEquals(4, names(query().bindClause("cond", Optional.empty(), clause).bindParameter("name", Optional.empty())).size());
    }

    /** 콜론 앞뒤를 붙이거나 띄워 써도 Supplier 의 값을 묶는다. */
    @Test
    void supplierIsBoundHoweverTheParameterIsSpaced() {
        Supplier<String> supplier = () -> "axb";
        for (String clause : List.of("AND p.name LIKE:name", "AND p.name IN:name", "AND p.name = : name", "AND p.name=:name")) {
            assertEquals(List.of("axb"), names(query().bindClause("cond", true, clause).bindParameter("name", supplier)), clause);
        }
        // 이름이 앞부분만 같은 파라미터는 쓰지 않은 것이다
        assertEquals(List.of("axb"), names(query().bindClause("cond", true, "AND p.name = :name").bindParameter("name", supplier)
                .bindParameter("na", () -> {
                    throw new AssertionError("not used");
                })));
    }

    @Test
    void likeModeAddsWildcardsToNumbersToo() {
        Supplier<Executor<String>> like = () -> query().bindClause("cond", true, "AND CAST(p.price AS String) LIKE :price")
                .bindOrderBy("sort", "p.id");
        assertEquals(List.of("100% 면"), names(like.get().bindParameter("price", 4, LikeMode.START)));
        assertEquals(4, names(like.get().bindParameter("price", () -> 0, LikeMode.END)).size());
    }

    @Test
    void collectionBindsToIn() {
        List<Long> ids = List.of(1L, 3L);
        assertEquals(List.of("100% 면", "a_b"), names(query().bindClause("cond", ids, "AND p.id IN :ids")
                .bindParameter("ids", ids).bindOrderBy("sort", "p.id")));
    }

    @Test
    void falseIsAConditionNotASearchValue() {
        Boolean active = false;
        assertEquals(4, names(query().bindClause("cond", active, "AND p.active = :active").bindParameter("active", active)).size());
        assertEquals(List.of("100원 면", "axb"), names(query().bindClause("cond", active != null, "AND p.active = :active")
                .bindParameter("active", active).bindOrderBy("sort", "p.id")));
    }

    @Test
    void limitPagesTheResult() {
        assertEquals(List.of("100원 면", "a_b"), names(query().bindOrderBy("sort", "p.id").limit(1, 2)));
        assertTrue(names(query().limit(0, 0)).isEmpty());
    }

    @Test
    void negativeLimitIsRejectedAndReadingEveryRowMustBeExplicit() {
        assertThrows(IllegalArgumentException.class, () -> query().limit(0, -1));
        assertThrows(IllegalArgumentException.class, () -> query().limit(true, () -> 0, () -> -1));

        int size = -1;
        assertEquals(4, names(query().limit(size > 0, 0, size)).size());
        assertEquals(4, names(query().limit(true, () -> 0, () -> null)).size());
        assertEquals(2, names(query().limit(-10, 2)).size());
    }
}
