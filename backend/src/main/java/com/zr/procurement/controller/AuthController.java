package com.zr.procurement.controller;

import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.zr.procurement.common.ErrorCode;
import com.zr.procurement.common.ZrBizException;
import com.zr.procurement.common.ZrResult;
import com.zr.procurement.dto.LoginRequest;
import com.zr.procurement.dto.LoginResponse;
import com.zr.procurement.entity.SysUser;
import com.zr.procurement.mapper.SysUserMapper;
import com.zr.procurement.security.JwtTokenUtil;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.web.bind.annotation.*;

/**
 * 登录与健康检查 - zr
 */
@RestController
@RequestMapping("/api")
@RequiredArgsConstructor
public class AuthController {
    private final SysUserMapper userMapper;
    private final PasswordEncoder passwordEncoder;
    private final JwtTokenUtil jwtTokenUtil;

    @GetMapping("/health")
    public ZrResult<String> health() {
        return ZrResult.ok("procurement-ai-platform is running");
    }

    @PostMapping("/auth/login")
    public ZrResult<LoginResponse> login(@Valid @RequestBody LoginRequest req) {
        SysUser u = userMapper.selectOne(Wrappers.<SysUser>lambdaQuery().eq(SysUser::getUsername, req.getUsername()));
        if (u == null || u.getStatus() == 0 || !passwordEncoder.matches(req.getPassword(), u.getPasswordHash())) {
            throw new ZrBizException(ErrorCode.UNAUTHORIZED, "用户名或密码错误");
        }
        String token = jwtTokenUtil.generate(u.getUsername(), u.getRole());
        return ZrResult.ok(new LoginResponse(token, u.getUsername(), u.getDisplayName(), u.getRole()));
    }

    @GetMapping("/auth/me")
    public ZrResult<String> me(org.springframework.security.core.Authentication auth) {
        return ZrResult.ok(auth.getName());
    }
}
