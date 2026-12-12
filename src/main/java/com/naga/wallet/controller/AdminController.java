package com.naga.wallet.controller;

import com.naga.wallet.dto.ReconciliationResult;
import com.naga.wallet.service.ReconciliationJob;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
public class AdminController {

    private final ReconciliationJob reconciliationJob;

    public AdminController(ReconciliationJob reconciliationJob) {
        this.reconciliationJob = reconciliationJob;
    }

    @PostMapping("/admin/reconciliation/run")
    public ReconciliationResult run() {
        return reconciliationJob.runNow();
    }
}