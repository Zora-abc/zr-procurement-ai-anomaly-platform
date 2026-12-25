package com.zr.procurement.security;

import com.zr.procurement.config.ZrProperties;
import io.jsonwebtoken.Claims;
import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.security.Keys;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

import javax.crypto.SecretKey;
import java.nio.charset.StandardCharsets;
import java.util.Date;

/**
 * JWT 工具 - zr
 */
@Component
@RequiredArgsConstructor
public class JwtTokenUtil {
    private final ZrProperties props;

    private SecretKey key() {
        return Keys.hmacShaKeyFor(props.getJwt().getSecret().getBytes(StandardCharsets.UTF_8));
    }

    public String generate(String username, String role) {
        Date now = new Date();
        Date exp = new Date(now.getTime() + props.getJwt().getExpirationMs());
        return Jwts.builder()
                .subject(username)
                .claim("role", role)
                .claim("issuer", "zr-procurement-ai")
                .issuedAt(now)
                .expiration(exp)
                .signWith(key())
                .compact();
    }

    public Claims parse(String token) {
        return Jwts.parser().verifyWith(key()).build().parseSignedClaims(token).getPayload();
    }

    public String username(String token) {
        return parse(token).getSubject();
    }
}
