package edu.jmi.openatom.server.openatomsystem.controller;

import cn.dev33.satoken.annotation.SaCheckPermission;
import cn.dev33.satoken.stp.StpUtil;
import edu.jmi.openatom.server.openatomsystem.common.Result;
import edu.jmi.openatom.server.openatomsystem.service.impl.HomeHeroFestivalService;
import edu.jmi.openatom.server.openatomsystem.service.impl.HomeHeroFestivalService.AdminState;
import edu.jmi.openatom.server.openatomsystem.service.impl.HomeHeroFestivalService.Conflict;
import edu.jmi.openatom.server.openatomsystem.service.impl.HomeHeroFestivalService.Draft;
import edu.jmi.openatom.server.openatomsystem.service.impl.HomeHeroFestivalService.PublicState;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.PositiveOrZero;
import lombok.RequiredArgsConstructor;
import org.springframework.http.CacheControl;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

@RestController
@RequiredArgsConstructor
public class HomeHeroFestivalController {
  private final HomeHeroFestivalService service;

  @GetMapping("/site/home-hero-festival")
  public ResponseEntity<Result<PublicState>> publicState() {
    return ResponseEntity.ok().cacheControl(CacheControl.noStore())
        .body(Result.success(service.publicState()));
  }

  @GetMapping("/home-hero-festivals")
  @SaCheckPermission("home-hero-festival:view")
  public ResponseEntity<Result<AdminState>> adminState() {
    return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(Result.success(service.adminState()));
  }

  @PatchMapping("/home-hero-festivals/settings")
  @SaCheckPermission("home-hero-festival:manage")
  public Result<Void> changeSettings(@Valid @RequestBody SettingsChange body) {
    service.changeSettings(body.version(), body.autoEnabled(), body.forceOff(), StpUtil.getLoginIdAsInt());
    return Result.success();
  }

  @PostMapping("/home-hero-festivals/schedules")
  @SaCheckPermission("home-hero-festival:manage")
  public Result<Void> publish(@Valid @RequestBody Publish body) {
    service.publish(body.version(), body.immediate(), body.schedule(), StpUtil.getLoginIdAsInt());
    return Result.success();
  }

  @PatchMapping("/home-hero-festivals/schedules/{id}")
  @SaCheckPermission("home-hero-festival:manage")
  public Result<Void> updateSchedule(@PathVariable long id, @Valid @RequestBody ScheduleChange body) {
    service.updateSchedule(id, body.version(), body.cancel(), body.schedule(), StpUtil.getLoginIdAsInt());
    return Result.success();
  }

  @ExceptionHandler(Conflict.class)
  public ResponseEntity<Result<Void>> conflict(Conflict exception) {
    return ResponseEntity.status(409).body(Result.error(409, exception.getMessage()));
  }

  public record SettingsChange(@NotNull @PositiveOrZero Long version, Boolean autoEnabled, Boolean forceOff) {}
  public record Publish(@NotNull @PositiveOrZero Long version, @NotNull Boolean immediate, @NotNull Draft schedule) {}
  public record ScheduleChange(@NotNull @PositiveOrZero Long version, boolean cancel, Draft schedule) {}
}
