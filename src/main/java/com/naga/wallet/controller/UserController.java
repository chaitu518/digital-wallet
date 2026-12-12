package com.naga.wallet.controller;

import java.util.Map;

import com.naga.wallet.dto.CreateUserRequest;
import com.naga.wallet.dto.OpenWalletRequest;
import com.naga.wallet.repository.AccountRepository;
import com.naga.wallet.repository.UserRepository;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.*;

@RestController
public class UserController {

    private final UserRepository userRepository;
    private final AccountRepository accountRepository;

    public UserController(UserRepository userRepository, AccountRepository accountRepository) {
        this.userRepository = userRepository;
        this.accountRepository = accountRepository;
    }

    @PostMapping("/users")
    @ResponseStatus(HttpStatus.CREATED)
    public Map<String, Long> createUser(@RequestBody CreateUserRequest request) {
        long userId = userRepository.insert(request.name(), request.phone(), request.email());
        return Map.of("userId", userId);
    }

    @PostMapping("/users/{userId}/wallets")
    @ResponseStatus(HttpStatus.CREATED)
    public Map<String, Long> openWallet(@PathVariable long userId, @RequestBody OpenWalletRequest request) {
        long walletId = accountRepository.insertWallet(userId, request.label());
        return Map.of("walletId", walletId);
    }
}