package edu.jmi.openatom.server.openatomsystem.service.impl;

import static org.junit.jupiter.api.Assertions.*;

import edu.jmi.openatom.server.openatomsystem.service.impl.HomeHeroFestivalService.Conflict;
import edu.jmi.openatom.server.openatomsystem.service.impl.HomeHeroFestivalService.Draft;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import org.h2.jdbcx.JdbcDataSource;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.core.io.ClassPathResource;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.DataSourceTransactionManager;
import org.springframework.jdbc.datasource.init.ResourceDatabasePopulator;
import org.springframework.transaction.support.TransactionTemplate;

class HomeHeroFestivalServiceTest {
  private static final int OPERATOR = 7;
  private static final Instant CHRISTMAS = Instant.parse("2026-12-20T00:00:00+08:00");
  private final TestClock clock = new TestClock();
  private HomeHeroFestivalService service;
  private JdbcTemplate jdbc;
  private TransactionTemplate transaction;

  @BeforeEach
  void setUp() {
    JdbcDataSource source = new JdbcDataSource();
    source.setURL("jdbc:h2:mem:hero-" + UUID.randomUUID() + ";MODE=MySQL;DB_CLOSE_DELAY=-1");
    new ResourceDatabasePopulator(new ClassPathResource("db/migration/V64__add_home_hero_festivals.sql"),
        new ClassPathResource("db/migration/V65__add_home_hero_festival_greeting.sql"))
        .execute(source);
    jdbc = new JdbcTemplate(source);
    jdbc.execute("CREATE TABLE tb_user (id INT PRIMARY KEY, real_name VARCHAR(50), user_name VARCHAR(50))");
    jdbc.update("INSERT INTO tb_user VALUES (?, '测试运营', 'operator')", OPERATOR);
    jdbc.execute("""
        CREATE TABLE operation_log (operator_id INT, module VARCHAR(50), action VARCHAR(120),
          target_id VARCHAR(80), content TEXT)
        """);
    service = new HomeHeroFestivalService(jdbc, clock);
    transaction = new TransactionTemplate(new DataSourceTransactionManager(source));
  }

  @Test
  void manualThemeOverridesOptionalAutomaticAndEndsAtExclusiveBoundary() {
    assertNull(service.publicState().theme());
    service.changeSettings(0, true, null, OPERATOR);
    assertEquals(List.of("tree", "snow", "lights"), service.publicState().theme().ornamentIds());
    Instant end = CHRISTMAS.plusSeconds(60);
    service.publish(1, true, draft(null, end), OPERATOR);
    assertEquals(List.of("code-1024"), service.publicState().theme().ornamentIds());
    assertEquals("庆祝每一次提交。", service.publicState().theme().greeting());
    assertEquals(end, service.publicState().nextChangeAt());
    service.changeSettings(2, null, true, OPERATOR);
    assertNull(service.publicState().theme());
    assertEquals("manual", service.adminState().whenEnabled().source());
    service.changeSettings(3, null, false, OPERATOR);
    clock.instant = end;
    assertEquals("christmas", service.adminState().current().presetId());
    assertEquals("测试运营", service.adminState().lastOperator());
    assertEquals(4, jdbc.queryForObject("SELECT COUNT(*) FROM operation_log", Integer.class));
  }

  @Test
  void aConflictPreservesTheLiveThemeAndAdjacentSchedulesCanHandoff() {
    Instant firstStart = CHRISTMAS.plusSeconds(300);
    Instant handoff = firstStart.plusSeconds(60);
    service.publish(0, false, draft(firstStart, handoff), OPERATOR);
    service.publish(1, false, draft(handoff, handoff.plusSeconds(60)), OPERATOR);
    service.publish(2, true, draft(null, firstStart), OPERATOR);
    long activeId = service.adminState().current().scheduleId();
    assertThrows(Conflict.class, () -> service.publish(3, true, draft(null, null), OPERATOR));
    assertEquals(activeId, service.adminState().current().scheduleId());
    assertEquals(3, service.adminState().version());

    clock.instant = firstStart;
    assertNotEquals(activeId, service.adminState().current().scheduleId());
    long firstScheduledId = service.adminState().current().scheduleId();
    clock.instant = handoff;
    long secondScheduledId = service.adminState().current().scheduleId();
    assertNotEquals(firstScheduledId, secondScheduledId);
    service.updateSchedule(secondScheduledId, 3, true, null, OPERATOR);
    assertNull(service.publicState().theme());
  }

  @Test
  void secondPublisherWithTheSameVersionCannotCommit() throws Exception {
    CountDownLatch waiting = new CountDownLatch(2);
    CountDownLatch go = new CountDownLatch(1);
    try (var executor = Executors.newFixedThreadPool(2)) {
      var publish = (java.util.concurrent.Callable<Boolean>) () -> {
        waiting.countDown();
        if (!go.await(5, TimeUnit.SECONDS)) throw new AssertionError("Concurrent publisher did not start");
        try {
          transaction.executeWithoutResult(status -> service.publish(0, true, draft(null, null), OPERATOR));
          return true;
        } catch (Conflict conflict) {
          return false;
        }
      };
      var first = executor.submit(publish);
      var second = executor.submit(publish);
      assertTrue(waiting.await(5, TimeUnit.SECONDS));
      go.countDown();
      assertNotEquals(first.get(10, TimeUnit.SECONDS), second.get(10, TimeUnit.SECONDS));
    }
    assertEquals(1, service.adminState().version());
    assertEquals(1, service.adminState().upcoming().size());
  }

  @Test
  void shanghaiDatesCoverCrossYearLunarEveNationalDayAndProgrammersDay() {
    service.changeSettings(0, true, null, OPERATOR);
    assertTheme("2027-12-31T00:00:00+08:00", "new-year");
    assertTheme("2028-01-03T23:59:59+08:00", "new-year");
    assertTheme("2028-01-04T00:00:00+08:00", null);
    assertTheme("2027-02-05T00:00:00+08:00", "spring");
    assertTheme("2027-02-13T00:00:00+08:00", null);
    assertTheme("2027-02-20T00:00:00+08:00", "lantern-festival");
    assertTheme("2028-10-01T00:00:00+08:00", "mid-autumn");
    assertTheme("2028-10-04T00:00:00+08:00", "national-day");
    assertTheme("2028-10-08T00:00:00+08:00", null);
    assertTheme("2028-10-24T00:00:00+08:00", "programmers-day");
    assertTheme("2028-10-25T00:00:00+08:00", null);
  }

  private void assertTheme(String time, String id) {
    clock.instant = Instant.parse(time);
    var current = service.adminState().current();
    assertEquals(id, current == null ? null : current.presetId(), time);
  }

  private Draft draft(Instant start, Instant end) {
    return new Draft("programmers-day", List.of("code-1024"), "static", "庆祝每一次提交。", start, end);
  }

  private static final class TestClock extends Clock {
    private Instant instant = CHRISTMAS;

    @Override public Instant instant() { return instant; }
    @Override public ZoneId getZone() { return ZoneOffset.UTC; }
    @Override public Clock withZone(ZoneId zone) { return Clock.fixed(instant, zone); }
  }
}
