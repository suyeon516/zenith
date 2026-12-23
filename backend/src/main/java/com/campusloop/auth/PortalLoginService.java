package com.campusloop.auth;

import java.util.concurrent.ThreadLocalRandom;

import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;

import com.campusloop.user.User;
import com.campusloop.user.UserRepository;

/** 포털 로그인에 성공한 학생의 계정을 찾는다. 처음 로그인한 학생이면 계정을 새로 만든다. */
@Service
public class PortalLoginService {

    private final PortalClient portalClient;
    private final UserRepository userRepository;

    public PortalLoginService(PortalClient portalClient, UserRepository userRepository) {
        this.portalClient = portalClient;
        this.userRepository = userRepository;
    }

    // 포털 응답을 기다리는 동안 DB 연결을 붙잡지 않도록 @Transactional을 붙이지 않는다.
    public User login(String studentNo, String password) {
        PortalClient.Student student = portalClient.login(studentNo.trim(), password);
        return userRepository.findByStudentNo(student.studentNo())
                .map(user -> updateRealName(user, student.name()))
                .orElseGet(() -> register(student.studentNo(), student.name()));
    }

    /** 실명을 저장하기 전에 만든 계정이거나 개명한 경우, 포털의 이름으로 맞춘다. */
    private User updateRealName(User user, String realName) {
        if (realName == null || realName.equals(user.getRealName())) {
            return user;
        }
        user.updateRealName(realName);
        return userRepository.save(user);
    }

    private User register(String studentNo, String realName) {
        // 닉네임은 다른 학생에게도 보이므로 학번이 드러나지 않게 무작위 숫자를 붙인다.
        String nickname = "학생" + ThreadLocalRandom.current().nextInt(1000, 10000);
        try {
            return userRepository.save(User.fromPortal(studentNo, nickname, realName));
        } catch (DataIntegrityViolationException e) {
            // 로그인 버튼을 두 번 눌러 동시에 가입된 경우: 먼저 만들어진 계정을 쓴다.
            return userRepository.findByStudentNo(studentNo).orElseThrow(() -> e);
        }
    }
}
