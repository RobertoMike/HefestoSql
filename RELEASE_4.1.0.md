# Release 4.1.0 - Preparation Guide

**Branch:** `feature/postgres-functions`
**Type:** Minor release (additive), plus a fix in `hefesto-base`

| Artifact | Version |
|---|---|
| `io.github.robertomike:hefesto-hibernate` | 4.0.0 → **4.1.0** |
| `io.github.robertomike:hefesto-base` | 2.0.0 → **2.1.0** |

---

## Fixed (hefesto-base 2.1.0)

**IS NULL / IS NOT NULL were joined with AND inside OR groups.**
`WhereGroupContext.whereIsNull` / `whereIsNotNull` (inside `whereAny { }`) and the top-level
`orWhereIsNull` / `orWhereIsNotNull` called `Where(field, Operator.IS_NULL, WhereOperator.OR)`.
That call resolves to the primary constructor `Where(field, operator, value: Any?)`, so the
`WhereOperator` became the condition's *value* and the condition kept the default `AND`. The query was
then `(a = ? AND x IS NULL)` instead of `(a = ? OR x IS NULL)`. The four call sites now pass an explicit
`null` value to the four-argument constructor. No public API changed.

Covered by `NullChecksInOrConditionsTest` (Criteria) and `HqlNullChecksInOrConditionsTest` (HQL),
which compare the exact ids returned (the earlier group tests only checked `assertNotNull`).

## Added (hefesto-hibernate 4.1.0): PostgreSQL functions

Package `io.github.robertomike.hefesto.postgres`.

### `PostgresFunctionContributor` (HQL / JPQL / Criteria)

Registered automatically through `META-INF/services/org.hibernate.boot.model.FunctionContributor`. It does
nothing unless the dialect is PostgreSQL, and it never replaces a function the dialect or the application
already registered.

| HQL | PostgreSQL | Result |
|---|---|---|
| `jsonb_text(json, key)` | `json ->> key` | text |
| `jsonb_without(json, key)` | `json - key` | the type of `json` |
| `jsonb_has_key(json, key)` | `jsonb_exists(json, key)` (the `?` operator) | boolean |
| `jsonb_typeof(json)` | `jsonb_typeof(json)` | text |
| `regexp_replace(s, pattern, replacement[, flags])` | same | text |
| `try_advisory_xact_lock(key)` | `pg_try_advisory_xact_lock(hashtext(key))` | boolean |

`jsonb_has_key` uses the function form of `?`, which a GIN index does not serve.

### `PostgresCriteria`

Typed Criteria API builders for the functions above (`jsonbText`, `jsonbWithout`, `jsonbHasKey`,
`jsonbTypeof`, `regexpReplace`), for `whereCustom` and hand-built queries.

### `PostgresLocks`

`xactLock(entityManager, key)` (waits) and `tryXactLock(entityManager, key)`: transaction-level advisory
locks keyed by `hashtext(key)`, with the key bound as a parameter. `pg_advisory_xact_lock` returns
`void`, so it is run as a Criteria select rather than registered as an HQL function.

Not added, because Hibernate already covers them:
- Interval arithmetic: HQL's `timestamp + n minute` / `- (:seconds) second` work on PostgreSQL, so no
  `make_interval` helper is needed.
- PostGIS: `hibernate-spatial` registers `st_x`/`st_y` for `geometry`. For a `geography` column use
  `function('st_x', function('geometry', column))`.

### Tests

`PostgresFunctionsTest` runs against a real PostgreSQL 16 through Testcontainers (Docker required,
available on `ubuntu-latest`). New test dependencies: `org.testcontainers:postgresql:1.21.4`,
`org.postgresql:postgresql:42.7.14`.

---

## Release steps

- [ ] Review and merge `feature/postgres-functions` into `master`.
- [ ] Tag `v4.1.0-hefesto-hibernate` and create the GitHub release. This triggers **Maven Central publication**
      (`maven-publish.yml`), so it is the owner's call.
