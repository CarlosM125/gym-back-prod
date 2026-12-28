package com.example.gymbackend.service;

import com.example.gymbackend.payload.dto.CustomerDTO;
import com.example.gymbackend.payload.dto.CustomerDataExportDTO;

import java.util.List;
import java.util.Map;

public interface CustomerService {
    CustomerDTO registerCustomer(CustomerDTO dto);
    List<CustomerDTO> getAllCustomers();
    CustomerDTO getCustomerByDocumentId(String documentId);
    CustomerDTO updateCustomer(Long id, CustomerDTO dto);
    CustomerDTO updateFaceDescriptor(Long id, String faceDescriptor, String profileImageUrl);
    CustomerDTO updateFaceDescriptor(Long id, String faceDescriptor, String profileImageUrl, Boolean biometricConsentGiven, String privacyPolicyVersion);
    CustomerDTO revokeBiometrics(Long id);
    CustomerDataExportDTO exportCustomerData(Long id);
    Map<String, Object> getInactiveBiometricsSummary(int inactiveMonths);
    Map<String, Object> purgeInactiveBiometrics(int inactiveMonths);
    void deleteCustomer(Long id);
    org.springframework.data.domain.Page<CustomerDTO> getCustomersPaged(String search, String filterStatus, org.springframework.data.domain.Pageable pageable);
}
