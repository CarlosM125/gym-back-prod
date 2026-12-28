package com.example.gymbackend.modules.payroll.repository;

import com.example.gymbackend.modules.payroll.model.PayrollSettings;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;

@Repository
public interface PayrollSettingsRepository extends JpaRepository<PayrollSettings, Long> {
    Optional<PayrollSettings> findFirstByOrderByIdAsc();
    List<PayrollSettings> findAllByOrderByEffectiveFromDescEffectiveYearDescIdDesc();
}
