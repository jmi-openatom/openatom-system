package edu.jmi.openatom.server.openatomsystem.common.web;

import static org.mockito.Mockito.*;

import edu.jmi.openatom.server.openatomsystem.entity.OperationLog;
import edu.jmi.openatom.server.openatomsystem.mapper.OperationLogMapper;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.web.servlet.HandlerMapping;

class OperationLogSamplingTest {
  @Test
  void samplingOnlyAffectsSuccessfulAllowlistedReads() {
    var mapper = mock(OperationLogMapper.class);
    var interceptor = new OperationLogInterceptor(mapper, new ClientIpResolver());
    ReflectionTestUtils.setField(interceptor, "readSamplePercent", 0);
    var request = new MockHttpServletRequest("GET", "/site/club-home");
    var response = new MockHttpServletResponse();
    request.setAttribute(HandlerMapping.BEST_MATCHING_PATTERN_ATTRIBUTE, "/site/club-home");
    interceptor.afterCompletion(request, response, null, null);
    verify(mapper).insert(any(OperationLog.class));
    request.setAttribute(OperationLogInterceptor.SUCCESS_ATTRIBUTE, true);
    interceptor.afterCompletion(request, response, null, null);
    verifyNoMoreInteractions(mapper);
    request.setMethod("POST");
    interceptor.afterCompletion(request, response, null, null);
    request.setMethod("GET");
    request.setAttribute(HandlerMapping.BEST_MATCHING_PATTERN_ATTRIBUTE, "/memberships/export");
    interceptor.afterCompletion(request, response, null, null);
    request.setAttribute(HandlerMapping.BEST_MATCHING_PATTERN_ATTRIBUTE, "/memberships");
    interceptor.afterCompletion(request, response, null, null);
    verify(mapper, times(4)).insert(any(OperationLog.class));
  }
}
