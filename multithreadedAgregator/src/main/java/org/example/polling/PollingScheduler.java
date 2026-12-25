package org.example.polling;

import java.time.Duration;
import java.util.List;
import java.util.concurrent.ScheduledThreadPoolExecutor;
import java.util.concurrent.TimeUnit;
import java.util.function.Consumer;
import java.util.function.Supplier;

public class PollingScheduler {
    private final Supplier<ScheduledThreadPoolExecutor> executorFactory;

    public PollingScheduler(Supplier<ScheduledThreadPoolExecutor> executorFactory) {
        this.executorFactory = executorFactory;
    }

    Run start(int parallelism, Duration delay, List<PollingTask> tasks, Consumer<PollingTask> runTask) {
        ScheduledThreadPoolExecutor executor = executorFactory.get();
        Run run = new Run(executor);
        executor.setContinueExistingPeriodicTasksAfterShutdownPolicy(false);
        executor.setExecuteExistingDelayedTasksAfterShutdownPolicy(false);
        try {
            executor.setCorePoolSize(parallelism);
            for (PollingTask task : tasks) {
                executor.scheduleWithFixedDelay(() -> runTask.accept(task), 0, delay.toNanos(), TimeUnit.NANOSECONDS);
            }
            return run;
        } catch (RuntimeException e) {
            run.stop();
            run.awaitStop();
            throw e;
        }
    }

    static final class Run {
        private final ScheduledThreadPoolExecutor executor;

        private Run(ScheduledThreadPoolExecutor executor) {
            this.executor = executor;
        }

        boolean isStopping() {
            return executor.isShutdown();
        }

        void stop() {
            executor.shutdown();
        }

        void awaitStop() {
            boolean interrupted = false;
            boolean terminated = false;
            while (!terminated) {
                try {
                    terminated = executor.awaitTermination(Long.MAX_VALUE, TimeUnit.NANOSECONDS);
                } catch (InterruptedException e) {
                    interrupted = true;
                }
            }
            if (interrupted) {
                Thread.currentThread().interrupt();
            }
        }
    }
}
