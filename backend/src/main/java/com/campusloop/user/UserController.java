package com.campusloop.user;

import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import com.campusloop.auth.Login;
import com.campusloop.auth.LoginUser;
import com.campusloop.common.BusinessException;
import com.campusloop.common.ErrorCode;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

@RestController
@RequestMapping("/api/users")
public class UserController {

    private final UserRepository userRepository;

    public UserController(UserRepository userRepository) {
        this.userRepository = userRepository;
    }

    /** 실명은 학교 포털이 확인해 준 값이라 여기서 바꿀 수 없다. */
    public record ProfileRequest(
            @NotBlank(message = "닉네임을 입력해 주세요.")
            @Size(max = 20, message = "닉네임은 20자까지 쓸 수 있습니다.")
            String nickname) {
    }

    /** 내 프로필 수정 (학생) */
    @PutMapping("/me")
    @Transactional
    public UserResponse updateProfile(@Login LoginUser login, @Valid @RequestBody ProfileRequest request) {
        if (login.role() != Role.STUDENT) {
            throw new BusinessException(ErrorCode.FORBIDDEN, "기관 이름은 바꿀 수 없습니다.");
        }
        User user = userRepository.findById(login.id())
                .orElseThrow(() -> new BusinessException(ErrorCode.UNAUTHORIZED, "다시 로그인해 주세요."));

        String nickname = request.nickname().trim();
        // 다른 학생이나 기관인 척하지 못하게 한다.
        if (userRepository.existsByNicknameAndIdNot(nickname, user.getId())) {
            throw new BusinessException(ErrorCode.INVALID_REQUEST, "이미 쓰고 있는 닉네임입니다.");
        }
        user.updateNickname(nickname);
        return UserResponse.from(user);
    }
}
