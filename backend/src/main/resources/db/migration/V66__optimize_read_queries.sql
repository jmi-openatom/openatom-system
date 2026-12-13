-- 高频查询按筛选和排序顺序建立联合索引，保留原索引供其他查询使用。
ALTER TABLE notification_receiver ADD INDEX idx_receiver_unread (receiver_user_id, read_flag);
ALTER TABLE club_membership ADD INDEX idx_membership_club_status_id (club_id, status, id);
ALTER TABLE blog_article ADD INDEX idx_blog_public_feed (status, featured, published_at, id);
ALTER TABLE blog_comment ADD INDEX idx_blog_comment_roots (article_id, status, parent_id, id);
ALTER TABLE member_profile_comment ADD INDEX idx_profile_comment_roots (profile_user_id, status, parent_id, id);
