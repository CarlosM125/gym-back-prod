package com.example.gymbackend.modules.purchases.repository;

import com.example.gymbackend.modules.purchases.model.InventoryMovement;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.time.LocalDate;
import java.util.List;

@Repository
public interface InventoryMovementRepository extends JpaRepository<InventoryMovement, Long> {

    @Query("SELECT m FROM InventoryMovement m " +
           "LEFT JOIN FETCH m.product " +
           "LEFT JOIN FETCH m.branch " +
           "WHERE m.movementDate >= :fromDate AND m.movementDate <= :toDate " +
           "AND (:productId IS NULL OR m.product.id = :productId) " +
           "AND (:movementType IS NULL OR m.movementType = :movementType) " +
           "ORDER BY m.movementDateTime DESC, m.id DESC")
    List<InventoryMovement> findFiltered(
            @Param("fromDate") LocalDate fromDate,
            @Param("toDate") LocalDate toDate,
            @Param("productId") Long productId,
            @Param("movementType") String movementType);
}
