package com.fulfilment.application.monolith.warehouses.domain.exceptions;

/** Thrown when a warehouse cannot be found (maps to HTTP 404). */
public class WarehouseNotFoundException extends RuntimeException {
  public WarehouseNotFoundException(String message) {
    super(message);
  }
}

