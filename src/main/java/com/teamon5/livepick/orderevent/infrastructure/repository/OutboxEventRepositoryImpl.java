package com.teamon5.livepick.orderevent.infrastructure.repository;

import com.teamon5.livepick.orderevent.domain.enums.OutboxStatus;
import com.teamon5.livepick.orderevent.domain.model.OutboxEvent;
import com.teamon5.livepick.orderevent.domain.repository.OutboxEventRepository;
import com.teamon5.livepick.orderevent.infrastructure.mysql.mapper.OutboxEventEntityMapper;
import com.teamon5.livepick.orderevent.infrastructure.mysql.repository.OutboxEventJpaRepository;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Transactional;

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

  @Override
  public List<OutboxEvent> findDue(LocalDateTime now, int limit) {
    return outboxEventJpaRepository.findDue(OutboxStatus.PENDING, now, PageRequest.of(0, limit))
        .stream()
        .map(OutboxEventEntityMapper::toDomain)
        .toList();
  }

  @Override
  @Transactional
  public boolean claim(UUID eventId, LocalDateTime now, LocalDateTime leaseUntil) {
    return outboxEventJpaRepository.claim(eventId, OutboxStatus.PENDING, now, leaseUntil) == 1;
  }
}
