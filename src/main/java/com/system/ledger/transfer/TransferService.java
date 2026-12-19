package com.system.ledger.transfer;

import com.system.ledger.account.Account;
import com.system.ledger.account.AccountRepository;
import com.system.ledger.ledger.*;
import jakarta.transaction.Transactional;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

import java.time.OffsetDateTime;
import java.util.UUID;

@Service
@RequiredArgsConstructor
public class TransferService {

    private final AccountRepository accountRepository;
    private final TransactionRepository transactionRepository;
    private final LedgerEntryRepository ledgerEntryRepository;

    @Transactional
    public Transaction transfer(UUID fromAccountId, UUID toAccountId, long amountCents, String reference){
        if(amountCents <= 0){
            throw new IllegalArgumentException("cant be negative or 0");
        }
        if (fromAccountId.equals(toAccountId)){
            throw new IllegalArgumentException(" must have a diff account");
        }
        UUID firstId = fromAccountId.compareTo(toAccountId) < 0 ? fromAccountId : toAccountId;
        UUID secondId = fromAccountId.compareTo(toAccountId) < 0 ? toAccountId : fromAccountId;

        Account first = accountRepository.findByIdForUpdate(firstId)
                .orElseThrow(() -> new IllegalArgumentException("Account not found: " + firstId));
        Account second = accountRepository.findByIdForUpdate(secondId)
                .orElseThrow(() -> new IllegalArgumentException("Account not found: " + secondId));
        Account fromAccount = fromAccountId.equals(firstId) ? first : second;
        Account toAccount = fromAccountId.equals(firstId) ? second : first;

        if (fromAccount.getBalanceCents() < amountCents) {
            throw new IllegalStateException("Insufficient funds in account: " + fromAccountId);
        }

        fromAccount.setBalanceCents(fromAccount.getBalanceCents() - amountCents);
        toAccount.setBalanceCents(toAccount.getBalanceCents() + amountCents);

        OffsetDateTime now = OffsetDateTime.now();

        Transaction transaction = transactionRepository.save(
                new Transaction(UUID.randomUUID(), reference, now, TransactionStatus.COMPLETED)
        );

        ledgerEntryRepository.save(new LedgerEntry(
                UUID.randomUUID(), transaction.getId(), fromAccountId, EntryType.DEBIT, amountCents, now
        ));
        ledgerEntryRepository.save(new LedgerEntry(
                UUID.randomUUID(), transaction.getId(), toAccountId, EntryType.CREDIT, amountCents, now
        ));

        return transaction;
    }

}
