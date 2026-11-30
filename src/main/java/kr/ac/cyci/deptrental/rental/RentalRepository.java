
package kr.ac.cyci.deptrental.rental;

import jakarta.persistence.LockModeType;
import java.time.LocalDate;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface RentalRepository extends JpaRepository<Rental, Long> {

    // 학생 대여 목록
    List<Rental> findByUserIdOrderByIdDesc(Long userId);

    // 중복 신청 확인
    boolean existsByUserIdAndItemIdAndStatus(
            Long userId, Long itemId, RentalStatus status);

    // 전체 대여 이력 존재 여부
    boolean existsByItemId(Long itemId);

    // 진행 중인 대여 존재 여부
    boolean existsByItemIdAndStatusIn(
            Long itemId, Collection<RentalStatus> statuses);

    // 학생별 만료 처리
    @Modifying(flushAutomatically = true, clearAutomatically = true)
    @Query("""
            update Rental r
            set r.status = :to
            where r.userId = :userId
              and r.status = :from
              and r.dueAt <= :today
            """)
    int changeOverdueStatus(
            @Param("userId") Long userId,
            @Param("today") LocalDate today,
            @Param("from") RentalStatus from,
            @Param("to") RentalStatus to);

    // 관리자 대여 목록
    List<Rental> findAllByOrderByIdDesc();

    List<Rental> findByStatusOrderByIdDesc(RentalStatus status);

    // 전체 만료 처리
    @Modifying(flushAutomatically = true, clearAutomatically = true)
    @Query("""
            update Rental r
            set r.status = :to
            where r.status = :from
              and r.dueAt <= :today
            """)
    int changeAllOverdueStatus(
            @Param("today") LocalDate today,
            @Param("from") RentalStatus from,
            @Param("to") RentalStatus to);

    // 중복 처리 방지용 잠금
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select r from Rental r where r.id = :id")
    Optional<Rental> lockById(@Param("id") Long id);
}
