package com.campusloop.rental;

import java.util.List;

import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import com.campusloop.auth.Login;
import com.campusloop.auth.LoginUser;

import jakarta.validation.Valid;

@RestController
@RequestMapping("/api/rentals")
public class RentalController {

    private final RentalService rentalService;

    public RentalController(RentalService rentalService) {
        this.rentalService = rentalService;
    }

    /** 대여 신청 (학생) */
    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public RentalResponse request(@Login LoginUser login, @Valid @RequestBody RentalRequest request) {
        return rentalService.request(login, request);
    }

    /** 내가 신청한 대여 */
    @GetMapping("/me")
    public List<RentalResponse> mine(@Login LoginUser login) {
        return rentalService.findMine(login);
    }

    /** 내 물품에 들어온 신청 */
    @GetMapping("/received")
    public List<RentalResponse> received(@Login LoginUser login) {
        return rentalService.findReceived(login);
    }

    @PatchMapping("/{rentalId}/approve")
    public RentalResponse approve(@Login LoginUser login, @PathVariable("rentalId") Long rentalId) {
        return rentalService.approve(login, rentalId);
    }

    @PatchMapping("/{rentalId}/reject")
    public RentalResponse reject(@Login LoginUser login, @PathVariable("rentalId") Long rentalId) {
        return rentalService.reject(login, rentalId);
    }

    @PatchMapping("/{rentalId}/cancel")
    public RentalResponse cancel(@Login LoginUser login, @PathVariable("rentalId") Long rentalId) {
        return rentalService.cancel(login, rentalId);
    }

    /** 물품 전달 완료 → 대여 중 */
    @PatchMapping("/{rentalId}/start")
    public RentalResponse start(@Login LoginUser login, @PathVariable("rentalId") Long rentalId) {
        return rentalService.start(login, rentalId);
    }

    /** 반납 확인 → 대여 완료 */
    @PatchMapping("/{rentalId}/return")
    public RentalResponse confirmReturn(@Login LoginUser login, @PathVariable("rentalId") Long rentalId) {
        return rentalService.confirmReturn(login, rentalId);
    }
}
