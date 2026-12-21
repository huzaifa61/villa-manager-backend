package com.villamanager.service;

import com.villamanager.entity.Apartment;
import com.villamanager.exception.InvalidOperationException;
import com.villamanager.repository.ApartmentRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.*;

@Service
@RequiredArgsConstructor
public class AllocationService {
    private final ApartmentRepository apartments;
    public void amount(BigDecimal amount) {
        if (amount == null || amount.signum() <= 0 || amount.scale() > 2 || amount.compareTo(new BigDecimal("99999999.99")) > 0)
            throw new InvalidOperationException("Enter a positive amount with at most two decimal places");
    }
    public void unit(Long villaId, Long id) {
        if (id == null || apartments.findById(id).filter(a -> a.getVillaId().equals(villaId)).isEmpty())
            throw new InvalidOperationException("Choose an existing unit at this property");
    }
    public Map<Long, BigDecimal> allocate(Long villaId, BigDecimal amount, String mode, Long unitId, List<Long> selected, Map<String, BigDecimal> custom) {
        amount(amount);
        mode = mode == null ? "SINGLE" : mode;
        List<Long> ids = switch (mode) {
            case "SINGLE" -> Collections.singletonList(unitId);
            case "ALL_EQUAL" -> apartments.findByVillaId(villaId).stream().map(Apartment::getId).toList();
            case "SELECTED_EQUAL", "SELECTED_CUSTOM" -> selected == null ? List.of() : selected;
            default -> throw new InvalidOperationException("Unknown allocation type");
        };
        if (ids.isEmpty() || new HashSet<>(ids).size() != ids.size()) throw new InvalidOperationException("Select distinct units");
        ids.forEach(id -> unit(villaId, id));
        Map<Long, BigDecimal> result = new LinkedHashMap<>();
        if ("SELECTED_CUSTOM".equals(mode)) {
            if (custom == null || custom.size() != ids.size()) throw new InvalidOperationException("Enter an amount for every selected unit");
            for (Long id : ids) {
                BigDecimal share = custom.get(id.toString()); amount(share); result.put(id, share);
            }
            if (result.values().stream().reduce(BigDecimal.ZERO, BigDecimal::add).compareTo(amount) != 0)
                throw new InvalidOperationException("Custom allocations must add up to the total amount");
        } else {
            long cents = amount.movePointRight(2).longValueExact();
            for (int i = 0; i < ids.size(); i++) {
                BigDecimal share = BigDecimal.valueOf(cents / ids.size() + (i < cents % ids.size() ? 1 : 0), 2);
                amount(share); result.put(ids.get(i), share);
            }
        }
        return result;
    }
}
