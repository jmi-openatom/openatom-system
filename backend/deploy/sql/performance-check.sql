-- 在目标 MySQL 8 数据库上执行，只读。例：mysql -u monitor -p openatom-db < performance-check.sql
-- performance_schema 的时间单位为皮秒，重启或重置后的累计值不能代替接口 P95。
SELECT SCHEMA_NAME, LEFT(DIGEST_TEXT, 240) AS statement_template, COUNT_STAR,
       ROUND(SUM_TIMER_WAIT / 1e12, 3) AS total_seconds,
       ROUND(AVG_TIMER_WAIT / 1e9, 3) AS average_ms,
       ROUND(MAX_TIMER_WAIT / 1e9, 3) AS max_ms,
       SUM_ROWS_EXAMINED, SUM_ROWS_SENT, SUM_NO_INDEX_USED
FROM performance_schema.events_statements_summary_by_digest
WHERE SCHEMA_NAME = DATABASE() AND DIGEST_TEXT IS NOT NULL
ORDER BY SUM_TIMER_WAIT DESC
LIMIT 20;

SELECT ID, USER, DB, COMMAND, TIME, STATE
FROM information_schema.processlist
WHERE DB = DATABASE() AND COMMAND <> 'Sleep' AND TIME > 5
ORDER BY TIME DESC;

SELECT OBJECT_NAME, COUNT_FETCH, ROUND(SUM_TIMER_FETCH / 1e9, 2) AS fetch_ms
FROM performance_schema.table_io_waits_summary_by_index_usage
WHERE OBJECT_SCHEMA = DATABASE() AND INDEX_NAME IS NULL AND COUNT_FETCH > 0
ORDER BY COUNT_FETCH DESC LIMIT 15;

SELECT TABLE_NAME, INDEX_NAME, GROUP_CONCAT(COLUMN_NAME ORDER BY SEQ_IN_INDEX) AS indexed_columns
FROM information_schema.statistics
WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME IN
    ('notification_receiver', 'club_membership', 'blog_article', 'blog_comment',
     'member_profile_comment', 'interview', 'membership_application', 'operation_log')
GROUP BY TABLE_NAME, INDEX_NAME ORDER BY TABLE_NAME, INDEX_NAME;

-- 用典型的社团和用户 ID 复核分页、未读数和公开文章列表的执行计划。
EXPLAIN SELECT id FROM club_membership WHERE club_id = 1 AND status = 'active'
ORDER BY id DESC LIMIT 20;
EXPLAIN SELECT COUNT(*) FROM notification_receiver WHERE receiver_user_id = 1 AND read_flag = 0;
EXPLAIN SELECT id, title, summary FROM blog_article WHERE status = 'published'
ORDER BY featured DESC, published_at DESC, id DESC LIMIT 10;
