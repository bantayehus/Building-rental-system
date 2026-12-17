package com.rentease.notification;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.UUID;

public interface NotificationRepository extends JpaRepository<Notification, UUID> {

    boolean existsByDedupeKey(String dedupeKey);

    /** {@code allOrgs} = true lists everything (system owner); otherwise only {@code orgId}'s messages. */
    @Query("select n from Notification n where (:allOrgs = true or n.orgId = :orgId) " +
           "and (:channel is null or n.channel = :channel) and (:status is null or n.status = :status) " +
           "and (:q is null or lower(n.recipient) like :q or lower(n.body) like :q or lower(coalesce(n.subject, '')) like :q)")
    Page<Notification> search(@Param("allOrgs") boolean allOrgs, @Param("orgId") UUID orgId,
                              @Param("channel") Notification.Channel channel,
                              @Param("status") Notification.DeliveryStatus status, @Param("q") String q, Pageable pageable);

    List<Notification> findByRefIdOrderByCreatedAtDesc(UUID refId);
}
