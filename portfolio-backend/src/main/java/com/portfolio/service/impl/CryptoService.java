package com.portfolio.service.impl;

import com.portfolio.dto.CryptoRequestDto;
import com.portfolio.dto.CryptoResponseDto;
import com.portfolio.entity.Portfolio;
import com.portfolio.entity.PortfolioAsset;
import com.portfolio.entity.User;
import com.portfolio.entity.asset.Crypto;
import com.portfolio.entity.asset.external.CryptoListItem;
import com.portfolio.exception.ExternalApiException;
import com.portfolio.exception.NotFoundException;
import com.portfolio.exception.UnknownAssetException;
import com.portfolio.repository.CryptoListRepository;
import com.portfolio.repository.CryptoRepository;
import com.portfolio.repository.GroupRepository;
import com.portfolio.repository.PortfolioAssetRepository;
import com.portfolio.repository.PortfolioRepository;
import com.portfolio.service.ExternalCryptoService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

import java.io.IOException;
import java.time.Clock;
import java.time.LocalDate;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

@Slf4j
@Service
@RequiredArgsConstructor
public class CryptoService {

    private final CryptoRepository cryptoRepository;
    private final CryptoListRepository cryptoList;
    private final PortfolioRepository portfolios;
    private final PortfolioAssetRepository portfolioAssets;
    private final GroupRepository groups;
    private final ExternalCryptoService externalCryptos;
    private final PortfolioPriceService portfolioPrices;
    private final Clock clock;

    /** What can be added to a portfolio. */
    public List<Map<String, String>> knownCryptos() {
        return cryptoList.findAll()
                .stream()
                .map(crypto -> {
                    Map<String, String> details = new HashMap<>();
                    details.put("id", crypto.getId());
                    details.put("name", crypto.getName());
                    details.put("symbol", crypto.getSymbol());
                    return details;
                })
                .toList();
    }

    public void add(User user, CryptoRequestDto request) {
        Portfolio portfolio = portfolioOf(user);

        CryptoListItem listed = Optional.ofNullable(request.getId())
                .flatMap(cryptoList::findById)
                .orElseThrow(() -> new UnknownAssetException("Invalid asset ID"));

        Crypto crypto = new Crypto(
                listed.getId(), // CoinGecko ID
                listed.getName(),
                listed.getSymbol()
        );
        crypto.setExternalId(request.getId());
        saveCrypto(crypto);

        PortfolioAsset portfolioAsset = new PortfolioAsset();
        portfolioAsset.setPortfolio(portfolio);
        portfolioAsset.setAsset(crypto);
        portfolioAsset.setPriceWhenBought(request.getPrice());
        portfolioAsset.setQuantity(request.getQuantity());
        portfolioAsset.setPurchaseDate(
                request.getPurchaseDate() != null ? request.getPurchaseDate() : LocalDate.now(clock)
        );

        portfolioAsset.setCurrentPrice(fetchCurrentPrice(request.getId()));

        if (request.getGroupId() != null) {
            groups.findByIdAndUser(request.getGroupId(), user).ifPresent(portfolioAsset::setGroup);
        }

        portfolioAssets.save(portfolioAsset);
    }

    /** The coins of the user with the newest known externalCryptos. */
    public List<CryptoResponseDto> holdings(User user) {
        return portfolioPrices.refreshPrices(portfolioOf(user)).stream()
                .filter(asset -> asset.getAsset() instanceof Crypto)
                .map(CryptoService::toDto)
                .toList();
    }

    public void saveCrypto(Crypto crypto) {
        cryptoRepository.save(crypto);
    }

    public Optional<Crypto> getCryptoById(Long id) {
        return cryptoRepository.findById(id);
    }

    public Optional<Crypto> getCryptoByExternalId(String id) {
        return cryptoRepository.findByExternalId(id);
    }

    public List<Crypto> getCryptosByUserId(Long userId) {
        return cryptoRepository.findAllById(userId);
    }

    public void deleteCrypto(Long id) {
        cryptoRepository.deleteById(id);
    }

    private Portfolio portfolioOf(User user) {
        return portfolios.findByUser(user).orElseThrow(() -> new NotFoundException("Portfolio not found for user"));
    }

    private double fetchCurrentPrice(String externalId) {
        try {
            return externalCryptos.getCryptoPriceInUsd(externalId).getPriceInUSD(externalId);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new ExternalApiException("Interrupted while fetching current price for crypto " + externalId, e);
        } catch (IOException e) {
            log.error("Error fetching current price for crypto {}", externalId, e);
            throw new ExternalApiException("Error fetching current price for crypto " + externalId, e);
        }
    }

    private static CryptoResponseDto toDto(PortfolioAsset crypto) {
        CryptoResponseDto dto = new CryptoResponseDto();
        dto.setId(crypto.getId());
        dto.setCoinId(((Crypto) crypto.getAsset()).getExternalId());
        dto.setName(crypto.getAsset().getName());
        dto.setSymbol(crypto.getAsset().getSymbol());
        dto.setQuantity(crypto.getQuantity());
        dto.setPrice(crypto.getPriceWhenBought());
        dto.setOriginalValue(crypto.getPriceWhenBought() * crypto.getQuantity());
        dto.setCurrentPrice(crypto.getCurrentPrice());
        dto.setCurrentValue(crypto.getCurrentPrice() * crypto.getQuantity());
        dto.setPnl((crypto.getCurrentPrice() - crypto.getPriceWhenBought()) * crypto.getQuantity());
        dto.setPurchaseDate(crypto.getPurchaseDate());
        dto.setGroupName(crypto.getGroup() != null ? crypto.getGroup().getName() : null);
        return dto;
    }
}
