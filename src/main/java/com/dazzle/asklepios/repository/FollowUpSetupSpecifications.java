package com.dazzle.asklepios.repository;

import com.dazzle.asklepios.domain.FollowUpSetup;
import com.dazzle.asklepios.domain.enumeration.biling.BillingType;
import jakarta.persistence.criteria.Predicate;
import org.springframework.data.jpa.domain.Specification;

import java.util.ArrayList;
import java.util.List;

public final class FollowUpSetupSpecifications {

    private FollowUpSetupSpecifications() {}

    /** Every argument is optional; the ones given are combined with AND. */
    public static Specification<FollowUpSetup> search(
            BillingType billingType,
            Long payorId,
            Long departmentId,
            Long serviceId,
            Integer periodDays,
            Boolean isActive
    ) {
        return (root, query, cb) -> {
            List<Predicate> predicates = new ArrayList<>();
            if (billingType != null) {
                predicates.add(cb.equal(root.get("billingType"), billingType));
            }
            if (payorId != null) {
                predicates.add(cb.equal(root.get("payorId"), payorId));
            }
            if (departmentId != null) {
                predicates.add(cb.equal(root.get("departmentId"), departmentId));
            }
            if (serviceId != null) {
                predicates.add(cb.equal(root.get("serviceId"), serviceId));
            }
            if (periodDays != null) {
                predicates.add(cb.equal(root.get("periodDays"), periodDays));
            }
            if (isActive != null) {
                predicates.add(cb.equal(root.get("isActive"), isActive));
            }
            return cb.and(predicates.toArray(Predicate[]::new));
        };
    }
}
