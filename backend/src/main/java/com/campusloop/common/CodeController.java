package com.campusloop.common;

import java.util.Arrays;
import java.util.List;

import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

import com.campusloop.item.Category;
import com.campusloop.item.ItemStatus;
import com.campusloop.item.TradeType;
import com.campusloop.rental.RentalStatus;

/** 화면의 선택 상자와 AI 분류 결과가 같은 코드를 쓰도록 코드 목록을 내려 준다. */
@RestController
public class CodeController {

    public record Code(String code, String label) {
    }

    public record CodesResponse(List<Code> categories, List<Code> tradeTypes,
                                List<Code> itemStatuses, List<Code> rentalStatuses) {
    }

    @GetMapping("/api/codes")
    public CodesResponse codes() {
        return new CodesResponse(
                Arrays.stream(Category.values()).map(c -> new Code(c.name(), c.getLabel())).toList(),
                Arrays.stream(TradeType.values()).map(t -> new Code(t.name(), t.getLabel())).toList(),
                Arrays.stream(ItemStatus.values()).map(s -> new Code(s.name(), s.getLabel())).toList(),
                Arrays.stream(RentalStatus.values()).map(s -> new Code(s.name(), s.getLabel())).toList());
    }
}
