package edu.jmi.openatom.server.openatomsystem.service;

import edu.jmi.openatom.server.openatomsystem.cache.RedisCached;
import edu.jmi.openatom.server.openatomsystem.entity.Interview;
import edu.jmi.openatom.server.openatomsystem.mapper.ClubMapper;
import edu.jmi.openatom.server.openatomsystem.mapper.ClubMembershipMapper;
import edu.jmi.openatom.server.openatomsystem.mapper.InterviewMapper;
import edu.jmi.openatom.server.openatomsystem.mapper.UserMapper;
import edu.jmi.openatom.server.openatomsystem.vo.ResponseApplicationVO;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

@Service
@RequiredArgsConstructor
public class DashboardService {
  private final UserMapper users;
  private final ClubMapper clubs;
  private final ClubMembershipMapper memberships;
  private final ApplicationService applications;
  private final InterviewMapper interviews;

  // 仅短缓存全局数量，权限、名单与开关不进入共享概览缓存。
  @RedisCached(cacheName = "dashboard", key = "'users'", ttlSeconds = 15)
  public Long userCount() {
    return users.selectCount(null);
  }

  @RedisCached(cacheName = "dashboard", key = "'clubs'", ttlSeconds = 15)
  public Long clubCount() {
    return clubs.selectCount(null);
  }

  @RedisCached(cacheName = "dashboard", key = "'memberships'", ttlSeconds = 15)
  public Long membershipCount() {
    return memberships.selectCount(null);
  }

  public record ApplicationRow(Integer id, String applicantName, String clubName, String status) {
    static ApplicationRow from(ResponseApplicationVO row) {
      return new ApplicationRow(row.getId(), row.getApplicantName(), row.getClubName(), row.getStatus());
    }
  }

  public record ApplicationSummary(Long total, List<ApplicationRow> rows) {}

  public ApplicationSummary recentApplications() {
    var page = applications.list(null, null, null, null, null, 1L, 8L).getData();
    return new ApplicationSummary(page.getTotal(), page.getList().stream().map(ApplicationRow::from).toList());
  }

  public List<Interview> recentInterviews() {
    return interviews.selectList(InterviewMapper.conditions(null, null, null, null)
        .select(Interview::getId, Interview::getApplicationId, Interview::getStatus,
            Interview::getScheduledStartAt)
        .last("LIMIT 8"));
  }
}
