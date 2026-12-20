package com.system.ledger.idempotency;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import lombok.AllArgsConstructor;
import lombok.Getter;
import lombok.NoArgsConstructor;

import java.time.OffsetDateTime;

@Entity
@Table(name = "idempotency_keys")
@Getter
@NoArgsConstructor
@AllArgsConstructor
public class IdempotencyKey {

    @Id
    @Column(name = "idempotency_key",length = 128)
    private String idempotencyKey;

    @Column(name = "request_hash",nullable = false,length = 64)
    private String requestHash;

    @Column(name = "response_status",nullable = false)
    private int responseStatus;

    @Column(name = "response_body",nullable = false,updatable = false,columnDefinition = "TEXT")
    private String responseBody;

    @Column(name = "created_at",nullable = false,updatable = false)
    private OffsetDateTime createdAt;

}
