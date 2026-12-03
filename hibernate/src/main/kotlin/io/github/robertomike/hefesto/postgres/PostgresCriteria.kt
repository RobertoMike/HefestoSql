package io.github.robertomike.hefesto.postgres

import io.github.robertomike.hefesto.postgres.PostgresFunctionContributor.Companion.JSONB_HAS_KEY
import io.github.robertomike.hefesto.postgres.PostgresFunctionContributor.Companion.JSONB_TEXT
import io.github.robertomike.hefesto.postgres.PostgresFunctionContributor.Companion.JSONB_TYPEOF
import io.github.robertomike.hefesto.postgres.PostgresFunctionContributor.Companion.JSONB_WITHOUT
import io.github.robertomike.hefesto.postgres.PostgresFunctionContributor.Companion.REGEXP_REPLACE
import jakarta.persistence.criteria.CriteriaBuilder
import jakarta.persistence.criteria.Expression
import jakarta.persistence.criteria.Predicate

/**
 * Typed Criteria API expressions for the PostgreSQL functions [PostgresFunctionContributor] registers, for
 * `whereCustom` and hand-built criteria queries. Every value is a bound parameter or a literal of the Criteria API, never
 * SQL text.
 *
 * ```kotlin
 * Hefesto.make(Reservation::class.java)
 *     .whereCustom { cb, _, root, _, _ -> cb.equal(PostgresCriteria.jsonbText(cb, root.get<Any>("userData"), "phone"), phone) }
 * ```
 */
object PostgresCriteria {
    /** `json ->> key`: the text of [key] in a jsonb value, null when it is absent. */
    @JvmStatic
    fun jsonbText(
        cb: CriteriaBuilder,
        json: Expression<*>,
        key: String,
    ): Expression<String> = cb.function(JSONB_TEXT, String::class.java, json, cb.literal(key))

    /** `json - key`: the jsonb value without [key]. */
    @JvmStatic
    fun <T> jsonbWithout(
        cb: CriteriaBuilder,
        json: Expression<T>,
        key: String,
    ): Expression<T> {
        @Suppress("UNCHECKED_CAST")
        val type = json.javaType as Class<T>
        return cb.function(JSONB_WITHOUT, type, json, cb.literal(key))
    }

    /** `json ? key`: whether the jsonb object has [key]. */
    @JvmStatic
    fun jsonbHasKey(
        cb: CriteriaBuilder,
        json: Expression<*>,
        key: String,
    ): Predicate = cb.isTrue(cb.function(JSONB_HAS_KEY, Boolean::class.javaObjectType, json, cb.literal(key)))

    /** `jsonb_typeof(json)`: `object`, `array`, `string`, `number`, `boolean` or `null`. */
    @JvmStatic
    fun jsonbTypeof(
        cb: CriteriaBuilder,
        json: Expression<*>,
    ): Expression<String> = cb.function(JSONB_TYPEOF, String::class.java, json)

    /** `regexp_replace(text, pattern, replacement[, flags])`. */
    @JvmStatic
    @JvmOverloads
    fun regexpReplace(
        cb: CriteriaBuilder,
        text: Expression<String>,
        pattern: String,
        replacement: String,
        flags: String? = null,
    ): Expression<String> {
        val arguments = listOfNotNull(text, cb.literal(pattern), cb.literal(replacement), flags?.let(cb::literal))
        return cb.function(REGEXP_REPLACE, String::class.java, *arguments.toTypedArray())
    }
}
