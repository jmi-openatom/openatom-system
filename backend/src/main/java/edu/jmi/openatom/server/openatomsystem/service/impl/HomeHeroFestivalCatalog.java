package edu.jmi.openatom.server.openatomsystem.service.impl;

import java.time.Instant;
import java.time.LocalDate;
import java.time.MonthDay;
import java.time.ZoneId;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.stream.IntStream;
import java.util.stream.Stream;

public final class HomeHeroFestivalCatalog {
  static final ZoneId ZONE = ZoneId.of("Asia/Shanghai");
  public static final List<Ornament> ORNAMENTS = List.of(
      new Ornament("tree", "圣诞树"), new Ornament("snow", "飘雪"),
      new Ornament("lights", "短灯串"), new Ornament("stars", "金色星芒"),
      new Ornament("confetti", "纸屑"), new Ornament("lantern", "红灯笼"),
      new Ornament("cloud", "祥云"), new Ornament("flower-lantern", "花灯"),
      new Ornament("zongzi", "粽叶与粽子"), new Ornament("waves", "青绿水纹"),
      new Ornament("moon", "圆月与淡云"), new Ornament("osmanthus", "桂枝"),
      new Ornament("ribbon", "红金飘带"), new Ornament("code-1024", "1024 字样"),
      new Ornament("terminal", "终端提示符"), new Ornament("branches", "开源分支"));

  // 正月初一、正月十五、五月初五、八月十五。公历日期见香港天文台年度公农历对照表。
  private static final Map<Integer, List<MonthDay>> LUNAR_DATES = Map.of(
      2026, List.of(date(2, 17), date(3, 3), date(6, 19), date(9, 25)),
      2027, List.of(date(2, 6), date(2, 20), date(6, 9), date(9, 15)),
      2028, List.of(date(1, 26), date(2, 9), date(5, 28), date(10, 3)));

  private static final List<Rule> RULES = List.of(
      new Rule(preset("christmas", "圣诞节", "light", "圣诞快乐，愿冬日的灯火照亮每一次相聚。", "tree", "snow", "lights"),
          date(12, 25), -1, -5, 1, 40),
      new Rule(preset("new-year", "元旦", "light", "元旦快乐，新的一年一起开源、一起成长。", "stars", "confetti"),
          date(1, 1), -1, -1, 3, 40),
      new Rule(preset("spring", "春节", "light", "新春快乐，愿新的一年好奇常在，所想皆可实践。", "lantern", "cloud"),
          null, 0, -1, 7, 60),
      new Rule(preset("lantern-festival", "元宵节", "light", "元宵快乐，愿此刻灯火可亲，团圆常在。", "flower-lantern"),
          null, 1, -1, 1, 40),
      new Rule(preset("dragon-boat", "端午节", "light", "端午安康，愿粽香相伴，诸事顺遂。", "zongzi", "waves"),
          null, 2, -1, 1, 40),
      new Rule(preset("mid-autumn", "中秋节", "light", "中秋快乐，愿月光所及皆有团圆。", "moon", "osmanthus"),
          null, 3, -2, 1, 60),
      new Rule(preset("national-day", "国庆节", "static", "国庆快乐，愿山河锦绣，家国安宁。", "ribbon", "stars"),
          date(10, 1), -1, 0, 7, 40),
      new Rule(preset("programmers-day", "1024 程序员节", "light", "1024 程序员节快乐。谢谢每一次提交、评审和分享。", "code-1024", "terminal", "branches"),
          date(10, 24), -1, 0, 1, 40));

  public static final List<Preset> PRESETS = RULES.stream().map(Rule::preset).toList();

  private HomeHeroFestivalCatalog() {}

  static List<Window> windowsAround(Instant instant) {
    int year = instant.atZone(ZONE).getYear();
    return IntStream.rangeClosed(year - 1, year + 1).boxed()
        .flatMap(y -> RULES.stream().flatMap(rule -> rule.window(y).stream()))
        .sorted(Comparator.comparingInt(Window::priority).reversed().thenComparing(w -> w.preset().id()))
        .toList();
  }

  static Window match(List<Window> windows, Instant now) {
    return windows.stream()
        .filter(w -> !now.isBefore(w.startsAt()) && now.isBefore(w.endsAt()))
        .findFirst().orElse(null);
  }

  static Instant nextChange(List<Window> windows, Window current, Instant now) {
    return windows.stream().flatMap(w -> Stream.of(w.startsAt(), w.endsAt()))
        .filter(point -> point.isAfter(now))
        .distinct().sorted()
        .filter(point -> !java.util.Objects.equals(match(windows, point), current))
        .findFirst().orElse(null);
  }

  static String presetName(String id) {
    return PRESETS.stream().filter(p -> p.id().equals(id)).map(Preset::name).findFirst().orElse("自定义");
  }

  static String presetGreeting(String id) {
    return PRESETS.stream().filter(p -> p.id().equals(id))
        .map(p -> p.theme().greeting()).findFirst().orElse("");
  }

  private static MonthDay date(int month, int day) {
    return MonthDay.of(month, day);
  }

  private static Preset preset(String id, String name, String motion, String greeting, String... ids) {
    return new Preset(id, name, new Theme(List.of(ids), motion, greeting));
  }

  public record Theme(List<String> ornamentIds, String motion, String greeting) {}
  public record Preset(String id, String name, Theme theme) {}
  public record Ornament(String id, String name) {}
  record Window(Preset preset, int priority, Instant startsAt, Instant endsAt) {}

  private record Rule(Preset preset, MonthDay date, int lunarSlot, int start, int end, int priority) {
    java.util.Optional<Window> window(int year) {
      MonthDay anchor = date;
      if (anchor == null) {
        List<MonthDay> annual = LUNAR_DATES.get(year);
        if (annual == null) return java.util.Optional.empty();
        anchor = annual.get(lunarSlot);
      }
      LocalDate day = anchor.atYear(year);
      return java.util.Optional.of(new Window(preset, priority,
          day.plusDays(start).atStartOfDay(ZONE).toInstant(),
          day.plusDays(end).atStartOfDay(ZONE).toInstant()));
    }
  }
}
