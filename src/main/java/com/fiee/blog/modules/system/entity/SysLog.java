package com.fiee.blog.modules.system.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;

import java.time.LocalDateTime;
import java.util.Date;
import lombok.Data;

/**
 * 系统操作日志表
 * @TableName tb_sys_log
 */
@TableName(value ="tb_sys_log")
@Data
public class SysLog {
    /**
     * 主键ID
     */
    @TableId(type = IdType.AUTO)
    private Long id;

    /**
     * 操作人标识
     */
    private String operator;

    /**
     * 操作描述
     */
    private String operation;

    /**
     * 请求方法名
     */
    private String method;

    /**
     * 请求参数
     */
    private String params;

    /**
     * 响应结果
     */
    private String result;

    /**
     * 执行耗时(毫秒)
     */
    private Long costTime;

    /**
     * 客户端IP
     */
    private String ip;

    /**
     * 请求URL
     */
    private String url;

    /**
     * HTTP请求方式
     */
    private String httpMethod;

    /**
     * 操作状态 (1:成功 0:失败)
     */
    private Integer status;

    /**
     * 异常堆栈信息
     */
    private String exceptionInfo;

    /**
     * 创建时间
     */
    private LocalDateTime createTime;

}