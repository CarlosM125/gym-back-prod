package com.example.gymbackend.payload.dto;

import lombok.Data;

@Data
public class AccessCheckRequestDTO {
    private Long customerId;
    private Integer pinZkteco;
    private String documentId;
    private Long branchId;
    private String source;          // PC_KIOSK, MANUAL, ZKTECO, HIKVISION
    private Double confidence;      // optional similarity / distance
    private Integer warningDays;    // optional, defaults to 5
    private Integer warningEntries; // optional, defaults to 3
}
