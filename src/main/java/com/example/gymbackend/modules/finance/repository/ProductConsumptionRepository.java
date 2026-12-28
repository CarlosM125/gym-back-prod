package com.example.gymbackend.modules.finance.repository;

import com.example.gymbackend.modules.finance.model.ProductConsumption;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.time.LocalDate;
import java.util.List;

@Repository
public interface ProductConsumptionRepository extends JpaRepository<ProductConsumption, Long> {

    @Query("SELECT c FROM ProductConsumption c LEFT JOIN FETCH c.branch LEFT JOIN FETCH c.product " +
           "WHERE c.consumptionDate >= :fromDate AND c.consumptionDate <= :toDate " +
           "AND (:branchId IS NULL OR c.branch.id = :branchId) " +
           "ORDER BY c.consumptionDateTime DESC")
    List<ProductConsumption> findByDateRangeAndBranch(
            @Param("fromDate") LocalDate fromDate,
            @Param("toDate") LocalDate toDate,
            @Param("branchId") Long branchId);
}
