package com.teamon5.livepick.order.application.client;

import com.teamon5.livepick.order.application.client.dto.ProductInfo;
import com.teamon5.livepick.order.application.client.dto.ProductOptionRef;
import java.util.List;

public interface ProductClient {

  // 찾지 못한 상품·옵션은 결과에서 빠진다. 요청 순서는 보장하지 않는다.
  List<ProductInfo> getProducts(List<ProductOptionRef> refs);
}
