package com.teamon5.livepick.order.application.client.dto;

import java.util.UUID;

// 옵션이 없는 상품이면 optionCombinationUuid가 null이다.
public record ProductOptionRef(UUID productUuid, UUID optionCombinationUuid) {
}
