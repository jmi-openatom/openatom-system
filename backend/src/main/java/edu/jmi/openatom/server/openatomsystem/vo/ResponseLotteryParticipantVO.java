package edu.jmi.openatom.server.openatomsystem.vo;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

/** 管理端可领取奖品的参与者 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class ResponseLotteryParticipantVO {
  private Integer submissionId;
  private Integer userId;
  private String name;
  private String account;
  private String contact;
}
