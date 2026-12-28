package com.example.gymbackend.modules.operations.repository;

import com.example.gymbackend.modules.operations.model.DwMonthlySnapshot;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;

@Repository
public interface DwMonthlySnapshotRepository extends JpaRepository<DwMonthlySnapshot, Long> {

    Optional<DwMonthlySnapshot> findByYearMonthAndBranchKey(String yearMonth, String branchKey);

    List<DwMonthlySnapshot> findAllByOrderByYearMonthDescBranchKeyAsc();
}
