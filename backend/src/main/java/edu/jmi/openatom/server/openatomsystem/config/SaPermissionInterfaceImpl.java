package edu.jmi.openatom.server.openatomsystem.config;

import cn.dev33.satoken.stp.StpInterface;
import edu.jmi.openatom.server.openatomsystem.cache.RedisCached;
import edu.jmi.openatom.server.openatomsystem.mapper.PermissionMapper;
import edu.jmi.openatom.server.openatomsystem.mapper.RoleMapper;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

/**
 * Sa-Token 权限接口实现
 *
 * <p>实现 StpInterface 接口, 从数据库加载用户的权限码和角色标识, 用于 Sa-Token 的权限校验
 */
@Component
@RequiredArgsConstructor
public class SaPermissionInterfaceImpl implements StpInterface {
  private final RoleMapper roleMapper;
  private final PermissionMapper permissionMapper;

  @Override
  @RedisCached(
      cacheName = "auth", scope = "#p0",
      key = "'permissions:v3:' + #p0 + ':' + (#p1 == null ? 'default' : #p1)",
      ttlSeconds = 600)
  public List<String> getPermissionList(Object loginId, String loginType) {
    return permissionMapper.codesByUserId(Integer.valueOf(String.valueOf(loginId)));
  }

  @Override
  @RedisCached(
      cacheName = "auth", scope = "#p0",
      key = "'roles:' + #p0 + ':' + (#p1 == null ? 'default' : #p1)",
      ttlSeconds = 600)
  public List<String> getRoleList(Object loginId, String loginType) {
    return roleMapper.codesByUserId(Integer.valueOf(String.valueOf(loginId)));
  }
}
