package com.fiee.blog.modules.system.service;

import com.baomidou.mybatisplus.core.metadata.IPage;
import com.baomidou.mybatisplus.extension.service.IService;
import com.fiee.blog.modules.system.entity.OssFile;
import com.fiee.blog.modules.system.model.dto.OssFileRecordDTO;
import com.fiee.blog.modules.system.model.dto.OssSyncDTO;
import com.fiee.blog.modules.system.model.vo.OssFileCheckVO;
import com.fiee.blog.modules.system.model.vo.OssFileVO;
import com.fiee.blog.modules.system.model.vo.OssOrphanScanVO;
import com.fiee.blog.modules.system.model.vo.OssSyncVO;
import com.fiee.blog.modules.system.param.OssFileQueryParam;

import java.util.List;

/**
 * OSS 素材管理与 MD5 秒传服务
 */
public interface OssFileService extends IService<OssFile> {

    /**
     * MD5 秒传校验
     */
    OssFileCheckVO checkByMd5(String md5, String bizType);

    /**
     * 直传完成后登记入库（并发幂等）
     */
    OssFileVO recordUploadedFile(OssFileRecordDTO dto);

    /**
     * 素材分页查询
     */
    IPage<OssFileVO> getOssFilePage(OssFileQueryParam queryParam);

    /**
     * 单条 / 批量删除素材（路径白名单校验 + 引用校验 + 事务提交后同步删除云端对象）
     */
    int deleteOssFiles(List<Long> ids);

    /**
     * 一键同步 OSS 历史存量文件入库
     */
    OssSyncVO syncHistoryFiles(OssSyncDTO syncDTO);

    /**
     * 扫描未被引用的孤儿素材（包含数据库全表字段引用 + 拉取文章 .md 正文扫描内嵌插图）
     *
     * @param bizType 可选过滤：image / text / 空查全部
     */
    OssOrphanScanVO scanOrphanFiles(String bizType);
}
