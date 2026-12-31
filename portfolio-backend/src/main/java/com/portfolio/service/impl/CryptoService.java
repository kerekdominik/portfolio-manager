package com.portfolio.service.impl;

import com.portfolio.dto.CryptoListItemResponseDto;
import com.portfolio.dto.CryptoRequestDto;
import com.portfolio.dto.CryptoResponseDto;
import com.portfolio.entity.Portfolio;
import com.portfolio.entity.PortfolioAsset;
import com.portfolio.entity.User;
import com.portfolio.entity.asset.Crypto;
import com.portfolio.entity.asset.external.CryptoListItem;
import com.portfolio.exception.ExternalApiException;
import com.portfolio.exception.UnknownAssetException;
import com.portfolio.mapper.CryptoMapper;
import com.portfolio.repository.CryptoListRepository;
import com.portfolio.repository.CryptoRepository;
import com.portfolio.service.ExternalCryptoService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

import java.io.IOException;
import java.util.List;
import java.util.Optional;

@Slf4j
@Service
@RequiredArgsConstructor
public class CryptoService {

    private final CryptoRepository cryptoRepository;
    private final CryptoListRepository cryptoList;
    private final PortfolioService portfolios;
    private final HoldingService holdings;
    private final ExternalCryptoService externalCryptos;
    private final PortfolioPriceService portfolioPrices;
    private final CryptoMapper mapper;

    /** What can be added to a portfolio. */
    public List<CryptoListItemResponseDto> knownCryptos() {
        return cryptoList.findAll().stream().map(mapper::toDto).toList();
    }

    public void add(User user, CryptoRequestDto request) {
        Portfolio portfolio = portfolios.portfolioOf(user);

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

        PortfolioAsset holding = mapper.toHolding(request, portfolio, crypto, fetchCurrentPrice(request.getId()));
        holdings.add(user, holding, request.getGroupId());
    }

    /** The coins of the user with the newest known externalCryptos. */
    public List<CryptoResponseDto> holdings(User user) {
        return portfolioPrices.refreshPrices(portfolios.portfolioOf(user)).stream()
                .filter(holding -> holding.getAsset() instanceof Crypto)
                .map(holding -> mapper.toDto(holding, (Crypto) holding.getAsset()))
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
}
