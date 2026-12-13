package edu.jmi.openatom.server.openatomsystem.aspect;

import edu.jmi.openatom.server.openatomsystem.common.Result;
import edu.jmi.openatom.server.openatomsystem.common.web.OperationLogInterceptor;
import jakarta.servlet.http.HttpServletRequest;
import java.util.UUID;
import java.util.concurrent.TimeUnit;
import lombok.extern.slf4j.Slf4j;
import org.aspectj.lang.ProceedingJoinPoint;
import org.aspectj.lang.annotation.Around;
import org.aspectj.lang.annotation.Aspect;
import org.springframework.http.ResponseEntity;
import org.springframework.stereotype.Component;
import org.springframework.web.context.request.RequestContextHolder;
import org.springframework.web.context.request.ServletRequestAttributes;

/** 仅记录请求元数据，避免序列化业务对象、文件和个人资料。 */
@Slf4j
@Aspect
@Component
public class ControllerLogAspect {
  // 财务接口包含金额、备注和票据元数据，只保留 OperationLogInterceptor 的路径级审计。
  // 楼宇投稿的表单包含个人资料和附件，同样只保留路径级审计。
  // 节日状态由客户端定期读取，配置写入由业务层记录变更。
  @Around("within(edu.jmi.openatom.server.openatomsystem.controller..*)"
      + " && !within(edu.jmi.openatom.server.openatomsystem.controller.ClubExpenseController)"
      + " && !execution(* edu.jmi.openatom.server.openatomsystem.controller.CampusBuildingController.submit(..))"
      + " && !execution(* edu.jmi.openatom.server.openatomsystem.controller.HomeHeroFestivalController.publicState(..))"
      + " && !execution(* edu.jmi.openatom.server.openatomsystem.controller.HomeHeroFestivalController.adminState(..))")
  public Object logControllerCall(ProceedingJoinPoint joinPoint) throws Throwable {
    long start = System.nanoTime();
    HttpServletRequest request = RequestContextHolder.getRequestAttributes() instanceof ServletRequestAttributes attrs
        ? attrs.getRequest() : null;
    String traceId = UUID.randomUUID().toString();
    String method = joinPoint.getSignature().toShortString();
    try {
      Object result = joinPoint.proceed();
      Object code = result instanceof Result<?> body ? body.getCode()
          : result instanceof ResponseEntity<?> response ? response.getStatusCode().value() : "-";
      if (request != null && result instanceof Result<?> body && body.getCode() == Result.SUCCESS_CODE) {
        request.setAttribute(OperationLogInterceptor.SUCCESS_ATTRIBUTE, true);
      }
      log.info("method={} uri={} code={} durationMs={} traceId={}", method,
          request == null ? "-" : request.getRequestURI(), code,
          TimeUnit.NANOSECONDS.toMillis(System.nanoTime() - start), traceId);
      return result;
    } catch (Throwable error) {
      log.error("method={} durationMs={} traceId={}", method,
          TimeUnit.NANOSECONDS.toMillis(System.nanoTime() - start), traceId, error);
      throw error;
    }
  }
}
