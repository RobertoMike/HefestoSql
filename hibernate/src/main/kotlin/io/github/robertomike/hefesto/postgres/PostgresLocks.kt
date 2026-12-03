package io.github.robertomike.hefesto.postgres

import jakarta.persistence.EntityManager

/**
 * PostgreSQL transaction-level advisory locks keyed by a string (`hashtext(key)`), released when the transaction ends.
 * Built with the Criteria API: the key is a bound parameter.
 *
 * Call them inside a transaction: outside one, the lock is released as soon as the statement's implicit transaction ends.
 */
object PostgresLocks {
    /** Waits for the lock on [key] (`pg_advisory_xact_lock(hashtext(key))`). */
    @JvmStatic
    fun xactLock(
        entityManager: EntityManager,
        key: String,
    ) {
        val cb = entityManager.criteriaBuilder
        val query = cb.createQuery(Any::class.java)
        val parameter = cb.parameter(String::class.java, KEY)
        query.select(cb.function("pg_advisory_xact_lock", Any::class.java, cb.function("hashtext", Int::class.javaObjectType, parameter)))
        entityManager.createQuery(query).setParameter(KEY, key).resultList
    }

    /** Takes the lock on [key] if it is free (`pg_try_advisory_xact_lock(hashtext(key))`), without waiting. */
    @JvmStatic
    fun tryXactLock(
        entityManager: EntityManager,
        key: String,
    ): Boolean {
        val cb = entityManager.criteriaBuilder
        val query = cb.createQuery(Boolean::class.javaObjectType)
        val parameter = cb.parameter(String::class.java, KEY)
        query.select(
            cb.function("pg_try_advisory_xact_lock", Boolean::class.javaObjectType, cb.function("hashtext", Int::class.javaObjectType, parameter)),
        )
        return entityManager.createQuery(query).setParameter(KEY, key).singleResult == true
    }

    private const val KEY = "hefestoAdvisoryLockKey"
}
