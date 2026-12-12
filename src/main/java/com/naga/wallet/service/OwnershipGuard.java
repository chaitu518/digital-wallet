package com.naga.wallet.service;

import com.naga.wallet.exception.AccountNotOwnedException;
import com.naga.wallet.model.AccountOwner;
import com.naga.wallet.repository.AccountRepository;
import org.springframework.stereotype.Component;

@Component
public class OwnershipGuard {

    private final AccountRepository accountRepository;

    public OwnershipGuard(AccountRepository accountRepository) {
        this.accountRepository = accountRepository;
    }

    public void requireOwnedWallet(long userId, long accountId) {
        AccountOwner owner = accountRepository.findOwner(accountId);
        if (!"USER_WALLET".equals(owner.kind()) || owner.userId() == null || owner.userId() != userId) {
            throw new AccountNotOwnedException(accountId);
        }
    }
}