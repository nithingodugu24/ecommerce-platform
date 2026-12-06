package com.nithingodugu.ecommerce.productservice.outbox.repository;

import com.nithingodugu.ecommerce.productservice.outbox.entity.OutboxEvent;
import com.nithingodugu.ecommerce.productservice.outbox.entity.OutboxStatus;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;

@Repository
public interface OutboxEventRepository extends JpaRepository<OutboxEvent, Long> {

    @Query(
            value = """
                    select * from outbox_events
                    where status in ('PENDING', 'PROCESSING')
                      and (next_attempt_at is null or next_attempt_at <= now())
                    order by id
                    limit 1
                    for update skip locked
                    """,
            nativeQuery = true
    )
    Optional<OutboxEvent> claimNext();

    List<OutboxEvent> findTop100ByStatusOrderByCreatedAtDesc(OutboxStatus status);
}
