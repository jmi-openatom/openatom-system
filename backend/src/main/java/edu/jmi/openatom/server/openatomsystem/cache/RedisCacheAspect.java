package edu.jmi.openatom.server.openatomsystem.cache;

import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ThreadLocalRandom;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.locks.ReentrantLock;
import org.springframework.expression.Expression;
import com.fasterxml.jackson.databind.JavaType;
import com.fasterxml.jackson.databind.ObjectMapper;
import edu.jmi.openatom.server.openatomsystem.common.Result;
import java.lang.reflect.Method;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.Duration;
import java.util.Arrays;
import java.util.HexFormat;
import java.util.List;
import java.util.Objects;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.aspectj.lang.ProceedingJoinPoint;
import org.aspectj.lang.annotation.Around;
import org.aspectj.lang.annotation.Aspect;
import org.aspectj.lang.reflect.MethodSignature;
import org.springframework.aop.support.AopUtils;
import org.springframework.core.DefaultParameterNameDiscoverer;
import org.springframework.core.ParameterNameDiscoverer;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.expression.ExpressionParser;
import org.springframework.expression.spel.standard.SpelExpressionParser;
import org.springframework.expression.spel.support.StandardEvaluationContext;
import org.springframework.stereotype.Component;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

/** Redis 注解缓存切面. */
@Slf4j
@Aspect
@Component
@RequiredArgsConstructor
public class RedisCacheAspect {
  private final StringRedisTemplate redisTemplate;
  private final ObjectMapper objectMapper;
  private final RedisCacheProperties properties;
  private final ConcurrentHashMap<String, Expression> expressions = new ConcurrentHashMap<>();
  private final ReentrantLock[] loaders = java.util.stream.Stream.generate(ReentrantLock::new)
      .limit(256).toArray(ReentrantLock[]::new);
  private final ExpressionParser expressionParser = new SpelExpressionParser();
  private final ParameterNameDiscoverer parameterNameDiscoverer = new DefaultParameterNameDiscoverer();

  @Around("@annotation(redisCached)")
  public Object cache(ProceedingJoinPoint joinPoint, RedisCached redisCached) throws Throwable {
    if (!properties.isEnabled()) {
      return joinPoint.proceed();
    }

    String scope = redisCached.scope().isBlank() ? "" : resolveKey(joinPoint, redisCached.scope());
    String key = versionedKey(redisCached.cacheName(), scope, resolveKey(joinPoint, redisCached.key()));
    if (key == null) return joinPoint.proceed();
    Method method = specificMethod(joinPoint);
    Object cachedValue = readCache(key, method);
    if (cachedValue != null) return cachedValue;

    // 有界的进程内互斥，避免热点过期时同时回源。嵌套加载或慢请求不会无限等待。
    ReentrantLock lock = loaders[Math.floorMod(key.hashCode(), loaders.length)];
    if (!lock.tryLock(500, TimeUnit.MILLISECONDS)) return joinPoint.proceed();
    try {
      cachedValue = readCache(key, method);
      if (cachedValue != null) return cachedValue;
      Object result = joinPoint.proceed();
      if (shouldCache(result, redisCached)) writeCache(key, result, ttl(redisCached));
      return result;
    } finally {
      lock.unlock();
    }
  }

  @Around("@annotation(redisCacheEvict)")
  public Object evict(ProceedingJoinPoint joinPoint, RedisCacheEvict redisCacheEvict)
      throws Throwable {
    if (!properties.isEnabled()) {
      return joinPoint.proceed();
    }

    if (redisCacheEvict.beforeInvocation()) {
      runEviction(joinPoint, redisCacheEvict);
      return joinPoint.proceed();
    }

    Object result = joinPoint.proceed();
    if (shouldEvict(result, redisCacheEvict)) {
      runAfterCommit(() -> runEviction(joinPoint, redisCacheEvict));
    }
    return result;
  }

  private Object readCache(String key, Method method) {
    try {
      String json = redisTemplate.opsForValue().get(key);
      if (json == null) {
        return null;
      }
      JavaType returnType = objectMapper.getTypeFactory().constructType(method.getGenericReturnType());
      return objectMapper.readValue(json, returnType);
    } catch (Exception e) {
      log.warn("Redis cache read failed, key={}", key, e);
      return null;
    }
  }

  private void writeCache(String key, Object value, Duration ttl) {
    try {
      redisTemplate.opsForValue().set(key, objectMapper.writeValueAsString(value), ttl);
    } catch (Exception e) {
      log.warn("Redis cache write failed, key={}", key, e);
    }
  }

  private void runEviction(ProceedingJoinPoint joinPoint, RedisCacheEvict eviction) {
    for (String name : eviction.cacheNames()) {
      if (name.isBlank()) continue;
      String scope = eviction.scope().isBlank() ? "" : resolveKey(joinPoint, eviction.scope());
      try {
        if (!eviction.allEntries() && !eviction.key().isBlank()) {
          String key = versionedKey(name, scope, resolveKey(joinPoint, eviction.key()));
          if (key != null) redisTemplate.delete(key);
        } else {
          // 旧版本数据由 TTL 回收。并发中的旧查询只会写入旧版本。
          redisTemplate.opsForValue().set(versionKey(name, scope), UUID.randomUUID().toString(),
              Duration.ofDays(1));
        }
      } catch (RuntimeException e) {
        log.warn("Redis cache eviction failed, domain={}", name, e);
      }
    }
  }

  private String versionKey(String name, String scope) {
    return properties.normalizedKeyPrefix() + ":version:" + name + (scope.isEmpty() ? "" : ":" + scope);
  }

  private String versionedKey(String name, String scope, String key) {
    String domain = versionKey(name, "");
    List<String> keys = scope.isEmpty() ? List.of(domain) : List.of(domain, versionKey(name, scope));
    try {
      var ops = redisTemplate.opsForValue();
      List<String> versions = ops.multiGet(keys);
      if (versions == null) return null;
      StringBuilder prefix = new StringBuilder(properties.normalizedKeyPrefix()).append(':').append(name);
      for (int i = 0; i < keys.size(); i++) {
        String version = versions.get(i);
        if (version == null) {
          // 版本键被淘汰后也不能重新命中历史权限。
          version = UUID.randomUUID().toString();
          if (!Boolean.TRUE.equals(ops.setIfAbsent(keys.get(i), version, Duration.ofDays(1)))) {
            version = ops.get(keys.get(i));
            if (version == null) return null;
          }
        }
        prefix.append(':').append(version);
      }
      return prefix.append(':').append(key).toString();
    } catch (RuntimeException e) {
      log.warn("Redis cache version unavailable, domain={}", name, e);
      return null;
    }
  }

  private boolean shouldCache(Object value, RedisCached redisCached) {
    if (value == null) {
      return redisCached.cacheNull();
    }
    return redisCached.cacheErrors() || isSuccessOrPlainValue(value);
  }

  private boolean shouldEvict(Object value, RedisCacheEvict redisCacheEvict) {
    return redisCacheEvict.evictOnErrorResult() || isSuccessOrPlainValue(value);
  }

  private boolean isSuccessOrPlainValue(Object value) {
    if (value instanceof Result<?> result) {
      return Objects.equals(result.getCode(), Result.SUCCESS_CODE);
    }
    return true;
  }

  private Duration ttl(RedisCached redisCached) {
    Duration max = redisCached.ttlSeconds() > 0
        ? Duration.ofSeconds(redisCached.ttlSeconds())
        : properties.normalizedDefaultTtl();
    // 只缩短，不延长权限和配置允许的最大缓存时间。
    return max.minusMillis(ThreadLocalRandom.current().nextLong(max.toMillis() / 10 + 1));
  }

  private String resolveKey(ProceedingJoinPoint joinPoint, String expression) {
    if (expression != null && !expression.isBlank()) {
      Object value = expressions.computeIfAbsent(expression, expressionParser::parseExpression)
          .getValue(context(joinPoint));
      return value == null ? "null" : String.valueOf(value);
    }
    MethodSignature signature = (MethodSignature) joinPoint.getSignature();
    return signature.getMethod().getName() + ":" + sha256(Arrays.deepToString(joinPoint.getArgs()));
  }

  private StandardEvaluationContext context(ProceedingJoinPoint joinPoint) {
    Method method = specificMethod(joinPoint);
    Object[] args = joinPoint.getArgs();
    StandardEvaluationContext context = new StandardEvaluationContext(joinPoint.getTarget());
    context.setVariable("methodName", method.getName());
    String[] parameterNames = parameterNameDiscoverer.getParameterNames(method);
    for (int i = 0; i < args.length; i++) {
      context.setVariable("p" + i, args[i]);
      context.setVariable("a" + i, args[i]);
      context.setVariable("arg" + i, args[i]);
      if (parameterNames != null && i < parameterNames.length) {
        context.setVariable(parameterNames[i], args[i]);
      }
    }
    return context;
  }

  private Method specificMethod(ProceedingJoinPoint joinPoint) {
    MethodSignature signature = (MethodSignature) joinPoint.getSignature();
    return AopUtils.getMostSpecificMethod(signature.getMethod(), joinPoint.getTarget().getClass());
  }

  private void runAfterCommit(Runnable task) {
    if (!TransactionSynchronizationManager.isSynchronizationActive()) {
      task.run();
      return;
    }
    TransactionSynchronizationManager.registerSynchronization(
        new TransactionSynchronization() {
          @Override
          public void afterCommit() {
            task.run();
          }
        });
  }

  private String sha256(String value) {
    try {
      MessageDigest digest = MessageDigest.getInstance("SHA-256");
      byte[] bytes = digest.digest(value.getBytes(StandardCharsets.UTF_8));
      return HexFormat.of().formatHex(bytes);
    } catch (NoSuchAlgorithmException e) {
      throw new IllegalStateException("SHA-256 is not available", e);
    }
  }
}
