package com.example.gymbackend.modules.finance.repository;

import com.example.gymbackend.modules.finance.model.RecurringExpense;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.stereotype.Repository;

import java.util.List;

@Repository
public interface RecurringExpenseRepository extends JpaRepository<RecurringExpense, Long> {

    @Query("SELECT r FROM RecurringExpense r LEFT JOIN FETCH r.category LEFT JOIN FETCH r.branch " +
           "ORDER BY r.dayOfMonth ASC, r.name ASC")
    List<RecurringExpense> findAllWithRelations();
}
