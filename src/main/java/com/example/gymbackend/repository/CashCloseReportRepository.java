package com.example.gymbackend.repository;

import com.example.gymbackend.model.CashCloseReport;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

@Repository
public interface CashCloseReportRepository extends JpaRepository<CashCloseReport, Long> {
    Optional<CashCloseReport> findFirstByReportDateAndBranchKeyAndStatusOrderBySentAtDesc(
            LocalDate reportDate, String branchKey, String status);

    List<CashCloseReport> findTop20ByOrderBySentAtDesc();
}
