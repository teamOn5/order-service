package com.teamon5.livepick.orderevent.infrastructure.repository;

import com.teamon5.livepick.orderevent.domain.model.OutboxEvent;
import com.teamon5.livepick.orderevent.domain.repository.OutboxEventRepository;
import com.teamon5.livepick.orderevent.infrastructure.mysql.mapper.OutboxEventEntityMapper;
import com.teamon5.livepick.orderevent.infrastructure.mysql.repository.OutboxEventJpaRepository;
import java.util.Optional;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Repository;

@Repository
@RequiredArgsConstructor
public class OutboxEventRepositoryImpl implements OutboxEventRepository {

  private final OutboxEventJpaRepository outboxEventJpaRepository;

  @Override
  public OutboxEvent save(OutboxEvent event) {
    return OutboxEventEntityMapper.toDomain(
        outboxEventJpaRepository.save(OutboxEventEntityMapper.toEntity(event)));
  }

  @Override
  public Optional<OutboxEvent> findByEventId(UUID eventId) {
    return outboxEventJpaRepository.findByEventId(eventId)
        .map(OutboxEventEntityMapper::toDomain);
  }
}
