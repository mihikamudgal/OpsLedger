package com.opsledger.opsledger.repo;

import com.opsledger.opsledger.entity.Shipment;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Optional;

public interface ShipmentRepository
        extends JpaRepository<Shipment, String> {

    Optional<Shipment> findByOrder_Id(String orderId);
}