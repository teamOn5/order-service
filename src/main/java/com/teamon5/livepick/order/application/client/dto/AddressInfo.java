package com.teamon5.livepick.order.application.client.dto;

import java.util.UUID;

public record AddressInfo(UUID addressUuid, String addressAlias, String receiverName,
    String receiverPhone, String zipCode, String address, String addressDetail) {
}
