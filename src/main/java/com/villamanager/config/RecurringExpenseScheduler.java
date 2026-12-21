package com.villamanager.config;

import com.villamanager.service.RecurringExpenseService;
import lombok.RequiredArgsConstructor;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import java.time.LocalDate;

/** Opt in only on an always-on host; request-driven containers use the authenticated run-due API. */
@Component
@RequiredArgsConstructor
@ConditionalOnProperty(name = "app.recurring.scheduler-enabled", havingValue = "true")
public class RecurringExpenseScheduler {
    private final RecurringExpenseService service;
    @Scheduled(cron = "0 5 0 * * *") public void runDue() { service.generateDueTemplates(LocalDate.now()); }
}
