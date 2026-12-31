package com.portfolio.service.impl;

import com.portfolio.entity.Category;
import com.portfolio.entity.enums.RememberedBy;
import com.portfolio.entity.enums.StandardCategory;
import com.portfolio.repository.CategoryRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class CategorySuggestionServiceTest {

    private static final CategoryKey LIDL = new CategoryKey(RememberedBy.SHOP, "LIDL 0123");
    private static final CategoryKey ALDI = new CategoryKey(RememberedBy.SHOP, "Aldi");
    private static final CategoryKey CAFE = new CategoryKey(RememberedBy.SHOP, "Bean Cafe");

    @Mock
    private CategoryRepository categories;
    private CategorySuggestionService service;

    @BeforeEach
    void setUp() {
        service = new CategorySuggestionService(new OwnTransferService(null, null, null, categories, null));
    }

    @Test
    void testSuggestsTheDefaultCategoryOfEachKnownShop() {
        Category groceries = new Category(StandardCategory.GROCERIES);
        when(categories.findByStandard(StandardCategory.GROCERIES)).thenReturn(Optional.of(groceries));

        assertEquals(Map.of(LIDL, groceries, ALDI, groceries), service.suggest(List.of(LIDL, ALDI, CAFE), Set.of()));
    }

    @Test
    void testSuggestsNothingForWhatIsRememberedAPartnerAKindOrATopUp() {
        List<CategoryKey> keys = List.of(LIDL, new CategoryKey(RememberedBy.PARTNER_SENT, "Aldi"), new CategoryKey(RememberedBy.KIND, "Aldi"),
                new CategoryKey(RememberedBy.SHOP, "Revolut*Aldi"));

        assertEquals(Map.of(), service.suggest(keys, Set.of(LIDL)));
        verifyNoInteractions(categories);
    }

    @Test
    void testSaysWhichDefaultCategoryIsMissing() {
        when(categories.findByStandard(StandardCategory.GROCERIES)).thenReturn(Optional.empty());
        List<CategoryKey> keys = List.of(LIDL);
        Set<CategoryKey> remembered = Set.of();

        IllegalStateException missing = assertThrows(IllegalStateException.class, () -> service.suggest(keys, remembered));
        assertEquals("The default category is missing: GROCERIES", missing.getMessage());
    }
}
