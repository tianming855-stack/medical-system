package com.hospital.medical.common;

import com.hospital.medical.exception.BizException;

/**
 * 实验八：分页参数守卫。
 *
 * <p>集成测试发现的问题：page=0&size=0、size=-5 这类非法分页参数会被直接传给
 * MyBatis-Plus，page=0 时等价于全表扫描，size 为负时 SQL 报错变成 500。
 * 统一在这里拦下，返回 400 与明确提示，同时给每页条数设上限，避免一次查出整张表。</p>
 */
public final class PageGuard {

    private static final long MAX_PAGE_SIZE = 200;

    private PageGuard() {
    }

    public static void check(long pageNum, long pageSize) {
        if (pageNum < 1) {
            throw new BizException(400, "页码必须大于等于 1");
        }
        if (pageSize < 1 || pageSize > MAX_PAGE_SIZE) {
            throw new BizException(400, "每页条数必须在 1~" + MAX_PAGE_SIZE + " 之间");
        }
    }
}
