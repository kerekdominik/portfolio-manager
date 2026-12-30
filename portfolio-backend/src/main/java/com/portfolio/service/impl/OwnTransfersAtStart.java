package com.portfolio.service.impl;

import com.portfolio.entity.User;
import com.portfolio.repository.BankAccountRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;

/** Pairs the transactions that were saved by a version that did not recognise own transfers. */
@Slf4j
@Component
@Order(2)
@RequiredArgsConstructor
public class OwnTransfersAtStart implements ApplicationRunner {

    private final BankAccountRepository accounts;
    private final OwnTransferService ownTransfers;

    @Override
    public void run(ApplicationArguments args) {
        for (User user : accounts.findOwners()) {
            try {
                ownTransfers.recognise(user);
            } catch (RuntimeException e) {
                // the app is still usable, and the next upload tries again
                log.error("Failed to recognise the own transfers of user {}", user.getId(), e);
            }
        }
    }
}
