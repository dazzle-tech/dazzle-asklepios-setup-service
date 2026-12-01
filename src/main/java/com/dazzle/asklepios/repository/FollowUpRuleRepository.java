package com.dazzle.asklepios.repository;

import com.dazzle.asklepios.domain.FollowUpRule;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.util.Collection;
import java.util.List;

@Repository
public interface FollowUpRuleRepository extends JpaRepository<FollowUpRule, Long> {

    List<FollowUpRule> findAllByFollowUpSetupIdIn(Collection<Long> followUpSetupIds);

    /** Bulk delete runs immediately, so the replacement rows do not hit the (setup, type) unique key. */
    @Modifying(flushAutomatically = true)
    @Query("delete from FollowUpRule r where r.followUpSetupId = :setupId")
    void deleteAllBySetupId(@Param("setupId") Long setupId);
}
