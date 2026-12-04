package com.fiee.blog.modules.system.controller;

import com.baomidou.mybatisplus.core.metadata.IPage;
import com.fiee.blog.common.annotation.AccessLimit;
import com.fiee.blog.common.annotation.Log;
import com.fiee.blog.common.result.Result;
import com.fiee.blog.common.storage.StorageSignStrategy;
import com.fiee.blog.modules.system.model.dto.OssFileRecordDTO;
import com.fiee.blog.modules.system.model.dto.OssSyncDTO;
import com.fiee.blog.modules.system.model.vo.OssFileCheckVO;
import com.fiee.blog.modules.system.model.vo.OssFileVO;
import com.fiee.blog.modules.system.model.vo.OssOrphanScanVO;
import com.fiee.blog.modules.system.model.vo.OssSyncVO;
import com.fiee.blog.modules.system.model.vo.UploadSignVO;
import com.fiee.blog.modules.system.param.OssFileQueryParam;
import com.fiee.blog.modules.system.service.OssFileService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@Tag(name = "对象存储与素材管理", description = "提供 OSS 上传签名、MD5 秒传校验、素材登记、分页管理、同步删除与存量同步服务")
@RestController
@RequestMapping("/api/v1/sys/oss")
public class OssController {

    @Autowired
    private StorageSignStrategy storageSignStrategy;

    @Autowired
    private OssFileService ossFileService;

    @Operation(summary = "获取上传签名", description = "前端在直传文件前需先获取此授权凭证")
    @GetMapping("/signature")
    public Result<UploadSignVO> getSignature(
            @Parameter(description = "上传文件类型: image(图片), text(文本/Markdown)")
            @RequestParam(value = "type", defaultValue = "image") String type) {
        UploadSignVO signVO = storageSignStrategy.generateSignature(type);
        return Result.success(signVO);
    }

    @Operation(summary = "MD5 秒传校验", description = "上传前根据 32 位小写文件 MD5 检查是否已存在，命中则 0 字节秒传")
    @GetMapping("/check")
    public Result<OssFileCheckVO> checkByMd5(
            @Parameter(description = "32位小写文件MD5", required = true) @RequestParam("md5") String md5,
            @Parameter(description = "业务类型: image / text") @RequestParam(value = "bizType", defaultValue = "image") String bizType) {
        return Result.success(ossFileService.checkByMd5(md5, bizType));
    }

    @AccessLimit(seconds = 60, maxCount = 60)
    @Log("登记OSS上传素材")
    @Operation(summary = "直传完成登记入库", description = "前端直传 OSS 成功后登记元数据入库，并发冲突幂等返回已有记录")
    @PostMapping("/record")
    public Result<OssFileVO> recordUploadedFile(@Validated @RequestBody OssFileRecordDTO dto) {
        return Result.success(ossFileService.recordUploadedFile(dto));
    }

    @Operation(summary = "分页查询素材列表", description = "支持按业务类型与原始文件名模糊搜索，默认每页 24 条")
    @GetMapping("/page")
    public Result<IPage<OssFileVO>> getOssFilePage(OssFileQueryParam queryParam) {
        return Result.success(ossFileService.getOssFilePage(queryParam));
    }

    @AccessLimit(seconds = 60, maxCount = 20)
    @Log("删除OSS素材")
    @Operation(summary = "单条/批量删除素材", description = "校验路径白名单与文章/头像引用，事务提交后同步删除云端 OSS 对象")
    @DeleteMapping("/delete")
    public Result<Integer> deleteOssFiles(@RequestBody List<Long> ids) {
        return Result.success(ossFileService.deleteOssFiles(ids));
    }

    @AccessLimit(seconds = 60, maxCount = 3)
    @Log("同步OSS历史存量文件")
    @Operation(summary = "一键同步OSS历史存量文件", description = "分页扫描阿里云 OSS 业务目录并将历史存量文件去重补录入库")
    @PostMapping("/sync")
    public Result<OssSyncVO> syncHistoryFiles(@RequestBody(required = false) OssSyncDTO syncDTO) {
        return Result.success(ossFileService.syncHistoryFiles(syncDTO));
    }

    @AccessLimit(seconds = 60, maxCount = 5)
    @Log("扫描OSS孤儿素材")
    @Operation(summary = "扫描未被引用的孤儿素材", description = "扫描数据库全表引用及所有文章 .md 正文内嵌图片，返回零引用素材清单供预览确认后再删除")
    @GetMapping("/orphans")
    public Result<OssOrphanScanVO> scanOrphanFiles(
            @Parameter(description = "可选过滤业务类型: image / text，不传查全部")
            @RequestParam(value = "bizType", required = false) String bizType) {
        return Result.success(ossFileService.scanOrphanFiles(bizType));
    }
}