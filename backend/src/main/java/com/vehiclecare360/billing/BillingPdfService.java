package com.vehiclecare360.billing;

import com.lowagie.text.*;
import com.lowagie.text.pdf.PdfPCell;
import com.lowagie.text.pdf.PdfPTable;
import com.lowagie.text.pdf.PdfWriter;
import com.vehiclecare360.common.tenant.TenantContext;
import com.vehiclecare360.organization.Organization;
import com.vehiclecare360.organization.OrganizationRepository;
import com.vehiclecare360.payment.Payment;
import org.springframework.stereotype.Service;

import java.awt.Color;
import java.io.ByteArrayOutputStream;
import java.math.BigDecimal;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;

@Service
public class BillingPdfService {
    private final OrganizationRepository orgRepo;

    public BillingPdfService(OrganizationRepository orgRepo) {
        this.orgRepo = orgRepo;
    }

    public byte[] renderInvoicePdf(BillingService.InvoiceDetailDto inv) {
        Organization org = orgRepo.findById(TenantContext.getOrganizationId()).orElse(null);
        try (ByteArrayOutputStream out = new ByteArrayOutputStream()) {
            Document doc = new Document(PageSize.A4, 36, 36, 36, 36);
            PdfWriter.getInstance(doc, out);
            doc.open();

            Font titleFont = FontFactory.getFont(FontFactory.HELVETICA_BOLD, 16, new Color(15, 41, 66));
            Font h2Font = FontFactory.getFont(FontFactory.HELVETICA_BOLD, 11, new Color(15, 41, 66));
            Font body = FontFactory.getFont(FontFactory.HELVETICA, 9, Color.DARK_GRAY);
            Font bold = FontFactory.getFont(FontFactory.HELVETICA_BOLD, 9, Color.BLACK);

            doc.add(new Paragraph(org != null ? org.getName() : "VehicleCare 360", titleFont));
            if (org != null) {
                doc.add(new Paragraph(nvl(org.getAddress()) + " | GSTIN: " + nvl(org.getGstin()) + " | State: " + org.getStateName(), body));
            }
            doc.add(new Paragraph(" "));

            String docHeading = switch (inv.invoiceType()) {
                case "NON_GST_BILL" -> "BILL OF SUPPLY / INVOICE";
                case "PRO_FORMA" -> "PRO FORMA INVOICE";
                default -> "TAX INVOICE";
            };
            doc.add(new Paragraph(docHeading + " : " + inv.invoiceNumber() + " [" + inv.status() + "]", h2Font));
            doc.add(new Paragraph("Date: " + inv.invoiceDate() + " | Supply: " + inv.supplyType() + " | Place of Supply: " + nvl(inv.placeOfSupplyState()), body));
            doc.add(new Paragraph("Customer: " + inv.customerName() + " (" + nvl(inv.customerMobile()) + ") | Vehicle: " + nvl(inv.registrationNumber()), bold));
            doc.add(new Paragraph(" "));

            PdfPTable table = new PdfPTable(new float[]{4.2f, 1.2f, 1.0f, 1.4f, 1.2f, 1.6f});
            table.setWidthPercentage(100);
            for (String col : new String[]{"Description", "HSN/SAC", "Qty", "Rate", "Tax%", "Amount"}) {
                PdfPCell c = new PdfPCell(new Phrase(col, bold));
                c.setBackgroundColor(new Color(241, 245, 249));
                c.setPadding(6);
                table.addCell(c);
            }
            for (InvoiceItem item : inv.items()) {
                addCell(table, item.getDescription(), body);
                addCell(table, nvl(item.getHsnSacCode()), body);
                addCell(table, item.getQuantity().toPlainString(), body);
                addCell(table, fmtMoney(item.getUnitPrice()), body);
                addCell(table, item.getTaxRate().toPlainString() + "%", body);
                addCell(table, fmtMoney(item.getLineTotal()), bold);
            }
            doc.add(table);

            doc.add(new Paragraph(" "));
            doc.add(new Paragraph("Taxable Amount: " + fmtMoney(inv.taxableAmount()), body));
            if ("INTRA_STATE".equals(inv.supplyType())) {
                doc.add(new Paragraph("CGST: " + fmtMoney(inv.cgstAmount()) + " | SGST: " + fmtMoney(inv.sgstAmount()), body));
            } else {
                doc.add(new Paragraph("IGST: " + fmtMoney(inv.igstAmount()), body));
            }
            doc.add(new Paragraph("Grand Total: " + fmtMoney(inv.grandTotal()), h2Font));
            doc.add(new Paragraph("Paid: " + fmtMoney(inv.paidAmount()) + " | Balance Due: " + fmtMoney(inv.balanceDue()), bold));

            doc.close();
            return out.toByteArray();
        } catch (Exception e) {
            throw new IllegalStateException("Failed to render invoice PDF", e);
        }
    }

    public byte[] renderEstimatePdf(BillingService.EstimateDto est) {
        Organization org = orgRepo.findById(TenantContext.getOrganizationId()).orElse(null);
        try (ByteArrayOutputStream out = new ByteArrayOutputStream()) {
            Document doc = new Document(PageSize.A4, 36, 36, 36, 36);
            PdfWriter.getInstance(doc, out);
            doc.open();

            Font titleFont = FontFactory.getFont(FontFactory.HELVETICA_BOLD, 16, new Color(15, 41, 66));
            Font h2Font = FontFactory.getFont(FontFactory.HELVETICA_BOLD, 11, new Color(15, 41, 66));
            Font body = FontFactory.getFont(FontFactory.HELVETICA, 9, Color.DARK_GRAY);
            Font bold = FontFactory.getFont(FontFactory.HELVETICA_BOLD, 9, Color.BLACK);

            doc.add(new Paragraph(org != null ? org.getName() : "VehicleCare 360", titleFont));
            doc.add(new Paragraph("SERVICE ESTIMATE (NOT A TAX INVOICE): " + est.estimateNumber(), h2Font));
            doc.add(new Paragraph("Customer: " + est.customerName() + " (" + est.customerMobile() + ") | Vehicle: " + est.registrationNumber(), bold));
            doc.add(new Paragraph("Status: " + est.status() + " | Valid Until: " + est.validUntil(), body));
            doc.add(new Paragraph(" "));

            PdfPTable table = new PdfPTable(new float[]{4.5f, 1.0f, 1.5f, 1.2f, 1.8f});
            table.setWidthPercentage(100);
            for (String col : new String[]{"Description", "Qty", "Rate", "Tax%", "Total"}) {
                PdfPCell c = new PdfPCell(new Phrase(col, bold));
                c.setBackgroundColor(new Color(241, 245, 249));
                c.setPadding(6);
                table.addCell(c);
            }
            for (EstimateItem item : est.items()) {
                addCell(table, item.getDescription(), body);
                addCell(table, item.getQuantity().toPlainString(), body);
                addCell(table, fmtMoney(item.getUnitPrice()), body);
                addCell(table, item.getTaxRate().toPlainString() + "%", body);
                addCell(table, fmtMoney(item.getLineTotal()), bold);
            }
            doc.add(table);
            doc.add(new Paragraph(" "));
            doc.add(new Paragraph("Subtotal: " + fmtMoney(est.subtotal()) + " | Tax: " + fmtMoney(est.taxAmount()), body));
            doc.add(new Paragraph("Estimated Total: " + fmtMoney(est.grandTotal()), h2Font));
            doc.close();
            return out.toByteArray();
        } catch (Exception e) {
            throw new IllegalStateException("Failed to render estimate PDF", e);
        }
    }

    public byte[] renderReceiptPdf(Payment p, Invoice inv) {
        Organization org = orgRepo.findById(TenantContext.getOrganizationId()).orElse(null);
        ZoneId zone = ZoneId.of(org != null ? org.getTimezone() : "Asia/Kolkata");
        DateTimeFormatter fmt = DateTimeFormatter.ofPattern("dd-MMM-yyyy HH:mm").withZone(zone);
        try (ByteArrayOutputStream out = new ByteArrayOutputStream()) {
            Document doc = new Document(PageSize.A5.rotate(), 30, 30, 30, 30);
            PdfWriter.getInstance(doc, out);
            doc.open();

            Font title = FontFactory.getFont(FontFactory.HELVETICA_BOLD, 14, new Color(15, 41, 66));
            Font body = FontFactory.getFont(FontFactory.HELVETICA, 10, Color.DARK_GRAY);
            Font bold = FontFactory.getFont(FontFactory.HELVETICA_BOLD, 10, Color.BLACK);

            doc.add(new Paragraph(org != null ? org.getName() : "VehicleCare 360", title));
            doc.add(new Paragraph("PAYMENT RECEIPT: " + p.getPaymentNumber(), bold));
            doc.add(new Paragraph(" "));
            doc.add(new Paragraph("Date: " + fmt.format(p.getPaymentDate()), body));
            doc.add(new Paragraph("Invoice #: " + inv.getInvoiceNumber(), body));
            doc.add(new Paragraph("Payment Method: " + p.getPaymentMethod() + " (" + p.getPaymentType() + ")", body));
            doc.add(new Paragraph("Reference: " + nvl(p.getReferenceNumber()), body));
            doc.add(new Paragraph("Amount Received: " + fmtMoney(p.getAmount()), title));
            doc.add(new Paragraph("Remaining Balance on Invoice: " + fmtMoney(inv.getBalanceDue()), bold));
            doc.close();
            return out.toByteArray();
        } catch (Exception e) {
            throw new IllegalStateException("Failed to render receipt PDF", e);
        }
    }

    private void addCell(PdfPTable table, String text, Font font) {
        PdfPCell cell = new PdfPCell(new Phrase(text, font));
        cell.setPadding(5);
        cell.setBorderColor(new Color(226, 232, 240));
        table.addCell(cell);
    }

    private String fmtMoney(BigDecimal val) {
        return "INR " + (val != null ? val.toPlainString() : "0.00");
    }

    private String nvl(String s) {
        return s != null && !s.isBlank() ? s : "-";
    }
}
