package com.system.ledger.idempotency;

import com.system.ledger.transfer.TransferRequest;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.web.server.ResponseStatusException;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.OffsetDateTime;
import java.util.HexFormat;
import java.util.Optional;

@Service
@RequiredArgsConstructor
public class IdempotencyService {

    private final IdempotencyKeyRepository idempotencyKeyRepository;

    public Optional<IdempotencyKey> findExisting(String idempotencyKey) {
        return idempotencyKeyRepository.findById(idempotencyKey);
    }

    public String hashRequest(TransferRequest request) {
        String raw = request.fromAccountId()
                + "|" + request.toAccountId()
                + "|" + request.amountCents()
                + "|" + request.reference();

        try {
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            byte[] hashBytes = digest.digest(raw.getBytes(StandardCharsets.UTF_8));
            return HexFormat.of().formatHex(hashBytes);
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException("SHA-256 algorithm not available", e);
        }
    }

    public void verifyHashOrThrow(IdempotencyKey existing, String requestHash) {
        if (!existing.getRequestHash().equals(requestHash)) {
            throw new ResponseStatusException(
                    HttpStatus.CONFLICT,
                    "Idempotency-Key reused with a different request payload"
            );
        }
    }

    public void saveResponse(String idempotencyKey, String requestHash, int status, String responseBody) {
        idempotencyKeyRepository.save(new IdempotencyKey(
                idempotencyKey,
                requestHash,
                status,
                responseBody,
                OffsetDateTime.now()
        ));
    }
}