package com.vehiclecare360.billing;

import com.vehiclecare360.common.api.ApiResponse;
import com.vehiclecare360.common.exception.ResourceNotFoundException;
import com.vehiclecare360.common.tenant.TenantContext;
import com.vehiclecare360.payment.Payment;
import com.vehiclecare360.payment.PaymentRepository;
import jakarta.validation.Valid;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import java.math.BigDecimal;
import java.util.List;
import java.util.UUID;

@RestController
@RequestMapping("/api/v1")
public class BillingController {
    private final BillingService billingService;
    private final BillingPdfService pdfService;
    private final PaymentRepository paymentRepo;
    private final InvoiceRepository invoiceRepo;

    public BillingController(
            BillingService billingService,
            BillingPdfService pdfService,
            PaymentRepository paymentRepo,
            InvoiceRepository invoiceRepo
    ) {
        this.billingService = billingService;
        this.pdfService = pdfService;
        this.paymentRepo = paymentRepo;
        this.invoiceRepo = invoiceRepo;
    }

    @GetMapping("/estimates")
    @PreAuthorize("hasAuthority('ESTIMATE_MANAGE')")
    public ApiResponse<List<BillingService.EstimateDto>> listEstimates() {
        return ApiResponse.ok(billingService.listEstimates());
    }

    @PostMapping("/estimates")
    @PreAuthorize("hasAuthority('ESTIMATE_MANAGE')")
    public ApiResponse<BillingService.EstimateDto> createEstimate(@Valid @RequestBody BillingService.CreateEstimateRequest req) {
        return ApiResponse.ok(billingService.createEstimate(req));
    }

    @GetMapping("/estimates/{id}")
    @PreAuthorize("hasAuthority('ESTIMATE_MANAGE')")
    public ApiResponse<BillingService.EstimateDto> getEstimate(@PathVariable UUID id) {
        return ApiResponse.ok(billingService.getEstimate(id));
    }

    @PatchMapping("/estimates/{id}/status")
    @PreAuthorize("hasAuthority('ESTIMATE_MANAGE')")
    public ApiResponse<BillingService.EstimateDto> updateEstimateStatus(@PathVariable UUID id, @Valid @RequestBody StatusReq req) {
        return ApiResponse.ok(billingService.updateEstimateStatus(id, req.status()));
    }

    @GetMapping("/estimates/{id}/pdf")
    @PreAuthorize("hasAuthority('ESTIMATE_MANAGE')")
    public ResponseEntity<byte[]> estimatePdf(@PathVariable UUID id) {
        var est = billingService.getEstimate(id);
        return ResponseEntity.ok()
                .header(HttpHeaders.CONTENT_DISPOSITION, "inline; filename=\"" + est.estimateNumber() + ".pdf\"")
                .contentType(MediaType.APPLICATION_PDF)
                .body(pdfService.renderEstimatePdf(est));
    }

    @GetMapping("/invoices")
    @PreAuthorize("hasAuthority('INVOICE_READ')")
    public ApiResponse<List<BillingService.InvoiceDetailDto>> listInvoices() {
        return ApiResponse.ok(billingService.listInvoices());
    }

    @PostMapping("/invoices")
    @PreAuthorize("hasAuthority('INVOICE_ISSUE')")
    public ApiResponse<BillingService.InvoiceDetailDto> createInvoice(@Valid @RequestBody BillingService.CreateInvoiceRequest req) {
        return ApiResponse.ok(billingService.createInvoice(req));
    }

    @GetMapping("/invoices/{id}")
    @PreAuthorize("hasAuthority('INVOICE_READ')")
    public ApiResponse<BillingService.InvoiceDetailDto> getInvoice(@PathVariable UUID id) {
        return ApiResponse.ok(billingService.getInvoice(id));
    }

    @PostMapping("/invoices/{id}/cancel")
    @PreAuthorize("hasAuthority('INVOICE_ISSUE')")
    public ApiResponse<BillingService.InvoiceDetailDto> cancelInvoice(@PathVariable UUID id, @Valid @RequestBody CancelReq req) {
        return ApiResponse.ok(billingService.cancelInvoice(id, req.reason()));
    }

    @PostMapping("/invoices/{id}/credit-notes")
    @PreAuthorize("hasAuthority('INVOICE_ISSUE')")
    public ApiResponse<CreditNote> issueCreditNote(@PathVariable UUID id, @Valid @RequestBody CreditNoteReq req) {
        return ApiResponse.ok(billingService.issueCreditNote(id, req.amount(), req.taxAmount(), req.reason()));
    }

    @GetMapping("/invoices/{id}/pdf")
    @PreAuthorize("hasAuthority('INVOICE_READ')")
    public ResponseEntity<byte[]> invoicePdf(@PathVariable UUID id) {
        var inv = billingService.getInvoice(id);
        return ResponseEntity.ok()
                .header(HttpHeaders.CONTENT_DISPOSITION, "inline; filename=\"" + inv.invoiceNumber() + ".pdf\"")
                .contentType(MediaType.APPLICATION_PDF)
                .body(pdfService.renderInvoicePdf(inv));
    }

    @PostMapping("/invoices/{id}/payments")
    @PreAuthorize("hasAuthority('PAYMENT_RECORD')")
    public ApiResponse<Payment> recordPayment(
            @PathVariable UUID id,
            @RequestHeader(value = "Idempotency-Key", required = false) String idempotencyKey,
            @Valid @RequestBody BillingService.RecordPaymentRequest req
    ) {
        return ApiResponse.ok(billingService.recordPayment(id, req, idempotencyKey));
    }

    @GetMapping("/payments/{id}/receipt-pdf")
    @PreAuthorize("hasAnyAuthority('INVOICE_READ','PAYMENT_RECORD')")
    public ResponseEntity<byte[]> receiptPdf(@PathVariable UUID id) {
        UUID orgId = TenantContext.getOrganizationId();
        Payment p = paymentRepo.findByIdAndOrganizationId(id, orgId)
                .orElseThrow(() -> new ResourceNotFoundException("Payment not found"));
        Invoice inv = invoiceRepo.findByIdAndOrganizationId(p.getInvoiceId(), orgId)
                .orElseThrow(() -> new ResourceNotFoundException("Invoice not found"));
        return ResponseEntity.ok()
                .header(HttpHeaders.CONTENT_DISPOSITION, "inline; filename=\"" + p.getPaymentNumber() + ".pdf\"")
                .contentType(MediaType.APPLICATION_PDF)
                .body(pdfService.renderReceiptPdf(p, inv));
    }

    public record StatusReq(@NotBlank String status) {}
    public record CancelReq(@NotBlank String reason) {}
    public record CreditNoteReq(@NotNull @DecimalMin("0.01") BigDecimal amount, BigDecimal taxAmount, @NotBlank String reason) {}
}
