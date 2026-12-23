package com.campusloop.common;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Configuration;
import org.springframework.web.method.support.HandlerMethodArgumentResolver;
import org.springframework.web.servlet.config.annotation.CorsRegistry;
import org.springframework.web.servlet.config.annotation.ResourceHandlerRegistry;
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer;

import com.campusloop.auth.LoginUserArgumentResolver;

@Configuration
public class WebConfig implements WebMvcConfigurer {

    private final LoginUserArgumentResolver loginUserArgumentResolver;
    private final String[] corsOrigins;
    private final Path uploadDir;

    public WebConfig(LoginUserArgumentResolver loginUserArgumentResolver,
                     @Value("${app.cors-origins}") String[] corsOrigins,
                     @Value("${app.upload-dir}") String uploadDir) {
        this.loginUserArgumentResolver = loginUserArgumentResolver;
        this.corsOrigins = corsOrigins;
        this.uploadDir = Path.of(uploadDir).toAbsolutePath().normalize();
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

    /** 업로드한 사진을 http://서버주소/uploads/파일명 으로 볼 수 있게 한다. */
    @Override
    public void addResourceHandlers(ResourceHandlerRegistry registry) {
        try {
            Files.createDirectories(uploadDir);
        } catch (IOException e) {
            throw new IllegalStateException("업로드 폴더를 만들 수 없습니다: " + uploadDir, e);
        }
        registry.addResourceHandler("/uploads/**").addResourceLocations(uploadDir.toUri().toString());
    }
}
