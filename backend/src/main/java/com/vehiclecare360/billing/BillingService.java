package com.vehiclecare360.billing;

import com.vehiclecare360.audit.AuditService;
import com.vehiclecare360.branch.Branch;
import com.vehiclecare360.branch.BranchRepository;
import com.vehiclecare360.common.exception.BusinessException;
import com.vehiclecare360.common.exception.ResourceNotFoundException;
import com.vehiclecare360.common.tenant.TenantContext;
import com.vehiclecare360.customer.Customer;
import com.vehiclecare360.customer.CustomerRepository;
import com.vehiclecare360.jobcard.JobCard;
import com.vehiclecare360.jobcard.JobCardRepository;
import com.vehiclecare360.organization.Organization;
import com.vehiclecare360.organization.OrganizationRepository;
import com.vehiclecare360.payment.Payment;
import com.vehiclecare360.payment.PaymentRepository;
import com.vehiclecare360.repair.JobCardLabour;
import com.vehiclecare360.repair.JobCardLabourRepository;
import com.vehiclecare360.repair.JobCardPart;
import com.vehiclecare360.repair.JobCardPartRepository;
import com.vehiclecare360.vehicle.Vehicle;
import com.vehiclecare360.vehicle.VehicleRepository;
import com.vehiclecare360.washmanagement.WashBooking;
import com.vehiclecare360.washmanagement.WashBookingRepository;
import com.vehiclecare360.washmanagement.WashServiceItem;
import com.vehiclecare360.washmanagement.WashServiceItemRepository;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Instant;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

@Service
public class BillingService {
    private final EstimateRepository estimateRepo;
    private final InvoiceRepository invoiceRepo;
    private final CreditNoteRepository creditNoteRepo;
    private final PaymentRepository paymentRepo;
    private final OrganizationRepository orgRepo;
    private final BranchRepository branchRepo;
    private final CustomerRepository customerRepo;
    private final VehicleRepository vehicleRepo;
    private final JobCardRepository jobCardRepo;
    private final JobCardPartRepository jobCardPartRepo;
    private final JobCardLabourRepository jobCardLabourRepo;
    private final WashBookingRepository washBookingRepo;
    private final WashServiceItemRepository washServiceRepo;
    private final AuditService auditService;

    public BillingService(
            EstimateRepository estimateRepo,
            InvoiceRepository invoiceRepo,
            CreditNoteRepository creditNoteRepo,
            PaymentRepository paymentRepo,
            OrganizationRepository orgRepo,
            BranchRepository branchRepo,
            CustomerRepository customerRepo,
            VehicleRepository vehicleRepo,
            JobCardRepository jobCardRepo,
            JobCardPartRepository jobCardPartRepo,
            JobCardLabourRepository jobCardLabourRepo,
            WashBookingRepository washBookingRepo,
            WashServiceItemRepository washServiceRepo,
            AuditService auditService
    ) {
        this.estimateRepo = estimateRepo;
        this.invoiceRepo = invoiceRepo;
        this.creditNoteRepo = creditNoteRepo;
        this.paymentRepo = paymentRepo;
        this.orgRepo = orgRepo;
        this.branchRepo = branchRepo;
        this.customerRepo = customerRepo;
        this.vehicleRepo = vehicleRepo;
        this.jobCardRepo = jobCardRepo;
        this.jobCardPartRepo = jobCardPartRepo;
        this.jobCardLabourRepo = jobCardLabourRepo;
        this.washBookingRepo = washBookingRepo;
        this.washServiceRepo = washServiceRepo;
        this.auditService = auditService;
    }

    @Transactional
    public EstimateDto createEstimate(CreateEstimateRequest req) {
        UUID orgId = TenantContext.getOrganizationId();
        UUID branchId = TenantContext.getBranchId();

        UUID customerId = req.customerId();
        UUID vehicleId = req.vehicleId();
        List<LineInput> inputs = req.items() != null ? req.items() : List.of();

        if (req.jobCardId() != null) {
            JobCard jc = jobCardRepo.findByIdAndOrganizationId(req.jobCardId(), orgId)
                    .orElseThrow(() -> new ResourceNotFoundException("Job card not found"));
            customerId = jc.getCustomerId();
            vehicleId = jc.getVehicleId();
            if (inputs.isEmpty()) {
                inputs = extractFromJobCard(jc.getId());
            }
        } else if (customerId == null || vehicleId == null) {
            throw new BusinessException("CUSTOMER_VEHICLE_REQUIRED", "Customer and vehicle are required for standalone estimate");
        }
        if (inputs.isEmpty()) {
            throw new BusinessException("ITEMS_REQUIRED", "Estimate must contain at least one line item");
        }

        long seq = estimateRepo.countByOrganizationId(orgId) + 1;
        Estimate est = new Estimate();
        est.setOrganizationId(orgId);
        est.setBranchId(branchId);
        est.setJobCardId(req.jobCardId());
        est.setCustomerId(customerId);
        est.setVehicleId(vehicleId);
        est.setEstimateNumber(String.format("EST-%s-%04d", currentFinancialYear(), seq));
        est.setStatus("SENT");
        est.setValidUntil(req.validUntil() != null ? req.validUntil() : LocalDate.now().plusDays(7));
        est.setNotes(req.notes());
        est.setCreatedBy(TenantContext.getUserId());

        BigDecimal subtotal = BigDecimal.ZERO;
        BigDecimal totalDiscount = BigDecimal.ZERO;
        BigDecimal totalTax = BigDecimal.ZERO;
        BigDecimal grandTotal = BigDecimal.ZERO;

        for (LineInput in : inputs) {
            var calc = GstCalculator.computeLine(in.quantity(), in.unitPrice(), in.discountAmount(), BigDecimal.ZERO, true, false);
            EstimateItem ei = new EstimateItem();
            ei.setEstimate(est);
            ei.setItemType(in.itemType() != null ? in.itemType().toUpperCase() : "SERVICE");
            ei.setReferenceId(in.referenceId());
            ei.setDescription(in.description());
            ei.setQuantity(in.quantity() != null ? in.quantity() : BigDecimal.ONE);
            ei.setUnitPrice(in.unitPrice());
            ei.setDiscountAmount(calc.discount());
            ei.setTaxRate(calc.effectiveRate());
            BigDecimal lineTax = calc.cgst().add(calc.sgst()).add(calc.igst());
            ei.setTaxAmount(lineTax);
            ei.setLineTotal(calc.lineTotal());
            est.getItems().add(ei);

            subtotal = subtotal.add(calc.gross());
            totalDiscount = totalDiscount.add(calc.discount());
            totalTax = totalTax.add(lineTax);
            grandTotal = grandTotal.add(calc.lineTotal());
        }

        est.setSubtotal(subtotal.setScale(2, RoundingMode.HALF_UP));
        est.setDiscountAmount(totalDiscount.setScale(2, RoundingMode.HALF_UP));
        est.setTaxAmount(totalTax.setScale(2, RoundingMode.HALF_UP));
        est.setGrandTotal(grandTotal.setScale(2, RoundingMode.HALF_UP));
        est = estimateRepo.save(est);

        if (req.jobCardId() != null) {
            JobCard jc = jobCardRepo.findByIdAndOrganizationId(req.jobCardId(), orgId).orElseThrow();
            jc.setEstimateAmount(est.getGrandTotal());
            jobCardRepo.save(jc);
        }

        auditService.log("ESTIMATE_CREATED", "ESTIMATE", est.getId().toString(),
                "Created estimate " + est.getEstimateNumber() + " total=" + est.getGrandTotal());
        return toEstimateDto(est);
    }

    @Transactional
    public EstimateDto updateEstimateStatus(UUID id, String status) {
        UUID orgId = TenantContext.getOrganizationId();
        Estimate est = estimateRepo.findByIdAndOrganizationId(id, orgId)
                .orElseThrow(() -> new ResourceNotFoundException("Estimate not found"));
        est.setStatus(status.trim().toUpperCase());
        est = estimateRepo.save(est);
        if ("APPROVED".equals(est.getStatus()) && est.getJobCardId() != null) {
            JobCard jc = jobCardRepo.findByIdAndOrganizationId(est.getJobCardId(), orgId).orElse(null);
            if (jc != null) {
                jc.setApprovalStatus("APPROVED");
                jc.setApprovedAt(Instant.now());
                jobCardRepo.save(jc);
            }
        }
        return toEstimateDto(est);
    }

    @Transactional
    public InvoiceDetailDto createInvoice(CreateInvoiceRequest req) {
        UUID orgId = TenantContext.getOrganizationId();
        UUID branchId = TenantContext.getBranchId();
        Organization org = orgRepo.findById(orgId).orElseThrow();
        Branch branch = branchRepo.findByIdAndOrganizationId(branchId, orgId).orElseThrow();

        UUID customerId = req.customerId();
        UUID vehicleId = req.vehicleId();
        UUID jobCardId = req.jobCardId();
        List<LineInput> inputs = req.items() != null ? new ArrayList<>(req.items()) : new ArrayList<>();

        if (req.estimateId() != null) {
            Estimate est = estimateRepo.findByIdAndOrganizationId(req.estimateId(), orgId)
                    .orElseThrow(() -> new ResourceNotFoundException("Estimate not found"));
            customerId = est.getCustomerId();
            vehicleId = est.getVehicleId();
            if (jobCardId == null) {
                jobCardId = est.getJobCardId();
            }
            if (inputs.isEmpty()) {
                for (EstimateItem ei : est.getItems()) {
                    inputs.add(new LineInput(ei.getItemType(), ei.getReferenceId(), null,
                            ei.getDescription(), ei.getQuantity(), ei.getUnitPrice(), ei.getDiscountAmount(), ei.getTaxRate()));
                }
            }
            est.setStatus("CONVERTED");
            estimateRepo.save(est);
        } else if (req.jobCardId() != null) {
            JobCard jc = jobCardRepo.findByIdAndOrganizationId(req.jobCardId(), orgId)
                    .orElseThrow(() -> new ResourceNotFoundException("Job card not found"));
            customerId = jc.getCustomerId();
            vehicleId = jc.getVehicleId();
            if (inputs.isEmpty()) {
                inputs.addAll(extractFromJobCard(jc.getId()));
            }
        } else if (req.washBookingId() != null) {
            WashBooking wb = washBookingRepo.findByIdAndOrganizationId(req.washBookingId(), orgId)
                    .orElseThrow(() -> new ResourceNotFoundException("Wash booking not found"));
            if (wb.getInvoiceId() != null) {
                throw new BusinessException("ALREADY_INVOICED", "Wash booking already has an invoice", HttpStatus.CONFLICT);
            }
            customerId = wb.getCustomerId();
            vehicleId = wb.getVehicleId();
            if (inputs.isEmpty()) {
                String svcName = washServiceRepo.findById(wb.getWashServiceId()).map(WashServiceItem::getName).orElse("Water Wash");
                inputs.add(new LineInput("WASH", wb.getId(), null,
                        svcName + " (" + Vehicle.formatRegNo(wb.getVehicleRegSnapshot()) + ")",
                        BigDecimal.ONE, wb.getPrice(), BigDecimal.ZERO, BigDecimal.ZERO));
            }
        }

        if (inputs.isEmpty()) {
            throw new BusinessException("ITEMS_REQUIRED", "Invoice must contain at least one line item");
        }

        // No automatic GST applied — default to non-GST customer bill
        String invoiceType = req.invoiceType() != null && !req.invoiceType().isBlank()
                ? req.invoiceType().toUpperCase() : "NON_GST_BILL";
        boolean nonGst = true;
        String branchState = branch.getState();
        String placeOfSupply = req.placeOfSupplyState() != null && !req.placeOfSupplyState().isBlank()
                ? req.placeOfSupplyState().trim()
                : branchState;
        boolean interState = false;

        String fy = currentFinancialYear();
        long seq = invoiceRepo.countByOrganizationId(orgId) + 1;
        String invNumber = String.format("%s-%s-%04d", org.getInvoicePrefix(), fy, seq);

        Invoice inv = new Invoice();
        inv.setOrganizationId(orgId);
        inv.setBranchId(branchId);
        inv.setCustomerId(customerId);
        inv.setVehicleId(vehicleId);
        inv.setJobCardId(jobCardId);
        inv.setWashBookingId(req.washBookingId());
        inv.setEstimateId(req.estimateId());
        inv.setInvoiceNumber(invNumber);
        inv.setInvoiceType(invoiceType);
        inv.setSupplyType(interState ? "INTER_STATE" : "INTRA_STATE");
        inv.setFinancialYear(fy);
        inv.setPlaceOfSupplyState(placeOfSupply);
        inv.setInvoiceDate(LocalDate.now());
        inv.setDueDate(req.dueDate() != null ? req.dueDate() : LocalDate.now());
        inv.setPaymentTerms(req.paymentTerms() != null ? req.paymentTerms() : "Due on Receipt");
        inv.setNotes(req.notes());
        inv.setIssuedBy(TenantContext.getUserId());

        BigDecimal subtotal = BigDecimal.ZERO;
        BigDecimal totalDisc = BigDecimal.ZERO;
        BigDecimal totalTaxable = BigDecimal.ZERO;
        BigDecimal totalCgst = BigDecimal.ZERO;
        BigDecimal totalSgst = BigDecimal.ZERO;
        BigDecimal totalIgst = BigDecimal.ZERO;
        BigDecimal grandTotal = BigDecimal.ZERO;

        for (LineInput in : inputs) {
            var calc = GstCalculator.computeLine(in.quantity(), in.unitPrice(), in.discountAmount(), in.taxRate(), nonGst, interState);
            InvoiceItem item = new InvoiceItem();
            item.setInvoice(inv);
            item.setItemType(in.itemType() != null ? in.itemType().toUpperCase() : "SERVICE");
            item.setReferenceId(in.referenceId());
            item.setHsnSacCode(in.hsnSacCode());
            item.setDescription(in.description());
            item.setQuantity(in.quantity() != null ? in.quantity() : BigDecimal.ONE);
            item.setUnitPrice(in.unitPrice());
            item.setDiscountAmount(calc.discount());
            item.setTaxableAmount(calc.taxable());
            item.setTaxRate(calc.effectiveRate());
            item.setCgstAmount(calc.cgst());
            item.setSgstAmount(calc.sgst());
            item.setIgstAmount(calc.igst());
            item.setLineTotal(calc.lineTotal());
            inv.getItems().add(item);

            subtotal = subtotal.add(calc.gross());
            totalDisc = totalDisc.add(calc.discount());
            totalTaxable = totalTaxable.add(calc.taxable());
            totalCgst = totalCgst.add(calc.cgst());
            totalSgst = totalSgst.add(calc.sgst());
            totalIgst = totalIgst.add(calc.igst());
            grandTotal = grandTotal.add(calc.lineTotal());
        }

        inv.setSubtotal(subtotal.setScale(2, RoundingMode.HALF_UP));
        inv.setDiscountAmount(totalDisc.setScale(2, RoundingMode.HALF_UP));
        inv.setTaxableAmount(totalTaxable.setScale(2, RoundingMode.HALF_UP));
        inv.setCgstAmount(totalCgst.setScale(2, RoundingMode.HALF_UP));
        inv.setSgstAmount(totalSgst.setScale(2, RoundingMode.HALF_UP));
        inv.setIgstAmount(totalIgst.setScale(2, RoundingMode.HALF_UP));
        inv.setGrandTotal(grandTotal.setScale(2, RoundingMode.HALF_UP));
        inv.setPaidAmount(BigDecimal.ZERO.setScale(2, RoundingMode.HALF_UP));
        inv.setBalanceDue(inv.getGrandTotal());
        inv.setStatus(inv.getGrandTotal().compareTo(BigDecimal.ZERO) == 0 ? "PAID" : "ISSUED");
        inv = invoiceRepo.save(inv);

        if (req.washBookingId() != null) {
            WashBooking wb = washBookingRepo.findByIdAndOrganizationId(req.washBookingId(), orgId).orElseThrow();
            wb.setInvoiceId(inv.getId());
            washBookingRepo.save(wb);
        }

        auditService.log("INVOICE_ISSUED", "INVOICE", inv.getId().toString(),
                "Issued invoice " + inv.getInvoiceNumber() + " total=" + inv.getGrandTotal());
        return toInvoiceDetail(inv);
    }

    @Transactional
    public InvoiceDetailDto cancelInvoice(UUID id, String reason) {
        UUID orgId = TenantContext.getOrganizationId();
        Invoice inv = invoiceRepo.findByIdAndOrganizationId(id, orgId)
                .orElseThrow(() -> new ResourceNotFoundException("Invoice not found"));
        if ("CANCELLED".equals(inv.getStatus())) {
            throw new BusinessException("ALREADY_CANCELLED", "Invoice is already cancelled");
        }
        if (inv.getPaidAmount().compareTo(BigDecimal.ZERO) > 0) {
            throw new BusinessException("HAS_PAYMENTS", "Cannot cancel an invoice with recorded payments; issue a credit note or refund first.", HttpStatus.CONFLICT);
        }
        inv.setStatus("CANCELLED");
        inv.setCancelledReason(reason);
        inv.setCancelledBy(TenantContext.getUserId());
        inv.setCancelledAt(Instant.now());
        inv.setBalanceDue(BigDecimal.ZERO.setScale(2, RoundingMode.HALF_UP));
        inv = invoiceRepo.save(inv);
        auditService.log("INVOICE_CANCELLED", "INVOICE", inv.getId().toString(),
                "Cancelled invoice " + inv.getInvoiceNumber() + " reason=" + reason);
        return toInvoiceDetail(inv);
    }

    @Transactional
    public CreditNote issueCreditNote(UUID invoiceId, BigDecimal amount, BigDecimal taxAmount, String reason) {
        UUID orgId = TenantContext.getOrganizationId();
        Invoice inv = invoiceRepo.findByIdAndOrganizationId(invoiceId, orgId)
                .orElseThrow(() -> new ResourceNotFoundException("Invoice not found"));
        if ("CANCELLED".equals(inv.getStatus())) {
            throw new BusinessException("INVOICE_CANCELLED", "Cannot issue credit note on cancelled invoice");
        }
        BigDecimal tax = taxAmount != null ? taxAmount : BigDecimal.ZERO;
        BigDecimal total = amount.add(tax).setScale(2, RoundingMode.HALF_UP);
        long seq = creditNoteRepo.countByOrganizationId(orgId) + 1;

        CreditNote cn = new CreditNote();
        cn.setOrganizationId(orgId);
        cn.setBranchId(inv.getBranchId());
        cn.setInvoiceId(inv.getId());
        cn.setCreditNoteNumber(String.format("CN-%s-%04d", currentFinancialYear(), seq));
        cn.setReason(reason);
        cn.setAmount(amount.setScale(2, RoundingMode.HALF_UP));
        cn.setTaxAmount(tax.setScale(2, RoundingMode.HALF_UP));
        cn.setTotalAmount(total);
        cn.setIssuedBy(TenantContext.getUserId());
        cn = creditNoteRepo.save(cn);

        BigDecimal nextBalance = inv.getBalanceDue().subtract(total).max(BigDecimal.ZERO).setScale(2, RoundingMode.HALF_UP);
        inv.setBalanceDue(nextBalance);
        if (nextBalance.compareTo(BigDecimal.ZERO) == 0 && inv.getPaidAmount().compareTo(BigDecimal.ZERO) > 0) {
            inv.setStatus("PAID");
        }
        invoiceRepo.save(inv);
        auditService.log("CREDIT_NOTE_ISSUED", "CREDIT_NOTE", cn.getId().toString(),
                "Issued credit note " + cn.getCreditNoteNumber() + " for " + inv.getInvoiceNumber());
        return cn;
    }

    @Transactional
    public Payment recordPayment(UUID invoiceId, RecordPaymentRequest req, String headerIdempotencyKey) {
        UUID orgId = TenantContext.getOrganizationId();
        String idemKey = headerIdempotencyKey != null && !headerIdempotencyKey.isBlank()
                ? headerIdempotencyKey.trim()
                : req.idempotencyKey();

        if (idemKey != null && !idemKey.isBlank()) {
            var existing = paymentRepo.findByOrganizationIdAndIdempotencyKey(orgId, idemKey);
            if (existing.isPresent()) {
                return existing.get();
            }
        }

        Invoice inv = invoiceRepo.findByIdAndOrganizationId(invoiceId, orgId)
                .orElseThrow(() -> new ResourceNotFoundException("Invoice not found"));
        if ("CANCELLED".equals(inv.getStatus())) {
            throw new BusinessException("INVOICE_CANCELLED", "Cannot record payment on a cancelled invoice");
        }

        String pType = req.paymentType() != null ? req.paymentType().toUpperCase() : "PAYMENT";
        BigDecimal amt = req.amount().setScale(2, RoundingMode.HALF_UP);
        if (amt.compareTo(BigDecimal.ZERO) <= 0) {
            throw new BusinessException("INVALID_AMOUNT", "Payment amount must be positive");
        }

        if ("REFUND".equals(pType)) {
            if (amt.compareTo(inv.getPaidAmount()) > 0) {
                throw new BusinessException("REFUND_EXCEEDS_PAID", "Refund exceeds paid amount");
            }
            inv.setPaidAmount(inv.getPaidAmount().subtract(amt).setScale(2, RoundingMode.HALF_UP));
            inv.setBalanceDue(inv.getGrandTotal().subtract(inv.getPaidAmount()).max(BigDecimal.ZERO).setScale(2, RoundingMode.HALF_UP));
        } else {
            if (amt.compareTo(inv.getBalanceDue()) > 0) {
                throw new BusinessException("OVERPAYMENT",
                        "Payment amount (" + amt + ") exceeds balance due (" + inv.getBalanceDue() + ")",
                        HttpStatus.BAD_REQUEST);
            }
            inv.setPaidAmount(inv.getPaidAmount().add(amt).setScale(2, RoundingMode.HALF_UP));
            inv.setBalanceDue(inv.getGrandTotal().subtract(inv.getPaidAmount()).max(BigDecimal.ZERO).setScale(2, RoundingMode.HALF_UP));
        }

        if (inv.getBalanceDue().compareTo(BigDecimal.ZERO) == 0) {
            inv.setStatus("PAID");
        } else if (inv.getPaidAmount().compareTo(BigDecimal.ZERO) > 0) {
            inv.setStatus("PARTIALLY_PAID");
        } else {
            inv.setStatus("ISSUED");
        }
        invoiceRepo.save(inv);

        long seq = paymentRepo.countByOrganizationId(orgId) + 1;
        Payment p = new Payment();
        p.setOrganizationId(orgId);
        p.setBranchId(inv.getBranchId());
        p.setInvoiceId(inv.getId());
        p.setCustomerId(inv.getCustomerId());
        p.setPaymentNumber(String.format("PAY-%s-%04d", currentFinancialYear(), seq));
        p.setIdempotencyKey(idemKey);
        p.setPaymentType(pType);
        p.setPaymentMethod(req.paymentMethod().toUpperCase());
        p.setAmount(amt);
        p.setReferenceNumber(req.referenceNumber());
        p.setNotes(req.notes());
        p.setRecordedBy(TenantContext.getUserId());
        p = paymentRepo.save(p);

        auditService.log("PAYMENT_RECORDED", "PAYMENT", p.getId().toString(),
                p.getPaymentNumber() + " (" + p.getPaymentType() + " " + p.getPaymentMethod() + ") " + amt + " on " + inv.getInvoiceNumber());
        return p;
    }

    @Transactional(readOnly = true)
    public List<EstimateDto> listEstimates() {
        return estimateRepo.findByOrganizationIdAndBranchIdOrderByCreatedAtDesc(
                TenantContext.getOrganizationId(), TenantContext.getBranchId())
                .stream().map(this::toEstimateDto).toList();
    }

    @Transactional(readOnly = true)
    public EstimateDto getEstimate(UUID id) {
        Estimate est = estimateRepo.findByIdAndOrganizationId(id, TenantContext.getOrganizationId())
                .orElseThrow(() -> new ResourceNotFoundException("Estimate not found"));
        return toEstimateDto(est);
    }

    @Transactional(readOnly = true)
    public List<InvoiceDetailDto> listInvoices() {
        return invoiceRepo.findByOrganizationIdAndBranchIdOrderByCreatedAtDesc(
                TenantContext.getOrganizationId(), TenantContext.getBranchId())
                .stream().map(this::toInvoiceDetail).toList();
    }

    @Transactional(readOnly = true)
    public InvoiceDetailDto getInvoice(UUID id) {
        Invoice inv = invoiceRepo.findByIdAndOrganizationId(id, TenantContext.getOrganizationId())
                .orElseThrow(() -> new ResourceNotFoundException("Invoice not found"));
        return toInvoiceDetail(inv);
    }

    private List<LineInput> extractFromJobCard(UUID jobCardId) {
        List<LineInput> lines = new ArrayList<>();
        for (JobCardPart p : jobCardPartRepo.findByJobCardIdOrderByIssuedAtAsc(jobCardId)) {
            lines.add(new LineInput("PART", p.getSparePartId(), null, p.getPartNameSnapshot(),
                    p.getQuantity(), p.getUnitPrice(), BigDecimal.ZERO, BigDecimal.ZERO));
        }
        for (JobCardLabour l : jobCardLabourRepo.findByJobCardIdOrderByCreatedAtAsc(jobCardId)) {
            String type = l.getWorkCategory() != null ? l.getWorkCategory().toUpperCase() : "LABOUR";
            lines.add(new LineInput(type, l.getServiceId(), null, l.getDescription(),
                    l.getHours(), l.getUnitPrice(), BigDecimal.ZERO, BigDecimal.ZERO));
        }
        return lines;
    }

    private String currentFinancialYear() {
        LocalDate now = LocalDate.now();
        int year = now.getMonthValue() >= 4 ? now.getYear() : now.getYear() - 1;
        return year + "-" + String.format("%02d", (year + 1) % 100);
    }

    private EstimateDto toEstimateDto(Estimate e) {
        Customer c = e.getCustomerId() != null ? customerRepo.findById(e.getCustomerId()).orElse(null) : null;
        Vehicle v = e.getVehicleId() != null ? vehicleRepo.findById(e.getVehicleId()).orElse(null) : null;
        JobCard jc = e.getJobCardId() != null ? jobCardRepo.findById(e.getJobCardId()).orElse(null) : null;
        String customerName = c != null ? c.getFullName() : (jc != null && jc.getCustomerNameSnapshot() != null ? jc.getCustomerNameSnapshot() : "Walk-in Customer");
        String customerMobile = c != null ? c.getPrimaryMobile() : (jc != null && jc.getCustomerMobileSnapshot() != null ? jc.getCustomerMobileSnapshot() : "");
        String regNo = v != null ? (v.getRegistrationNumber() != null ? Vehicle.formatRegNo(v.getRegistrationNumber()) : "Unregistered")
                : (jc != null && jc.getVehicleRegistrationSnapshot() != null ? Vehicle.formatRegNo(jc.getVehicleRegistrationSnapshot()) : "Unregistered");
        return new EstimateDto(
                e.getId(), e.getEstimateNumber(), e.getJobCardId(), e.getCustomerId(),
                customerName, customerMobile,
                e.getVehicleId(), regNo,
                e.getStatus(), e.getSubtotal(), e.getDiscountAmount(), e.getTaxAmount(), e.getGrandTotal(),
                e.getValidUntil(), e.getNotes(), e.getItems(), e.getCreatedAt()
        );
    }

    private InvoiceDetailDto toInvoiceDetail(Invoice i) {
        Customer c = i.getCustomerId() != null ? customerRepo.findById(i.getCustomerId()).orElse(null) : null;
        Vehicle v = i.getVehicleId() != null ? vehicleRepo.findById(i.getVehicleId()).orElse(null) : null;
        JobCard jc = i.getJobCardId() != null ? jobCardRepo.findById(i.getJobCardId()).orElse(null) : null;
        if (jc == null && i.getEstimateId() != null) {
            Estimate est = estimateRepo.findById(i.getEstimateId()).orElse(null);
            if (est != null && est.getJobCardId() != null) {
                jc = jobCardRepo.findById(est.getJobCardId()).orElse(null);
            }
        }
        String customerName = c != null ? c.getFullName() : (jc != null && jc.getCustomerNameSnapshot() != null ? jc.getCustomerNameSnapshot() : "Walk-in Customer");
        String customerMobile = c != null ? c.getPrimaryMobile() : (jc != null && jc.getCustomerMobileSnapshot() != null ? jc.getCustomerMobileSnapshot() : "");
        String regNo = v != null ? (v.getRegistrationNumber() != null ? Vehicle.formatRegNo(v.getRegistrationNumber()) : "Unregistered")
                : (jc != null && jc.getVehicleRegistrationSnapshot() != null ? Vehicle.formatRegNo(jc.getVehicleRegistrationSnapshot()) : "");
        List<Payment> payments = paymentRepo.findByInvoiceIdOrderByPaymentDateDesc(i.getId());
        List<CreditNote> creditNotes = creditNoteRepo.findByInvoiceIdOrderByIssuedAtDesc(i.getId());
        return new InvoiceDetailDto(
                i.getId(), i.getInvoiceNumber(), i.getInvoiceType(), i.getSupplyType(), i.getFinancialYear(),
                i.getPlaceOfSupplyState(), i.getInvoiceDate(), i.getDueDate(), i.getStatus(),
                i.getCustomerId(), customerName, customerMobile,
                i.getVehicleId(), regNo,
                i.getJobCardId(), i.getWashBookingId(), i.getEstimateId(),
                i.getSubtotal(), i.getDiscountAmount(), i.getTaxableAmount(),
                i.getCgstAmount(), i.getSgstAmount(), i.getIgstAmount(),
                i.getGrandTotal(), i.getPaidAmount(), i.getBalanceDue(),
                i.getPaymentTerms(), i.getNotes(), i.getCancelledReason(),
                i.getItems(), payments, creditNotes, i.getCreatedAt()
        );
    }

    public record LineInput(String itemType, UUID referenceId, String hsnSacCode, String description,
                            BigDecimal quantity, BigDecimal unitPrice, BigDecimal discountAmount, BigDecimal taxRate) {}
    public record CreateEstimateRequest(UUID jobCardId, UUID customerId, UUID vehicleId, LocalDate validUntil,
                                        String notes, List<LineInput> items) {}
    public record CreateInvoiceRequest(UUID jobCardId, UUID washBookingId, UUID estimateId, UUID customerId, UUID vehicleId,
                                       String invoiceType, String supplyType, String placeOfSupplyState,
                                       LocalDate dueDate, String paymentTerms, String notes, List<LineInput> items) {}
    public record RecordPaymentRequest(String paymentType, String paymentMethod, BigDecimal amount,
                                       String referenceNumber, String notes, String idempotencyKey) {}

    public record EstimateDto(
            UUID id, String estimateNumber, UUID jobCardId, UUID customerId, String customerName, String customerMobile,
            UUID vehicleId, String registrationNumber, String status, BigDecimal subtotal, BigDecimal discountAmount,
            BigDecimal taxAmount, BigDecimal grandTotal, LocalDate validUntil, String notes,
            List<EstimateItem> items, Instant createdAt
    ) {}

    public record InvoiceDetailDto(
            UUID id, String invoiceNumber, String invoiceType, String supplyType, String financialYear,
            String placeOfSupplyState, LocalDate invoiceDate, LocalDate dueDate, String status,
            UUID customerId, String customerName, String customerMobile,
            UUID vehicleId, String registrationNumber,
            UUID jobCardId, UUID washBookingId, UUID estimateId,
            BigDecimal subtotal, BigDecimal discountAmount, BigDecimal taxableAmount,
            BigDecimal cgstAmount, BigDecimal sgstAmount, BigDecimal igstAmount,
            BigDecimal grandTotal, BigDecimal paidAmount, BigDecimal balanceDue,
            String paymentTerms, String notes, String cancelledReason,
            List<InvoiceItem> items, List<Payment> payments, List<CreditNote> creditNotes, Instant createdAt
    ) {}
}
