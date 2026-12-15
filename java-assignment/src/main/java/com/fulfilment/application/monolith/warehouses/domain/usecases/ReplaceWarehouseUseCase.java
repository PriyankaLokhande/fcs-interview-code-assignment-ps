package com.fulfilment.application.monolith.warehouses.domain.usecases;

import com.fulfilment.application.monolith.warehouses.domain.exceptions.WarehouseNotFoundException;
import com.fulfilment.application.monolith.warehouses.domain.exceptions.WarehouseValidationException;
import com.fulfilment.application.monolith.warehouses.domain.models.Location;
import com.fulfilment.application.monolith.warehouses.domain.models.Warehouse;
import com.fulfilment.application.monolith.warehouses.domain.ports.LocationResolver;
import com.fulfilment.application.monolith.warehouses.domain.ports.ReplaceWarehouseOperation;
import com.fulfilment.application.monolith.warehouses.domain.ports.WarehouseStore;
import jakarta.enterprise.context.ApplicationScoped;
import java.time.LocalDateTime;
import java.util.List;

@ApplicationScoped
public class ReplaceWarehouseUseCase implements ReplaceWarehouseOperation {

  private final WarehouseStore warehouseStore;
  private final LocationResolver locationResolver;

  public ReplaceWarehouseUseCase(WarehouseStore warehouseStore, LocationResolver locationResolver) {
    this.warehouseStore = warehouseStore;
    this.locationResolver = locationResolver;
  }

  @Override
  public void replace(Warehouse newWarehouse) {
    if (newWarehouse == null || newWarehouse.businessUnitCode == null) {
      throw new WarehouseValidationException("Business unit code is required.");
    }
    if (newWarehouse.location == null
        || newWarehouse.capacity == null
        || newWarehouse.capacity <= 0
        || newWarehouse.stock == null
        || newWarehouse.stock < 0) {
      throw new WarehouseValidationException(
          "Location, capacity (>0) and stock (>=0) are required.");
    }

    Warehouse current = warehouseStore.findByBusinessUnitCode(newWarehouse.businessUnitCode);
    if (current == null) {
      throw new WarehouseNotFoundException(
          "No active warehouse with business unit code " + newWarehouse.businessUnitCode + ".");
    }

    Location location = locationResolver.resolveByIdentifier(newWarehouse.location);
    if (location == null) {
      throw new WarehouseValidationException(
          "Location " + newWarehouse.location + " is not valid.");
    }

    // stock matching
    if (!current.stock.equals(newWarehouse.stock)) {
      throw new WarehouseValidationException(
          "Stock of the new warehouse must match the stock of the replaced warehouse.");
    }
    // capacity accommodation
    if (newWarehouse.capacity < current.stock) {
      throw new WarehouseValidationException(
          "New warehouse capacity cannot accommodate the stock of the replaced warehouse.");
    }

    // location limits, ignoring the warehouse being replaced
    List<Warehouse> others =
        warehouseStore.getAll().stream()
            .filter(
                w ->
                    w.archivedAt == null
                        && newWarehouse.location.equals(w.location)
                        && !w.businessUnitCode.equals(current.businessUnitCode))
            .toList();
    if (others.size() >= location.maxNumberOfWarehouses) {
      throw new WarehouseValidationException(
          "Maximum number of warehouses reached for location " + newWarehouse.location + ".");
    }
    int used = others.stream().mapToInt(w -> w.capacity).sum();
    if (used + newWarehouse.capacity > location.maxCapacity) {
      throw new WarehouseValidationException(
          "Capacity exceeds the maximum capacity of location " + newWarehouse.location + ".");
    }

    // archive the old one, then create the new one taking its place
    current.archivedAt = LocalDateTime.now();
    warehouseStore.update(current);

    newWarehouse.createdAt = LocalDateTime.now();
    newWarehouse.archivedAt = null;
    warehouseStore.create(newWarehouse);
  }
}

