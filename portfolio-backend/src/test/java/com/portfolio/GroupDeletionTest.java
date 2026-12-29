package com.portfolio;

import com.portfolio.entity.Group;
import com.portfolio.entity.Portfolio;
import com.portfolio.entity.PortfolioAsset;
import com.portfolio.entity.User;
import com.portfolio.entity.asset.Stock;
import com.portfolio.repository.GroupRepository;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.data.jpa.test.autoconfigure.DataJpaTest;
import org.springframework.boot.jpa.test.autoconfigure.TestEntityManager;
import org.springframework.test.context.ActiveProfiles;

import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;

@DataJpaTest
@ActiveProfiles("test")
class GroupDeletionTest {

    @Autowired
    private TestEntityManager db;
    @Autowired
    private GroupRepository groups;

    @Test
    void deletingAGroupKeepsItsPurchases() {
        User user = db.persist(User.builder().email("group@example.com").build());
        Portfolio portfolio = new Portfolio();
        portfolio.setUser(user);
        db.persist(portfolio);
        Group group = db.persist(new Group("Tech", user));
        PortfolioAsset apple = new PortfolioAsset();
        apple.setPortfolio(portfolio);
        apple.setAsset(db.persist(new Stock("AAPL", "Apple", "NASDAQ")));
        apple.setGroup(group);
        Long appleId = db.persist(apple).getId();
        db.flush();
        db.clear();

        groups.delete(groups.findByIdAndUser(group.getId(), user).orElseThrow());
        db.flush();
        db.clear();

        assertNull(db.find(Group.class, group.getId()));
        PortfolioAsset kept = db.find(PortfolioAsset.class, appleId);
        assertNotNull(kept, "the purchase was deleted with its group");
        assertNull(kept.getGroup());
    }
}
