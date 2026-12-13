package edu.jmi.openatom.server.openatomsystem.controller;

import cn.dev33.satoken.stp.StpUtil;
import cn.dev33.satoken.strategy.SaStrategy;
import edu.jmi.openatom.server.openatomsystem.common.Result;
import edu.jmi.openatom.server.openatomsystem.service.DashboardService;
import edu.jmi.openatom.server.openatomsystem.service.RegistrationSettingService;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Predicate;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequiredArgsConstructor
public class DashboardController {
  private final DashboardService dashboard;
  private final RegistrationSettingService settings;

  @GetMapping("/admin/dashboard/overview")
  public Result<Map<String, Object>> overview() {
    List<String> permissions = StpUtil.getPermissionList();
    return overviewFor(code -> SaStrategy.instance.hasElement.apply(permissions, code),
        StpUtil.hasRole("super_admin"));
  }

  Result<Map<String, Object>> overviewFor(Predicate<String> allowed, boolean canManageSettings) {
    Map<String, Object> data = new LinkedHashMap<>();
    Map<String, Long> stats = new LinkedHashMap<>();
    if (allowed.test("user:list")) stats.put("users", dashboard.userCount());
    if (allowed.test("club:list")) stats.put("clubs", dashboard.clubCount());
    if (allowed.test("membership:list")) stats.put("memberships", dashboard.membershipCount());
    if (allowed.test("application:list")) {
      var summary = dashboard.recentApplications();
      stats.put("applications", summary.total());
      data.put("recentApplications", summary.rows());
    }
    if (allowed.test("interview:list")) data.put("recentInterviews", dashboard.recentInterviews());
    if (canManageSettings) {
      data.put("registerEnabled", settings.isRegisterEnabled());
      data.put("activationEnabled", settings.isActivationEnabled());
    }
    if (stats.isEmpty() && data.isEmpty()) return Result.error(403, "无概览访问权限");
    data.put("stats", stats);
    return Result.success(data);
  }
}
