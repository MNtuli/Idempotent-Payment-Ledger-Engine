package com.system.ledger.transfer;

import com.system.ledger.account.Account;
import com.system.ledger.account.AccountRepository;
import com.system.ledger.ledger.EntryType;
import com.system.ledger.ledger.LedgerEntry;
import com.system.ledger.ledger.LedgerEntryRepository;
import com.system.ledger.ledger.TransactionRepository;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;

import java.time.OffsetDateTime;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.atomic.AtomicInteger;

import static org.assertj.core.api.Assertions.assertThat;

@SpringBootTest
@Testcontainers
class TransferConcurrencyTest {

    @Container
    @ServiceConnection
    static PostgreSQLContainer<?> postgres = new PostgreSQLContainer<>("postgres:16-alpine");

    @Autowired
    private TransferService transferService;
    @Autowired
    private AccountRepository accountRepository;
    @Autowired
    private TransactionRepository transactionRepository;
    @Autowired
    private LedgerEntryRepository ledgerEntryRepository;

    @Test
    void contextLoadsAgainstPostgres() {
        // PAY-10 smoke check: confirms Flyway V1 & V2 migrated and Hibernate validated cleanly
    }

    @Test
    void concurrentTransfersNeverOverdraftAndKeepLedgerBalanced() throws InterruptedException {
        // 1. Arrange: seed Alice with R100.00 (10_000 cents) and Bob with R0.00
        UUID aliceId = UUID.randomUUID();
        UUID bobId = UUID.randomUUID();
        long startingBalance = 10_000L;
        long transferAmount = 2_500L;

        Account alice = new Account();
        alice.setId(aliceId);
        alice.setName("Alice");
        alice.setAccountNumber("ACC-ALICE-" + aliceId.toString().substring(0, 6));
        alice.setBalanceCents(startingBalance);
        alice.setCreatedAt(OffsetDateTime.now());

        Account bob = new Account();
        bob.setId(bobId);
        bob.setName("Bob");
        bob.setAccountNumber("ACC-BOB-" + bobId.toString().substring(0, 6));
        bob.setBalanceCents(0L);
        bob.setCreatedAt(OffsetDateTime.now());

        accountRepository.saveAll(List.of(alice, bob));

        //  fire 10 concurrent R25.00 transfers from Alice to Bob at the exact same moment
        int threads = 10;
        ExecutorService executor = Executors.newFixedThreadPool(threads);
        CountDownLatch startGate = new CountDownLatch(1);
        CountDownLatch doneGate = new CountDownLatch(threads);
        AtomicInteger succeeded = new AtomicInteger();
        AtomicInteger rejected = new AtomicInteger();

        for (int i = 0; i < threads; i++) {
            String ref = "TX-RACE-" + i + "-" + UUID.randomUUID();
            executor.submit(() -> {
                try {
                    startGate.await();
                    transferService.transfer(aliceId, bobId, transferAmount, ref);
                    succeeded.incrementAndGet();
                } catch (IllegalStateException e) {
                    rejected.incrementAndGet();
                } catch (InterruptedException e) {
                    Thread.currentThread().interrupt();
                } finally {
                    doneGate.countDown();
                }
            });
        }

        startGate.countDown();
        doneGate.await();
        executor.shutdown();


        assertThat(succeeded.get()).isEqualTo(4);
        assertThat(rejected.get()).isEqualTo(6);

        Account updatedAlice = accountRepository.findById(aliceId).orElseThrow();
        Account updatedBob = accountRepository.findById(bobId).orElseThrow();
        assertThat(updatedAlice.getBalanceCents()).isEqualTo(0L);
        assertThat(updatedBob.getBalanceCents()).isEqualTo(startingBalance);


        List<LedgerEntry> entries = ledgerEntryRepository.findAll();
        long totalDebits = entries.stream()
                .filter(e -> e.getEntryType() == EntryType.DEBIT)
                .mapToLong(LedgerEntry::getAmountCents)
                .sum();
        long totalCredits = entries.stream()
                .filter(e -> e.getEntryType() == EntryType.CREDIT)
                .mapToLong(LedgerEntry::getAmountCents)
                .sum();

        assertThat(totalDebits).isEqualTo(totalCredits);
        assertThat(totalDebits).isEqualTo(startingBalance);
        assertThat(updatedAlice.getBalanceCents() + updatedBob.getBalanceCents()).isEqualTo(startingBalance);
        assertThat(entries).hasSize(2 * succeeded.get());
        assertThat(transactionRepository.count()).isEqualTo(succeeded.get());
    }
}