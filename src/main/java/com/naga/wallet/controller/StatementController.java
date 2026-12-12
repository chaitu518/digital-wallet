package com.naga.wallet.controller;

import com.naga.wallet.dto.AskRequest;
import com.naga.wallet.dto.AskResponse;
import com.naga.wallet.service.StatementQuestionService;
import org.springframework.web.bind.annotation.*;

@RestController
public class StatementController {

    private final StatementQuestionService statementQuestionService;

    public StatementController(StatementQuestionService statementQuestionService) {
        this.statementQuestionService = statementQuestionService;
    }

    @PostMapping("/users/{userId}/statement/ask")
    public AskResponse ask(@PathVariable long userId, @RequestBody AskRequest request) {
        return statementQuestionService.ask(userId, request.question());
    }
}