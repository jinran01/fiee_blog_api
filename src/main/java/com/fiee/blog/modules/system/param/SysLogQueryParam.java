package com.fiee.blog.modules.system.param;

import com.fiee.blog.common.BasePageParam;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;
import lombok.EqualsAndHashCode;

/**
 * 系统日志多条件分页查询对象
 */
@Data
@EqualsAndHashCode(callSuper = true)
@Schema(description = "系统日志查询过滤参数")
public class SysLogQueryParam extends BasePageParam {

    @Schema(description = "用户名")
    private String operator;

    @Schema(description = "操作描述模糊搜索")
    private String operation;

    @Schema(description = "操作状态 (1:成功 0:失败)")
    private Integer status;

    @Schema(description = "检索起始时间 (格式: yyyy-MM-dd HH:mm:ss)")
    private String startTime;

    @Schema(description = "检索截止时间 (格式: yyyy-MM-dd HH:mm:ss)")
    private String endTime;
}