package com.example.gymbackend.repository;

import com.example.gymbackend.model.AccessLog;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

@Repository
public interface AccessLogRepository extends JpaRepository<AccessLog, Long> {
    List<AccessLog> findTop20ByOrderByCheckedAtDesc();
    Optional<AccessLog> findFirstByCustomerIdOrderByCheckedAtDesc(Long customerId);
    boolean existsByMembershipIdAndAccessDateAndEntryCountedTrue(Long membershipId, LocalDate accessDate);
    List<AccessLog> findByCustomerIdOrderByCheckedAtDesc(Long customerId);

    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Query("UPDATE AccessLog a SET a.customerName = 'Usuario Eliminado', a.documentId = NULL WHERE a.customer.id = :customerId")
    int anonymizeByCustomerId(@Param("customerId") Long customerId);

    @Query("SELECT l FROM AccessLog l WHERE " +
           "l.checkedAt >= :fromDateTime AND l.checkedAt <= :toDateTime AND " +
           "(:branchId IS NULL OR l.branch.id = :branchId) AND " +
           "(:search IS NULL OR :search = '' OR LOWER(l.customerName) LIKE LOWER(CONCAT('%', :search, '%')) OR LOWER(l.documentId) LIKE LOWER(CONCAT('%', :search, '%'))) " +
           "ORDER BY l.checkedAt DESC")
    List<AccessLog> findFilteredLogs(
            @Param("fromDateTime") LocalDateTime fromDateTime,
            @Param("toDateTime") LocalDateTime toDateTime,
            @Param("branchId") Long branchId,
            @Param("search") String search);

    long countByCheckedAtBefore(LocalDateTime cutoff);

    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Query("DELETE FROM AccessLog a WHERE a.checkedAt < :cutoff")
    int deleteOlderThan(@Param("cutoff") LocalDateTime cutoff);
}
