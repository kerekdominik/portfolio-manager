package com.portfolio.service.impl;

import com.portfolio.dto.category.CategoryDto;
import com.portfolio.dto.category.CategoryRequestDto;
import com.portfolio.entity.Category;
import com.portfolio.entity.User;
import com.portfolio.entity.enums.CategoryType;
import com.portfolio.entity.enums.InvestmentAccount;
import com.portfolio.exception.ConflictException;
import com.portfolio.exception.InvalidStatementException;
import com.portfolio.exception.NotFoundException;
import com.portfolio.mapper.CategoryMapper;
import com.portfolio.repository.BankTransactionRepository;
import com.portfolio.repository.BankTransactionRepository.CategoryCount;
import com.portfolio.repository.CategoryRepository;
import com.portfolio.repository.CategoryRuleRepository;
import com.portfolio.repository.UserRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.stream.Collectors;

/** The default categories, which nobody can change, and those a user adds. */
@Service
@RequiredArgsConstructor
public class CategoryService {

    private static final Comparator<Category> BY_NAME =
            Comparator.comparing(Category::getName, Comparator.nullsFirst(String.CASE_INSENSITIVE_ORDER));
    /** The default ones in their own order, then the user's by name. Each is followed by its subcategories by name. */
    private static final Comparator<Category> ORDER = Comparator.comparing(Category::whole,
                    Comparator.comparing(Category::getStandard, Comparator.nullsLast(Comparator.naturalOrder())).thenComparing(BY_NAME))
            .thenComparing(Category::isSubcategory).thenComparing(BY_NAME);

    private final UserRepository users;
    private final CategoryRepository categories;
    private final CategoryRuleRepository rules;
    private final BankTransactionRepository transactions;
    private final CategoryMapper mapper;

    public List<CategoryDto> list(User user) {
        Map<Long, Long> counts = transactions.countByCategory(user).stream()
                .collect(Collectors.toMap(CategoryCount::getCategoryId, CategoryCount::getTransactions));
        return categories.findAvailable(user).stream().sorted(ORDER)
                .map(category -> mapper.toDto(category, counts.getOrDefault(category.getId(), 0L))).toList();
    }

    @Transactional
    public CategoryDto create(User user, CategoryRequestDto request) {
        users.lock(user.getId());
        Category category = new Category();
        category.setUser(user);
        change(category, request, categories.findAvailable(user));
        return mapper.toDto(categories.save(category), 0);
    }

    @Transactional
    public void update(User user, long id, CategoryRequestDto request) {
        users.lock(user.getId());
        change(own(user, id), request, categories.findAvailable(user));
    }

    /** @param available all that the user can choose from */
    private static void change(Category category, CategoryRequestDto request, List<Category> available) {
        List<Category> subcategories = subcategories(category, available);
        Category parent = request.parentId() == null ? null : parent(category, request, available);
        if (parent != null && !subcategories.isEmpty()) {
            throw new ConflictException("A category with subcategories cannot be in another one");
        }
        category.setName(freeName(category, request.name(), parent, available));
        category.setParent(parent);
        giveType(category, request.type(), Boolean.TRUE.equals(request.fixed()));
        subcategories.forEach(subcategory -> giveType(subcategory, request.type(), subcategory.isFixed()));
    }

    private static List<Category> subcategories(Category category, List<Category> available) {
        return available.stream().filter(other -> other.isSubcategory() && other.getParent().getId().equals(category.getId())).toList();
    }

    private static Category parent(Category category, CategoryRequestDto request, List<Category> available) {
        if (request.parentId().equals(category.getId())) {
            throw new ConflictException("A category cannot be in itself");
        }
        Category parent = available.stream().filter(other -> other.getId().equals(request.parentId())).findFirst()
                .orElseThrow(CategoryService::notFound);
        if (parent.isSubcategory()) {
            throw new ConflictException("A subcategory cannot have subcategories");
        }
        if (parent.getType() != request.type()) {
            throw new ConflictException("A subcategory has the type of its category");
        }
        return parent;
    }

    /** Only spending is fixed or flexible. */
    private static void giveType(Category category, CategoryType type, boolean fixed) {
        category.setType(type);
        category.setFixed(type == CategoryType.SPENDING && fixed);
    }

    /** @param moveTo the category its transactions get, needed only if it has any */
    @Transactional
    public void delete(User user, long id, Long moveTo) {
        users.lock(user.getId());
        Category category = own(user, id);
        if (!subcategories(category, categories.findAvailable(user)).isEmpty()) {
            throw new ConflictException("This category has subcategories. Move or delete them first");
        }
        if (moveTo != null && moveTo != id) {
            Category target = available(user, moveTo);
            transactions.moveCategory(category, target);
            rules.move(category, target);
        } else if (transactions.existsByCategory(category)) {
            throw new ConflictException("This category is in use. Choose another one for its transactions");
        } else {
            rules.deleteByCategory(category);
        }
        categories.delete(category);
    }

    /** @param id null if the user chose none, which is refused */
    CategoryChoice choice(User user, Long id, InvestmentAccount investedIn) {
        if (id == null) {
            throw new InvalidStatementException("Category is required");
        }
        return CategoryChoice.of(available(user, id), investedIn);
    }

    Optional<Category> find(User user, long id) {
        return categories.findAvailable(id, user);
    }

    Category available(User user, long id) {
        return find(user, id).orElseThrow(CategoryService::notFound);
    }

    private static NotFoundException notFound() {
        return new NotFoundException("Category not found");
    }

    private Category own(User user, long id) {
        Category category = available(user, id);
        if (category.getStandard() != null) {
            throw new ConflictException("A default category cannot be changed");
        }
        return category;
    }

    /** Only those next to it need another name, whether they are in the same category or in none. */
    private static String freeName(Category category, String wanted, Category parent, List<Category> available) {
        String name = PocketService.clean(wanted);
        Long parentId = idOf(parent);
        if (available.stream().anyMatch(other -> !other.getId().equals(category.getId()) && name.equalsIgnoreCase(other.getName())
                && Objects.equals(parentId, idOf(other.getParent())))) {
            throw new ConflictException(parent == null ? "You already have a category with this name"
                    : "The category already has a subcategory with this name");
        }
        return name;
    }

    private static Long idOf(Category category) {
        return category == null ? null : category.getId();
    }
}
