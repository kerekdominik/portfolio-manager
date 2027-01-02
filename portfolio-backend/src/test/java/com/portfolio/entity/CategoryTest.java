package com.portfolio.entity;

import com.portfolio.entity.enums.CategoryType;
import com.portfolio.entity.enums.RememberedBy;
import com.portfolio.entity.enums.StandardCategory;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

class CategoryTest {

    private final User user = new User();

    @Test
    void testDefaultCategoryBelongsToNobody() {
        Category housing = new Category(StandardCategory.HOUSING);

        assertNull(housing.getUser());
        assertNull(housing.getName());
        assertEquals(StandardCategory.HOUSING, housing.getStandard());
        assertEquals(CategoryType.SPENDING, housing.getType());
        assertTrue(housing.isFixed());
    }

    @Test
    void testOwnCategoryAndItsRule() {
        Category pets = new Category(user, "Pets", CategoryType.SPENDING, false);
        CategoryRule rule = new CategoryRule(user, RememberedBy.SHOP, "Pet Shop", pets);

        assertSame(user, pets.getUser());
        assertNull(pets.getStandard());
        assertSame(user, rule.getUser());
        assertEquals(RememberedBy.SHOP, rule.getRememberedBy());
        assertEquals("Pet Shop", rule.getRememberedValue());
        assertSame(pets, rule.getCategory());
    }

    @Test
    void testASubcategoryIsPartOfItsCategoryButNotTheOtherWayRound() {
        Category transport = new Category(StandardCategory.TRANSPORT);
        transport.setId(1L);
        Category fuel = new Category(user, "Fuel", CategoryType.SPENDING, false);
        fuel.setId(2L);
        fuel.setParent(transport);

        assertTrue(fuel.isSubcategory());
        assertFalse(transport.isSubcategory());
        assertSame(transport, fuel.whole());
        assertSame(transport, transport.whole());
        assertTrue(fuel.isPartOf(1));
        assertTrue(fuel.isPartOf(2));
        assertTrue(transport.isPartOf(1));
        assertFalse(transport.isPartOf(2));
    }
}
