package com.campusloop.user;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

@Entity
@Table(name = "users") // user는 DB 예약어라서 users를 쓴다
public class User {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    /** 데모 계정에만 있다. 포털로 로그인한 학생은 비어 있다. */
    @Column(unique = true, length = 100)
    private String email;

    /** 학교 포털이 확인해 준 학번. 데모 계정은 비어 있다. */
    @Column(unique = true, length = 50)
    private String studentNo;

    /** 학생은 닉네임, 기관 담당자는 기관 이름 */
    @Column(nullable = false, length = 50)
    private String nickname;

    /** 학교 포털이 확인해 준 실명. 본인이 고칠 수 없다. 기관 담당자는 비어 있다. */
    @Column(length = 50)
    private String realName;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private Role role;

    protected User() { // JPA가 사용하는 기본 생성자
    }

    public User(String email, String nickname, Role role) {
        this.email = email;
        this.nickname = nickname;
        this.role = role;
    }

    /** 시연용 학생 계정 */
    public static User demoStudent(String email, String nickname, String realName) {
        User user = new User(email, nickname, Role.STUDENT);
        user.realName = realName;
        return user;
    }

    /** 학교 포털로 처음 로그인한 학생의 계정 */
    public static User fromPortal(String studentNo, String nickname, String realName) {
        User user = new User(null, nickname, Role.STUDENT);
        user.studentNo = studentNo;
        user.realName = realName;
        return user;
    }

    public void updateNickname(String nickname) {
        this.nickname = nickname;
    }

    public void updateRealName(String realName) {
        this.realName = realName;
    }

    /**
     * 물품을 빌릴 때 물품 주인에게 보여 주는 이름. 도난을 막기 위해 닉네임 대신 실명을 쓴다.
     * 포털 학생인데 실명을 확인하지 못했으면 null이다. 실명이 없는 예전 데모 계정은 닉네임을 쓴다.
     */
    public String getBorrowerName() {
        return realName == null && studentNo == null ? nickname : realName;
    }

    public Long getId() {
        return id;
    }

    public String getEmail() {
        return email;
    }

    public String getStudentNo() {
        return studentNo;
    }

    public String getNickname() {
        return nickname;
    }

    public String getRealName() {
        return realName;
    }

    public Role getRole() {
        return role;
    }
}
