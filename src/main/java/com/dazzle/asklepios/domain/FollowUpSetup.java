package com.dazzle.asklepios.domain;

import com.dazzle.asklepios.domain.enumeration.DiscountType;
import com.dazzle.asklepios.domain.enumeration.biling.BillingType;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.EqualsAndHashCode;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.io.Serial;
import java.io.Serializable;
import java.math.BigDecimal;

/**
 * Follow-up rule: a visit within {@code periodDays} of a previous visit counts as a follow-up.
 * <ul>
 *   <li>{@code billingType} CASH or INSURANCE; INSURANCE rules belong to one payor.</li>
 *   <li>{@code departmentId} null = all departments (Laboratory and Radiology are never allowed).</li>
 *   <li>{@code serviceId} optional; the discount applies to that service only.</li>
 *   <li>{@code maxFollowUps} how many follow-ups the rule allows.</li>
 * </ul>
 */
@Entity
@Table(name = "follow_up_setup")
@Getter
@Setter
@Builder
@NoArgsConstructor
@AllArgsConstructor
@EqualsAndHashCode(callSuper = false, onlyExplicitlyIncluded = true)
public class FollowUpSetup extends AbstractAuditingEntity<Long> implements Serializable {

    @Serial
    private static final long serialVersionUID = 1L;

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @EqualsAndHashCode.Include
    private Long id;

    @Enumerated(EnumType.STRING)
    @Column(name = "billing_type", nullable = false, length = 30)
    private BillingType billingType;

    @Column(name = "payor_id")
    private Long payorId;

    @Column(name = "period_days", nullable = false)
    private Integer periodDays;

    /** null = all departments. */
    @Column(name = "department_id")
    private Long departmentId;

    @Column(name = "service_id")
    private Long serviceId;

    @Enumerated(EnumType.STRING)
    @Column(name = "discount_type", length = 30)
    private DiscountType discountType;

    @Column(name = "discount_value", precision = 19, scale = 4)
    private BigDecimal discountValue;

    @Column(name = "max_follow_ups", nullable = false)
    private Integer maxFollowUps;

    @Builder.Default
    @Column(name = "is_active", nullable = false)
    private Boolean isActive = true;
}
