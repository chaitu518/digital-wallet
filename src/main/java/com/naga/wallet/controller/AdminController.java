package com.naga.wallet.controller;

import com.naga.wallet.dto.ReconciliationResult;
import com.naga.wallet.dto.TransferResult;
import com.naga.wallet.service.FlagExplainer;
import com.naga.wallet.service.ReconciliationJob;
import com.naga.wallet.service.TransferService;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.Map;

@RestController
public class AdminController {

    private final ReconciliationJob reconciliationJob;
    TransferService transferService;
    FlagExplainer flagExplainer;

    public AdminController(ReconciliationJob reconciliationJob, FlagExplainer flagExplainer) {
        this.reconciliationJob = reconciliationJob;
        this.flagExplainer = flagExplainer;
    }

    @PostMapping("/admin/reconciliation/run")
    public ReconciliationResult run() {
        return reconciliationJob.runNow();
    }

    @PostMapping("/admin/transfer/{transferId}/release")
    public TransferResult release(@PathVariable long transferId) {
        return transferService.release(transferId, "admin");
    }

    @PostMapping("/admin/flags/explain")
    public Map<String, Integer> explainFlags() {
        return Map.of("explained", flagExplainer.explainNewFlags());
    }

    @PostMapping("/admin/transfer/{transferId}/reject")
    public TransferResult reject(@PathVariable long transferId) {
        return transferService.reject(transferId, "admin");
    }
}