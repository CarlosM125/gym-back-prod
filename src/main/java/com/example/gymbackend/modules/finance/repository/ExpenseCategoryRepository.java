package com.example.gymbackend.modules.finance.repository;

import com.example.gymbackend.modules.finance.model.ExpenseCategory;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;

@Repository
public interface ExpenseCategoryRepository extends JpaRepository<ExpenseCategory, Long> {
    List<ExpenseCategory> findAllByOrderByNameAsc();
    Optional<ExpenseCategory> findByCodeIgnoreCase(String code);
    Optional<ExpenseCategory> findByNameIgnoreCase(String name);
}
