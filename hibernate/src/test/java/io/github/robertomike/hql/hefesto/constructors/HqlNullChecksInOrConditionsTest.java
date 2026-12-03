package io.github.robertomike.hql.hefesto.constructors;

import io.github.robertomike.hefesto.hql.builders.Hefesto;
import io.github.robertomike.hql.BaseTest;
import io.github.robertomike.hql.hefesto.models.User;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;

/**
 * IS NULL / IS NOT NULL joined with OR, inside a whereAny group and at the top level (orWhereIsNull). The seed has no
 * photo for users 1, 2, 5 and 7; before the fix these conditions were joined with AND and matched nothing.
 */
@ExtendWith(BaseTest.class)
public class HqlNullChecksInOrConditionsTest {

    /** The seeded users (1-8) among [users]: other tests may add rows to the same table. */
    private static List<Long> ids(List<User> users) {
        return users.stream().map(u -> u.id).filter(id -> id <= 8).sorted().toList();
    }

    @Test
    public void whereAnyWithWhereIsNull() {
        var users = Hefesto.make(User.class)
                .whereAny(group -> {
                    group.where("name", "mary");
                    group.whereIsNull("photo");
                })
                .get();

        assertEquals(List.of(1L, 2L, 4L, 5L, 7L), ids(users));
    }

    @Test
    public void whereAnyWithWhereIsNotNull() {
        var users = Hefesto.make(User.class)
                .whereAny(group -> {
                    group.where("name", "test");
                    group.whereIsNotNull("photo");
                })
                .get();

        assertEquals(List.of(1L, 3L, 4L, 6L, 8L), ids(users));
    }

    @Test
    public void orWhereIsNull() {
        var users = Hefesto.make(User.class)
                .where("name", "mary")
                .orWhereIsNull("photo")
                .get();

        assertEquals(List.of(1L, 2L, 4L, 5L, 7L), ids(users));
    }

    @Test
    public void orWhereIsNotNull() {
        var users = Hefesto.make(User.class)
                .where("name", "test")
                .orWhereIsNotNull("photo")
                .get();

        assertEquals(List.of(1L, 3L, 4L, 6L, 8L), ids(users));
    }
}
