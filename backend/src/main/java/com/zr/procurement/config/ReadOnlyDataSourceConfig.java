package com.zr.procurement.config;

import com.zaxxer.hikari.HikariConfig;
import com.zaxxer.hikari.HikariDataSource;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.boot.autoconfigure.jdbc.DataSourceProperties;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Primary;
import org.springframework.jdbc.core.JdbcTemplate;

import javax.sql.DataSource;

/**
 * 双数据源配置：
 * - primaryDataSource：可读写主数据源（导入、异常流转等），标记 @Primary 供 MyBatis-Plus 使用
 * - readOnlyDataSource：只读账号 zr_readonly，专供 AI 问数执行 SQL，从数据库权限层兜底
 * Author: zr
 */
@Configuration
public class ReadOnlyDataSourceConfig {

    @Bean
    @Primary
    @ConfigurationProperties("spring.datasource")
    public DataSource primaryDataSource(DataSourceProperties props) {
        return props.initializeDataSourceBuilder().type(HikariDataSource.class).build();
    }

    @Bean(name = "readOnlyDataSource")
    public DataSource readOnlyDataSource() {
        HikariConfig cfg = new HikariConfig();
        cfg.setJdbcUrl("jdbc:mysql://localhost:3306/zr_procurement_ai_db?useUnicode=true&characterEncoding=utf8&serverTimezone=Asia/Shanghai&allowPublicKeyRetrieval=true&useSSL=false");
        cfg.setUsername("zr_readonly");
        cfg.setPassword("zr_readonly");
        cfg.setDriverClassName("com.mysql.cj.jdbc.Driver");
        cfg.setMaximumPoolSize(5);
        cfg.setPoolName("zr-readonly-pool");
        cfg.setReadOnly(true);
        return new HikariDataSource(cfg);
    }

    @Bean(name = "readOnlyJdbcTemplate")
    public JdbcTemplate readOnlyJdbcTemplate(@Qualifier("readOnlyDataSource") DataSource ds) {
        return new JdbcTemplate(ds);
    }
}
