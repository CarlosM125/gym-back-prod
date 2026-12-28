package com.example.gymbackend.modules.purchases.repository;

import com.example.gymbackend.modules.purchases.model.Purchase;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.time.LocalDate;
import java.util.List;

@Repository
public interface PurchaseRepository extends JpaRepository<Purchase, Long> {

    @Query("SELECT DISTINCT p FROM Purchase p " +
           "LEFT JOIN FETCH p.branch " +
           "LEFT JOIN FETCH p.supplier " +
           "LEFT JOIN FETCH p.items i " +
           "LEFT JOIN FETCH i.product " +
           "WHERE p.purchaseDate >= :fromDate AND p.purchaseDate <= :toDate " +
           "AND (:branchId IS NULL OR p.branch.id = :branchId) " +
           "AND (:supplierId IS NULL OR p.supplier.id = :supplierId) " +
           "AND (:paymentStatus IS NULL OR p.paymentStatus = :paymentStatus) " +
           "ORDER BY p.purchaseDate DESC, p.purchaseDateTime DESC")
    List<Purchase> findFiltered(
            @Param("fromDate") LocalDate fromDate,
            @Param("toDate") LocalDate toDate,
            @Param("branchId") Long branchId,
            @Param("supplierId") Long supplierId,
            @Param("paymentStatus") String paymentStatus);
}
