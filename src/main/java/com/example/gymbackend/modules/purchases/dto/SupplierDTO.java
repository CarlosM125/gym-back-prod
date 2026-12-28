package com.example.gymbackend.modules.purchases.dto;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class SupplierDTO {
    private Long id;
    private String name;
    private String rucOrDoc;
    private String contactName;
    private String phone;
    private String email;
    private String category;
    private String notes;
    private Boolean isActive;
}
