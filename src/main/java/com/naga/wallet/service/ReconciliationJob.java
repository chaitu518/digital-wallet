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
    private static final String LOCK_NOT_AVAILABLE = "55P03";   // Postgres error code for NOWAIT failure

    private final ReconciliationService reconciliationService;

    public ReconciliationJob(ReconciliationService reconciliationService) {
        this.reconciliationService = reconciliationService;
    }

    // Every night at 2:00 AM India time
    @Scheduled(cron = "0 0 2 * * *", zone = "Asia/Kolkata")
    public void nightly() {
        try {
            ReconciliationResult result = runNow();
            log.info("Reconciliation run {} finished: {} with {} issues",
                    result.runId(), result.status(), result.issueCount());
        } catch (ReconciliationAlreadyRunningException e) {
            log.info("Reconciliation skipped: another run is in progress");
        }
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