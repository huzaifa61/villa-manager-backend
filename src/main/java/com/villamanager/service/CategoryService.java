package com.villamanager.service;

import com.villamanager.entity.ExpenseCategory;
import com.villamanager.exception.InvalidOperationException;
import com.villamanager.repository.*;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import java.util.List;

@Service
@RequiredArgsConstructor
public class CategoryService {
    private final ExpenseCategoryRepository expenses;
    private final PaymentCategoryRepository payments;
    public List<ExpenseCategory> expenses() { return expenses.findAll().stream().filter(c -> Boolean.TRUE.equals(c.getIsActive())).toList(); }
    public Long expenseId(Long id) {
        if (id == null) return expenses().stream().findFirst().orElseThrow(() -> new InvalidOperationException("No expense categories configured")).getId();
        return expenses.findById(id).filter(c -> Boolean.TRUE.equals(c.getIsActive())).orElseThrow(() -> new InvalidOperationException("Invalid expense category")).getId();
    }
    public Long paymentId(Long id) {
        if (id == null) return payments.findAll().stream().filter(c -> Boolean.TRUE.equals(c.getIsActive())).findFirst()
            .orElseThrow(() -> new InvalidOperationException("No payment categories configured")).getId();
        return payments.findById(id).filter(c -> Boolean.TRUE.equals(c.getIsActive())).orElseThrow(() -> new InvalidOperationException("Invalid payment category")).getId();
    }
    public String expenseName(Long id) { return expenses.findById(id).map(ExpenseCategory::getName).orElse("Other"); }
}
