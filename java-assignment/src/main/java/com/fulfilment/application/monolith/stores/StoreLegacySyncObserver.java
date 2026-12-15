package com.fulfilment.application.monolith.stores;

import jakarta.enterprise.context.ApplicationScoped;
import jakarta.enterprise.event.Observes;
import jakarta.enterprise.event.TransactionPhase;
import jakarta.inject.Inject;

/** Calls the legacy system only after the DB transaction has been successfully committed. */
@ApplicationScoped
public class StoreLegacySyncObserver {

  @Inject LegacyStoreManagerGateway legacyStoreManagerGateway;

  void onStoreChanged(@Observes(during = TransactionPhase.AFTER_SUCCESS) StoreChangedEvent event) {
    switch (event.type()) {
      case CREATED -> legacyStoreManagerGateway.createStoreOnLegacySystem(event.toStore());
      case UPDATED -> legacyStoreManagerGateway.updateStoreOnLegacySystem(event.toStore());
    }
  }
}

