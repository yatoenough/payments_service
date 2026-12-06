package io.github.yatoenough.payment_service.common.config;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.task.SimpleAsyncTaskExecutor;
import org.springframework.scheduling.annotation.EnableAsync;

@Configuration
@EnableAsync
public class AsyncConfig {

    public static final String PAYMENT_PROCESSING_EXECUTOR = "paymentProcessingExecutor";

    private static final int MAX_CONCURRENT_CHARGES = 64;
    private static final long SHUTDOWN_GRACE_MILLIS = 10_000;

    /** Processing mostly waits on the processor, which is what virtual threads are for. */
    @Bean(PAYMENT_PROCESSING_EXECUTOR)
    SimpleAsyncTaskExecutor paymentProcessingExecutor() {
        SimpleAsyncTaskExecutor executor = new SimpleAsyncTaskExecutor("payment-processing-");
        executor.setVirtualThreads(true);
        executor.setConcurrencyLimit(MAX_CONCURRENT_CHARGES);
        executor.setTaskTerminationTimeout(SHUTDOWN_GRACE_MILLIS);
        return executor;
    }
}
