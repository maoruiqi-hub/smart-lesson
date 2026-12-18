package com.neu.CoursePlatform.student.guide.config;

import org.mybatis.spring.annotation.MapperScan;
import org.springframework.context.annotation.Configuration;

/**
 * C 模块独立声明自己的 Mapper 扫描路径，避免修改公共 Application 的 @MapperScan。
 */
@Configuration
@MapperScan("com.neu.CoursePlatform.student.guide.mapper")
public class GuideMapperConfig {
}
