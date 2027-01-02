package com.portfolio.service.impl;

import com.portfolio.dto.admin.AdminUserDto;
import com.portfolio.dto.admin.NewPasswordDto;
import com.portfolio.dto.admin.SystemStatusDto;
import com.portfolio.entity.AssetPrice;
import com.portfolio.entity.User;
import com.portfolio.entity.enums.Role;
import com.portfolio.exception.ConflictException;
import com.portfolio.exception.NotFoundException;
import com.portfolio.mapper.AdminUserMapper;
import com.portfolio.repository.AssetPriceRepository;
import com.portfolio.repository.BankAccountRepository;
import com.portfolio.repository.BankTransactionRepository;
import com.portfolio.repository.CategoryRepository;
import com.portfolio.repository.CategoryRuleRepository;
import com.portfolio.repository.ConfirmedBalanceRepository;
import com.portfolio.repository.GroupRepository;
import com.portfolio.repository.HoldingSnapshotRepository;
import com.portfolio.repository.ManualSaleRepository;
import com.portfolio.repository.PocketRepository;
import com.portfolio.repository.PortfolioAssetRepository;
import com.portfolio.repository.PortfolioRepository;
import com.portfolio.repository.StatementImportRepository;
import com.portfolio.repository.UserRepository;
import com.portfolio.repository.WatchlistItemRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.domain.Sort;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.security.SecureRandom;
import java.util.Base64;
import java.util.List;

/** What an administrator can do with other people's accounts. Administrators themselves are out of reach. */
@Slf4j
@Service
@RequiredArgsConstructor
public class AdminService {
    private final SecureRandom random = new SecureRandom();

    private final UserRepository userRepository;
    private final PortfolioRepository portfolioRepository;
    private final PortfolioAssetRepository portfolioAssetRepository;
    private final GroupRepository groupRepository;
    private final WatchlistItemRepository watchlistItemRepository;
    private final AssetPriceRepository assetPriceRepository;
    private final HoldingSnapshotRepository holdingSnapshotRepository;
    private final ManualSaleRepository manualSaleRepository;
    private final BankAccountRepository bankAccountRepository;
    private final BankTransactionRepository bankTransactionRepository;
    private final PocketRepository pocketRepository;
    private final CategoryRepository categoryRepository;
    private final CategoryRuleRepository categoryRuleRepository;
    private final ConfirmedBalanceRepository confirmedBalanceRepository;
    private final StatementImportRepository statementImportRepository;
    private final PasswordEncoder passwordEncoder;
    private final AdminUserMapper mapper;

    public List<AdminUserDto> users() {
        return userRepository.findAll(Sort.by("id")).stream()
                .map(user -> mapper.toDto(user, portfolioAssetRepository.countByPortfolioUser(user)))
                .toList();
    }

    public SystemStatusDto status() {
        return new SystemStatusDto(
                userRepository.count(),
                userRepository.countByEnabled(false),
                portfolioAssetRepository.count(),
                watchlistItemRepository.count(),
                assetPriceRepository.findFirstByPriceDateNotNullOrderByPriceDateDesc()
                        .map(AssetPrice::getPriceDate)
                        .orElse(null));
    }

    public void setEnabled(long id, boolean enabled) {
        User user = changeable(id);
        user.setEnabled(enabled);
        userRepository.save(user);
        log.info("Account {} {}", id, enabled ? "enabled" : "disabled");
    }

    /** Only for password accounts: a password on a Google account would stop its Google sign-in. */
    public NewPasswordDto resetPassword(long id) {
        User user = changeable(id);
        if (user.getPassword() == null) {
            throw new ConflictException("This account signs in with Google and has no password");
        }
        byte[] bytes = new byte[12];
        random.nextBytes(bytes);
        String password = Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
        user.setPassword(passwordEncoder.encode(password));
        userRepository.save(user);
        log.info("New password set for account {}", id);
        return new NewPasswordDto(password);
    }

    @Transactional
    public void delete(long id) {
        User user = changeable(id);
        holdingSnapshotRepository.deleteByUser(user);
        manualSaleRepository.deleteByUser(user);
        bankTransactionRepository.deleteByUser(user);
        categoryRuleRepository.deleteByUser(user);
        categoryRepository.deleteSubcategoriesByUser(user);
        categoryRepository.deleteWholeByUser(user);
        pocketRepository.deleteByUser(user);
        confirmedBalanceRepository.deleteByUser(user);
        statementImportRepository.deleteByUser(user);
        bankAccountRepository.deleteByUser(user);
        portfolioRepository.findByUser(user).ifPresent(portfolio -> {
            portfolioAssetRepository.deleteAll(portfolioAssetRepository.findByPortfolio(portfolio));
            portfolioRepository.delete(portfolio);
        });
        groupRepository.deleteAll(groupRepository.findByUser(user));
        watchlistItemRepository.deleteAll(watchlistItemRepository.findByUserOrderById(user));
        userRepository.delete(user);
        log.info("Account {} deleted", id);
    }

    private User changeable(long id) {
        User user = userRepository.findById(id).orElseThrow(() -> new NotFoundException("User not found"));
        if (user.getRole() == Role.ADMIN) {
            throw new ConflictException("Administrator accounts cannot be changed here");
        }
        return user;
    }
}
