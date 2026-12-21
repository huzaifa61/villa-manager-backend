package com.villamanager.controller;

import com.villamanager.dto.ApiResponse;
import com.villamanager.entity.ExpenseCategory;
import com.villamanager.service.*;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.*;
import java.util.List;

@RestController
@RequiredArgsConstructor
public class CategoryController {
    private final AccessControlService access;
    private final CategoryService categories;
    @GetMapping("/v1/expense-categories") public ApiResponse<List<ExpenseCategory>> expenses() {
        access.currentUser(); return ApiResponse.success("Expense categories", categories.expenses());
    }
}
