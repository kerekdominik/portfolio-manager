package com.portfolio.service.impl;

import com.portfolio.dto.HoldingUpdateDto;
import com.portfolio.dto.QuantityChangeDto;
import com.portfolio.entity.HoldingSnapshot;
import com.portfolio.entity.ManualSale;
import com.portfolio.entity.PortfolioAsset;
import com.portfolio.entity.User;
import com.portfolio.entity.enums.QuantityChangeReason;
import com.portfolio.exception.ConflictException;
import com.portfolio.exception.NotFoundException;
import com.portfolio.repository.GroupRepository;
import com.portfolio.repository.HoldingSnapshotRepository;
import com.portfolio.repository.ManualSaleRepository;
import com.portfolio.repository.PortfolioAssetRepository;
import com.portfolio.repository.UserRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.LocalDate;
import java.util.List;

/**
 * Adds, changes and removes holdings entered by hand. A holding has what is left of it: what was held on an earlier day is
 * that plus what was sold later. So a corrected quantity never contradicts the sales recorded before.
 */
@Service
@RequiredArgsConstructor
public class HoldingService {

    private final UserRepository users;
    private final PortfolioAssetRepository holdings;
    private final GroupRepository groups;
    private final ManualSaleRepository sales;
    private final HoldingSnapshotRepository savedDays;
    private final Clock clock;

    /** Without a purchase date it was bought today. A group the user does not have is left out. */
    public void add(User user, PortfolioAsset holding, Long groupId) {
        if (holding.getPurchaseDate() == null) {
            holding.setPurchaseDate(LocalDate.now(clock));
        }
        setGroup(holding, groupId, user);
        holdings.save(holding);
    }

    @Transactional
    public void update(User user, long id, HoldingUpdateDto update) {
        PortfolioAsset holding = lock(user, id);
        LocalDate purchaseDate = update.purchaseDate() != null ? update.purchaseDate() : LocalDate.now(clock);
        if (sales.findByHoldingId(id).stream().anyMatch(sale -> sale.getDay().isBefore(purchaseDate))) {
            throw new ConflictException("The purchase cannot be after a sale of the holding");
        }
        holding.setPriceWhenBought(update.price());
        holding.setPurchaseDate(purchaseDate);
        if (update.paidFromOutside() != null) {
            holding.setPaidFromOutside(update.paidFromOutside());
        }
        setGroup(holding, update.groupId(), user);
        if (update.change() != null) {
            changeQuantity(holding, update.quantity(), update.change());
        } else if (exact(update.quantity()).compareTo(exact(holding.getQuantity())) != 0) {
            throw new ConflictException("The saved quantity is another one. "
                    + "Reload the page, or say whether the difference was sold or entered by mistake");
        }
        holdings.save(holding);
    }

    /** The sales and the saved days stay, see ADR 0001. */
    @Transactional
    public void remove(User user, long id, QuantityChangeDto change) {
        if (change == null) {
            throw new ConflictException("Say whether the holding was sold or entered by mistake");
        }
        PortfolioAsset holding = lock(user, id);
        changeQuantity(holding, 0, change);
        holdings.delete(holding);
    }

    /** Read only after the lock, so that two sales at once cannot both start from the same quantity. */
    private PortfolioAsset lock(User user, long id) {
        users.lock(user.getId());
        return holdings.findByIdAndPortfolioUser(id, user).orElseThrow(() -> new NotFoundException("Holding not found"));
    }

    private void setGroup(PortfolioAsset holding, Long groupId, User user) {
        if (groupId == null) {
            holding.setGroup(null);
        } else {
            groups.findByIdAndUser(groupId, user).ifPresent(holding::setGroup);
        }
    }

    private void changeQuantity(PortfolioAsset holding, double quantity, QuantityChangeDto change) {
        BigDecimal before = exact(holding.getQuantity());
        if (exact(change.previousQuantity()).compareTo(before) != 0) {
            throw new ConflictException("The quantity has changed in the meantime. Reload the page and try again");
        }
        holding.setQuantity(quantity);
        List<HoldingSnapshot> days = savedDays.findByHoldingId(holding.getId());
        if (change.reason() == QuantityChangeReason.SOLD) {
            saveSale(holding, before.subtract(exact(quantity)), change);
            correctSavedDays(holding, days.stream().filter(saved -> !saved.getDay().isBefore(change.date())).toList());
        } else {
            // every one: days before the purchase are saved only if its date was edited, so they are just as wrong
            correctSavedDays(holding, days);
        }
    }

    /** What is sold is never more than was held that day less what was sold later, because that is what is left now. */
    private void saveSale(PortfolioAsset holding, BigDecimal sold, QuantityChangeDto change) {
        if (sold.signum() <= 0) {
            throw new ConflictException("A sale has to lower the quantity");
        }
        LocalDate purchaseDate = holding.getPurchaseDate();
        if (purchaseDate != null && change.date().isBefore(purchaseDate)) {
            throw new ConflictException("The sale cannot be before the purchase");
        }
        sales.save(new ManualSale(holding, change.date(), sold, exact(change.price()), HoldingSnapshotJob.PRICE_CURRENCY));
    }

    private void correctSavedDays(PortfolioAsset holding, List<HoldingSnapshot> days) {
        List<ManualSale> all = sales.findByHoldingId(holding.getId());
        for (HoldingSnapshot saved : days) {
            BigDecimal soldLater = all.stream().filter(sale -> sale.getDay().isAfter(saved.getDay()))
                    .map(ManualSale::getQuantity).reduce(BigDecimal.ZERO, BigDecimal::add);
            saved.setQuantity(exact(holding.getQuantity()).add(soldLater));
        }
    }

    /** 0.3 less 0.1 is 0.2 only when it is not calculated in double. */
    private static BigDecimal exact(double quantity) {
        return BigDecimal.valueOf(quantity);
    }
}
