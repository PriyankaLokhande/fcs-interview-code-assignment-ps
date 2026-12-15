package com.fulfilment.application.monolith.warehouses.adapters.database;

import com.fulfilment.application.monolith.warehouses.domain.models.Warehouse;
import com.fulfilment.application.monolith.warehouses.domain.ports.WarehouseStore;
import io.quarkus.hibernate.orm.panache.PanacheRepository;
import jakarta.enterprise.context.ApplicationScoped;
import java.time.LocalDateTime;
import java.util.List;

@ApplicationScoped
public class WarehouseRepository implements WarehouseStore, PanacheRepository<DbWarehouse> {

  /** Returns only active (non archived) warehouses. */
  @Override
  public List<Warehouse> getAll() {
    return list("archivedAt is null").stream().map(DbWarehouse::toWarehouse).toList();
  }

  @Override
  public void create(Warehouse warehouse) {
    DbWarehouse db = new DbWarehouse();
    db.businessUnitCode = warehouse.businessUnitCode;
    db.location = warehouse.location;
    db.capacity = warehouse.capacity;
    db.stock = warehouse.stock;
    db.createdAt = warehouse.createdAt != null ? warehouse.createdAt : LocalDateTime.now();
    db.archivedAt = warehouse.archivedAt;
    persist(db);
    warehouse.id = db.id;
  }

  /** Updates the active record having the same business unit code. */
  @Override
  public void update(Warehouse warehouse) {
    DbWarehouse db = findActive(warehouse.businessUnitCode);
    if (db == null) {
      throw new IllegalStateException(
          "No active warehouse with business unit code " + warehouse.businessUnitCode);
    }
    db.location = warehouse.location;
    db.capacity = warehouse.capacity;
    db.stock = warehouse.stock;
    db.archivedAt = warehouse.archivedAt;
  }

  @Override
  public void remove(Warehouse warehouse) {
    DbWarehouse db = findActive(warehouse.businessUnitCode);
    if (db != null) {
      delete(db);
    }
  }

  @Override
  public Warehouse findByBusinessUnitCode(String buCode) {
    DbWarehouse db = findActive(buCode);
    return db == null ? null : db.toWarehouse();
  }

  private DbWarehouse findActive(String buCode) {
    return find("businessUnitCode = ?1 and archivedAt is null", buCode).firstResult();
  }
}

