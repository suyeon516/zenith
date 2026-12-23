package com.campusloop.user;

import java.util.List;
import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;

public interface UserRepository extends JpaRepository<User, Long> {

    Optional<User> findByStudentNo(String studentNo);

    boolean existsByNicknameAndIdNot(String nickname, Long id);

    /** 데모 계정만 조회한다. */
    List<User> findByStudentNoIsNullOrderById();
}
