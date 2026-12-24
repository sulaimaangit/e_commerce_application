package com.example.order_service.repository;

import com.example.order_service.entity.CustomerOrder;
import com.example.order_service.entity.OrderStatus;
import java.math.BigDecimal;
import java.util.Optional;
import java.util.Collection;
import java.util.List;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface OrderRepository extends JpaRepository<CustomerOrder, Long>, JpaSpecificationExecutor<CustomerOrder> {
    Page<CustomerOrder> findAllByOwnerEmailOrderByCreatedAtDesc(String ownerEmail, Pageable pageable);

    @EntityGraph(attributePaths = "items")
    Optional<CustomerOrder> findWithItemsByIdAndOwnerEmail(Long id, String ownerEmail);

    @EntityGraph(attributePaths = "items")
    Optional<CustomerOrder> findWithItemsById(Long id);

    Page<CustomerOrder> findAllByOrderByCreatedAtDesc(Pageable pageable);

    @EntityGraph(attributePaths = "items")
    List<CustomerOrder> findAllWithItemsByIdIn(Collection<Long> ids);

    /** Total units per order for a page of orders: {@code [orderId, units]} rows. */
    @Query("SELECT i.order.id, SUM(i.quantity) FROM OrderItem i WHERE i.order.id IN :ids GROUP BY i.order.id")
    List<Object[]> unitCounts(@Param("ids") Collection<Long> ids);

    /** Orders that hold stock although nothing has been paid: awaiting payment, or cash on delivery not yet packed. */
    @Query("""
            SELECT COUNT(o) FROM CustomerOrder o WHERE o.ownerEmail = :owner AND o.paidAt IS NULL
            AND o.status IN (com.example.order_service.entity.OrderStatus.PENDING,
                             com.example.order_service.entity.OrderStatus.CONFIRMED)
            """)
    long countOpenUnpaid(@Param("owner") String ownerEmail);

    long countByStatusIn(Collection<OrderStatus> statuses);

    long countByStatus(OrderStatus status);

    @Query("SELECT SUM(o.totalAmount) FROM CustomerOrder o WHERE o.status IN :statuses")
    BigDecimal sumTotalAmountByStatusIn(@Param("statuses") Collection<OrderStatus> statuses);
}
