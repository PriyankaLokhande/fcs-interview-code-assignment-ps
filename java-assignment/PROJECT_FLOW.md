# Project Flow Overview

Quarkus (Java, Maven) monolith for a fulfilment domain: **Stores**, **Products**, **Warehouses**, **Locations**.
Persistence: Hibernate ORM + Panache. DB: PostgreSQL (`%prod`), in-memory H2/dev-test default otherwise. Schema is created with `drop-and-create` and seeded from `import.sql` on each start.

> Status legend: ✅ implemented · ⚠️ implemented but needs change · ❌ stub (`UnsupportedOperationException`)

---

## 1. Architecture

```mermaid
flowchart LR
    Client[HTTP Client] --> SR[StoreResource /store]
    Client --> PR[ProductResource /product]
    Client --> WR[WarehouseResourceImpl /warehouse]

    SR --> StoreE[(Store)]
    SR --> LG[LegacyStoreManagerGateway]
    PR --> ProdRepo[ProductRepository] --> ProdE[(Product)]

    subgraph Hexagonal - Warehouse module
      WR --> UC[Create / Replace / Archive UseCases]
      UC --> Port[WarehouseStore port]
      UC --> LR[LocationResolver port]
      Port --> WRepo[WarehouseRepository adapter] --> WE[(warehouse table / DbWarehouse)]
      LR --> LGW[LocationGateway - static list]
    end
```

Package layout (`com.fulfilment.application.monolith`):

| Package | Purpose |
|---|---|
| `stores` | `Store` entity, REST resource, legacy-system gateway |
| `products` | `Product` entity, repository, REST resource |
| `location` | `LocationGateway` – in-memory list of valid locations |
| `warehouses.adapters.restapi` | `WarehouseResourceImpl` implements OpenAPI-generated `WarehouseResource` |
| `warehouses.adapters.database` | `DbWarehouse` entity + `WarehouseRepository` (implements `WarehouseStore`) |
| `warehouses.domain.models` | `Warehouse`, `Location` POJOs |
| `warehouses.domain.ports` | Interfaces: `WarehouseStore`, `LocationResolver`, `Create/Replace/ArchiveWarehouseOperation` |
| `warehouses.domain.usecases` | Business logic (Create / Replace / Archive) |

The REST contract for warehouses comes from `src/main/resources/openapi/warehouse-openapi.yaml`; code is generated into `com.warehouse.api`.

---

## 2. Database

Tables are generated from entities; seed data from `import.sql`.

```mermaid
erDiagram
    STORE {
      bigint id PK
      varchar(40) name UK
      int quantityProductsInStock
    }
    PRODUCT {
      bigint id PK
      varchar(40) name UK
      varchar description
      decimal(10_2) price
      int stock
    }
    WAREHOUSE {
      bigint id PK
      varchar businessUnitCode
      varchar location
      int capacity
      int stock
      timestamp createdAt
      timestamp archivedAt
    }
```

No FK relations exist today. (The BONUS task would add a fulfilment link table: Warehouse ↔ Product ↔ Store.)

### Seed data
| Table | Rows |
|---|---|
| store | 1 TONSTAD(10), 2 KALLAX(5), 3 BESTÅ(3) |
| product | 1 TONSTAD(10), 2 KALLAX(5), 3 BESTÅ(3) |
| warehouse | `MWH.001` @ ZWOLLE-001 cap 100 stock 10; `MWH.012` @ AMSTERDAM-001 cap 50 stock 5; `MWH.023` @ TILBURG-001 cap 30 stock 27 |

A warehouse is **active** when `archivedAt IS NULL`. Archiving = setting `archivedAt` (soft delete).

### Valid locations (`LocationGateway`, in memory)
| Id | Max warehouses | Max capacity |
|---|---|---|
| ZWOLLE-001 | 1 | 40 |
| ZWOLLE-002 | 2 | 50 |
| AMSTERDAM-001 | 5 | 100 |
| AMSTERDAM-002 | 3 | 75 |
| TILBURG-001 | 1 | 40 |
| HELMOND-001 | 1 | 45 |
| EINDHOVEN-001 | 2 | 70 |
| VETSBY-001 | 1 | 90 |

---

## 3. Endpoints

| Method | Path | Description | Status |
|---|---|---|---|
| GET | `/product`, `/product/{id}` | list / get | ✅ |
| POST/PUT/DELETE | `/product[/{id}]` | create / update / delete | ✅ |
| GET | `/store`, `/store/{id}` | list / get | ✅ |
| POST/PUT/PATCH/DELETE | `/store[/{id}]` | write + legacy sync | ⚠️ (legacy call happens inside transaction) |
| GET | `/warehouse` | list all | ✅ (note: returns archived too) |
| POST | `/warehouse` | create | ❌ |
| GET | `/warehouse/{id}` | get by id | ❌ |
| DELETE | `/warehouse/{id}` | archive | ❌ |
| POST | `/warehouse/{businessUnitCode}/replacement` | replace | ❌ |

Errors from Store/Product resources are mapped by an `ErrorMapper` to JSON: `{ "exceptionType", "code", "error" }`.

---

## 4. Flows

### 4.1 Product create (working)
```mermaid
sequenceDiagram
    Client->>ProductResource: POST /product {name, price, stock}
    ProductResource->>ProductResource: id != null? -> 422
    ProductResource->>ProductRepository: persist(product)
    ProductResource-->>Client: 201 + product
```
Example:
```http
POST /product
{"name":"HEMNES","description":"Bed","price":199.99,"stock":7}
→ 201 {"id":4,"name":"HEMNES",...}
```

### 4.2 Store create / update (Task 2)
Current behaviour: `store.persist()` then `legacyStoreManagerGateway.create...` **inside** the same `@Transactional` method → legacy system may be told about data that later rolls back.

Target behaviour: call legacy only **after commit**.

```mermaid
sequenceDiagram
    Client->>StoreResource: POST /store {name:"MALM", quantityProductsInStock:4}
    StoreResource->>DB: persist Store (tx open)
    StoreResource->>StoreResource: fire CDI event / register Synchronization
    StoreResource->>DB: COMMIT
    DB-->>StoreResource: committed
    StoreResource->>Legacy: createStoreOnLegacySystem (AFTER_SUCCESS)
    StoreResource-->>Client: 201
```
Suggested implementation: `Event<StoreEvent>` + `@Observes(during = TransactionPhase.AFTER_SUCCESS)`, or `TransactionSynchronizationRegistry.registerInterposedSynchronization(afterCompletion status==COMMITTED)`.

Also note existing bugs: `update`/`patch` pass `updatedStore` (not the managed `entity`) to the gateway, and `patch` checks `entity.*` instead of `updatedStore.*`.

### 4.3 Location lookup (Task 1)
`resolveByIdentifier(id)` → find in static list by `identification` (return `null`/throw if unknown). Used by Create/Replace use cases for validation.

### 4.4 Warehouse create (Task 3)

```mermaid
flowchart TD
    A[POST /warehouse body] --> B{businessUnitCode already exists?}
    B -- yes --> E1[409/400 error]
    B -- no --> C{Location valid? LocationResolver}
    C -- no --> E2[400 error]
    C -- yes --> D{Active warehouses at location < maxNumberOfWarehouses?}
    D -- no --> E3[400 error]
    D -- yes --> F{sum capacities + new <= location.maxCapacity?}
    F -- no --> E4[400 error]
    F -- yes --> G{capacity >= stock?}
    G -- no --> E5[400 error]
    G -- yes --> H[createdAt=now; WarehouseStore.create]
    H --> I[201 Created]
```

Example (using seed data): create `MWH.100` at `ZWOLLE-001` → rejected, location allows only 1 warehouse and `MWH.001` already occupies it. Create `MWH.100` at `AMSTERDAM-001`, capacity 40, stock 10 → OK (50+40 ≤ 100, 1 < 5).

### 4.5 Warehouse replace

```mermaid
flowchart TD
    A[POST /warehouse/code/replacement body] --> B{Active warehouse with code exists?}
    B -- no --> E1[404]
    B -- yes --> C{New location valid?}
    C -- no --> E2[400]
    C -- yes --> D{new.capacity >= old.stock?}
    D -- no --> E3[400]
    D -- yes --> F{new.stock == old.stock?}
    F -- no --> E4[400]
    F -- yes --> G[capacity/location limits ok?]
    G -- yes --> H[archive old: archivedAt=now]
    H --> I[create new with same businessUnitCode, createdAt=now]
    I --> J[200 + new warehouse]
    G -- no --> E5[400]
```

Example: replace `MWH.023` (stock 27) with `{location:"TILBURG-001", capacity:35, stock:27}` → OK. With `stock:20` → rejected (stock mismatch). With `capacity:20` → rejected (cannot hold 27).

### 4.6 Warehouse archive
`DELETE /warehouse/{id}` → find warehouse (404 if missing) → set `archivedAt = now` → `WarehouseStore.update` → `204`.

### 4.7 Warehouse list (working)
`GET /warehouse` → `WarehouseRepository.getAll()` → `DbWarehouse.toWarehouse()` → mapped to generated API bean (`businessUnitCode, location, capacity, stock`).

---

## 5. What is left to implement

| Area | File | Work |
|---|---|---|
| Location | `LocationGateway` | implement `resolveByIdentifier` |
| Store | `StoreResource` | legacy call after commit |
| Warehouse repo | `WarehouseRepository` | implement `create`, `update`, `remove`, `findByBusinessUnitCode` (active only) |
| Use cases | `Create/Replace/ArchiveWarehouseUseCase` | validations above (inject `LocationResolver`) |
| REST | `WarehouseResourceImpl` | wire endpoints to use cases; map errors to 400/404/409 |
| Tests | `src/test/...` | use case unit tests (Mockito), endpoint tests |
| Bonus | new entity | Warehouse–Product–Store fulfilment with limits: 2 warehouses per product per store, 3 per store, 5 products per warehouse |

Other notes:
- `LocationGateway` has no CDI scope annotation; add `@ApplicationScoped` so it can be injected.
- `DbWarehouse.id` is not exposed in the domain `Warehouse`; `GET /warehouse/{id}` needs a decision (DB id vs business unit code).

## 6. Run

```bash
cd java-assignment
./mvnw quarkus:dev          # dev mode, http://localhost:8080
./mvnw test                 # tests
```
For `%prod` a PostgreSQL on `localhost:15432` (db/user/password `quarkus_test`) is required.

