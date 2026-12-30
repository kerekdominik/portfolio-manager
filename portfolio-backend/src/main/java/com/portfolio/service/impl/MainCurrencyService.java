package com.portfolio.service.impl;

import com.portfolio.dto.MainCurrencyResponseDto;
import com.portfolio.entity.User;
import com.portfolio.entity.enums.MainCurrency;
import com.portfolio.repository.UserRepository;
import com.portfolio.service.impl.ExchangeRateService.DayRate;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

import java.time.Clock;
import java.time.LocalDate;

/** The currency a user sees every amount in, with today's rate from US dollars, in which prices are stored. */
@Service
@RequiredArgsConstructor
public class MainCurrencyService {

    private final UserRepository users;
    private final ExchangeRateService rates;
    private final Clock clock;

    public MainCurrencyResponseDto get(User user) {
        MainCurrency currency = user.getMainCurrency();
        DayRate rate = rates.rate(MainCurrency.USD.name(), currency.name(), LocalDate.now(clock)).orElse(null);
        return new MainCurrencyResponseDto(currency, rate == null ? null : rate.rate(), rate == null ? null : rate.day());
    }

    public MainCurrencyResponseDto change(User user, MainCurrency currency) {
        user.setMainCurrency(currency);
        users.save(user);
        return get(user);
    }
}
