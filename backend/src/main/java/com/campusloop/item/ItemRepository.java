package com.campusloop.item;

import java.util.List;
import java.util.Optional;

import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import jakarta.persistence.LockModeType;

public interface ItemRepository extends JpaRepository<Item, Long>, JpaSpecificationExecutor<Item> {

    /** 통합 검색. 소유자를 한 번에 가져와 물품마다 조회가 반복되지 않게 한다. */
    @Override
    @EntityGraph(attributePaths = "owner")
    List<Item> findAll(Specification<Item> condition, Sort sort);

    @EntityGraph(attributePaths = "owner")
    List<Item> findByOwnerIdAndDeletedFalseOrderByIdDesc(Long ownerId);

    Optional<Item> findByIdAndDeletedFalse(Long id);

    /**
     * 물품 행을 잠그고 조회한다. 같은 물품의 승인이 동시에 들어와도 하나씩 차례로 처리되므로
     * 재고보다 많이 승인되는 일이 없다. 트랜잭션이 끝나면 잠금이 풀린다.
     */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select i from Item i where i.id = :id")
    Optional<Item> findByIdForUpdate(@Param("id") Long id);
}
