package com.campusloop.auth;

import java.util.List;

import org.springframework.data.domain.Sort;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import com.campusloop.common.BusinessException;
import com.campusloop.common.ErrorCode;
import com.campusloop.user.User;
import com.campusloop.user.UserRepository;
import com.campusloop.user.UserResponse;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;

/**
 * 시연용 데모 로그인. 비밀번호 없이 계정을 고르기만 하면 로그인된다.
 * 학교 포털 인증을 연동할 때는 login()에서 포털 인증 결과를 확인하도록 바꾸면 되고,
 * 토큰을 쓰는 나머지 코드는 그대로 둔다.
 */
@RestController
@RequestMapping("/api/auth")
public class AuthController {

    private final UserRepository userRepository;
    private final TokenStore tokenStore;

    public AuthController(UserRepository userRepository, TokenStore tokenStore) {
        this.userRepository = userRepository;
        this.tokenStore = tokenStore;
    }

    public record LoginRequest(@NotNull(message = "userId를 입력해 주세요.") Long userId) {
    }

    public record LoginResponse(String token, UserResponse user) {
    }

    /** 로그인 화면에 보여 줄 데모 계정 목록 */
    @GetMapping("/demo-users")
    public List<UserResponse> demoUsers() {
        return userRepository.findAll(Sort.by("id")).stream().map(UserResponse::from).toList();
    }

    @PostMapping("/demo-login")
    public LoginResponse login(@Valid @RequestBody LoginRequest request) {
        User user = findUser(request.userId());
        String token = tokenStore.issue(new LoginUser(user.getId(), user.getRole()));
        return new LoginResponse(token, UserResponse.from(user));
    }

    /** 새로고침했을 때 토큰으로 내 정보를 다시 가져온다. */
    @GetMapping("/me")
    public UserResponse me(@Login LoginUser login) {
        return UserResponse.from(findUser(login.id()));
    }

    @PostMapping("/logout")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void logout(@Login LoginUser login, @RequestHeader(HttpHeaders.AUTHORIZATION) String authorization) {
        tokenStore.remove(authorization.substring(LoginUserArgumentResolver.PREFIX.length()));
    }

    private User findUser(Long id) {
        return userRepository.findById(id)
                .orElseThrow(() -> new BusinessException(ErrorCode.NOT_FOUND, "사용자를 찾을 수 없습니다."));
    }
}
