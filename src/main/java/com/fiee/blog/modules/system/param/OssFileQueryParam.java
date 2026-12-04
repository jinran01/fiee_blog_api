package com.fiee.blog.modules.system.param;

import com.fiee.blog.common.BasePageParam;
import lombok.Data;
import lombok.EqualsAndHashCode;

/**
 * OSS 素材分页查询参数
 */
@Data
@EqualsAndHashCode(callSuper = true)
public class OssFileQueryParam extends BasePageParam {

    /**
     * 业务类型：image / text / 不传查全部
     */
    private String bizType;

    /**
     * 按原始文件名模糊搜索
     */
    private String keyword;

    public OssFileQueryParam() {
        this.setSize(24);
    }
}
