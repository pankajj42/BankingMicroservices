package com.banking.account.integration;

import com.banking.account.entity.Account;
import com.banking.account.repository.AccountRepository;
import com.banking.account.service.AccountService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;

import java.math.BigDecimal;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.*;

import static org.assertj.core.api.Assertions.assertThat;
import static org.junit.jupiter.api.Assertions.assertTimeoutPreemptively;

@SpringBootTest
class AccountConcurrencyIntegrationTest extends AbstractIntegrationTest {

    @Autowired
    private AccountService accountService;

    @Autowired
    private AccountRepository accountRepository;

    @BeforeEach
    void cleanDb() {
        accountRepository.deleteAll();
    }

    @Test
    void concurrentCredits_reachExpectedFinalBalance() {
        Account account = accountService.createAccount(UUID.randomUUID());

        runConcurrently(100, () -> accountService.credit(account.getId(), amount("1.0000")));

        Account updated = accountRepository.findById(account.getId()).orElseThrow();
        assertThat(updated.getAvailableBalance()).isEqualByComparingTo("100.0000");
        assertThat(updated.getHeldBalance()).isEqualByComparingTo("0.0000");
    }

    @Test
    void bidirectionalTransfers_doNotDeadlockAndPreserveBalances() {
        Account accountA = accountService.createAccount(UUID.randomUUID());
        Account accountB = accountService.createAccount(UUID.randomUUID());
        accountService.credit(accountA.getId(), amount("100.0000"));
        accountService.credit(accountB.getId(), amount("100.0000"));

        List<Runnable> tasks = new ArrayList<>();
        for (int i = 0; i < 50; i++) {
            tasks.add(new TransferTask(accountA.getId(), accountB.getId()));
            tasks.add(new TransferTask(accountB.getId(), accountA.getId()));
        }

        assertTimeoutPreemptively(Duration.ofSeconds(30), () -> runConcurrently(tasks));

        Account updatedA = accountRepository.findById(accountA.getId()).orElseThrow();
        Account updatedB = accountRepository.findById(accountB.getId()).orElseThrow();

        assertThat(updatedA.getAvailableBalance()).isEqualByComparingTo("100.0000");
        assertThat(updatedB.getAvailableBalance()).isEqualByComparingTo("100.0000");
        assertThat(updatedA.getHeldBalance()).isEqualByComparingTo("0.0000");
        assertThat(updatedB.getHeldBalance()).isEqualByComparingTo("0.0000");
    }

    private void runConcurrently(int taskCount, Runnable task) {
        List<Runnable> tasks = new ArrayList<>();
        for (int i = 0; i < taskCount; i++) {
            tasks.add(task);
        }
        runConcurrently(tasks);
    }

    private void runConcurrently(List<Runnable> tasks) {
        int taskCount = tasks.size();
        ExecutorService executorService = Executors.newFixedThreadPool(taskCount);
        CountDownLatch ready = new CountDownLatch(taskCount);
        CountDownLatch start = new CountDownLatch(1);
        List<Future<?>> futures = new ArrayList<>();

        try {
            for (Runnable task : tasks) {
                futures.add(executorService.submit(() -> {
                    ready.countDown();
                    await(start);
                    task.run();
                }));
            }

            await(ready);
            start.countDown();

            for (Future<?> future : futures) {
                future.get(30, TimeUnit.SECONDS);
            }
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new IllegalStateException("Concurrency test interrupted", e);
        } catch (ExecutionException | TimeoutException e) {
            throw new IllegalStateException("Concurrent task failed", e);
        } finally {
            executorService.shutdownNow();
        }
    }

    private void await(CountDownLatch latch) {
        try {
            if (!latch.await(30, TimeUnit.SECONDS)) {
                throw new IllegalStateException("Timed out waiting for latch");
            }
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new IllegalStateException("Interrupted while waiting for latch", e);
        }
    }

    private BigDecimal amount(String value) {
        return new BigDecimal(value);
    }

    private class TransferTask implements Runnable {
        private final UUID fromId;
        private final UUID toId;

        private TransferTask(UUID fromId, UUID toId) {
            this.fromId = fromId;
            this.toId = toId;
        }

        @Override
        public void run() {
            accountService.transfer(fromId, toId, amount("1.0000"));
        }
    }
}


