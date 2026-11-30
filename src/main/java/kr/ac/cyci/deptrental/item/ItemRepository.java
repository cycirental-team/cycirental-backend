
package kr.ac.cyci.deptrental.item;

import java.util.List;
import java.util.Optional;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface ItemRepository extends JpaRepository<Item, Long> {

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select i from Item i where i.id = :id")
    Optional<Item> lockById(@Param("id") Long id);

    // 삭제되지 않은 물품만 조회
    @Query("""
            select i from Item i
            where i.deleted = false
              and (:query is null or lower(i.name) like lower(concat('%', :query, '%')))
              and (:category is null or i.category = :category)
              and (:availableOnly = false or i.availableQuantity > 0)
            order by i.id
            """)
    List<Item> search(@Param("query") String query,
                      @Param("category") String category,
                      @Param("availableOnly") boolean availableOnly);

    // 삭제되지 않은 물품의 카테고리 조회
    @Query("""
            select distinct i.category
            from Item i
            where i.deleted = false
            order by i.category
            """)
    List<String> findAllCategories();

    // 대여 승인 시 재고 감소
    @Modifying(flushAutomatically = true)
    @Query("""
            update Item i
            set i.availableQuantity = i.availableQuantity - 1
            where i.id = :id
              and i.deleted = false
              and i.availableQuantity > 0
            """)
    int decreaseAvailable(@Param("id") Long id);

    // 반납 완료 시 재고 증가
    @Modifying(flushAutomatically = true)
    @Query("""
            update Item i
            set i.availableQuantity = i.availableQuantity + 1
            where i.id = :id
              and i.availableQuantity < i.totalQuantity
            """)
    int increaseAvailable(@Param("id") Long id);
}
