package com.fiee.blog.modules.article.service;

import com.baomidou.mybatisplus.core.metadata.IPage;
import com.fiee.blog.modules.article.entity.Tag;
import com.baomidou.mybatisplus.extension.service.IService;
import com.fiee.blog.modules.article.model.vo.PortalTagVO;
import com.fiee.blog.modules.article.param.TagQueryParam;

import java.util.List;

/**
* @author FIEE
* @description 针对表【tb_tag(文章标签表)】的数据库操作Service
* @createDate 2026-06-13 18:18:38
*/
public interface TagService extends IService<Tag> {
    /**
     * 获取全量已登记的标签名称集合
     *
     * @return 标签名称 String 列表
     */
    List<String> getAllTagNames();

    List<PortalTagVO> getPortalTagList();

    /**
     * 分页及条件过滤检索标签列表
     * 🎯 已更新：采用统一的 TagQueryParam DTO 替代分散入参
     *
     * @param queryParam 过滤检索参数
     * @return 分页结果封装
     */
    IPage<Tag> getTagPage(TagQueryParam queryParam);

    /**
     * 安全保存或更新标签实体
     *
     * @param tag 待保存的标签对象 (内置重名校验)
     */
    void saveOrUpdateTag(Tag tag);

    /**
     * 安全级联删除标签本体及其中间表绑定关系
     *
     * @param id 标签ID
     */
    void deleteTag(Long id);
}
