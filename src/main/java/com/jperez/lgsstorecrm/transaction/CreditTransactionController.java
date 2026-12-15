package com.jperez.lgsstorecrm.transaction;

import com.jperez.lgsstorecrm.common.exception.ErrorResponse;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.responses.ApiResponses;
import com.jperez.lgsstorecrm.common.exception.InvalidIdempotencyKeyException;
import com.jperez.lgsstorecrm.customer.dto.CustomerResponse;
import com.jperez.lgsstorecrm.transaction.dto.CreateTransactionRequest;
import com.jperez.lgsstorecrm.transaction.dto.TransactionResponse;
import jakarta.validation.Valid;
import org.springdoc.core.annotations.ParameterObject;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.data.web.PageableDefault;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.UUID;

@RestController
@RequestMapping("/api/tenants/{tenantId}/customers/{customerId}/transactions")
public class CreditTransactionController {

    private final CustomerCreditService customerCreditService;

    public CreditTransactionController(CustomerCreditService customerCreditService) {
        this.customerCreditService = customerCreditService;
    }

    @Operation(summary = "Apply a credit or debit to a customer's balance")
    @ApiResponses({
            @ApiResponse(responseCode = "201",
                    description = "Transaction applied, or replayed when the same Idempotency-Key and body are sent again"),
            @ApiResponse(responseCode = "400",
                    description = "Request body failed validation, or Idempotency-Key is blank or longer than 100 characters",
                    content = @Content(schema = @Schema(implementation = ErrorResponse.class))),
            @ApiResponse(responseCode = "404",
                    description = "Tenant, customer or employee not found in this tenant",
                    content = @Content(schema = @Schema(implementation = ErrorResponse.class))),
            @ApiResponse(responseCode = "409",
                    description = "Debit exceeds the balance, or a conflicting concurrent request",
                    content = @Content(schema = @Schema(implementation = ErrorResponse.class))),
            @ApiResponse(responseCode = "422",
                    description = "Idempotency-Key was already used with a different request",
                    content = @Content(schema = @Schema(implementation = ErrorResponse.class)))
    })
    @PostMapping
    public ResponseEntity<CustomerResponse> applyTransaction(
            @PathVariable UUID tenantId,
            @PathVariable UUID customerId,
            @Parameter(description = "Optional, 1–100 characters, scoped per tenant. "
                    + "Retrying with the same key and body applies the transaction once.")
            @RequestHeader(value = "Idempotency-Key", required = false) String idempotencyKey,
            @Valid @RequestBody CreateTransactionRequest request) {

        if (idempotencyKey != null && (idempotencyKey.isBlank() || idempotencyKey.length() > 100)) {
            throw new InvalidIdempotencyKeyException("Idempotency-Key must be 1-100 characters");
        }

        var customer = customerCreditService.applyTransaction(
                tenantId, customerId,
                request.getEmployeeId(), request.getType(),
                request.getAmount(), request.getReason(),
                idempotencyKey
        );
        return ResponseEntity.status(HttpStatus.CREATED).body(new CustomerResponse(customer));
    }

    @GetMapping
    public ResponseEntity<Page<TransactionResponse>> getTransactionHistory(
            @PathVariable UUID tenantId,
            @PathVariable UUID customerId,
            @ParameterObject
            @PageableDefault(size = 20, sort = "createdAt", direction = Sort.Direction.DESC)
            Pageable pageable) {
        Page<TransactionResponse> history = customerCreditService.getTransactionHistory(tenantId, customerId, pageable)
                .map(TransactionResponse::new);
        return ResponseEntity.ok(history);
    }
}
