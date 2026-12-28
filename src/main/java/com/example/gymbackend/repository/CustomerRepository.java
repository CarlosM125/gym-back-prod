package com.example.gymbackend.repository;

import com.example.gymbackend.model.Customer;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.Optional;

@Repository
public interface CustomerRepository extends JpaRepository<Customer, Long> {
    Optional<Customer> findByDocumentId(String documentId);
    Optional<Customer> findByPinZkteco(Integer pinZkteco);

    @org.springframework.data.jpa.repository.Query("SELECT c FROM Customer c WHERE (c.status IS NULL OR c.status != 'DELETED') AND c.faceDescriptor IS NOT NULL AND c.faceDescriptor != ''")
    java.util.List<Customer> findAllWithFaceDescriptor();

    @org.springframework.data.jpa.repository.Query("SELECT c FROM Customer c WHERE (c.status IS NULL OR c.status != 'DELETED') AND c.biometricConsentGiven = true AND (c.faceDescriptor IS NULL OR c.faceDescriptor = '') AND c.profileImageUrl IS NOT NULL AND c.profileImageUrl != ''")
    java.util.List<Customer> findAllPendingFaceEnrollment();

    @org.springframework.data.jpa.repository.Query("SELECT c FROM Customer c WHERE (c.status IS NULL OR c.status != 'DELETED') AND ((c.faceDescriptor IS NOT NULL AND c.faceDescriptor != '') OR (c.profileImageUrl IS NOT NULL AND c.profileImageUrl != ''))")
    java.util.List<Customer> findAllWithBiometricOrPhoto();

    @org.springframework.data.jpa.repository.Query("SELECT COUNT(c) FROM Customer c WHERE (c.status IS NULL OR c.status != 'DELETED') AND c.faceDescriptor IS NOT NULL AND c.faceDescriptor != ''")
    long countWithFaceDescriptor();

    @org.springframework.data.jpa.repository.Query("SELECT COUNT(c) FROM Customer c WHERE (c.status IS NULL OR c.status != 'DELETED') AND c.biometricConsentGiven = true AND (c.faceDescriptor IS NULL OR c.faceDescriptor = '') AND c.profileImageUrl IS NOT NULL AND c.profileImageUrl != ''")
    long countPendingFaceEnrollment();

    @org.springframework.data.jpa.repository.Query("SELECT MAX(COALESCE(c.updatedAt, c.createdAt)) FROM Customer c WHERE (c.status IS NULL OR c.status != 'DELETED')")
    java.time.LocalDateTime findMaxCustomerUpdatedAt();

    @org.springframework.data.jpa.repository.Query("SELECT DISTINCT c FROM Customer c LEFT JOIN Membership m ON m.customer = c AND m.status = 'ACTIVE' " +
           "WHERE (c.status IS NULL OR c.status != 'DELETED') AND " +
           "(:search IS NULL OR :search = '' OR LOWER(c.fullName) LIKE LOWER(CONCAT('%', :search, '%')) OR LOWER(c.documentId) LIKE LOWER(CONCAT('%', :search, '%')) OR LOWER(c.email) LIKE LOWER(CONCAT('%', :search, '%'))) AND " +
           "(:filterStatus IS NULL OR :filterStatus = 'ALL' OR " +
           "(:filterStatus = 'ACTIVE' AND m.endDate > :today AND (m.maxEntries IS NULL OR COALESCE(m.entriesUsed, 0) < m.maxEntries)) OR " +
           "(:filterStatus = 'EXPIRED' AND (m.id IS NULL OR m.endDate <= :today OR (m.maxEntries IS NOT NULL AND COALESCE(m.entriesUsed, 0) >= m.maxEntries))) OR " +
           "(:filterStatus = 'EXPIRING_TODAY' AND m.endDate = :today))")
    org.springframework.data.domain.Page<Customer> searchCustomers(
        @org.springframework.data.repository.query.Param("search") String search, 
        @org.springframework.data.repository.query.Param("filterStatus") String filterStatus,
        @org.springframework.data.repository.query.Param("today") java.time.LocalDate today,
        org.springframework.data.domain.Pageable pageable);
}
