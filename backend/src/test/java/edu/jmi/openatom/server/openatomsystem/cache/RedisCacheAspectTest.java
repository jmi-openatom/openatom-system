package edu.jmi.openatom.server.openatomsystem.cache;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

import com.fasterxml.jackson.databind.ObjectMapper;
import java.time.Duration;
import java.util.Collection;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.Executors;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.aop.aspectj.annotation.AspectJProxyFactory;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.ValueOperations;
import org.springframework.transaction.support.TransactionSynchronizationManager;

class RedisCacheAspectTest {
  private final Map<String, String> store = new ConcurrentHashMap<>();
  private final AtomicInteger loads = new AtomicInteger();
  private Lookup lookup;

  static class Lookup {
    private final AtomicInteger loads;
    Lookup(AtomicInteger loads) { this.loads = loads; }

    @RedisCached(cacheName = "auth", scope = "#p0", key = "'roles:' + #p0")
    public Integer load(int userId) { return loads.incrementAndGet(); }

    @RedisCacheEvict(cacheNames = "auth", scope = "#p0")
    public void update(int userId) {}

    @RedisCacheEvict(cacheNames = "auth")
    public void reset() {}
  }

  @BeforeEach
  @SuppressWarnings("unchecked")
  void setup() {
    var redis = mock(StringRedisTemplate.class);
    ValueOperations<String, String> ops = mock(ValueOperations.class);
    when(redis.opsForValue()).thenReturn(ops);
    when(ops.multiGet(anyCollection())).thenAnswer(invocation ->
        invocation.<Collection<String>>getArgument(0).stream().map(store::get).toList());
    when(ops.get(anyString())).thenAnswer(invocation -> store.get(invocation.getArgument(0)));
    when(ops.setIfAbsent(anyString(), anyString(), any(Duration.class))).thenAnswer(invocation ->
        store.putIfAbsent(invocation.getArgument(0), invocation.getArgument(1)) == null);
    doAnswer(invocation -> {
      store.put(invocation.getArgument(0), invocation.getArgument(1));
      return null;
    }).when(ops).set(anyString(), anyString(), any(Duration.class));
    var factory = new AspectJProxyFactory(new Lookup(loads));
    factory.addAspect(new RedisCacheAspect(redis, new ObjectMapper(), new RedisCacheProperties()));
    lookup = factory.getProxy();
  }

  @Test
  void rotationOnlyInvalidatesOneUserUntilDomainIsReset() {
    assertEquals(1, lookup.load(7));
    assertEquals(2, lookup.load(8));
    lookup.update(7);
    assertEquals(3, lookup.load(7));
    assertEquals(2, lookup.load(8));
    lookup.reset();
    assertEquals(4, lookup.load(8));
    store.remove("openatom:cache:version:auth:8");
    assertEquals(5, lookup.load(8));
  }

  @Test
  void waitForCommitBeforeRotating() {
    assertEquals(1, lookup.load(7));
    TransactionSynchronizationManager.initSynchronization();
    try {
      lookup.update(7);
      assertEquals(1, lookup.load(7));
      TransactionSynchronizationManager.getSynchronizations().forEach(sync -> sync.afterCommit());
      assertEquals(2, lookup.load(7));
    } finally {
      TransactionSynchronizationManager.clearSynchronization();
    }
  }

  @Test
  void concurrentMissesShareOneLoad() throws Exception {
    try (var pool = Executors.newFixedThreadPool(8)) {
      var futures = pool.invokeAll(java.util.Collections.nCopies(20, () -> lookup.load(1)));
      for (var future : futures) assertEquals(Integer.valueOf(1), future.get());
    }
    assertEquals(1, loads.get());
  }
}
