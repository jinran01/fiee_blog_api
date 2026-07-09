package com.fiee.blog.modules.system.model.dto;

import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.io.Serial;
import java.io.Serializable;

@Data
@NoArgsConstructor
@AllArgsConstructor
public class LinkApproveMessage implements Serializable {
    @Serial
    private static final long serialVersionUID = 1L;

    private String email;      // 接收人邮箱
    private String linkName;   // 对方网站名称
    private Integer status;    // 审批状态：1-通过，2-拒绝
    private String reason;     // 拒绝原因或寄语
}