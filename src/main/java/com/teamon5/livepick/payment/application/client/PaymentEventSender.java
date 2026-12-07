package com.teamon5.livepick.payment.application.client;

public interface PaymentEventSender {

  // 브로커가 받았다고 확인할 때까지 기다린다. 받지 못하면 예외를 던진다.
  void send(String topic, String key, String payload);
}
