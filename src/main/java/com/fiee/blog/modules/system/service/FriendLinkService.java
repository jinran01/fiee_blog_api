package com.fiee.blog.modules.system.service;

import com.baomidou.mybatisplus.core.metadata.IPage;
import com.fiee.blog.modules.system.entity.FriendLink;
import com.baomidou.mybatisplus.extension.service.IService;
import com.fiee.blog.modules.system.model.vo.PortalFriendLinkVO;
import com.fiee.blog.modules.system.param.LinkQueryParam;

import java.util.List;

/**
* @author FIEE
* @description 针对表【tb_friend_link(友情链接表)】的数据库操作Service
* @createDate 2026-06-27 13:29:16
*/
public interface FriendLinkService extends IService<FriendLink> {
    List<PortalFriendLinkVO> listActiveLinks();

    IPage<FriendLink> getLinkPage(LinkQueryParam linkQueryParam);

    boolean updateLinkAndNotify(FriendLink friendLink);

    /**
     * 申请友链
     * @param friendLink
     * @return
     */
    boolean applyLink(FriendLink friendLink);
}
