package docs;

import static org.junit.jupiter.api.Assertions.*;

import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EntityManager;
import jakarta.persistence.Id;
import jakarta.persistence.Index;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.OneToMany;
import jakarta.persistence.Table;
import jakarta.persistence.TypedQuery;

import org.hibernate.SessionFactory;
import org.hibernate.cfg.Configuration;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.ui.ExtendedModelMap;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestParam;

import io.github.devers2.s2util.core.S2Copier;
import io.github.devers2.s2util.jpa.Executor;
import io.github.devers2.s2util.jpa.LikeMode;
import io.github.devers2.s2util.jpa.S2Jpql;
import io.github.devers2.s2util.validation.S2RuleType;
import io.github.devers2.s2util.validation.S2Validator;

/** GUIDE_JPQL·s2-jpa README·MANUAL 7 장의 예제를 H2 로 실행한다. "//@" 줄이 문서의 예제로 바뀐다(build.gradle.kts 의 generateDocExamples) */
class GuideJpqlExamples {

    // ---- 예제가 쓰는 클래스 ----

    enum ProductStatus {
        ACTIVE, SOLD_OUT
    }

    @Entity(name = "Product")
    static class Product {
        @Id
        Long id;
        String name;
        Integer price;
        Integer rating;
        Boolean active;
        ProductStatus status;
        java.time.LocalDate createdAt;
        @ManyToOne
        Category category;
        @OneToMany(mappedBy = "product")
        List<Review> reviews;

        Product() {
        }

        Product(long id, String name, int price) {
            this.id = id;
            this.name = name;
            this.price = price;
            this.status = ProductStatus.ACTIVE;
        }
    }

    @Entity(name = "Category")
    static class Category {
        @Id
        Long id;
    }

    @Entity(name = "Review")
    static class Review {
        @Id
        Long id;
        Integer rating;
        @ManyToOne
        Product product;
    }

    /** 이름으로 찾으면 색인 순서(나이 순 = id 역순)로 나온다 */
    @Entity(name = "Member")
    @Table(indexes = @Index(columnList = "name, age"))
    static class Member {
        @Id
        Long id;
        String name;
        Integer age;
        @Column(name = "created_at")
        java.time.LocalDate createdAt;

        Member() {
        }

        Member(long id, String name) {
            this.id = id;
            this.name = name;
            this.age = 100 - (int) id;
        }
    }

    static class ProductSearchRequest {
        Integer pageSize = 20;

        String getName() {
            return "laptop";
        }

        int getPage() {
            return 0;
        }
    }

    public static class ProductDto {
        Long productId;
        String name;
    }

    /** 다른 라이브러리(s2-kit)의 페이징 클래스를 대신한다 */
    static class S2PaginationInfo {
        int page;
        int size;

        void setCurrentPageNo(int page) {
            this.page = page;
        }

        void setRecordCountPerPage(int size) {
            this.size = size;
        }

        void setTotalRecordCount(int total) {
        }

        int getFirstRecordIndex() {
            return (page - 1) * size;
        }

        int getRecordCountPerPage() {
            return size;
        }
    }

    static SessionFactory factory;
    final EntityManager em = factory.createEntityManager();
    final EntityManager entityManager = em;
    final MockHttpServletRequest request = new MockHttpServletRequest();
    String name = "laptop";
    String keyword = name;
    String userInput = name;
    Integer price = 100;
    String sort = "p.price, p.id";

    /** id 가 큰 것부터 넣어, 정렬에 고유 키가 없으면 id 순서가 어긋나게 한다 */
    @BeforeAll
    static void createProducts() {
        factory = new Configuration().setProperty("hibernate.connection.url", "jdbc:h2:mem:" + GuideJpqlExamples.class.getName())
                .setProperty("hibernate.hbm2ddl.auto", "create-drop")
                .addAnnotatedClass(Product.class).addAnnotatedClass(Category.class).addAnnotatedClass(Review.class)
                .addAnnotatedClass(Member.class).buildSessionFactory();
        factory.inTransaction(session -> {
            for (long id = 50; id >= 1; id--) {
                session.persist(new Product(id, "laptop", 100));
            }
            session.persist(new Product(51, "mouse", 10));
            for (long id = 30; id >= 1; id--) {
                session.persist(new Member(id, "laptop"));
            }
        });
    }

    @AfterAll
    static void close() {
        factory.close();
    }

    static List<Long> ids(List<Product> products) {
        return products.stream().map(product -> product.id).toList();
    }

    static List<Long> range(long from, long to) {
        return java.util.stream.LongStream.rangeClosed(from, to).boxed().toList();
    }

    /** 상품 조회에 예제의 조각을 이어 붙일 수 있게 한다 */
    Executor<Product> products(String jpql) {
        return S2Jpql.from(em).type(Product.class).query(jpql);
    }

    // ---- 예제 ----

    // 하면 안 되는 예
    //@skip GUIDE_JPQL: String.format("AND p.name = %s", userInput)
    //@skip s2-jpa/README: String.format("AND m.name = %s", userName)

    @Test
    void conditionalClauses() {
        //@example GUIDE_JPQL: List<Product> products = S2Jpql.from(em)
        assertEquals(range(1, 50), ids(products));
    }

    @Test
    void withoutConditionsEveryRowIsReturned() {
        name = null;
        price = null;
        //@example GUIDE_JPQL: List<Product> products = S2Jpql.from(em)
        assertEquals(51, products.size());
    }

    @Test
    void conditions() {
        List<ProductStatus> statuses = List.of(ProductStatus.ACTIVE);
        Boolean active = null;
        {
            //@part GUIDE_JPQL: // Case 1: Null check
            //@part GUIDE_JPQL: .query(jpql)\n    .bindClause("cond_name", name != null
            assertEquals(50, results.size());
        }
        var found = products("SELECT p FROM Product p WHERE 1=1 {{=cond_price}} {{=cond_status}} {{=cond_active}}")
                //@part GUIDE_JPQL: price > 0
                //@part GUIDE_JPQL: !statuses.isEmpty()
                //@example GUIDE_JPQL: active != null
                .build().getResultList();
        assertEquals(50, found.size());
    }

    @Test
    void likePatterns() {
        //@part GUIDE_JPQL: LIKE :name";
        assertEquals(50, products(jpql)
                //@part GUIDE_JPQL: "laptop", LikeMode.ANYWHERE
                .build().getResultList().size());
        assertEquals(50, products(jpql)
                //@part GUIDE_JPQL: LikeMode.START
                .build().getResultList().size());
        assertEquals(0, products(jpql)
                //@part GUIDE_JPQL: LikeMode.END
                .build().getResultList().size());
        assertEquals(50, products(jpql)
                //@part GUIDE_JPQL: .bindParameter("name", "laptop")
                .build().getResultList().size());
    }

    @Test
    void wildcardsInTheInputAreEscaped() {
        keyword = "%";
        //@part GUIDE_JPQL: ESCAPE '
        assertEquals(List.of(), products(jpql)
                //@part GUIDE_JPQL: S2Jpql.escapeLike(keyword)
                .build().getResultList());
    }

    @Test
    void valuesAndCollections() {
        {
            //@example GUIDE_JPQL: .bindParameter("status", ProductStatus.ACTIVE)
            assertEquals(List.of(), results);
        }
        {
            //@example GUIDE_JPQL: List<Long> ids = List.of(1L, 2L, 3L);
            assertEquals(3, results.size());
        }
    }

    @Test
    void simplePaging() {
        //@example GUIDE_JPQL: List<Product> page3 = S2Jpql.from(em)
        assertEquals(20, page1.size());
        assertEquals(List.of(51L, 50L), ids(page1).subList(0, 2));
        assertEquals(31L, page2.get(0).id);
        assertEquals(11, page3.size());
    }

    @Test
    void conditionalPaging() {
        int pageSize = 20;
        int pageNumber = 1;
        //@example GUIDE_JPQL: boolean shouldPaginate =
        assertEquals(range(21, 40), ids(results));
    }

    @Test
    void pagingMethods() {
        boolean condition = false;
        int offset = 0;
        int limit = 10;
        int size = 0;
        assertEquals(20, products("SELECT p FROM Product p ORDER BY p.id")
                //@example GUIDE_JPQL: .limit(condition, offset, limit)
                .build().getResultList().size());
        assertEquals(51, products("SELECT p FROM Product p ORDER BY p.id")
                //@example GUIDE_JPQL: .limit(size > 0, offset, size)
                .build().getResultList().size());
    }

    @Test
    void sortValues() {
        request.setParameter("sort", "-price");
        assertEquals(51L, products("SELECT p FROM Product p {{=sort}}")
                //@example GUIDE_JPQL: .bindOrderBy("sort", "p.price, -p.createdAt")
                .build().getResultList().get(0).id);
        assertNotEquals(51L, products("SELECT p FROM Product p {{=sort}}")
                //@example GUIDE_JPQL: ?sort=-price
                .build().getResultList().get(0).id);
    }

    @Test
    void sortFromTheRequest() {
        request.setParameter("sort", "price");
        //@example GUIDE_JPQL: String sortBy = request.getParameter("sort");
        assertEquals(51L, results.get(0).id);
    }

    static class Search {
        final EntityManager em = factory.createEntityManager();

        //@example GUIDE_JPQL: public String searchProducts(
    }

    /** 이름·가격이 모두 같은 50건을 20건씩 나눠도 빠지거나 겹치는 행이 없어야 한다 */
    @Test
    @SuppressWarnings("unchecked")
    void pagesOfTheCompleteExampleDoNotOverlap() {
        for (String sortKey : new String[] { "name", "-price", "unknown" }) {
            var seen = new java.util.ArrayList<Long>();
            for (int page = 0; page < 3; page++) {
                var model = new ExtendedModelMap();
                assertEquals("products/list", new Search().searchProducts("laptop", 1, 1000, sortKey, page, 20, model));
                seen.addAll(ids((List<Product>) model.get("products")));
            }
            assertEquals(range(1, 50), seen, sortKey);
        }
    }

    @Test
    void userInputAsAParameter() {
        userInput = "x' OR '1'='1";
        //@example GUIDE_JPQL: userInput != null,
        assertEquals(List.of(), results);
    }

    @Test
    void severalConditions() {
        ProductStatus status = ProductStatus.ACTIVE;
        Category category = null;
        Integer minPrice = 50;
        Integer maxPrice = 200;
        Integer minRating = null;
        int page = 1;
        int pageSize = 20;
        //@example GUIDE_JPQL: {{=cond_price_range}}
        assertEquals(range(21, 40), ids(results));
    }

    @Test
    void joins() {
        Long categoryId = 1L;
        Integer minRating = 3;
        int page = 0;
        int pageSize = 20;
        //@example GUIDE_JPQL: HAVING COUNT(r) > :minReviews
        assertEquals(List.of(), results);
    }

    @Test
    void withTheOtherModules() {
        String jpql = "SELECT p FROM Product p WHERE 1=1 {{=cond_name}} ORDER BY p.id";
        //@example GUIDE_JPQL: List<ProductDto> dtoResults
        assertEquals(20, dtoResults.size());
        assertEquals(1L, dtoResults.get(0).productId);
        assertEquals("laptop", dtoResults.get(0).name);
    }

    // ---- s2-jpa README ----

    @Test
    void moduleReadme() {
        {
            //@example s2-jpa/README: TypedQuery<Member> query = S2Jpql.from(entityManager)
            assertEquals(List.of(), results);
        }
        {
            //@example s2-jpa/README: // %John%
            assertEquals(30, searchQuery.getResultList().size());
        }
        {
            //@example s2-jpa/README: List<Member> page = q.getResultList();
            assertEquals(range(1, 10), page.stream().map(member -> member.id).toList());
        }
        {
            int pageNo = 2;
            int totalCount = 30;
            //@example s2-jpa/README: new S2PaginationInfo()
            assertEquals(range(11, 20), q.getResultList().stream().map(member -> member.id).toList());
        }
        //@example s2-jpa/README: {{=name_search}}
    }

    // ---- MANUAL 7 장 ----

    List<Product> manualSearch() {
        //@example MANUAL: return S2Jpql.from(em).type(Product.class).query(jpql)
    }

    @Test
    void manual() {
        assertEquals(range(1, 50), ids(manualSearch()));
        String jpql = "SELECT p FROM Product p WHERE 1=1 {{=sort}}";
        Object pageable = null;
        int pageNumber = 0;
        int pageSize = 20;
        //@example MANUAL: .limit(pageable != null, pageNumber * pageSize, pageSize)
        assertEquals(50, products("SELECT p FROM Product p WHERE 1=1 {{=cond_name}}")
                //@part MANUAL: .bindParameter("name", userInput, LikeMode.ANYWHERE)
                .build().getResultList().size());
    }
}
