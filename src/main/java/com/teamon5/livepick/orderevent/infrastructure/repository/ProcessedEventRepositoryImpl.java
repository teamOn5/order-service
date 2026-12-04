package com.teamon5.livepick.orderevent.infrastructure.repository;

import com.teamon5.livepick.orderevent.domain.repository.ProcessedEventRepository;
import com.teamon5.livepick.orderevent.infrastructure.mysql.repository.ProcessedEventJpaRepository;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Repository;

@Repository
@RequiredArgsConstructor
public class ProcessedEventRepositoryImpl implements ProcessedEventRepository {

  private final ProcessedEventJpaRepository processedEventJpaRepository;

  @Override
  public boolean markProcessed(UUID eventId, String eventType) {
    return processedEventJpaRepository.insertIgnore(eventId.toString(), eventType) == 1;
  }
}
