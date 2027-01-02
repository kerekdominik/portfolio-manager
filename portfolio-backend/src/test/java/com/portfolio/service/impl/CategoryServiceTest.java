package com.portfolio.service.impl;

import com.portfolio.dto.category.CategoryRequestDto;
import com.portfolio.entity.Category;
import com.portfolio.entity.User;
import com.portfolio.entity.enums.CategoryType;
import com.portfolio.entity.enums.StandardCategory;
import com.portfolio.exception.ConflictException;
import com.portfolio.exception.NotFoundException;
import com.portfolio.mapper.CategoryMapper;
import com.portfolio.repository.BankTransactionRepository;
import com.portfolio.repository.CategoryRepository;
import com.portfolio.repository.CategoryRuleRepository;
import com.portfolio.repository.UserRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class CategoryServiceTest {

    @Mock
    private UserRepository users;
    @Mock
    private CategoryRepository categories;
    @Mock
    private CategoryRuleRepository rules;
    @Mock
    private BankTransactionRepository transactions;
    @Mock
    private CategoryMapper mapper;
    @InjectMocks
    private CategoryService service;

    private final User user = User.builder().id(1).build();
    private final Category pets = new Category(user, "Pets", CategoryType.SPENDING, true);
    private final Category groceries = new Category(StandardCategory.GROCERIES);
    private final Category food = new Category(user, "Food", CategoryType.SPENDING, true);

    @BeforeEach
    void setUp() {
        pets.setId(5L);
        groceries.setId(6L);
        food.setId(7L);
        List<Category> all = List.of(groceries, pets, food);
        lenient().when(categories.findAvailable(user)).thenReturn(all);
        all.forEach(category -> lenient().when(categories.findAvailable(category.getId(), user)).thenReturn(Optional.of(category)));
    }

    private static CategoryRequestDto request(String name, CategoryType type, Long parentId) {
        return new CategoryRequestDto(name, type, false, parentId);
    }

    @Test
    void testKeepsItsOwnNameWhenTheRestChanges() {
        service.update(user, 5, new CategoryRequestDto("PETS", CategoryType.INCOME, true, null));

        assertEquals("PETS", pets.getName());
        assertEquals(CategoryType.INCOME, pets.getType());
        assertFalse(pets.isFixed());
        verify(users).lock(1L);
    }

    @Test
    void testDeletingMovesTransactionsAndRules() {
        service.delete(user, 5, 6L);

        verify(transactions).moveCategory(pets, groceries);
        verify(rules).move(pets, groceries);
        verify(categories).delete(pets);
    }

    @Test
    void testDoesNotDeleteACategoryInUseOrADefaultOne() {
        when(transactions.existsByCategory(pets)).thenReturn(true);

        assertThrows(ConflictException.class, () -> service.delete(user, 5, null));
        assertThrows(ConflictException.class, () -> service.delete(user, 6, null));

        verify(categories, never()).delete(any());
        assertTrue(pets.isFixed());
    }

    @Test
    void testASubcategoryKeepsWhetherItIsFixedUnlessItIsNoSpendingAnyMore() {
        food.setParent(pets);

        service.update(user, 5, request("Pets", CategoryType.SPENDING, null));
        assertFalse(pets.isFixed());
        assertTrue(food.isFixed());

        service.update(user, 5, request("Pets", CategoryType.TRANSFER, null));
        assertEquals(CategoryType.TRANSFER, food.getType());
        assertFalse(food.isFixed());
    }

    @Test
    void testACategoryMovesIntoAnotherOneAndBackOut() {
        service.update(user, 7, request("Food", CategoryType.SPENDING, 6L));
        assertSame(groceries, food.getParent());

        service.update(user, 7, request("Food", CategoryType.INCOME, null));
        assertNull(food.getParent());
        assertEquals(CategoryType.INCOME, food.getType());
    }

    @Test
    void testARefusedMoveChangesNothing() {
        food.setParent(pets);
        CategoryRequestDto intoGroceries = request("New name", CategoryType.SPENDING, 6L);
        CategoryRequestDto intoFood = request("New name", CategoryType.SPENDING, 7L);
        CategoryRequestDto intoNone = request("New name", CategoryType.SPENDING, 8L);

        assertThrows(ConflictException.class, () -> service.update(user, 5, intoGroceries));
        assertThrows(ConflictException.class, () -> service.update(user, 5, intoFood));
        assertThrows(NotFoundException.class, () -> service.update(user, 7, intoNone));

        assertEquals("Pets", pets.getName());
        assertNull(pets.getParent());
        assertSame(pets, food.getParent());
    }

    @Test
    void testACategoryWithSubcategoriesIsNotDeletedWhateverItsTransactionsGet() {
        food.setParent(pets);

        assertThrows(ConflictException.class, () -> service.delete(user, 5, null));
        assertThrows(ConflictException.class, () -> service.delete(user, 5, 6L));
        verify(categories, never()).delete(any());
        verify(transactions, never()).moveCategory(any(), any());

        service.delete(user, 7, 5L);
        verify(transactions).moveCategory(food, pets);
        verify(categories).delete(food);
    }
}
