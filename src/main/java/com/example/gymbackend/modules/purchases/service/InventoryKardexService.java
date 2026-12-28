package com.example.gymbackend.modules.purchases.service;

import com.example.gymbackend.model.Branch;
import com.example.gymbackend.model.Product;
import com.example.gymbackend.modules.purchases.model.InventoryMovement;
import com.example.gymbackend.modules.purchases.repository.InventoryMovementRepository;
import com.example.gymbackend.util.AppTime;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.time.LocalDateTime;

/**
 * Servicio centralizado de Kardex para registrar cada entrada o salida de inventario
 * desde compras, ventas POS, consumos internos, mermas o ajustes manuales.
 */
@Service
@RequiredArgsConstructor
public class InventoryKardexService {

    private final InventoryMovementRepository movementRepository;

    @Transactional
    public InventoryMovement recordMovement(
            Product product,
            Branch branch,
            String movementType,
            int quantityDelta,
            int stockBefore,
            int stockAfter,
            Double unitCost,
            String referenceType,
            Long referenceId,
            LocalDate movementDate,
            String recordedBy,
            String notes) {

        LocalDate today = AppTime.today();
        LocalDate effectiveDate = movementDate != null ? movementDate : today;
        LocalDateTime effectiveDt = effectiveDate.equals(today) ? AppTime.now() : effectiveDate.atTime(12, 0);

        InventoryMovement mov = new InventoryMovement();
        mov.setMovementDate(effectiveDate);
        mov.setMovementDateTime(effectiveDt);
        mov.setProduct(product);
        mov.setProductName(product.getName());
        mov.setBranch(branch);
        mov.setMovementType(movementType);
        mov.setQuantityDelta(quantityDelta);
        mov.setStockBefore(stockBefore);
        mov.setStockAfter(stockAfter);
        mov.setUnitCost(unitCost != null ? Math.round(unitCost * 100.0) / 100.0 : null);
        mov.setReferenceType(referenceType);
        mov.setReferenceId(referenceId);
        mov.setRecordedBy(recordedBy != null && !recordedBy.isBlank() ? recordedBy : "sistema");
        mov.setNotes(notes != null && !notes.isBlank() ? notes.trim() : null);

        return movementRepository.save(mov);
    }
}
