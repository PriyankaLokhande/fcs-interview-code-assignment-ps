package com.fulfilment.application.monolith.warehouses.domain.usecases;

import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.fulfilment.application.monolith.warehouses.domain.exceptions.WarehouseNotFoundException;
import com.fulfilment.application.monolith.warehouses.domain.models.Warehouse;
import com.fulfilment.application.monolith.warehouses.domain.ports.WarehouseStore;
import org.junit.jupiter.api.Test;

public class ArchiveWarehouseUseCaseTest {

  @Test
  void setsArchivedAtAndUpdates() {
    WarehouseStore store = mock(WarehouseStore.class);
    Warehouse w = new Warehouse();
    w.businessUnitCode = "MWH.001";
    when(store.findByBusinessUnitCode("MWH.001")).thenReturn(w);

    new ArchiveWarehouseUseCase(store).archive(w);

    assertNotNull(w.archivedAt);
    verify(store).update(w);
  }

  @Test
  void notFoundWhenNotActive() {
    WarehouseStore store = mock(WarehouseStore.class);
    Warehouse w = new Warehouse();
    w.businessUnitCode = "NOPE";
    assertThrows(
        WarehouseNotFoundException.class, () -> new ArchiveWarehouseUseCase(store).archive(w));
  }
}
