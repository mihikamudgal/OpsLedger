package com.opsledger.opsledger.repo;

import com.opsledger.opsledger.entity.Refund;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.math.BigDecimal;
import java.util.List;
import java.util.Optional;

public interface RefundRepository
        extends JpaRepository<Refund, String> {

    List<Refund> findByOrder_Id(String orderId);

    @Query("""
    SELECT r
    FROM Refund r
    JOIN FETCH r.order
    WHERE r.idempotencyKey = :idempotencyKey
    """)
    Optional<Refund> findByIdempotencyKey(
            @Param("idempotencyKey") String idempotencyKey
    );

    @Query("""
        SELECT COALESCE(SUM(r.amount), 0)
        FROM Refund r
        WHERE r.order.id = :orderId
        """)
    BigDecimal getTotalRefunded(
            @Param("orderId") String orderId
    );
}