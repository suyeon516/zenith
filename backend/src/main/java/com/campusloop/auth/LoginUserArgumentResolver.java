package com.campusloop.auth;

import org.springframework.core.MethodParameter;
import org.springframework.http.HttpHeaders;
import org.springframework.stereotype.Component;
import org.springframework.web.bind.support.WebDataBinderFactory;
import org.springframework.web.context.request.NativeWebRequest;
import org.springframework.web.method.support.HandlerMethodArgumentResolver;
import org.springframework.web.method.support.ModelAndViewContainer;

import com.campusloop.common.BusinessException;
import com.campusloop.common.ErrorCode;

/** Authorization: Bearer {token} 헤더를 읽어 @Login 파라미터를 채운다. */
@Component
public class LoginUserArgumentResolver implements HandlerMethodArgumentResolver {

    static final String PREFIX = "Bearer ";

    private final TokenStore tokenStore;

    public LoginUserArgumentResolver(TokenStore tokenStore) {
        this.tokenStore = tokenStore;
    }

    @Override
    public boolean supportsParameter(MethodParameter parameter) {
        return parameter.hasParameterAnnotation(Login.class)
                && parameter.getParameterType().equals(LoginUser.class);
    }

    @Override
    public Object resolveArgument(MethodParameter parameter, ModelAndViewContainer mavContainer,
                                  NativeWebRequest request, WebDataBinderFactory binderFactory) {
        String header = request.getHeader(HttpHeaders.AUTHORIZATION);
        if (header == null || !header.startsWith(PREFIX)) {
            throw new BusinessException(ErrorCode.UNAUTHORIZED, "로그인이 필요합니다.");
        }
        return tokenStore.find(header.substring(PREFIX.length()))
                .orElseThrow(() -> new BusinessException(ErrorCode.UNAUTHORIZED, "로그인이 만료되었습니다. 다시 로그인해 주세요."));
    }
}
