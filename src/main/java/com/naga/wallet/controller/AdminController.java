package com.naga.wallet.controller;

import com.naga.wallet.dto.ReconciliationResult;
import com.naga.wallet.dto.TransferResult;
import com.naga.wallet.service.ReconciliationJob;
import com.naga.wallet.service.TransferService;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
public class AdminController {

    private final ReconciliationJob reconciliationJob;
    TransferService transferService;

    public AdminController(ReconciliationJob reconciliationJob) {
        this.reconciliationJob = reconciliationJob;
    }

    @PostMapping("/admin/reconciliation/run")
    public ReconciliationResult run() {
        return reconciliationJob.runNow();
    }

    @PostMapping("/admin/transfers/{transferId}/release")
    public TransferResult release(@PathVariable long transferId) {
        return transferService.release(transferId, "admin");
    }

    @PostMapping("/admin/transfers/{transferId}/reject")
    public TransferResult reject(@PathVariable long transferId) {
        return transferService.reject(transferId, "admin");
    }
}