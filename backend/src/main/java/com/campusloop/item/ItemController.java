package com.campusloop.item;

import java.util.List;

import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import com.campusloop.auth.Login;
import com.campusloop.auth.LoginUser;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;

@RestController
@RequestMapping("/api/items")
public class ItemController {

    private final ItemService itemService;

    public ItemController(ItemService itemService) {
        this.itemService = itemService;
    }

    public record StatusRequest(@NotNull(message = "변경할 상태를 선택해 주세요.") ItemStatus status) {
    }

    /** 통합 검색·필터. 로그인하지 않아도 볼 수 있다. */
    @GetMapping
    public List<ItemResponse> search(
            @RequestParam(name = "keyword", required = false) String keyword,
            @RequestParam(name = "category", required = false) Category category,
            @RequestParam(name = "tradeType", required = false) TradeType tradeType,
            @RequestParam(name = "sourceType", required = false) SourceType sourceType,
            @RequestParam(name = "minPrice", required = false) Integer minPrice,
            @RequestParam(name = "maxPrice", required = false) Integer maxPrice,
            @RequestParam(name = "rentableOnly", defaultValue = "false") boolean rentableOnly,
            @RequestParam(name = "sort", defaultValue = "LATEST") ItemSort sort) {
        ItemSearch search = new ItemSearch(keyword, category, tradeType, sourceType, minPrice, maxPrice);
        return itemService.search(search, rentableOnly, sort);
    }

    /** 내가 등록한 물품 */
    @GetMapping("/me")
    public List<ItemResponse> mine(@Login LoginUser login) {
        return itemService.findMine(login);
    }

    @GetMapping("/{itemId}")
    public ItemResponse detail(@PathVariable("itemId") Long itemId) {
        return itemService.findOne(itemId);
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public ItemResponse create(@Login LoginUser login, @Valid @RequestBody ItemRequest request) {
        return itemService.create(login, request);
    }

    @PutMapping("/{itemId}")
    public ItemResponse update(@Login LoginUser login, @PathVariable("itemId") Long itemId,
                               @Valid @RequestBody ItemRequest request) {
        return itemService.update(login, itemId, request);
    }

    @PatchMapping("/{itemId}/status")
    public ItemResponse changeStatus(@Login LoginUser login, @PathVariable("itemId") Long itemId,
                                     @Valid @RequestBody StatusRequest request) {
        return itemService.changeStatus(login, itemId, request.status());
    }

    @DeleteMapping("/{itemId}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void delete(@Login LoginUser login, @PathVariable("itemId") Long itemId) {
        itemService.delete(login, itemId);
    }
}
