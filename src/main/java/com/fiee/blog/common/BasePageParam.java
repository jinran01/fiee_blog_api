package com.fiee.blog.common;

import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import lombok.Data;

/**
 * 统一的分页基础参数类
 * 以后其他实体类的查询参数只要 extends 这个类，就自动拥有了分页能力
 */
@Data
public class BasePageParam {

    /**
     * 单页最大条数上限，防止恶意传大 size 触发慢查询放大或 OOM
     */
    private static final int MAX_PAGE_SIZE = 100;

    private Integer current = 1;
    private Integer size = 10;

    /**
     * 统一的分页对象构造方法
     * 有分页的话就直接调用此方法生成 MyBatis-Plus 需要的 Page 对象
     */
    public <T> Page<T> buildPage() {
        int cur = (current == null || current < 1) ? 1 : current;
        int s = Math.min(Math.max(size == null ? 10 : size, 1), MAX_PAGE_SIZE);
        return new Page<>(cur, s);
    }
}
