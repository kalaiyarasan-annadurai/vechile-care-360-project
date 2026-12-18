package com.vehiclecare360.appointment;

import com.vehiclecare360.common.api.ApiResponse;
import com.vehiclecare360.common.exception.ResourceNotFoundException;
import com.vehiclecare360.common.tenant.TenantContext;
import com.vehiclecare360.customer.Customer;
import com.vehiclecare360.customer.CustomerRepository;
import com.vehiclecare360.servicecatalog.ServiceItem;
import com.vehiclecare360.servicecatalog.ServiceItemRepository;
import com.vehiclecare360.vehicle.Vehicle;
import com.vehiclecare360.vehicle.VehicleRepository;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

@RestController
@RequestMapping("/api/v1/appointments")
public class AppointmentController {
    private final AppointmentRepository appointmentRepo;
    private final CustomerRepository customerRepo;
    private final VehicleRepository vehicleRepo;
    private final ServiceItemRepository serviceRepo;

    public AppointmentController(
            AppointmentRepository appointmentRepo,
            CustomerRepository customerRepo,
            VehicleRepository vehicleRepo,
            ServiceItemRepository serviceRepo
    ) {
        this.appointmentRepo = appointmentRepo;
        this.customerRepo = customerRepo;
        this.vehicleRepo = vehicleRepo;
        this.serviceRepo = serviceRepo;
    }

    @GetMapping
    @PreAuthorize("hasAuthority('APPOINTMENT_MANAGE')")
    public ApiResponse<List<AppointmentDto>> list() {
        return ApiResponse.ok(appointmentRepo
                .findByOrganizationIdAndBranchIdOrderByScheduledAtAsc(TenantContext.getOrganizationId(), TenantContext.getBranchId())
                .stream().map(this::toDto).toList());
    }

    @PostMapping
    @PreAuthorize("hasAuthority('APPOINTMENT_MANAGE')")
    public ApiResponse<AppointmentDto> create(@Valid @RequestBody CreateAppointmentRequest req) {
        UUID orgId = TenantContext.getOrganizationId();
        customerRepo.findByIdAndOrganizationId(req.customerId(), orgId)
                .orElseThrow(() -> new ResourceNotFoundException("Customer not found"));
        vehicleRepo.findByIdAndOrganizationId(req.vehicleId(), orgId)
                .orElseThrow(() -> new ResourceNotFoundException("Vehicle not found"));

        Appointment a = new Appointment();
        a.setOrganizationId(orgId);
        a.setBranchId(TenantContext.getBranchId());
        a.setCustomerId(req.customerId());
        a.setVehicleId(req.vehicleId());
        a.setServiceId(req.serviceId());
        a.setScheduledAt(req.scheduledAt());
        a.setNotes(req.notes());
        a.setNextServiceDueDate(req.nextServiceDueDate());
        a.setNextServiceDueOdometer(req.nextServiceDueOdometer());
        a.setCreatedBy(TenantContext.getUserId());
        return ApiResponse.ok(toDto(appointmentRepo.save(a)));
    }

    @PatchMapping("/{id}/status")
    @PreAuthorize("hasAuthority('APPOINTMENT_MANAGE')")
    public ApiResponse<AppointmentDto> updateStatus(@PathVariable UUID id, @Valid @RequestBody UpdateStatusReq req) {
        Appointment a = appointmentRepo.findByIdAndOrganizationId(id, TenantContext.getOrganizationId())
                .orElseThrow(() -> new ResourceNotFoundException("Appointment not found"));
        a.setStatus(req.status().trim().toUpperCase());
        if (req.scheduledAt() != null) {
            a.setScheduledAt(req.scheduledAt());
        }
        if (req.notes() != null) a.setNotes(req.notes());
        return ApiResponse.ok(toDto(appointmentRepo.save(a)));
    }

    @GetMapping("/reminders")
    @PreAuthorize("hasAuthority('APPOINTMENT_MANAGE')")
    public ApiResponse<List<AppointmentDto>> dueReminders() {
        LocalDate horizon = LocalDate.now().plusDays(14);
        return ApiResponse.ok(appointmentRepo
                .findByOrganizationIdAndBranchIdOrderByScheduledAtAsc(TenantContext.getOrganizationId(), TenantContext.getBranchId())
                .stream()
                .filter(a -> a.getNextServiceDueDate() != null && !a.getNextServiceDueDate().isAfter(horizon))
                .map(this::toDto).toList());
    }

    private AppointmentDto toDto(Appointment a) {
        Customer c = customerRepo.findById(a.getCustomerId()).orElse(null);
        Vehicle v = vehicleRepo.findById(a.getVehicleId()).orElse(null);
        String svc = a.getServiceId() != null ? serviceRepo.findById(a.getServiceId()).map(ServiceItem::getName).orElse("") : "";
        return new AppointmentDto(
                a.getId(), a.getCustomerId(), c != null ? c.getFullName() : "", c != null ? c.getPrimaryMobile() : "",
                a.getVehicleId(), v != null ? v.getRegistrationNumber() : "", a.getServiceId(), svc,
                a.getScheduledAt(), a.getStatus(), a.getNotes(), a.getNextServiceDueDate(), a.getNextServiceDueOdometer()
        );
    }

    public record CreateAppointmentRequest(
            @NotNull UUID customerId, @NotNull UUID vehicleId, UUID serviceId,
            @NotNull Instant scheduledAt, String notes, LocalDate nextServiceDueDate, Integer nextServiceDueOdometer
    ) {}
    public record UpdateStatusReq(@NotBlank String status, Instant scheduledAt, String notes) {}
    public record AppointmentDto(
            UUID id, UUID customerId, String customerName, String customerMobile,
            UUID vehicleId, String registrationNumber, UUID serviceId, String serviceName,
            Instant scheduledAt, String status, String notes, LocalDate nextServiceDueDate, Integer nextServiceDueOdometer
    ) {}
}
