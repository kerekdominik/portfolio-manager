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
import java.util.Optional;
import java.util.stream.Collectors;

/** The default categories, which nobody can change, and those a user adds. */
@Service
@RequiredArgsConstructor
public class CategoryService {

    /** The default ones in their own order, then the user's by name. */
    private static final Comparator<Category> ORDER =
            Comparator.comparing(Category::getStandard, Comparator.nullsLast(Comparator.naturalOrder()))
                    .thenComparing(Category::getName, Comparator.nullsFirst(String.CASE_INSENSITIVE_ORDER));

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
        return mapper.toDto(categories.save(new Category(user, freeName(user, request.name(), null), request.type(), fixed(request))), 0);
    }

    @Transactional
    public void update(User user, long id, CategoryRequestDto request) {
        users.lock(user.getId());
        Category category = own(user, id);
        category.setName(freeName(user, request.name(), category));
        category.setType(request.type());
        category.setFixed(fixed(request));
    }

    /** @param moveTo the category its transactions get, needed only if it has any */
    @Transactional
    public void delete(User user, long id, Long moveTo) {
        users.lock(user.getId());
        Category category = own(user, id);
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
        return find(user, id).orElseThrow(() -> new NotFoundException("Category not found"));
    }

    private Category own(User user, long id) {
        Category category = available(user, id);
        if (category.getStandard() != null) {
            throw new ConflictException("A default category cannot be changed");
        }
        return category;
    }

    private String freeName(User user, String wanted, Category itself) {
        String name = PocketService.clean(wanted);
        if (categories.findAvailable(user).stream().anyMatch(other -> other != itself && name.equalsIgnoreCase(other.getName()))) {
            throw new ConflictException("You already have a category with this name");
        }
        return name;
    }

    private static boolean fixed(CategoryRequestDto request) {
        return request.type() == CategoryType.SPENDING && Boolean.TRUE.equals(request.fixed());
    }
}
