package com.smartcourse.backend.kingbase.config;

import javax.sql.DataSource;
import jakarta.persistence.EntityManagerFactory;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.data.jpa.repository.config.EnableJpaRepositories;
import org.springframework.jdbc.datasource.DriverManagerDataSource;
import org.springframework.orm.jpa.JpaTransactionManager;
import org.springframework.orm.jpa.JpaVendorAdapter;
import org.springframework.orm.jpa.LocalContainerEntityManagerFactoryBean;
import org.springframework.orm.jpa.vendor.HibernateJpaVendorAdapter;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.annotation.EnableTransactionManagement;

@org.springframework.context.annotation.Profile("kingbase & !test")
@Configuration
@EnableTransactionManagement
@EnableJpaRepositories(
        basePackages = "com.smartcourse.backend.kingbase.repository",
        entityManagerFactoryRef = "kingbaseEntityManagerFactory",
        transactionManagerRef = "kingbaseTransactionManager"
)
public class KingbaseDataSourceConfig {

    @Value("${spring.datasource.kingbase.url}")
    private String url;

    @Value("${spring.datasource.kingbase.username}")
    private String username;

    @Value("${spring.datasource.kingbase.password}")
    private String password;

    @Value("${spring.datasource.kingbase.driver-class-name}")
    private String driverClassName;

    @Value("${smart-course.kingbase.ddl:validate}")
    private String ddl;

    @Bean
    public DataSource kingbaseDataSource() {
        DriverManagerDataSource dataSource = new DriverManagerDataSource();
        dataSource.setDriverClassName(driverClassName);
        dataSource.setUrl(url);
        dataSource.setUsername(username);
        dataSource.setPassword(password);
        return dataSource;
    }

    @Bean
    public LocalContainerEntityManagerFactoryBean kingbaseEntityManagerFactory(
            @Qualifier("kingbaseDataSource") DataSource dataSource) {
        LocalContainerEntityManagerFactoryBean em = new LocalContainerEntityManagerFactoryBean();
        em.setDataSource(dataSource);
        em.setPackagesToScan("com.smartcourse.backend.kingbase.entity");
        em.setPersistenceUnitName("kingbase");

        JpaVendorAdapter vendorAdapter = new HibernateJpaVendorAdapter();
        em.setJpaVendorAdapter(vendorAdapter);

        java.util.Properties props = new java.util.Properties();
        props.setProperty("hibernate.dialect", "org.hibernate.dialect.PostgreSQLDialect");
        props.setProperty("hibernate.hbm2ddl.auto", ddl);
        props.setProperty("hibernate.format_sql", "true");
        em.setJpaProperties(props);

        return em;
    }

    @Bean
    public PlatformTransactionManager kingbaseTransactionManager(
            @Qualifier("kingbaseEntityManagerFactory") EntityManagerFactory entityManagerFactory) {
        return new JpaTransactionManager(entityManagerFactory);
    }
}
