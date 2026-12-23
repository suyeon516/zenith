package com.campusloop.rental;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

import org.springframework.stereotype.Component;

import com.campusloop.item.Item;
import com.campusloop.rental.RentalRepository.QuantityRow;

/** 대여 기록을 더해 수량 현황을 계산한다. 수량을 따로 저장하지 않으므로 값이 어긋날 일이 없다. */
@Component
public class StockReader {

    private static final List<RentalStatus> IN_USE = List.of(RentalStatus.RESERVED, RentalStatus.RENTED);

    private final RentalRepository rentalRepository;

    public StockReader(RentalRepository rentalRepository) {
        this.rentalRepository = rentalRepository;
    }

    public Stock read(Item item) {
        return readAll(List.of(item)).get(item.getId());
    }

    /** 물품이 여러 개여도 쿼리 한 번으로 계산한다. 결과의 키는 물품 id다. */
    public Map<Long, Stock> readAll(List<Item> items) {
        Map<Long, Stock> stocks = new HashMap<>();
        if (items.isEmpty()) {
            return stocks;
        }

        Map<Long, Integer> reserved = new HashMap<>();
        Map<Long, Integer> rented = new HashMap<>();
        List<Long> itemIds = items.stream().map(Item::getId).toList();
        for (QuantityRow row : rentalRepository.sumQuantities(itemIds, IN_USE)) {
            Map<Long, Integer> target = row.getStatus() == RentalStatus.RENTED ? rented : reserved;
            target.put(row.getItemId(), row.getTotal().intValue());
        }

        for (Item item : items) {
            Long id = item.getId();
            stocks.put(id, new Stock(item.getTotalQuantity(),
                    reserved.getOrDefault(id, 0), rented.getOrDefault(id, 0)));
        }
        return stocks;
    }
}
