package com.vehiclecare360.identity;

import com.vehiclecare360.branch.Branch;
import com.vehiclecare360.branch.BranchRepository;
import com.vehiclecare360.organization.Organization;
import com.vehiclecare360.organization.OrganizationRepository;
import com.vehiclecare360.servicecatalog.*;
import com.vehiclecare360.vehicle.*;
import com.vehiclecare360.washmanagement.WashServiceItem;
import com.vehiclecare360.washmanagement.WashServiceItemRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.CommandLineRunner;
import org.springframework.core.annotation.Order;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.util.List;
import java.util.UUID;

@Component
@Order(1)
public class BootstrapAdminRunner implements CommandLineRunner {
    private static final Logger log = LoggerFactory.getLogger(BootstrapAdminRunner.class);

    private final boolean enabled;
    private final boolean seedCatalog;
    private final String orgName;
    private final String branchName;
    private final String adminName;
    private final String adminEmail;
    private final String adminPassword;
    private final OrganizationRepository organizationRepository;
    private final BranchRepository branchRepository;
    private final UserRepository userRepository;
    private final RoleRepository roleRepository;
    private final PasswordEncoder passwordEncoder;
    private final VehicleCategoryRepository vehicleCategoryRepo;
    private final VehicleBrandRepository vehicleBrandRepo;
    private final VehicleModelRepository vehicleModelRepo;
    private final TaxConfigurationRepository taxRepo;
    private final ServiceCategoryRepository serviceCatRepo;
    private final ServiceItemRepository serviceItemRepo;
    private final WashServiceItemRepository washServiceRepo;

    public BootstrapAdminRunner(
            @Value("${vc360.bootstrap.enabled:false}") boolean enabled,
            @Value("${vc360.bootstrap.seed-catalog:false}") boolean seedCatalog,
            @Value("${vc360.bootstrap.org-name:My Service Centre}") String orgName,
            @Value("${vc360.bootstrap.branch-name:Main Branch}") String branchName,
            @Value("${vc360.bootstrap.admin-name:Owner Admin}") String adminName,
            @Value("${vc360.bootstrap.admin-email:owner@example.com}") String adminEmail,
            @Value("${vc360.bootstrap.admin-password:}") String adminPassword,
            OrganizationRepository organizationRepository,
            BranchRepository branchRepository,
            UserRepository userRepository,
            RoleRepository roleRepository,
            PasswordEncoder passwordEncoder,
            VehicleCategoryRepository vehicleCategoryRepo,
            VehicleBrandRepository vehicleBrandRepo,
            VehicleModelRepository vehicleModelRepo,
            TaxConfigurationRepository taxRepo,
            ServiceCategoryRepository serviceCatRepo,
            ServiceItemRepository serviceItemRepo,
            WashServiceItemRepository washServiceRepo
    ) {
        this.enabled = enabled;
        this.seedCatalog = seedCatalog;
        this.orgName = orgName;
        this.branchName = branchName;
        this.adminName = adminName;
        this.adminEmail = adminEmail;
        this.adminPassword = adminPassword;
        this.organizationRepository = organizationRepository;
        this.branchRepository = branchRepository;
        this.userRepository = userRepository;
        this.roleRepository = roleRepository;
        this.passwordEncoder = passwordEncoder;
        this.vehicleCategoryRepo = vehicleCategoryRepo;
        this.vehicleBrandRepo = vehicleBrandRepo;
        this.vehicleModelRepo = vehicleModelRepo;
        this.taxRepo = taxRepo;
        this.serviceCatRepo = serviceCatRepo;
        this.serviceItemRepo = serviceItemRepo;
        this.washServiceRepo = washServiceRepo;
    }

    @Override
    @Transactional
    public void run(String... args) {
        if (!enabled || organizationRepository.count() > 0) {
            return;
        }
        if (adminPassword == null || adminPassword.length() < 8) {
            log.warn("VC360_BOOTSTRAP_ENABLED=true but VC360_BOOTSTRAP_ADMIN_PASSWORD is missing or < 8 chars; skipping bootstrap.");
            return;
        }
        Organization org = new Organization();
        org.setName(orgName);
        org.setLegalName(orgName);
        org = organizationRepository.save(org);

        Branch branch = new Branch();
        branch.setOrganizationId(org.getId());
        branch.setCode("MAIN");
        branch.setName(branchName);
        branch.setPrimary(true);
        branch = branchRepository.save(branch);

        Role ownerRole = roleRepository.findByCode("OWNER").orElseThrow();
        User owner = new User();
        owner.setOrganizationId(org.getId());
        owner.setPrimaryBranchId(branch.getId());
        owner.setFullName(adminName);
        owner.setEmail(adminEmail.toLowerCase());
        owner.setPasswordHash(passwordEncoder.encode(adminPassword));
        owner.getRoles().add(ownerRole);
        owner.getBranchIds().add(branch.getId());
        userRepository.save(owner);

        if (seedCatalog) {
            seedMasterCatalog(org.getId());
        }
        log.info("Bootstrapped initial organization '{}' and owner '{}'", org.getName(), owner.getEmail());
    }

    private void seedMasterCatalog(UUID orgId) {
        VehicleCategory twoW = saveCat(orgId, "TWO_WHEELER", "Two-Wheeler");
        VehicleCategory threeW = saveCat(orgId, "THREE_WHEELER", "Three-Wheeler");
        VehicleCategory fourW = saveCat(orgId, "FOUR_WHEELER", "Four-Wheeler");

        seedBrandModels(orgId, twoW.getId(), "Bajaj", List.of("Pulsar 150", "Pulsar NS200", "Dominar 400", "Platina 110"));
        seedBrandModels(orgId, twoW.getId(), "Honda", List.of("Activa 6G", "CB Shine", "Unicorn", "Hornet 2.0"));
        seedBrandModels(orgId, twoW.getId(), "KTM", List.of("Duke 200", "Duke 390", "RC 200"));
        seedBrandModels(orgId, twoW.getId(), "TVS", List.of("Apache RTR 160", "Jupiter", "NTORQ 125", "Raider"));
        seedBrandModels(orgId, twoW.getId(), "Hero", List.of("Splendor Plus", "HF Deluxe", "Xpulse 200"));
        seedBrandModels(orgId, twoW.getId(), "Yamaha", List.of("FZ-S V4", "MT-15", "R15 V4"));
        seedBrandModels(orgId, twoW.getId(), "Royal Enfield", List.of("Classic 350", "Hunter 350", "Himalayan 450"));
        seedBrandModels(orgId, threeW.getId(), "Bajaj Auto", List.of("RE Compact", "Maxima Z"));
        seedBrandModels(orgId, fourW.getId(), "Maruti Suzuki", List.of("Swift", "Baleno", "Brezza"));
        seedBrandModels(orgId, fourW.getId(), "Hyundai", List.of("i20", "Creta", "Grand i10 Nios"));

        TaxConfiguration gst0 = saveTax(orgId, "GST 0%", "GST0", "0.00", "0.00", "0.00", "0.00", "9987");
        TaxConfiguration gst18 = saveTax(orgId, "GST 18%", "GST18", "18.00", "9.00", "9.00", "18.00", "998714");
        saveTax(orgId, "GST 28%", "GST28", "28.00", "14.00", "14.00", "28.00", "8708");

        ServiceCategory gen = saveServiceCat(orgId, "GENERAL", "General Service");
        ServiceCategory eng = saveServiceCat(orgId, "ENGINE", "Engine & Oil");
        saveService(orgId, gen.getId(), twoW.getId(), gst18.getId(), "SVC-2W-GEN", "Two-Wheeler General Service", "650.00", 90);
        saveService(orgId, eng.getId(), twoW.getId(), gst18.getId(), "SVC-OIL-2W", "Engine Oil Replacement", "250.00", 30);
        saveService(orgId, gen.getId(), fourW.getId(), gst18.getId(), "SVC-4W-GEN", "Car Periodic Service", "1800.00", 180);

        saveWash(orgId, twoW.getId(), gst18.getId(), "WASH-2W-BASIC", "Bike Basic Wash", "120.00", 20);
        saveWash(orgId, twoW.getId(), gst18.getId(), "WASH-2W-FOAM", "Bike Foam Wash", "220.00", 30);
        saveWash(orgId, fourW.getId(), gst18.getId(), "WASH-4W-FOAM", "Car Foam Wash", "550.00", 45);
    }

    private VehicleCategory saveCat(UUID orgId, String code, String name) {
        VehicleCategory c = new VehicleCategory();
        c.setOrganizationId(orgId);
        c.setCode(code);
        c.setName(name);
        return vehicleCategoryRepo.save(c);
    }

    private void seedBrandModels(UUID orgId, UUID catId, String brandName, List<String> models) {
        VehicleBrand b = new VehicleBrand();
        b.setOrganizationId(orgId);
        b.setName(brandName);
        b = vehicleBrandRepo.save(b);
        for (String mName : models) {
            VehicleModel m = new VehicleModel();
            m.setOrganizationId(orgId);
            m.setBrandId(b.getId());
            m.setCategoryId(catId);
            m.setName(mName);
            m.setFuelType("PETROL");
            vehicleModelRepo.save(m);
        }
    }

    private TaxConfiguration saveTax(UUID orgId, String name, String code, String total, String cgst, String sgst, String igst, String hsn) {
        TaxConfiguration t = new TaxConfiguration();
        t.setOrganizationId(orgId);
        t.setName(name);
        t.setCode(code);
        t.setTotalRate(new BigDecimal(total));
        t.setCgstRate(new BigDecimal(cgst));
        t.setSgstRate(new BigDecimal(sgst));
        t.setIgstRate(new BigDecimal(igst));
        t.setSacHsnCode(hsn);
        return taxRepo.save(t);
    }

    private ServiceCategory saveServiceCat(UUID orgId, String code, String name) {
        ServiceCategory sc = new ServiceCategory();
        sc.setOrganizationId(orgId);
        sc.setCode(code);
        sc.setName(name);
        return serviceCatRepo.save(sc);
    }

    private void saveService(UUID orgId, UUID catId, UUID vCatId, UUID taxId, String code, String name, String price, int mins) {
        ServiceItem s = new ServiceItem();
        s.setOrganizationId(orgId);
        s.setCategoryId(catId);
        s.setVehicleCategoryId(vCatId);
        s.setTaxConfigId(taxId);
        s.setServiceCode(code);
        s.setName(name);
        s.setLabourPrice(new BigDecimal(price));
        s.setEstimatedDurationMinutes(mins);
        serviceItemRepo.save(s);
    }

    private void saveWash(UUID orgId, UUID vCatId, UUID taxId, String code, String name, String price, int mins) {
        WashServiceItem w = new WashServiceItem();
        w.setOrganizationId(orgId);
        w.setVehicleCategoryId(vCatId);
        w.setTaxConfigId(taxId);
        w.setCode(code);
        w.setName(name);
        w.setBasePrice(new BigDecimal(price));
        w.setEstimatedMinutes(mins);
        washServiceRepo.save(w);
    }
}
