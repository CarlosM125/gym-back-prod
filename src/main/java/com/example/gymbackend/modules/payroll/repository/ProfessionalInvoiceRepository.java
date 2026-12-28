package com.example.gymbackend.modules.payroll.repository;

import com.example.gymbackend.modules.payroll.model.ProfessionalInvoice;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.time.LocalDate;
import java.util.List;

@Repository
public interface ProfessionalInvoiceRepository extends JpaRepository<ProfessionalInvoice, Long> {

    @Query("SELECT i FROM ProfessionalInvoice i LEFT JOIN FETCH i.provider LEFT JOIN FETCH i.branch " +
           "WHERE i.invoiceDate >= :fromDate AND i.invoiceDate <= :toDate " +
           "AND (:providerId IS NULL OR i.provider.id = :providerId) " +
           "ORDER BY i.invoiceDate DESC, i.id DESC")
    List<ProfessionalInvoice> findFiltered(
            @Param("fromDate") LocalDate fromDate,
            @Param("toDate") LocalDate toDate,
            @Param("providerId") Long providerId);

    @Query("SELECT COUNT(i) > 0 FROM ProfessionalInvoice i " +
           "WHERE i.paymentStatus <> 'ANULADA' AND i.provider.id = :providerId " +
           "AND LOWER(TRIM(i.invoiceNumber)) = LOWER(TRIM(:invoiceNumber))")
    boolean existsActiveByProviderAndInvoiceNumber(
            @Param("providerId") Long providerId,
            @Param("invoiceNumber") String invoiceNumber);

    @Query("SELECT COUNT(i) > 0 FROM ProfessionalInvoice i " +
           "WHERE i.paymentStatus <> 'ANULADA' AND i.sriAccessKey IS NOT NULL " +
           "AND TRIM(i.sriAccessKey) = TRIM(:sriAccessKey)")
    boolean existsActiveBySriAccessKey(@Param("sriAccessKey") String sriAccessKey);

    @Query("SELECT i FROM ProfessionalInvoice i LEFT JOIN FETCH i.provider " +
           "WHERE i.paymentStatus <> 'ANULADA' AND i.retentionStatus = 'PENDIENTE' " +
           "ORDER BY i.retentionDueDate ASC")
    List<ProfessionalInvoice> findPendingRetentions();
}
