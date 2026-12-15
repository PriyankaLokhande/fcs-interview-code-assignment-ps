package com.fulfilment.application.monolith.warehouses.domain.usecases;

import com.fulfilment.application.monolith.warehouses.domain.exceptions.WarehouseValidationException;
import com.fulfilment.application.monolith.warehouses.domain.models.Location;
import com.fulfilment.application.monolith.warehouses.domain.models.Warehouse;
import com.fulfilment.application.monolith.warehouses.domain.ports.CreateWarehouseOperation;
import com.fulfilment.application.monolith.warehouses.domain.ports.LocationResolver;
import com.fulfilment.application.monolith.warehouses.domain.ports.WarehouseStore;
import jakarta.enterprise.context.ApplicationScoped;
import java.time.LocalDateTime;
import java.util.List;

@ApplicationScoped
public class CreateWarehouseUseCase implements CreateWarehouseOperation {

  private final WarehouseStore warehouseStore;
  private final LocationResolver locationResolver;

  public CreateWarehouseUseCase(WarehouseStore warehouseStore, LocationResolver locationResolver) {
    this.warehouseStore = warehouseStore;
    this.locationResolver = locationResolver;
  }

  @Override
  public void create(Warehouse warehouse) {
    if (warehouse == null
        || warehouse.businessUnitCode == null
        || warehouse.businessUnitCode.isBlank()) {
      throw new WarehouseValidationException("Business unit code is required.");
    }
    if (warehouse.location == null) {
      throw new WarehouseValidationException("Location is required.");
    }
    if (warehouse.capacity == null || warehouse.capacity <= 0) {
      throw new WarehouseValidationException("Capacity must be greater than zero.");
    }
    if (warehouse.stock == null || warehouse.stock < 0) {
      throw new WarehouseValidationException("Stock must be zero or greater.");
    }

    // 1. business unit code must be unique among active warehouses
    if (warehouseStore.findByBusinessUnitCode(warehouse.businessUnitCode) != null) {
      throw new WarehouseValidationException(
          "Warehouse with business unit code " + warehouse.businessUnitCode + " already exists.");
    }

    // 2. location must exist
    Location location = locationResolver.resolveByIdentifier(warehouse.location);
    if (location == null) {
      throw new WarehouseValidationException("Location " + warehouse.location + " is not valid.");
    }

    // 3. max number of warehouses at the location
    List<Warehouse> atLocation =
        warehouseStore.getAll().stream()
            .filter(w -> w.archivedAt == null && warehouse.location.equals(w.location))
            .toList();
    if (atLocation.size() >= location.maxNumberOfWarehouses) {
      throw new WarehouseValidationException(
          "Maximum number of warehouses reached for location " + warehouse.location + ".");
    }

    // 4. capacity vs location max capacity, and stock vs capacity
    int used = atLocation.stream().mapToInt(w -> w.capacity).sum();
    if (used + warehouse.capacity > location.maxCapacity) {
      throw new WarehouseValidationException(
          "Capacity exceeds the maximum capacity of location " + warehouse.location + ".");
    }
    if (warehouse.stock > warehouse.capacity) {
      throw new WarehouseValidationException("Warehouse capacity cannot hold the informed stock.");
    }

    warehouse.createdAt = LocalDateTime.now();
    warehouse.archivedAt = null;
    warehouseStore.create(warehouse);
  }
}

