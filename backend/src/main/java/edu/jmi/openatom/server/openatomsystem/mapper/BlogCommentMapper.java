package edu.jmi.openatom.server.openatomsystem.mapper;

import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import edu.jmi.openatom.server.openatomsystem.entity.BlogComment;
import java.util.List;
import org.apache.ibatis.annotations.Mapper;

/**
 * 博客评论数据访问层
 *
 * <p>提供文章评论查询、计数和按文章清理等操作
 */
@Mapper
public interface BlogCommentMapper extends BaseMapper<BlogComment> {

  default Page<BlogComment> selectVisibleRootPage(
      Page<BlogComment> page, Integer articleId, String sort) {
    LambdaQueryWrapper<BlogComment> wrapper =
        new LambdaQueryWrapper<BlogComment>()
            .eq(BlogComment::getArticleId, articleId)
            .eq(BlogComment::getStatus, "visible")
            .isNull(BlogComment::getParentId);
    if ("oldest".equals(sort)) wrapper.orderByAsc(BlogComment::getId);
    else wrapper.orderByDesc(BlogComment::getId);
    return selectPage(page, wrapper);
  }

  // 先对索引字段排序和计数，再按主键取每组前几条正文。
  @Select("""
      <script>
      SELECT c.*, ranked.thread_reply_count
      FROM (
        SELECT id, ROW_NUMBER() OVER (PARTITION BY root_id ORDER BY id) AS row_num,
               COUNT(*) OVER (PARTITION BY root_id) AS thread_reply_count
        FROM blog_comment
        WHERE article_id = #{ownerId} AND status = 'visible' AND root_id IN
        <foreach collection="roots" item="root" open="(" separator="," close=")">#{root}</foreach>
      ) ranked JOIN blog_comment c ON c.id = ranked.id
      WHERE ranked.row_num &lt;= #{previewSize}
      ORDER BY c.root_id, c.id
      </script>
      """)
  List<BlogComment> selectReplyPreviews(@Param("ownerId") Integer ownerId,
      @Param("roots") List<Integer> roots, @Param("previewSize") int previewSize);

  default Page<BlogComment> selectVisibleReplyPage(
      Page<BlogComment> page, Integer articleId, Integer rootId) {
    return selectPage(
        page,
        new LambdaQueryWrapper<BlogComment>()
            .eq(BlogComment::getArticleId, articleId)
            .eq(BlogComment::getRootId, rootId)
            .eq(BlogComment::getStatus, "visible")
            .orderByAsc(BlogComment::getId));
  }

  default int updateLikeCount(Integer commentId, int delta) {
    return update(null, new com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper<BlogComment>()
        .eq(BlogComment::getId, commentId)
        .setSql("like_count = GREATEST(0, like_count + " + delta + ")"));
  }

  default List<BlogComment> selectByArticleIdOrdered(Integer articleId) {
    return selectList(
        new LambdaQueryWrapper<BlogComment>()
            .eq(BlogComment::getArticleId, articleId)
            .orderByDesc(BlogComment::getId));
  }

  record ArticleCount(Integer articleId, Long total) {}

  @Select("""
      <script>
      SELECT c.article_id, COUNT(*) AS total
      FROM blog_comment c
      LEFT JOIN blog_comment root ON root.id = c.root_id AND root.article_id = c.article_id
        AND root.parent_id IS NULL AND root.status = 'visible'
      WHERE c.status = 'visible' AND (c.root_id IS NULL OR root.id IS NOT NULL)
        AND c.article_id IN
        <foreach collection="ids" item="id" open="(" separator="," close=")">#{id}</foreach>
      GROUP BY c.article_id
      </script>
      """)
  List<ArticleCount> countVisibleByArticles(@Param("ids") List<Integer> ids);

  default Long countVisibleByArticleId(Integer articleId) {
    return selectCount(
        new LambdaQueryWrapper<BlogComment>()
            .eq(BlogComment::getArticleId, articleId)
            .eq(BlogComment::getStatus, "visible")
            .and(query -> query.isNull(BlogComment::getRootId)
                .or().inSql(BlogComment::getRootId,
                    "SELECT id FROM blog_comment WHERE article_id = " + articleId
                        + " AND parent_id IS NULL AND status = 'visible'")));
  }

  default int deleteByArticleId(Integer articleId) {
    return delete(new LambdaQueryWrapper<BlogComment>().eq(BlogComment::getArticleId, articleId));
  }
}
