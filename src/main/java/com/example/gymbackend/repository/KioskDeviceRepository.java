package com.example.gymbackend.repository;

import com.example.gymbackend.model.KioskDevice;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;

@Repository
public interface KioskDeviceRepository extends JpaRepository<KioskDevice, Long> {
    Optional<KioskDevice> findByApiKeyAndIsActiveTrue(String apiKey);
    List<KioskDevice> findAllByOrderByCreatedAtDesc();
}
