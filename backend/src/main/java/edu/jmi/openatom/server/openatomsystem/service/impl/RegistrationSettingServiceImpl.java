package edu.jmi.openatom.server.openatomsystem.service.impl;

import com.baomidou.mybatisplus.extension.service.impl.ServiceImpl;
import edu.jmi.openatom.server.openatomsystem.cache.RedisCacheEvict;
import edu.jmi.openatom.server.openatomsystem.cache.RedisCached;
import edu.jmi.openatom.server.openatomsystem.entity.SystemSetting;
import edu.jmi.openatom.server.openatomsystem.mapper.SystemSettingMapper;
import edu.jmi.openatom.server.openatomsystem.service.RegistrationSettingService;
import org.springframework.stereotype.Service;

/**
 * 注册设置管理实现类
 *
 * <p>表结构和默认开关由 SchemaCompatibilityInitializer 在启动时初始化。
 */
@Service
public class RegistrationSettingServiceImpl extends ServiceImpl<SystemSettingMapper, SystemSetting>
    implements RegistrationSettingService {
  private static final String REGISTER_ENABLED_KEY = "register_enabled";
  private static final String ACTIVATION_ENABLED_KEY = "activation_enabled";

  @Override
  @RedisCached(cacheName = "registration:register", key = "'enabled'", ttlSeconds = 3600)
  public boolean isRegisterEnabled() {
    SystemSetting setting = getById(REGISTER_ENABLED_KEY);
    return setting != null && Boolean.parseBoolean(setting.getSettingValue());
  }

  @Override
  @RedisCacheEvict(cacheNames = {"registration:register"})
  public boolean updateRegisterEnabled(boolean enabled) {
    SystemSetting setting =
        SystemSetting.builder()
            .settingKey(REGISTER_ENABLED_KEY)
            .settingValue(String.valueOf(enabled))
            .build();
    saveOrUpdate(setting);
    return enabled;
  }

  @Override
  @RedisCached(cacheName = "registration:activation", key = "'enabled'", ttlSeconds = 3600)
  public boolean isActivationEnabled() {
    SystemSetting setting = getById(ACTIVATION_ENABLED_KEY);
    return setting == null || Boolean.parseBoolean(setting.getSettingValue());
  }

  @Override
  @RedisCacheEvict(cacheNames = {"registration:activation"})
  public boolean updateActivationEnabled(boolean enabled) {
    SystemSetting setting =
        SystemSetting.builder()
            .settingKey(ACTIVATION_ENABLED_KEY)
            .settingValue(String.valueOf(enabled))
            .build();
    saveOrUpdate(setting);
    return enabled;
  }
}
