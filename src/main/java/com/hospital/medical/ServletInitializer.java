package com.hospital.medical;

import org.springframework.boot.builder.SpringApplicationBuilder;
import org.springframework.boot.web.servlet.support.SpringBootServletInitializer;

/**
 * 外置 Tomcat 部署入口（实验七）。
 *
 * <p>Spring Boot 打成 war 部署到独立 Tomcat 时，容器不会执行 main 方法，
 * 而是通过 ServletContainerInitializer 找到本类，由它把 Spring 上下文装进外部容器。
 * 打成 jar 运行时本类不参与启动，二者互不影响。</p>
 */
public class ServletInitializer extends SpringBootServletInitializer {

    @Override
    protected SpringApplicationBuilder configure(SpringApplicationBuilder builder) {
        return builder.sources(MedicalApplication.class);
    }
}
