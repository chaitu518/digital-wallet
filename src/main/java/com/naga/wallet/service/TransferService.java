package com.naga.wallet.service;

import com.naga.wallet.dto.RiskDecision;
import com.naga.wallet.dto.TransferResult;
import com.naga.wallet.exception.InsufficientFundsException;
import com.naga.wallet.exception.TransferNotHeldException;
import com.naga.wallet.model.HeldTransfer;
import com.naga.wallet.repository.*;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class TransferService {
    AccountRepository accountRepository;
    TransferRepository transferRepository;
    LedgerEntryRepository ledgerEntryRepository;
    RiskService riskService;
    RiskRepository riskRepository;
    TransferStatusHistoryRepository transferStatusHistoryRepository;

    public TransferService(AccountRepository accountRepository, TransferRepository transferRepository, LedgerEntryRepository ledgerEntryRepository,  RiskService riskService, RiskRepository riskRepository, TransferStatusHistoryRepository transferStatusHistoryRepository) {
        this.accountRepository = accountRepository;
        this.transferRepository = transferRepository;
        this.ledgerEntryRepository = ledgerEntryRepository;
        this.riskService = riskService;
        this.riskRepository = riskRepository;
        this.transferStatusHistoryRepository = transferStatusHistoryRepository;
    }
    @Transactional
    public TransferResult transfer(long fromAccountId, long toAccountId, long amount) {
        if (fromAccountId == toAccountId) {
            throw new IllegalArgumentException("fromAccountId and toAccountId can't be same");
        }

        Balances balances = lockAndCheckFunds(fromAccountId, toAccountId, amount);

        RiskDecision decision = riskService.evaluate(fromAccountId, amount);

        if (decision.shouldHold()) {
            long transferId = transferRepository.addTransfer("PEER_TRANSFER", "HELD", amount, fromAccountId, toAccountId);
            recordFlags(transferId, decision);
            transferStatusHistoryRepository.record(transferId, null, "HELD", "system");
            return new TransferResult(transferId, "HELD");
        }

        long transferId = transferRepository.addTransfer("PEER_TRANSFER", "COMPLETED", amount, fromAccountId, toAccountId);
        moveMoney(transferId, fromAccountId, toAccountId, amount, balances);
        recordFlags(transferId, decision);
        transferStatusHistoryRepository.record(transferId, null, "COMPLETED", "system");
        return new TransferResult(transferId, "COMPLETED");
    }

    @Transactional
    public TransferResult release(long transferId, String admin) {
        HeldTransfer t = transferRepository.findForUpdate(transferId);   // lock the transfer row first
        requireHeld(t);

        Balances balances = lockAndCheckFunds(t.fromAccountId(), t.toAccountId(), t.amount());  // re-check money
        moveMoney(t.id(), t.fromAccountId(), t.toAccountId(), t.amount(), balances);

        transferRepository.updateStatus(t.id(), "COMPLETED");
        transferStatusHistoryRepository.record(t.id(), "HELD", "COMPLETED", admin);
        return new TransferResult(t.id(), "COMPLETED");
    }

    @Transactional
    public TransferResult reject(long transferId, String admin) {
        HeldTransfer t = transferRepository.findForUpdate(transferId);
        requireHeld(t);

        transferRepository.updateStatus(t.id(), "REJECTED");             // no money moves
        transferStatusHistoryRepository.record(t.id(), "HELD", "REJECTED", admin);
        return new TransferResult(t.id(), "REJECTED");
    }

// ---- helpers ----

    private record Balances(long sender, long receiver) {}

    // Lock both accounts (smaller id first) and make sure the sender has enough money
    private Balances lockAndCheckFunds(long fromAccountId, long toAccountId, long amount) {
        long first = Math.min(fromAccountId, toAccountId);
        long second = Math.max(fromAccountId, toAccountId);
        long firstBalance = accountRepository.findBalanceForUpdate(first);
        long secondBalance = accountRepository.findBalanceForUpdate(second);
        long sender = (first == fromAccountId) ? firstBalance : secondBalance;
        long receiver = (first == fromAccountId) ? secondBalance : firstBalance;

        if (sender < amount) {
            throw new InsufficientFundsException();
        }
        return new Balances(sender, receiver);
    }

    // Write both ledger lines and update both balances
    private void moveMoney(long transferId, long fromAccountId, long toAccountId, long amount, Balances b) {
        ledgerEntryRepository.addLedgerEntry(transferId, fromAccountId, "DEBIT", amount);
        ledgerEntryRepository.addLedgerEntry(transferId, toAccountId, "CREDIT", amount);
        accountRepository.updateBalance(fromAccountId, b.sender() - amount);
        accountRepository.updateBalance(toAccountId, b.receiver() + amount);
    }

    private void requireHeld(HeldTransfer t) {
        if (!t.status().equals("HELD")) {
            throw new TransferNotHeldException(t.id(), t.status());
        }
    }

    private void recordFlags(long transferId, RiskDecision decision) {
        for (RiskDecision.FiredRule rule : decision.firedRules()) {
            riskRepository.insertFlag(transferId, rule.code(), rule.action());
        }
    }
}
