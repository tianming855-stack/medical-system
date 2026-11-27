package com.hospital.medical.security;

import java.lang.annotation.Documented;
import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/**
 * 接口级角色声明，声明式 RBAC 的入口。
 * 标注在控制器方法或类上，拦截器在进入业务方法前判定，业务代码不再关心权限。
 */
@Target({ElementType.METHOD, ElementType.TYPE})
@Retention(RetentionPolicy.RUNTIME)
@Documented
public @interface RequireRole {

    /** 允许访问的角色，满足其一即放行 */
    Role[] value();
}
