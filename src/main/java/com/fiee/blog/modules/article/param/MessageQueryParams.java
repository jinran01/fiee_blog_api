package com.fiee.blog.modules.article.param;

import com.fiee.blog.common.BasePageParam;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;
import lombok.EqualsAndHashCode;

@Data
@EqualsAndHashCode(callSuper = true)
@Schema(description = "分类分页条件查询参数")
public class MessageQueryParams extends BasePageParam {
    private Integer pageNum = 1;
    private Integer pageSize = 10;
    
    // 模糊检索过滤字段
    private String nickname;
    private String content;

    // 留言状态过滤：0-已通过(显示)，1-已隐藏；不传查全部
    private Integer status;
}