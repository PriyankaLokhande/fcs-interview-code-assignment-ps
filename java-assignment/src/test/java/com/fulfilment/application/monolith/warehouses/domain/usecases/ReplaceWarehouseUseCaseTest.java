package com.fulfilment.application.monolith.warehouses.domain.usecases;

import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.fulfilment.application.monolith.location.LocationGateway;
import com.fulfilment.application.monolith.warehouses.domain.exceptions.WarehouseNotFoundException;
import com.fulfilment.application.monolith.warehouses.domain.exceptions.WarehouseValidationException;
import com.fulfilment.application.monolith.warehouses.domain.models.Warehouse;
import com.fulfilment.application.monolith.warehouses.domain.ports.WarehouseStore;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

public class ReplaceWarehouseUseCaseTest {

  private WarehouseStore store;
  private ReplaceWarehouseUseCase useCase;
  private Warehouse current;

  @BeforeEach
  void setUp() {
    store = mock(WarehouseStore.class);
    current = warehouse("MWH.023", "TILBURG-001", 30, 27);
    when(store.findByBusinessUnitCode("MWH.023")).thenReturn(current);
    when(store.getAll()).thenReturn(List.of(current));
    useCase = new ReplaceWarehouseUseCase(store, new LocationGateway());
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
  void archivesOldAndCreatesNew() {
    Warehouse replacement = warehouse("MWH.023", "TILBURG-001", 35, 27);
    useCase.replace(replacement);
    assertNotNull(current.archivedAt);
    verify(store).update(current);
    verify(store).create(replacement);
  }

  @Test
  void notFoundWhenNoActiveWarehouse() {
    assertThrows(
        WarehouseNotFoundException.class,
        () -> useCase.replace(warehouse("UNKNOWN", "TILBURG-001", 35, 27)));
  }

  @Test
  void rejectsStockMismatch() {
    assertThrows(
        WarehouseValidationException.class,
        () -> useCase.replace(warehouse("MWH.023", "TILBURG-001", 35, 20)));
    verify(store, never()).create(any());
  }

  @Test
  void rejectsCapacityTooSmallForStock() {
    // stock matches (27) but capacity 20 < 27
    assertThrows(
        WarehouseValidationException.class,
        () -> useCase.replace(warehouse("MWH.023", "TILBURG-001", 20, 27)));
  }

  @Test
  void rejectsInvalidLocation() {
    assertThrows(
        WarehouseValidationException.class,
        () -> useCase.replace(warehouse("MWH.023", "NOWHERE", 35, 27)));
  }
}
