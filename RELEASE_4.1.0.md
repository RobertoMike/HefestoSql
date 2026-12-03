# Release 4.1.0 - Preparation Guide

**Branch:** `feature/postgres-functions`
**Type:** Minor release (additive), plus a behaviour fix in `hefesto-base`
**Tag:** `v4.1.0-all` (publishes **both** artifacts: hefesto-hibernate 4.1.0 depends on hefesto-base 2.1.0)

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

**Behaviour change for 4.0.0 users:** a query that used `whereIsNull` / `whereIsNotNull` inside `whereAny { }`, or
`orWhereIsNull` / `orWhereIsNotNull`, now returns the rows the OR describes (usually more rows than before). `whereAll`
and the plain `whereIsNull` / `whereIsNotNull` are unchanged.

If you build `Where` yourself, note the same trap: `Where(field, Operator.IS_NULL, WhereOperator.OR)` still resolves to
`(field, operator, value)`. Use `Where.make(field, operator, whereOperator)` or pass the value explicitly.

Covered by `NullChecksInOrConditionsTest` (Criteria) and `HqlNullChecksInOrConditionsTest` (HQL) on MySQL,
which compare the exact ids returned (the earlier group tests only checked `assertNotNull`), and by the DB-free
`NullChecksOperatorTest` in hefesto-base (including the property-reference overloads).

## Added (hefesto-hibernate 4.1.0): PostgreSQL functions

Package `io.github.robertomike.hefesto.postgres`. **PostgreSQL only**: on MySQL or any other dialect nothing is
registered, and MySQL's own functions (for example `REGEXP_REPLACE`) keep working as before
(`PostgresFunctionsNotOnMySqlTest`).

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
| `regexp_replace(s, pattern, replacement[, start[, n]][, flags])` | same (3 to 6 arguments, `start`/`n` need PostgreSQL 16) | text |
| `try_advisory_xact_lock(key)` | `pg_try_advisory_xact_lock(hashtext(key))` | boolean |

`jsonb_has_key` uses the function form of `?`, which a GIN index does not serve.

### `PostgresCriteria`

Typed Criteria API builders for the functions above (`jsonbText`, `jsonbWithout`, `jsonbHasKey`,
`jsonbTypeof`, `regexpReplace`), for `whereCustom` and hand-built queries. Keys, patterns and flags are bound JDBC
parameters (through `HibernateCriteriaBuilder.value`); only with `hibernate.criteria.value_handling_mode=inline` does
Hibernate write them as escaped literals, as it does for every Criteria value.

### `PostgresLocks`

`xactLock(entityManager, key)` (waits) and `tryXactLock(entityManager, key)`: transaction-level advisory
locks keyed by `hashtext(key)`, with the key bound as a parameter. `pg_advisory_xact_lock` returns
`void`, so it is run as a Criteria select rather than registered as an HQL function. It is the same lock as a native
`pg_advisory_xact_lock(hashtext(:key))`, so existing native queries and `PostgresLocks` exclude each other. `hashtext`
is 32-bit: two different keys can share a lock (they then only wait for each other).

Not added, because Hibernate already covers them:
- Interval arithmetic: HQL's `timestamp + n minute` / `- (:seconds) second` work on PostgreSQL, so no
  `make_interval` helper is needed.
- PostGIS: `hibernate-spatial` registers `st_x`/`st_y` for `geometry`. For a `geography` column use
  `function('st_x', function('geometry', column))`.

### Tests

`PostgresFunctionsTest` runs against a real PostgreSQL 16 through Testcontainers (Docker required,
available on `ubuntu-latest`): the functions in HQL, Criteria and `whereCustom`, values bound (and safely escaped
in `inline` value handling mode), `regexp_replace` with 5 arguments, `xactLock` waiting for the holder, `tryXactLock`, and the lock being
the one the native form takes. New test dependencies: `org.testcontainers:postgresql:1.21.4`,
`org.postgresql:postgresql:42.7.14`.

### Review fixes on top of the first draft

- `PostgresCriteria` wrote keys/patterns into the SQL as escaped string literals (`cb.literal`); they are bound now.
- `regexp_replace` accepted only 3-4 arguments, rejecting PostgreSQL 16's `start`/`n` forms;
  it accepts 3-6 now.
- Release tag corrected to `v4.1.0-all` (a `-hefesto-hibernate` tag would not publish hefesto-base 2.1.0, leaving
  hefesto-hibernate 4.1.0 with an unresolvable dependency).

---

## Release steps

- [ ] Merge `feature/postgres-functions` into `master` and wait for the `Testing the build process` run to pass.
- [ ] Create the GitHub release with tag **`v4.1.0-all`** on `master`. This triggers `maven-publish.yml`, which publishes
      hefesto-base 2.1.0 and then hefesto-hibernate 4.1.0 to Maven Central.
- [ ] If hefesto-base publishes and hefesto-hibernate fails, do not re-run the same release (base 2.1.0 cannot be
      uploaded twice): create a second release tagged `v4.1.0-hefesto-hibernate`.
- [ ] Check `https://repo1.maven.org/maven2/io/github/robertomike/hefesto-hibernate/4.1.0/` and
      `.../hefesto-base/2.1.0/`.
