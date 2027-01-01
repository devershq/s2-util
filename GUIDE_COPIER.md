# S2Copier: Object Copy Guide 📋

🌐 **English** | [한국어](./GUIDE_COPIER.ko.md)

> **Copies between DTOs, entities, maps and records in one line**, with exclusions, name mapping, null skipping, deep copy and type conversion.

---

## 1. Quick Start

### 1-1. Basic Copy

```java
// Simple object copy between DTO and Entity

User entity = userRepository.findById(1L).orElseThrow();
UserDto dto = S2Copier.from(entity).to(UserDto.class);
```

### 1-2. Advanced Features

```java
// Advanced Mapping, Exclusion, and Partial Update

S2Copier.from(requestDto)
    .exclude("id", "secret")              // Field exclusion
    .map("nickName", "displayName")       // Property name sync
    .ignoreNulls()                        // Supports selective updates
    .to(existingEntity);                  // Naturally triggers JPA Dirty Checking
```

---

## 2. Core Features

### 2-1. Field Exclusion

```java
// Exclude sensitive or system fields from copying

User user = S2Copier.from(sourceUser)
    .exclude("id", "password", "secret")
    .to(User.class);

// User.id, password, secret are NOT copied
```

> For a `Map` target, both the source field names and the keys work. A name that looks like a typo of an existing field (`"passwrod"`) is reported once
> in a WARN log: that setting does nothing, so the password is copied.

### 2-2. Field Mapping

```java
// Map source field names to different target field names

UserDto dto = S2Copier.from(entity)
    .map("id", "userId")                 // entity.id → dto.userId
    .map("name", "fullName")             // entity.name → dto.fullName
    .map("address.city", "location")     // entity.address.city → dto.location
    .to(UserDto.class);

// Now entity.id → dto.userId
```

> **For the same field, the later setting wins.** `exclude("id").map("userId", "id")` fills `id` from `userId`; in the other order `id` is not copied.
> If a mapped name does not exist in the source or the target, the target's value is left as it is and a WARN is logged once.

### 2-3. Null-Aware Copying

```java
// Supports partial updates (PATCH semantics)

User existingUser = userRepository.findById(1L).orElseThrow();
UserUpdateDto updateDto = new UserUpdateDto("NewName", null, "newemail@example.com");

S2Copier.from(updateDto)
    .ignoreNulls()        // Only non-null values are copied
    .to(existingUser);    // Null values are NOT copied

// Result: name changed, age unchanged (was null), email changed
```

> **Properties missing from the source are left untouched.** A target field is copied only when the source has that property
> (field, getter or map key), so updating an entity from a DTO with only some fields keeps values such as `id` and `createdBy`.
> **A name the DTO also has is copied**, so `exclude` values that must not change, such as an `id` or `role` in the request body.
> `ignoreNulls()` skips values that the source **has but are null**. When a value's type differs from the target field,
> `S2Util.cast` tries to convert it (`"30"` → `int`); if it cannot, the field is skipped. An `Optional` is copied as the value
> inside (null when empty), and arrays, collections, maps and objects without a `toString()` of their own never go into a string field.

> **Only getters of the source are called:** `getName()` and `isActive()`, an accessor named after a field (`name()`), and the
> methods of records and annotations. A method that computes a value without a field, such as `fullName()`, cannot be told apart
> from one that changes the source, such as `cancel()`; to copy it, name it with `map("fullName", "fullName")` or make it
> `getFullName()`. A method that was not called is reported once in a WARN log; `exclude` it if its value is not wanted.

> **A new object of the same class** (`from(user).to(User.class)`) gets the values stored in the fields, without going through getters and setters. A getter
> that hides part of a value (`getPhone()` → `010-****-1234`) does not change what the copy holds. Getters and setters are used when copying to another class
> or into an existing object.

> **The source is one object.** An `Optional` stands for the value inside (`IllegalArgumentException` when empty). A list, an array or a string has no properties
> to copy and throws `IllegalArgumentException`; copy its elements: `list.stream().map(item -> S2Copier.from(item).to(ItemDto.class)).toList()`

### 2-4. Map ↔ DTO Conversion

```java
// Copy from DTO to Map

UserDto dto = new UserDto("user001", "Alice", 30);

Map<String, Object> map = S2Copier.from(dto)
    .map("id", "userId")              // Field mapping still works
    .to(new HashMap<>());

// map: {userId: "user001", name: "Alice", age: 30}

// Copy from Map to DTO

Map<String, Object> sourceMap = Map.of(
    "userId", "user002",
    "name", "Bob",
    "age", 25
);

UserDto result = S2Copier.from(sourceMap)
    .map("userId", "id")              // Reverse mapping
    .to(UserDto.class);

// result.id = "user002", result.name = "Bob", result.age = 25
```

> **Copying to a `Map` takes every field of the source**, including `private` fields without a getter and the fields of superclasses. Leave out values that must
> not reach a response or a log, such as a password hash, with `exclude("passwordHash")`, or copy to a DTO that has only the fields you need.

---

## 3. Deep Copy with Circular Reference Protection

S2Copier supports **deep copy** mode to create independent copies of nested objects, collections, and maps. Circular references are automatically detected and handled to prevent infinite loops.

### 3-1. Deep Copy All Fields

```java
// Deep copy all fields including nested objects

User userCopy = S2Copier.from(originalUser)
    .deep()                           // Enable deep copy for all fields
    .to(User.class);

// Modifications to nested objects in the original don't affect the copy
originalUser.getAddress().setCity("NewCity");
assert userCopy.getAddress().getCity().equals("Seoul"); // ✓ Not affected
```

### 3-2. Deep Copy Specific Fields

```java
// Mixed shallow and deep copy mode (performance optimization)

UserDetail userDetail = S2Copier.from(source)
    .deepOnly("tags", "addresses")    // Only these fields are deeply copied
    .to(UserDetail.class);

// Simple string fields are shallow copied (reference copy)
// Collection fields are deep copied (independent copy)
```

> The names may be those of the source or of the target (not paths). An earlier `deep()` no longer applies, so only the listed fields are deeply copied.

### 3-3. How Deep Copy Works

#### Shallow Copy - Default behavior

```java
// Default: shallow copy shares references

User original = new User("Alice", new Address("Seoul"));
User copy = S2Copier.from(original).to(User.class);

// Shallow copy: Address object is shared
assert copy.getAddress() == original.getAddress(); // Same reference!

original.getAddress().setCity("Busan");
assert copy.getAddress().getCity().equals("Busan"); // ✗ Copy affected
```

#### Deep Copy - With deep() method

```java
// With deep(): independent copy of nested objects

User original = new User("Alice", new Address("Seoul"));
User copy = S2Copier.from(original).deep().to(User.class);

// Deep copy: Address object is independently copied
assert copy.getAddress() != original.getAddress(); // Different object

original.getAddress().setCity("Busan");
assert copy.getAddress().getCity().equals("Seoul"); // ✓ Copy not affected
```

### 3-4. Circular Reference Handling

#### The Problem

```java
// Circular reference creates infinite loop

ClassA a = new ClassA("A");
ClassB b = new ClassB("B");
a.setRef(b);      // A points to B
b.setRef(a);      // B points back to A (circular!)

// Without proper handling, deep copy would loop infinitely
```

#### The Solution

S2Copier uses **IdentityHashMap** to track already-copied objects:

1. **Visited Tracking**: Store copied objects in `IdentityHashMap<Object, Object>`
2. **Cycle Detection**: Before copying, check if object is already in the map
3. **Reference Reuse**: Return already-copied instance instead of re-copying

```java
// Graceful handling of circular references

ClassA aCopy = S2Copier.from(a).deep().to(ClassA.class);

// aCopy and aCopy.getRef().getRef() are properly linked
// without infinite recursion
assert aCopy != a;
assert aCopy.getRef() != b;
assert aCopy.getRef().getRef() == aCopy; // Circular reference preserved correctly

```

### 3-5. Safety Mechanism: MAX_DEPTH Limit

A **MAX_DEPTH limit (500)** provides a secondary safeguard against unexpectedly deep object graphs. A level that goes through a list counts as two
(about 250 levels for a tree whose nodes hold a list of children):

```java
// If nesting exceeds MAX_DEPTH, exception is thrown

try {
    ClassA copy = S2Copier.from(deeplyNested).deep().to(ClassA.class);
} catch (S2RuntimeException e) {
    if (e.getMessage().contains("Maximum deep copy depth exceeded")) {
        // Handle MAX_DEPTH exceeded
        System.out.println("Object nesting too deep");
    }
}
```

---

## 4. Supported Types for Deep Copy

### 4-1. Primitive Wrappers

```java
// Immutable types: returned as-is

Integer, Long, Double, Float, Boolean, Byte, Short, Character
String
```

### 4-2. Collections

```java
// Recursively deep copy each element

// Copied into the same kind (implementations with a public no-arg constructor, e.g. ConcurrentHashMap, CopyOnWriteArrayList, ArrayDeque)
List, ArrayList, LinkedList, CopyOnWriteArrayList
Set, HashSet, LinkedHashSet, TreeSet/ConcurrentSkipListSet (keeps its comparator), EnumSet
Queue/Deque: ArrayDeque, PriorityQueue (keeps its comparator)
// Immutable collections that cannot be created (List.of, ...) become ArrayList / LinkedHashSet
// If the new collection does not fit the field type (ArrayBlockingQueue, ...), the original is shared and a WARN is logged once per class
```

> Element types are neither compared nor converted. Copying a `List<Order>` into a `List<OrderDto>` field puts `Order` objects in it and reading them throws `ClassCastException`; `exclude` such a field and copy its elements one by one.

### 4-3. Maps

```java
// Recursively deep copy each value

// Copied into the same kind
HashMap, LinkedHashMap, ConcurrentHashMap
TreeMap/ConcurrentSkipListMap (keeps its comparator), EnumMap
// Immutable maps that cannot be created (Map.of, ...) become LinkedHashMap
```

### 4-3-1. Records

```java
// to(Record.class) uses the canonical constructor (mappings, exclusions and deep copy apply; missing components are null/0)
Person p = S2Copier.from(dto).to(Person.class);
// A record instance cannot be modified, so to(record) throws IllegalArgumentException
// Nested records met during a deep copy are recreated with deep-copied components (kept as is when all values are immutable)
```

### 4-4. Custom Objects

```java
// Any class with:

// 1. Accessible fields
// 2. A no-argument constructor
// 3. Proper getters/setters

// Without a no-arg constructor, deep copy shares the original instance (DEBUG log)
// Objects of JDK classes other than collections, maps and Date (AtomicInteger, Calendar, ...) are shared too, and so are objects that
// extend a JDK class holding a value (extends SimpleEntry, ...), as the inherited value cannot be copied (WARN once per class).
// Changing a shared object changes the source

public class User {
    private String name;
    private Address address;

    public User() {}  // Required: no-arg constructor
    public User(String name, Address address) { ... }

    // Getters/setters for S2Copier
    public String getName() { return name; }
    public void setName(String name) { this.name = name; }
    public Address getAddress() { return address; }
    public void setAddress(Address address) { this.address = address; }
}
```

---

## 5. Advanced Usage

### 5-1. Combining All Features

```java
// Deep copy + field mapping + exclusion + null handling

User copy = S2Copier.from(source)
    .deepOnly("preferences")      // Only deep copy this field (deep() for all fields)
    .map("id", "userId")          // Field name mapping
    .exclude("secret")            // Exclude sensitive fields
    .ignoreNulls()                // Ignore null values
    .to(User.class);
```

### 5-2. Map Target with Deep Copy

```java
// Deep copy from DTO to Map

UserDto dto = new UserDto("user001", "Alice", 30, new Address("Seoul"));

Map<String, Object> deepMap = S2Copier.from(dto)
    .deep()
    .to(new HashMap<>());

// All nested objects are independently copied
```

### 5-3. Fluent Chaining

```java
// All methods return the copier for easy chaining

UserDto result = S2Copier.from(source)
    .deepOnly("tags", "addresses")
    .exclude("password")
    .map("userId", "id")
    .ignoreNulls()
    .to(UserDto.class);  // Returns UserDto instance

// Can also instantiate target class

Map<String, Object> map = S2Copier.from(source)
    .deep()
    .to(new HashMap<>());  // Provides target instance
```

---

## 6. Common Patterns

### 6-1. Safe Cache/Buffer

```java
// Ensure modifications to returned copy don't affect original

public class UserService {
    private User cachedUser;

    public User getUserCopy() {
        return S2Copier.from(cachedUser)
            .deepOnly("preferences", "settings")
            .to(User.class);
    }
}
```

### 6-2. Snapshot for Auditing

```java
// Create complete, independent snapshot for audit trail

public void auditUserChange(User original, User modified) {
    User snapshot = S2Copier.from(original)
        .deep()
        .to(User.class);

    auditLog.record(snapshot, modified);
}
```

> On a JPA entity, `deep()` follows every association to the end and loads the lazy ones. With bidirectional associations this can run many SQL queries and reach the depth limit (3-5), so leave out the associations you do not record with `exclude("orders")`, or pick only the ones you do with `deepOnly("roles")`.

### 6-3. Form Submission Safety

```java
// Prevent accidental modifications to original entity

@PostMapping("/users/{id}")
public ResponseEntity<?> updateUser(
        @PathVariable Long id,
        @RequestBody UserDto dto) {

    User entity = userRepository.findById(id).orElseThrow();

    // Create a safe copy before applying changes
    User originalState = S2Copier.from(entity)
        .deepOnly("roles", "permissions")
        .to(User.class);

    // The URL's id selects the row, so the id in the body is not copied
    S2Copier.from(dto).exclude("id").to(entity);

    // Log original state
    auditLog.record(originalState, entity);

    return ResponseEntity.ok(userRepository.save(entity));
}
```

### 6-4. PATCH Operations

```java
// PATCH: Only update provided fields

@PatchMapping("/users/{id}")
public ResponseEntity<?> patchUser(
        @PathVariable Long id,
        @RequestBody UserPatchDto patchDto) {

    User entity = userRepository.findById(id).orElseThrow();

    // Apply PATCH semantics: null values are ignored
    S2Copier.from(patchDto)
        .exclude("id")        // An id in the body cannot change another row
        .ignoreNulls()
        .to(entity);

    return ResponseEntity.ok(userRepository.save(entity));
}
```

---

## 7. Performance Considerations

### 7-1. When to Use Deep Copy

```
✅ Independent copies of nested objects needed
✅ Modifications to copy shouldn't affect original
✅ Working with temporary copies for calculations
✅ Creating snapshots for auditing
```

### 7-2. When to Avoid Deep Copy

```
❌ Shallow references are sufficient
❌ Dealing with extremely large object graphs
❌ In tight loops or high-frequency operations
❌ When objects are nested very deep (> 500 levels, or 250 through lists)
```

### 7-3. Optimization Tips

Copying one DTO with 10 fields takes about 1µs (measured on Java 17 and 21; Spring's `BeanUtils.copyProperties` takes about 0.2µs under the same conditions).
For the few hundred objects of one request the difference does not show. In a loop that moves hundreds of thousands of objects, call the setters yourself or use
a code generator such as MapStruct.

```java
// ✓ Better: Only deep copy what you need

copy = S2Copier.from(source)
    .deepOnly("collectionField1", "collectionField2")  // Selective
    .to(Target.class);

// ✗ Less optimal: Deep copy everything

copy = S2Copier.from(source)
    .deep()  // All fields, including simple strings
    .to(Target.class);

// ✓ Better: Don't deep copy in loops

for (int i = 0; i < 1000; i++) {
    // Shallow copy is much faster
    Result temp = S2Copier.from(template).to(Result.class);
}

// ✗ Not recommended: Deep copy in loops

for (int i = 0; i < 1000; i++) {
    // Deep copy overhead multiplied 1000 times!
    Result temp = S2Copier.from(template).deep().to(Result.class);
}
```

---

## 8. Troubleshooting

### 8-1. "Unable to instantiate target class"

```
Error: S2RuntimeException - Failed to instantiate target class

Cause: The class doesn't have a no-argument constructor

Solution:
Add a public no-arg constructor
public MyClass() {}
```

### 8-2. "Maximum deep copy depth exceeded"

```
Error: S2RuntimeException - Maximum deep copy depth exceeded (MAX_DEPTH=500)

Cause: Object nesting exceeds 500 levels (a level through a list counts as two)

Solution:
Use deepOnly() instead of deep()
copy = S2Copier.from(source)
    .deepOnly("otherField")  // Skip the deeply nested one
    .to(Target.class);
```

### 8-3. Circular references causing issues

```
Error: Various errors during deep copy

Cause: Circular reference not properly handled

Solution:
This should be automatic, but check for:
1. Ensure IdentityHashMap is being used
2. Check MAX_DEPTH protection is in place
3. Consider using deepOnly() for critical fields
```

---

## 9. Best Practices

```
1. ✅ Use deepOnly() for performance

2. ✅ Test with circular references

3. ✅ Monitor performance impact

4. ✅ Document mutable fields

5. ❌ Avoid deep copy in hot paths

6. ❌ Don't deep copy in tight loops

7. ✅ Chain methods for readability

8. ✅ Use field mapping for flexibility
```

---

## 10. Comparison Matrix

| Feature            |  Shallow Copy  |    Deep Copy    | Deep Copy (Selective) |
| ------------------ | :------------: | :-------------: | :-------------------: |
| **Speed**          |     ⚡⚡⚡     |      ⚡⚡       |        ⚡⚡⚡         |
| **Memory**         |       🟢       |       🟡        |          🟢           |
| **Nested Objects** |   🔗 Shared    | ✅ Independent  |   ✅ Independent\*    |
| **Collections**    |   🔗 Shared    | ✅ Independent  |   ✅ Independent\*    |
| **Circular Refs**  | ⚠️ Not handled | ✅ Auto handled |    ✅ Auto handled    |
| **Field Mapping**  |       ✅       |       ✅        |          ✅           |
| **Use Case**       |  Simple copy   | Safety critical |       Balanced        |

\* = Only specified fields
