package com.campusloop.item;

import java.util.ArrayList;
import java.util.List;

import org.springframework.data.jpa.domain.Specification;

import jakarta.persistence.criteria.Predicate;

/** 검색 조건. 값이 없는(null) 조건은 무시한다. */
public record ItemSearch(String keyword, Category category, TradeType tradeType, SourceType sourceType,
                         Integer minPrice, Integer maxPrice) {

    private static final char ESCAPE = '!';

    /** 입력된 조건만 골라 WHERE 절을 만든다. */
    public Specification<Item> toSpecification() {
        return (item, query, cb) -> {
            List<Predicate> conditions = new ArrayList<>();
            conditions.add(cb.isFalse(item.get("deleted")));
            conditions.add(cb.equal(item.get("status"), ItemStatus.AVAILABLE));

            if (keyword != null && !keyword.isBlank()) {
                String pattern = "%" + escape(keyword.trim().toLowerCase()) + "%";
                conditions.add(cb.or(
                        cb.like(cb.lower(item.get("name")), pattern, ESCAPE),
                        cb.like(cb.lower(item.get("description")), pattern, ESCAPE)));
            }
            if (category != null) {
                conditions.add(cb.equal(item.get("category"), category));
            }
            if (tradeType != null) {
                conditions.add(cb.equal(item.get("tradeType"), tradeType));
            }
            if (sourceType != null) {
                conditions.add(cb.equal(item.get("sourceType"), sourceType));
            }
            if (minPrice != null) {
                conditions.add(cb.greaterThanOrEqualTo(item.get("price"), minPrice));
            }
            if (maxPrice != null) {
                conditions.add(cb.lessThanOrEqualTo(item.get("price"), maxPrice));
            }
            return cb.and(conditions.toArray(new Predicate[0]));
        };
    }

    /** LIKE에서 특별한 뜻을 가진 문자(%, _)를 일반 글자로 취급한다. */
    private static String escape(String text) {
        return text.replace("!", "!!").replace("%", "!%").replace("_", "!_");
    }
}
