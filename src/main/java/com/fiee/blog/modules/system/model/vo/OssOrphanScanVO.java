package com.fiee.blog.modules.system.model.vo;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.util.List;

/**
 * OSS 孤儿素材扫描结果 VO
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class OssOrphanScanVO {

    /**
     * 本次扫描的 tb_oss_file 总数
     */
    private int totalScanned;

    /**
     * 扫描出的孤儿素材数量
     */
    private int orphanCount;

    /**
     * 可释放的总空间大小（字节）
     */
    private long totalOrphanSize;

    /**
     * 拉取文章 .md 正文失败的数量（大于 0 时请谨慎删除图片，避免误删正文插图）
     */
    private int failedMarkdownCount;

    /**
     * 风险提示信息（全部 .md 拉取成功时为空）
     */
    private String warning;

    /**
     * 孤儿素材列表（确认后可将其中 id 列表传给 DELETE /api/v1/sys/oss/delete 同步删库和云端）
     */
    private List<OssFileVO> orphans;
}
