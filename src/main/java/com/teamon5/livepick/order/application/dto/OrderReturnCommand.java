package com.teamon5.livepick.order.application.dto;

import com.teamon5.livepick.order.domain.enums.PickupMethod;
import com.teamon5.livepick.order.domain.enums.ReturnReason;
import java.util.UUID;

public record OrderReturnCommand(
    UUID orderShopUuid,
    ReturnReason reason,
    String reasonDetail,
    PickupMethod pickupMethod,
    String driverMessage) {

}
