package com.portfolio.service.impl;

import com.portfolio.dto.category.CategoryRequestDto;
import com.portfolio.entity.Category;
import com.portfolio.entity.User;
import com.portfolio.entity.enums.CategoryType;
import com.portfolio.entity.enums.StandardCategory;
import com.portfolio.exception.ConflictException;
import com.portfolio.mapper.CategoryMapper;
import com.portfolio.repository.BankTransactionRepository;
import com.portfolio.repository.CategoryRepository;
import com.portfolio.repository.CategoryRuleRepository;
import com.portfolio.repository.UserRepository;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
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

    @Test
    void testKeepsItsOwnNameWhenTheRestChanges() {
        when(categories.findAvailable(5L, user)).thenReturn(Optional.of(pets));
        when(categories.findAvailable(user)).thenReturn(List.of(groceries, pets));

        service.update(user, 5, new CategoryRequestDto("PETS", CategoryType.INCOME, true));

        assertEquals("PETS", pets.getName());
        assertEquals(CategoryType.INCOME, pets.getType());
        assertFalse(pets.isFixed());
        verify(users).lock(1L);
    }

    @Test
    void testDeletingMovesTransactionsAndRules() {
        when(categories.findAvailable(5L, user)).thenReturn(Optional.of(pets));
        when(categories.findAvailable(6L, user)).thenReturn(Optional.of(groceries));

        service.delete(user, 5, 6L);

        verify(transactions).moveCategory(pets, groceries);
        verify(rules).move(pets, groceries);
        verify(categories).delete(pets);
    }

    @Test
    void testDoesNotDeleteACategoryInUseOrADefaultOne() {
        when(categories.findAvailable(5L, user)).thenReturn(Optional.of(pets));
        when(categories.findAvailable(6L, user)).thenReturn(Optional.of(groceries));
        when(transactions.existsByCategory(pets)).thenReturn(true);

        assertThrows(ConflictException.class, () -> service.delete(user, 5, null));
        assertThrows(ConflictException.class, () -> service.delete(user, 6, null));

        verify(categories, never()).delete(any());
        assertTrue(pets.isFixed());
    }
}
