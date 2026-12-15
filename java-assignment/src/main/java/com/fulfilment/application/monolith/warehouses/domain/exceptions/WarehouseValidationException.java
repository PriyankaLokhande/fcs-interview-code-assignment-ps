package com.fulfilment.application.monolith.warehouses.domain.exceptions;

/** Thrown when a warehouse business rule is violated (maps to HTTP 400). */
public class WarehouseValidationException extends RuntimeException {
  public WarehouseValidationException(String message) {
    super(message);
  }
}

