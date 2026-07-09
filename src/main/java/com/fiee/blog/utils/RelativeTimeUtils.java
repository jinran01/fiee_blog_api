package com.fiee.blog.utils;

import java.time.Duration;
import java.time.LocalDateTime;

public class RelativeTimeUtils {
    public static String format(LocalDateTime dateTime) {
        if (dateTime == null) return "";
        
        LocalDateTime now = LocalDateTime.now();
        Duration duration = Duration.between(dateTime, now);
        
        long seconds = duration.getSeconds();
        if (seconds < 60) return "刚刚";
        
        long minutes = duration.toMinutes();
        if (minutes < 60) return minutes + "分钟前";
        
        long hours = duration.toHours();
        if (hours < 24) return hours + "小时前";
        
        long days = duration.toDays();
        if (days == 1) return "昨天";
        if (days < 7) return days + "天前";
        
        // 超过7天直接显示月日
        return dateTime.getMonthValue() + "月" + dateTime.getDayOfMonth() + "日";
    }
}