package com.vehiclecare360.jobcard;

import com.vehiclecare360.audit.AuditService;
import com.vehiclecare360.branch.BranchRepository;
import com.vehiclecare360.common.exception.BusinessException;
import com.vehiclecare360.common.exception.ConflictException;
import com.vehiclecare360.common.exception.ResourceNotFoundException;
import com.vehiclecare360.common.storage.DocumentAttachmentRepository;
import com.vehiclecare360.common.tenant.TenantContext;
import com.vehiclecare360.customer.Customer;
import com.vehiclecare360.customer.CustomerConsent;
import com.vehiclecare360.customer.CustomerConsentRepository;
import com.vehiclecare360.customer.CustomerRepository;
import com.vehiclecare360.diagnosis.Diagnosis;
import com.vehiclecare360.diagnosis.DiagnosisRepository;
import com.vehiclecare360.diagnosis.Inspection;
import com.vehiclecare360.diagnosis.InspectionRepository;
import com.vehiclecare360.identity.User;
import com.vehiclecare360.identity.UserRepository;
import com.vehiclecare360.inventory.InventoryService;
import com.vehiclecare360.inventory.SparePart;
import com.vehiclecare360.inventory.SparePartRepository;
import com.vehiclecare360.repair.*;
import com.vehiclecare360.servicecatalog.*;
import com.vehiclecare360.vehicle.*;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Instant;
import java.time.Year;
import java.util.*;

@Service
public class JobCardService {
    private final JobCardRepository jobCardRepo;
    private final JobCardComplaintRepository complaintRepo;
    private final JobStatusHistoryRepository statusHistoryRepo;
    private final InspectionRepository inspectionRepo;
    private final DiagnosisRepository diagnosisRepo;
    private final RepairRecordRepository repairRepo;
    private final JobCardPartRepository partRepo;
    private final JobCardLabourRepository labourRepo;
    private final CustomerRepository customerRepo;
    private final CustomerConsentRepository consentRepo;
    private final VehicleRepository vehicleRepo;
    private final VehicleCategoryRepository categoryRepo;
    private final VehicleBrandRepository brandRepo;
    private final VehicleModelRepository modelRepo;
    private final UserRepository userRepo;
    private final SparePartRepository sparePartRepo;
    private final ServiceItemRepository serviceItemRepo;
    private final TaxConfigurationRepository taxRepo;
    private final BranchRepository branchRepo;
    private final DocumentAttachmentRepository attachmentRepo;
    private final InventoryService inventoryService;
    private final AuditService auditService;

    public JobCardService(
            JobCardRepository jobCardRepo,
            JobCardComplaintRepository complaintRepo,
            JobStatusHistoryRepository statusHistoryRepo,
            InspectionRepository inspectionRepo,
            DiagnosisRepository diagnosisRepo,
            RepairRecordRepository repairRepo,
            JobCardPartRepository partRepo,
            JobCardLabourRepository labourRepo,
            CustomerRepository customerRepo,
            CustomerConsentRepository consentRepo,
            VehicleRepository vehicleRepo,
            VehicleCategoryRepository categoryRepo,
            VehicleBrandRepository brandRepo,
            VehicleModelRepository modelRepo,
            UserRepository userRepo,
            SparePartRepository sparePartRepo,
            ServiceItemRepository serviceItemRepo,
            TaxConfigurationRepository taxRepo,
            BranchRepository branchRepo,
            DocumentAttachmentRepository attachmentRepo,
            InventoryService inventoryService,
            AuditService auditService
    ) {
        this.jobCardRepo = jobCardRepo;
        this.complaintRepo = complaintRepo;
        this.statusHistoryRepo = statusHistoryRepo;
        this.inspectionRepo = inspectionRepo;
        this.diagnosisRepo = diagnosisRepo;
        this.repairRepo = repairRepo;
        this.partRepo = partRepo;
        this.labourRepo = labourRepo;
        this.customerRepo = customerRepo;
        this.consentRepo = consentRepo;
        this.vehicleRepo = vehicleRepo;
        this.categoryRepo = categoryRepo;
        this.brandRepo = brandRepo;
        this.modelRepo = modelRepo;
        this.userRepo = userRepo;
        this.sparePartRepo = sparePartRepo;
        this.serviceItemRepo = serviceItemRepo;
        this.taxRepo = taxRepo;
        this.branchRepo = branchRepo;
        this.attachmentRepo = attachmentRepo;
        this.inventoryService = inventoryService;
        this.auditService = auditService;
    }

    @Transactional(readOnly = true)
    public Page<JobCardSummaryDto> list(String status, String stateGroup, UUID mechanicId, String query, int page, int size) {
        UUID orgId = TenantContext.getOrganizationId();
        UUID branchId = TenantContext.getBranchId();
        String raw = query != null ? query.trim() : "";
        String norm = Vehicle.normalizeRegNo(raw);
        String group = stateGroup != null ? stateGroup.trim().toUpperCase() : "";
        return jobCardRepo.searchBranchJobs(orgId, branchId, status, group, mechanicId, raw, norm, PageRequest.of(page, Math.min(size, 100)))
                .map(this::toSummary);
    }

    @Transactional
    public JobCardDetailDto create(CreateJobCardRequest req, String headerIdempotencyKey) {
        UUID orgId = TenantContext.getOrganizationId();
        UUID branchId = TenantContext.getBranchId();

        String idemKey = (headerIdempotencyKey != null && !headerIdempotencyKey.isBlank())
                ? headerIdempotencyKey.trim()
                : (req.idempotencyKey() != null && !req.idempotencyKey().isBlank() ? req.idempotencyKey().trim() : null);

        if (idemKey != null) {
            var existing = jobCardRepo.findByOrganizationIdAndIdempotencyKey(orgId, idemKey);
            if (existing.isPresent()) {
                return buildDetail(existing.get());
            }
        }

        if (req.assignedMechanicId() != null) {
            userRepo.findByIdAndOrganizationId(req.assignedMechanicId(), orgId)
                    .orElseThrow(() -> new ResourceNotFoundException("Mechanic not found"));
        }

        // Resolve Customer Mode (backward-compatible with legacy customerId)
        String custMode = resolveCustomerMode(req);
        Customer customer = null;
        if ("EXISTING".equals(custMode)) {
            if (req.customerId() == null) {
                throw new BusinessException("CUSTOMER_REQUIRED", "Select an existing customer or enter customer details");
            }
            customer = customerRepo.findByIdAndOrganizationId(req.customerId(), orgId)
                    .orElseThrow(() -> new ResourceNotFoundException("Customer not found"));
        } else if ("QUICK_REGISTER".equals(custMode)) {
            CustomerIntake ci = requireCustomerIntake(req.customerInput());
            String mobile = normalizeMobile(ci.primaryMobile());
            if (mobile != null) {
                var existingCust = customerRepo.findByOrganizationIdAndPrimaryMobile(orgId, mobile);
                if (existingCust.isPresent()) {
                    if (Boolean.TRUE.equals(ci.useExistingIfDuplicate())) {
                        customer = existingCust.get();
                    } else {
                        throw new ConflictException("A customer with mobile number " + mobile + " already exists: " + existingCust.get().getFullName());
                    }
                } else {
                    customer = createQuickCustomer(orgId, branchId, ci, mobile);
                }
            } else {
                customer = createQuickCustomer(orgId, branchId, ci, null);
            }
        } else if ("JOB_CARD_ONLY".equals(custMode)) {
            requireCustomerIntake(req.customerInput());
        } else {
            throw new BusinessException("INVALID_CUSTOMER_MODE", "Unsupported customerMode: " + custMode);
        }

        // Resolve Vehicle Mode (backward-compatible with legacy vehicleId)
        String vehMode = resolveVehicleMode(req);
        Vehicle vehicle = null;
        boolean mismatchOverride = false;
        String mismatchReason = null;

        if ("EXISTING".equals(vehMode)) {
            if (req.vehicleId() == null) {
                throw new BusinessException("VEHICLE_REQUIRED", "Select an existing vehicle or enter vehicle details");
            }
            vehicle = vehicleRepo.findByIdAndOrganizationId(req.vehicleId(), orgId)
                    .orElseThrow(() -> new ResourceNotFoundException("Vehicle not found"));

            if (customer != null && vehicle.getCustomerId() != null && !vehicle.getCustomerId().equals(customer.getId())) {
                if (Boolean.TRUE.equals(req.ownershipMismatchOverride())) {
                    mismatchOverride = true;
                    mismatchReason = req.ownershipMismatchReason() != null && !req.ownershipMismatchReason().isBlank()
                            ? req.ownershipMismatchReason().trim()
                            : "Authorized staff override during job card intake";
                } else {
                    throw new BusinessException("VEHICLE_MISMATCH",
                            "Vehicle does not belong to selected customer. Enable ownership override to proceed.",
                            HttpStatus.CONFLICT);
                }
            } else if (customer != null && vehicle.getCustomerId() == null) {
                vehicle.setCustomerId(customer.getId());
                vehicle = vehicleRepo.save(vehicle);
            }
        } else if ("QUICK_REGISTER".equals(vehMode)) {
            VehicleIntake vi = req.vehicleInput();
            if (vi == null || isBlank(vi.registrationNumber())) {
                throw new BusinessException("REG_REQUIRED", "Vehicle registration number is required");
            }
            if (vi.categoryId() == null || vi.brandId() == null) {
                throw new BusinessException("VEHICLE_DETAILS_REQUIRED", "Vehicle category and manufacturer/brand are required for quick vehicle registration");
            }
            vehicle = createQuickVehicle(orgId, customer != null ? customer.getId() : null, vi);
        } else if ("JOB_CARD_ONLY".equals(vehMode)) {
            VehicleIntake vi = req.vehicleInput();
            if (vi == null || isBlank(vi.registrationNumber())) {
                throw new BusinessException("REG_REQUIRED", "Vehicle registration number is required");
            }
        } else {
            throw new BusinessException("INVALID_VEHICLE_MODE", "Unsupported vehicleMode: " + vehMode);
        }

        long seq = jobCardRepo.countByOrganizationId(orgId) + 1;
        String jcNumber = String.format("JC-%d-%04d", Year.now().getValue(), seq);

        JobCard jc = new JobCard();
        jc.setOrganizationId(orgId);
        jc.setBranchId(branchId);
        jc.setCustomerId(customer != null ? customer.getId() : null);
        jc.setVehicleId(vehicle != null ? vehicle.getId() : null);
        jc.setJobCardNumber(jcNumber);
        jc.setIdempotencyKey(idemKey);

        int resolvedOdo = req.odometerReading() != null
                ? req.odometerReading()
                : (vehicle != null ? vehicle.getCurrentOdometer()
                : (req.vehicleInput() != null && req.vehicleInput().currentOdometer() != null ? req.vehicleInput().currentOdometer() : 0));
        jc.setOdometerReading(resolvedOdo);
        jc.setFuelLevel(req.fuelLevel());
        jc.setVehicleCondition(req.vehicleCondition());
        jc.setExistingDamage(req.existingDamage());
        jc.setInitialInspectionNotes(req.initialInspectionNotes());
        jc.setAssignedMechanicId(req.assignedMechanicId());
        jc.setEstimatedDeliveryAt(req.estimatedDeliveryAt());
        jc.setServiceTypeId(req.serviceTypeId());
        jc.setOwnershipMismatchOverride(mismatchOverride);
        jc.setOwnershipMismatchReason(mismatchReason);
        jc.setStatus(req.draft() != null && req.draft() ? JobStatus.DRAFT : JobStatus.VEHICLE_RECEIVED);
        jc.setCreatedBy(TenantContext.getUserId());

        populateCustomerSnapshot(jc, customer, req.customerInput());
        populateVehicleSnapshot(jc, orgId, vehicle, req.vehicleInput());

        jc = jobCardRepo.save(jc);

        if (vehicle != null && jc.getOdometerReading() > vehicle.getCurrentOdometer()) {
            vehicle.setCurrentOdometer(jc.getOdometerReading());
            vehicleRepo.save(vehicle);
        }

        if (req.complaints() != null) {
            for (ComplaintInput ci : req.complaints()) {
                if (ci.complaintText() != null && !ci.complaintText().isBlank()) {
                    JobCardComplaint comp = new JobCardComplaint();
                    comp.setOrganizationId(orgId);
                    comp.setJobCardId(jc.getId());
                    comp.setComplaintText(ci.complaintText().trim());
                    comp.setSeverity(ci.severity() != null ? ci.severity().toUpperCase() : "MEDIUM");
                    comp.setRecordedBy(TenantContext.getUserId());
                    complaintRepo.save(comp);
                }
            }
        }

        if (req.serviceTypeId() != null) {
            ServiceItem svc = serviceItemRepo.findByIdAndOrganizationId(req.serviceTypeId(), orgId)
                    .orElseThrow(() -> new ResourceNotFoundException("Service type not found"));
            JobCardLabour labour = new JobCardLabour();
            labour.setOrganizationId(orgId);
            labour.setBranchId(branchId);
            labour.setJobCardId(jc.getId());
            labour.setServiceId(svc.getId());
            labour.setWorkCategory("LABOUR");
            labour.setDescription(svc.getName());
            labour.setMechanicId(jc.getAssignedMechanicId());
            labour.setHours(BigDecimal.ONE);
            labour.setUnitPrice(svc.getLabourPrice());
            labour.setTaxRate(BigDecimal.ZERO);
            labour.setTotalAmount(svc.getLabourPrice().setScale(2, RoundingMode.HALF_UP));
            labourRepo.save(labour);
            recalculateEstimate(jc);
        }

        String remarks = "Job card created"
                + (customer == null ? " [Job-card-only customer]" : (customer.isIncomplete() ? " [Quick customer]" : ""))
                + (vehicle == null ? " [Job-card-only vehicle]" : (vehicle.isIncomplete() ? " [Quick vehicle]" : ""))
                + (mismatchOverride ? " [Ownership mismatch override: " + mismatchReason + "]" : "");
        recordStatusChange(jc, null, jc.getStatus().name(), remarks);

        String vehDisplay = jc.getVehicleRegistrationSnapshot() != null
                ? jc.getVehicleRegistrationSnapshot()
                : (jc.getVehicleBrandSnapshot() != null ? jc.getVehicleBrandSnapshot() : "Unregistered");
        auditService.log("JOBCARD_CREATED", "JOB_CARD", jc.getId().toString(),
                "Created job card " + jc.getJobCardNumber() + " for " + vehDisplay);
        return buildDetail(jc);
    }

    @Transactional
    public JobCardDetailDto linkCustomer(UUID jobCardId, LinkCustomerRequest req) {
        UUID orgId = TenantContext.getOrganizationId();
        JobCard jc = jobCardRepo.findByIdAndOrganizationId(jobCardId, orgId)
                .orElseThrow(() -> new ResourceNotFoundException("Job card not found"));

        if (jc.getCustomerId() != null && req.existingCustomerId() != null
                && !jc.getCustomerId().equals(req.existingCustomerId()) && !Boolean.TRUE.equals(req.forceRelink())) {
            throw new ConflictException("Job card is already linked to a different customer. Confirm forceRelink to replace.");
        }

        Customer target;
        if (req.existingCustomerId() != null) {
            target = customerRepo.findByIdAndOrganizationId(req.existingCustomerId(), orgId)
                    .orElseThrow(() -> new ResourceNotFoundException("Customer not found"));
        } else {
            String fullName = !isBlank(req.fullName()) ? req.fullName().trim() : jc.getCustomerNameSnapshot();
            String rawMobile = !isBlank(req.primaryMobile()) ? req.primaryMobile() : jc.getCustomerMobileSnapshot();
            if (isBlank(fullName)) {
                throw new BusinessException("CUSTOMER_REQUIRED", "Customer name is required to register customer");
            }
            String mobile = normalizeMobile(rawMobile);
            var dup = mobile != null ? customerRepo.findByOrganizationIdAndPrimaryMobile(orgId, mobile) : Optional.<Customer>empty();
            if (dup.isPresent()) {
                if (Boolean.TRUE.equals(req.useExistingIfDuplicate())) {
                    target = dup.get();
                } else {
                    throw new ConflictException("A customer with mobile " + mobile + " already exists: " + dup.get().getFullName());
                }
            } else {
                CustomerIntake ci = new CustomerIntake(
                        fullName, mobile,
                        !isBlank(req.altMobile()) ? req.altMobile() : jc.getCustomerAltMobileSnapshot(),
                        !isBlank(req.email()) ? req.email() : jc.getCustomerEmailSnapshot(),
                        !isBlank(req.address()) ? req.address() : jc.getCustomerAddressSnapshot(),
                        !isBlank(req.city()) ? req.city() : jc.getCustomerCitySnapshot(),
                        !isBlank(req.state()) ? req.state() : jc.getCustomerStateSnapshot(),
                        !isBlank(req.postalCode()) ? req.postalCode() : jc.getCustomerPostalCodeSnapshot(),
                        !isBlank(req.notes()) ? req.notes() : jc.getCustomerNotesSnapshot(),
                        false
                );
                target = createQuickCustomer(orgId, jc.getBranchId(), ci, mobile);
            }
        }

        jc.setCustomerId(target.getId());
        // Preserve original snapshot columns if already populated!
        if (isBlank(jc.getCustomerNameSnapshot())) jc.setCustomerNameSnapshot(target.getFullName());
        if (isBlank(jc.getCustomerMobileSnapshot())) jc.setCustomerMobileSnapshot(target.getPrimaryMobile());
        jc = jobCardRepo.save(jc);

        // If job card also has an unowned vehicle, attach it to this customer
        if (jc.getVehicleId() != null) {
            vehicleRepo.findByIdAndOrganizationId(jc.getVehicleId(), orgId).ifPresent(v -> {
                if (v.getCustomerId() == null) {
                    v.setCustomerId(target.getId());
                    vehicleRepo.save(v);
                }
            });
        }

        recordStatusChange(jc, jc.getStatus().name(), jc.getStatus().name(),
                "Linked customer record: " + target.getFullName() + " (" + target.getPrimaryMobile() + ")");
        auditService.log("JOBCARD_CUSTOMER_LINKED", "JOB_CARD", jc.getId().toString(),
                "Linked " + jc.getJobCardNumber() + " to customer " + target.getId());
        return buildDetail(jc);
    }

    @Transactional
    public JobCardDetailDto linkVehicle(UUID jobCardId, LinkVehicleRequest req) {
        UUID orgId = TenantContext.getOrganizationId();
        JobCard jc = jobCardRepo.findByIdAndOrganizationId(jobCardId, orgId)
                .orElseThrow(() -> new ResourceNotFoundException("Job card not found"));

        if (jc.getVehicleId() != null && req.existingVehicleId() != null
                && !jc.getVehicleId().equals(req.existingVehicleId()) && !Boolean.TRUE.equals(req.forceRelink())) {
            throw new ConflictException("Job card is already linked to a different vehicle. Confirm forceRelink to replace.");
        }

        Vehicle target;
        if (req.existingVehicleId() != null) {
            target = vehicleRepo.findByIdAndOrganizationId(req.existingVehicleId(), orgId)
                    .orElseThrow(() -> new ResourceNotFoundException("Vehicle not found"));
            if (jc.getCustomerId() != null && target.getCustomerId() != null && !target.getCustomerId().equals(jc.getCustomerId())) {
                if (!Boolean.TRUE.equals(req.ownershipMismatchOverride())) {
                    throw new BusinessException("VEHICLE_MISMATCH",
                            "Selected vehicle belongs to a different customer", HttpStatus.CONFLICT);
                }
                jc.setOwnershipMismatchOverride(true);
                jc.setOwnershipMismatchReason(req.ownershipMismatchReason());
            } else if (jc.getCustomerId() != null && target.getCustomerId() == null) {
                target.setCustomerId(jc.getCustomerId());
                target = vehicleRepo.save(target);
            }
        } else {
            UUID catId = req.categoryId() != null ? req.categoryId() : jc.getVehicleCategoryId();
            UUID brandId = req.brandId() != null ? req.brandId() : jc.getVehicleBrandId();
            UUID modelId = req.modelId() != null ? req.modelId() : jc.getVehicleModelId();
            if (catId == null || brandId == null) {
                throw new BusinessException("VEHICLE_DETAILS_REQUIRED", "Category and Brand are required to register vehicle");
            }
            VehicleIntake vi = new VehicleIntake(
                    catId, null, brandId, null, modelId, null,
                    !isBlank(req.registrationNumber()) ? req.registrationNumber() : jc.getVehicleRegistrationSnapshot(),
                    !isBlank(req.variant()) ? req.variant() : jc.getVehicleVariantSnapshot(),
                    req.manufacturingYear() != null ? req.manufacturingYear() : jc.getVehicleYearSnapshot(),
                    !isBlank(req.fuelType()) ? req.fuelType() : jc.getVehicleFuelTypeSnapshot(),
                    !isBlank(req.colour()) ? req.colour() : jc.getVehicleColourSnapshot(),
                    !isBlank(req.vinNumber()) ? req.vinNumber() : jc.getVehicleVinSnapshot(),
                    !isBlank(req.engineNumber()) ? req.engineNumber() : jc.getVehicleEngineSnapshot(),
                    req.currentOdometer() != null ? req.currentOdometer() : jc.getOdometerReading(),
                    req.notes()
            );
            target = createQuickVehicle(orgId, jc.getCustomerId(), vi);
        }

        jc.setVehicleId(target.getId());
        // Preserve original snapshot values if already set
        if (isBlank(jc.getVehicleRegistrationSnapshot())) {
            jc.setVehicleRegistrationSnapshot(target.getRegistrationNumber());
            jc.setVehicleRegistrationNormalized(target.getRegistrationNumberNormalized());
        }
        jc = jobCardRepo.save(jc);

        recordStatusChange(jc, jc.getStatus().name(), jc.getStatus().name(),
                "Linked vehicle record: " + (target.getRegistrationNumber() != null ? target.getRegistrationNumber() : target.getId()));
        auditService.log("JOBCARD_VEHICLE_LINKED", "JOB_CARD", jc.getId().toString(),
                "Linked " + jc.getJobCardNumber() + " to vehicle " + target.getId());
        return buildDetail(jc);
    }

    @Transactional(readOnly = true)
    public JobCardDetailDto getDetail(UUID id) {
        UUID orgId = TenantContext.getOrganizationId();
        JobCard jc = jobCardRepo.findByIdAndOrganizationId(id, orgId)
                .orElseThrow(() -> new ResourceNotFoundException("Job card not found"));
        return buildDetail(jc);
    }

    @Transactional
    public JobCardDetailDto transitionStatus(UUID id, JobStatus targetStatus, String remarks) {
        UUID orgId = TenantContext.getOrganizationId();
        JobCard jc = jobCardRepo.findByIdAndOrganizationId(id, orgId)
                .orElseThrow(() -> new ResourceNotFoundException("Job card not found"));

        if (!jc.getStatus().canTransitionTo(targetStatus)) {
            throw new BusinessException("INVALID_STATUS_TRANSITION",
                    "Cannot transition job card from " + jc.getStatus() + " to " + targetStatus,
                    HttpStatus.CONFLICT);
        }
        String from = jc.getStatus().name();
        jc.setStatus(targetStatus);
        if (targetStatus == JobStatus.DELIVERED) {
            jc.setDeliveredAt(Instant.now());
        }
        jobCardRepo.save(jc);
        recordStatusChange(jc, from, targetStatus.name(), remarks);
        auditService.log("JOBCARD_STATUS_CHANGED", "JOB_CARD", jc.getId().toString(),
                jc.getJobCardNumber() + " transitioned " + from + " -> " + targetStatus);
        return buildDetail(jc);
    }

    @Transactional
    public JobCardDetailDto assignMechanic(UUID id, UUID mechanicId) {
        UUID orgId = TenantContext.getOrganizationId();
        JobCard jc = jobCardRepo.findByIdAndOrganizationId(id, orgId)
                .orElseThrow(() -> new ResourceNotFoundException("Job card not found"));
        User mech = userRepo.findByIdAndOrganizationId(mechanicId, orgId)
                .orElseThrow(() -> new ResourceNotFoundException("Mechanic not found"));
        jc.setAssignedMechanicId(mechanicId);
        jobCardRepo.save(jc);
        recordStatusChange(jc, jc.getStatus().name(), jc.getStatus().name(), "Assigned mechanic: " + mech.getFullName());
        auditService.log("JOBCARD_MECHANIC_ASSIGNED", "JOB_CARD", jc.getId().toString(),
                "Assigned mechanic " + mech.getFullName() + " to " + jc.getJobCardNumber());
        return buildDetail(jc);
    }

    @Transactional
    public JobCardDetailDto addComplaint(UUID id, String text, String severity) {
        UUID orgId = TenantContext.getOrganizationId();
        JobCard jc = jobCardRepo.findByIdAndOrganizationId(id, orgId)
                .orElseThrow(() -> new ResourceNotFoundException("Job card not found"));
        JobCardComplaint c = new JobCardComplaint();
        c.setOrganizationId(orgId);
        c.setJobCardId(jc.getId());
        c.setComplaintText(text.trim());
        c.setSeverity(severity != null ? severity.toUpperCase() : "MEDIUM");
        c.setRecordedBy(TenantContext.getUserId());
        complaintRepo.save(c);
        return buildDetail(jc);
    }

    @Transactional
    public JobCardDetailDto addInspection(UUID id, String findings, String checklistJson) {
        UUID orgId = TenantContext.getOrganizationId();
        JobCard jc = jobCardRepo.findByIdAndOrganizationId(id, orgId)
                .orElseThrow(() -> new ResourceNotFoundException("Job card not found"));
        Inspection ins = new Inspection();
        ins.setOrganizationId(orgId);
        ins.setBranchId(jc.getBranchId());
        ins.setJobCardId(jc.getId());
        ins.setInspectorId(TenantContext.getUserId());
        ins.setFindings(findings.trim());
        ins.setChecklistJson(checklistJson);
        inspectionRepo.save(ins);

        if (jc.getStatus() == JobStatus.VEHICLE_RECEIVED || jc.getStatus() == JobStatus.INSPECTION_PENDING) {
            String prev = jc.getStatus().name();
            jc.setStatus(JobStatus.DIAGNOSIS_IN_PROGRESS);
            jobCardRepo.save(jc);
            recordStatusChange(jc, prev, JobStatus.DIAGNOSIS_IN_PROGRESS.name(), "Inspection recorded");
        }
        return buildDetail(jc);
    }

    @Transactional
    public JobCardDetailDto addDiagnosis(UUID id, String title, String details, String confidenceStatus, UUID parentDiagnosisId) {
        UUID orgId = TenantContext.getOrganizationId();
        JobCard jc = jobCardRepo.findByIdAndOrganizationId(id, orgId)
                .orElseThrow(() -> new ResourceNotFoundException("Job card not found"));

        int version = 1;
        if (parentDiagnosisId != null) {
            Diagnosis parent = diagnosisRepo.findByIdAndOrganizationId(parentDiagnosisId, orgId)
                    .orElseThrow(() -> new ResourceNotFoundException("Parent diagnosis not found"));
            version = parent.getVersionNumber() + 1;
        }
        String conf = confidenceStatus != null ? confidenceStatus.toUpperCase() : "SUSPECTED";
        if (!Set.of("SUSPECTED", "CONFIRMED", "UNRESOLVED").contains(conf)) {
            throw new BusinessException("INVALID_CONFIDENCE", "Confidence must be SUSPECTED, CONFIRMED, or UNRESOLVED");
        }

        Diagnosis diag = new Diagnosis();
        diag.setOrganizationId(orgId);
        diag.setBranchId(jc.getBranchId());
        diag.setJobCardId(jc.getId());
        diag.setVersionNumber(version);
        diag.setParentDiagnosisId(parentDiagnosisId);
        diag.setTitle(title.trim());
        diag.setDetails(details.trim());
        diag.setConfidenceStatus(conf);
        diag.setDiagnosedBy(TenantContext.getUserId());
        diagnosisRepo.save(diag);

        auditService.log("DIAGNOSIS_RECORDED", "JOB_CARD", jc.getId().toString(),
                "Diagnosis v" + version + " [" + conf + "] recorded on " + jc.getJobCardNumber());
        return buildDetail(jc);
    }

    @Transactional
    public JobCardDetailDto addRepair(UUID id, UUID diagnosisId, String description, String additionalFindings,
                                      String qualityCheckNotes, String warrantyInfo, boolean markCompleted) {
        UUID orgId = TenantContext.getOrganizationId();
        JobCard jc = jobCardRepo.findByIdAndOrganizationId(id, orgId)
                .orElseThrow(() -> new ResourceNotFoundException("Job card not found"));

        RepairRecord rep = new RepairRecord();
        rep.setOrganizationId(orgId);
        rep.setBranchId(jc.getBranchId());
        rep.setJobCardId(jc.getId());
        rep.setDiagnosisId(diagnosisId);
        rep.setMechanicId(TenantContext.getUserId());
        rep.setDescription(description.trim());
        rep.setAdditionalFindings(additionalFindings);
        rep.setQualityCheckNotes(qualityCheckNotes);
        rep.setWarrantyInfo(warrantyInfo);
        rep.setStartedAt(Instant.now());
        if (markCompleted) {
            rep.setCompletedAt(Instant.now());
        }
        repairRepo.save(rep);

        auditService.log("REPAIR_RECORDED", "JOB_CARD", jc.getId().toString(),
                "Recorded repair on " + jc.getJobCardNumber());
        return buildDetail(jc);
    }

    @Transactional
    public JobCardDetailDto issuePart(UUID id, UUID sparePartId, String manualPartName, BigDecimal quantity, BigDecimal overrideUnitPrice) {
        UUID orgId = TenantContext.getOrganizationId();
        JobCard jc = jobCardRepo.findByIdAndOrganizationId(id, orgId)
                .orElseThrow(() -> new ResourceNotFoundException("Job card not found"));

        BigDecimal qty = quantity != null ? quantity : BigDecimal.ONE;
        String partName;
        BigDecimal unitPrice;

        if (sparePartId != null) {
            SparePart sp = sparePartRepo.findByIdAndOrganizationId(sparePartId, orgId)
                    .orElseThrow(() -> new ResourceNotFoundException("Spare part not found"));
            inventoryService.recordMovement(
                    orgId, jc.getBranchId(), sparePartId, "ISSUE", qty, sp.getPurchasePrice(),
                    "JOB_CARD", jc.getId(), null, null, "Issued to " + jc.getJobCardNumber()
            );
            partName = !isBlank(manualPartName) ? manualPartName.trim() : sp.getName();
            unitPrice = overrideUnitPrice != null ? overrideUnitPrice : sp.getSellingPrice();
        } else {
            if (isBlank(manualPartName)) {
                throw new BusinessException("PART_NAME_REQUIRED", "Enter a spare part name or select one from suggestions");
            }
            partName = manualPartName.trim();
            unitPrice = overrideUnitPrice != null ? overrideUnitPrice : BigDecimal.ZERO;
        }

        if (unitPrice.compareTo(BigDecimal.ZERO) < 0) {
            throw new BusinessException("INVALID_PRICE", "Price cannot be negative");
        }
        BigDecimal total = unitPrice.multiply(qty).setScale(2, RoundingMode.HALF_UP);

        JobCardPart jcp = new JobCardPart();
        jcp.setOrganizationId(orgId);
        jcp.setBranchId(jc.getBranchId());
        jcp.setJobCardId(jc.getId());
        jcp.setSparePartId(sparePartId);
        jcp.setPartNameSnapshot(partName);
        jcp.setQuantity(qty);
        jcp.setUnitPrice(unitPrice.setScale(2, RoundingMode.HALF_UP));
        jcp.setTaxRate(BigDecimal.ZERO);
        jcp.setTotalAmount(total);
        jcp.setIssuedBy(TenantContext.getUserId());
        partRepo.save(jcp);

        recalculateEstimate(jc);
        return buildDetail(jc);
    }

    @Transactional
    public JobCardDetailDto addLabour(UUID id, UUID serviceId, String workCategory, String description, BigDecimal hours, BigDecimal unitPrice) {
        UUID orgId = TenantContext.getOrganizationId();
        JobCard jc = jobCardRepo.findByIdAndOrganizationId(id, orgId)
                .orElseThrow(() -> new ResourceNotFoundException("Job card not found"));

        String cat = workCategory != null && !workCategory.isBlank() ? workCategory.trim().toUpperCase() : "LABOUR";
        if (!Set.of("LABOUR", "WELDING", "ENGINEERING").contains(cat)) {
            cat = "LABOUR";
        }

        String desc = description;
        BigDecimal price = unitPrice;
        if (serviceId != null) {
            ServiceItem si = serviceItemRepo.findByIdAndOrganizationId(serviceId, orgId)
                    .orElseThrow(() -> new ResourceNotFoundException("Service not found"));
            if (isBlank(desc)) desc = si.getName();
            if (price == null) price = si.getLabourPrice();
        }
        if (isBlank(desc)) {
            throw new BusinessException("DESCRIPTION_REQUIRED", "Work description is required");
        }
        if (price == null) {
            price = BigDecimal.ZERO;
        }
        if (price.compareTo(BigDecimal.ZERO) < 0) {
            throw new BusinessException("INVALID_PRICE", "Price cannot be negative");
        }
        BigDecimal hrs = hours != null ? hours : BigDecimal.ONE;
        BigDecimal total = price.multiply(hrs).setScale(2, RoundingMode.HALF_UP);

        JobCardLabour jcl = new JobCardLabour();
        jcl.setOrganizationId(orgId);
        jcl.setBranchId(jc.getBranchId());
        jcl.setJobCardId(jc.getId());
        jcl.setServiceId(serviceId);
        jcl.setWorkCategory(cat);
        jcl.setDescription(desc.trim());
        jcl.setMechanicId(jc.getAssignedMechanicId());
        jcl.setHours(hrs);
        jcl.setUnitPrice(price.setScale(2, RoundingMode.HALF_UP));
        jcl.setTaxRate(BigDecimal.ZERO);
        jcl.setTotalAmount(total);
        labourRepo.save(jcl);

        recalculateEstimate(jc);
        return buildDetail(jc);
    }

    @Transactional
    public JobCardDetailDto toggleComplaintComplete(UUID jobCardId, UUID complaintId, boolean completed) {
        UUID orgId = TenantContext.getOrganizationId();
        JobCard jc = jobCardRepo.findByIdAndOrganizationId(jobCardId, orgId)
                .orElseThrow(() -> new ResourceNotFoundException("Job card not found"));
        JobCardComplaint c = complaintRepo.findById(complaintId)
                .filter(x -> x.getJobCardId().equals(jc.getId()) && x.getOrganizationId().equals(orgId))
                .orElseThrow(() -> new ResourceNotFoundException("Complaint not found"));
        c.setCompleted(completed);
        c.setCompletedAt(completed ? Instant.now() : null);
        complaintRepo.save(c);
        return buildDetail(jc);
    }

    @Transactional
    public JobCardDetailDto deleteComplaint(UUID jobCardId, UUID complaintId) {
        UUID orgId = TenantContext.getOrganizationId();
        JobCard jc = jobCardRepo.findByIdAndOrganizationId(jobCardId, orgId)
                .orElseThrow(() -> new ResourceNotFoundException("Job card not found"));
        JobCardComplaint c = complaintRepo.findById(complaintId)
                .filter(x -> x.getJobCardId().equals(jc.getId()) && x.getOrganizationId().equals(orgId))
                .orElseThrow(() -> new ResourceNotFoundException("Complaint not found"));
        complaintRepo.delete(c);
        return buildDetail(jc);
    }

    @Transactional
    public JobCardDetailDto togglePartComplete(UUID jobCardId, UUID partId, boolean completed) {
        UUID orgId = TenantContext.getOrganizationId();
        JobCard jc = jobCardRepo.findByIdAndOrganizationId(jobCardId, orgId)
                .orElseThrow(() -> new ResourceNotFoundException("Job card not found"));
        JobCardPart p = partRepo.findById(partId)
                .filter(x -> x.getJobCardId().equals(jc.getId()) && x.getOrganizationId().equals(orgId))
                .orElseThrow(() -> new ResourceNotFoundException("Part item not found"));
        p.setCompleted(completed);
        p.setCompletedAt(completed ? Instant.now() : null);
        partRepo.save(p);
        return buildDetail(jc);
    }

    @Transactional
    public JobCardDetailDto deletePart(UUID jobCardId, UUID partId) {
        UUID orgId = TenantContext.getOrganizationId();
        JobCard jc = jobCardRepo.findByIdAndOrganizationId(jobCardId, orgId)
                .orElseThrow(() -> new ResourceNotFoundException("Job card not found"));
        JobCardPart p = partRepo.findById(partId)
                .filter(x -> x.getJobCardId().equals(jc.getId()) && x.getOrganizationId().equals(orgId))
                .orElseThrow(() -> new ResourceNotFoundException("Part item not found"));
        partRepo.delete(p);
        recalculateEstimate(jc);
        return buildDetail(jc);
    }

    @Transactional
    public JobCardDetailDto toggleLabourComplete(UUID jobCardId, UUID labourId, boolean completed) {
        UUID orgId = TenantContext.getOrganizationId();
        JobCard jc = jobCardRepo.findByIdAndOrganizationId(jobCardId, orgId)
                .orElseThrow(() -> new ResourceNotFoundException("Job card not found"));
        JobCardLabour l = labourRepo.findById(labourId)
                .filter(x -> x.getJobCardId().equals(jc.getId()) && x.getOrganizationId().equals(orgId))
                .orElseThrow(() -> new ResourceNotFoundException("Work item not found"));
        l.setCompleted(completed);
        l.setCompletedAt(completed ? Instant.now() : null);
        labourRepo.save(l);
        return buildDetail(jc);
    }

    @Transactional
    public JobCardDetailDto deleteLabour(UUID jobCardId, UUID labourId) {
        UUID orgId = TenantContext.getOrganizationId();
        JobCard jc = jobCardRepo.findByIdAndOrganizationId(jobCardId, orgId)
                .orElseThrow(() -> new ResourceNotFoundException("Job card not found"));
        JobCardLabour l = labourRepo.findById(labourId)
                .filter(x -> x.getJobCardId().equals(jc.getId()) && x.getOrganizationId().equals(orgId))
                .orElseThrow(() -> new ResourceNotFoundException("Work item not found"));
        labourRepo.delete(l);
        recalculateEstimate(jc);
        return buildDetail(jc);
    }

    @Transactional(readOnly = true)
    public ItemSuggestionsDto getSuggestions() {
        UUID orgId = TenantContext.getOrganizationId();
        Map<String, SuggestionOption> partsMap = new LinkedHashMap<>();
        sparePartRepo.findByOrganizationIdOrderByNameAsc(orgId).forEach(sp ->
                partsMap.put(sp.getName().toLowerCase(), new SuggestionOption(sp.getName(), sp.getSellingPrice(), sp.getId())));
        partRepo.findAll().stream()
                .filter(p -> p.getOrganizationId().equals(orgId) && p.getPartNameSnapshot() != null)
                .forEach(p -> partsMap.putIfAbsent(p.getPartNameSnapshot().toLowerCase(),
                        new SuggestionOption(p.getPartNameSnapshot(), p.getUnitPrice(), null)));

        Map<String, SuggestionOption> labourMap = new LinkedHashMap<>();
        Map<String, SuggestionOption> weldingMap = new LinkedHashMap<>();
        Map<String, SuggestionOption> engineeringMap = new LinkedHashMap<>();

        serviceItemRepo.findByOrganizationIdOrderByNameAsc(orgId).forEach(si ->
                labourMap.put(si.getName().toLowerCase(), new SuggestionOption(si.getName(), si.getLabourPrice(), si.getId())));

        labourRepo.findAll().stream()
                .filter(l -> l.getOrganizationId().equals(orgId) && l.getDescription() != null)
                .forEach(l -> {
                    String cat = l.getWorkCategory() != null ? l.getWorkCategory().toUpperCase() : "LABOUR";
                    Map<String, SuggestionOption> target = switch (cat) {
                        case "WELDING" -> weldingMap;
                        case "ENGINEERING" -> engineeringMap;
                        default -> labourMap;
                    };
                    target.putIfAbsent(l.getDescription().toLowerCase(),
                            new SuggestionOption(l.getDescription(), l.getUnitPrice(), null));
                });

        return new ItemSuggestionsDto(
                new ArrayList<>(partsMap.values()),
                new ArrayList<>(weldingMap.values()),
                new ArrayList<>(engineeringMap.values()),
                new ArrayList<>(labourMap.values())
        );
    }

    @Transactional
    public JobCardDetailDto recordApproval(UUID id, boolean approved, String approvedByName, String remarks) {
        UUID orgId = TenantContext.getOrganizationId();
        JobCard jc = jobCardRepo.findByIdAndOrganizationId(id, orgId)
                .orElseThrow(() -> new ResourceNotFoundException("Job card not found"));

        jc.setApprovalStatus(approved ? "APPROVED" : "REJECTED");
        jc.setApprovedAt(Instant.now());
        jc.setApprovedByName(approvedByName != null && !approvedByName.isBlank() ? approvedByName : "Customer");
        String prev = jc.getStatus().name();
        if (approved && (jc.getStatus() == JobStatus.WAITING_FOR_CUSTOMER_APPROVAL
                || jc.getStatus() == JobStatus.ESTIMATE_PENDING
                || jc.getStatus() == JobStatus.DIAGNOSIS_IN_PROGRESS)) {
            jc.setStatus(JobStatus.APPROVED);
        }
        jobCardRepo.save(jc);
        recordStatusChange(jc, prev, jc.getStatus().name(),
                (approved ? "Customer approved: " : "Customer rejected: ") + (remarks != null ? remarks : ""));
        auditService.log("JOBCARD_APPROVAL", "JOB_CARD", jc.getId().toString(),
                jc.getJobCardNumber() + " approval=" + jc.getApprovalStatus());
        return buildDetail(jc);
    }

    private String resolveCustomerMode(CreateJobCardRequest req) {
        if (req.customerMode() != null && !req.customerMode().isBlank()) {
            return req.customerMode().trim().toUpperCase();
        }
        if (req.customerId() != null) return "EXISTING";
        if (req.customerInput() != null) return "JOB_CARD_ONLY";
        return "EXISTING";
    }

    private String resolveVehicleMode(CreateJobCardRequest req) {
        if (req.vehicleMode() != null && !req.vehicleMode().isBlank()) {
            return req.vehicleMode().trim().toUpperCase();
        }
        if (req.vehicleId() != null) return "EXISTING";
        if (req.vehicleInput() != null) return "JOB_CARD_ONLY";
        return "EXISTING";
    }

    private CustomerIntake requireCustomerIntake(CustomerIntake ci) {
        if (ci == null || isBlank(ci.fullName())) {
            throw new BusinessException("CUSTOMER_NAME_REQUIRED", "Customer name is required");
        }
        String mobile = normalizeMobile(ci.primaryMobile());
        if (mobile != null && (mobile.length() < 8 || mobile.length() > 18)) {
            throw new BusinessException("INVALID_MOBILE", "Enter a valid mobile number (8-18 digits)");
        }
        return ci;
    }

    private Customer createQuickCustomer(UUID orgId, UUID branchId, CustomerIntake ci, String mobile) {
        Customer c = new Customer();
        c.setOrganizationId(orgId);
        c.setPrimaryBranchId(branchId);
        c.setFullName(ci.fullName().trim());
        c.setPrimaryMobile(mobile);
        c.setAltMobile(!isBlank(ci.altMobile()) ? normalizeMobile(ci.altMobile()) : null);
        c.setEmail(!isBlank(ci.email()) ? ci.email().trim() : null);
        c.setAddress(!isBlank(ci.address()) ? ci.address().trim() : null);
        c.setCity(!isBlank(ci.city()) ? ci.city().trim() : null);
        c.setState(!isBlank(ci.state()) ? ci.state().trim() : null);
        c.setPostalCode(!isBlank(ci.postalCode()) ? ci.postalCode().trim() : null);
        c.setNotes(!isBlank(ci.notes()) ? ci.notes().trim() : null);
        boolean complete = c.getEmail() != null || c.getAddress() != null || c.getCity() != null;
        c.setIncomplete(!complete);
        c = customerRepo.save(c);

        CustomerConsent consent = new CustomerConsent();
        consent.setOrganizationId(orgId);
        consent.setCustomerId(c.getId());
        consent.setConsentType("SERVICE_UPDATES");
        consent.setGranted(true);
        consent.setGrantedAt(Instant.now());
        consent.setSource("JOB_CARD_QUICK_INTAKE");
        consentRepo.save(consent);

        auditService.log("CUSTOMER_QUICK_CREATED", "CUSTOMER", c.getId().toString(),
                "Quick-registered customer " + c.getFullName() + " (" + c.getPrimaryMobile() + ")");
        return c;
    }

    private Vehicle createQuickVehicle(UUID orgId, UUID customerId, VehicleIntake vi) {
        categoryRepo.findByIdAndOrganizationId(vi.categoryId(), orgId)
                .orElseThrow(() -> new ResourceNotFoundException("Vehicle category not found"));
        brandRepo.findByIdAndOrganizationId(vi.brandId(), orgId)
                .orElseThrow(() -> new ResourceNotFoundException("Vehicle brand not found"));
        if (vi.modelId() != null) {
            modelRepo.findByIdAndOrganizationId(vi.modelId(), orgId)
                    .orElseThrow(() -> new ResourceNotFoundException("Vehicle model not found"));
        }

        String norm = Vehicle.normalizeRegNo(vi.registrationNumber());
        if (!norm.isBlank() && vehicleRepo.existsByOrganizationIdAndRegistrationNumberNormalized(orgId, norm)) {
            throw new ConflictException("Vehicle with registration number " + vi.registrationNumber() + " already exists");
        }

        Vehicle v = new Vehicle();
        v.setOrganizationId(orgId);
        v.setCustomerId(customerId);
        v.setCategoryId(vi.categoryId());
        v.setBrandId(vi.brandId());
        v.setModelId(vi.modelId());
        v.setRegistrationNumber(Vehicle.formatRegNo(vi.registrationNumber()));
        v.setRegistrationNumberNormalized(!norm.isBlank() ? norm : null);
        v.setVariant(!isBlank(vi.variant()) ? vi.variant().trim() : null);
        v.setManufacturingYear(vi.manufacturingYear());
        v.setFuelType(!isBlank(vi.fuelType()) ? vi.fuelType().trim() : null);
        v.setColour(!isBlank(vi.colour()) ? vi.colour().trim() : null);
        v.setVinNumber(!isBlank(vi.vinNumber()) ? vi.vinNumber().trim() : null);
        v.setEngineNumber(!isBlank(vi.engineNumber()) ? vi.engineNumber().trim() : null);
        v.setCurrentOdometer(vi.currentOdometer() != null ? vi.currentOdometer() : 0);
        v.setNotes(!isBlank(vi.notes()) ? vi.notes().trim() : null);
        boolean complete = customerId != null && vi.modelId() != null && !norm.isBlank();
        v.setIncomplete(!complete);
        v = vehicleRepo.save(v);

        auditService.log("VEHICLE_QUICK_CREATED", "VEHICLE", v.getId().toString(),
                "Quick-registered vehicle " + (v.getRegistrationNumber() != null ? v.getRegistrationNumber() : "(No Reg)"));
        return v;
    }

    private void populateCustomerSnapshot(JobCard jc, Customer customer, CustomerIntake ci) {
        if (customer != null) {
            jc.setCustomerNameSnapshot(customer.getFullName());
            jc.setCustomerMobileSnapshot(customer.getPrimaryMobile());
            jc.setCustomerAltMobileSnapshot(customer.getAltMobile());
            jc.setCustomerEmailSnapshot(customer.getEmail());
            jc.setCustomerAddressSnapshot(customer.getAddress());
            jc.setCustomerCitySnapshot(customer.getCity());
            jc.setCustomerStateSnapshot(customer.getState());
            jc.setCustomerPostalCodeSnapshot(customer.getPostalCode());
            jc.setCustomerNotesSnapshot(customer.getNotes());
        } else if (ci != null) {
            jc.setCustomerNameSnapshot(ci.fullName().trim());
            jc.setCustomerMobileSnapshot(normalizeMobile(ci.primaryMobile()));
            jc.setCustomerAltMobileSnapshot(!isBlank(ci.altMobile()) ? normalizeMobile(ci.altMobile()) : null);
            jc.setCustomerEmailSnapshot(!isBlank(ci.email()) ? ci.email().trim() : null);
            jc.setCustomerAddressSnapshot(!isBlank(ci.address()) ? ci.address().trim() : null);
            jc.setCustomerCitySnapshot(!isBlank(ci.city()) ? ci.city().trim() : null);
            jc.setCustomerStateSnapshot(!isBlank(ci.state()) ? ci.state().trim() : null);
            jc.setCustomerPostalCodeSnapshot(!isBlank(ci.postalCode()) ? ci.postalCode().trim() : null);
            jc.setCustomerNotesSnapshot(!isBlank(ci.notes()) ? ci.notes().trim() : null);
        }
    }

    private void populateVehicleSnapshot(JobCard jc, UUID orgId, Vehicle vehicle, VehicleIntake vi) {
        if (vehicle != null) {
            jc.setVehicleCategoryId(vehicle.getCategoryId());
            jc.setVehicleBrandId(vehicle.getBrandId());
            jc.setVehicleModelId(vehicle.getModelId());
            jc.setVehicleCategorySnapshot(categoryRepo.findById(vehicle.getCategoryId()).map(VehicleCategory::getName).orElse(null));
            jc.setVehicleBrandSnapshot(brandRepo.findById(vehicle.getBrandId()).map(VehicleBrand::getName).orElse(null));
            jc.setVehicleModelSnapshot(vehicle.getModelId() != null
                    ? modelRepo.findById(vehicle.getModelId()).map(VehicleModel::getName).orElse(null)
                    : (vi != null && !isBlank(vi.modelName()) ? vi.modelName().trim() : null));
            jc.setVehicleRegistrationSnapshot(Vehicle.formatRegNo(vehicle.getRegistrationNumber()));
            jc.setVehicleRegistrationNormalized(vehicle.getRegistrationNumberNormalized());
            jc.setVehicleVariantSnapshot(vehicle.getVariant());
            jc.setVehicleYearSnapshot(vehicle.getManufacturingYear());
            jc.setVehicleFuelTypeSnapshot(vehicle.getFuelType());
            jc.setVehicleColourSnapshot(vehicle.getColour());
            jc.setVehicleVinSnapshot(vehicle.getVinNumber());
            jc.setVehicleEngineSnapshot(vehicle.getEngineNumber());
        } else if (vi != null) {
            jc.setVehicleCategoryId(vi.categoryId());
            jc.setVehicleBrandId(vi.brandId());
            jc.setVehicleModelId(vi.modelId());
            String catName = vi.categoryId() != null
                    ? categoryRepo.findByIdAndOrganizationId(vi.categoryId(), orgId).map(VehicleCategory::getName).orElse(vi.categoryName())
                    : vi.categoryName();
            String brandName = vi.brandId() != null
                    ? brandRepo.findByIdAndOrganizationId(vi.brandId(), orgId).map(VehicleBrand::getName).orElse(vi.brandName())
                    : vi.brandName();
            String modelName = vi.modelId() != null
                    ? modelRepo.findByIdAndOrganizationId(vi.modelId(), orgId).map(VehicleModel::getName).orElse(vi.modelName())
                    : vi.modelName();
            jc.setVehicleCategorySnapshot(catName);
            jc.setVehicleBrandSnapshot(brandName);
            jc.setVehicleModelSnapshot(modelName);
            if (!isBlank(vi.registrationNumber())) {
                String reg = Vehicle.formatRegNo(vi.registrationNumber());
                String norm = Vehicle.normalizeRegNo(reg);
                jc.setVehicleRegistrationSnapshot(reg);
                jc.setVehicleRegistrationNormalized(!norm.isBlank() ? norm : null);
            }
            jc.setVehicleVariantSnapshot(vi.variant());
            jc.setVehicleYearSnapshot(vi.manufacturingYear());
            jc.setVehicleFuelTypeSnapshot(vi.fuelType());
            jc.setVehicleColourSnapshot(vi.colour());
            jc.setVehicleVinSnapshot(vi.vinNumber());
            jc.setVehicleEngineSnapshot(vi.engineNumber());
        }
    }

    private String normalizeMobile(String raw) {
        if (raw == null || raw.isBlank()) return null;
        String cleaned = raw.replaceAll("[^0-9+]", "");
        return cleaned.isBlank() ? null : cleaned;
    }

    private boolean isBlank(String s) {
        return s == null || s.isBlank();
    }

    private void recalculateEstimate(JobCard jc) {
        BigDecimal partsSum = partRepo.findByJobCardIdOrderByIssuedAtAsc(jc.getId()).stream()
                .map(JobCardPart::getTotalAmount).reduce(BigDecimal.ZERO, BigDecimal::add);
        BigDecimal labourSum = labourRepo.findByJobCardIdOrderByCreatedAtAsc(jc.getId()).stream()
                .map(JobCardLabour::getTotalAmount).reduce(BigDecimal.ZERO, BigDecimal::add);
        jc.setEstimateAmount(partsSum.add(labourSum).setScale(2, RoundingMode.HALF_UP));
        jobCardRepo.save(jc);
    }

    private void recordStatusChange(JobCard jc, String from, String to, String remarks) {
        JobStatusHistory h = new JobStatusHistory();
        h.setOrganizationId(jc.getOrganizationId());
        h.setBranchId(jc.getBranchId());
        h.setJobCardId(jc.getId());
        h.setFromStatus(from);
        h.setToStatus(to);
        h.setChangedBy(TenantContext.getUserId());
        h.setRemarks(remarks);
        statusHistoryRepo.save(h);
    }

    private boolean canViewFinancialFields() {
        return TenantContext.hasPermission("INVOICE_READ")
                || TenantContext.hasPermission("ESTIMATE_MANAGE")
                || TenantContext.hasPermission("REPORT_VIEW_FINANCIAL");
    }

    private JobCardSummaryDto toSummary(JobCard jc) {
        Customer c = jc.getCustomerId() != null ? customerRepo.findById(jc.getCustomerId()).orElse(null) : null;
        Vehicle v = jc.getVehicleId() != null ? vehicleRepo.findById(jc.getVehicleId()).orElse(null) : null;
        String brand = v != null
                ? brandRepo.findById(v.getBrandId()).map(VehicleBrand::getName).orElse("")
                : (jc.getVehicleBrandSnapshot() != null ? jc.getVehicleBrandSnapshot() : "");
        String model = v != null
                ? (v.getModelId() != null ? modelRepo.findById(v.getModelId()).map(VehicleModel::getName).orElse("") : "")
                : (jc.getVehicleModelSnapshot() != null ? jc.getVehicleModelSnapshot() : "");
        String regNo = v != null
                ? (v.getRegistrationNumber() != null ? Vehicle.formatRegNo(v.getRegistrationNumber()) : "Unregistered")
                : (jc.getVehicleRegistrationSnapshot() != null ? Vehicle.formatRegNo(jc.getVehicleRegistrationSnapshot()) : "Unregistered");
        String mechName = jc.getAssignedMechanicId() != null
                ? userRepo.findById(jc.getAssignedMechanicId()).map(User::getFullName).orElse("")
                : "";
        return new JobCardSummaryDto(
                jc.getId(), jc.getJobCardNumber(),
                jc.getCustomerId(),
                c != null ? c.getFullName() : (jc.getCustomerNameSnapshot() != null ? jc.getCustomerNameSnapshot() : "Walk-in"),
                c != null ? c.getPrimaryMobile() : (jc.getCustomerMobileSnapshot() != null ? jc.getCustomerMobileSnapshot() : ""),
                c != null,
                c != null && c.isIncomplete(),
                jc.getVehicleId(),
                regNo,
                (brand + " " + model).trim(),
                v != null,
                v != null && v.isIncomplete(),
                jc.getOdometerReading(),
                jc.getAssignedMechanicId(), mechName,
                canViewFinancialFields() ? jc.getEstimateAmount() : null,
                jc.getApprovalStatus(), jc.getStatus().name(), jc.getArrivalAt(), jc.getDeliveredAt()
        );
    }

    private JobCardDetailDto buildDetail(JobCard jc) {
        JobCardSummaryDto summary = toSummary(jc);
        boolean showMoney = canViewFinancialFields();
        boolean showSensitive = TenantContext.hasPermission("VEHICLE_SENSITIVE_VIEW");
        Map<UUID, String> userNames = new HashMap<>();
        userRepo.findByOrganizationIdOrderByFullNameAsc(jc.getOrganizationId())
                .forEach(u -> userNames.put(u.getId(), u.getFullName()));

        var complaints = complaintRepo.findByJobCardIdOrderByCreatedAtAsc(jc.getId()).stream()
                .map(c -> new ComplaintDto(c.getId(), c.getComplaintText(), c.getSeverity(), c.isCompleted(), c.getCompletedAt(), c.getCreatedAt())).toList();
        var inspections = inspectionRepo.findByJobCardIdOrderByInspectedAtDesc(jc.getId()).stream()
                .map(i -> new InspectionDto(i.getId(), i.getFindings(), i.getChecklistJson(),
                        userNames.getOrDefault(i.getInspectorId(), ""), i.getInspectedAt())).toList();
        var diagnoses = diagnosisRepo.findByJobCardIdOrderByDiagnosedAtDesc(jc.getId()).stream()
                .map(d -> new DiagnosisDto(d.getId(), d.getVersionNumber(), d.getParentDiagnosisId(),
                        d.getTitle(), d.getDetails(), d.getConfidenceStatus(),
                        userNames.getOrDefault(d.getDiagnosedBy(), ""), d.getDiagnosedAt())).toList();
        var repairs = repairRepo.findByJobCardIdOrderByCreatedAtDesc(jc.getId()).stream()
                .map(r -> new RepairDto(r.getId(), r.getDiagnosisId(), r.getDescription(), r.getAdditionalFindings(),
                        r.getQualityCheckNotes(), r.getWarrantyInfo(),
                        userNames.getOrDefault(r.getMechanicId(), ""), r.getCompletedAt(), r.getCreatedAt())).toList();
        var partEntities = partRepo.findByJobCardIdOrderByIssuedAtAsc(jc.getId());
        var parts = partEntities.stream()
                .map(p -> new PartLineDto(p.getId(), p.getSparePartId(), p.getPartNameSnapshot(), p.getQuantity(),
                        showMoney ? p.getUnitPrice() : null, showMoney ? BigDecimal.ZERO : null,
                        showMoney ? p.getTotalAmount() : null, p.isCompleted(), p.getCompletedAt(), p.getIssuedAt())).toList();
        var labourEntities = labourRepo.findByJobCardIdOrderByCreatedAtAsc(jc.getId());
        var labour = labourEntities.stream()
                .map(l -> new LabourLineDto(l.getId(), l.getServiceId(),
                        l.getWorkCategory() != null ? l.getWorkCategory() : "LABOUR",
                        l.getDescription(), l.getHours(),
                        showMoney ? l.getUnitPrice() : null, showMoney ? BigDecimal.ZERO : null,
                        showMoney ? l.getTotalAmount() : null, l.isCompleted(), l.getCompletedAt())).toList();

        BigDecimal partsTotal = partEntities.stream().map(JobCardPart::getTotalAmount).reduce(BigDecimal.ZERO, BigDecimal::add).setScale(2, RoundingMode.HALF_UP);
        BigDecimal weldingTotal = labourEntities.stream().filter(l -> "WELDING".equalsIgnoreCase(l.getWorkCategory()))
                .map(JobCardLabour::getTotalAmount).reduce(BigDecimal.ZERO, BigDecimal::add).setScale(2, RoundingMode.HALF_UP);
        BigDecimal engineeringTotal = labourEntities.stream().filter(l -> "ENGINEERING".equalsIgnoreCase(l.getWorkCategory()))
                .map(JobCardLabour::getTotalAmount).reduce(BigDecimal.ZERO, BigDecimal::add).setScale(2, RoundingMode.HALF_UP);
        BigDecimal labourTotal = labourEntities.stream().filter(l -> l.getWorkCategory() == null || "LABOUR".equalsIgnoreCase(l.getWorkCategory()))
                .map(JobCardLabour::getTotalAmount).reduce(BigDecimal.ZERO, BigDecimal::add).setScale(2, RoundingMode.HALF_UP);
        BigDecimal grandTotal = partsTotal.add(weldingTotal).add(engineeringTotal).add(labourTotal).setScale(2, RoundingMode.HALF_UP);
        var timeline = statusHistoryRepo.findByJobCardIdOrderByChangedAtDesc(jc.getId()).stream()
                .map(h -> new StatusHistoryDto(h.getId(), h.getFromStatus(), h.getToStatus(),
                        userNames.getOrDefault(h.getChangedBy(), "System"), h.getRemarks(), h.getChangedAt())).toList();
        var attachments = attachmentRepo.findByOrganizationIdAndEntityTypeAndEntityIdOrderByCreatedAtDesc(
                        jc.getOrganizationId(), "JOB_CARD", jc.getId()).stream()
                .map(a -> new AttachmentMeta(a.getId(), a.getFileName(), a.getContentType(), a.getFileSize(), a.getCreatedAt())).toList();

        CustomerSnapshotDto custSnap = new CustomerSnapshotDto(
                jc.getCustomerNameSnapshot(), jc.getCustomerMobileSnapshot(), jc.getCustomerAltMobileSnapshot(),
                jc.getCustomerEmailSnapshot(), jc.getCustomerAddressSnapshot(), jc.getCustomerCitySnapshot(),
                jc.getCustomerStateSnapshot(), jc.getCustomerPostalCodeSnapshot(), jc.getCustomerNotesSnapshot()
        );
        VehicleSnapshotDto vehSnap = new VehicleSnapshotDto(
                jc.getVehicleCategoryId(), jc.getVehicleCategorySnapshot(),
                jc.getVehicleBrandId(), jc.getVehicleBrandSnapshot(),
                jc.getVehicleModelId(), jc.getVehicleModelSnapshot(),
                jc.getVehicleRegistrationSnapshot(), jc.getVehicleVariantSnapshot(),
                jc.getVehicleYearSnapshot(), jc.getVehicleFuelTypeSnapshot(), jc.getVehicleColourSnapshot(),
                showSensitive ? jc.getVehicleVinSnapshot() : maskSensitive(jc.getVehicleVinSnapshot()),
                showSensitive ? jc.getVehicleEngineSnapshot() : maskSensitive(jc.getVehicleEngineSnapshot())
        );

        return new JobCardDetailDto(
                summary, jc.getFuelLevel(), jc.getVehicleCondition(), jc.getExistingDamage(),
                jc.getInitialInspectionNotes(), jc.getEstimatedDeliveryAt(), jc.getApprovedByName(),
                jc.getApprovedAt(), jc.isOwnershipMismatchOverride(), jc.getOwnershipMismatchReason(),
                custSnap, vehSnap,
                complaints, inspections, diagnoses, repairs, parts, labour, timeline, attachments,
                showMoney ? partsTotal : null,
                showMoney ? weldingTotal : null,
                showMoney ? engineeringTotal : null,
                showMoney ? labourTotal : null,
                showMoney ? grandTotal : null
        );
    }

    private String maskSensitive(String value) {
        if (value == null || value.isBlank()) return null;
        if (value.length() <= 4) return "****";
        return "*".repeat(value.length() - 4) + value.substring(value.length() - 4);
    }

    public record ComplaintInput(String complaintText, String severity) {}

    public record CustomerIntake(
            String fullName, String primaryMobile, String altMobile, String email,
            String address, String city, String state, String postalCode, String notes,
            Boolean useExistingIfDuplicate
    ) {}

    public record VehicleIntake(
            UUID categoryId, String categoryName,
            UUID brandId, String brandName,
            UUID modelId, String modelName,
            String registrationNumber, String variant, Integer manufacturingYear,
            String fuelType, String colour, String vinNumber, String engineNumber,
            Integer currentOdometer, String notes
    ) {}

    public record CreateJobCardRequest(
            String customerMode,
            UUID customerId,
            CustomerIntake customerInput,
            String vehicleMode,
            UUID vehicleId,
            VehicleIntake vehicleInput,
            Boolean ownershipMismatchOverride,
            String ownershipMismatchReason,
            UUID serviceTypeId,
            Integer odometerReading, String fuelLevel,
            String vehicleCondition, String existingDamage, String initialInspectionNotes,
            UUID assignedMechanicId, Instant estimatedDeliveryAt, Boolean draft,
            String idempotencyKey,
            List<ComplaintInput> complaints
    ) {}

    public record LinkCustomerRequest(
            UUID existingCustomerId,
            String fullName, String primaryMobile, String altMobile, String email,
            String address, String city, String state, String postalCode, String notes,
            Boolean useExistingIfDuplicate, Boolean forceRelink
    ) {}

    public record LinkVehicleRequest(
            UUID existingVehicleId,
            UUID categoryId, UUID brandId, UUID modelId,
            String registrationNumber, String variant, Integer manufacturingYear,
            String fuelType, String colour, String vinNumber, String engineNumber,
            Integer currentOdometer, String notes,
            Boolean ownershipMismatchOverride, String ownershipMismatchReason, Boolean forceRelink
    ) {}

    public record CustomerSnapshotDto(
            String fullName, String primaryMobile, String altMobile, String email,
            String address, String city, String state, String postalCode, String notes
    ) {}

    public record VehicleSnapshotDto(
            UUID categoryId, String categoryName, UUID brandId, String brandName,
            UUID modelId, String modelName, String registrationNumber,
            String variant, Integer manufacturingYear, String fuelType, String colour,
            String vinNumber, String engineNumber
    ) {}

    public record JobCardSummaryDto(
            UUID id, String jobCardNumber,
            UUID customerId, String customerName, String customerMobile, boolean customerRegistered, boolean customerIncomplete,
            UUID vehicleId, String registrationNumber, String vehicleName, boolean vehicleRegistered, boolean vehicleIncomplete,
            int odometerReading, UUID assignedMechanicId, String assignedMechanicName, BigDecimal estimateAmount,
            String approvalStatus, String status, Instant arrivalAt, Instant deliveredAt
    ) {}

    public record ComplaintDto(UUID id, String complaintText, String severity, boolean completed, Instant completedAt, Instant createdAt) {}
    public record InspectionDto(UUID id, String findings, String checklistJson, String inspectorName, Instant inspectedAt) {}
    public record DiagnosisDto(UUID id, int versionNumber, UUID parentDiagnosisId, String title, String details,
                               String confidenceStatus, String diagnosedByName, Instant diagnosedAt) {}
    public record RepairDto(UUID id, UUID diagnosisId, String description, String additionalFindings,
                            String qualityCheckNotes, String warrantyInfo, String mechanicName,
                            Instant completedAt, Instant createdAt) {}
    public record PartLineDto(UUID id, UUID sparePartId, String partName, BigDecimal quantity,
                              BigDecimal unitPrice, BigDecimal taxRate, BigDecimal totalAmount,
                              boolean completed, Instant completedAt, Instant issuedAt) {}
    public record LabourLineDto(UUID id, UUID serviceId, String workCategory, String description, BigDecimal hours,
                                BigDecimal unitPrice, BigDecimal taxRate, BigDecimal totalAmount,
                                boolean completed, Instant completedAt) {}
    public record SuggestionOption(String label, BigDecimal price, UUID catalogId) {}
    public record ItemSuggestionsDto(
            List<SuggestionOption> parts,
            List<SuggestionOption> welding,
            List<SuggestionOption> engineering,
            List<SuggestionOption> labour
    ) {}
    public record StatusHistoryDto(UUID id, String fromStatus, String toStatus, String changedByName, String remarks, Instant changedAt) {}
    public record AttachmentMeta(UUID id, String fileName, String contentType, long fileSize, Instant createdAt) {}

    public record JobCardDetailDto(
            JobCardSummaryDto summary, String fuelLevel, String vehicleCondition, String existingDamage,
            String initialInspectionNotes, Instant estimatedDeliveryAt, String approvedByName, Instant approvedAt,
            boolean ownershipMismatchOverride, String ownershipMismatchReason,
            CustomerSnapshotDto customerSnapshot, VehicleSnapshotDto vehicleSnapshot,
            List<ComplaintDto> complaints, List<InspectionDto> inspections, List<DiagnosisDto> diagnoses,
            List<RepairDto> repairs, List<PartLineDto> parts, List<LabourLineDto> labour,
            List<StatusHistoryDto> timeline, List<AttachmentMeta> attachments,
            BigDecimal partsTotal, BigDecimal weldingTotal, BigDecimal engineeringTotal,
            BigDecimal labourTotal, BigDecimal grandTotal
    ) {}
}
