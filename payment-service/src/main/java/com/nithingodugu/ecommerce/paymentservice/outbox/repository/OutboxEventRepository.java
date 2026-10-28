package com.nithingodugu.ecommerce.paymentservice.outbox.repository;

import com.nithingodugu.ecommerce.paymentservice.outbox.entity.OutboxEvent;
import com.nithingodugu.ecommerce.paymentservice.outbox.entity.OutboxStatus;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.stereotype.Repository;

import java.util.List;

@Repository
public interface OutboxEventRepository extends JpaRepository<OutboxEvent, Long> {

    @Query("""
SELECT o FROM OutboxEvent o
WHERE o.status = :status
AND o.retryCount < 5
ORDER BY o.createdAt ASC
LIMIT 100
            """)
    List<OutboxEvent> findTop100PendingEvents(OutboxStatus status);

    @org.springframework.data.jpa.repository.Query(value="select * from outbox_events where status in ('PENDING','PROCESSING') and (next_attempt_at is null or next_attempt_at<=now()) order by id limit 1 for update skip locked",nativeQuery=true)
    java.util.Optional<OutboxEvent> claimNext();
}
