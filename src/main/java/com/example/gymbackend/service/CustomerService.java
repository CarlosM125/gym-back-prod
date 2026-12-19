package com.example.gymbackend.service;

import com.example.gymbackend.payload.dto.CustomerDTO;

import java.util.List;

public interface CustomerService {
    CustomerDTO registerCustomer(CustomerDTO dto);
    List<CustomerDTO> getAllCustomers();
    CustomerDTO getCustomerByDocumentId(String documentId);
    CustomerDTO updateCustomer(Long id, CustomerDTO dto);
    CustomerDTO updateFaceDescriptor(Long id, String faceDescriptor, String profileImageUrl);
    void deleteCustomer(Long id);
    org.springframework.data.domain.Page<CustomerDTO> getCustomersPaged(String search, String filterStatus, org.springframework.data.domain.Pageable pageable);
}
