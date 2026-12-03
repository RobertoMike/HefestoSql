package io.github.robertomike.hefesto.postgres

import org.hibernate.boot.model.FunctionContributions
import org.hibernate.boot.model.FunctionContributor
import org.hibernate.dialect.PostgreSQLDialect
import org.hibernate.query.sqm.produce.function.StandardFunctionReturnTypeResolvers
import org.hibernate.type.StandardBasicTypes

/**
 * Registers PostgreSQL functions and operators as HQL functions, so they are written in HQL, JPQL `@Query` and the
 * Criteria API like any other function, with every value bound as a parameter. Registered only when the dialect is
 * PostgreSQL, and never over a function the dialect or the application already registered.
 *
 * | HQL                             | PostgreSQL                         | Result                  |
 * |---------------------------------|------------------------------------|-------------------------|
 * | `jsonb_text(json, key)`         | `json ->> key`                     | text                    |
 * | `jsonb_without(json, key)`      | `json - key`                       | the type of `json`      |
 * | `jsonb_has_key(json, key)`      | `jsonb_exists(json, key)` (`?`)    | boolean                 |
 * | `jsonb_typeof(json)`            | `jsonb_typeof(json)`               | text                    |
 * | `regexp_replace(s, p, r[, ...])` | `regexp_replace(s, p, r[, start[, n]][, flags])` | text      |
 * | `try_advisory_xact_lock(key)`   | `pg_try_advisory_xact_lock(hashtext(key))` | boolean         |
 *
 * `jsonb_has_key` uses the function form of `?`, which a GIN index on the column does not serve. Prefer
 * `jsonb_text(...) is not null` there, or an expression index.
 *
 * Found by Hibernate through `META-INF/services/org.hibernate.boot.model.FunctionContributor`.
 *
 * For a lock that waits (`pg_advisory_xact_lock` returns `void`), see [PostgresLocks].
 */
class PostgresFunctionContributor : FunctionContributor {
    override fun contributeFunctions(contributions: FunctionContributions) {
        if (contributions.dialect !is PostgreSQLDialect) return
        val registry = contributions.functionRegistry
        val types = contributions.typeConfiguration.basicTypeRegistry
        val text = types.resolve(StandardBasicTypes.STRING)
        val bool = types.resolve(StandardBasicTypes.BOOLEAN)

        fun absent(name: String) = registry.findFunctionDescriptor(name) == null

        if (absent(JSONB_TEXT)) {
            registry.patternDescriptorBuilder(JSONB_TEXT, "(?1->>?2)").setExactArgumentCount(2).setInvariantType(text).register()
        }
        if (absent(JSONB_WITHOUT)) {
            registry
                .patternDescriptorBuilder(JSONB_WITHOUT, "(?1-?2)")
                .setExactArgumentCount(2)
                .setReturnTypeResolver(StandardFunctionReturnTypeResolvers.useArgType(1))
                .register()
        }
        if (absent(JSONB_HAS_KEY)) {
            registry.patternDescriptorBuilder(JSONB_HAS_KEY, "jsonb_exists(?1,?2)").setExactArgumentCount(2).setInvariantType(bool).register()
        }
        if (absent(JSONB_TYPEOF)) {
            registry.namedDescriptorBuilder(JSONB_TYPEOF).setExactArgumentCount(1).setInvariantType(text).register()
        }
        if (absent(REGEXP_REPLACE)) {
            // 3 to 6 arguments: (s, pattern, replacement[, flags]) and, since PostgreSQL 16, [, start[, n[, flags]]].
            registry.namedDescriptorBuilder(REGEXP_REPLACE).setArgumentCountBetween(3, 6).setInvariantType(text).register()
        }
        if (absent(TRY_ADVISORY_XACT_LOCK)) {
            registry
                .patternDescriptorBuilder(TRY_ADVISORY_XACT_LOCK, "pg_try_advisory_xact_lock(hashtext(?1))")
                .setExactArgumentCount(1)
                .setInvariantType(bool)
                .register()
        }
    }

    companion object {
        const val JSONB_TEXT = "jsonb_text"
        const val JSONB_WITHOUT = "jsonb_without"
        const val JSONB_HAS_KEY = "jsonb_has_key"
        const val JSONB_TYPEOF = "jsonb_typeof"
        const val REGEXP_REPLACE = "regexp_replace"
        const val TRY_ADVISORY_XACT_LOCK = "try_advisory_xact_lock"
    }
}
