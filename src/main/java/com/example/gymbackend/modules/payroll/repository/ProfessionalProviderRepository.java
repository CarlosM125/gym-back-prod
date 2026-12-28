package com.example.gymbackend.modules.payroll.repository;

import com.example.gymbackend.modules.payroll.model.ProfessionalProvider;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.stereotype.Repository;

import java.util.List;

@Repository
public interface ProfessionalProviderRepository extends JpaRepository<ProfessionalProvider, Long> {

    @Query("SELECT p FROM ProfessionalProvider p LEFT JOIN FETCH p.branch ORDER BY p.fullName ASC")
    List<ProfessionalProvider> findAllWithBranch();
}
