package com.example.gymbackend.modules.finance.dto;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class ExpenseCategoryDTO {
    private Long id;
    private String name;
    private String code;
    private String expenseGroup;
    private String description;
    private Boolean isActive;
}
