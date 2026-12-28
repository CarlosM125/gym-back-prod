package com.example.gymbackend.modules.operations.repository;

import com.example.gymbackend.modules.operations.model.DwBackupRun;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;

@Repository
public interface DwBackupRunRepository extends JpaRepository<DwBackupRun, Long> {

    List<DwBackupRun> findTop30ByOrderByRunDateTimeDescIdDesc();
}
