package io.github.robertomike.hefesto.postgres

import io.github.robertomike.hefesto.actions.wheres.WhereCustom
import io.github.robertomike.hefesto.builders.BaseBuilder
import io.github.robertomike.hefesto.builders.Hefesto
import io.github.robertomike.hefesto.models.HibernateModel
import jakarta.persistence.Column
import jakarta.persistence.Entity
import jakarta.persistence.Id
import jakarta.persistence.Table
import jakarta.persistence.criteria.CriteriaBuilder
import jakarta.persistence.criteria.CriteriaQuery
import jakarta.persistence.criteria.Join
import jakarta.persistence.criteria.Predicate
import jakarta.persistence.criteria.Root
import org.hibernate.SessionFactory
import org.hibernate.annotations.ColumnTransformer
import org.hibernate.cfg.Configuration
import org.junit.jupiter.api.AfterAll
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.BeforeAll
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.TestInstance
import org.testcontainers.containers.PostgreSQLContainer
import java.util.concurrent.CompletableFuture
import java.util.concurrent.TimeUnit

@Entity
@Table(name = "pg_notes")
class PgNote(
    @Id
    var id: Long = 0,
    var phone: String? = null,
    // Plain text in and out, cast to jsonb on write: the tests need no JSON library.
    @Column(columnDefinition = "jsonb")
    @ColumnTransformer(write = "?::jsonb")
    var payload: String? = null,
) : HibernateModel

/** The PostgreSQL functions of [PostgresFunctionContributor], [PostgresCriteria] and [PostgresLocks] on a real PostgreSQL. */
@TestInstance(TestInstance.Lifecycle.PER_CLASS)
class PostgresFunctionsTest {
    private val postgres = PostgreSQLContainer("postgres:16-alpine")
    private lateinit var sessions: SessionFactory

    @BeforeAll
    fun start() {
        postgres.start()
        sessions =
            Configuration()
                .addAnnotatedClass(PgNote::class.java)
                .setProperty("hibernate.connection.url", postgres.jdbcUrl)
                .setProperty("hibernate.connection.username", postgres.username)
                .setProperty("hibernate.connection.password", postgres.password)
                .setProperty("hibernate.hbm2ddl.auto", "create")
                .buildSessionFactory()
        sessions.inTransaction { s ->
            s.persist(PgNote(1, "+39 (02) 123-45", """{"notes":"window seat","name":"Ada"}"""))
            s.persist(PgNote(2, "0039 02 999", """{"name":"Bo"}"""))
            s.persist(PgNote(3, null, """["not","an","object"]"""))
            // Only the bulk-update test changes this row, so the other tests do not depend on the run order.
            s.persist(PgNote(4, null, """{"notes":"to drop","name":"Cy"}"""))
        }
    }

    @AfterAll
    fun stop() {
        sessions.close()
        postgres.stop()
    }

    @Test
    fun `jsonb_text reads a key, in HQL and through the Criteria API`() {
        sessions.inSession { s ->
            val hql =
                s
                    .createSelectionQuery("select jsonb_text(n.payload, :key) from PgNote n where n.id = 1", String::class.java)
                    .setParameter("key", "notes")
                    .singleResult
            assertEquals("window seat", hql)

            val cb = s.criteriaBuilder
            val query = cb.createQuery(String::class.java)
            val note = query.from(PgNote::class.java)
            query.select(PostgresCriteria.jsonbText(cb, note.get<String>("payload"), "name")).where(cb.equal(note.get<Long>("id"), 2L))
            assertEquals("Bo", s.createQuery(query).singleResult)
        }
    }

    @Test
    fun `jsonb_has_key and jsonb_typeof filter, also through hefesto whereCustom`() {
        sessions.inSession { s ->
            val withNotes =
                s.createSelectionQuery("select n.id from PgNote n where n.id < 4 and jsonb_has_key(n.payload, 'notes')", Long::class.javaObjectType).resultList
            assertEquals(listOf(1L), withNotes)
            val notObjects =
                s
                    .createSelectionQuery("select n.id from PgNote n where jsonb_typeof(n.payload) <> 'object'", Long::class.javaObjectType)
                    .resultList
            assertEquals(listOf(3L), notObjects)

            BaseBuilder.setSession(s)
            val named =
                Hefesto
                    .make(PgNote::class.java)
                    .whereCustom(
                        object : WhereCustom.Custom {
                            override fun call(
                                cb: CriteriaBuilder,
                                query: CriteriaQuery<*>?,
                                root: Root<*>,
                                joins: Map<String, Join<*, *>>,
                                parent: Root<*>?,
                            ): Predicate = PostgresCriteria.jsonbHasKey(cb, root.get<String>("payload"), "name")
                        },
                    ).get()
                    .map { it.id }
                    .filter { it < 4 }
                    .sorted()
            assertEquals(listOf(1L, 2L), named)
        }
    }

    @Test
    fun `jsonb_without drops a key in a bulk update`() {
        sessions.inTransaction { s ->
            val changed =
                s
                    .createMutationQuery(
                        "update PgNote n set n.payload = jsonb_without(n.payload, :key) where n.id = 4 and jsonb_typeof(n.payload) = 'object'",
                    ).setParameter("key", "notes")
                    .executeUpdate()
            assertEquals(1, changed)
        }
        sessions.inSession { s ->
            assertNull(s.createSelectionQuery("select jsonb_text(n.payload, 'notes') from PgNote n where n.id = 4", String::class.java).singleResult)
            assertEquals("Cy", s.createSelectionQuery("select jsonb_text(n.payload, 'name') from PgNote n where n.id = 4", String::class.java).singleResult)
        }
    }

    @Test
    fun `regexp_replace keeps the digits of a phone`() {
        sessions.inSession { s ->
            val digits =
                s
                    .createSelectionQuery(
                        "select regexp_replace(n.phone, '[^0-9]', '', 'g') from PgNote n where n.phone is not null order by n.id",
                        String::class.java,
                    ).resultList
            assertEquals(listOf("390212345", "003902999"), digits)

            val cb = s.criteriaBuilder
            val query = cb.createQuery(Long::class.javaObjectType)
            val note = query.from(PgNote::class.java)
            query
                .select(note.get("id"))
                .where(cb.equal(PostgresCriteria.regexpReplace(cb, note.get("phone"), "[^0-9]", "", "g"), "003902999"))
            assertEquals(listOf(2L), s.createQuery(query).resultList)
        }
    }

    @Test
    fun `an advisory lock is held until the transaction ends and makes another transaction wait`() {
        sessions.inTransaction { holder ->
            PostgresLocks.xactLock(holder, "hefesto-lock")
            assertTrue(PostgresLocks.tryXactLock(holder, "hefesto-lock"), "the holder takes it again")

            val elsewhere = CompletableFuture.supplyAsync { sessions.fromTransaction { PostgresLocks.tryXactLock(it, "hefesto-lock") } }
            assertFalse(elsewhere.get(30, TimeUnit.SECONDS), "another transaction cannot take it")
            val other = CompletableFuture.supplyAsync { sessions.fromTransaction { PostgresLocks.tryXactLock(it, "another-key") } }
            assertTrue(other.get(30, TimeUnit.SECONDS), "another key is free")

            val hql =
                CompletableFuture.supplyAsync {
                    sessions.fromTransaction {
                        it.createSelectionQuery("select try_advisory_xact_lock(:key)", Boolean::class.javaObjectType).setParameter("key", "hefesto-lock").singleResult
                    }
                }
            assertFalse(hql.get(30, TimeUnit.SECONDS), "the HQL form sees the same lock")
        }
        val after = sessions.fromTransaction { PostgresLocks.tryXactLock(it, "hefesto-lock") }
        assertTrue(after, "released at commit")
    }
}
