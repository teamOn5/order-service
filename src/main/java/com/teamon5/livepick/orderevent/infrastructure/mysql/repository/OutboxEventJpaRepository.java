package com.teamon5.livepick.orderevent.infrastructure.mysql.repository;

import com.teamon5.livepick.orderevent.infrastructure.mysql.entity.OutboxEventEntity;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

public interface OutboxEventJpaRepository extends JpaRepository<OutboxEventEntity, Long> {

  Optional<OutboxEventEntity> findByEventId(UUID eventId);
}
