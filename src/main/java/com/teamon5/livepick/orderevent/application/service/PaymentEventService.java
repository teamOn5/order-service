package com.teamon5.livepick.orderevent.application.service;

public interface PaymentEventService {

  // payment.events 메시지 하나를 한 트랜잭션에서 처리한다. 이미 처리한 이벤트와 모르는 eventType은 건너뛴다.
  // 다시 처리해도 같은 결과인 형식 오류는 BusinessException, 그 밖의 실패는 다른 예외를 던진다.
  void handle(String message);
}
