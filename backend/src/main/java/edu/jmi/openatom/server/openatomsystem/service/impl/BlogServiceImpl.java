package edu.jmi.openatom.server.openatomsystem.service.impl;

import cn.dev33.satoken.stp.StpUtil;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import edu.jmi.openatom.server.openatomsystem.common.Jsons;
import edu.jmi.openatom.server.openatomsystem.common.Result;
import edu.jmi.openatom.server.openatomsystem.common.Times;
import edu.jmi.openatom.server.openatomsystem.common.web.PageRequests;
import edu.jmi.openatom.server.openatomsystem.dto.RequestBlogInteractionDTO;
import edu.jmi.openatom.server.openatomsystem.dto.RequestCreateBlogArticleDTO;
import edu.jmi.openatom.server.openatomsystem.dto.RequestCreateBlogCommentDTO;
import edu.jmi.openatom.server.openatomsystem.dto.RequestReviewBlogArticleDTO;
import edu.jmi.openatom.server.openatomsystem.dto.RequestUpdateBlogArticleDTO;
import edu.jmi.openatom.server.openatomsystem.entity.BlogArticle;
import edu.jmi.openatom.server.openatomsystem.entity.BlogArticleInteraction;
import edu.jmi.openatom.server.openatomsystem.entity.BlogComment;
import edu.jmi.openatom.server.openatomsystem.entity.CommentInteraction;
import edu.jmi.openatom.server.openatomsystem.entity.CommentReport;
import edu.jmi.openatom.server.openatomsystem.entity.Club;
import edu.jmi.openatom.server.openatomsystem.entity.User;
import edu.jmi.openatom.server.openatomsystem.mapper.BlogArticleMapper;
import edu.jmi.openatom.server.openatomsystem.mapper.BlogArticleInteractionMapper;
import edu.jmi.openatom.server.openatomsystem.mapper.BlogCommentMapper;
import edu.jmi.openatom.server.openatomsystem.mapper.CommentInteractionMapper;
import edu.jmi.openatom.server.openatomsystem.mapper.CommentReportMapper;
import edu.jmi.openatom.server.openatomsystem.mapper.ClubMapper;
import edu.jmi.openatom.server.openatomsystem.mapper.ClubMembershipMapper;
import edu.jmi.openatom.server.openatomsystem.mapper.UserMapper;
import edu.jmi.openatom.server.openatomsystem.service.BlogService;
import edu.jmi.openatom.server.openatomsystem.service.NotificationService;
import edu.jmi.openatom.server.openatomsystem.service.PointService;
import edu.jmi.openatom.server.openatomsystem.vo.PageDataVO;
import edu.jmi.openatom.server.openatomsystem.vo.ResponseBlogArticleVO;
import edu.jmi.openatom.server.openatomsystem.vo.ResponseBlogCommentVO;
import edu.jmi.openatom.server.openatomsystem.vo.ResponseBlogInteractionVO;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.function.Function;
import java.util.stream.Collectors;
import java.util.stream.Stream;
import java.util.Set;
import java.util.HashSet;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * 博客服务实现
 *
 * <p>负责公开浏览、正式成员发布和管理员管控的完整博客业务链路
 */
@Service
@RequiredArgsConstructor
public class BlogServiceImpl implements BlogService {
  private static final String DEFAULT_CLUB_CODE = "JMI-OPENATOM";
  private static final List<String> AUTHOR_STATUSES = List.of("draft", "pending", "published");
  private static final List<String> ADMIN_STATUSES =
      List.of("draft", "pending", "published", "hidden", "rejected");
  private static final List<String> COMMENT_STATUSES = List.of("visible", "hidden");
  private static final List<String> INTERACTION_TYPES = List.of("like", "favorite", "share");
  private static final String COMMENT_TARGET = "blog";
  private static final int COMMENT_PREVIEW_SIZE = 3;
  private static final Pattern MENTION_PATTERN =
      Pattern.compile("(?<![\\p{L}\\p{N}_])@([\\p{L}\\p{N}_-]{1,32})");

  private final BlogArticleMapper blogArticleMapper;
  private final BlogArticleInteractionMapper blogArticleInteractionMapper;
  private final BlogCommentMapper blogCommentMapper;
  private final CommentInteractionMapper commentInteractionMapper;
  private final CommentReportMapper commentReportMapper;
  private final ClubMapper clubMapper;
  private final ClubMembershipMapper clubMembershipMapper;
  private final UserMapper userMapper;
  private final PointService pointService;
  private final NotificationService notificationService;

  @Override
  public Result<PageDataVO<ResponseBlogArticleVO>> publicArticles(
      String keyword, String category, String tag, Boolean featured, Long page, Long pageSize) {
    Page<BlogArticle> articlePage =
        blogArticleMapper.selectPageByConditions(
            new Page<>(PageRequests.page(page), PageRequests.pageSize(pageSize)),
            null,
            keyword,
            category,
            tag,
            null,
            featured,
            true);
    return Result.success(toPage(articlePage));
  }

  @Override
  public Result<ResponseBlogArticleVO> publicDetail(Integer articleId) {
    BlogArticle article = blogArticleMapper.selectPublishedById(articleId);
    if (article == null) return Result.error(404, "文章不存在或未发布");
    blogArticleMapper.incrementViewCount(articleId);
    article.setViewCount((article.getViewCount() == null ? 0 : article.getViewCount()) + 1);
    return Result.success(toResponse(article, userMap(List.of(article)), commentCount(article.getId())));
  }

  @Override
  public Result<List<String>> publicCategories() {
    List<String> categories =
        blogArticleMapper.selectPublishedWithCategory().stream()
            .map(BlogArticle::getCategory)
            .filter(value -> value != null && !value.isBlank())
            .map(String::trim)
            .distinct()
            .toList();
    return Result.success(categories);
  }

  @Override
  public Result<PageDataVO<ResponseBlogCommentVO>> publicComments(
      Integer articleId, String sort, Long page, Long pageSize) {
    if (blogArticleMapper.selectPublishedById(articleId) == null) {
      return Result.error(404, "文章不存在或未发布");
    }
    String normalizedSort = "oldest".equals(sort) ? "oldest" : "latest";
    Page<BlogComment> roots = blogCommentMapper.selectVisibleRootPage(
        new Page<>(PageRequests.page(page), PageRequests.pageSize(pageSize)), articleId, normalizedSort);
    List<Integer> rootIds = roots.getRecords().stream().map(BlogComment::getId).toList();
    List<BlogComment> replies = rootIds.isEmpty() ? List.of()
        : blogCommentMapper.selectReplyPreviews(articleId, rootIds, COMMENT_PREVIEW_SIZE);
    Map<Integer, Long> replyCounts = replies.stream().collect(
        Collectors.toMap(BlogComment::getRootId, BlogComment::getThreadReplyCount, (first, ignored) -> first));
    return Result.success(PageDataVO.<ResponseBlogCommentVO>builder()
        .list(toCommentThreads(roots.getRecords(), replies, replyCounts))
        .page(roots.getCurrent()).pageSize(roots.getSize()).total(roots.getTotal()).build());
  }

  @Override
  public Result<PageDataVO<ResponseBlogCommentVO>> publicCommentReplies(
      Integer articleId, Integer rootId, Long page, Long pageSize) {
    BlogComment root = blogCommentMapper.selectById(rootId);
    if (root == null || !Objects.equals(root.getArticleId(), articleId)
        || root.getParentId() != null || !"visible".equals(root.getStatus())) {
      return Result.error(404, "评论讨论不存在或不可见");
    }
    Page<BlogComment> replies = blogCommentMapper.selectVisibleReplyPage(
        new Page<>(PageRequests.page(page), PageRequests.pageSize(pageSize)), articleId, rootId);
    return Result.success(PageDataVO.<ResponseBlogCommentVO>builder()
        .list(toCommentResponseList(replies.getRecords()))
        .page(replies.getCurrent()).pageSize(replies.getSize()).total(replies.getTotal()).build());
  }

  @Override
  @Transactional(rollbackFor = Exception.class)
  public Result<ResponseBlogCommentVO> createComment(
      Integer articleId, RequestCreateBlogCommentDTO request) {
    if (!StpUtil.isLogin()) return Result.error(401, "请先登录后再评论");
    BlogArticle article = blogArticleMapper.selectPublishedById(articleId);
    if (article == null) {
      return Result.error(404, "文章不存在或未发布");
    }
    if (Boolean.FALSE.equals(article.getCommentsEnabled())) {
      return Result.error(403, "作者已关闭这篇文章的评论区");
    }
    String content = trimToNull(request == null ? null : request.getContent());
    if (content == null) return Result.error(400, "评论内容不能为空");
    if (content.length() > 1000) return Result.error(400, "评论内容不能超过1000字");
    Integer parentId = request == null ? null : request.getParentId();
    BlogComment parent = null;
    if (parentId != null) {
      parent = blogCommentMapper.selectById(parentId);
      BlogComment root = parent == null || parent.getRootId() == null
          ? parent : blogCommentMapper.selectById(parent.getRootId());
      if (parent == null
          || !Objects.equals(parent.getArticleId(), articleId)
          || !"visible".equals(parent.getStatus())
          || root == null
          || !"visible".equals(root.getStatus())) {
        return Result.error(404, "要回复的评论不存在或不可见");
      }
    }
    BlogComment comment =
        BlogComment.builder()
            .articleId(articleId)
            .userId(StpUtil.getLoginIdAsInt())
            .parentId(parentId)
            .rootId(parent == null ? null : (parent.getRootId() == null ? parent.getId() : parent.getRootId()))
            .content(content)
            .status("visible")
            .likeCount(0)
            .build();
    int row = blogCommentMapper.insert(comment);
    if (row > 0 && parent != null && !Objects.equals(parent.getUserId(), comment.getUserId())) {
      notificationService.sendToUser(parent.getUserId(), "你的评论收到新回复",
          displayName(userMapper.selectById(comment.getUserId())) + " 回复了你：" + content, "comment");
    }
    if (row > 0) notifyMentionedUsers(content, comment.getUserId(), parent == null ? null : parent.getUserId());
    return row > 0
        ? Result.success(toCommentResponseList(List.of(comment)).get(0), "评论已发布")
        : Result.error("评论发布失败");
  }

  @Override
  @Transactional(rollbackFor = Exception.class)
  public Result<ResponseBlogCommentVO> toggleCommentLike(Integer articleId, Integer commentId) {
    if (!StpUtil.isLogin()) return Result.error(401, "请先登录后点赞");
    BlogComment comment = visibleBlogComment(articleId, commentId);
    if (comment == null) return Result.error(404, "评论不存在或不可见");
    Integer userId = StpUtil.getLoginIdAsInt();
    CommentInteraction existing = commentInteractionMapper.selectOne(COMMENT_TARGET, commentId.longValue(), userId);
    int delta;
    if (existing == null) {
      commentInteractionMapper.insert(CommentInteraction.builder().targetType(COMMENT_TARGET)
          .commentId(commentId.longValue()).userId(userId).build());
      delta = 1;
    } else {
      commentInteractionMapper.deleteById(existing.getId());
      delta = -1;
    }
    blogCommentMapper.updateLikeCount(commentId, delta);
    return Result.success(toCommentResponseList(List.of(blogCommentMapper.selectById(commentId))).get(0));
  }

  @Override
  @Transactional(rollbackFor = Exception.class)
  public Result<String> deleteOwnComment(Integer articleId, Integer commentId) {
    if (!StpUtil.isLogin()) return Result.error(401, "请先登录");
    BlogComment comment = visibleBlogComment(articleId, commentId);
    if (comment == null) return Result.error(404, "评论不存在或不可见");
    if (!Objects.equals(comment.getUserId(), StpUtil.getLoginIdAsInt())) {
      return Result.error(403, "只能删除自己的评论");
    }
    comment.setStatus("deleted");
    return blogCommentMapper.updateById(comment) > 0
        ? Result.success("评论已删除") : Result.error("评论删除失败");
  }

  @Override
  @Transactional(rollbackFor = Exception.class)
  public Result<String> reportComment(Integer articleId, Integer commentId, String reason) {
    if (!StpUtil.isLogin()) return Result.error(401, "请先登录");
    BlogComment comment = visibleBlogComment(articleId, commentId);
    if (comment == null) return Result.error(404, "评论不存在或不可见");
    Integer userId = StpUtil.getLoginIdAsInt();
    if (Objects.equals(comment.getUserId(), userId)) return Result.error(400, "不能举报自己的评论");
    if (commentReportMapper.selectOne(COMMENT_TARGET, commentId.longValue(), userId) != null) {
      return Result.error(409, "你已经举报过这条评论");
    }
    String normalizedReason = trimToNull(reason);
    if (normalizedReason == null) return Result.error(400, "请填写举报原因");
    commentReportMapper.insert(CommentReport.builder().targetType(COMMENT_TARGET)
        .commentId(commentId.longValue()).reporterUserId(userId).reason(normalizedReason)
        .status("pending").build());
    return Result.success("举报已提交");
  }

  @Override
  @Transactional(rollbackFor = Exception.class)
  public Result<ResponseBlogArticleVO> likeArticle(
      Integer articleId, RequestBlogInteractionDTO request) {
    return recordInteraction(articleId, "like", request, false);
  }

  @Override
  @Transactional(rollbackFor = Exception.class)
  public Result<ResponseBlogArticleVO> favoriteArticle(
      Integer articleId, RequestBlogInteractionDTO request) {
    return recordInteraction(articleId, "favorite", request, false);
  }

  @Override
  @Transactional(rollbackFor = Exception.class)
  public Result<ResponseBlogArticleVO> shareArticle(
      Integer articleId, RequestBlogInteractionDTO request) {
    return recordInteraction(articleId, "share", request, true);
  }

  @Override
  public Result<PageDataVO<ResponseBlogArticleVO>> myArticles(
      String status, Long page, Long pageSize) {
    if (!StpUtil.isLogin()) return Result.error(401, "请先登录");
    Page<BlogArticle> articlePage =
        blogArticleMapper.selectPageByConditions(
            new Page<>(PageRequests.page(page), PageRequests.pageSize(pageSize)),
            status,
            null,
            null,
            null,
            StpUtil.getLoginIdAsInt(),
            null,
            false);
    return Result.success(toPage(articlePage));
  }

  @Override
  @Transactional(rollbackFor = Exception.class)
  public Result<ResponseBlogArticleVO> createArticle(RequestCreateBlogArticleDTO request) {
    if (request == null) return Result.error(400, "文章内容不能为空");
    Result<Club> clubResult = requireAuthorClub();
    if (clubResult.getCode() != Result.SUCCESS_CODE) {
      return Result.error(clubResult.getCode(), clubResult.getMessage());
    }
    String title = trimToNull(request == null ? null : request.getTitle());
    String content = trimToNull(request == null ? null : request.getContentMarkdown());
    if (title == null) return Result.error(400, "文章标题不能为空");
    if (content == null) return Result.error(400, "文章正文不能为空");
    String status = normalizeAuthorStatus(request.getStatus());
    if (status == null) return Result.error(400, "文章状态不合法");
    BlogArticle article =
        BlogArticle.builder()
            .clubId(clubResult.getData().getId())
            .authorId(StpUtil.getLoginIdAsInt())
            .title(title)
            .summary(normalizeSummary(request.getSummary(), content))
            .contentMarkdown(content)
            .coverUrl(trimToNull(request.getCoverUrl()))
            .category(trimToNull(request.getCategory()))
            .tags(Jsons.stringify(normalizeTags(request.getTags())))
            .status(status)
            .featured(false)
            .commentsEnabled(!Boolean.FALSE.equals(request.getCommentsEnabled()))
            .viewCount(0)
            .likeCount(0)
            .favoriteCount(0)
            .shareCount(0)
            .publishedAt(null)
            .build();
    int row = blogArticleMapper.insert(article);
    if (row <= 0) return Result.error("文章保存失败");
    return Result.success(
        toResponse(article, userMap(List.of(article)), 0L),
        "pending".equals(status) ? "文章已提交审核" : "文章保存成功");
  }

  @Override
  @Transactional(rollbackFor = Exception.class)
  public Result<String> updateOwnArticle(Integer articleId, RequestUpdateBlogArticleDTO request) {
    if (request == null) return Result.error(400, "文章内容不能为空");
    BlogArticle article = findOwnArticle(articleId);
    if (article == null) return Result.error(404, "文章不存在");
    Result<Club> clubResult = requireAuthorClub();
    if (clubResult.getCode() != Result.SUCCESS_CODE) {
      return Result.error(clubResult.getCode(), clubResult.getMessage());
    }
    if (request.getTitle() != null) {
      String title = trimToNull(request.getTitle());
      if (title == null) return Result.error(400, "文章标题不能为空");
      article.setTitle(title);
    }
    if (request.getContentMarkdown() != null) {
      String content = trimToNull(request.getContentMarkdown());
      if (content == null) return Result.error(400, "文章正文不能为空");
      article.setContentMarkdown(content);
      if (request.getSummary() == null) {
        article.setSummary(normalizeSummary(article.getSummary(), content));
      }
    }
    if (request.getSummary() != null) {
      article.setSummary(normalizeSummary(request.getSummary(), article.getContentMarkdown()));
    }
    if (request.getCoverUrl() != null) article.setCoverUrl(trimToNull(request.getCoverUrl()));
    if (request.getCategory() != null) article.setCategory(trimToNull(request.getCategory()));
    if (request.getTags() != null) article.setTags(Jsons.stringify(normalizeTags(request.getTags())));
    if (request.getCommentsEnabled() != null) {
      article.setCommentsEnabled(request.getCommentsEnabled());
    }
    boolean submittedForReview = false;
    if (request.getStatus() != null) {
      if ("hidden".equals(article.getStatus())) {
        return Result.error(403, "文章已被管理员隐藏，不能自行发布");
      }
      String status = normalizeAuthorStatus(request.getStatus());
      if (status == null) return Result.error(400, "文章状态不合法");
      article.setStatus(status);
      if ("pending".equals(status)) {
        article.setRejectReason(null);
        submittedForReview = true;
      }
    }
    int row = blogArticleMapper.updateById(article);
    return row > 0
        ? Result.success(submittedForReview ? "文章已提交审核" : "文章已保存")
        : Result.error("文章保存失败");
  }

  @Override
  @Transactional(rollbackFor = Exception.class)
  public Result<String> publishOwnArticle(Integer articleId) {
    BlogArticle article = findOwnArticle(articleId);
    if (article == null) return Result.error(404, "文章不存在");
    Result<Club> clubResult = requireAuthorClub();
    if (clubResult.getCode() != Result.SUCCESS_CODE) {
      return Result.error(clubResult.getCode(), clubResult.getMessage());
    }
    if ("hidden".equals(article.getStatus())) {
      return Result.error(403, "文章已被管理员隐藏，不能自行发布");
    }
    article.setStatus("pending");
    article.setRejectReason(null);
    int row = blogArticleMapper.updateById(article);
    return row > 0 ? Result.success("文章已提交审核") : Result.error("文章提交审核失败");
  }

  @Override
  @Transactional(rollbackFor = Exception.class)
  public Result<String> deleteOwnArticle(Integer articleId) {
    BlogArticle article = findOwnArticle(articleId);
    if (article == null) return Result.error(404, "文章不存在");
    blogCommentMapper.deleteByArticleId(articleId);
    blogArticleInteractionMapper.deleteByArticleId(articleId);
    int row = blogArticleMapper.deleteById(articleId);
    return row > 0 ? Result.success("文章已删除") : Result.error("文章删除失败");
  }

  @Override
  public Result<PageDataVO<ResponseBlogArticleVO>> adminArticles(
      String status, String keyword, Long page, Long pageSize) {
    Page<BlogArticle> articlePage =
        blogArticleMapper.selectPageByConditions(
            new Page<>(PageRequests.page(page), PageRequests.pageSize(pageSize)),
            status,
            keyword,
            null,
            null,
            null,
            null,
            false);
    return Result.success(toPage(articlePage));
  }

  @Override
  @Transactional(rollbackFor = Exception.class)
  public Result<String> adminReviewArticle(Integer articleId, RequestReviewBlogArticleDTO request) {
    if (request == null) return Result.error(400, "审核内容不能为空");
    BlogArticle article = articleId == null ? null : blogArticleMapper.selectById(articleId);
    if (article == null) return Result.error(404, "文章不存在");
    String oldStatus = article.getStatus();
    if (request.getFeatured() != null) article.setFeatured(request.getFeatured());
    String nextStatus = null;
    if (request.getStatus() != null && !request.getStatus().isBlank()) {
      nextStatus = request.getStatus().trim();
      if (!ADMIN_STATUSES.contains(nextStatus)) return Result.error(400, "文章状态不合法");
      if ("rejected".equals(nextStatus) && trimToNull(request.getReason()) == null) {
        return Result.error(400, "驳回文章需要填写原因");
      }
      article.setStatus(nextStatus);
      article.setReviewedBy(StpUtil.getLoginIdAsInt());
      article.setReviewedAt(Times.now());
      article.setRejectReason(
          List.of("hidden", "rejected").contains(nextStatus) ? trimToNull(request.getReason()) : null);
      if ("published".equals(nextStatus) && article.getPublishedAt() == null) {
        article.setPublishedAt(Times.now());
      }
    }
    int row = blogArticleMapper.updateById(article);
    if (row > 0 && "published".equals(nextStatus) && !"published".equals(oldStatus)) {
      pointService.grantBlogPublishPoints(
          article.getAuthorId(), article.getId(), article.getTitle(), StpUtil.getLoginIdAsInt());
    }
    return row > 0 ? Result.success("文章状态已更新") : Result.error("文章状态更新失败");
  }

  @Override
  @Transactional(rollbackFor = Exception.class)
  public Result<String> adminDeleteArticle(Integer articleId) {
    if (blogArticleMapper.selectById(articleId) == null) return Result.error(404, "文章不存在");
    blogCommentMapper.deleteByArticleId(articleId);
    blogArticleInteractionMapper.deleteByArticleId(articleId);
    int row = blogArticleMapper.deleteById(articleId);
    return row > 0 ? Result.success("文章已删除") : Result.error("文章删除失败");
  }

  @Override
  public Result<List<ResponseBlogCommentVO>> adminComments(Integer articleId) {
    if (blogArticleMapper.selectById(articleId) == null) return Result.error(404, "文章不存在");
    List<ResponseBlogCommentVO> comments =
        toCommentResponseList(blogCommentMapper.selectByArticleIdOrdered(articleId));
    List<CommentReport> reports = commentReportMapper.selectPendingByComments(COMMENT_TARGET,
        comments.stream().map(comment -> comment.getId().longValue()).toList());
    Map<Long, List<CommentReport>> reportsByComment = reports.stream()
        .collect(Collectors.groupingBy(CommentReport::getCommentId));
    comments.forEach(comment -> {
      List<CommentReport> commentReports =
          reportsByComment.getOrDefault(comment.getId().longValue(), List.of());
      comment.setReportCount(commentReports.size());
      comment.setReportReasons(commentReports.stream().map(CommentReport::getReason).toList());
    });
    return Result.success(comments);
  }

  @Override
  @Transactional(rollbackFor = Exception.class)
  public Result<String> adminUpdateCommentStatus(Integer commentId, String status) {
    BlogComment comment = commentId == null ? null : blogCommentMapper.selectById(commentId);
    if (comment == null) return Result.error(404, "评论不存在");
    String normalized = trimToNull(status);
    if (!COMMENT_STATUSES.contains(normalized)) return Result.error(400, "评论状态不合法");
    comment.setStatus(normalized);
    int row = blogCommentMapper.updateById(comment);
    if (row > 0 && "hidden".equals(normalized)) {
      commentReportMapper.resolveByComment(COMMENT_TARGET, commentId.longValue());
    }
    return row > 0 ? Result.success("评论状态已更新") : Result.error("评论状态更新失败");
  }

  @Override
  @Transactional(rollbackFor = Exception.class)
  public Result<String> adminBatchUpdateCommentStatus(List<Long> commentIds, String status) {
    String normalized = trimToNull(status);
    if (!COMMENT_STATUSES.contains(normalized)) return Result.error(400, "评论状态不合法");
    if (commentIds == null || commentIds.isEmpty()) return Result.error(400, "请选择评论");
    int updated = 0;
    for (Long id : commentIds.stream().filter(Objects::nonNull).distinct().toList()) {
      if (id > Integer.MAX_VALUE) continue;
      BlogComment comment = blogCommentMapper.selectById(id.intValue());
      if (comment == null || "deleted".equals(comment.getStatus())) continue;
      comment.setStatus(normalized);
      updated += blogCommentMapper.updateById(comment);
      if ("hidden".equals(normalized)) {
        commentReportMapper.resolveByComment(COMMENT_TARGET, id);
      }
    }
    return Result.success("已更新 " + updated + " 条评论");
  }

  @Override
  public Result<PageDataVO<ResponseBlogInteractionVO>> adminInteractions(
      String interactionType, Integer articleId, Long page, Long pageSize) {
    String normalized = trimToNull(interactionType);
    if (normalized != null && !INTERACTION_TYPES.contains(normalized)) {
      return Result.error(400, "互动类型不合法");
    }
    Page<BlogArticleInteraction> interactionPage =
        blogArticleInteractionMapper.selectPageByConditions(
            new Page<>(PageRequests.page(page), PageRequests.pageSize(pageSize)),
            normalized,
            articleId);
    return Result.success(toInteractionPage(interactionPage));
  }

  private Result<ResponseBlogArticleVO> recordInteraction(
      Integer articleId,
      String interactionType,
      RequestBlogInteractionDTO request,
      boolean allowDuplicate) {
    if (!StpUtil.isLogin()) return Result.error(401, "请先登录后再操作");
    BlogArticle article = blogArticleMapper.selectPublishedById(articleId);
    if (article == null) return Result.error(404, "文章不存在或未发布");
    Integer userId = StpUtil.getLoginIdAsInt();
    if (!allowDuplicate
        && blogArticleInteractionMapper.selectLatestByArticleUserType(
                articleId, userId, interactionType)
            != null) {
      return Result.success(
          toResponse(article, userMap(List.of(article)), commentCount(articleId)), "互动已记录");
    }
    BlogArticleInteraction interaction =
        BlogArticleInteraction.builder()
            .articleId(articleId)
            .userId(userId)
            .interactionType(interactionType)
            .channel(normalizeInteractionChannel(request, interactionType))
            .createdAt(Times.now())
            .build();
    int row = blogArticleInteractionMapper.insert(interaction);
    if (row <= 0) return Result.error("互动记录保存失败");
    if ("like".equals(interactionType)) {
      blogArticleMapper.incrementLikeCount(articleId);
    } else if ("favorite".equals(interactionType)) {
      blogArticleMapper.incrementFavoriteCount(articleId);
    } else if ("share".equals(interactionType)) {
      blogArticleMapper.incrementShareCount(articleId);
    }
    BlogArticle updated = blogArticleMapper.selectPublishedById(articleId);
    BlogArticle responseArticle = updated == null ? article : updated;
    return Result.success(
        toResponse(responseArticle, userMap(List.of(responseArticle)), commentCount(articleId)),
        interactionMessage(interactionType));
  }

  private String normalizeInteractionChannel(
      RequestBlogInteractionDTO request, String interactionType) {
    String channel = trimToNull(request == null ? null : request.getChannel());
    if (channel == null) return "share".equals(interactionType) ? "copy_link" : "web";
    return channel.length() > 40 ? channel.substring(0, 40) : channel;
  }

  private String interactionMessage(String interactionType) {
    return switch (interactionType) {
      case "like" -> "点赞已记录";
      case "favorite" -> "收藏已记录";
      case "share" -> "分享已记录";
      default -> "互动已记录";
    };
  }

  private Result<Club> requireAuthorClub() {
    if (!StpUtil.isLogin()) return Result.error(401, "请先登录");
    Club club = defaultClub();
    if (club == null) return Result.error(404, "默认社团不存在");
    Integer userId = StpUtil.getLoginIdAsInt();
    Long membershipCount = clubMembershipMapper.countActiveMembership(userId, club.getId(), "active");
    if (membershipCount == null || membershipCount == 0) {
      return Result.error(403, "仅正式成员可以发布博客文章");
    }
    return Result.success(club);
  }

  private Club defaultClub() {
    return clubMapper.selectDefaultClub(DEFAULT_CLUB_CODE);
  }

  private BlogArticle findOwnArticle(Integer articleId) {
    if (!StpUtil.isLogin() || articleId == null) return null;
    BlogArticle article = blogArticleMapper.selectById(articleId);
    if (article == null || !Objects.equals(article.getAuthorId(), StpUtil.getLoginIdAsInt())) {
      return null;
    }
    return article;
  }

  private String normalizeAuthorStatus(String status) {
    String value = status == null || status.isBlank() ? "draft" : status.trim();
    if (!AUTHOR_STATUSES.contains(value)) return null;
    return "published".equals(value) ? "pending" : value;
  }

  private List<String> normalizeTags(List<String> tags) {
    if (tags == null) return List.of();
    return tags.stream()
        .filter(Objects::nonNull)
        .map(String::trim)
        .filter(value -> !value.isBlank())
        .limit(8)
        .distinct()
        .toList();
  }

  private String normalizeSummary(String summary, String content) {
    String value = trimToNull(summary);
    if (value == null) {
      value = trimToNull(stripMarkdown(content));
    }
    if (value == null) return null;
    return value.length() > 240 ? value.substring(0, 240) : value;
  }

  private String stripMarkdown(String content) {
    if (content == null) return null;
    return content
        .replaceAll("(?m)^#{1,6}\\s*", "")
        .replaceAll("[`*_>\\-\\[\\]()]"," ")
        .replaceAll("\\s+", " ")
        .trim();
  }

  private String trimToNull(String value) {
    if (value == null) return null;
    String trimmed = value.trim();
    return trimmed.isEmpty() ? null : trimmed;
  }

  private PageDataVO<ResponseBlogArticleVO> toPage(Page<BlogArticle> page) {
    return PageDataVO.<ResponseBlogArticleVO>builder()
        .list(toResponseList(page.getRecords()))
        .page(page.getCurrent())
        .pageSize(page.getSize())
        .total(page.getTotal())
        .build();
  }

  private PageDataVO<ResponseBlogInteractionVO> toInteractionPage(
      Page<BlogArticleInteraction> page) {
    return PageDataVO.<ResponseBlogInteractionVO>builder()
        .list(toInteractionResponseList(page.getRecords()))
        .page(page.getCurrent())
        .pageSize(page.getSize())
        .total(page.getTotal())
        .build();
  }

  private List<ResponseBlogArticleVO> toResponseList(List<BlogArticle> articles) {
    if (articles == null || articles.isEmpty()) return List.of();
    Map<Integer, User> users = userMap(articles);
    List<Integer> ids = articles.stream().map(BlogArticle::getId).toList();
    Map<Integer, Long> counts = blogCommentMapper.countVisibleByArticles(ids).stream()
        .collect(Collectors.toMap(BlogCommentMapper.ArticleCount::articleId, BlogCommentMapper.ArticleCount::total));
    Integer userId = currentUserIdOrNull();
    Set<Integer> liked = new HashSet<>();
    Set<Integer> favorites = new HashSet<>();
    if (userId != null) {
      for (BlogArticleInteraction flag : blogArticleInteractionMapper.selectUserFlags(userId, ids)) {
        if ("like".equals(flag.getInteractionType())) liked.add(flag.getArticleId());
        if ("favorite".equals(flag.getInteractionType())) favorites.add(flag.getArticleId());
      }
    }
    return articles.stream()
        .map(article -> toResponse(article, users, counts.getOrDefault(article.getId(), 0L),
            liked.contains(article.getId()), favorites.contains(article.getId())))
        .toList();
  }

  private Map<Integer, User> userMap(List<BlogArticle> articles) {
    List<Integer> userIds =
        articles.stream()
            .flatMap(article -> Stream.of(article.getAuthorId(), article.getReviewedBy()))
            .filter(Objects::nonNull)
            .distinct()
            .toList();
    if (userIds.isEmpty()) return Map.of();
    return userMapper.selectBatchIds(userIds).stream()
        .collect(Collectors.toMap(User::getId, Function.identity(), (left, right) -> left));
  }

  private Long commentCount(Integer articleId) {
    Long count = blogCommentMapper.countVisibleByArticleId(articleId);
    return count == null ? 0L : count;
  }

  private List<ResponseBlogInteractionVO> toInteractionResponseList(
      List<BlogArticleInteraction> interactions) {
    if (interactions == null || interactions.isEmpty()) return List.of();
    Map<Integer, BlogArticle> articles = articleMap(interactions);
    Map<Integer, User> users =
        userMapByIds(
            interactions.stream()
                .map(BlogArticleInteraction::getUserId)
                .filter(Objects::nonNull)
                .distinct()
                .toList());
    return interactions.stream()
        .map(
            interaction -> {
              BlogArticle article = articles.get(interaction.getArticleId());
              User user = users.get(interaction.getUserId());
              return ResponseBlogInteractionVO.builder()
                  .id(interaction.getId())
                  .articleId(interaction.getArticleId())
                  .articleTitle(article == null ? null : article.getTitle())
                  .userId(interaction.getUserId())
                  .userName(displayName(user))
                  .userAvatar(user == null ? null : user.getAvatar())
                  .interactionType(interaction.getInteractionType())
                  .channel(interaction.getChannel())
                  .createdAt(interaction.getCreatedAt())
                  .build();
            })
        .toList();
  }

  private Map<Integer, BlogArticle> articleMap(List<BlogArticleInteraction> interactions) {
    List<Integer> articleIds =
        interactions.stream()
            .map(BlogArticleInteraction::getArticleId)
            .filter(Objects::nonNull)
            .distinct()
            .toList();
    if (articleIds.isEmpty()) return Map.of();
    return blogArticleMapper.selectBatchIds(articleIds).stream()
        .collect(Collectors.toMap(BlogArticle::getId, Function.identity(), (left, right) -> left));
  }

  private Map<Integer, User> userMapByIds(List<Integer> userIds) {
    if (userIds == null || userIds.isEmpty()) return Map.of();
    return userMapper.selectBatchIds(userIds).stream()
        .collect(Collectors.toMap(User::getId, Function.identity(), (left, right) -> left));
  }

  private ResponseBlogArticleVO toResponse(
      BlogArticle article, Map<Integer, User> users, Long commentCount) {
    Integer userId = currentUserIdOrNull();
    return toResponse(article, users, commentCount,
        userId != null && hasInteraction(article.getId(), userId, "like"),
        userId != null && hasInteraction(article.getId(), userId, "favorite"));
  }

  private ResponseBlogArticleVO toResponse(
      BlogArticle article, Map<Integer, User> users, Long commentCount, boolean liked, boolean favorited) {
    User author = article.getAuthorId() == null ? null : users.get(article.getAuthorId());
    User reviewer = article.getReviewedBy() == null ? null : users.get(article.getReviewedBy());
    return ResponseBlogArticleVO.builder()
        .id(article.getId())
        .clubId(article.getClubId())
        .authorId(article.getAuthorId())
        .authorName(displayName(author))
        .authorAvatar(author == null ? null : author.getAvatar())
        .title(article.getTitle())
        .summary(article.getSummary())
        .contentMarkdown(article.getContentMarkdown())
        .coverUrl(article.getCoverUrl())
        .category(article.getCategory())
        .tags(Jsons.parseStringList(article.getTags()))
        .status(article.getStatus())
        .featured(Boolean.TRUE.equals(article.getFeatured()))
        .commentsEnabled(!Boolean.FALSE.equals(article.getCommentsEnabled()))
        .viewCount(article.getViewCount() == null ? 0 : article.getViewCount())
        .likeCount(article.getLikeCount() == null ? 0 : article.getLikeCount())
        .favoriteCount(article.getFavoriteCount() == null ? 0 : article.getFavoriteCount())
        .shareCount(article.getShareCount() == null ? 0 : article.getShareCount())
        .commentCount(commentCount)
        .liked(liked)
        .favorited(favorited)
        .rejectReason(article.getRejectReason())
        .reviewedBy(article.getReviewedBy())
        .reviewerName(displayName(reviewer))
        .reviewedAt(article.getReviewedAt())
        .publishedAt(article.getPublishedAt())
        .createdAt(article.getCreatedAt())
        .updatedAt(article.getUpdatedAt())
        .build();
  }

  private Integer currentUserIdOrNull() {
    return StpUtil.isLogin() ? StpUtil.getLoginIdAsInt() : null;
  }

  private boolean hasInteraction(Integer articleId, Integer userId, String interactionType) {
    return blogArticleInteractionMapper.selectLatestByArticleUserType(
            articleId, userId, interactionType)
        != null;
  }

  private List<ResponseBlogCommentVO> toCommentResponseList(List<BlogComment> comments) {
    if (comments == null || comments.isEmpty()) return List.of();
    List<Integer> parentIds = comments.stream().map(BlogComment::getParentId)
        .filter(Objects::nonNull).distinct().toList();
    Map<Integer, BlogComment> parentMap = parentIds.isEmpty() ? Map.of()
        : blogCommentMapper.selectBatchIds(parentIds).stream()
            .collect(Collectors.toMap(BlogComment::getId, Function.identity()));
    Set<Integer> userIds = comments.stream().map(BlogComment::getUserId)
        .filter(Objects::nonNull).collect(Collectors.toSet());
    parentMap.values().stream().map(BlogComment::getUserId).filter(Objects::nonNull)
        .forEach(userIds::add);
    Map<Integer, User> users = userIds.isEmpty() ? Map.of() : userMapper.selectBatchIds(userIds)
        .stream().collect(Collectors.toMap(User::getId, Function.identity(), (left, right) -> left));
    Map<Integer, BlogArticle> articles = blogArticleMapper.selectBatchIds(comments.stream()
            .map(BlogComment::getArticleId).filter(Objects::nonNull).distinct().toList())
        .stream().collect(Collectors.toMap(BlogArticle::getId, Function.identity()));
    Integer currentUserId = currentUserIdOrNull();
    Set<Long> likedIds = currentUserId == null ? Set.of() : commentInteractionMapper
        .selectByComments(COMMENT_TARGET, currentUserId, comments.stream().map(comment -> comment.getId().longValue()).toList())
        .stream().map(CommentInteraction::getCommentId).collect(Collectors.toSet());
    return comments.stream().map(comment -> toCommentResponse(
        comment, users, parentMap, articles, likedIds, currentUserId)).toList();
  }

  private List<ResponseBlogCommentVO> toCommentThreads(
      List<BlogComment> roots, List<BlogComment> replies, Map<Integer, Long> replyCounts) {
    List<BlogComment> all = new ArrayList<>(roots);
    all.addAll(replies);
    Map<Integer, ResponseBlogCommentVO> responseMap = toCommentResponseList(all).stream()
        .collect(Collectors.toMap(ResponseBlogCommentVO::getId, Function.identity(),
            (left, right) -> left, LinkedHashMap::new));
    Map<Integer, List<ResponseBlogCommentVO>> byRoot = new LinkedHashMap<>();
    for (BlogComment reply : replies) {
      ResponseBlogCommentVO response = responseMap.get(reply.getId());
      if (response != null && reply.getRootId() != null) {
        byRoot.computeIfAbsent(reply.getRootId(), ignored -> new ArrayList<>()).add(response);
      }
    }
    List<ResponseBlogCommentVO> result = new ArrayList<>();
    for (BlogComment root : roots) {
      ResponseBlogCommentVO response = responseMap.get(root.getId());
      if (response == null) continue;
      List<ResponseBlogCommentVO> threadReplies = byRoot.getOrDefault(root.getId(), List.of());
      response.setReplyCount(replyCounts.getOrDefault(root.getId(), 0L).intValue());
      response.setReplies(new ArrayList<>(threadReplies));
      result.add(response);
    }
    return result;
  }

  private ResponseBlogCommentVO toCommentResponse(
      BlogComment comment,
      Map<Integer, User> users,
      Map<Integer, BlogComment> parentMap,
      Map<Integer, BlogArticle> articles,
      Set<Long> likedIds,
      Integer currentUserId) {
    User user = comment.getUserId() == null ? null : users.get(comment.getUserId());
    BlogComment parent = comment.getParentId() == null ? null : parentMap.get(comment.getParentId());
    User replyTo = parent == null ? null : users.get(parent.getUserId());
    BlogArticle article = comment.getArticleId() == null ? null : articles.get(comment.getArticleId());
    return ResponseBlogCommentVO.builder()
        .id(comment.getId())
        .articleId(comment.getArticleId())
        .userId(comment.getUserId())
        .parentId(comment.getParentId())
        .rootId(comment.getRootId())
        .replyToUserId(parent == null ? null : parent.getUserId())
        .replyToUserName(displayName(replyTo))
        .replyTargetHidden(comment.getParentId() != null
            && (parent == null || !"visible".equals(parent.getStatus())))
        .userName(displayName(user))
        .userAvatar(user == null ? null : user.getAvatar())
        .content(comment.getContent())
        .status(comment.getStatus())
        .replyCount(0)
        .likeCount(comment.getLikeCount() == null ? 0 : comment.getLikeCount())
        .liked(likedIds.contains(comment.getId().longValue()))
        .own(currentUserId != null && Objects.equals(currentUserId, comment.getUserId()))
        .author(article != null && Objects.equals(article.getAuthorId(), comment.getUserId()))
        .replies(new ArrayList<>())
        .createdAt(comment.getCreatedAt())
        .updatedAt(comment.getUpdatedAt())
        .build();
  }

  private BlogComment visibleBlogComment(Integer articleId, Integer commentId) {
    BlogComment comment = commentId == null ? null : blogCommentMapper.selectById(commentId);
    if (comment == null || !Objects.equals(comment.getArticleId(), articleId)
        || !"visible".equals(comment.getStatus())) return null;
    BlogComment root = comment.getRootId() == null
        ? comment : blogCommentMapper.selectById(comment.getRootId());
    return root != null && "visible".equals(root.getStatus()) ? comment : null;
  }

  private void notifyMentionedUsers(String content, Integer senderUserId, Integer alreadyNotifiedUserId) {
    Matcher matcher = MENTION_PATTERN.matcher(content == null ? "" : content);
    Set<Integer> notified = new HashSet<>();
    if (alreadyNotifiedUserId != null) notified.add(alreadyNotifiedUserId);
    while (matcher.find()) {
      User mentioned = userMapper.selectByUserNameOrRealName(matcher.group(1));
      if (mentioned != null && !Objects.equals(mentioned.getId(), senderUserId)
          && notified.add(mentioned.getId())) {
        notificationService.sendToUser(mentioned.getId(), "你在评论中被提及",
            displayName(userMapper.selectById(senderUserId)) + " 提到了你：" + content, "comment");
      }
    }
  }

  private String displayName(User user) {
    if (user == null) return null;
    String realName = trimToNull(user.getRealName());
    return realName == null ? user.getUserName() : realName;
  }
}
