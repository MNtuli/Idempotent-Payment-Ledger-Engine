package com.system.ledger.transfer;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.system.ledger.idempotency.IdempotencyKey;
import com.system.ledger.idempotency.IdempotencyService;
import com.system.ledger.ledger.Transaction;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.Optional;

@RestController
@RequestMapping("/api/transfers")
@RequiredArgsConstructor
public class TransferController {

    private final TransferService transferService;
    private final IdempotencyService idempotencyService;
    private final ObjectMapper objectMapper;

    @PostMapping(produces = MediaType.APPLICATION_JSON_VALUE)
    public ResponseEntity<String> createTransfer(
            @RequestHeader("Idempotency-Key") String idempotencyKey,
            @Valid @RequestBody TransferRequest request
    ) throws JsonProcessingException {
        String requestHash = idempotencyService.hashRequest(request);

        Optional<IdempotencyKey> existingOpt = idempotencyService.findExisting(idempotencyKey);
        if (existingOpt.isPresent()) {
            IdempotencyKey existing = existingOpt.get();
            idempotencyService.verifyHashOrThrow(existing, requestHash);
            return ResponseEntity
                    .status(existing.getResponseStatus())
                    .contentType(MediaType.APPLICATION_JSON)
                    .body(existing.getResponseBody());
        }

        Transaction tx = transferService.transfer(
                request.fromAccountId(),
                request.toAccountId(),
                request.amountCents(),
                request.reference()
        );

        TransferResponse response = new TransferResponse(
                tx.getId(),
                tx.getReference(),
                tx.getStatus(),
                tx.getCreatedAt()
        );

        String responseBody = objectMapper.writeValueAsString(response);
        idempotencyService.saveResponse(idempotencyKey, requestHash, HttpStatus.CREATED.value(), responseBody);

        return ResponseEntity
                .status(HttpStatus.CREATED)
                .contentType(MediaType.APPLICATION_JSON)
                .body(responseBody);
    }
}