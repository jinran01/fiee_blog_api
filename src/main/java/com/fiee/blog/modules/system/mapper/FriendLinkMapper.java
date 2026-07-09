package com.fiee.blog.modules.system.mapper;

import com.baomidou.mybatisplus.core.metadata.IPage;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.fiee.blog.modules.system.entity.FriendLink;
import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.fiee.blog.modules.system.param.LinkQueryParam;
import org.apache.ibatis.annotations.Param;

/**
* @author FIEE
* @description 针对表【tb_friend_link(友情链接表)】的数据库操作Mapper
* @createDate 2026-06-27 13:29:16
* @Entity com.fiee.blog.modules.system.entity.FriendLink
*/
public interface FriendLinkMapper extends BaseMapper<FriendLink> {
    /**
     * 🎯 自定义友链分页查询
     * @param page 分页拦截器核心参数，必须放在第一位
     * @param queryParam 查询过滤参数
     */
    IPage<FriendLink> selectLinkPage(Page<FriendLink> page, @Param("query") LinkQueryParam queryParam);
}




