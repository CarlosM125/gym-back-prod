package com.example.gymbackend.controller;

import com.example.gymbackend.payload.dto.CustomerDTO;
import com.example.gymbackend.payload.response.ApiResponse;
import com.example.gymbackend.service.CustomerService;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/api/v1/customers")
@RequiredArgsConstructor
public class CustomerController {

    private final CustomerService customerService;

    @PostMapping
    public ResponseEntity<ApiResponse<CustomerDTO>> registerCustomer(@RequestBody CustomerDTO dto) {
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(ApiResponse.success(customerService.registerCustomer(dto), "Customer registered successfully"));
    }

    @GetMapping
    public ResponseEntity<ApiResponse<List<CustomerDTO>>> getAllCustomers() {
        return ResponseEntity.ok(ApiResponse.success(customerService.getAllCustomers(), "Customers fetched"));
    }

    @GetMapping("/paged")
    public ResponseEntity<ApiResponse<org.springframework.data.domain.Page<CustomerDTO>>> getCustomersPaged(
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "10") int size,
            @RequestParam(required = false) String search,
            @RequestParam(defaultValue = "ALL") String filterStatus) {
        org.springframework.data.domain.Pageable pageable = org.springframework.data.domain.PageRequest.of(page, size, org.springframework.data.domain.Sort.by("id").descending());
        return ResponseEntity.ok(ApiResponse.success(customerService.getCustomersPaged(search, filterStatus, pageable), "Customers fetched"));
    }

    @GetMapping("/by-document/{documentId}")
    public ResponseEntity<ApiResponse<CustomerDTO>> getByDocument(@PathVariable String documentId) {
        return ResponseEntity.ok(ApiResponse.success(
                customerService.getCustomerByDocumentId(documentId), "Customer found"));
    }

    @PutMapping("/{id}")
    public ResponseEntity<ApiResponse<CustomerDTO>> updateCustomer(@PathVariable Long id, @RequestBody CustomerDTO dto) {
        return ResponseEntity.ok(ApiResponse.success(
                customerService.updateCustomer(id, dto), "Customer updated successfully"));
    }

    @PutMapping("/{id}/face-descriptor")
    public ResponseEntity<ApiResponse<CustomerDTO>> updateFaceDescriptor(
            @PathVariable Long id,
            @RequestBody java.util.Map<String, String> payload) {
        String faceDescriptor = payload.get("faceDescriptor");
        String profileImageUrl = payload.get("profileImageUrl");
        return ResponseEntity.ok(ApiResponse.success(
                customerService.updateFaceDescriptor(id, faceDescriptor, profileImageUrl),
                "Face descriptor updated successfully"));
    }

    @DeleteMapping("/{id}")
    public ResponseEntity<ApiResponse<Void>> deleteCustomer(@PathVariable Long id) {
        customerService.deleteCustomer(id);
        return ResponseEntity.ok(ApiResponse.success(null, "Customer successfully anonymized and logically deleted."));
    }
}
