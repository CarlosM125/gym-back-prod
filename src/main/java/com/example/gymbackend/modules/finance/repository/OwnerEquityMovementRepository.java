package com.example.gymbackend.modules.finance.repository;

import com.example.gymbackend.modules.finance.model.OwnerEquityMovement;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.time.LocalDate;
import java.util.List;

@Repository
public interface OwnerEquityMovementRepository extends JpaRepository<OwnerEquityMovement, Long> {

    @Query("SELECT m FROM OwnerEquityMovement m LEFT JOIN FETCH m.branch " +
           "WHERE m.movementDate >= :fromDate AND m.movementDate <= :toDate " +
           "AND (:branchId IS NULL OR m.branch.id = :branchId) " +
           "AND (:movementType IS NULL OR m.movementType = :movementType) " +
           "ORDER BY m.movementDate DESC, m.movementDateTime DESC, m.id DESC")
    List<OwnerEquityMovement> findFiltered(
            @Param("fromDate") LocalDate fromDate,
            @Param("toDate") LocalDate toDate,
            @Param("branchId") Long branchId,
            @Param("movementType") String movementType);

    @Query("SELECT m FROM OwnerEquityMovement m LEFT JOIN FETCH m.branch " +
           "WHERE m.movementDate >= :fromDate AND m.movementDate <= :toDate " +
           "AND (:branchId IS NULL OR m.branch.id = :branchId) " +
           "ORDER BY m.movementDate DESC, m.movementDateTime DESC")
    List<OwnerEquityMovement> findForCashRegister(
            @Param("fromDate") LocalDate fromDate,
            @Param("toDate") LocalDate toDate,
            @Param("branchId") Long branchId);
}
