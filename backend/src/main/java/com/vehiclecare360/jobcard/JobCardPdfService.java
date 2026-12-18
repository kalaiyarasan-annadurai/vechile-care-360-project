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
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;

@Service
public class JobCardPdfService {
    private final OrganizationRepository orgRepo;

    public JobCardPdfService(OrganizationRepository orgRepo) {
        this.orgRepo = orgRepo;
    }

    public byte[] renderJobCardPdf(JobCardService.JobCardDetailDto detail) {
        Organization org = orgRepo.findById(TenantContext.getOrganizationId()).orElse(null);
        ZoneId zone = ZoneId.of(org != null ? org.getTimezone() : "Asia/Kolkata");
        DateTimeFormatter fmt = DateTimeFormatter.ofPattern("dd-MMM-yyyy HH:mm").withZone(zone);

        try (ByteArrayOutputStream out = new ByteArrayOutputStream()) {
            Document doc = new Document(PageSize.A4, 36, 36, 36, 36);
            PdfWriter.getInstance(doc, out);
            doc.open();

            Font titleFont = FontFactory.getFont(FontFactory.HELVETICA_BOLD, 16, new Color(15, 41, 66));
            Font h2Font = FontFactory.getFont(FontFactory.HELVETICA_BOLD, 11, new Color(15, 41, 66));
            Font bodyFont = FontFactory.getFont(FontFactory.HELVETICA, 9.5f, Color.DARK_GRAY);
            Font boldFont = FontFactory.getFont(FontFactory.HELVETICA_BOLD, 9.5f, Color.BLACK);

            Paragraph header = new Paragraph(org != null ? org.getName() : "VehicleCare 360", titleFont);
            doc.add(header);
            if (org != null && org.getAddress() != null) {
                doc.add(new Paragraph(org.getAddress() + " | Ph: " + (org.getPhone() != null ? org.getPhone() : ""), bodyFont));
            }
            doc.add(new Paragraph(" "));

            Paragraph docTitle = new Paragraph("VEHICLE JOB CARD & INSPECTION REPORT: " + detail.summary().jobCardNumber(), h2Font);
            doc.add(docTitle);
            doc.add(new Paragraph(" "));

            PdfPTable meta = new PdfPTable(2);
            meta.setWidthPercentage(100);
            addCell(meta, "Customer: " + detail.summary().customerName() + " (" + detail.summary().customerMobile() + ")", bodyFont);
            addCell(meta, "Arrival: " + fmt.format(detail.summary().arrivalAt()), bodyFont);
            addCell(meta, "Vehicle: " + detail.summary().registrationNumber() + " - " + detail.summary().vehicleName(), boldFont);
            addCell(meta, "Odometer: " + detail.summary().odometerReading() + " km | Fuel: " + nvl(detail.fuelLevel()), bodyFont);
            addCell(meta, "Assigned Mechanic: " + nvl(detail.summary().assignedMechanicName()), bodyFont);
            addCell(meta, "Status: " + detail.summary().status() + " (" + detail.summary().approvalStatus() + ")", boldFont);
            doc.add(meta);

            doc.add(new Paragraph(" "));
            doc.add(new Paragraph("Customer Complaints", h2Font));
            for (var c : detail.complaints()) {
                doc.add(new Paragraph("• [" + c.severity() + "] " + c.complaintText(), bodyFont));
            }

            if (!detail.inspections().isEmpty()) {
                doc.add(new Paragraph(" "));
                doc.add(new Paragraph("Inspections", h2Font));
                for (var ins : detail.inspections()) {
                    doc.add(new Paragraph("• " + ins.findings() + " (" + ins.inspectorName() + ")", bodyFont));
                }
            }

            if (!detail.diagnoses().isEmpty()) {
                doc.add(new Paragraph(" "));
                doc.add(new Paragraph("Diagnoses", h2Font));
                for (var d : detail.diagnoses()) {
                    doc.add(new Paragraph("• v" + d.versionNumber() + " [" + d.confidenceStatus() + "] " + d.title() + ": " + d.details(), bodyFont));
                }
            }

            if (!detail.repairs().isEmpty()) {
                doc.add(new Paragraph(" "));
                doc.add(new Paragraph("Repairs & Quality Check", h2Font));
                for (var r : detail.repairs()) {
                    doc.add(new Paragraph("• " + r.description()
                            + (r.qualityCheckNotes() != null ? " | QC: " + r.qualityCheckNotes() : ""), bodyFont));
                }
            }

            doc.close();
            return out.toByteArray();
        } catch (Exception e) {
            throw new IllegalStateException("Failed to generate job card PDF", e);
        }
    }

    private void addCell(PdfPTable table, String text, Font font) {
        PdfPCell cell = new PdfPCell(new Phrase(text, font));
        cell.setPadding(6);
        cell.setBorderColor(new Color(220, 226, 232));
        table.addCell(cell);
    }

    private String nvl(String s) {
        return s != null && !s.isBlank() ? s : "-";
    }
}
