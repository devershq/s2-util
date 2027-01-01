package docs;

import static org.junit.jupiter.api.Assertions.*;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ExecutorService;

import org.junit.jupiter.api.Test;

import io.github.devers2.s2util.core.S2Cache;
import io.github.devers2.s2util.core.S2Copier;
import io.github.devers2.s2util.core.S2ThreadUtil;
import io.github.devers2.s2util.core.S2Util;
import io.github.devers2.s2util.json.S2JsonUtil;
import io.github.devers2.s2util.json.S2JsonUtil.Feature;

/** s2-core README 와 MANUAL 8·9 장의 예제. "//@" 줄이 문서의 예제로 바뀐다(build.gradle.kts 의 generateDocExamples) */
class CoreExamples {

    public static class Address {
        String street = "Sejong-daero";
        String city = "Busan";
    }

    public static class Role {
        String name = "ADMIN";
    }

    public static class User {
        Long id = 1L;
        String fieldName = "value";
        String displayName = "before";
        String phone = "010";
        String createdAt = "2027-01-01";
        Address address = new Address();
        List<Role> roles = new ArrayList<>(List.of(new Role()));
    }

    public static class UserDTO {
        Long id;
        String displayName;
    }

    public static class RequestDto {
        Long id = 2L;
        String createdAt = "x";
        String nickName = "after";
        String phone;
    }

    record Item(String name, int qty) {
    }

    record Order(Long id, List<Item> items) {
    }

    final User user = new User();

    @Test
    void properties() {
        //@example s2-core/README: "address.street"
        assertEquals("Sejong-daero", street);
        assertEquals("ADMIN", firstRole);
        assertEquals("Seoul", user.address.city);
    }

    @Test
    void propertiesInTheManual() {
        //@example MANUAL: S2Util.getValue(user, "address.city")
        assertEquals("Busan", city);
        assertEquals("ADMIN", role);
        assertNotEquals("Busan", user.address.city);
    }

    @Test
    void cacheAndThreads() {
        var targetDto = user;
        //@example s2-core/README: S2Cache.isCaffeineEnabled()
        assertEquals("value", value);
        //@example s2-core/README: S2ThreadUtil.getCommonExecutor()
        assertNotNull(executor);
    }

    @Test
    void copying() {
        var userEntity = user;
        //@example MANUAL: S2Copier.from(userEntity)
        assertEquals(1L, dto.id);

        var requestDto = new RequestDto();
        var existingEntity = user;
        //@example MANUAL: .to(existingEntity);
        assertEquals(1L, user.id);
        assertEquals("2027-01-01", user.createdAt);
        assertEquals("after", user.displayName);
        assertEquals("010", user.phone);
    }

    @Test
    void json() {
        var order = new Order(1L, List.of(new Item("book", 2)));
        String arrayJson = "[{\"name\":\"book\",\"qty\":2}]";
        String text = "{ /* 설명 */ \"a\": 1, }";
        //@example MANUAL: S2JsonUtil.fromJsonList(arrayJson, Item.class)
        assertEquals(order, parsed);
        assertEquals(order.items(), items);
        assertEquals(1L, tree.get("id"));
        assertEquals(Map.of("a", 1L), relaxed);
        //@example MANUAL: retry: 0x3
        assertEquals(3L, config.get("retry"));
    }
}
