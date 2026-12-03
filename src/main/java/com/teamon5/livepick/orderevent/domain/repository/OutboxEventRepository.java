package com.teamon5.livepick.orderevent.domain.repository;

import com.teamon5.livepick.orderevent.domain.model.OutboxEvent;
import java.util.Optional;
import java.util.UUID;

public interface OutboxEventRepository {

  OutboxEvent save(OutboxEvent event);

  Optional<OutboxEvent> findByEventId(UUID eventId);
}
