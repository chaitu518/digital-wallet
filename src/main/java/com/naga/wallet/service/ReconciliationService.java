package com.naga.wallet.service;

import java.util.List;

import com.naga.wallet.dto.ReconciliationResult;
import com.naga.wallet.model.ReconciliationIssue;
import com.naga.wallet.repository.ReconciliationRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;

@Service
public class ReconciliationService {

    private final ReconciliationRepository reconciliationRepository;

    public ReconciliationService(ReconciliationRepository reconciliationRepository) {
        this.reconciliationRepository = reconciliationRepository;
    }

    @Transactional(isolation = Isolation.REPEATABLE_READ)
    public ReconciliationResult run() {
        // 1. "Counting in progress" sign. Throws immediately if another run holds it.
        reconciliationRepository.lockJob("reconciliation");

        // 2. Record that a run started
        long runId = reconciliationRepository.insertRun();

        // 3. Run all five checks on one consistent snapshot
        List<ReconciliationIssue> issues = reconciliationRepository.runAllChecks();

        // 4. Save one row per problem. Report only, never fix.
        for (ReconciliationIssue issue : issues) {
            reconciliationRepository.insertIssue(runId, issue);
        }

        // 5. Close the run
        String status = issues.isEmpty() ? "PASSED" : "FAILED";
        reconciliationRepository.finishRun(runId, status, issues.size());

        return new ReconciliationResult(runId, status, issues.size());
    }   // COMMIT: the run, its issues, and the lock release all happen together
}