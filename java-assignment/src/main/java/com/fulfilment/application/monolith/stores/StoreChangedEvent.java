package com.fulfilment.application.monolith.stores;

/** Immutable snapshot of a Store change, to be propagated to the legacy system after commit. */
public record StoreChangedEvent(Type type, String name, int quantityProductsInStock) {

  public enum Type {
    CREATED,
    UPDATED
  }

  public static StoreChangedEvent of(Type type, Store store) {
    return new StoreChangedEvent(type, store.name, store.quantityProductsInStock);
  }

  public Store toStore() {
    Store s = new Store(name);
    s.quantityProductsInStock = quantityProductsInStock;
    return s;
  }
}

