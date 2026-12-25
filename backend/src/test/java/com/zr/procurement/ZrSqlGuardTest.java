package com.zr.procurement;

import com.zr.procurement.common.ZrBizException;
import com.zr.procurement.config.ZrProperties;
import com.zr.procurement.service.ZrSqlGuard;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

/**
 * zr · SQL 五重护栏单元测试
 */
class ZrSqlGuardTest {
    private final ZrSqlGuard guard = new ZrSqlGuard(new ZrProperties());

    @Test
    void allowSelect() {
        ZrSqlGuard.GuardResult r = guard.validate("SELECT category, COUNT(*) AS cnt FROM product GROUP BY category");
        assertTrue(r.safeSql().toUpperCase().contains("LIMIT 200"));
        assertEquals("LOW", r.riskLevel());
    }

    @Test
    void blockDelete() {
        assertThrows(ZrBizException.class, () -> guard.validate("DELETE FROM product WHERE id = 1"));
    }

    @Test
    void blockMultiStatement() {
        assertThrows(ZrBizException.class, () -> guard.validate("SELECT * FROM product; DROP TABLE product"));
    }

    @Test
    void blockSensitiveTable() {
        assertThrows(ZrBizException.class, () -> guard.validate("SELECT * FROM sys_user"));
    }

    @Test
    void blockDangerousFunction() {
        assertThrows(ZrBizException.class, () -> guard.validate("SELECT LOAD_FILE('/etc/passwd') FROM product"));
    }

    @Test
    void blockOversizeLimit() {
        assertThrows(ZrBizException.class, () -> guard.validate("SELECT * FROM product LIMIT 99999"));
    }

    @Test
    void allowKeywordInStringLiteral() {
        // 字符串字面量中的 DELETE 是合法查询条件，不应被误杀
        ZrSqlGuard.GuardResult r = guard.validate(
                "SELECT sku_code FROM product_op_log WHERE op_type = 'DELETE' AND op_result = 'FAILED'");
        assertTrue(r.safeSql().contains("op_type = 'DELETE'"));
    }

    @Test
    void blockUpdateEvenWithLiteral() {
        assertThrows(ZrBizException.class,
                () -> guard.validate("UPDATE product SET name = 'OK' WHERE id = 1"));
    }
}
