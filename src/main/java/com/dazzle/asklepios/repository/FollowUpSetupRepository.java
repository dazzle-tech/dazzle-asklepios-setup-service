package com.dazzle.asklepios.repository;

import com.dazzle.asklepios.domain.FollowUpSetup;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.stereotype.Repository;

@Repository
public interface FollowUpSetupRepository
        extends JpaRepository<FollowUpSetup, Long>, JpaSpecificationExecutor<FollowUpSetup> {
}
