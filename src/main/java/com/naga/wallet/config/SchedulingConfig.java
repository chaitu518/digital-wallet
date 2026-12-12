package com.naga.wallet.config;

import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Configuration;
import org.springframework.scheduling.annotation.EnableScheduling;

// Scheduled jobs run only in the worker process (wallet.worker=true)
@Configuration
@EnableScheduling
@ConditionalOnProperty(name = "wallet.worker", havingValue = "true")
public class SchedulingConfig {}