package ua.fictionallibrary.digital_lib.common;

import org.springframework.batch.core.job.JobExecution;
import org.springframework.batch.core.repository.JobRepository;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.batch.autoconfigure.BatchTaskExecutor;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.task.SyncTaskExecutor;
import org.springframework.core.task.TaskDecorator;
import org.springframework.core.task.TaskExecutor;
import org.springframework.scheduling.concurrent.ThreadPoolTaskExecutor;
import ua.fictionallibrary.digital_lib.starter.exception.DataNotFoundException;

@Configuration(proxyBeanMethods = false)
public class BatchConfig {

    @Bean
    @BatchTaskExecutor
    public TaskExecutor batchTaskExecutor(@Value("${app.batch.async:true}") boolean async, TaskDecorator mdcTaskDecorator) {
        if (!async) return new SyncTaskExecutor();
        ThreadPoolTaskExecutor executor = new ThreadPoolTaskExecutor();
        executor.setCorePoolSize(2);
        executor.setMaxPoolSize(2);
        executor.setThreadNamePrefix("batch-");
        executor.setTaskDecorator(mdcTaskDecorator);
        return executor;
    }

    public static JobExecution requireExecution(JobRepository jobRepository, long executionId, String jobName) {
        JobExecution execution = jobRepository.getJobExecution(executionId);
        if (execution == null || !execution.getJobInstance().getJobName().equals(jobName))
            throw new DataNotFoundException("Job execution " + executionId + " not found");
        return execution;
    }
}
