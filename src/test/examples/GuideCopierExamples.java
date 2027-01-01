package docs;

import static org.junit.jupiter.api.Assertions.*;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import org.junit.jupiter.api.Test;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;

import io.github.devers2.s2util.core.S2Copier;
import io.github.devers2.s2util.exception.S2RuntimeException;

/** GUIDE_COPIER 의 예제. "//@example" 줄이 문서의 예제로 바뀐다(build.gradle.kts 의 generateDocExamples) */
class GuideCopierExamples {

    // ---- 예제가 쓰는 클래스 ----

    public static class Address {
        String city;

        public Address() {
        }

        Address(String city) {
            this.city = city;
        }

        public String getCity() {
            return city;
        }

        public void setCity(String city) {
            this.city = city;
        }
    }

    public static class User {
        Long id;
        String name;
        Integer age;
        String email;
        String password;
        String secret;
        String userId;
        String displayName;
        Address address;
        Map<String, Address> preferences;
        Map<String, Address> settings;
        List<Address> addresses;
        List<Address> roles;
        List<Address> permissions;
        List<Address> tags;

        public User() {
        }

        User(String name, Address address) {
            this.name = name;
            this.address = address;
        }

        public Address getAddress() {
            return address;
        }
    }

    public static class UserDto {
        String id;
        String userId;
        String name;
        String fullName;
        String location;
        Integer age;
        String password;
        Address address;
        List<Address> tags;
        List<Address> addresses;

        public UserDto() {
        }

        UserDto(String id, String name, int age) {
            this(id, name, age, null);
        }

        UserDto(String id, String name, int age, Address address) {
            this.id = id;
            this.name = name;
            this.age = age;
            this.address = address;
        }
    }

    public static class UserDetail {
        Address address;
        List<Address> tags;
        List<Address> addresses;
    }

    public static class Target {
        List<String> collectionField1 = new ArrayList<>();
        List<String> collectionField2 = new ArrayList<>();
    }

    public static class Result {
        List<String> collectionField1;
    }

    public static class RequestDto {
        Long id = 99L;
        String secret = "x";
        String nickName = "nick";
        String name;
    }

    record UserUpdateDto(String name, Integer age, String email) {
    }

    record UserPatchDto(Long id, String name, Integer age) {
    }

    record Person(String id, String name, int age) {
    }

    public static class ClassA {
        String name;
        ClassB ref;

        public ClassA() {
        }

        ClassA(String name) {
            this.name = name;
        }

        public ClassB getRef() {
            return ref;
        }

        public void setRef(ClassB ref) {
            this.ref = ref;
        }
    }

    public static class ClassB {
        String name;
        ClassA ref;

        public ClassB() {
        }

        ClassB(String name) {
            this.name = name;
        }

        public ClassA getRef() {
            return ref;
        }

        public void setRef(ClassA ref) {
            this.ref = ref;
        }
    }

    static class UserRepository {
        final Map<Long, User> rows = new HashMap<>();

        Optional<User> findById(Long id) {
            return Optional.ofNullable(rows.get(id));
        }

        User save(User user) {
            return user;
        }
    }

    static class AuditLog {
        User before;

        void record(User before, User after) {
            this.before = before;
        }
    }

    final UserRepository userRepository = new UserRepository();
    final AuditLog auditLog = new AuditLog();
    final User stored = new User("Old", new Address("Seoul"));

    GuideCopierExamples() {
        stored.id = 1L;
        stored.age = 20;
        stored.email = "old@example.com";
        stored.password = "pw";
        stored.secret = "s";
        stored.preferences = new HashMap<>(Map.of("home", new Address("Busan")));
        stored.tags = new ArrayList<>(List.of(new Address("tag")));
        stored.addresses = new ArrayList<>(List.of(new Address("home")));
        stored.roles = new ArrayList<>(List.of(new Address("role")));
        userRepository.rows.put(1L, stored);
    }

    // ---- 예제 ----

    // 지원하는 타입 목록과 복사할 수 있는 클래스의 모양
    //@skip GUIDE_COPIER: Integer, Long, Double, Float
    //@skip GUIDE_COPIER: List, ArrayList, LinkedList
    //@skip GUIDE_COPIER: HashMap, LinkedHashMap, ConcurrentHashMap

    static class PojoRequirements {
        //@example GUIDE_COPIER: public User(String name, Address address)
    }

    @Test
    void basicCopy() {
        //@example GUIDE_COPIER: UserDto dto = S2Copier.from(entity).to(UserDto.class);
        assertEquals("1", dto.id);
        assertEquals("Old", dto.name);
    }

    @Test
    void mappingExclusionAndNulls() {
        var requestDto = new RequestDto();
        var existingEntity = stored;
        //@example GUIDE_COPIER: .to(existingEntity);
        assertEquals(1L, stored.id);
        assertEquals("s", stored.secret);
        assertEquals("nick", stored.displayName);
        assertEquals("Old", stored.name);
    }

    @Test
    void excludedFieldsAreNotCopied() {
        var sourceUser = stored;
        //@example GUIDE_COPIER: .exclude("id", "password", "secret")
        assertNull(user.id);
        assertNull(user.password);
        assertNull(user.secret);
        assertEquals("Old", user.name);
    }

    @Test
    void mappedNames() {
        var entity = stored;
        //@example GUIDE_COPIER: .map("address.city", "location")
        assertEquals("1", dto.userId);
        assertEquals("Old", dto.fullName);
        assertEquals("Seoul", dto.location);
    }

    @Test
    void nullsAreIgnored() {
        //@example GUIDE_COPIER: new UserUpdateDto("NewName"
        assertEquals("NewName", stored.name);
        assertEquals(20, stored.age);
        assertEquals("newemail@example.com", stored.email);
        assertEquals(1L, stored.id);
    }

    static class MapAndDto {
        public static class UserDto {
            String id;
            String name;
            Integer age;

            public UserDto() {
            }

            UserDto(String id, String name, int age) {
                this.id = id;
                this.name = name;
                this.age = age;
            }
        }

        @Test
        void mapAndDto() {
            //@example GUIDE_COPIER: Map<String, Object> sourceMap = Map.of(
            assertEquals("user001", map.get("userId"));
            assertEquals("Alice", map.get("name"));
            assertEquals(30, map.get("age"));
            assertEquals("user002", result.id);
            assertEquals("Bob", result.name);
            assertEquals(25, result.age);
        }
    }

    @Test
    void deepCopyIsIndependent() {
        var originalUser = stored;
        //@example GUIDE_COPIER: User userCopy = S2Copier.from(originalUser)
        assertEquals("Seoul", userCopy.getAddress().getCity());
    }

    @Test
    void shallowCopySharesReferences() {
        //@example GUIDE_COPIER: assert copy.getAddress() == original.getAddress();
        assertSame(original.getAddress(), copy.getAddress());
    }

    @Test
    void deepCopySharesNothing() {
        //@example GUIDE_COPIER: assert copy.getAddress() != original.getAddress();
        assertEquals("Seoul", copy.getAddress().getCity());
    }

    @Test
    void circularReferences() {
        //@example GUIDE_COPIER: a.setRef(b);
        //@example GUIDE_COPIER: ClassA aCopy = S2Copier.from(a).deep().to(ClassA.class);
        assertSame(aCopy, aCopy.getRef().getRef());
        assertNotSame(b, aCopy.getRef());
    }

    @Test
    void tooDeepNestingIsReported() {
        var deeplyNested = new ClassA("0");
        var last = deeplyNested;
        for (int i = 0; i < 2000; i++) {
            last.ref = new ClassB("b");
            last.ref.ref = new ClassA("a");
            last = last.ref.ref;
        }
        var out = System.out;
        var printed = new java.io.ByteArrayOutputStream();
        System.setOut(new java.io.PrintStream(printed));
        try {
            //@example GUIDE_COPIER: Maximum deep copy depth exceeded
        } finally {
            System.setOut(out);
        }
        assertTrue(printed.toString().contains("Object nesting too deep"));
    }

    @Test
    void recordsAreCreatedByTheirConstructor() {
        var dto = new UserDto("1", "Alice", 30);
        //@example GUIDE_COPIER: Person p = S2Copier.from(dto).to(Person.class);
        assertEquals(new Person("1", "Alice", 30), p);
    }

    @Test
    void combinedFeatures() {
        var source = stored;
        //@example GUIDE_COPIER: .deepOnly("preferences")      //
        assertEquals("1", copy.userId);
        assertNull(copy.secret);
        assertNotSame(source.preferences, copy.preferences);
        assertSame(source.address, copy.address); // 나머지는 얕은 복사
    }

    @Test
    void deepCopyToMap() {
        //@example GUIDE_COPIER: Map<String, Object> deepMap = S2Copier.from(dto)
        assertNotSame(dto.address, deepMap.get("address"));
    }

    @Test
    void chaining() {
        var source = stored;
        source.userId = "u1";
        //@example GUIDE_COPIER: .exclude("password")
        assertEquals("u1", result.id);
        assertNull(result.password);
        assertNotSame(source.tags, result.tags);
        assertSame(source.address, result.address);
        assertEquals("Old", map.get("name"));
    }

    @Test
    void mixedShallowAndDeepCopy() {
        var source = stored;
        //@example GUIDE_COPIER: UserDetail userDetail = S2Copier.from(source)
        assertNotSame(source.tags, userDetail.tags);
        assertNotSame(source.addresses.get(0), userDetail.addresses.get(0));
        assertSame(source.address, userDetail.address);
    }

    @Test
    void optimizationTips() {
        var source = new Target();
        var template = new Target();
        Target copy;
        //@example GUIDE_COPIER: .deepOnly("collectionField1", "collectionField2")
        assertNotSame(source.collectionField1, copy.collectionField1);
    }

    //@example GUIDE_COPIER: public User getUserCopy()

    //@example GUIDE_COPIER: public void auditUserChange(

    @Test
    void auditSnapshot() {
        auditUserChange(stored, new User("New", null));
        assertEquals("Old", auditLog.before.name);
        assertNotSame(stored.address, auditLog.before.address);
    }

    //@example GUIDE_COPIER: public ResponseEntity<?> updateUser(

    //@example GUIDE_COPIER: public ResponseEntity<?> patchUser(

    /** 요청 본문의 id 로 주소가 가리킨 행이 아닌 다른 행을 바꿀 수 없어야 한다 */
    @Test
    void theIdInTheBodyIsIgnored() {
        updateUser(1L, new UserDto("7", "New", 30));
        assertEquals(1L, stored.id);
        assertEquals("New", stored.name);
        assertEquals("Old", auditLog.before.name);

        patchUser(1L, new UserPatchDto(7L, null, 31));
        assertEquals(1L, stored.id);
        assertEquals("New", stored.name);
        assertEquals(31, stored.age);
    }
}
