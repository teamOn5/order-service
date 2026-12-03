package com.teamon5.livepick.orderevent.infrastructure.mysql.repository;

import com.teamon5.livepick.orderevent.infrastructure.mysql.entity.ProcessedEventEntity;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface ProcessedEventJpaRepository extends JpaRepository<ProcessedEventEntity, UUID> {

  // 같은 event_id를 다른 트랜잭션이 처리 중이면 그 트랜잭션이 끝날 때까지 기다린 뒤 0을 돌려준다.
  @Modifying
  @Query(value = "INSERT IGNORE INTO order_processed_events (event_id, event_type, processed_at)"
      + " VALUES (:eventId, :eventType, CURRENT_TIMESTAMP(6))", nativeQuery = true)
  int insertIgnore(@Param("eventId") String eventId, @Param("eventType") String eventType);
}
