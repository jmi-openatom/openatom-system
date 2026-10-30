package edu.jmi.openatom.server.openatomsystem.dto;

import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

/** 管理员指定奖品领取人 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class RequestAssignLotteryDTO {
  @NotNull(message = "请选择奖品")
  @Positive(message = "奖品ID不合法")
  private Integer prizeId;

  @NotNull(message = "请选择领取人")
  @Positive(message = "参与记录ID不合法")
  private Integer submissionId;
}
