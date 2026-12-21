package com.villamanager.controller;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;
import com.villamanager.dto.ApiResponse;
import com.villamanager.dto.ExpenseDto;
import com.villamanager.dto.ExpenseRequest;
import com.villamanager.entity.Expense;
import com.villamanager.entity.Apartment;
import com.villamanager.exception.ResourceNotFoundException;
import com.villamanager.repository.ExpenseRepository;
import com.villamanager.repository.ApartmentRepository;
import com.villamanager.service.AccessControlService;
import com.villamanager.service.ExportService;
import com.villamanager.service.NotificationService;
import com.villamanager.util.CsvExportUtil;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

@RestController
@RequestMapping("/v1/villas/{villaId}/expenses")
@org.springframework.transaction.annotation.Transactional
public class ExpenseController {
    @Autowired private com.villamanager.service.CategoryService categories;

    @Autowired private com.villamanager.service.AllocationService allocations;

    @Autowired
    private ExpenseRepository expenseRepository;

    @Autowired
    private ApartmentRepository apartmentRepository;

    @Autowired
    private AccessControlService accessControlService;

    @Autowired
    private ExportService exportService;

    @Autowired
    private NotificationService notificationService;

    @GetMapping
    public ResponseEntity<ApiResponse<List<ExpenseDto>>> getExpenses(@PathVariable Long villaId) {
        accessControlService.requireVillaRead(villaId);
        List<Expense> expenses = expenseRepository.findByVillaId(villaId);
        List<ExpenseDto> dtos = expenses.stream().map(this::mapToDto).collect(Collectors.toList());
        return ResponseEntity.ok(ApiResponse.success("Expenses retrieved successfully", dtos));
    }

    @GetMapping(value = "/export", produces = "text/csv")
    public ResponseEntity<byte[]> exportExpenses(@PathVariable Long villaId) {
        accessControlService.requireVillaRead(villaId);
        List<ExpenseDto> expenses = expenseRepository.findByVillaId(villaId)
                .stream().map(this::mapToDto).collect(Collectors.toList());
        List<String> headers = exportService.withVillaColumn(Arrays.asList("ID", "Apartment", "Category", "Description", "Amount", "Expense Date", "Split"));
        List<List<Object>> rows = new ArrayList<>();
        for (ExpenseDto e : expenses) {
            List<Object> row = new ArrayList<>();
            row.add(e.getId());
            row.add(e.getApartmentNumber() != null ? e.getApartmentNumber() : "All apartments");
            row.add(e.getCategoryName() != null ? e.getCategoryName() : "General");
            row.add(e.getDescription()); row.add(e.getAmount());
            row.add(e.getExpenseDate()); row.add(e.getIsSplit());
            rows.add(row);
        }
        return exportService.exportToCSV("expenses", villaId, "Expenses Report", headers, exportService.withVillaColumn(villaId, rows));
    }

    @GetMapping(value = "/export-excel")
    public ResponseEntity<byte[]> exportExpensesExcel(@PathVariable Long villaId) {
        accessControlService.requireVillaRead(villaId);
        List<ExpenseDto> expenses = expenseRepository.findByVillaId(villaId)
                .stream()
                .map(this::mapToDto)
                .collect(Collectors.toList());

        List<String> headers = exportService.withVillaColumn(Arrays.asList("ID", "Apartment", "Category", "Description", "Amount", "Expense Date"));
        List<List<Object>> rows = new ArrayList<>();
        for (ExpenseDto e : expenses) {
            List<Object> row = new ArrayList<>();
            row.add(e.getId());
            row.add(e.getApartmentNumber() != null ? e.getApartmentNumber() : "All apartments");
            row.add(e.getCategoryName() != null ? e.getCategoryName() : "General");
            row.add(e.getDescription());
            row.add(e.getAmount());
            row.add(e.getExpenseDate());
            rows.add(row);
        }

        return exportService.exportToExcel("expenses", villaId, "Expenses", headers, exportService.withVillaColumn(villaId, rows));
    }

    @GetMapping(value = "/export-pdf")
    public ResponseEntity<byte[]> exportExpensesPdf(@PathVariable Long villaId) {
        accessControlService.requireVillaRead(villaId);
        List<ExpenseDto> expenses = expenseRepository.findByVillaId(villaId)
                .stream()
                .map(this::mapToDto)
                .collect(Collectors.toList());

        List<String> headers = exportService.withVillaColumn(Arrays.asList("ID", "Apartment", "Category", "Description", "Amount", "Expense Date"));
        List<List<Object>> rows = new ArrayList<>();
        for (ExpenseDto e : expenses) {
            List<Object> row = new ArrayList<>();
            row.add(e.getId());
            row.add(e.getApartmentNumber() != null ? e.getApartmentNumber() : "All apartments");
            row.add(e.getCategoryName() != null ? e.getCategoryName() : "General");
            row.add(e.getDescription());
            row.add(e.getAmount());
            row.add(e.getExpenseDate());
            rows.add(row);
        }

        return exportService.exportToPdf("expenses", villaId, "Expense Report", headers, exportService.withVillaColumn(villaId, rows));
    }

    @PostMapping
    public ResponseEntity<ApiResponse<ExpenseDto>> createExpense(
            @PathVariable Long villaId,
            @RequestBody ExpenseRequest request) {
        accessControlService.requireFinancialManage(villaId);

        allocations.amount(request.getAmount());
        if (request.getDescription() == null || request.getDescription().isBlank()) throw new com.villamanager.exception.InvalidOperationException("Description is required");
        String mode = request.getSplitType() == null ? "SINGLE" : request.getSplitType();
        Expense saved = null;
        if ("ALL_EQUAL".equals(mode)) {
            saved = expenseRepository.save(buildExpense(villaId, request, null, request.getAmount()));
            applyExpenseAllocation(saved, true);
        } else {
            for (Map.Entry<Long, java.math.BigDecimal> share : allocations.allocate(villaId, request.getAmount(), mode,
                    request.getApartmentId(), request.getSelectedApartmentIds(), request.getCustomAmounts()).entrySet()) {
                saved = expenseRepository.save(buildExpense(villaId, request, share.getKey(), share.getValue()));
                applyExpenseAllocation(saved, true);
            }
        }

        // Notify all villa members
        notificationService.notifyVilla(villaId,
                "New Expense Added",
                (request.getDescription() != null ? request.getDescription() : "Expense") + " — " + request.getAmount(),
                "EXPENSE",
                saved.getId());

        return ResponseEntity.status(HttpStatus.CREATED)
            .body(ApiResponse.success("Expense created successfully", mapToDto(saved)));
    }

    private Expense buildExpense(Long villaId, ExpenseRequest request, Long apartmentId, java.math.BigDecimal amount) {
        Expense e = new Expense();
        e.setVillaId(villaId);
        e.setApartmentId(apartmentId);
        e.setCategoryId(categories.expenseId(request.getCategoryId()));
        e.setDescription(request.getDescription());
        e.setAmount(amount);
        e.setExpenseDate(request.getExpenseDate() != null ? request.getExpenseDate() : LocalDate.now());
        e.setIsSplit(apartmentId == null);
        e.setCreatedAt(LocalDateTime.now());
        e.setUpdatedAt(LocalDateTime.now());
        return e;
    }

    private void applyToApartment(Long apartmentId, java.math.BigDecimal amount, boolean add) {
        apartmentRepository.findById(apartmentId).ifPresent(apt -> {
            java.math.BigDecimal current = apt.getCurrentBalance() != null ? apt.getCurrentBalance() : java.math.BigDecimal.ZERO;
            apt.setCurrentBalance(add ? current.subtract(amount) : current.add(amount));
            apt.setUpdatedAt(LocalDateTime.now());
            apartmentRepository.save(apt);
        });
    }

    @PutMapping("/{expenseId}")
    public ResponseEntity<ApiResponse<ExpenseDto>> updateExpense(
            @PathVariable Long villaId,
            @PathVariable Long expenseId,
            @RequestBody ExpenseRequest request) {
        accessControlService.requireFinancialManage(villaId);

        Expense expense = expenseRepository.findById(expenseId)
            .filter(e -> e.getVillaId().equals(villaId))
            .orElseThrow(() -> new ResourceNotFoundException("Expense not found with id: " + expenseId));

        allocations.amount(request.getAmount());
        if (request.getDescription() == null || request.getDescription().isBlank()) throw new com.villamanager.exception.InvalidOperationException("Description is required");
        if (request.getApartmentId() != null) allocations.unit(villaId, request.getApartmentId());
        applyExpenseAllocation(expense, false);
        expense.setApartmentId(request.getApartmentId());
        expense.setCategoryId(request.getCategoryId() != null ? request.getCategoryId() : expense.getCategoryId());
        expense.setDescription(request.getDescription());
        expense.setAmount(request.getAmount());
        expense.setExpenseDate(request.getExpenseDate() != null ? request.getExpenseDate() : LocalDate.now());
        expense.setUpdatedAt(LocalDateTime.now());

        Expense saved = expenseRepository.save(expense);
        applyExpenseAllocation(saved, true);

        return ResponseEntity.ok(ApiResponse.success("Expense updated successfully", mapToDto(saved)));
    }

    @DeleteMapping("/{expenseId}")
    public ResponseEntity<ApiResponse<Void>> deleteExpense(
            @PathVariable Long villaId,
            @PathVariable Long expenseId) {
        accessControlService.requireFinancialManage(villaId);
        Expense expense = expenseRepository.findById(expenseId)
            .filter(e -> e.getVillaId().equals(villaId))
            .orElseThrow(() -> new ResourceNotFoundException("Expense not found with id: " + expenseId));
        applyExpenseAllocation(expense, false);
        expenseRepository.delete(expense);
        return ResponseEntity.ok(ApiResponse.success("Expense deleted successfully", null));
    }

    private ExpenseDto mapToDto(Expense e) {
        String apartmentNumber = null;
        if (e.getApartmentId() != null) {
            apartmentNumber = apartmentRepository.findById(e.getApartmentId())
                .map(Apartment::getApartmentNumber)
                .orElse(null);
        }
        return ExpenseDto.builder()
            .id(e.getId())
            .villaId(e.getVillaId())
            .apartmentId(e.getApartmentId())
            .apartmentNumber(apartmentNumber)
            .categoryId(e.getCategoryId())
            .categoryName(categories.expenseName(e.getCategoryId()))
            .description(e.getDescription())
            .amount(e.getAmount())
            .expenseDate(e.getExpenseDate() != null ? e.getExpenseDate().toString() : null)
            .isSplit(e.getIsSplit())
            .build();
    }

    private void applyExpenseAllocation(Expense expense, boolean add) {

        BigDecimal amount = expense.getAmount() != null
                ? expense.getAmount()
                : BigDecimal.ZERO;

        if (!add) {
            amount = amount.negate();
        }

        if (expense.getApartmentId() != null) {
            BigDecimal finalAmount = amount;

            apartmentRepository.findById(expense.getApartmentId()).ifPresent(apartment -> {
                BigDecimal current = apartment.getCurrentBalance() != null
                        ? apartment.getCurrentBalance()
                        : BigDecimal.ZERO;

                apartment.setCurrentBalance(current.subtract(finalAmount));
                apartment.setUpdatedAt(LocalDateTime.now());

                apartmentRepository.save(apartment);
            });

            return;
        }

        List<Apartment> apartments = apartmentRepository.findByVillaId(expense.getVillaId());

        if (apartments.isEmpty()) {
            return;
        }

        BigDecimal share = amount.divide(
                BigDecimal.valueOf(apartments.size()),
                2,
                RoundingMode.HALF_UP);

        for (Apartment apartment : apartments) {
            BigDecimal current = apartment.getCurrentBalance() != null
                    ? apartment.getCurrentBalance()
                    : BigDecimal.ZERO;

            apartment.setCurrentBalance(current.subtract(share));
            apartment.setUpdatedAt(LocalDateTime.now());
        }

        apartmentRepository.saveAll(apartments);
    }
}
