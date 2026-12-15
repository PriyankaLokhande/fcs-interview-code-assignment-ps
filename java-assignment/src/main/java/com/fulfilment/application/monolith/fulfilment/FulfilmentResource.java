package com.fulfilment.application.monolith.fulfilment;

import com.fulfilment.application.monolith.products.ProductRepository;
import com.fulfilment.application.monolith.stores.Store;
import com.fulfilment.application.monolith.warehouses.adapters.database.WarehouseRepository;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;
import jakarta.transaction.Transactional;
import jakarta.ws.rs.Consumes;
import jakarta.ws.rs.DELETE;
import jakarta.ws.rs.GET;
import jakarta.ws.rs.POST;
import jakarta.ws.rs.Path;
import jakarta.ws.rs.Produces;
import jakarta.ws.rs.WebApplicationException;
import jakarta.ws.rs.core.Response;
import java.util.List;

/**
 * Associates Warehouses as fulfilment units of Products for Stores.
 *
 * <ul>
 *   <li>a Product can be fulfilled by max 2 Warehouses per Store
 *   <li>a Store can be fulfilled by max 3 Warehouses
 *   <li>a Warehouse can store max 5 types of Products
 * </ul>
 */
@Path("fulfilment")
@ApplicationScoped
@Produces("application/json")
@Consumes("application/json")
public class FulfilmentResource {

  static final int MAX_WAREHOUSES_PER_PRODUCT_PER_STORE = 2;
  static final int MAX_WAREHOUSES_PER_STORE = 3;
  static final int MAX_PRODUCTS_PER_WAREHOUSE = 5;

  @Inject WarehouseRepository warehouseRepository;
  @Inject ProductRepository productRepository;

  @GET
  @Path("store/{storeId}")
  public List<FulfilmentAssociation> listByStore(Long storeId) {
    return FulfilmentAssociation.list("storeId", storeId);
  }

  @POST
  @Transactional
  public Response create(FulfilmentAssociation request) {
    if (request == null
        || request.storeId == null
        || request.productId == null
        || request.warehouseBusinessUnitCode == null) {
      throw new WebApplicationException(
          "storeId, productId and warehouseBusinessUnitCode are required.", 400);
    }
    if (Store.findById(request.storeId) == null) {
      throw new WebApplicationException("Store " + request.storeId + " does not exist.", 404);
    }
    if (productRepository.findById(request.productId) == null) {
      throw new WebApplicationException("Product " + request.productId + " does not exist.", 404);
    }
    if (warehouseRepository.findByBusinessUnitCode(request.warehouseBusinessUnitCode) == null) {
      throw new WebApplicationException(
          "Active warehouse " + request.warehouseBusinessUnitCode + " does not exist.", 404);
    }

    List<FulfilmentAssociation> forStore =
        FulfilmentAssociation.list("storeId", request.storeId);
    boolean exists =
        forStore.stream()
            .anyMatch(
                a ->
                    a.productId.equals(request.productId)
                        && a.warehouseBusinessUnitCode.equals(request.warehouseBusinessUnitCode));
    if (exists) {
      throw new WebApplicationException("Association already exists.", 409);
    }

    // 1. max 2 warehouses per product per store
    long warehousesForProduct =
        forStore.stream().filter(a -> a.productId.equals(request.productId)).count();
    if (warehousesForProduct >= MAX_WAREHOUSES_PER_PRODUCT_PER_STORE) {
      throw new WebApplicationException(
          "Product already fulfilled by " + MAX_WAREHOUSES_PER_PRODUCT_PER_STORE
              + " warehouses for this store.",
          400);
    }

    // 2. max 3 distinct warehouses per store
    var storeWarehouses =
        forStore.stream().map(a -> a.warehouseBusinessUnitCode).distinct().toList();
    if (!storeWarehouses.contains(request.warehouseBusinessUnitCode)
        && storeWarehouses.size() >= MAX_WAREHOUSES_PER_STORE) {
      throw new WebApplicationException(
          "Store already fulfilled by " + MAX_WAREHOUSES_PER_STORE + " warehouses.", 400);
    }

    // 3. max 5 distinct product types per warehouse
    var warehouseProducts =
        FulfilmentAssociation.<FulfilmentAssociation>list(
                "warehouseBusinessUnitCode", request.warehouseBusinessUnitCode)
            .stream()
            .map(a -> a.productId)
            .distinct()
            .toList();
    if (!warehouseProducts.contains(request.productId)
        && warehouseProducts.size() >= MAX_PRODUCTS_PER_WAREHOUSE) {
      throw new WebApplicationException(
          "Warehouse already stores " + MAX_PRODUCTS_PER_WAREHOUSE + " product types.", 400);
    }

    FulfilmentAssociation entity = new FulfilmentAssociation();
    entity.storeId = request.storeId;
    entity.productId = request.productId;
    entity.warehouseBusinessUnitCode = request.warehouseBusinessUnitCode;
    entity.persist();
    return Response.status(201).entity(entity).build();
  }

  @DELETE
  @Path("{id}")
  @Transactional
  public Response delete(Long id) {
    FulfilmentAssociation entity = FulfilmentAssociation.findById(id);
    if (entity == null) {
      throw new WebApplicationException("Association " + id + " does not exist.", 404);
    }
    entity.delete();
    return Response.status(204).build();
  }
}

