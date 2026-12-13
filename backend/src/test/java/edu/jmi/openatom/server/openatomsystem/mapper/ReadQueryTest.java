package edu.jmi.openatom.server.openatomsystem.mapper;

import static org.junit.jupiter.api.Assertions.*;

import com.baomidou.mybatisplus.annotation.DbType;
import com.baomidou.mybatisplus.core.MybatisConfiguration;
import com.baomidou.mybatisplus.core.MybatisSqlSessionFactoryBuilder;
import com.baomidou.mybatisplus.extension.plugins.MybatisPlusInterceptor;
import com.baomidou.mybatisplus.extension.plugins.inner.PaginationInnerInterceptor;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import edu.jmi.openatom.server.openatomsystem.entity.*;
import java.util.List;
import java.util.UUID;
import org.apache.ibatis.datasource.unpooled.UnpooledDataSource;
import org.apache.ibatis.mapping.Environment;
import org.apache.ibatis.session.SqlSession;
import org.apache.ibatis.transaction.jdbc.JdbcTransactionFactory;
import org.junit.jupiter.api.*;

class ReadQueryTest {
  private SqlSession session;

  @BeforeEach
  void open() {
    var source = new UnpooledDataSource("org.h2.Driver", "jdbc:h2:mem:" + UUID.randomUUID() + ";MODE=MySQL", "sa", "");
    var config = new MybatisConfiguration();
    config.setEnvironment(new Environment("test", new JdbcTransactionFactory(), source));
    var pagination = new MybatisPlusInterceptor();
    pagination.addInnerInterceptor(new PaginationInnerInterceptor(DbType.H2));
    config.addInterceptor(pagination);
    config.addMapper(BlogCommentMapper.class);
    config.addMapper(MemberProfileCommentMapper.class);
    config.addMapper(ClubMembershipMapper.class);
    config.addMapper(InterviewMapper.class);
    session = new MybatisSqlSessionFactoryBuilder().build(config).openSession();
  }

  @AfterEach
  void close() {
    session.close();
  }

  @Test
  void previewsArePerRootAndOwnerAndCountsExcludeHiddenThreads() throws Exception {
    try (var sql = session.getConnection().createStatement()) {
      sql.execute("CREATE TABLE blog_comment (id INT PRIMARY KEY, article_id INT, parent_id INT, root_id INT, status VARCHAR)");
      sql.execute("""
          INSERT INTO blog_comment VALUES
          (1,7,NULL,NULL,'visible'), (2,7,NULL,NULL,'visible'), (3,7,NULL,NULL,'hidden'),
          (4,7,1,1,'visible'), (5,7,1,1,'hidden'), (6,7,4,1,'visible'), (7,7,1,1,'visible'),
          (8,7,2,2,'visible'), (9,7,3,3,'visible'), (10,8,1,1,'visible')
          """);
      sql.execute("CREATE TABLE member_profile_comment AS SELECT id, article_id AS profile_user_id, parent_id, root_id, status FROM blog_comment");
    }
    var blogs = session.getMapper(BlogCommentMapper.class);
    var rows = blogs.selectReplyPreviews(7, List.of(1, 2), 2);
    assertEquals(List.of(4, 6, 8), rows.stream().map(BlogComment::getId).toList());
    assertEquals(List.of(3L, 3L, 1L), rows.stream().map(BlogComment::getThreadReplyCount).toList());
    assertEquals(List.of(new BlogCommentMapper.ArticleCount(7, 6L)), blogs.countVisibleByArticles(List.of(7, 8)));
    var profiles = session.getMapper(MemberProfileCommentMapper.class);
    var replies = profiles.selectReplyPreviews(7, List.of(1L, 2L), 1);
    assertEquals(List.of(4L, 8L), replies.stream().map(MemberProfileComment::getId).toList());
    assertEquals(List.of(3L, 1L), replies.stream().map(MemberProfileComment::getThreadReplyCount).toList());
  }

  @Test
  void memberSearchPaginatesInSqlAndCountsAllMatches() throws Exception {
    try (var sql = session.getConnection().createStatement()) {
      sql.execute("CREATE TABLE tb_user(id INT, user_name VARCHAR, real_name VARCHAR, student_id VARCHAR)");
      sql.execute("INSERT INTO tb_user VALUES (1,'A','Bob','10'), (2,'Bob','C','12'), (3,'C','D','13')");
      sql.execute("CREATE TABLE club_membership(id INT, club_id INT, user_id INT, status VARCHAR, left_at TIMESTAMP)");
      sql.execute("INSERT INTO club_membership VALUES (1,1,1,'active',NULL),(2,1,2,'active',NULL),(3,1,3,'active',NULL),(4,2,1,'active',NULL)");
    }
    var mapper = session.getMapper(ClubMembershipMapper.class);
    var page = mapper.selectPage(new Page<>(2, 1),
        ClubMembershipMapper.pageConditions(1, null, null, "active", "Bob", false).select(ClubMembership::getId));
    assertEquals(2, page.getTotal());
    assertEquals(1, page.getRecords().getFirst().getId());
    assertEquals(3, mapper.selectCount(ClubMembershipMapper.currentForHome(1)));
  }

  @Test
  void formerManagersAreFilteredBeforeCountingAndPaging() throws Exception {
    try (var sql = session.getConnection().createStatement()) {
      sql.execute("CREATE TABLE club_position(id INT PRIMARY KEY, name VARCHAR)");
      sql.execute("INSERT INTO club_position VALUES (1,'Manager'), (2,'')");
      sql.execute("CREATE TABLE club_membership(id INT, club_id INT, status VARCHAR, position_id INT)");
      sql.execute("""
          INSERT INTO club_membership VALUES
          (1,1,'left',1),(2,1,'graduated',1),(3,1,'active',1),(4,1,'left',NULL),
          (5,1,'left',2),(6,1,'graduated',99),(7,2,'graduated',1)
          """);
    }
    var mapper = session.getMapper(ClubMembershipMapper.class);
    var page = mapper.selectPage(new Page<>(2, 1),
        ClubMembershipMapper.pageConditions(1, null, null, null, null, true).select(ClubMembership::getId));
    assertEquals(2, page.getTotal());
    assertEquals(1, page.getRecords().getFirst().getId());
    assertEquals(1, mapper.selectCount(ClubMembershipMapper.pageConditions(1, null, null, "graduated", null, true)));
  }

  @Test
  void interviewsRetainCampaignInterviewerAndDraftFilters() throws Exception {
    try (var sql = session.getConnection().createStatement()) {
      sql.execute("CREATE TABLE interview(id INT, application_id INT, status VARCHAR)");
      sql.execute("CREATE TABLE membership_application(id INT, campaign_id INT)");
      sql.execute("CREATE TABLE interview_interviewer(interview_id INT, interviewer_id INT)");
      sql.execute("INSERT INTO interview VALUES (1,2,'pending'),(2,2,'draft'),(3,3,'pending'),(4,2,'pending')");
      sql.execute("INSERT INTO membership_application VALUES (2,7),(3,8)");
      sql.execute("INSERT INTO interview_interviewer VALUES (1,9),(2,9),(3,9),(4,10)");
    }
    var page = session.getMapper(InterviewMapper.class).selectPage(new Page<>(1, 8),
        InterviewMapper.conditions(7, null, 9, null).select(Interview::getId));
    assertEquals(1, page.getTotal());
    assertEquals(1, page.getRecords().getFirst().getId());
  }
}
