package com.campusloop.rental;

import java.util.Collection;
import java.util.List;
import java.util.Optional;

import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface RentalRepository extends JpaRepository<Rental, Long> {

    /** sumQuantities 결과 한 줄: 어떤 물품이, 어떤 상태로, 몇 개인지 */
    interface QuantityRow {
        Long getItemId();

        RentalStatus getStatus();

        Long getTotal();
    }

    @Query("""
            select r.item.id as itemId, r.status as status, sum(r.quantity) as total
            from Rental r
            where r.item.id in :itemIds and r.status in :statuses
            group by r.item.id, r.status
            """)
    List<QuantityRow> sumQuantities(@Param("itemIds") Collection<Long> itemIds,
                                    @Param("statuses") Collection<RentalStatus> statuses);

    /** 내가 신청한 대여 */
    @EntityGraph(attributePaths = {"item", "item.owner", "borrower"})
    List<Rental> findByBorrowerIdOrderByIdDesc(Long borrowerId);

    /** 내 물품에 들어온 신청 */
    @EntityGraph(attributePaths = {"item", "item.owner", "borrower"})
    List<Rental> findByItemOwnerIdOrderByIdDesc(Long ownerId);

    List<Rental> findByItemIdAndStatus(Long itemId, RentalStatus status);

    boolean existsByItemIdAndBorrowerIdAndStatus(Long itemId, Long borrowerId, RentalStatus status);

    boolean existsByItemIdAndBorrowerId(Long itemId, Long borrowerId);

    /** 물품을 먼저 잠그기 위해, 대여 정보는 불러오지 않고 물품 id만 조회한다. */
    @Query("select r.item.id from Rental r where r.id = :rentalId")
    Optional<Long> findItemId(@Param("rentalId") Long rentalId);
}
