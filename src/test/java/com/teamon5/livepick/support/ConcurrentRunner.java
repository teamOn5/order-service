package com.teamon5.livepick.support;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.Callable;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;

public final class ConcurrentRunner {

  private static final long TIMEOUT_SECONDS = 30;

  private ConcurrentRunner() {
  }

  // 모든 요청을 같은 순간에 출발시키고, 요청 순서대로 실패 원인(성공이면 null)을 돌려준다.
  public static List<Throwable> run(List<? extends Callable<?>> requests) throws Exception {
    ExecutorService executor = Executors.newFixedThreadPool(requests.size());
    CountDownLatch start = new CountDownLatch(1);
    try {
      List<Future<?>> futures = new ArrayList<>();
      for (Callable<?> request : requests) {
        futures.add(executor.submit(() -> {
          start.await();
          return request.call();
        }));
      }
      start.countDown();
      List<Throwable> results = new ArrayList<>();
      for (Future<?> future : futures) {
        try {
          future.get(TIMEOUT_SECONDS, TimeUnit.SECONDS);
          results.add(null);
        } catch (ExecutionException e) {
          results.add(e.getCause());
        }
      }
      return results;
    } finally {
      executor.shutdownNow();
    }
  }
}
