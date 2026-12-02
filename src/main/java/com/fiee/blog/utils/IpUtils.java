package com.fiee.blog.utils;

import jakarta.servlet.http.HttpServletRequest;
import org.lionsoul.ip2region.xdb.Searcher;
import org.springframework.core.io.ClassPathResource;
import org.springframework.util.FileCopyUtils;

import java.io.File;
import java.io.FileOutputStream;
import java.io.InputStream;

public class IpUtils {

    private static Searcher searcher;

    // 🎯 静态代码块：项目启动时预加载 xdb 词典文件到内存中
    static {
//        try {
//            // 确保你的 resources 目录下有 ip2region.xdb 文件
//            ClassPathResource resource = new ClassPathResource("ip2region.xdb");
//            InputStream is = resource.getInputStream();
//
//            // 将文件流完整拷贝为 byte 数组
//            byte[] cBuff = FileCopyUtils.copyToByteArray(is);
//
//            // 初始化完全内存版的 Searcher（微秒级极速定位）
//            searcher = Searcher.newWithBuffer(cBuff);
//        } catch (Exception e) {
//            System.err.println("❌ ip2region.xdb 离线词典加载失败，请检查 resources 目录！");
//            e.printStackTrace();
//        }
        try {
            // 1. 获取 JAR 内部的资源输入流
            ClassPathResource resource = new ClassPathResource("ip2region_v4.xdb");
            InputStream is = resource.getInputStream();

            // 2. 在系统的临时目录下创建一个临时文件 (这是解决 JAR 无法读取文件的关键)
            File tempFile = File.createTempFile("ip2region_v4", ".xdb");
            tempFile.deleteOnExit(); // 程序退出时自动删除

            // 3. 将流拷贝到临时文件
            try (FileOutputStream fos = new FileOutputStream(tempFile)) {
                byte[] buffer = new byte[1024];
                int len;
                while ((len = is.read(buffer)) != -1) {
                    fos.write(buffer, 0, len);
                }
            }
            is.close();

            // 4. 使用临时文件的绝对路径进行初始化 (Searcher 需要一个物理文件路径)
            searcher = Searcher.newWithFileOnly(tempFile.getAbsolutePath());

        } catch (Exception e) {
            System.err.println("❌ IP 离线词典加载失败！请检查 JAR 包中是否存在 ip2region.xdb");
            e.printStackTrace();
        }
    }

    /**
     * 获取客户端真实穿透 IP
     */
    public static String getIpAddress(HttpServletRequest request) {
        String ip = request.getHeader("X-Forwarded-For");
        if (ip == null || ip.length() == 0 || "unknown".equalsIgnoreCase(ip)) {
            ip = request.getHeader("X-Real-IP");
        }
        if (ip == null || ip.length() == 0 || "unknown".equalsIgnoreCase(ip)) {
            ip = request.getRemoteAddr();
        }
        // 处理多级反向代理产生的逗号拼接 IP，取第一个真实的
        if (ip != null && ip.contains(",")) {
            ip = ip.split(",")[0].trim();
        }
        // 统一将本地 IPv6 回环地址归一化为 127.0.0.1，方便限流与访客统计键统一
        return "0:0:0:0:0:0:0:1".equals(ip) ? "127.0.0.1" : ip;
    }

    /**
     * 解析 IP 提取中国省份/直辖市名称
     * @param ip 要解析的 IP 地址
     * @return 格式化后的省份名称（如 "广东", "北京"），匹配 ECharts GeoJSON 规范
     */
    public static String getProvince(String ip) {
        if (ip == null || ip.isEmpty() || searcher == null) {
            return "未知";
        }

        try {
            // 解析结果的原始格式通常为：国家|区域|省份|城市|ISP
            // 例如："中国|0|广东省|深圳市|电信"
            String region = searcher.search(ip);
            if (region != null) {
                String[] parts = region.split("\\|");

                // 确保数据数组长度正常且不是内网/无效 IP
                if (parts.length > 2 && !"0".equals(parts[1])) {
                    String province = parts[1];

                    // 🎯 关键脱水清洗：剥离行政后缀，使其能与 ECharts 的 nameMap 无缝映射
                    return province.replace("省", "")
                            .replace("市", "")
                            .replace("维吾尔自治区", "")
                            .replace("壮族自治区", "")
                            .replace("回族自治区", "")
                            .replace("自治区", "");
                }
            }
        } catch (Exception e) {
            // 遇到本地回路 IP (127.0.0.1) 或解析失败时，安全托底
            return "未知";
        }
        return "未知";
    }

    /**
     * 优雅停机时释放内存
     */
    public static void destroy() {
        if (searcher != null) {
            try {
                searcher.close();
            } catch (Exception e) {
                e.printStackTrace();
            }
        }
    }
}