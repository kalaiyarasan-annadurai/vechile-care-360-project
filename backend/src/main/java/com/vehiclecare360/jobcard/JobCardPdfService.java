package com.vehiclecare360.jobcard;

import com.lowagie.text.*;
import com.lowagie.text.pdf.PdfPCell;
import com.lowagie.text.pdf.PdfPTable;
import com.lowagie.text.pdf.PdfWriter;
import com.vehiclecare360.common.tenant.TenantContext;
import com.vehiclecare360.organization.Organization;
import com.vehiclecare360.organization.OrganizationRepository;
import org.springframework.stereotype.Service;

import java.awt.Color;
import java.io.ByteArrayOutputStream;
import java.math.BigDecimal;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.List;

@Service
public class JobCardPdfService {
    private final OrganizationRepository orgRepo;

    public JobCardPdfService(OrganizationRepository orgRepo) {
        this.orgRepo = orgRepo;
    }

    public byte[] renderJobCardPdf(JobCardService.JobCardDetailDto detail) {
        return renderDocument(detail, "JOB CARD");
    }

    public byte[] renderCustomerBillPdf(JobCardService.JobCardDetailDto detail) {
        return renderDocument(detail, "CUSTOMER SERVICE BILL");
    }

    private byte[] renderDocument(JobCardService.JobCardDetailDto detail, String heading) {
        Organization org = orgRepo.findById(TenantContext.getOrganizationId()).orElse(null);
        ZoneId zone = ZoneId.of(org != null ? org.getTimezone() : "Asia/Kolkata");
        DateTimeFormatter fmt = DateTimeFormatter.ofPattern("dd-MMM-yyyy HH:mm").withZone(zone);

        try (ByteArrayOutputStream out = new ByteArrayOutputStream()) {
            Document doc = new Document(PageSize.A4, 36, 36, 36, 36);
            PdfWriter.getInstance(doc, out);
            doc.open();

            Color primary = new Color(15, 41, 66);
            Font titleFont = FontFactory.getFont(FontFactory.HELVETICA_BOLD, 16, primary);
            Font h2Font = FontFactory.getFont(FontFactory.HELVETICA_BOLD, 11, primary);
            Font bodyFont = FontFactory.getFont(FontFactory.HELVETICA, 9.5f, Color.DARK_GRAY);
            Font boldFont = FontFactory.getFont(FontFactory.HELVETICA_BOLD, 9.5f, Color.BLACK);
            Font totalFont = FontFactory.getFont(FontFactory.HELVETICA_BOLD, 13, primary);

            doc.add(new Paragraph(org != null ? org.getName() : "VehicleCare 360", titleFont));
            if (org != null && (org.getAddress() != null || org.getPhone() != null)) {
                doc.add(new Paragraph(nvl(org.getAddress()) + " | Ph: " + nvl(org.getPhone()), bodyFont));
            }
            doc.add(new Paragraph(" "));

            doc.add(new Paragraph(heading + " : " + detail.summary().jobCardNumber(), h2Font));
            doc.add(new Paragraph(" "));

            PdfPTable meta = new PdfPTable(2);
            meta.setWidthPercentage(100);
            addCell(meta, "Vehicle No: " + detail.summary().registrationNumber(), boldFont);
            addCell(meta, "Date: " + fmt.format(detail.summary().arrivalAt()), bodyFont);
            addCell(meta, "Customer: " + detail.summary().customerName()
                    + (detail.summary().customerMobile() != null && !detail.summary().customerMobile().isBlank()
                    ? " (" + detail.summary().customerMobile() + ")" : ""), bodyFont);
            addCell(meta, "Status: " + shortStatus(detail.summary().status()), boldFont);
            if (!detail.summary().vehicleName().isBlank()) {
                addCell(meta, "Model: " + detail.summary().vehicleName(), bodyFont);
                addCell(meta, "Odometer: " + detail.summary().odometerReading() + " km", bodyFont);
            }
            doc.add(meta);

            if (!detail.complaints().isEmpty()) {
                doc.add(new Paragraph(" "));
                doc.add(new Paragraph("Customer Complaints", h2Font));
                for (var c : detail.complaints()) {
                    String mark = c.completed() ? "[DONE] " : "[PENDING] ";
                    doc.add(new Paragraph(mark + c.complaintText(), bodyFont));
                }
            }

            if (!detail.parts().isEmpty()) {
                doc.add(new Paragraph(" "));
                doc.add(new Paragraph("Spare Parts", h2Font));
                PdfPTable t = createItemTable(boldFont);
                for (var p : detail.parts()) {
                    addCell(t, (p.completed() ? "[✓] " : "") + p.partName(), bodyFont);
                    addCell(t, p.quantity().stripTrailingZeros().toPlainString(), bodyFont);
                    addCell(t, fmtMoney(p.unitPrice()), bodyFont);
                    addCell(t, fmtMoney(p.totalAmount()), boldFont);
                }
                doc.add(t);
                if (detail.partsTotal() != null) {
                    Paragraph sub = new Paragraph("Spare Parts Total: " + fmtMoney(detail.partsTotal()), boldFont);
                    sub.setAlignment(Element.ALIGN_RIGHT);
                    doc.add(sub);
                }
            }

            List<JobCardService.LabourLineDto> welding = detail.labour().stream()
                    .filter(l -> "WELDING".equalsIgnoreCase(l.workCategory())).toList();
            addWorkSection(doc, "Welding Work", welding, detail.weldingTotal(), h2Font, boldFont, bodyFont);

            List<JobCardService.LabourLineDto> engineering = detail.labour().stream()
                    .filter(l -> "ENGINEERING".equalsIgnoreCase(l.workCategory())).toList();
            addWorkSection(doc, "Engineering / Lathe Work", engineering, detail.engineeringTotal(), h2Font, boldFont, bodyFont);

            List<JobCardService.LabourLineDto> labour = detail.labour().stream()
                    .filter(l -> l.workCategory() == null || "LABOUR".equalsIgnoreCase(l.workCategory())).toList();
            addWorkSection(doc, "Labour", labour, detail.labourTotal(), h2Font, boldFont, bodyFont);

            if (detail.grandTotal() != null) {
                doc.add(new Paragraph(" "));
                PdfPTable totalBox = new PdfPTable(2);
                totalBox.setWidthPercentage(100);
                PdfPCell left = new PdfPCell(new Phrase("TOTAL AMOUNT (NO GST)", totalFont));
                left.setBackgroundColor(new Color(241, 245, 249));
                left.setPadding(10);
                left.setBorderColor(primary);
                PdfPCell right = new PdfPCell(new Phrase(fmtMoney(detail.grandTotal()), totalFont));
                right.setHorizontalAlignment(Element.ALIGN_RIGHT);
                right.setBackgroundColor(new Color(241, 245, 249));
                right.setPadding(10);
                right.setBorderColor(primary);
                totalBox.addCell(left);
                totalBox.addCell(right);
                doc.add(totalBox);
            }

            doc.add(new Paragraph(" "));
            Paragraph footer = new Paragraph("Thank you for visiting " + (org != null ? org.getName() : "VehicleCare 360") + "!", bodyFont);
            footer.setAlignment(Element.ALIGN_CENTER);
            doc.add(footer);

            doc.close();
            return out.toByteArray();
        } catch (Exception e) {
            throw new IllegalStateException("Failed to generate PDF", e);
        }
    }

    private void addWorkSection(
            Document doc,
            String title,
            List<JobCardService.LabourLineDto> items,
            BigDecimal subtotal,
            Font h2Font,
            Font boldFont,
            Font bodyFont
    ) throws DocumentException {
        if (items.isEmpty()) return;
        doc.add(new Paragraph(" "));
        doc.add(new Paragraph(title, h2Font));
        PdfPTable t = createItemTable(boldFont);
        for (var item : items) {
            addCell(t, (item.completed() ? "[✓] " : "") + item.description(), bodyFont);
            addCell(t, item.hours().stripTrailingZeros().toPlainString(), bodyFont);
            addCell(t, fmtMoney(item.unitPrice()), bodyFont);
            addCell(t, fmtMoney(item.totalAmount()), boldFont);
        }
        doc.add(t);
        if (subtotal != null) {
            Paragraph sub = new Paragraph(title + " Total: " + fmtMoney(subtotal), boldFont);
            sub.setAlignment(Element.ALIGN_RIGHT);
            doc.add(sub);
        }
    }

    private PdfPTable createItemTable(Font boldFont) throws DocumentException {
        PdfPTable table = new PdfPTable(new float[]{5.0f, 1.2f, 1.8f, 2.0f});
        table.setWidthPercentage(100);
        for (String col : new String[]{"Description", "Qty", "Price", "Amount"}) {
            PdfPCell c = new PdfPCell(new Phrase(col, boldFont));
            c.setBackgroundColor(new Color(241, 245, 249));
            c.setPadding(6);
            table.addCell(c);
        }
        return table;
    }

    private void addCell(PdfPTable table, String text, Font font) {
        PdfPCell cell = new PdfPCell(new Phrase(text, font));
        cell.setPadding(6);
        cell.setBorderColor(new Color(220, 226, 232));
        table.addCell(cell);
    }

    private String shortStatus(String status) {
        if (status == null) return "-";
        return switch (status) {
            case "DRAFT", "VEHICLE_RECEIVED", "INSPECTION_PENDING" -> "Received";
            case "DIAGNOSIS_IN_PROGRESS", "ESTIMATE_PENDING", "WAITING_FOR_CUSTOMER_APPROVAL",
                 "APPROVED", "REPAIR_IN_PROGRESS", "WAITING_FOR_PARTS", "QUALITY_CHECK" -> "In Progress";
            case "READY_FOR_DELIVERY" -> "Ready";
            case "DELIVERED" -> "Delivered";
            case "CANCELLED" -> "Cancelled";
            default -> status;
        };
    }

    private String fmtMoney(BigDecimal val) {
        return "Rs. " + (val != null ? val.setScale(2, java.math.RoundingMode.HALF_UP).toPlainString() : "0.00");
    }

    private String nvl(String s) {
        return s != null && !s.isBlank() ? s : "-";
    }
}
