package com.campusloop.common;

import java.util.List;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Configuration;
import org.springframework.web.method.support.HandlerMethodArgumentResolver;
import org.springframework.web.servlet.config.annotation.CorsRegistry;
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer;

import com.campusloop.auth.LoginUserArgumentResolver;

@Configuration
public class WebConfig implements WebMvcConfigurer {

    private final LoginUserArgumentResolver loginUserArgumentResolver;
    private final String[] corsOrigins;

    public WebConfig(LoginUserArgumentResolver loginUserArgumentResolver,
                     @Value("${app.cors-origins}") String[] corsOrigins) {
        this.loginUserArgumentResolver = loginUserArgumentResolver;
        this.corsOrigins = corsOrigins;
    }

    /** 컨트롤러에서 @Login LoginUser 파라미터를 쓸 수 있게 한다. */
    @Override
    public void addArgumentResolvers(List<HandlerMethodArgumentResolver> resolvers) {
        resolvers.add(loginUserArgumentResolver);
    }

    /** 다른 포트에서 실행되는 프론트엔드가 API를 호출할 수 있게 허용한다. */
    @Override
    public void addCorsMappings(CorsRegistry registry) {
        registry.addMapping("/**")
                .allowedOriginPatterns(corsOrigins)
                .allowedMethods("GET", "POST", "PUT", "PATCH", "DELETE", "OPTIONS")
                .allowedHeaders("*");
    }
}
