package com.naga.wallet.service;

import com.naga.wallet.dto.RiskDecision;
import com.naga.wallet.dto.TransferResult;
import com.naga.wallet.exception.InsufficientFundsException;
import com.naga.wallet.repository.AccountRepository;
import com.naga.wallet.repository.LedgerEntryRepository;
import com.naga.wallet.repository.RiskRepository;
import com.naga.wallet.repository.TransferRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class TransferService {
    AccountRepository accountRepository;
    TransferRepository transferRepository;
    LedgerEntryRepository ledgerEntryRepository;
    RiskService riskService;
    RiskRepository riskRepository;

    public TransferService(AccountRepository accountRepository, TransferRepository transferRepository, LedgerEntryRepository ledgerEntryRepository,  RiskService riskService, RiskRepository riskRepository) {
        this.accountRepository = accountRepository;
        this.transferRepository = transferRepository;
        this.ledgerEntryRepository = ledgerEntryRepository;
        this.riskService = riskService;
        this.riskRepository = riskRepository;
    }
    @Transactional
    public TransferResult transfer(long fromAccountId, long toAccountId, long amount) {
        if (fromAccountId == toAccountId) {
            throw new IllegalArgumentException("fromAccountId and toAccountId can't be same");
        }

        long first = Math.min(fromAccountId, toAccountId);
        long second = Math.max(fromAccountId, toAccountId);
        long firstBalance = accountRepository.findBalanceForUpdate(first);
        long secondBalance = accountRepository.findBalanceForUpdate(second);
        long senderBalance = (first == fromAccountId) ? firstBalance : secondBalance;
        long receiverBalance = (first == fromAccountId) ? secondBalance : firstBalance;

        if (senderBalance < amount) {
            throw new InsufficientFundsException();
        }

        RiskDecision decision = riskService.evaluate(fromAccountId, amount);

        if (decision.shouldHold()) {
            long transferId = transferRepository.addTransfer("PEER_TRANSFER", "HELD", amount, fromAccountId, toAccountId);
            recordFlags(transferId, decision);
            return new TransferResult(transferId, "HELD");      // no ledger lines, no balance change
        }

        long transferId = transferRepository.addTransfer("PEER_TRANSFER", "COMPLETED", amount, fromAccountId, toAccountId);
        ledgerEntryRepository.addLedgerEntry(transferId, fromAccountId, "DEBIT", amount);
        ledgerEntryRepository.addLedgerEntry(transferId, toAccountId, "CREDIT", amount);
        accountRepository.updateBalance(fromAccountId, senderBalance - amount);
        accountRepository.updateBalance(toAccountId, receiverBalance + amount);
        recordFlags(transferId, decision);                       // FLAG rules: money moved, but marked

        return new TransferResult(transferId, "COMPLETED");
    }

    private void recordFlags(long transferId, RiskDecision decision) {
        for (RiskDecision.FiredRule rule : decision.firedRules()) {
            riskRepository.insertFlag(transferId, rule.code(), rule.action());
        }
    }
}
