package com.example.gymbackend.service.impl;

import com.example.gymbackend.exception.ResourceNotFoundException;
import com.example.gymbackend.model.Branch;
import com.example.gymbackend.model.Customer;
import com.example.gymbackend.payload.dto.CustomerDTO;
import com.example.gymbackend.repository.BranchRepository;
import com.example.gymbackend.repository.CustomerRepository;
import com.example.gymbackend.repository.MembershipRepository;
import com.example.gymbackend.service.CloudinaryService;
import com.example.gymbackend.service.CustomerService;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

import java.time.LocalDate;
import java.util.List;
import java.util.Random;
import java.util.UUID;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
public class CustomerServiceImpl implements CustomerService {

    private final CustomerRepository customerRepository;
    private final BranchRepository branchRepository;
    private final MembershipRepository membershipRepository;
    private final CloudinaryService cloudinaryService;

    @Override
    public CustomerDTO registerCustomer(CustomerDTO dto) {
        if (dto.getDocumentId() != null && customerRepository.findByDocumentId(dto.getDocumentId()).isPresent()) {
            throw new IllegalArgumentException("Document ID already registered");
        }

        Customer customer = new Customer();
        customer.setFullName(dto.getFullName());
        customer.setDocumentId(dto.getDocumentId());
        customer.setEmail(dto.getEmail());
        customer.setPhone(dto.getPhone());
        customer.setBirthDate(dto.getBirthDate());
        customer.setProfileImageUrl(dto.getProfileImageUrl());
        if (dto.getFaceDescriptor() != null && !dto.getFaceDescriptor().isBlank()) {
            customer.setFaceDescriptor(dto.getFaceDescriptor());
        }
        customer.setStatus("ACTIVE");
        customer.setConsentGiven(dto.getConsentGiven() != null ? dto.getConsentGiven() : false);

        if (dto.getPinZkteco() == null) {
            customer.setPinZkteco(generateUniquePin());
        } else {
            customer.setPinZkteco(dto.getPinZkteco());
        }

        if (dto.getHomeBranchId() != null) {
            Branch branch = branchRepository.findById(dto.getHomeBranchId())
                    .orElseThrow(() -> new IllegalArgumentException("Branch not found"));
            customer.setHomeBranch(branch);
        }

        return mapToDTO(customerRepository.save(customer));
    }

    @Override
    public List<CustomerDTO> getAllCustomers() {
        List<Customer> allCustomers = customerRepository.findAll().stream()
                .filter(c -> !"DELETED".equals(c.getStatus()))
                .collect(Collectors.toList());
                
        List<Long> customerIds = allCustomers.stream().map(Customer::getId).collect(Collectors.toList());
        
        // Evita el error de IN clause vacio
        java.util.Map<Long, com.example.gymbackend.model.Membership> activeMemMap = new java.util.HashMap<>();
        if (!customerIds.isEmpty()) {
            List<com.example.gymbackend.model.Membership> activeMemberships = membershipRepository.findByCustomerIdIn(customerIds).stream()
                    .filter(m -> "ACTIVE".equals(m.getStatus()))
                    .collect(Collectors.toList());
                    
            for (com.example.gymbackend.model.Membership m : activeMemberships) {
                if (m.getCustomer() != null) {
                    Long cid = m.getCustomer().getId();
                    if (!activeMemMap.containsKey(cid) || 
                        (m.getEndDate() != null && activeMemMap.get(cid).getEndDate() != null && 
                         m.getEndDate().isAfter(activeMemMap.get(cid).getEndDate()))) {
                        activeMemMap.put(cid, m);
                    }
                }
            }
        }
        
        return allCustomers.stream()
                .map(c -> mapToDTOWithMem(c, activeMemMap.get(c.getId())))
                .collect(Collectors.toList());
    }

    @Override
    public org.springframework.data.domain.Page<CustomerDTO> getCustomersPaged(String search, String filterStatus, org.springframework.data.domain.Pageable pageable) {
        org.springframework.data.domain.Page<Customer> page;
        page = customerRepository.searchCustomers(search != null ? search.trim() : null, filterStatus, pageable);

        List<Long> customerIds = page.getContent().stream().map(Customer::getId).collect(Collectors.toList());
        java.util.Map<Long, com.example.gymbackend.model.Membership> activeMemMap = new java.util.HashMap<>();
        if (!customerIds.isEmpty()) {
            List<com.example.gymbackend.model.Membership> activeMemberships = membershipRepository.findByCustomerIdIn(customerIds).stream()
                    .filter(m -> "ACTIVE".equals(m.getStatus()))
                    .collect(Collectors.toList());
            for (com.example.gymbackend.model.Membership m : activeMemberships) {
                if (m.getCustomer() != null) {
                    Long cid = m.getCustomer().getId();
                    if (!activeMemMap.containsKey(cid) || 
                        (m.getEndDate() != null && activeMemMap.get(cid).getEndDate() != null && 
                         m.getEndDate().isAfter(activeMemMap.get(cid).getEndDate()))) {
                        activeMemMap.put(cid, m);
                    }
                }
            }
        }

        return page.map(c -> mapToDTOWithMem(c, activeMemMap.get(c.getId())));
    }

    @Override
    public CustomerDTO getCustomerByDocumentId(String documentId) {
        Customer customer = customerRepository.findByDocumentId(documentId)
                .orElseThrow(() -> new ResourceNotFoundException("Cliente no encontrado con documento: " + documentId));
        return mapToDTO(customer);
    }

    @Override
    public CustomerDTO updateCustomer(Long id, CustomerDTO dto) {
        Customer customer = customerRepository.findById(id)
                .orElseThrow(() -> new IllegalArgumentException("Customer not found: " + id));
        
        if (dto.getDocumentId() != null && !dto.getDocumentId().equals(customer.getDocumentId())) {
            if (customerRepository.findByDocumentId(dto.getDocumentId()).isPresent()) {
                throw new IllegalArgumentException("Document ID already registered to another customer");
            }
            customer.setDocumentId(dto.getDocumentId());
        }
        
        if (dto.getFullName() != null && !dto.getFullName().isEmpty()) {
            customer.setFullName(dto.getFullName());
        }
        if (dto.getEmail() != null) {
            customer.setEmail(dto.getEmail());
        }
        if (dto.getBirthDate() != null) {
            customer.setBirthDate(dto.getBirthDate());
        }
        if (dto.getPhone() != null) {
            customer.setPhone(dto.getPhone());
        }
        if (dto.getProfileImageUrl() != null && !dto.getProfileImageUrl().isEmpty() && !dto.getProfileImageUrl().equals(customer.getProfileImageUrl())) {
            // Delete old image if it exists
            if (customer.getProfileImageUrl() != null && customer.getProfileImageUrl().contains("cloudinary.com")) {
                cloudinaryService.deleteImage(customer.getProfileImageUrl());
            }
            customer.setProfileImageUrl(dto.getProfileImageUrl());
        }
        if (dto.getFaceDescriptor() != null && !dto.getFaceDescriptor().isBlank()) {
            customer.setFaceDescriptor(dto.getFaceDescriptor());
        }
        
        return mapToDTO(customerRepository.save(customer));
    }

    @Override
    public CustomerDTO updateFaceDescriptor(Long id, String faceDescriptor, String profileImageUrl) {
        Customer customer = customerRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Customer not found: " + id));

        if (faceDescriptor != null && !faceDescriptor.isBlank()) {
            customer.setFaceDescriptor(faceDescriptor);
        }
        if (profileImageUrl != null && !profileImageUrl.isBlank() && !profileImageUrl.equals(customer.getProfileImageUrl())) {
            if (customer.getProfileImageUrl() != null && customer.getProfileImageUrl().contains("cloudinary.com")) {
                cloudinaryService.deleteImage(customer.getProfileImageUrl());
            }
            customer.setProfileImageUrl(profileImageUrl);
        }

        return mapToDTO(customerRepository.save(customer));
    }

    @Override
    public void deleteCustomer(Long id) {
        Customer customer = customerRepository.findById(id)
                .orElseThrow(() -> new IllegalArgumentException("Customer not found: " + id));

        customer.setStatus("DELETED");
        customer.setFullName("Usuario Eliminado");
        customer.setDocumentId(UUID.randomUUID().toString()); // Liberar cédula original
        customer.setEmail(null);
        customer.setPhone(null);
        
        if (customer.getProfileImageUrl() != null && customer.getProfileImageUrl().contains("cloudinary.com")) {
            cloudinaryService.deleteImage(customer.getProfileImageUrl());
        }
        customer.setProfileImageUrl(null);
        customer.setFaceDescriptor(null);
        
        customerRepository.save(customer);
    }

    private Integer generateUniquePin() {
        Random random = new Random();
        int pin;
        do {
            pin = 1000 + random.nextInt(9000);
        } while (customerRepository.findByPinZkteco(pin).isPresent());
        return pin;
    }

    private CustomerDTO mapToDTO(Customer c) {
        com.example.gymbackend.model.Membership activeMem = null;
        try {
            activeMem = membershipRepository.findByCustomerId(c.getId()).stream()
                .filter(m -> "ACTIVE".equals(m.getStatus()))
                .findFirst().orElse(null);
        } catch(Exception ignored) {}
        
        return mapToDTOWithMem(c, activeMem);
    }
    
    private CustomerDTO mapToDTOWithMem(Customer c, com.example.gymbackend.model.Membership activeMem) {
        CustomerDTO.CustomerDTOBuilder builder = CustomerDTO.builder()
                .id(c.getId())
                .fullName(c.getFullName())
                .documentId(c.getDocumentId())
                .email(c.getEmail())
                .phone(c.getPhone())
                .pinZkteco(c.getPinZkteco())
                .profileImageUrl(c.getProfileImageUrl())
                .hasFaceDescriptor(c.getFaceDescriptor() != null && !c.getFaceDescriptor().isBlank())
                .status(c.getStatus())
                .birthDate(c.getBirthDate())
                .consentGiven(c.getConsentGiven())
                .homeBranchId(c.getHomeBranch() != null ? c.getHomeBranch().getId() : null)
                .homeBranchName(c.getHomeBranch() != null ? c.getHomeBranch().getName() : null)
                .createdAt(c.getCreatedAt());

        if (activeMem != null) {
            boolean isExpired = activeMem.getEndDate() != null && activeMem.getEndDate().isBefore(LocalDate.now());
            
            builder.currentStartDate(activeMem.getStartDate());
            builder.currentEndDate(activeMem.getEndDate());
            
            builder.currentPlanName("Plan Base");
            
            if (isExpired) {
                builder.membershipStatus("EXPIRED");
            } else {
                builder.membershipStatus("ACTIVE");
            }
        }

        return builder.build();
    }
}
