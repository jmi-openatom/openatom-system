package edu.jmi.openatom.server.openatomsystem.controller;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

import edu.jmi.openatom.server.openatomsystem.service.DashboardService;
import edu.jmi.openatom.server.openatomsystem.service.RegistrationSettingService;
import java.util.Map;
import org.junit.jupiter.api.Test;

class DashboardControllerTest {
  private final DashboardService dashboard = mock(DashboardService.class);
  private final RegistrationSettingService settings = mock(RegistrationSettingService.class);
  private final DashboardController controller = new DashboardController(dashboard, settings);

  @Test
  void membershipOnlyNeverFetchesOtherModules() {
    when(dashboard.membershipCount()).thenReturn(125L);
    var result = controller.overviewFor("membership:list"::equals, false);
    assertEquals(Map.of("stats", Map.of("memberships", 125L)), result.getData());
    verify(dashboard).membershipCount();
    verifyNoMoreInteractions(dashboard, settings);
  }

  @Test
  void noPermissionsDoNotExposeCounts() {
    assertEquals(403, controller.overviewFor(permission -> false, false).getCode());
    verifyNoInteractions(dashboard, settings);
  }

  @Test
  void settingsAccessDoesNotImplyAccessToApplicationData() {
    when(settings.isActivationEnabled()).thenReturn(true);
    var data = controller.overviewFor(permission -> false, true).getData();
    assertEquals(Map.of("stats", Map.of(), "registerEnabled", false, "activationEnabled", true), data);
    verifyNoInteractions(dashboard);
  }
}
