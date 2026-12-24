package com.example.order_service.entity;

import jakarta.persistence.CascadeType;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.OneToMany;
import jakarta.persistence.OrderBy;
import jakarta.persistence.PrePersist;
import jakarta.persistence.PreUpdate;
import jakarta.persistence.Table;
import jakarta.persistence.Version;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import lombok.Getter;
import lombok.Setter;

@Entity
@Table(name = "customer_orders")
@Getter
@Setter
public class CustomerOrder {
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    /**
     * Refuses a write based on an outdated copy. Without it, a customer editing an order at the very moment its
     * payment arrives could end up with the new items confirmed against the old, smaller payment.
     */
    @Version
    @Column(nullable = false)
    private long version;

    @Column(name = "owner_email", nullable = false, length = 320)
    private String ownerEmail;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private OrderStatus status;

    @Column(name = "total_amount", nullable = false, precision = 12, scale = 2)
    private BigDecimal totalAmount;

    @Column(name = "payment_intent_id", length = 100)
    private String paymentIntentId;

    @Column(name = "payment_record_id")
    private Long paymentRecordId;

    @Column(name = "payment_attempt_key", length = 128)
    private String paymentAttemptKey;

    @Column(name = "payment_client_secret", length = 255)
    private String paymentClientSecret;

    @OneToMany(mappedBy = "order", cascade = CascadeType.ALL, orphanRemoval = true)
    private List<OrderItem> items = new ArrayList<>();

    @OneToMany(mappedBy = "order", cascade = CascadeType.ALL, orphanRemoval = true)
    @OrderBy("changedAt ASC, id ASC")
    private List<OrderStatusHistory> history = new ArrayList<>();

    @Column(name = "customer_name", length = 150)
    private String customerName;

    @Column(name = "ship_name", length = 150) private String shipName;
    @Column(name = "ship_phone", length = 30) private String shipPhone;
    @Column(name = "ship_line1", length = 200) private String shipLine1;
    @Column(name = "ship_line2", length = 200) private String shipLine2;
    @Column(name = "ship_city", length = 100) private String shipCity;
    @Column(name = "ship_state", length = 100) private String shipState;
    @Column(name = "ship_postal_code", length = 12) private String shipPostalCode;
    @Column(name = "ship_country", length = 2) private String shipCountry;

    /** Payment data below is denormalised from payment-service events so admin views need no extra calls. */
    @Enumerated(EnumType.STRING)
    @Column(name = "payment_method", nullable = false, length = 20)
    private PaymentMethod paymentMethod = PaymentMethod.UNKNOWN;

    @Column(name = "payment_status", length = 20) private String paymentStatus;
    @Column(name = "payment_provider", length = 20) private String paymentProvider;
    @Column(name = "paid_at") private Instant paidAt;
    @Column(name = "refund_status", nullable = false, length = 20) private String refundStatus = "NONE";
    @Column(name = "refund_amount", precision = 12, scale = 2) private BigDecimal refundAmount;
    @Column(name = "refunded_at") private Instant refundedAt;

    @Column(name = "subtotal_amount", nullable = false, precision = 12, scale = 2)
    private BigDecimal subtotalAmount = BigDecimal.ZERO;
    @Column(name = "discount_amount", nullable = false, precision = 12, scale = 2)
    private BigDecimal discountAmount = BigDecimal.ZERO;
    @Column(name = "tax_amount", nullable = false, precision = 12, scale = 2)
    private BigDecimal taxAmount = BigDecimal.ZERO;
    @Column(name = "shipping_amount", nullable = false, precision = 12, scale = 2)
    private BigDecimal shippingAmount = BigDecimal.ZERO;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    /** Appends a timeline entry; call it whenever {@link #status} changes. */
    public void recordStatus(OrderStatus from, OrderStatus to, String actor, String note) {
        OrderStatusHistory entry = new OrderStatusHistory();
        entry.setOrder(this);
        entry.setFromStatus(from);
        entry.setToStatus(to);
        entry.setChangedAt(Instant.now());
        entry.setChangedBy(actor == null || actor.isBlank() ? "system" : actor);
        entry.setNote(note);
        history.add(entry);
    }

    public void addItem(OrderItem item) {
        items.add(item);
        item.setOrder(this);
    }

    @PrePersist
    void onCreate() {
        Instant now = Instant.now();
        createdAt = now;
        updatedAt = now;
    }

    @PreUpdate
    void onUpdate() {
        updatedAt = Instant.now();
    }
}
