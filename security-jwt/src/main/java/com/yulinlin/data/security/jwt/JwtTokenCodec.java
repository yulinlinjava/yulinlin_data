package com.yulinlin.data.security.jwt;

import com.yulinlin.data.security.auth.IUserDetails;

import java.util.Map;

/**
 * 可替换的 Token 生成与验证协议；声明此类型的 Bean 即替换默认 JJWT 实现。
 * 两个方法必须成对工作且线程安全；默认链路无状态，不负责用户加载或服务端登录记录。
 */
public interface JwtTokenCodec {
    /**
     * 为已通过业务验证的用户生成 Token，解析后必须还原同一个 userId、deviceType 和 authType。
     * 生成器负责每次登录唯一的 tokenId、签发时间和过期时间，不得复用旧登录的 tokenId。
     * 可自定义声明名称、签名算法和密钥；接收用户对象不等于序列化整个对象，默认仅取用户 ID。
     * 不得修改传入用户对象，不得将密码等敏感资料写入 Token。
     * 框架不保存登录记录，也不通过服务端存储检测 tokenId 是否重复。
     */
    String generate(IUserDetails user, String deviceType, String authType);

    /**
     * 带绑定声明的生成：开启环境检测、Cookie 或 refresh 轮换时框架调用此方法。
     * 实现必须把 bindings 原样签入 Token，并在 {@link #parse} 返回的 {@link TokenInfo#bindings()} 中原样还原；
     * 框架签发后会回读比对，不一致时登录失败。未覆盖此方法的 Codec 只能在没有绑定声明时使用。
     */
    default String generate(IUserDetails user, String deviceType, String authType, Map<String, String> bindings) {
        if (bindings == null || bindings.isEmpty()) return generate(user, deviceType, authType);
        throw new IllegalStateException("当前 JwtTokenCodec 不支持绑定声明：开启 env-check、cookie 或 refresh 时，"
                + "请覆盖 generate(user, deviceType, authType, bindings) 并在 parse 中还原 bindings");
    }

    /**
     * 验证签名及所需签发方等约束后解析声明；不允许只做 BASE64 解码就返回用户身份。
     * 无效、过期、被篡改的 Token 返回 null，或抛出 LoginException。
     * 密钥服务等基础设施故障应抛出其他异常，不要当作正常匿名请求吞掉。
     * 缺少或非法的 authType/deviceType 必须拒绝，不为旧 Token 补默认认证方式。
     * 返回后管理器仍会检查时间、绑定声明并按 userId 加载用户，不额外检查登录记录或注销状态。
     */
    TokenInfo parse(String token);
}
