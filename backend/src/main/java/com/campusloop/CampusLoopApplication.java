package com.campusloop;

import java.time.Clock;
import java.time.ZoneId;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.context.annotation.Bean;

@SpringBootApplication
public class CampusLoopApplication {

    public static void main(String[] args) {
        SpringApplication.run(CampusLoopApplication.class, args);
    }

    /** 서버가 해외에 배포돼도 "오늘 날짜"는 항상 한국 시간 기준으로 계산한다. (초 단위) */
    @Bean
    public Clock clock() {
        return Clock.tickSeconds(ZoneId.of("Asia/Seoul"));
    }
}
