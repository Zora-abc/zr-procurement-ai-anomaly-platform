package com.zr.procurement.config;

import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.zr.procurement.entity.SysUser;
import com.zr.procurement.mapper.SysUserMapper;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.CommandLineRunner;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;

/**
 * 启动时初始化管理员账号（凭据来自环境变量 ZR_ADMIN_USERNAME / ZR_ADMIN_PASSWORD）。
 * 仅在账号不存在时创建，已存在时不覆盖密码，避免重启后重置管理员修改过的密码。
 * Author: zr
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class ZrDataInitRunner implements CommandLineRunner {
    private final SysUserMapper userMapper;
    private final PasswordEncoder passwordEncoder;
    private final ZrProperties props;

    @Override
    public void run(String... args) {
        String username = props.getAdmin().getUsername();
        String password = props.getAdmin().getPassword();
        SysUser exist = userMapper.selectOne(Wrappers.<SysUser>lambdaQuery().eq(SysUser::getUsername, username));
        if (exist == null) {
            SysUser user = new SysUser();
            user.setUsername(username);
            user.setPasswordHash(passwordEncoder.encode(password));
            user.setDisplayName("系统管理员");
            user.setRole("ADMIN");
            user.setStatus(1);
            userMapper.insert(user);
            log.info("[zr] 已初始化管理员账号: {}", username);
        }
        log.info("[zr] 当前 AI 提供方: {}", props.getAi().getProvider());
    }
}
