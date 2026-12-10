package com.yue.ai.kb.config;

import org.springframework.context.annotation.Configuration;
import org.springframework.web.servlet.config.annotation.CorsRegistry;
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer;

/**
 * Web 层配置：当前只有 CORS，供本地前端（Vite，默认 {@code localhost:5173}）跨域调用后端 {@code /api/**}。
 *
 * <h3>为什么这样设计</h3>
 * <p>前端开发服务器与后端 8080 不同源，开发期用 {@code allowedOriginPatterns("*")} 快速放开；
 * 但这是开发期便利，生产环境必须收敛为明确域名白名单，否则任意站点都能带凭证访问接口，
 * 存在 CSRF / 数据泄露风险。</p>
 *
 * <p>关键约束：{@code maxAge=3600} 缓存预检结果以降低 OPTIONS 探测开销；
 * 暴露 {@code Content-Type} 便于前端读取响应元信息。</p>
 */
@Configuration
public class WebConfig implements WebMvcConfigurer {

    /**
     * 注册 {@code /api/**} 的跨域规则。
     *
     * <p>生产收敛建议：把 {@code allowedOriginPatterns("*")} 改为具体来源（如 {@code https://kb.example.com}），
     * 并按需收紧 {@code allowedHeaders}。</p>
     *
     * @param registry Spring MVC 提供的 CORS 注册表
     */
    @Override
    public void addCorsMappings(CorsRegistry registry) {
        registry.addMapping("/api/**")
                // 仅开发期放开；上线前替换为具体域名白名单
                .allowedOriginPatterns("*")
                .allowedMethods("GET", "POST", "PUT", "DELETE", "OPTIONS")
                .allowedHeaders("*")
                .exposedHeaders("Content-Type")
                .maxAge(3600);
    }
}
