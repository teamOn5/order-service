package com.teamon5.livepick.order.domain.model;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.msa.common.core.error.BusinessException;
import com.teamon5.livepick.order.domain.enums.PurchaseChannel;
import com.teamon5.livepick.order.domain.exception.OrderErrorCode;
import java.util.UUID;
import java.util.stream.Stream;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;

class PurchaseSourceTest {

  private static final UUID CONTENT_UUID = UUID.randomUUID();

  @Test
  void 상품_페이지_구매는_콘텐츠_정보_없이_만든다() {
    PurchaseSource source = PurchaseSource.productPage();

    assertThat(source.channel()).isEqualTo(PurchaseChannel.PRODUCT_PAGE);
    assertThat(source.contentUuid()).isNull();
    assertThat(source.contentTitle()).isNull();
  }

  @ParameterizedTest
  @MethodSource("contentChannels")
  void 라이브와_숏폼_구매는_콘텐츠_ID와_선택적인_제목을_기록한다(PurchaseChannel channel,
      String title) {
    PurchaseSource source = new PurchaseSource(channel, CONTENT_UUID, title);

    assertThat(source.contentUuid()).isEqualTo(CONTENT_UUID);
    assertThat(source.contentTitle()).isEqualTo(title);
  }

  @ParameterizedTest
  @MethodSource("invalidSources")
  void 구매_경로와_콘텐츠_정보가_맞지_않으면_예외가_발생한다(PurchaseChannel channel,
      UUID contentUuid, String title) {
    assertThatThrownBy(() -> new PurchaseSource(channel, contentUuid, title))
        .isInstanceOf(BusinessException.class)
        .extracting("errorCode")
        .isEqualTo(OrderErrorCode.INVALID_PURCHASE_SOURCE);
  }

  static Stream<Arguments> contentChannels() {
    return Stream.of(
        Arguments.of(PurchaseChannel.LIVE, "오늘의 특가 라이브"),
        Arguments.of(PurchaseChannel.SHORTFORM, null));
  }

  static Stream<Arguments> invalidSources() {
    return Stream.of(
        Arguments.of(null, null, null),
        Arguments.of(PurchaseChannel.LIVE, null, "제목"),
        Arguments.of(PurchaseChannel.SHORTFORM, null, null),
        Arguments.of(PurchaseChannel.PRODUCT_PAGE, CONTENT_UUID, null),
        Arguments.of(PurchaseChannel.PRODUCT_PAGE, null, "제목"),
        Arguments.of(PurchaseChannel.LIVE, CONTENT_UUID, " "),
        Arguments.of(PurchaseChannel.LIVE, CONTENT_UUID, "가".repeat(101)));
  }
}
