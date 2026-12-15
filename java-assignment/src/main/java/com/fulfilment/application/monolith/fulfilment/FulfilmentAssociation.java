package com.fulfilment.application.monolith.fulfilment;

import io.quarkus.hibernate.orm.panache.PanacheEntity;
import jakarta.persistence.Entity;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;

/** Warehouse (by business unit code) fulfils a Product for a Store. */
@Entity
@Table(
    name = "fulfilment_association",
    uniqueConstraints =
        @UniqueConstraint(columnNames = {"storeId", "productId", "warehouseBusinessUnitCode"}))
public class FulfilmentAssociation extends PanacheEntity {

  public Long storeId;

  public Long productId;

  public String warehouseBusinessUnitCode;

  public FulfilmentAssociation() {}
}

