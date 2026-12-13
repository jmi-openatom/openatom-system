package edu.jmi.openatom.server.openatomsystem.service.impl;

import static edu.jmi.openatom.server.openatomsystem.service.impl.HomeHeroFestivalCatalog.*;

import java.sql.Statement;
import java.time.Clock;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.HashSet;
import java.util.List;
import java.util.Objects;
import java.util.Set;
import java.util.stream.Collectors;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.RowMapper;
import org.springframework.jdbc.support.GeneratedKeyHolder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;

@Service
public class HomeHeroFestivalService {
  private static final String SETTINGS = """
      SELECT auto_enabled, force_off, version, updated_by FROM home_hero_festival_settings WHERE id = 1
      """;
  private static final String SCHEDULES = """
      SELECT id, preset_id, ornament_ids, motion, greeting, starts_at_ms, ends_at_ms, canceled_at_ms
      FROM home_hero_festival_schedule
      """;
  private static final Set<String> ORNAMENT_IDS = ORNAMENTS.stream()
      .map(Ornament::id).collect(Collectors.toUnmodifiableSet());
  private static final RowMapper<Schedule> SCHEDULE_ROW = (rs, index) -> {
    String preset = rs.getString("preset_id");
    String greeting = rs.getString("greeting");
    return new Schedule(rs.getLong("id"), preset,
        new Theme(List.of(rs.getString("ornament_ids").split(",")), rs.getString("motion"),
            greeting == null ? presetGreeting(preset) : greeting),
        Instant.ofEpochMilli(rs.getLong("starts_at_ms")), instant(rs.getObject("ends_at_ms", Long.class)),
        instant(rs.getObject("canceled_at_ms", Long.class)));
  };

  private final JdbcTemplate jdbc;
  private final Clock clock;

  @Autowired
  public HomeHeroFestivalService(JdbcTemplate jdbc) {
    this(jdbc, Clock.systemUTC());
  }

  HomeHeroFestivalService(JdbcTemplate jdbc, Clock clock) {
    this.jdbc = jdbc;
    this.clock = clock;
  }

  @Transactional(readOnly = true, isolation = Isolation.REPEATABLE_READ)
  public PublicState publicState() {
    Settings settings = settings(false);
    Instant now = now();
    if (settings.forceOff()) return new PublicState(null, now, null);
    List<Schedule> manual = upcoming(now, 2);
    Resolution resolution = resolve(settings.autoEnabled(), manual, now);
    Active current = resolution.current();
    return new PublicState(current == null ? null : current.theme(), now, resolution.nextChangeAt());
  }

  @Transactional(readOnly = true, isolation = Isolation.REPEATABLE_READ)
  public AdminState adminState() {
    Settings settings = settings(false);
    Instant now = now();
    List<Schedule> upcoming = upcoming(now, null);
    List<Schedule> history = jdbc.query(SCHEDULES + """
        WHERE canceled_at_ms IS NOT NULL OR ends_at_ms <= ?
        ORDER BY updated_at_ms DESC, id DESC LIMIT 15
        """, SCHEDULE_ROW, now.toEpochMilli());
    Resolution resolution = resolve(settings.autoEnabled(), upcoming, now);
    Resolution automatic = resolve(settings.autoEnabled(), List.of(), now);
    String operator = settings.updatedBy() == null ? null : jdbc.query("""
        SELECT COALESCE(NULLIF(real_name, ''), user_name) FROM tb_user WHERE id = ?
        """, (rs, index) -> rs.getString(1), settings.updatedBy()).stream()
        .findFirst().orElse("#" + settings.updatedBy());
    return new AdminState(settings.version(), settings.autoEnabled(), settings.forceOff(),
        settings.forceOff() ? null : resolution.current(), resolution.current(), resolution.nextChangeAt(),
        automatic.current(), automatic.nextChangeAt(), operator, now, upcoming, history, PRESETS, ORNAMENTS);
  }

  @Transactional
  public void changeSettings(long version, Boolean autoEnabled, Boolean forceOff, int operator) {
    if (autoEnabled == null && forceOff == null) throw new IllegalArgumentException("请选择要修改的开关");
    Settings before = lock(version);
    boolean automatic = autoEnabled == null ? before.autoEnabled() : autoEnabled;
    boolean off = forceOff == null ? before.forceOff() : forceOff;
    if (automatic == before.autoEnabled() && off == before.forceOff()) return;
    Instant now = now();
    jdbc.update("UPDATE home_hero_festival_settings SET auto_enabled = ?, force_off = ? WHERE id = 1",
        automatic, off);
    finish(operator, now, "更新首页节日开关", null,
        "自动切换 " + before.autoEnabled() + " → " + automatic + "，强制关闭 " + before.forceOff() + " → " + off);
  }

  @Transactional
  public void publish(long version, boolean immediate, Draft draft, int operator) {
    validateTheme(draft);
    lock(version);
    Instant now = now();
    Instant start = startTime(immediate, draft, now);
    Instant end = endTime(immediate, draft, start);
    Schedule replaced = immediate ? upcoming(now, 1).stream().filter(s -> !s.startsAt().isAfter(now))
        .findFirst().orElse(null) : null;
    ensureAvailable(start, end, replaced == null ? 0 : replaced.id());
    if (replaced != null) cancel(replaced.id(), operator, now);

    GeneratedKeyHolder key = new GeneratedKeyHolder();
    jdbc.update(connection -> {
      var statement = connection.prepareStatement("""
          INSERT INTO home_hero_festival_schedule
            (preset_id, ornament_ids, motion, greeting, starts_at_ms, ends_at_ms,
              created_by, updated_by, created_at_ms, updated_at_ms)
          VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?)
          """, Statement.RETURN_GENERATED_KEYS);
      statement.setString(1, draft.presetId());
      statement.setString(2, String.join(",", draft.ornamentIds()));
      statement.setString(3, draft.motion());
      statement.setString(4, greeting(draft));
      statement.setLong(5, start.toEpochMilli());
      statement.setObject(6, millis(end));
      statement.setInt(7, operator);
      statement.setInt(8, operator);
      statement.setLong(9, now.toEpochMilli());
      statement.setLong(10, now.toEpochMilli());
      return statement;
    }, key);
    finish(operator, now, immediate ? "立即发布首页节日" : "新建首页节日排期",
        Objects.requireNonNull(key.getKey()).longValue(), summarize(draft, start, end)
            + (replaced == null ? "" : "，替换 #" + replaced.id()));
  }

  @Transactional
  public void updateSchedule(long id, long version, boolean revoke, Draft draft, int operator) {
    if (revoke && draft != null) throw new IllegalArgumentException("撤下与修改请分别提交");
    if (!revoke) validateTheme(draft);
    lock(version);
    Instant now = now();
    Schedule existing = jdbc.query(SCHEDULES + " WHERE id = ?", SCHEDULE_ROW, id)
        .stream().findFirst().orElseThrow(() -> new IllegalArgumentException("排期不存在"));
    if (existing.canceledAt() != null || (existing.endsAt() != null && !existing.endsAt().isAfter(now))) {
      throw new Conflict("该排期已结束，请刷新后查看");
    }
    boolean pending = existing.startsAt().isAfter(now);
    if (revoke) {
      cancel(id, operator, now);
      finish(operator, now, pending ? "取消首页节日排期" : "撤下当前首页节日", id,
          presetName(existing.presetId()) + "，元素 " + String.join(",", existing.theme().ornamentIds()));
      return;
    }
    if (!pending) throw new Conflict("该排期已生效，请通过立即发布调整当前主题");
    Instant start = startTime(false, draft, now);
    Instant end = endTime(false, draft, start);
    ensureAvailable(start, end, id);
    jdbc.update("""
        UPDATE home_hero_festival_schedule
        SET preset_id = ?, ornament_ids = ?, motion = ?, greeting = ?, starts_at_ms = ?, ends_at_ms = ?,
            updated_by = ?, updated_at_ms = ?
        WHERE id = ?
        """, draft.presetId(), String.join(",", draft.ornamentIds()), draft.motion(), greeting(draft),
        start.toEpochMilli(), end.toEpochMilli(), operator, now.toEpochMilli(), id);
    finish(operator, now, "修改首页节日排期", id,
        existing.startsAt() + "–" + existing.endsAt() + " → " + summarize(draft, start, end));
  }

  private Resolution resolve(boolean automatic, List<Schedule> manual, Instant now) {
    Schedule first = manual.isEmpty() ? null : manual.getFirst();
    if (first != null && !first.startsAt().isAfter(now)) {
      return new Resolution(new Active("manual", first.id(), first.presetId(), first.theme(),
          first.startsAt(), first.endsAt()), first.endsAt());
    }
    Instant nextManual = first == null ? null : first.startsAt();
    if (!automatic) return new Resolution(null, nextManual);
    List<Window> windows = windowsAround(now);
    Window matched = match(windows, now);
    Active active = matched == null ? null : new Active("automatic", null, matched.preset().id(),
        matched.preset().theme(), matched.startsAt(), matched.endsAt());
    Instant nextAuto = nextChange(windows, matched, now);
    Instant next = nextAuto == null || (nextManual != null && nextManual.isBefore(nextAuto))
        ? nextManual : nextAuto;
    return new Resolution(active, next);
  }

  private Settings settings(boolean lock) {
    return jdbc.queryForObject(SETTINGS + (lock ? " FOR UPDATE" : ""), (rs, row) ->
        new Settings(rs.getBoolean("auto_enabled"), rs.getBoolean("force_off"),
            rs.getLong("version"), rs.getObject("updated_by", Integer.class)));
  }

  private Settings lock(long version) {
    Settings current = settings(true);
    if (current.version() != version) throw new Conflict("节日设置已更新，请确认最新状态后重新提交");
    return current;
  }

  private List<Schedule> upcoming(Instant now, Integer limit) {
    String query = SCHEDULES + """
        WHERE canceled_at_ms IS NULL AND (ends_at_ms IS NULL OR ends_at_ms > ?)
        ORDER BY starts_at_ms, id
        """;
    return limit == null ? jdbc.query(query, SCHEDULE_ROW, now.toEpochMilli())
        : jdbc.query(query + " LIMIT ?", SCHEDULE_ROW, now.toEpochMilli(), limit);
  }

  private void ensureAvailable(Instant start, Instant end, long excludedId) {
    List<Schedule> conflicts = jdbc.query(SCHEDULES + """
        WHERE canceled_at_ms IS NULL AND id <> ?
          AND (ends_at_ms IS NULL OR ends_at_ms > ?) AND starts_at_ms < ?
        ORDER BY starts_at_ms, id LIMIT 1
        """, SCHEDULE_ROW, excludedId, start.toEpochMilli(), end == null ? Long.MAX_VALUE : end.toEpochMilli());
    if (!conflicts.isEmpty()) {
      Schedule conflict = conflicts.getFirst();
      throw new Conflict("与「" + presetName(conflict.presetId()) + "」排期 #" + conflict.id()
          + " 重叠，请调整起止时间");
    }
  }

  private void cancel(long id, int operator, Instant now) {
    jdbc.update("""
        UPDATE home_hero_festival_schedule SET canceled_at_ms = ?, updated_by = ?, updated_at_ms = ?
        WHERE id = ?
        """, now.toEpochMilli(), operator, now.toEpochMilli(), id);
  }

  private void finish(int operator, Instant now, String action, Long id, String summary) {
    jdbc.update("""
        UPDATE home_hero_festival_settings SET version = version + 1, updated_by = ?, updated_at_ms = ? WHERE id = 1
        """, operator, now.toEpochMilli());
    jdbc.update("""
        INSERT INTO operation_log (operator_id, module, action, target_id, content)
        VALUES (?, 'home-hero-festivals', ?, ?, ?)
        """, operator, action, id == null ? null : id.toString(), summary);
  }

  private static void validateTheme(Draft draft) {
    if (draft == null || draft.presetId() == null || (!"custom".equals(draft.presetId())
        && PRESETS.stream().noneMatch(p -> p.id().equals(draft.presetId())))) {
      throw new IllegalArgumentException("请选择有效的节日预设");
    }
    List<String> ids = draft.ornamentIds();
    if (ids == null || ids.isEmpty() || ids.size() > 3 || new HashSet<>(ids).size() != ids.size()
        || ids.stream().anyMatch(id -> id == null || !ORNAMENT_IDS.contains(id))) {
      throw new IllegalArgumentException("请选择一至三个不同的内置装饰");
    }
    if (!"light".equals(draft.motion()) && !"static".equals(draft.motion())) {
      throw new IllegalArgumentException("无效的动效模式");
    }
    String greeting = greeting(draft);
    if (greeting.codePointCount(0, greeting.length()) > 60
        || greeting.codePoints().anyMatch(cp -> Character.isISOControl(cp) || cp == 0x2028 || cp == 0x2029)) {
      throw new IllegalArgumentException("节日祝福请填写不超过 60 字的单行文字");
    }
  }

  private static String greeting(Draft draft) {
    return draft.greeting() == null ? presetGreeting(draft.presetId()) : draft.greeting().strip();
  }

  private static Instant startTime(boolean immediate, Draft draft, Instant now) {
    if (immediate) return now;
    Instant start = normalize(draft.startsAt());
    if (start == null || !start.isAfter(now)) throw new IllegalArgumentException("排期开始时间必须晚于当前时间");
    return start;
  }

  private static Instant endTime(boolean immediate, Draft draft, Instant start) {
    Instant end = normalize(draft.endsAt());
    if ((end == null && !immediate) || (end != null && !end.isAfter(start))) {
      throw new IllegalArgumentException("结束时间必须晚于开始时间");
    }
    return end;
  }

  private static Instant normalize(Instant value) {
    if (value == null) return null;
    if (value.isBefore(Instant.EPOCH) || value.isAfter(Instant.parse("9999-12-31T23:59:59Z"))) {
      throw new IllegalArgumentException("时间超出支持范围");
    }
    return value.truncatedTo(ChronoUnit.MILLIS);
  }

  private Instant now() {
    return Instant.ofEpochMilli(clock.millis());
  }

  private static Long millis(Instant value) {
    return value == null ? null : value.toEpochMilli();
  }

  private static Instant instant(Long value) {
    return value == null ? null : Instant.ofEpochMilli(value);
  }

  private static String summarize(Draft draft, Instant start, Instant end) {
    return presetName(draft.presetId()) + "，元素 " + String.join(",", draft.ornamentIds())
        + "，动效 " + draft.motion() + "，祝福 " + greeting(draft)
        + "，" + start + " 至 " + (end == null ? "手动撤下" : end);
  }

  public record Draft(String presetId, List<String> ornamentIds, String motion, String greeting,
      Instant startsAt, Instant endsAt) {}
  public record PublicState(Theme theme, Instant serverTime, Instant nextChangeAt) {}
  public record Active(String source, Long scheduleId, String presetId, Theme theme, Instant startsAt, Instant endsAt) {}
  public record Schedule(long id, String presetId, Theme theme, Instant startsAt, Instant endsAt, Instant canceledAt) {}
  public record AdminState(long version, boolean autoEnabled, boolean forceOff, Active current, Active whenEnabled,
      Instant nextChangeAt, Active automatic, Instant nextAutomaticChangeAt, String lastOperator,
      Instant serverTime, List<Schedule> upcoming, List<Schedule> history, List<Preset> presets, List<Ornament> ornaments) {}
  private record Settings(boolean autoEnabled, boolean forceOff, long version, Integer updatedBy) {}
  private record Resolution(Active current, Instant nextChangeAt) {}

  public static class Conflict extends RuntimeException {
    public Conflict(String message) {
      super(message);
    }
  }
}
