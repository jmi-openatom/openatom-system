package edu.jmi.openatom.server.openatomsystem.service.impl;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.mock;

import com.baomidou.mybatisplus.core.MybatisConfiguration;
import com.baomidou.mybatisplus.extension.spring.MybatisSqlSessionFactoryBean;
import edu.jmi.openatom.server.openatomsystem.common.Result;
import edu.jmi.openatom.server.openatomsystem.dto.RequestAssignLotteryDTO;
import edu.jmi.openatom.server.openatomsystem.dto.RequestDrawLotteryDTO;
import edu.jmi.openatom.server.openatomsystem.mapper.*;
import edu.jmi.openatom.server.openatomsystem.service.LotteryService;
import edu.jmi.openatom.server.openatomsystem.vo.ResponseLotteryWinnerVO;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.Callable;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import org.h2.jdbcx.JdbcDataSource;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mybatis.spring.SqlSessionTemplate;
import org.springframework.aop.framework.ProxyFactory;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.DataSourceTransactionManager;
import org.springframework.transaction.annotation.AnnotationTransactionAttributeSource;
import org.springframework.transaction.interceptor.TransactionInterceptor;

/** 两个独立服务实例共享数据库时，发放仍受同一活动行锁保护。 */
class LotteryConcurrencyTest {
  private JdbcTemplate jdbc;
  private LotteryService first;
  private LotteryService second;

  @BeforeEach
  void setUp() throws Exception {
    JdbcDataSource dataSource = new JdbcDataSource();
    dataSource.setURL("jdbc:h2:mem:lottery-" + UUID.randomUUID()
        + ";MODE=MySQL;DB_CLOSE_DELAY=-1;LOCK_TIMEOUT=5000");
    jdbc = new JdbcTemplate(dataSource);
    jdbc.execute("""
        CREATE TABLE lottery_campaign (
          id INT PRIMARY KEY, club_id INT, form_id INT, title VARCHAR(160),
          description VARCHAR(500), status VARCHAR(16), created_by INT,
          created_at TIMESTAMP, updated_at TIMESTAMP)
        """);
    jdbc.execute("""
        CREATE TABLE lottery_prize (
          id INT PRIMARY KEY, lottery_id INT, name VARCHAR(120), level VARCHAR(80),
          quantity INT, sort_order INT, color VARCHAR(32), created_at TIMESTAMP, updated_at TIMESTAMP)
        """);
    jdbc.execute("""
        CREATE TABLE form_submission (
          id INT PRIMARY KEY, club_id INT, form_id INT, user_id INT,
          anonymous_name VARCHAR(100), anonymous_contact VARCHAR(120), form_data TEXT,
          status VARCHAR(16), created_at TIMESTAMP, updated_at TIMESTAMP)
        """);
    jdbc.execute("""
        CREATE TABLE lottery_winner (
          id INT AUTO_INCREMENT PRIMARY KEY, lottery_id INT, prize_id INT,
          submission_id INT, user_id INT, winner_name VARCHAR(100), winner_contact VARCHAR(120),
          winner_account VARCHAR(80), won_at TIMESTAMP,
          UNIQUE(lottery_id, submission_id))
        """);
    jdbc.update("INSERT INTO lottery_campaign (id, club_id, form_id, status) VALUES (1, 2, 3, 'open')");
    jdbc.update("INSERT INTO lottery_prize (id, lottery_id, name, quantity) VALUES (10, 1, '键盘', 1), (11, 1, '鼠标', 1)");
    jdbc.update("INSERT INTO form_submission (id, form_id, user_id, form_data, status) VALUES (101, 3, 7, '{}', 'submitted'), (102, 3, 7, '{}', 'submitted')");

    MybatisConfiguration configuration = new MybatisConfiguration();
    configuration.setMapUnderscoreToCamelCase(true);
    for (Class<?> mapper : List.of(LotteryCampaignMapper.class, LotteryPrizeMapper.class,
        LotteryWinnerMapper.class, FormSubmissionMapper.class)) {
      configuration.addMapper(mapper);
    }
    MybatisSqlSessionFactoryBean factory = new MybatisSqlSessionFactoryBean();
    factory.setDataSource(dataSource);
    factory.setConfiguration(configuration);
    SqlSessionTemplate session = new SqlSessionTemplate(factory.getObject());
    DataSourceTransactionManager transactions = new DataSourceTransactionManager(dataSource);
    first = service(session, transactions);
    second = service(session, transactions);
  }

  @Test
  void concurrentAssignmentsOfDifferentSubmissionsCannotAwardSamePersonTwice() throws Exception {
    List<Result<ResponseLotteryWinnerVO>> results = race(
        () -> first.assign(1, assignment(10, 101)),
        () -> second.assign(1, assignment(11, 102)));

    assertOneSuccess(results);
    assertEquals(1, jdbc.queryForObject("SELECT COUNT(*) FROM lottery_winner", Integer.class));
  }

  @Test
  void randomDrawAndAssignmentCannotOversubscribeLastPrize() throws Exception {
    jdbc.update("UPDATE form_submission SET user_id = 8 WHERE id = 102");
    List<Result<ResponseLotteryWinnerVO>> results = race(
        () -> first.draw(1, RequestDrawLotteryDTO.builder().prizeId(10).build()),
        () -> second.assign(1, assignment(10, 102)));

    assertOneSuccess(results);
    assertEquals(1, jdbc.queryForObject(
        "SELECT COUNT(*) FROM lottery_winner WHERE prize_id = 10", Integer.class));
  }

  @Test
  void twoRandomDrawsCannotSelectDifferentSubmissionsOfSamePerson() throws Exception {
    List<Result<ResponseLotteryWinnerVO>> results = race(
        () -> first.draw(1, RequestDrawLotteryDTO.builder().prizeId(10).build()),
        () -> second.draw(1, RequestDrawLotteryDTO.builder().prizeId(11).build()));

    assertOneSuccess(results);
    assertEquals(1, jdbc.queryForObject("SELECT COUNT(*) FROM lottery_winner", Integer.class));
  }

  private LotteryService service(SqlSessionTemplate session, DataSourceTransactionManager transactions) {
    LotteryServiceImpl target = new LotteryServiceImpl(
        session.getMapper(LotteryCampaignMapper.class), session.getMapper(LotteryPrizeMapper.class),
        session.getMapper(LotteryWinnerMapper.class), mock(ClubMapper.class), mock(SiteFormMapper.class),
        session.getMapper(FormSubmissionMapper.class), mock(UserMapper.class));
    ProxyFactory proxy = new ProxyFactory(target);
    proxy.addAdvice(new TransactionInterceptor(transactions, new AnnotationTransactionAttributeSource()));
    return (LotteryService) proxy.getProxy();
  }

  private List<Result<ResponseLotteryWinnerVO>> race(
      Callable<Result<ResponseLotteryWinnerVO>> left,
      Callable<Result<ResponseLotteryWinnerVO>> right) throws Exception {
    CountDownLatch ready = new CountDownLatch(2);
    CountDownLatch start = new CountDownLatch(1);
    try (var executor = Executors.newFixedThreadPool(2)) {
      var leftResult = executor.submit(() -> { ready.countDown(); start.await(); return left.call(); });
      var rightResult = executor.submit(() -> { ready.countDown(); start.await(); return right.call(); });
      assertTrue(ready.await(5, TimeUnit.SECONDS));
      start.countDown();
      return List.of(leftResult.get(10, TimeUnit.SECONDS), rightResult.get(10, TimeUnit.SECONDS));
    } finally {
      start.countDown();
    }
  }

  private void assertOneSuccess(List<Result<ResponseLotteryWinnerVO>> results) {
    assertEquals(1, results.stream().filter(result -> result.getCode() == 0).count());
    assertEquals(1, results.stream().filter(result -> result.getCode() == 400).count());
  }

  private RequestAssignLotteryDTO assignment(int prizeId, int submissionId) {
    return RequestAssignLotteryDTO.builder().prizeId(prizeId).submissionId(submissionId).build();
  }
}
