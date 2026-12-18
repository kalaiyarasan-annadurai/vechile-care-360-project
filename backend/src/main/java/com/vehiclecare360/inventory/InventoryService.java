package com.vehiclecare360.inventory;

import com.vehiclecare360.audit.AuditService;
import com.vehiclecare360.branch.BranchRepository;
import com.vehiclecare360.common.exception.BusinessException;
import com.vehiclecare360.common.exception.ResourceNotFoundException;
import com.vehiclecare360.common.tenant.TenantContext;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.util.UUID;

@Service
public class InventoryService {
    private final SparePartRepository sparePartRepository;
    private final InventoryItemRepository inventoryRepository;
    private final InventoryTransactionRepository txRepository;
    private final BranchRepository branchRepository;
    private final AuditService auditService;

    public InventoryService(
            SparePartRepository sparePartRepository,
            InventoryItemRepository inventoryRepository,
            InventoryTransactionRepository txRepository,
            BranchRepository branchRepository,
            AuditService auditService
    ) {
        this.sparePartRepository = sparePartRepository;
        this.inventoryRepository = inventoryRepository;
        this.txRepository = txRepository;
        this.branchRepository = branchRepository;
        this.auditService = auditService;
    }

    @Transactional
    public InventoryTransaction recordMovement(
            UUID orgId,
            UUID branchId,
            UUID sparePartId,
            String transactionType,
            BigDecimal quantity,
            BigDecimal unitCost,
            String referenceType,
            UUID referenceId,
            UUID supplierId,
            UUID targetBranchId,
            String notes
    ) {
        if (quantity == null || quantity.compareTo(BigDecimal.ZERO) == 0) {
            throw new BusinessException("INVALID_QUANTITY", "Quantity must be non-zero");
        }
        SparePart part = sparePartRepository.findByIdAndOrganizationId(sparePartId, orgId)
                .orElseThrow(() -> new ResourceNotFoundException("Spare part not found"));

        String type = transactionType.trim().toUpperCase();
        BigDecimal delta = switch (type) {
            case "PURCHASE", "RECEIPT", "RETURN" -> quantity.abs();
            case "ISSUE", "TRANSFER" -> quantity.abs().negate();
            case "ADJUSTMENT" -> quantity;
            default -> throw new BusinessException("INVALID_TX_TYPE", "Unsupported inventory transaction type: " + type);
        };

        InventoryItem item = inventoryRepository.findByBranchIdAndSparePartId(branchId, sparePartId)
                .orElseGet(() -> {
                    InventoryItem n = new InventoryItem();
                    n.setOrganizationId(orgId);
                    n.setBranchId(branchId);
                    n.setSparePartId(sparePartId);
                    n.setCurrentStock(BigDecimal.ZERO);
                    return n;
                });

        BigDecimal nextStock = item.getCurrentStock().add(delta);
        if (nextStock.compareTo(BigDecimal.ZERO) < 0) {
            throw new BusinessException("INSUFFICIENT_STOCK",
                    "Insufficient stock for " + part.getName() + ". Available: " + item.getCurrentStock(),
                    HttpStatus.CONFLICT);
        }
        item.setCurrentStock(nextStock);
        inventoryRepository.save(item);

        InventoryTransaction tx = new InventoryTransaction();
        tx.setOrganizationId(orgId);
        tx.setBranchId(branchId);
        tx.setSparePartId(sparePartId);
        tx.setTransactionType(type.equals("TRANSFER") ? "TRANSFER_OUT" : type);
        tx.setQuantityDelta(delta);
        tx.setBalanceAfter(nextStock);
        tx.setUnitCost(unitCost != null ? unitCost : part.getPurchasePrice());
        tx.setReferenceType(referenceType);
        tx.setReferenceId(referenceId);
        tx.setSupplierId(supplierId);
        tx.setNotes(notes);
        tx.setCreatedBy(TenantContext.getUserId());
        tx = txRepository.save(tx);

        if ("TRANSFER".equals(type)) {
            if (targetBranchId == null || targetBranchId.equals(branchId)) {
                throw new BusinessException("INVALID_TRANSFER_BRANCH", "Valid targetBranchId is required for transfer");
            }
            branchRepository.findByIdAndOrganizationId(targetBranchId, orgId)
                    .orElseThrow(() -> new ResourceNotFoundException("Target branch not found"));

            InventoryItem destItem = inventoryRepository.findByBranchIdAndSparePartId(targetBranchId, sparePartId)
                    .orElseGet(() -> {
                        InventoryItem n = new InventoryItem();
                        n.setOrganizationId(orgId);
                        n.setBranchId(targetBranchId);
                        n.setSparePartId(sparePartId);
                        n.setCurrentStock(BigDecimal.ZERO);
                        return n;
                    });
            BigDecimal destNext = destItem.getCurrentStock().add(quantity.abs());
            destItem.setCurrentStock(destNext);
            inventoryRepository.save(destItem);

            InventoryTransaction inTx = new InventoryTransaction();
            inTx.setOrganizationId(orgId);
            inTx.setBranchId(targetBranchId);
            inTx.setSparePartId(sparePartId);
            inTx.setTransactionType("TRANSFER_IN");
            inTx.setQuantityDelta(quantity.abs());
            inTx.setBalanceAfter(destNext);
            inTx.setUnitCost(unitCost != null ? unitCost : part.getPurchasePrice());
            inTx.setReferenceType("BRANCH_TRANSFER");
            inTx.setReferenceId(branchId);
            inTx.setNotes(notes);
            inTx.setCreatedBy(TenantContext.getUserId());
            txRepository.save(inTx);
        }

        auditService.log("INVENTORY_" + type, "SPARE_PART", sparePartId.toString(),
                type + " " + delta + " of " + part.getPartCode() + " (balance=" + nextStock + ")");
        return tx;
    }
}
