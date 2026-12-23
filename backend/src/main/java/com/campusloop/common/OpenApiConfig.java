package com.campusloop.common;

import org.springdoc.core.utils.SpringDocUtils;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import com.campusloop.auth.LoginUser;

import io.swagger.v3.oas.models.Components;
import io.swagger.v3.oas.models.OpenAPI;
import io.swagger.v3.oas.models.info.Info;
import io.swagger.v3.oas.models.security.SecurityRequirement;
import io.swagger.v3.oas.models.security.SecurityScheme;

/** Swagger 화면 설정: http://localhost:8080/swagger-ui.html */
@Configuration
public class OpenApiConfig {

    static {
        // LoginUser는 토큰에서 꺼내는 값이므로 Swagger 입력란에 나오지 않게 한다.
        SpringDocUtils.getConfig().addRequestWrapperToIgnore(LoginUser.class);
    }

    @Bean
    public OpenAPI openApi() {
        SecurityScheme bearer = new SecurityScheme().type(SecurityScheme.Type.HTTP).scheme("bearer");
        return new OpenAPI()
                .info(new Info().title("CampusLoop API").version("v1")
                        .description("로그인 응답의 token을 오른쪽 위 Authorize에 넣으면 모든 API를 호출해 볼 수 있습니다."))
                .components(new Components().addSecuritySchemes("token", bearer))
                .addSecurityItem(new SecurityRequirement().addList("token"));
    }
}
