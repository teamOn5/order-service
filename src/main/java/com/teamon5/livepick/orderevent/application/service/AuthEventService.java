package com.teamon5.livepick.orderevent.application.service;

public interface AuthEventService {

  // 회원 탈퇴(AccountWithdrawn)만 처리하고 다른 auth 이벤트는 무시한다. 같은 이벤트는 한 번만 처리한다.
  void handle(String message);
}
