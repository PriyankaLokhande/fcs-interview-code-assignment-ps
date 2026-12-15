package com.fulfilment.application.monolith.warehouses.domain.usecases;

import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.fulfilment.application.monolith.location.LocationGateway;
import com.fulfilment.application.monolith.warehouses.domain.exceptions.WarehouseValidationException;
import com.fulfilment.application.monolith.warehouses.domain.models.Warehouse;
import com.fulfilment.application.monolith.warehouses.domain.ports.WarehouseStore;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

public class CreateWarehouseUseCaseTest {

  private WarehouseStore store;
  private CreateWarehouseUseCase useCase;

  @BeforeEach
  void setUp() {
    store = mock(WarehouseStore.class);
    when(store.getAll()).thenReturn(List.of());
    useCase = new CreateWarehouseUseCase(store, new LocationGateway());
  }

  private Warehouse warehouse(String code, String location, int capacity, int stock) {
    Warehouse w = new Warehouse();
    w.businessUnitCode = code;
    w.location = location;
    w.capacity = capacity;
    w.stock = stock;
    return w;
  }

  @Test
  void createsWhenAllRulesPass() {
    Warehouse w = warehouse("NEW.1", "AMSTERDAM-001", 50, 10);
    useCase.create(w);
    verify(store).create(w);
    assertNotNull(w.createdAt);
  }

  @Test
  void rejectsDuplicateBusinessUnitCode() {
    when(store.findByBusinessUnitCode("DUP")).thenReturn(new Warehouse());
    assertThrows(
        WarehouseValidationException.class,
        () -> useCase.create(warehouse("DUP", "AMSTERDAM-001", 50, 10)));
    verify(store, never()).create(any());
  }

  @Test
  void rejectsUnknownLocation() {
    assertThrows(
        WarehouseValidationException.class,
        () -> useCase.create(warehouse("X", "NOWHERE-1", 10, 1)));
  }

  @Test
  void rejectsWhenMaxWarehousesAtLocationReached() {
    Warehouse existing = warehouse("OLD", "ZWOLLE-001", 10, 1);
    when(store.getAll()).thenReturn(List.of(existing));
    assertThrows(
        WarehouseValidationException.class,
        () -> useCase.create(warehouse("X", "ZWOLLE-001", 10, 1)));
  }

  @Test
  void rejectsCapacityAboveLocationMax() {
    assertThrows(
        WarehouseValidationException.class,
        () -> useCase.create(warehouse("X", "ZWOLLE-001", 41, 1)));
  }

  @Test
  void rejectsStockAboveCapacity() {
    assertThrows(
        WarehouseValidationException.class,
        () -> useCase.create(warehouse("X", "AMSTERDAM-001", 10, 11)));
  }
}
