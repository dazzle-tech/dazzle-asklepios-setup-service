package com.dazzle.asklepios.web.rest;

import com.dazzle.asklepios.domain.enumeration.FollowUpRuleType;
import com.dazzle.asklepios.domain.enumeration.biling.BillingType;
import com.dazzle.asklepios.service.FollowUpSetupService;
import com.dazzle.asklepios.web.rest.Helper.PaginationUtil;
import com.dazzle.asklepios.web.rest.vm.followup.FollowUpRuleTypeVM;
import com.dazzle.asklepios.web.rest.vm.followup.FollowUpSetupResponseVM;
import com.dazzle.asklepios.web.rest.vm.followup.FollowUpSetupSaveVM;
import jakarta.validation.Valid;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springdoc.core.annotations.ParameterObject;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.servlet.support.ServletUriComponentsBuilder;

import java.net.URI;
import java.util.Arrays;
import java.util.List;

/**
 * Follow up rules: who pays (cash / insurance payor), period in days, department (or all),
 * optional service with its discount, and how many follow ups are allowed.
 */
@RestController
@RequestMapping("/api/setup/follow-up-setup")
public class FollowUpSetupController {

    private static final Logger LOG = LoggerFactory.getLogger(FollowUpSetupController.class);

    private final FollowUpSetupService service;

    public FollowUpSetupController(FollowUpSetupService service) {
        this.service = service;
    }

    /** Optional filters are combined with AND. */
    @GetMapping
    public ResponseEntity<List<FollowUpSetupResponseVM>> search(
            @RequestParam(required = false) BillingType billingType,
            @RequestParam(required = false) Long payorId,
            @RequestParam(required = false) Long departmentId,
            @RequestParam(required = false) Long serviceId,
            @RequestParam(required = false) Integer periodDays,
            @RequestParam(required = false) Boolean isActive,
            @ParameterObject Pageable pageable
    ) {
        LOG.debug("REST list FollowUpSetup pageable={}", pageable);
        Page<FollowUpSetupResponseVM> page =
                service.search(billingType, payorId, departmentId, serviceId, periodDays, isActive, pageable);
        HttpHeaders headers = PaginationUtil.generatePaginationHttpHeaders(
                ServletUriComponentsBuilder.fromCurrentRequest(), page);
        return new ResponseEntity<>(page.getContent(), headers, HttpStatus.OK);
    }

    /** Rule catalog (types, options, default, insurance only) the setup screen renders. */
    @GetMapping("/rule-types")
    public ResponseEntity<List<FollowUpRuleTypeVM>> ruleTypes() {
        return ResponseEntity.ok(Arrays.stream(FollowUpRuleType.values()).map(FollowUpRuleTypeVM::of).toList());
    }

    /**
     * Used by the patient service when a follow up visit is booked / opened.
     * 200 with the most specific active setup, or 204 when none applies (legacy follow up behaviour).
     */
    @GetMapping("/resolve")
    public ResponseEntity<FollowUpSetupResponseVM> resolve(
            @RequestParam BillingType billingType,
            @RequestParam(required = false) Long payorId,
            @RequestParam Long departmentId,
            @RequestParam(required = false) Long serviceId
    ) {
        return service.resolve(billingType, payorId, departmentId, serviceId)
                .map(ResponseEntity::ok)
                .orElseGet(() -> ResponseEntity.noContent().build());
    }

    @GetMapping("/{id}")
    public ResponseEntity<FollowUpSetupResponseVM> findOne(@PathVariable Long id) {
        return ResponseEntity.ok(service.findOne(id));
    }

    @PostMapping
    public ResponseEntity<FollowUpSetupResponseVM> create(@Valid @RequestBody FollowUpSetupSaveVM vm) {
        LOG.debug("REST create FollowUpSetup payload={}", vm);
        FollowUpSetupResponseVM saved = service.create(vm);
        return ResponseEntity.created(URI.create("/api/setup/follow-up-setup/" + saved.id())).body(saved);
    }

    @PutMapping("/{id}")
    public ResponseEntity<FollowUpSetupResponseVM> update(
            @PathVariable Long id,
            @Valid @RequestBody FollowUpSetupSaveVM vm
    ) {
        LOG.debug("REST update FollowUpSetup id={} payload={}", id, vm);
        return ResponseEntity.ok(service.update(id, vm));
    }

    @PatchMapping("/{id}/toggle-active")
    public ResponseEntity<FollowUpSetupResponseVM> toggleActive(@PathVariable Long id) {
        LOG.debug("REST toggle FollowUpSetup id={}", id);
        return ResponseEntity.ok(service.toggleActive(id));
    }
}
