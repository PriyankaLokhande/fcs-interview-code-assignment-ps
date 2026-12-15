# Questions

Here we have 3 questions related to the code base for you to answer. It is not about right or wrong, but more about what's the reasoning behind your decisions.

1. In this code base, we have some different implementation strategies when it comes to database access layer and manipulation. If you would maintain this code base, would you refactor any of those? Why?

**Answer:**
```txt
Yes. Three different styles are mixed today:
 - Store      -> Active Record (Panache entity: Store.findById / store.persist()), used straight from the resource.
 - Product    -> Repository (ProductRepository) with a plain JPA entity.
 - Warehouse  -> Hexagonal: domain model + WarehouseStore port + WarehouseRepository adapter + separate DbWarehouse JPA entity.

I would converge on the Repository / ports-and-adapters approach used by Warehouse:
 - Business rules (location limits, capacity, stock matching) live in use cases that depend only on a port, so they are unit-testable with a mock and no database/Quarkus boot.
 - Persistence details (Panache, JPQL, soft delete via archivedAt) stay in one adapter and can change without touching the rules.
 - Active Record on Store couples REST, validation and persistence in one class and makes the "call the legacy system after commit" concern hard to test.
Trade-off: Warehouse's approach has more classes and a mapping step (DbWarehouse <-> Warehouse). For plain CRUD like Product I would keep it a simple Repository and not add use cases; I would apply the full hexagonal layout only where there is real business logic (Warehouse, Fulfilment). The key point is consistency inside the codebase, with the layering chosen by the amount of domain logic.
```
----
2. When it comes to API spec and endpoints handlers, we have an Open API yaml file for the `Warehouse` API from which we generate code, but for the other endpoints - `Product` and `Store` - we just coded directly everything. What would be your thoughts about what are the pros and cons of each approach and what would be your choice?

**Answer:**
```txt
Spec-first (OpenAPI, Warehouse):
  Pros: the contract is the single source of truth and is reviewed before coding; clients/docs/mocks can be generated; the compiler flags drift between spec and implementation (the generated interface must be implemented); good for multiple teams and public APIs.
  Cons: generator/build-plugin setup and learning curve; generated code can be awkward (e.g. its Warehouse bean vs. the domain Warehouse, so mapping is needed); the spec can become a bottleneck for small changes; limited control over error handling and annotations.
Code-first (Product, Store):
  Pros: fastest to write, idiomatic Quarkus, full control, easy to refactor with the IDE, no generation step.
  Cons: the contract is implicit and can change by accident; documentation/clients drift unless something like quarkus-smallrye-openapi is added; style and error handling diverge between resources (Store and Product each duplicate their own ErrorMapper).
My choice: spec-first for APIs consumed by other teams or systems (Warehouse), where the contract matters. For internal or simple CRUD, code-first is fine, but I would add quarkus-smallrye-openapi so the spec is still published and can be diff-checked in CI. Whichever is chosen, use one approach consistently and a shared exception mapper.
```
----
3. Given the need to balance thorough testing with time and resource constraints, how would you prioritize and implement tests for this project? Which types of tests would you focus on, and how would you ensure test coverage remains effective over time?

**Answer:**
```txt
Prioritise by risk and by cost/benefit (test pyramid):
 1. Unit tests for business rules first (fast, many): the Create/Replace/Archive use cases and fulfilment limits, using Mockito on the ports. Cover each rule's happy path and each rejection (duplicate code, unknown location, max warehouses, capacity, stock mismatch). This is where bugs cost the most.
 2. A smaller set of @QuarkusTest / REST-assured integration tests on a real database: the endpoints, HTTP status mapping (201/400/404/409), transactions and soft-delete queries, and that the legacy gateway is called only after commit (and not on rollback).
 3. A few end-to-end smoke tests (@QuarkusIntegrationTest on the packaged app) for critical flows, e.g. create -> replace -> archive.
Keeping coverage effective over time:
 - Run the tests on every PR in CI and fail the build on red.
 - Use JaCoCo with a coverage gate on the domain/usecases packages (e.g. >= 80% branch) instead of a global vanity number.
 - Every bug fix starts with a failing regression test.
 - Keep tests deterministic and independent (reset the DB per test, inject a Clock instead of LocalDateTime.now() where time matters), and consider mutation testing on the use cases to check the assertions are meaningful.
 - Add contract checks (OpenAPI diff) so API changes are noticed.
```