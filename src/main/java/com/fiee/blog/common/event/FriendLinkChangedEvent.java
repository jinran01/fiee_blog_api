package com.fiee.blog.common.event;


import com.fiee.blog.modules.system.entity.FriendLink;
import org.springframework.context.ApplicationEvent;

public class FriendLinkChangedEvent extends ApplicationEvent {
    
    // 携带的旧数据（用于判断状态是否改变，比如原本是 0-待审核，现在变 1-通过）
    private final FriendLink oldLink;
    // 携带的新数据
    private final FriendLink newLink;

    public FriendLinkChangedEvent(Object source, FriendLink oldLink, FriendLink newLink) {
        super(source);
        this.oldLink = oldLink;
        this.newLink = newLink;
    }

    public FriendLink getOldLink() { return oldLink; }
    public FriendLink getNewLink() { return newLink; }
}