package com.campusloop.auth;

import java.util.List;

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
import com.campusloop.user.Role;
import com.campusloop.user.User;
import com.campusloop.user.UserRepository;
import com.campusloop.user.UserResponse;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

/**
 * 로그인 방법은 두 가지이고, 로그인한 뒤에는 똑같이 토큰을 쓴다.
 * - 포털 로그인: 학생이 학교 포털의 학번과 비밀번호로 로그인한다.
 * - 데모 로그인: 비밀번호 없이 시연용 계정을 고른다. 기관 담당자는 이 방법만 쓸 수 있다.
 */
@RestController
@RequestMapping("/api/auth")
public class AuthController {

    private final UserRepository userRepository;
    private final TokenStore tokenStore;
    private final PortalLoginService portalLoginService;

    public AuthController(UserRepository userRepository, TokenStore tokenStore,
                          PortalLoginService portalLoginService) {
        this.userRepository = userRepository;
        this.tokenStore = tokenStore;
        this.portalLoginService = portalLoginService;
    }

    public record LoginRequest(@NotNull(message = "userId를 입력해 주세요.") Long userId) {
    }

    public record PortalLoginRequest(
            @NotBlank(message = "학번을 입력해 주세요.")
            @Size(max = 50, message = "학번이 너무 깁니다.")
            String studentNo,

            @NotBlank(message = "비밀번호를 입력해 주세요.")
            @Size(max = 100, message = "비밀번호가 너무 깁니다.")
            String password) {

        /** 비밀번호가 로그에 찍히지 않게 한다. */
        @Override
        public String toString() {
            return "PortalLoginRequest[비공개]";
        }
    }

    public record LoginResponse(String token, UserResponse user) {
    }

    /** 로그인하지 않아도 볼 수 있으므로 실명은 넣지 않는다. */
    public record DemoUser(Long id, String email, String nickname, Role role) {
    }

    /** 로그인 화면에 보여 줄 데모 계정 목록 */
    @GetMapping("/demo-users")
    public List<DemoUser> demoUsers() {
        return userRepository.findByStudentNoIsNullOrderById().stream()
                .map(user -> new DemoUser(user.getId(), user.getEmail(), user.getNickname(), user.getRole()))
                .toList();
    }

    @PostMapping("/demo-login")
    public LoginResponse login(@Valid @RequestBody LoginRequest request) {
        User user = findUser(request.userId());
        if (user.getStudentNo() != null) {
            // 비밀번호 없이 실제 학생의 계정으로 들어가지 못하게 막는다.
            throw new BusinessException(ErrorCode.FORBIDDEN, "데모 계정이 아닙니다. 학교 포털로 로그인해 주세요.");
        }
        return issueToken(user);
    }

    /** 세종대학교 포털 학번·비밀번호로 로그인한다. 처음 로그인하면 학생 계정이 만들어진다. */
    @PostMapping("/portal-login")
    public LoginResponse portalLogin(@Valid @RequestBody PortalLoginRequest request) {
        return issueToken(portalLoginService.login(request.studentNo(), request.password()));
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

    private LoginResponse issueToken(User user) {
        String token = tokenStore.issue(new LoginUser(user.getId(), user.getRole()));
        return new LoginResponse(token, UserResponse.from(user));
    }

    private User findUser(Long id) {
        return userRepository.findById(id)
                .orElseThrow(() -> new BusinessException(ErrorCode.NOT_FOUND, "사용자를 찾을 수 없습니다."));
    }
}
