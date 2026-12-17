package com.yulinlin.data.security.jwt;

import jakarta.servlet.http.HttpServletRequest;

/**
 * 按客户端 IP 判断国家，供环境绑定使用。框架不内置 IP 库：注册一个此类型的 Bean，
 * 用 MaxMind、ip2region 或自有服务实现；也可配置 yulinlin.security.jwt.binding.country-header
 * 读取可信代理（如 Cloudflare 的 CF-IPCountry）写入的国家码。实现必须线程安全且足够快，每个请求都会调用。
 */
@FunctionalInterface
public interface CountryResolver {
    /**
     * @param clientIp 经 IpResolver（遵守 trusted-proxies）解析的客户端 IP，可能为 null
     * @param request  当前请求
     * @return ISO 3166-1 两位国家码（大小写不限）；识别不了返回 null。查询服务故障应抛异常，不要返回 null 冒充“未知”
     */
    String resolve(String clientIp, HttpServletRequest request);
}
