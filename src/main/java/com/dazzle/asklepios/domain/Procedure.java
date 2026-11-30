package com.dazzle.asklepios.domain;

import com.dazzle.asklepios.domain.converter.RelatedSurfaceListConverter;
import com.dazzle.asklepios.domain.enumeration.Currency;
import com.dazzle.asklepios.domain.enumeration.ProcedureCategory;
import jakarta.persistence.Column;
import jakarta.persistence.Convert;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import jakarta.validation.constraints.NotNull;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.io.Serial;
import java.io.Serializable;
import java.math.BigDecimal;
import java.util.List;

@Entity
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
@Table(name = "procedure")
public class Procedure extends AbstractAuditingEntity<Long> implements Serializable {

    @Serial
    private static final long serialVersionUID = 1L;

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @NotNull
    @Column(nullable = false, length = 255)
    private String name;

    @NotNull
    @Column(nullable = false, length = 255)
    private String code;

    @NotNull
    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private Currency currency;

    @NotNull
    @Column(nullable = false, precision = 19, scale = 2)
    private BigDecimal price;

    @NotNull
    @Enumerated(EnumType.STRING)
    @Column(name = "category_type", nullable = false, length = 255)
    private ProcedureCategory categoryType;

    @NotNull
    @Column(name = "is_appointable", nullable = false)
    private Boolean isAppointable;



    @Column(name = "indications", columnDefinition = "text")
    private String indications;


    @Column(name = "contraindications", columnDefinition = "text")
    private String contraindications;


    @Column(name = "preparation_instructions", columnDefinition = "text")
    private String preparationInstructions;

    @Column(name = "recovery_notes", columnDefinition = "text")
    private String recoveryNotes;

    @Convert(converter = RelatedSurfaceListConverter.class)
    @Column(name = "related_surfaces", length = 255)
    private List<String> relatedSurfaces;

    /** Dental procedures only: true when the procedure is for the whole mouth, not for chosen teeth. */
    @NotNull
    @Column(name = "applies_to_all_teeth", nullable = false)
    @Builder.Default
    private Boolean appliesToAllTeeth = false;

    @NotNull
    @Column(name = "is_active", nullable = false)
    private Boolean isActive;

    @ManyToOne(optional = false, fetch = FetchType.LAZY)
    @JoinColumn(name = "facility_id", nullable = false)
    private Facility facility;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "billing_rule_id")
    private BillingRule billingRule;
}
