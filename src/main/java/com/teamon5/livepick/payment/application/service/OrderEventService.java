package com.teamon5.livepick.payment.application.service;

public interface OrderEventService {

  void handle(String message);
}
