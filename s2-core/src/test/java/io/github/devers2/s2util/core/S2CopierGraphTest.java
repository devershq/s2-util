package io.github.devers2.s2util.core;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotSame;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.TreeSet;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/** {@link S2Copier} 깊은 복사: 되가리키는 Set, final 컬렉션, 경로처럼 생긴 Map 키 시험. */
class S2CopierGraphTest {

    /** JPA 엔티티에서 흔한 모양: id 와 equals·hashCode 가 상위 클래스에 있다 */
    static class BaseEntity implements Comparable<BaseEntity> {
        Long id;

        @Override
        public boolean equals(Object o) {
            return o instanceof BaseEntity other && Objects.equals(id, other.id);
        }

        @Override
        public int hashCode() {
            return Objects.hashCode(id);
        }

        @Override
        public int compareTo(BaseEntity o) {
            return id.compareTo(o.id);
        }
    }

    static class Parent extends BaseEntity {
        Set<Child> children;
    }

    static class Child extends BaseEntity {
        Parent parent;
    }

    static class Holder {
        List<Child> list = new ArrayList<>();
    }

    static class Item {
        String name;

        Item() {
        }

        Item(String name) {
            this.name = name;
        }
    }

    static class Order {
        Long id;
        private final List<Item> items = new ArrayList<>();
        private final Map<String, Item> byName = new HashMap<>();

        public List<Item> getItems() {
            return Collections.unmodifiableList(items);
        }
    }

    static class Cart {
        Order order;
    }

    private static Child family(Set<Child> children) {
        Parent parent = new Parent();
        parent.id = 100L;
        parent.children = children;
        for (long i = 1; i <= 2; i++) {
            Child child = new Child();
            child.id = i;
            child.parent = parent;
            children.add(child);
        }
        return children.iterator().next();
    }

    @Test
    @DisplayName("자식에서 시작한 깊은 복사도 부모의 HashSet·TreeSet 에서 자식을 찾을 수 있다")
    void cyclicSetKeepsWorking() {
        for (Set<Child> kind : List.<Set<Child>>of(new HashSet<>(), new TreeSet<>())) {
            Child copy = S2Copier.from(family(kind)).deep().to(Child.class);

            assertEquals(2, copy.parent.children.size());
            assertTrue(copy.parent.children.contains(copy));
            assertTrue(copy.parent.children.remove(copy));
            assertEquals(1, copy.parent.children.size());
        }
    }

    @Test
    @DisplayName("목록 안의 자식에서 시작해도 되가리키는 Set 이 어긋나지 않는다")
    void cyclicSetInsideListKeepsWorking() {
        Holder holder = new Holder();
        holder.list.add(family(new HashSet<>()));

        Child copy = S2Copier.from(holder).deep().to(Holder.class).list.get(0);

        assertTrue(copy.parent.children.contains(copy));
        assertSame(copy, copy.parent.children.stream().filter(c -> c.id.equals(copy.id)).findFirst().orElseThrow());
    }

    @Test
    @DisplayName("final 컬렉션·Map 필드의 내용도 복사한다(최상위·중첩)")
    void finalCollectionsAreFilled() {
        Order order = new Order();
        order.id = 1L;
        order.items.add(new Item("x"));
        order.byName.put("x", order.items.get(0));
        Cart cart = new Cart();
        cart.order = order;

        for (Order copy : List.of(S2Copier.from(cart).deep().to(Cart.class).order, S2Copier.from(order).deep().to(Order.class))) {
            assertEquals(1L, copy.id);
            assertEquals(1, copy.items.size());
            assertEquals("x", copy.items.get(0).name);
            assertNotSame(order.items.get(0), copy.items.get(0));
            assertSame(copy.items.get(0), copy.byName.get("x"));
        }
    }

    @Test
    @DisplayName("Map 을 Map 으로 복사할 때 점·대괄호가 든 키를 경로로 해석하지 않는다")
    void mapKeysAreNotPaths() {
        Map<Object, Object> source = new LinkedHashMap<>();
        source.put("server", "web");
        source.put("server.port", 8080);
        source.put("items", List.of(1, 2));
        source.put("items[0]", "first");
        source.put("items.size", "XL");
        source.put(1, "정수 키");

        Map<String, Object> copy = S2Copier.from(source).to(new LinkedHashMap<String, Object>());

        assertEquals(Map.of("server", "web", "server.port", 8080, "items", List.of(1, 2), "items[0]", "first",
                "items.size", "XL", "1", "정수 키"), copy);
    }

    @Test
    @DisplayName("Map 원본에서도 map 으로 적은 중첩 경로는 그대로 읽는다")
    void mappedPathFromMapSourceStillWorks() {
        Map<String, Object> source = Map.of("address", Map.of("city", "대전"));

        Map<String, Object> copy = S2Copier.from(source).map("address.city", "city").exclude("address").to(new HashMap<String, Object>());

        assertEquals(Map.of("city", "대전"), copy);
    }
}
