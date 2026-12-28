package com.example.gymbackend.modules.payroll.dto;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class ProfessionalInvoiceDTO {
    private Long id;
    private Long providerId;
    private String providerName;
    private String providerRuc;
    private Long branchId;
    private String branchName;
    private String invoiceNumber;
    private String sriAccessKey;
    private LocalDate invoiceDate;
    private String servicePeriod;
    private String serviceDescription;
    private BigDecimal sessionsOrHours;
    private String serviceConcept;
    private BigDecimal subtotal;
    private BigDecimal ivaRate;
    private BigDecimal ivaAmount;
    private BigDecimal totalInvoice;
    private BigDecimal rentaRetentionRate;
    private BigDecimal rentaRetentionAmount;
    private BigDecimal ivaRetentionRate;
    private BigDecimal ivaRetentionAmount;
    private BigDecimal netToPay;
    private String retentionNumber;
    private String retentionStatus;
    private LocalDate retentionDueDate;
    private LocalDate retentionIssuedDate;
    private Boolean retentionOverdue;
    private Boolean serviceConformityApproved;
    private String serviceConformityBy;
    private LocalDateTime serviceConformityAt;
    private String paymentStatus;
    private LocalDate paymentDate;
    private String paymentMethod;
    private Long linkedExpenseId;
    private String recordedBy;
    private String notes;
}
