package com.dazzle.asklepios.repository;

import com.dazzle.asklepios.domain.FollowUpVisitTier;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.util.Collection;
import java.util.List;

@Repository
public interface FollowUpVisitTierRepository extends JpaRepository<FollowUpVisitTier, Long> {

    List<FollowUpVisitTier> findAllByFollowUpSetupIdIn(Collection<Long> followUpSetupIds);

    /** Bulk delete runs immediately, so the replacement rows do not hit the (setup, number) unique key. */
    @Modifying(flushAutomatically = true)
    @Query("delete from FollowUpVisitTier t where t.followUpSetupId = :setupId")
    void deleteAllBySetupId(@Param("setupId") Long setupId);
}
