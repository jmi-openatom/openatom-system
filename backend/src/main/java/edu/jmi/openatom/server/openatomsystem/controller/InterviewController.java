package edu.jmi.openatom.server.openatomsystem.controller;

import cn.dev33.satoken.annotation.SaCheckPermission;
import edu.jmi.openatom.server.openatomsystem.common.Result;
import edu.jmi.openatom.server.openatomsystem.dto.RequestCreateInterviewDTO;
import edu.jmi.openatom.server.openatomsystem.dto.RequestInterviewFeedbackDTO;
import edu.jmi.openatom.server.openatomsystem.dto.RequestUpdateInterviewDTO;
import edu.jmi.openatom.server.openatomsystem.entity.Interview;
import edu.jmi.openatom.server.openatomsystem.entity.InterviewFeedback;
import edu.jmi.openatom.server.openatomsystem.entity.InterviewFeedbackRevision;
import edu.jmi.openatom.server.openatomsystem.service.InterviewService;
import jakarta.validation.Valid;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * 面试控制器
 *
 * <p>提供面试的安排, 确认, 反馈及完成等操作
 */
@RestController
@RequiredArgsConstructor
public class InterviewController {
  private final InterviewService interviewService;

  /**
   * 获取面试列表
   *
   * @param campaignId 招新活动ID
   * @param applicationId 申请表ID
   * @param interviewerId 面试官ID
   * @param status 面试状态
   * @return 面试列表
   */
  @GetMapping("/interviews")
  @SaCheckPermission("interview:list")
  public Result<?> list(
      @RequestParam(required = false) Integer campaignId,
      @RequestParam(required = false) Integer applicationId,
      @RequestParam(required = false) Integer interviewerId,
      @RequestParam(required = false) String status,
      @RequestParam(required = false) Long page,
      @RequestParam(required = false) Long pageSize) {
    // 不带分页参数的选择器及旧客户端仍使用完整数组。
    if (page != null || pageSize != null) {
      return interviewService.page(campaignId, applicationId, interviewerId, status, page, pageSize);
    }
    return interviewService.list(campaignId, applicationId, interviewerId, status);
  }

  /**
   * 创建面试
   *
   * @param request 创建面试请求
   * @return 操作结果
   */
  @PostMapping("/interviews")
  @SaCheckPermission("interview:create")
  public Result<String> create(@Valid @RequestBody RequestCreateInterviewDTO request) {
    return interviewService.create(request);
  }

  /**
   * 获取面试详情
   *
   * @param interviewId 面试ID
   * @return 面试详情
   */
  @GetMapping("/interviews/{interviewId}")
  @SaCheckPermission("interview:detail")
  public Result<Interview> detail(@PathVariable Integer interviewId) {
    return interviewService.detail(interviewId);
  }

  /**
   * 更新面试信息
   *
   * @param interviewId 面试ID
   * @param request 更新面试请求
   * @return 操作结果
   */
  @PatchMapping("/interviews/{interviewId}")
  @SaCheckPermission("interview:update")
  public Result<String> update(
      @PathVariable Integer interviewId, @Valid @RequestBody RequestUpdateInterviewDTO request) {
    return interviewService.update(interviewId, request);
  }

  /**
   * 确认面试
   *
   * @param interviewId 面试ID
   * @return 操作结果
   */
  @PostMapping("/interviews/{interviewId}/confirm")
  @SaCheckPermission("interview:confirm")
  public Result<String> confirm(@PathVariable Integer interviewId) {
    return interviewService.confirm(interviewId);
  }

  /**
   * 提交面试反馈
   *
   * @param interviewId 面试ID
   * @param request 面试反馈请求
   * @return 操作结果
   */
  @PostMapping("/interviews/{interviewId}/feedback")
  @SaCheckPermission("interview:feedback")
  public Result<String> feedback(
      @PathVariable Integer interviewId, @Valid @RequestBody RequestInterviewFeedbackDTO request) {
    return interviewService.feedback(interviewId, request);
  }

  @PatchMapping("/interviews/{interviewId}/feedback-draft")
  @SaCheckPermission("interview:feedback")
  public Result<String> saveFeedbackDraft(
      @PathVariable Integer interviewId, @RequestBody RequestInterviewFeedbackDTO request) {
    return interviewService.saveFeedbackDraft(interviewId, request);
  }

  @PostMapping("/interviews/{interviewId}/feedback-submit")
  @SaCheckPermission("interview:feedback")
  public Result<String> submitFeedback(
      @PathVariable Integer interviewId, @RequestBody RequestInterviewFeedbackDTO request) {
    return interviewService.submitFeedback(interviewId, request);
  }

  @PostMapping("/interviews/{interviewId}/feedback-withdraw")
  @SaCheckPermission("interview:feedback")
  public Result<String> withdrawFeedback(@PathVariable Integer interviewId) {
    return interviewService.withdrawFeedback(interviewId);
  }

  @GetMapping("/interviews/{interviewId}/group-feedbacks")
  @SaCheckPermission("interview:feedback")
  public Result<List<InterviewFeedback>> groupFeedbacks(@PathVariable Integer interviewId) {
    return interviewService.getGroupFeedbacks(interviewId);
  }

  /**
   * 完成面试
   *
   * @param interviewId 面试ID
   * @return 操作结果
   */
  @PostMapping("/interviews/{interviewId}/complete")
  @SaCheckPermission("interview:complete")
  public Result<String> complete(@PathVariable Integer interviewId) {
    return interviewService.complete(interviewId);
  }

  /**
   * 获取面试反馈列表
   *
   * @param interviewId 面试ID
   * @return 面试反馈列表
   */
  @GetMapping("/interviews/{interviewId}/feedbacks")
  @SaCheckPermission("interview:detail")
  public Result<List<InterviewFeedback>> feedbacks(@PathVariable Integer interviewId) {
    return interviewService.getFeedbacks(interviewId);
  }

  @GetMapping("/interviews/{interviewId}/feedback-revisions")
  @SaCheckPermission("interview:detail")
  public Result<List<InterviewFeedbackRevision>> feedbackRevisions(@PathVariable Integer interviewId) {
    return interviewService.getFeedbackRevisions(interviewId);
  }
}
