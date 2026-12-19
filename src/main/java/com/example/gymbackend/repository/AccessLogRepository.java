package com.example.gymbackend.repository;

import com.example.gymbackend.model.AccessLog;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;

@Repository
public interface AccessLogRepository extends JpaRepository<AccessLog, Long> {
    List<AccessLog> findTop20ByOrderByCheckedAtDesc();
    Optional<AccessLog> findFirstByCustomerIdOrderByCheckedAtDesc(Long customerId);
}
