package com.fiee.blog.modules.system.param;

import com.fiee.blog.common.BasePageParam;
import lombok.Data;
import lombok.EqualsAndHashCode;

@Data
@EqualsAndHashCode(callSuper = true)
public class LinkQueryParam extends BasePageParam {
    
    private Integer status;   // 状态：0-待审核, 1-通过, 2-拒绝
    private String keywords;  // 搜索关键词（网站名或简介）
}