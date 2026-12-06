package com.usanmap.usan.batch.job.broker.support;

import lombok.RequiredArgsConstructor;
import org.springframework.batch.core.JobExecution;
import org.springframework.stereotype.Component;

import java.nio.file.Path;

@Component
@RequiredArgsConstructor
public class GeocodingQuotaHandler {
    private final BrokerExcelSplitter splitter;

    public void handle(JobExecution execution) {
        Path source = Path.of(execution.getJobParameters().getString("inputFile"));
        int row = execution.getStepExecutions().stream()
                .mapToInt(step -> step.getExecutionContext().getInt(FailedExcelHandler.LAST_COMMITTED_ROW, 0))
                .max().orElse(0);
        try {
            splitter.splitCommitted(source, row);
        } catch (Exception e) {
            throw new IllegalStateException("Failed to preserve quota-exceeded excel: " + source, e);
        }
    }
}
