package com.villamanager.controller;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;
import com.villamanager.dto.ApiResponse;
import com.villamanager.dto.PaymentDto;
import com.villamanager.dto.PaymentRequest;
import com.villamanager.entity.Apartment;
import com.villamanager.entity.Payment;
import com.villamanager.entity.PaymentStatus;
import com.villamanager.exception.InvalidOperationException;
import com.villamanager.exception.ResourceNotFoundException;
import com.villamanager.repository.PaymentRepository;
import com.villamanager.repository.ApartmentRepository;
import com.villamanager.service.AccessControlService;
import com.villamanager.service.ExportService;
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
@RequestMapping("/v1/villas/{villaId}/payments")
@org.springframework.transaction.annotation.Transactional
public class PaymentController {
    @Autowired private com.villamanager.service.CategoryService categories;

    @Autowired private com.villamanager.service.AllocationService allocations;
    @Autowired private com.villamanager.repository.BookingRepository bookings;

    @Autowired
    private PaymentRepository paymentRepository;

    @Autowired
    private ApartmentRepository apartmentRepository;

    @Autowired
    private AccessControlService accessControlService;

    @Autowired
    private ExportService exportService;

    @GetMapping
    public ResponseEntity<ApiResponse<List<PaymentDto>>> getPayments(@PathVariable Long villaId) {
        accessControlService.requireVillaRead(villaId);
        List<Payment> payments = paymentRepository.findByVillaId(villaId);
        List<PaymentDto> dtos = payments.stream().map(this::mapToDto).collect(Collectors.toList());
        return ResponseEntity.ok(ApiResponse.success("Payments retrieved successfully", dtos));
    }

    @GetMapping(value = "/export", produces = "text/csv")
    public ResponseEntity<byte[]> exportPayments(@PathVariable Long villaId) {
        accessControlService.requireVillaRead(villaId);
        List<PaymentDto> payments = paymentRepository.findByVillaId(villaId)
                .stream().map(this::mapToDto).collect(Collectors.toList());
        List<String> headers = exportService.withVillaColumn(Arrays.asList("ID", "Apartment", "Amount", "Payment Date", "Method", "Reference", "Status", "Notes"));
        List<List<Object>> rows = new ArrayList<>();
        for (PaymentDto p : payments) {
            List<Object> row = new ArrayList<>();
            row.add(p.getId()); row.add(p.getApartmentNumber() != null ? p.getApartmentNumber() : "All apartments");
            row.add(p.getAmount()); row.add(p.getPaymentDate());
            row.add(p.getPaymentMethod()); row.add(p.getReferenceNumber());
            row.add(p.getStatus()); row.add(p.getNotes());
            rows.add(row);
        }
        return exportService.exportToCSV("payments", villaId, "Payments Report", headers, exportService.withVillaColumn(villaId, rows));
    }

    @GetMapping(value = "/export-excel")
    public ResponseEntity<byte[]> exportPaymentsExcel(@PathVariable Long villaId) {
        accessControlService.requireVillaRead(villaId);
        List<PaymentDto> payments = paymentRepository.findByVillaId(villaId)
                .stream()
                .map(this::mapToDto)
                .collect(Collectors.toList());

        List<String> headers = exportService.withVillaColumn(Arrays.asList("ID", "Apartment", "Amount", "Payment Date", "Method", "Status"));
        List<List<Object>> rows = new ArrayList<>();
        for (PaymentDto p : payments) {
            List<Object> row = new ArrayList<>();
            row.add(p.getId());
            row.add(p.getApartmentNumber() != null ? p.getApartmentNumber() : "All apartments");
            row.add(p.getAmount());
            row.add(p.getPaymentDate());
            row.add(p.getPaymentMethod());
            row.add(p.getStatus());
            rows.add(row);
        }

        return exportService.exportToExcel("payments", villaId, "Payments", headers, exportService.withVillaColumn(villaId, rows));
    }

    @GetMapping(value = "/export-pdf")
    public ResponseEntity<byte[]> exportPaymentsPdf(@PathVariable Long villaId) {
        accessControlService.requireVillaRead(villaId);
        List<PaymentDto> payments = paymentRepository.findByVillaId(villaId)
                .stream()
                .map(this::mapToDto)
                .collect(Collectors.toList());

        List<String> headers = exportService.withVillaColumn(Arrays.asList("ID", "Apartment", "Amount", "Payment Date", "Method", "Status"));
        List<List<Object>> rows = new ArrayList<>();
        for (PaymentDto p : payments) {
            List<Object> row = new ArrayList<>();
            row.add(p.getId());
            row.add(p.getApartmentNumber() != null ? p.getApartmentNumber() : "All apartments");
            row.add(p.getAmount());
            row.add(p.getPaymentDate());
            row.add(p.getPaymentMethod());
            row.add(p.getStatus());
            rows.add(row);
        }

        return exportService.exportToPdf("payments", villaId, "Payments Report", headers, exportService.withVillaColumn(villaId, rows));
    }

    @PostMapping
    public ResponseEntity<ApiResponse<PaymentDto>> createPayment(
            @PathVariable Long villaId,
            @RequestBody PaymentRequest request) {
        accessControlService.requireFinancialManage(villaId);
        PaymentDto dto = createPaymentWithSplit(villaId, request);
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(ApiResponse.success("Payment created successfully", dto));
    }

    @PostMapping("/apartment/{apartmentId}")
    public ResponseEntity<ApiResponse<PaymentDto>> createPaymentForApartment(
            @PathVariable Long villaId,
            @PathVariable Long apartmentId,
            @RequestBody PaymentRequest request) {
        accessControlService.requireFinancialManage(villaId);
        request.setApartmentId(apartmentId);
        if (request.getSplitType() == null || request.getSplitType().isBlank()) {
            request.setSplitType("SINGLE");
        }
        PaymentDto dto = createPaymentWithSplit(villaId, request);
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(ApiResponse.success("Payment created successfully", dto));
    }

    private PaymentDto createPaymentWithSplit(Long villaId, PaymentRequest request) {
        validateBooking(villaId, request);
        Map<Long, BigDecimal> shares = allocations.allocate(villaId, request.getAmount(), request.getSplitType(),
                request.getApartmentId(), request.getSelectedApartmentIds(), request.getCustomAmounts());
        Payment last = null;
        for (Map.Entry<Long, BigDecimal> share : shares.entrySet()) {
            last = paymentRepository.save(buildPayment(villaId, request, share.getKey(), share.getValue(), shares.size() > 1));
            applyPaymentAllocation(last, true);
        }
        return mapToDto(last);
    }

    private void validateBooking(Long villaId, PaymentRequest request) {
        allocations.amount(request.getAmount());
        if (request.getBookingId() == null) return;
        if (request.getSplitType() != null && !"SINGLE".equals(request.getSplitType()))
            throw new InvalidOperationException("Reservation payments cannot be split");
        bookings.findById(request.getBookingId())
            .filter(b -> b.getVillaId().equals(villaId) && b.getApartmentId().equals(request.getApartmentId()))
            .orElseThrow(() -> new InvalidOperationException("Reservation and payment must belong to the same property and unit"));
    }

    private Payment buildPayment(Long villaId, PaymentRequest request, Long apartmentId, BigDecimal amount, boolean isSplit) {
        Payment payment = new Payment();
        payment.setVillaId(villaId);
        payment.setApartmentId(apartmentId);
        payment.setBookingId(request.getBookingId());
        payment.setCategoryId(categories.paymentId(request.getCategoryId()));
        payment.setAmount(amount);
        payment.setPaymentDate(request.getPaymentDate() != null ? request.getPaymentDate() : LocalDate.now());
        payment.setPaymentMethod(request.getPaymentMethod() != null ? request.getPaymentMethod() : "CASH");
        payment.setReferenceNumber(request.getReferenceNumber());
        payment.setStatus(parseStatus(request.getStatus()));
        payment.setNotes(request.getNotes());
        payment.setIsSplit(isSplit);
        payment.setCreatedAt(LocalDateTime.now());
        payment.setUpdatedAt(LocalDateTime.now());
        return payment;
    }

    @PutMapping("/{paymentId}")
    public ResponseEntity<ApiResponse<PaymentDto>> updatePayment(
            @PathVariable Long villaId,
            @PathVariable Long paymentId,
            @RequestBody PaymentRequest request) {
        accessControlService.requireFinancialManage(villaId);

        Payment payment = paymentRepository.findById(paymentId)
            .filter(p -> p.getVillaId().equals(villaId))
            .orElseThrow(() -> new ResourceNotFoundException("Payment not found with id: " + paymentId));

        if (request.getApartmentId() == null) request.setApartmentId(payment.getApartmentId());
        if (request.getBookingId() == null) request.setBookingId(payment.getBookingId());
        validateBooking(villaId, request);
        allocations.unit(villaId, request.getApartmentId());
        applyPaymentAllocation(payment, false);
        payment.setApartmentId(request.getApartmentId());
        payment.setBookingId(request.getBookingId());
        payment.setCategoryId(request.getCategoryId() != null ? request.getCategoryId() : payment.getCategoryId());
        payment.setAmount(request.getAmount());
        payment.setPaymentDate(request.getPaymentDate() != null ? request.getPaymentDate() : LocalDate.now());
        payment.setPaymentMethod(request.getPaymentMethod() != null ? request.getPaymentMethod() : payment.getPaymentMethod());
        payment.setReferenceNumber(request.getReferenceNumber());
        payment.setStatus(parseStatus(request.getStatus()));
        payment.setNotes(request.getNotes());
        payment.setUpdatedAt(LocalDateTime.now());

        Payment saved = paymentRepository.save(payment);
        applyPaymentAllocation(saved, true);

        return ResponseEntity.ok(ApiResponse.success("Payment updated successfully", mapToDto(saved)));
    }

    @DeleteMapping("/{paymentId}")
    public ResponseEntity<ApiResponse<Void>> deletePayment(
            @PathVariable Long villaId,
            @PathVariable Long paymentId) {
        accessControlService.requireFinancialManage(villaId);
        Payment payment = paymentRepository.findById(paymentId)
            .filter(p -> p.getVillaId().equals(villaId))
            .orElseThrow(() -> new ResourceNotFoundException("Payment not found with id: " + paymentId));
        applyPaymentAllocation(payment, false);
        paymentRepository.delete(payment);
        return ResponseEntity.ok(ApiResponse.success("Payment deleted successfully", null));
    }

    private PaymentStatus parseStatus(String status) {
        try {
            String reqStatus = status != null ? status : "COMPLETED";
            if (reqStatus.equals("PAID")) reqStatus = "COMPLETED";
            return PaymentStatus.valueOf(reqStatus);
        } catch (IllegalArgumentException e) {
            return PaymentStatus.COMPLETED;
        }
    }

    private PaymentDto mapToDto(Payment p) {
        String aptNumber = null;
        if (p.getApartmentId() != null) {
            aptNumber = apartmentRepository.findById(p.getApartmentId())
                    .map(Apartment::getApartmentNumber)
                    .orElse("N/A");
        }
        return PaymentDto.builder()
            .id(p.getId())
            .villaId(p.getVillaId())
            .apartmentId(p.getApartmentId())
            .bookingId(p.getBookingId())
            .apartmentNumber(aptNumber)
            .amount(p.getAmount())
            .paymentDate(p.getPaymentDate() != null ? p.getPaymentDate().toString() : null)
            .paymentMethod(p.getPaymentMethod())
            .referenceNumber(p.getReferenceNumber())
            .status(p.getStatus().toString())
            .notes(p.getNotes())
            .isSplit(p.getIsSplit())
            .build();
    }

    private void applyToApartment(Long apartmentId, BigDecimal amount, boolean addPayment) {
        apartmentRepository.findById(apartmentId).ifPresent(apartment -> {
            BigDecimal current = apartment.getCurrentBalance() != null ? apartment.getCurrentBalance() : BigDecimal.ZERO;
            apartment.setCurrentBalance(addPayment ? current.add(amount) : current.subtract(amount));
            apartment.setUpdatedAt(LocalDateTime.now());
            apartmentRepository.save(apartment);
        });
    }

    private void applyPaymentAllocation(Payment payment, boolean addPayment) {
        if (payment.getStatus() != PaymentStatus.COMPLETED && payment.getStatus() != PaymentStatus.PAID) return;
        BigDecimal amount = payment.getAmount() != null ? payment.getAmount() : BigDecimal.ZERO;

        if (payment.getApartmentId() != null) {
            applyToApartment(payment.getApartmentId(), amount, addPayment);
            return;
        }

        List<Apartment> apartments = apartmentRepository.findByVillaId(payment.getVillaId());
        if (apartments.isEmpty()) {
            return;
        }

        BigDecimal share = amount.divide(BigDecimal.valueOf(apartments.size()), 2, RoundingMode.HALF_UP);
        for (Apartment apartment : apartments) {
            BigDecimal current = apartment.getCurrentBalance() != null ? apartment.getCurrentBalance() : BigDecimal.ZERO;
            apartment.setCurrentBalance(addPayment ? current.add(share) : current.subtract(share));
            apartment.setUpdatedAt(LocalDateTime.now());
        }
        apartmentRepository.saveAll(apartments);
    }
}
