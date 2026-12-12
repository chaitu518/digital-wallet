package com.naga.wallet.service;

import java.sql.SQLException;

import com.naga.wallet.dto.ReconciliationResult;
import com.naga.wallet.exception.ReconciliationAlreadyRunningException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.dao.DataAccessException;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

@Component
public class ReconciliationJob {

    private static final Logger log = LoggerFactory.getLogger(ReconciliationJob.class);
    private static final String LOCK_NOT_AVAILABLE = "55P03";

    private final ReconciliationService reconciliationService;
    private final FlagExplainer flagExplainer;                          // ← change 1: new field

    public ReconciliationJob(ReconciliationService reconciliationService,
                             FlagExplainer flagExplainer) {             // ← change 1: new parameter
        this.reconciliationService = reconciliationService;
        this.flagExplainer = flagExplainer;
    }

    // Every night at 2:00 AM India time
    @Scheduled(cron = "0 0 2 * * *", zone = "Asia/Kolkata")
    public void nightly() {
        // Step 1: check the books
        try {
            ReconciliationResult result = runNow();
            log.info("Reconciliation run {} finished: {} with {} issues",
                    result.runId(), result.status(), result.issueCount());
        } catch (ReconciliationAlreadyRunningException e) {
            log.info("Reconciliation skipped: another run is in progress");
        }

        // Step 2: explain today's risk flags                          // ← change 2: new step
        int explained = flagExplainer.explainNewFlags();
        log.info("Explained {} new risk flags", explained);
    }

    public ReconciliationResult runNow() {
        try {
            return reconciliationService.run();
        } catch (DataAccessException e) {
            if (e.getMostSpecificCause() instanceof SQLException sql
                    && LOCK_NOT_AVAILABLE.equals(sql.getSQLState())) {
                throw new ReconciliationAlreadyRunningException();
            }
            throw e;
        }
    }
}