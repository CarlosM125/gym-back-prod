package com.example.gymbackend.modules.finance.dto;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class RecurringExpenseDTO {
    private Long id;
    private String name;
    private Long categoryId;
    private String categoryName;
    private Long branchId;
    private String branchName;
    private String vendorName;
    private Double defaultAmount;
    private String paymentMethod;
    private Integer dayOfMonth;
    private String notes;
    private Boolean isActive;

    // Enriched period status (when queried with ?period=YYYY-MM)
    private String periodStatus; // NOT_GENERATED, PENDIENTE, PAGADO
    private Long generatedExpenseId;
}
