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
import java.math.RoundingMode;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.List;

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

            Color primary = new Color(15, 41, 66);
            Font titleFont = FontFactory.getFont(FontFactory.HELVETICA_BOLD, 16, primary);
            Font h2Font = FontFactory.getFont(FontFactory.HELVETICA_BOLD, 11, primary);
            Font body = FontFactory.getFont(FontFactory.HELVETICA, 9.5f, Color.DARK_GRAY);
            Font bold = FontFactory.getFont(FontFactory.HELVETICA_BOLD, 9.5f, Color.BLACK);
            Font totalFont = FontFactory.getFont(FontFactory.HELVETICA_BOLD, 13, primary);

            doc.add(new Paragraph(org != null ? org.getName() : "VehicleCare 360", titleFont));
            if (org != null && (org.getAddress() != null || org.getPhone() != null)) {
                doc.add(new Paragraph(nvl(org.getAddress()) + " | Ph: " + nvl(org.getPhone()), body));
            }
            doc.add(new Paragraph(" "));

            doc.add(new Paragraph("CUSTOMER BILL : " + inv.invoiceNumber() + " [" + inv.status() + "]", h2Font));
            doc.add(new Paragraph("Date: " + inv.invoiceDate(), body));
            doc.add(new Paragraph("Customer: " + inv.customerName()
                    + (inv.customerMobile() != null && !inv.customerMobile().isBlank() ? " (" + inv.customerMobile() + ")" : "")
                    + (inv.registrationNumber() != null && !inv.registrationNumber().isBlank() ? " | Vehicle: " + inv.registrationNumber() : ""), bold));

            // Render grouped sections (only those that have items)
            addCategorySection(doc, "Spare Parts", inv.items().stream().filter(i -> "PART".equalsIgnoreCase(i.getItemType())).toList(), h2Font, bold, body);
            addCategorySection(doc, "Welding Work", inv.items().stream().filter(i -> "WELDING".equalsIgnoreCase(i.getItemType())).toList(), h2Font, bold, body);
            addCategorySection(doc, "Engineering / Lathe Work", inv.items().stream().filter(i -> "ENGINEERING".equalsIgnoreCase(i.getItemType())).toList(), h2Font, bold, body);
            addCategorySection(doc, "Labour", inv.items().stream().filter(i -> "LABOUR".equalsIgnoreCase(i.getItemType()) || "SERVICE".equalsIgnoreCase(i.getItemType())).toList(), h2Font, bold, body);
            addCategorySection(doc, "Water Wash", inv.items().stream().filter(i -> "WASH".equalsIgnoreCase(i.getItemType())).toList(), h2Font, bold, body);

            // Any other uncategorized items
            List<InvoiceItem> others = inv.items().stream().filter(i -> {
                String t = i.getItemType() != null ? i.getItemType().toUpperCase() : "";
                return !t.equals("PART") && !t.equals("WELDING") && !t.equals("ENGINEERING")
                        && !t.equals("LABOUR") && !t.equals("SERVICE") && !t.equals("WASH");
            }).toList();
            addCategorySection(doc, "Other Items", others, h2Font, bold, body);

            doc.add(new Paragraph(" "));
            PdfPTable totalBox = new PdfPTable(2);
            totalBox.setWidthPercentage(100);
            PdfPCell labelCell = new PdfPCell(new Phrase("TOTAL AMOUNT", totalFont));
            labelCell.setBackgroundColor(new Color(241, 245, 249));
            labelCell.setPadding(10);
            labelCell.setBorderColor(primary);
            PdfPCell valCell = new PdfPCell(new Phrase(fmtMoney(inv.grandTotal()), totalFont));
            valCell.setHorizontalAlignment(Element.ALIGN_RIGHT);
            valCell.setBackgroundColor(new Color(241, 245, 249));
            valCell.setPadding(10);
            valCell.setBorderColor(primary);
            totalBox.addCell(labelCell);
            totalBox.addCell(valCell);
            doc.add(totalBox);

            doc.add(new Paragraph(" "));
            Paragraph payLine = new Paragraph("Paid: " + fmtMoney(inv.paidAmount()) + "   |   Balance Due: " + fmtMoney(inv.balanceDue()), bold);
            payLine.setAlignment(Element.ALIGN_RIGHT);
            doc.add(payLine);

            doc.close();
            return out.toByteArray();
        } catch (Exception e) {
            throw new IllegalStateException("Failed to render bill PDF", e);
        }
    }

    private void addCategorySection(Document doc, String title, List<InvoiceItem> items, Font h2Font, Font bold, Font body) throws DocumentException {
        if (items.isEmpty()) return;
        doc.add(new Paragraph(" "));
        doc.add(new Paragraph(title, h2Font));
        PdfPTable table = new PdfPTable(new float[]{5.0f, 1.2f, 1.8f, 2.0f});
        table.setWidthPercentage(100);
        for (String col : new String[]{"Description", "Qty", "Rate", "Amount"}) {
            PdfPCell c = new PdfPCell(new Phrase(col, bold));
            c.setBackgroundColor(new Color(241, 245, 249));
            c.setPadding(6);
            table.addCell(c);
        }
        BigDecimal catTotal = BigDecimal.ZERO;
        for (InvoiceItem item : items) {
            addCell(table, item.getDescription(), body);
            addCell(table, item.getQuantity().stripTrailingZeros().toPlainString(), body);
            addCell(table, fmtMoney(item.getUnitPrice()), body);
            addCell(table, fmtMoney(item.getLineTotal()), bold);
            catTotal = catTotal.add(item.getLineTotal());
        }
        doc.add(table);
        Paragraph sub = new Paragraph(title + " Subtotal: " + fmtMoney(catTotal), bold);
        sub.setAlignment(Element.ALIGN_RIGHT);
        doc.add(sub);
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
            doc.add(new Paragraph("SERVICE ESTIMATE: " + est.estimateNumber(), h2Font));
            doc.add(new Paragraph("Customer: " + est.customerName() + " | Vehicle: " + est.registrationNumber(), bold));
            doc.add(new Paragraph(" "));

            PdfPTable table = new PdfPTable(new float[]{5.0f, 1.2f, 1.8f, 2.0f});
            table.setWidthPercentage(100);
            for (String col : new String[]{"Description", "Qty", "Rate", "Total"}) {
                PdfPCell c = new PdfPCell(new Phrase(col, bold));
                c.setBackgroundColor(new Color(241, 245, 249));
                c.setPadding(6);
                table.addCell(c);
            }
            for (EstimateItem item : est.items()) {
                addCell(table, item.getDescription(), body);
                addCell(table, item.getQuantity().stripTrailingZeros().toPlainString(), body);
                addCell(table, fmtMoney(item.getUnitPrice()), body);
                addCell(table, fmtMoney(item.getLineTotal()), bold);
            }
            doc.add(table);
            doc.add(new Paragraph(" "));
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
            doc.add(new Paragraph("Bill #: " + inv.getInvoiceNumber(), body));
            doc.add(new Paragraph("Payment Method: " + p.getPaymentMethod() + " (" + p.getPaymentType() + ")", body));
            doc.add(new Paragraph("Reference: " + nvl(p.getReferenceNumber()), body));
            doc.add(new Paragraph("Amount Received: " + fmtMoney(p.getAmount()), title));
            doc.add(new Paragraph("Remaining Balance: " + fmtMoney(inv.getBalanceDue()), bold));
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
        return "Rs. " + (val != null ? val.setScale(2, RoundingMode.HALF_UP).toPlainString() : "0.00");
    }

    private String nvl(String s) {
        return s != null && !s.isBlank() ? s : "-";
    }
}
