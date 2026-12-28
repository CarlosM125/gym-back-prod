package com.example.gymbackend.repository;

import com.example.gymbackend.model.ProductSale;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.time.LocalDate;
import java.util.List;

@Repository
public interface ProductSaleRepository extends JpaRepository<ProductSale, Long> {

    @Query("SELECT s FROM ProductSale s LEFT JOIN FETCH s.product LEFT JOIN FETCH s.branch LEFT JOIN FETCH s.customer WHERE " +
           "s.saleDate BETWEEN :fromDate AND :toDate AND " +
           "(:branchId IS NULL OR s.branch.id = :branchId) " +
           "ORDER BY s.saleDateTime DESC")
    List<ProductSale> findByDateRangeAndBranch(
            @Param("fromDate") LocalDate fromDate,
            @Param("toDate") LocalDate toDate,
            @Param("branchId") Long branchId);
}
