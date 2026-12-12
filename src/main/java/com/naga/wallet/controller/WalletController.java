package com.naga.wallet.controller;

import java.util.List;
import java.util.Map;

import com.naga.wallet.model.StatementEntry;
import com.naga.wallet.repository.AccountRepository;
import com.naga.wallet.repository.LedgerEntryRepository;
import com.naga.wallet.service.OwnershipGuard;
import org.springframework.web.bind.annotation.*;

@RestController
public class WalletController {

    private final OwnershipGuard ownershipGuard;
    private final AccountRepository accountRepository;
    private final LedgerEntryRepository ledgerEntryRepository;

    public WalletController(OwnershipGuard ownershipGuard,
                            AccountRepository accountRepository,
                            LedgerEntryRepository ledgerEntryRepository) {
        this.ownershipGuard = ownershipGuard;
        this.accountRepository = accountRepository;
        this.ledgerEntryRepository = ledgerEntryRepository;
    }

    @GetMapping("/users/{userId}/wallets/{walletId}/balance")
    public Map<String, Long> balance(@PathVariable long userId, @PathVariable long walletId) {
        ownershipGuard.requireOwnedWallet(userId, walletId);
        return Map.of("walletId", walletId, "balance", accountRepository.findBalance(walletId));
    }

    @GetMapping("/users/{userId}/wallets/{walletId}/statement")
    public List<StatementEntry> statement(@PathVariable long userId,
                                          @PathVariable long walletId,
                                          @RequestParam(defaultValue = "20") int limit,
                                          @RequestParam(defaultValue = "0") int offset) {
        ownershipGuard.requireOwnedWallet(userId, walletId);
        int safeLimit = Math.min(Math.max(limit, 1), 100);     // between 1 and 100 rows per page
        return ledgerEntryRepository.findStatement(walletId, safeLimit, Math.max(offset, 0));
    }
}