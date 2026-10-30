package edu.jmi.openatom.server.openatomsystem.service.impl;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

import edu.jmi.openatom.server.openatomsystem.common.Result;
import edu.jmi.openatom.server.openatomsystem.dto.RequestAssignLotteryDTO;
import edu.jmi.openatom.server.openatomsystem.dto.RequestDrawLotteryDTO;
import edu.jmi.openatom.server.openatomsystem.entity.*;
import edu.jmi.openatom.server.openatomsystem.mapper.*;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

@ExtendWith(MockitoExtension.class)
class LotteryServiceImplTest {
  @Mock private LotteryCampaignMapper campaignMapper;
  @Mock private LotteryPrizeMapper prizeMapper;
  @Mock private LotteryWinnerMapper winnerMapper;
  @Mock private ClubMapper clubMapper;
  @Mock private SiteFormMapper formMapper;
  @Mock private FormSubmissionMapper submissionMapper;
  @Mock private UserMapper userMapper;

  private LotteryServiceImpl service;
  private LotteryCampaign campaign;
  private final List<LotteryWinner> winners = new ArrayList<>();

  @BeforeEach
  void setUp() {
    service = new LotteryServiceImpl(campaignMapper, prizeMapper, winnerMapper,
        clubMapper, formMapper, submissionMapper, userMapper);
    campaign = LotteryCampaign.builder().id(1).clubId(2).formId(3).status("open").build();
    lenient().when(campaignMapper.selectByIdForUpdate(1)).thenReturn(campaign);
    lenient().when(campaignMapper.selectById(1)).thenReturn(campaign);
    lenient().when(prizeMapper.selectByLotteryId(1)).thenReturn(List.of(
        LotteryPrize.builder().id(10).lotteryId(1).name("键盘").quantity(2).build(),
        LotteryPrize.builder().id(11).lotteryId(1).name("鼠标").quantity(1).build()));
    lenient().when(winnerMapper.selectByLotteryId(1)).thenAnswer(invocation -> new ArrayList<>(winners));
    lenient().when(winnerMapper.insert(any(LotteryWinner.class))).thenAnswer(invocation -> {
      LotteryWinner winner = invocation.getArgument(0);
      winner.setId(winners.size() + 1);
      winners.add(winner);
      return 1;
    });
  }

  @Test
  void randomDrawExcludesAllSubmissionsOfPreviousWinner() {
    winners.add(LotteryWinner.builder().submissionId(100).userId(7).prizeId(10).build());
    when(submissionMapper.selectByFormIdOrdered(3))
        .thenReturn(List.of(submission(101, 7), submission(102, 8)));

    var result = service.draw(1, RequestDrawLotteryDTO.builder().prizeId(11).build());

    assertEquals(Result.SUCCESS_CODE, result.getCode());
    assertEquals(8, result.getData().getUserId());
    assertEquals(102, result.getData().getSubmissionId());
    verify(campaignMapper).selectByIdForUpdate(1);
  }

  @Test
  void manualAssignmentPreservesRecipientAndPreventsAnotherPrizeForSameUser() {
    FormSubmission recipient = submission(101, 7);
    when(submissionMapper.selectById(101)).thenReturn(recipient);
    when(submissionMapper.selectById(102)).thenReturn(submission(102, 7));
    when(userMapper.selectById(7)).thenReturn(User.builder().id(7).realName("小林").build());

    var result = service.assign(1, assignment(10, 101));
    var duplicate = service.assign(1, assignment(11, 102));

    assertEquals(Result.SUCCESS_CODE, result.getCode());
    assertEquals("小林", result.getData().getWinnerName());
    assertEquals(10, result.getData().getPrizeId());
    assertEquals(400, duplicate.getCode());
    assertTrue(duplicate.getMessage().contains("只能中奖一次"));
    verify(winnerMapper, times(1)).insert(any(LotteryWinner.class));
  }

  @Test
  void assignedWinnerCannotBeRandomlyDrawnAgain() {
    FormSubmission recipient = submission(101, 7);
    when(submissionMapper.selectById(101)).thenReturn(recipient);
    when(submissionMapper.selectByFormIdOrdered(3)).thenReturn(List.of(recipient, submission(102, 7)));
    assertEquals(0, service.assign(1, assignment(10, 101)).getCode());

    assertEquals(400, service.draw(1, null).getCode());
    assertEquals(1, winners.size());
  }

  @Test
  void randomWinnerCannotReceiveManualAssignmentThroughAnotherSubmission() {
    when(submissionMapper.selectByFormIdOrdered(3)).thenReturn(List.of(submission(101, 7)));
    when(submissionMapper.selectById(102)).thenReturn(submission(102, 7));
    assertEquals(0, service.draw(1, null).getCode());

    assertEquals(400, service.assign(1, assignment(11, 102)).getCode());
    assertEquals(1, winners.size());
  }

  @Test
  void anonymousWinnerIsExcludedByNormalizedContact() {
    winners.add(LotteryWinner.builder().submissionId(100).prizeId(10)
        .winnerContact("person@EXAMPLE.com").build());
    FormSubmission duplicate = anonymous(101, " PERSON@example.COM ");
    when(submissionMapper.selectById(101)).thenReturn(duplicate);
    when(submissionMapper.selectByFormIdOrdered(3)).thenReturn(List.of(duplicate));

    assertEquals(400, service.assign(1, assignment(11, 101)).getCode());
    assertEquals(400, service.draw(1, null).getCode());
    verify(winnerMapper, never()).insert(any(LotteryWinner.class));
  }

  @Test
  void candidatesAndCountDeduplicatePeopleAndExcludeInvalidEntries() {
    FormSubmission withdrawn = submission(106, 9);
    withdrawn.setStatus("withdrawn");
    FormSubmission unidentified = anonymous(107, null);
    FormSubmission legacy = anonymous(108, null);
    legacy.setFormData("{\"studentId\":\"20260001\"}");
    when(submissionMapper.selectByFormIdOrdered(3)).thenReturn(List.of(
        submission(101, 7), submission(102, 7), submission(103, 8),
        anonymous(104, "alice@example.com"), anonymous(105, "ALICE@example.com"),
        withdrawn, unidentified, legacy));

    var detail = service.detail(1).getData();

    assertEquals(4, detail.getLottery().getParticipantCount());
    assertEquals(List.of(101, 103, 104, 108), detail.getEligibleParticipants().stream()
        .map(participant -> participant.getSubmissionId()).toList());
  }

  @Test
  void screenRollsOnlyUnwonPeopleAndKeepsWinnerHistory() {
    FormSubmission previous = submission(100, 7);
    winners.add(LotteryWinner.builder().submissionId(100).userId(7).prizeId(10)
        .winnerName("已中奖者").build());
    when(submissionMapper.selectBatchIds(anyCollection())).thenReturn(List.of(previous));
    when(submissionMapper.selectByFormIdOrdered(3)).thenReturn(List.of(previous, submission(101, 8)));

    var screen = service.screen(1).getData();

    assertEquals(List.of("参与者101"), screen.getParticipantNames());
    assertEquals("已中奖者", screen.getLatestWinner().getWinnerName());
    assertEquals(2, screen.getLottery().getParticipantCount());
  }

  @Test
  void assignmentRejectsOtherFormAndWithdrawnSubmission() {
    FormSubmission otherForm = submission(101, 7);
    otherForm.setFormId(99);
    FormSubmission withdrawn = submission(102, 8);
    withdrawn.setStatus("withdrawn");
    when(submissionMapper.selectById(101)).thenReturn(otherForm);
    when(submissionMapper.selectById(102)).thenReturn(withdrawn);

    assertEquals(400, service.assign(1, assignment(10, 101)).getCode());
    assertEquals(400, service.assign(1, assignment(10, 102)).getCode());
    assertEquals(400, service.assign(1, assignment(10, 999)).getCode());
    verify(winnerMapper, never()).insert(any(LotteryWinner.class));
  }

  @Test
  void assignmentRejectsMissingPrizeOrRecipient() {
    assertEquals(400, service.assign(1, null).getCode());
    assertEquals(400, service.assign(1, assignment(null, 101)).getCode());
    assertEquals(400, service.assign(1, assignment(10, null)).getCode());
    verifyNoInteractions(winnerMapper);
  }

  @Test
  void assignmentRejectsSoldOutOrForeignPrize() {
    winners.add(LotteryWinner.builder().submissionId(100).userId(9).prizeId(11).build());

    assertEquals(400, service.assign(1, assignment(11, 101)).getCode());
    assertEquals(400, service.assign(1, assignment(999, 101)).getCode());
    verify(winnerMapper, never()).insert(any(LotteryWinner.class));
  }

  @Test
  void draftAndClosedCampaignsCannotAward() {
    for (String status : List.of("draft", "closed")) {
      campaign.setStatus(status);
      assertEquals(400, service.assign(1, assignment(10, 101)).getCode());
      assertEquals(400, service.draw(1, null).getCode());
    }
    verifyNoInteractions(winnerMapper);
  }

  @Test
  void missingCampaignCannotAward() {
    assertEquals(404, service.draw(999, null).getCode());
    assertEquals(404, service.assign(999, assignment(10, 101)).getCode());
    verifyNoInteractions(winnerMapper);
  }

  @Test
  void anonymousAssignmentStoresSnapshotAndUsesStock() {
    FormSubmission recipient = anonymous(101, "13800000000");
    recipient.setAnonymousName("小陈");
    when(submissionMapper.selectById(101)).thenReturn(recipient);
    var result = service.assign(1, assignment(11, 101));
    assertEquals(0, result.getCode());
    assertEquals("小陈", result.getData().getWinnerName());
    assertEquals("13800000000", result.getData().getWinnerContact());
    assertNotNull(result.getData().getWonAt());
    assertEquals(400, service.assign(1, assignment(11, 102)).getCode());
    ArgumentCaptor<LotteryWinner> inserted = ArgumentCaptor.forClass(LotteryWinner.class);
    verify(winnerMapper).insert(inserted.capture());
    assertEquals(101, inserted.getValue().getSubmissionId());
  }

  private FormSubmission submission(int id, Integer userId) {
    return FormSubmission.builder().id(id).formId(3).clubId(2)
        .userId(userId).formData("{}").status("submitted").build();
  }

  private FormSubmission anonymous(int id, String contact) {
    FormSubmission submission = submission(id, null);
    submission.setAnonymousContact(contact);
    return submission;
  }

  private RequestAssignLotteryDTO assignment(Integer prizeId, Integer submissionId) {
    return RequestAssignLotteryDTO.builder().prizeId(prizeId).submissionId(submissionId).build();
  }
}
