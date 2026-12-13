package edu.jmi.openatom.server.openatomsystem.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableField;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import java.sql.Timestamp;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * 博客评论
 *
 * <p>对应数据库表 blog_comment, 记录文章评论及管理员可见性状态
 */
@Data
@Builder
@AllArgsConstructor
@NoArgsConstructor
@TableName("blog_comment")
public class BlogComment {
  @TableId(value = "id", type = IdType.AUTO)
  private Integer id;

  @TableField("article_id")
  private Integer articleId;

  @TableField("user_id")
  private Integer userId;

  @TableField("parent_id")
  private Integer parentId;

  @TableField("root_id")
  private Integer rootId;

  private String content;
  private String status;

  @TableField("like_count")
  private Integer likeCount;

  @TableField("created_at")
  private Timestamp createdAt;

  @TableField("updated_at")
  private Timestamp updatedAt;

  /** 仅用来组装列表中的回复预览。 */
  @TableField(exist = false)
  @com.fasterxml.jackson.annotation.JsonIgnore
  private Long threadReplyCount;
}
