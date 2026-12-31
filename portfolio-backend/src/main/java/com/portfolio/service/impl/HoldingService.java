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
 * Changes and removes holdings entered by hand. A holding has what is left of it: what was held on an earlier day is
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

    @Transactional
    public void update(User user, long id, HoldingUpdateDto update) {
        PortfolioAsset holding = lock(user, id);
        LocalDate purchaseDate = update.purchaseDate() != null ? update.purchaseDate() : LocalDate.now(clock);
        if (sales.findByHoldingId(id).stream().anyMatch(sale -> sale.getDay().isBefore(purchaseDate))) {
            throw new ConflictException("The purchase cannot be after a sale of the holding");
        }
        holding.setPriceWhenBought(update.price());
        holding.setPurchaseDate(purchaseDate);
        setGroup(holding, update.groupId(), user);
        if (update.change() != null) {
            changeQuantity(holding, update.quantity(), update.change(), purchaseDate);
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
        // what was never owned is corrected on every saved day, also before a purchase date that was edited
        changeQuantity(holding, 0, change, LocalDate.MIN);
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

    /** @param wrongSince the first saved day to correct if it was a mistake */
    private void changeQuantity(PortfolioAsset holding, double quantity, QuantityChangeDto change, LocalDate wrongSince) {
        BigDecimal before = exact(holding.getQuantity());
        if (exact(change.previousQuantity()).compareTo(before) != 0) {
            throw new ConflictException("The quantity has changed in the meantime. Reload the page and try again");
        }
        holding.setQuantity(quantity);
        if (change.reason() == QuantityChangeReason.SOLD) {
            saveSale(holding, before.subtract(exact(quantity)), change);
            correctSavedDays(holding, change.date());
        } else {
            correctSavedDays(holding, wrongSince);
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

    private void correctSavedDays(PortfolioAsset holding, LocalDate from) {
        List<ManualSale> all = sales.findByHoldingId(holding.getId());
        for (HoldingSnapshot saved : savedDays.findByHoldingId(holding.getId())) {
            if (!saved.getDay().isBefore(from)) {
                BigDecimal soldLater = all.stream().filter(sale -> sale.getDay().isAfter(saved.getDay()))
                        .map(ManualSale::getQuantity).reduce(BigDecimal.ZERO, BigDecimal::add);
                saved.setQuantity(exact(holding.getQuantity()).add(soldLater));
            }
        }
    }

    /** 0.3 less 0.1 is 0.2 only when it is not calculated in double. */
    private static BigDecimal exact(double quantity) {
        return BigDecimal.valueOf(quantity);
    }
}
