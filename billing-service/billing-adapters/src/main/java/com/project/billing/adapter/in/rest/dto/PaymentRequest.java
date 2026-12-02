package com.project.billing.adapter.in.rest.dto;

import jakarta.validation.constraints.NotBlank;

/** REST request body for paying an invoice. */
public record PaymentRequest(@NotBlank String methodId) {
}
