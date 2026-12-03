package utils

import io.github.robertomike.hefesto.actions.wheres.BaseWhere
import io.github.robertomike.hefesto.actions.wheres.CollectionWhere
import io.github.robertomike.hefesto.actions.wheres.Where
import io.github.robertomike.hefesto.constructors.ConstructWhere
import io.github.robertomike.hefesto.enums.Operator
import io.github.robertomike.hefesto.enums.WhereOperator
import io.github.robertomike.hefesto.utils.ConditionalBuilder
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Test

/**
 * The conditions IS NULL / IS NOT NULL build, without a database: joined with OR inside whereAny and by
 * orWhereIsNull / orWhereIsNotNull, with no value. Before the 2.1.0 fix the OR became the value and the join stayed AND.
 */
class NullChecksOperatorTest {
    private class Builder : ConditionalBuilder<Builder> {
        override val wheres: ConstructWhere = object : ConstructWhere() {}
    }

    private class Person(val photo: String?)

    private fun assertCondition(where: BaseWhere, operator: Operator, join: WhereOperator) {
        where as Where
        assertEquals(operator, where.operator)
        assertNull(where.value, "a null check has no value")
        assertEquals(join, where.whereOperation)
    }

    @Test
    fun `whereAny joins every null check with OR, for names and property references`() {
        val builder =
            Builder().whereAny { group ->
                group.where("name", "mary")
                group.whereIsNull("photo")
                group.whereIsNotNull("photo")
                group.whereIsNull(Person::photo)
                group.whereIsNotNull(Person::photo)
            }
        val group = (builder.wheres.single() as CollectionWhere).wheres
        assertEquals(5, group.size)
        assertCondition(group[1], Operator.IS_NULL, WhereOperator.OR)
        assertCondition(group[2], Operator.IS_NOT_NULL, WhereOperator.OR)
        assertCondition(group[3], Operator.IS_NULL, WhereOperator.OR)
        assertCondition(group[4], Operator.IS_NOT_NULL, WhereOperator.OR)
    }

    @Test
    fun `whereAll keeps AND`() {
        val builder = Builder().whereAll { group -> group.whereIsNull("photo") }
        assertCondition((builder.wheres.single() as CollectionWhere).wheres.single(), Operator.IS_NULL, WhereOperator.AND)
    }

    @Test
    fun `orWhereIsNull and orWhereIsNotNull join with OR`() {
        val builder = Builder().where("name", "mary").orWhereIsNull("photo").orWhereIsNotNull("photo")
        assertCondition(builder.wheres[1], Operator.IS_NULL, WhereOperator.OR)
        assertCondition(builder.wheres[2], Operator.IS_NOT_NULL, WhereOperator.OR)
    }
}
