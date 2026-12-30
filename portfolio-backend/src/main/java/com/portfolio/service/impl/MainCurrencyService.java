package com.portfolio.service.impl;

import com.portfolio.dto.MainCurrencyResponseDto;
import com.portfolio.entity.User;
import com.portfolio.entity.enums.MainCurrency;
import com.portfolio.repository.PortfolioAssetRepository;
import com.portfolio.repository.UserRepository;
import com.portfolio.service.impl.ExchangeRateService.DayRate;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.LocalDate;
import java.util.Map;
import java.util.Optional;
import java.util.TreeMap;

/** The currency a user sees every amount in, with its rates from US dollars, in which prices are stored. */
@Service
@RequiredArgsConstructor
public class MainCurrencyService {

    private final UserRepository users;
    private final PortfolioAssetRepository holdings;
    private final ExchangeRateService rates;
    private final Clock clock;

    public MainCurrencyResponseDto get(User user) {
        MainCurrency currency = user.getMainCurrency();
        DayRate rate = usdRate(currency, LocalDate.now(clock)).orElse(null);
        Map<LocalDate, BigDecimal> purchaseRates = new TreeMap<>();
        for (LocalDate day : holdings.findPurchaseDates(user)) {
            purchaseRates.put(day, usdRate(currency, day).map(DayRate::rate).orElse(null));
        }
        return new MainCurrencyResponseDto(currency, rate == null ? null : rate.rate(), rate == null ? null : rate.day(),
                purchaseRates);
    }

    private Optional<DayRate> usdRate(MainCurrency currency, LocalDate day) {
        return rates.rate(MainCurrency.USD.name(), currency.name(), day);
    }

    public MainCurrencyResponseDto change(User user, MainCurrency currency) {
        user.setMainCurrency(currency);
        users.save(user);
        return get(user);
    }
}
