package edu.jmi.openatom.server.openatomsystem.mapper;

import java.util.List;
import org.apache.ibatis.annotations.Select;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import edu.jmi.openatom.server.openatomsystem.entity.Permission;
import org.apache.ibatis.annotations.Mapper;

/**
 * 权限数据访问层
 *
 * <p>提供对权限(Permission)的数据库操作, 包括检查权限编码是否存在等功能
 */
@Mapper
public interface PermissionMapper extends BaseMapper<Permission> {

  @Select("""
      SELECT p.code FROM sys_permission p
      JOIN sys_role_permission rp ON rp.permission_id = p.id
      JOIN sys_user_role ur ON ur.role_id = rp.role_id
      WHERE ur.user_id = #{userId} AND TRIM(p.code) != ''
      GROUP BY p.id, p.code ORDER BY p.id
      """)
  List<String> codesByUserId(Integer userId);

  /** 检查 code 是否存在 */
  default Long countByCode(String code) {
    return selectCount(new LambdaQueryWrapper<Permission>().eq(Permission::getCode, code));
  }
}
