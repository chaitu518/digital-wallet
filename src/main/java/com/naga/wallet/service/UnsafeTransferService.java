package com.naga.wallet.service;

import com.naga.wallet.repository.AccountRepository;
import com.naga.wallet.repository.LedgerEntryRepository;
import com.naga.wallet.repository.TransferRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class UnsafeTransferService {

    private final AccountRepository accountRepository;
    private final TransferRepository transferRepository;
    private final LedgerEntryRepository ledgerEntryRepository;

    public UnsafeTransferService(AccountRepository accountRepository,
                                 TransferRepository transferRepository,
                                 LedgerEntryRepository ledgerEntryRepository) {
        this.accountRepository = accountRepository;
        this.transferRepository = transferRepository;
        this.ledgerEntryRepository = ledgerEntryRepository;
    }

    // UNSAFE on purpose: reads balances without locking, then writes values computed in Java.
    @Transactional
    public long transfer(long fromAccountId, long toAccountId, long amount) {
        long senderBalance = accountRepository.findBalance(fromAccountId);
        if (senderBalance < amount) {
            throw new IllegalStateException("Insufficient funds");
        }

        long transferId = transferRepository.addTransfer("PEER_TRANSFER", "COMPLETED", amount);
        ledgerEntryRepository.addLedgerEntry(transferId, fromAccountId, "DEBIT", amount);
        ledgerEntryRepository.addLedgerEntry(transferId, toAccountId, "CREDIT", amount);

        long receiverBalance = accountRepository.findBalance(toAccountId);

        accountRepository.updateBalance(fromAccountId, senderBalance - amount);
        accountRepository.updateBalance(toAccountId, receiverBalance + amount);

        return transferId;
    }
}