package io.github.robertomike.hefesto;

import io.github.robertomike.hefesto.postgres.PostgresFunctionContributor;
import org.hibernate.engine.spi.SessionFactoryImplementor;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

/**
 * The PostgreSQL functions are registered only on the PostgreSQL dialect: on MySQL the contributor adds nothing, and a
 * MySQL function with the same name (REGEXP_REPLACE) still goes to the database as before.
 */
@ExtendWith(BaseTest.class)
public class PostgresFunctionsNotOnMySqlTest {

    @Test
    public void nothingIsRegisteredOnMySql() {
        var registry = BaseTest.sessionFactory.unwrap(SessionFactoryImplementor.class).getQueryEngine().getSqmFunctionRegistry();
        for (var name : List.of(
                PostgresFunctionContributor.JSONB_TEXT,
                PostgresFunctionContributor.JSONB_WITHOUT,
                PostgresFunctionContributor.JSONB_HAS_KEY,
                PostgresFunctionContributor.JSONB_TYPEOF,
                PostgresFunctionContributor.TRY_ADVISORY_XACT_LOCK)) {
            assertNull(registry.findFunctionDescriptor(name), name + " must not be registered on MySQL");
        }
    }

    @Test
    public void mysqlRegexpReplaceStillWorks() {
        var result = BaseTest.session
                .createSelectionQuery("select regexp_replace(u.email, '@.*', '') from User u where u.id = 3", String.class)
                .getSingleResult();
        assertEquals("javi", result);
    }
}
