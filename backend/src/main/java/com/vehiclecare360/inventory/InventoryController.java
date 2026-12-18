package com.vehiclecare360.inventory;

import com.vehiclecare360.common.api.ApiResponse;
import com.vehiclecare360.common.api.PageResponse;
import com.vehiclecare360.common.exception.ConflictException;
import com.vehiclecare360.common.exception.ResourceNotFoundException;
import com.vehiclecare360.common.tenant.TenantContext;
import com.vehiclecare360.servicecatalog.TaxConfiguration;
import com.vehiclecare360.servicecatalog.TaxConfigurationRepository;
import jakarta.validation.Valid;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import org.springframework.data.domain.PageRequest;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.stream.Collectors;

@RestController
@RequestMapping("/api/v1")
public class InventoryController {
    private final SupplierRepository supplierRepo;
    private final SparePartRepository sparePartRepo;
    private final InventoryItemRepository inventoryRepo;
    private final InventoryTransactionRepository txRepo;
    private final TaxConfigurationRepository taxRepo;
    private final InventoryService inventoryService;

    public InventoryController(
            SupplierRepository supplierRepo,
            SparePartRepository sparePartRepo,
            InventoryItemRepository inventoryRepo,
            InventoryTransactionRepository txRepo,
            TaxConfigurationRepository taxRepo,
            InventoryService inventoryService
    ) {
        this.supplierRepo = supplierRepo;
        this.sparePartRepo = sparePartRepo;
        this.inventoryRepo = inventoryRepo;
        this.txRepo = txRepo;
        this.taxRepo = taxRepo;
        this.inventoryService = inventoryService;
    }

    @GetMapping("/suppliers")
    @PreAuthorize("hasAuthority('INVENTORY_READ')")
    public ApiResponse<List<Supplier>> listSuppliers() {
        return ApiResponse.ok(supplierRepo.findByOrganizationIdOrderByNameAsc(TenantContext.getOrganizationId()));
    }

    @PostMapping("/suppliers")
    @PreAuthorize("hasAuthority('INVENTORY_WRITE')")
    public ApiResponse<Supplier> createSupplier(@Valid @RequestBody SupplierRequest req) {
        Supplier s = new Supplier();
        s.setOrganizationId(TenantContext.getOrganizationId());
        s.setName(req.name().trim());
        s.setContactPerson(req.contactPerson());
        s.setPhone(req.phone());
        s.setEmail(req.email());
        s.setGstin(req.gstin());
        s.setAddress(req.address());
        return ApiResponse.ok(supplierRepo.save(s));
    }

    @GetMapping("/spare-parts")
    @PreAuthorize("hasAuthority('INVENTORY_READ')")
    public ApiResponse<List<SparePartDto>> listParts() {
        UUID orgId = TenantContext.getOrganizationId();
        return ApiResponse.ok(sparePartRepo.findByOrganizationIdOrderByNameAsc(orgId).stream()
                .map(p -> toPartDto(p, orgId)).toList());
    }

    @PostMapping("/spare-parts")
    @PreAuthorize("hasAuthority('INVENTORY_WRITE')")
    public ApiResponse<SparePartDto> createPart(@Valid @RequestBody SparePartRequest req) {
        UUID orgId = TenantContext.getOrganizationId();
        String code = req.partCode().trim().toUpperCase();
        if (sparePartRepo.findByOrganizationIdAndPartCode(orgId, code).isPresent()) {
            throw new ConflictException("Part code already exists: " + code);
        }
        SparePart p = new SparePart();
        p.setOrganizationId(orgId);
        applyPart(p, req, code);
        p = sparePartRepo.save(p);

        InventoryItem inv = new InventoryItem();
        inv.setOrganizationId(orgId);
        inv.setBranchId(TenantContext.getBranchId());
        inv.setSparePartId(p.getId());
        inv.setCurrentStock(BigDecimal.ZERO);
        inv.setMinStock(req.minStock() != null ? req.minStock() : BigDecimal.valueOf(2));
        inv.setBinLocation(req.binLocation());
        inventoryRepo.save(inv);

        if (req.initialStock() != null && req.initialStock().compareTo(BigDecimal.ZERO) > 0) {
            inventoryService.recordMovement(orgId, TenantContext.getBranchId(), p.getId(),
                    "PURCHASE", req.initialStock(), p.getPurchasePrice(), "OPENING_STOCK", null, null, null, "Initial stock");
        }
        return ApiResponse.ok(toPartDto(p, orgId));
    }

    @PutMapping("/spare-parts/{id}")
    @PreAuthorize("hasAuthority('INVENTORY_WRITE')")
    public ApiResponse<SparePartDto> updatePart(@PathVariable UUID id, @Valid @RequestBody SparePartRequest req) {
        UUID orgId = TenantContext.getOrganizationId();
        SparePart p = sparePartRepo.findByIdAndOrganizationId(id, orgId)
                .orElseThrow(() -> new ResourceNotFoundException("Spare part not found"));
        applyPart(p, req, req.partCode().trim().toUpperCase());
        p = sparePartRepo.save(p);

        if (req.minStock() != null || req.binLocation() != null) {
            UUID branchId = TenantContext.getBranchId();
            InventoryItem inv = inventoryRepo.findByBranchIdAndSparePartId(branchId, id).orElseGet(() -> {
                InventoryItem n = new InventoryItem();
                n.setOrganizationId(orgId);
                n.setBranchId(branchId);
                n.setSparePartId(id);
                return n;
            });
            if (req.minStock() != null) inv.setMinStock(req.minStock());
            if (req.binLocation() != null) inv.setBinLocation(req.binLocation());
            inventoryRepo.save(inv);
        }
        return ApiResponse.ok(toPartDto(p, orgId));
    }

    @GetMapping("/inventory")
    @PreAuthorize("hasAuthority('INVENTORY_READ')")
    public ApiResponse<InventorySummaryDto> branchInventory() {
        UUID orgId = TenantContext.getOrganizationId();
        UUID branchId = TenantContext.getBranchId();
        List<SparePart> parts = sparePartRepo.findByOrganizationIdOrderByNameAsc(orgId);
        Map<UUID, InventoryItem> stockMap = inventoryRepo.findByOrganizationIdAndBranchId(orgId, branchId)
                .stream().collect(Collectors.toMap(InventoryItem::getSparePartId, i -> i));

        List<InventoryRow> rows = parts.stream().map(p -> {
            InventoryItem inv = stockMap.get(p.getId());
            BigDecimal current = inv != null ? inv.getCurrentStock() : BigDecimal.ZERO;
            BigDecimal min = inv != null ? inv.getMinStock() : BigDecimal.valueOf(2);
            BigDecimal valuation = current.multiply(p.getPurchasePrice());
            return new InventoryRow(
                    p.getId(), p.getPartCode(), p.getBarcode(), p.getName(), p.getBrand(),
                    p.getPurchasePrice(), p.getSellingPrice(), p.getUnitOfMeasure(),
                    current, min, inv != null ? inv.getBinLocation() : null,
                    current.compareTo(min) <= 0, valuation
            );
        }).toList();

        BigDecimal totalValuation = rows.stream().map(InventoryRow::stockValue).reduce(BigDecimal.ZERO, BigDecimal::add);
        long lowStockCount = rows.stream().filter(InventoryRow::lowStock).count();
        return ApiResponse.ok(new InventorySummaryDto(rows, totalValuation, lowStockCount));
    }

    @GetMapping("/inventory/low-stock")
    @PreAuthorize("hasAuthority('INVENTORY_READ')")
    public ApiResponse<List<InventoryRow>> lowStock() {
        return ApiResponse.ok(branchInventory().data().items().stream().filter(InventoryRow::lowStock).toList());
    }

    @GetMapping("/inventory/transactions")
    @PreAuthorize("hasAuthority('INVENTORY_READ')")
    public ApiResponse<PageResponse<TxDto>> transactions(
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "30") int size
    ) {
        UUID orgId = TenantContext.getOrganizationId();
        UUID branchId = TenantContext.getBranchId();
        Map<UUID, String> partNames = sparePartRepo.findByOrganizationIdOrderByNameAsc(orgId).stream()
                .collect(Collectors.toMap(SparePart::getId, p -> p.getPartCode() + " - " + p.getName()));
        var result = txRepo.findByOrganizationIdAndBranchIdOrderByCreatedAtDesc(orgId, branchId, PageRequest.of(page, Math.min(size, 100)));
        return ApiResponse.ok(PageResponse.from(result, tx -> new TxDto(
                tx.getId(), tx.getSparePartId(), partNames.getOrDefault(tx.getSparePartId(), ""),
                tx.getTransactionType(), tx.getQuantityDelta(), tx.getBalanceAfter(),
                tx.getUnitCost(), tx.getReferenceType(), tx.getNotes(), tx.getCreatedAt()
        )));
    }

    @PostMapping("/inventory/transactions")
    @PreAuthorize("hasAuthority('INVENTORY_WRITE')")
    public ApiResponse<InventoryTransaction> recordTransaction(@Valid @RequestBody StockMovementRequest req) {
        InventoryTransaction tx = inventoryService.recordMovement(
                TenantContext.getOrganizationId(),
                TenantContext.getBranchId(),
                req.sparePartId(),
                req.transactionType(),
                req.quantity(),
                req.unitCost(),
                req.referenceType(),
                req.referenceId(),
                req.supplierId(),
                req.targetBranchId(),
                req.notes()
        );
        return ApiResponse.ok(tx);
    }

    private void applyPart(SparePart p, SparePartRequest req, String code) {
        p.setPartCode(code);
        p.setBarcode(req.barcode());
        p.setName(req.name().trim());
        p.setManufacturer(req.manufacturer());
        p.setBrand(req.brand());
        p.setCompatibleModels(req.compatibleModels());
        p.setTaxConfigId(req.taxConfigId());
        p.setPurchasePrice(req.purchasePrice());
        p.setSellingPrice(req.sellingPrice());
        if (req.unitOfMeasure() != null && !req.unitOfMeasure().isBlank()) p.setUnitOfMeasure(req.unitOfMeasure());
        if (req.active() != null) p.setActive(req.active());
    }

    private SparePartDto toPartDto(SparePart p, UUID orgId) {
        BigDecimal taxRate = p.getTaxConfigId() != null
                ? taxRepo.findByIdAndOrganizationId(p.getTaxConfigId(), orgId).map(TaxConfiguration::getTotalRate).orElse(BigDecimal.valueOf(18))
                : BigDecimal.valueOf(18);
        return new SparePartDto(
                p.getId(), p.getPartCode(), p.getBarcode(), p.getName(), p.getManufacturer(), p.getBrand(),
                p.getCompatibleModels(), p.getTaxConfigId(), taxRate, p.getPurchasePrice(), p.getSellingPrice(),
                p.getUnitOfMeasure(), p.isActive()
        );
    }

    public record SupplierRequest(@NotBlank String name, String contactPerson, String phone, String email, String gstin, String address) {}
    public record SparePartRequest(
            @NotBlank String partCode, String barcode, @NotBlank String name,
            String manufacturer, String brand, String compatibleModels, UUID taxConfigId,
            @NotNull @DecimalMin("0.00") BigDecimal purchasePrice,
            @NotNull @DecimalMin("0.00") BigDecimal sellingPrice,
            String unitOfMeasure, BigDecimal initialStock, BigDecimal minStock, String binLocation, Boolean active
    ) {}
    public record SparePartDto(
            UUID id, String partCode, String barcode, String name, String manufacturer, String brand,
            String compatibleModels, UUID taxConfigId, BigDecimal taxRate,
            BigDecimal purchasePrice, BigDecimal sellingPrice, String unitOfMeasure, boolean active
    ) {}
    public record InventoryRow(
            UUID sparePartId, String partCode, String barcode, String name, String brand,
            BigDecimal purchasePrice, BigDecimal sellingPrice, String unitOfMeasure,
            BigDecimal currentStock, BigDecimal minStock, String binLocation, boolean lowStock, BigDecimal stockValue
    ) {}
    public record InventorySummaryDto(List<InventoryRow> items, BigDecimal totalValuation, long lowStockCount) {}
    public record StockMovementRequest(
            @NotNull UUID sparePartId,
            @NotBlank String transactionType,
            @NotNull BigDecimal quantity,
            BigDecimal unitCost,
            String referenceType,
            UUID referenceId,
            UUID supplierId,
            UUID targetBranchId,
            String notes
    ) {}
    public record TxDto(
            UUID id, UUID sparePartId, String partLabel, String transactionType,
            BigDecimal quantityDelta, BigDecimal balanceAfter, BigDecimal unitCost,
            String referenceType, String notes, Instant createdAt
    ) {}
}
