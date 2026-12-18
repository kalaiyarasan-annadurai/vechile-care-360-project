package com.vehiclecare360.identity;

import com.vehiclecare360.branch.Branch;
import com.vehiclecare360.branch.BranchRepository;
import com.vehiclecare360.inventory.*;
import com.vehiclecare360.organization.Organization;
import com.vehiclecare360.organization.OrganizationRepository;
import com.vehiclecare360.servicecatalog.*;
import com.vehiclecare360.vehicle.*;
import com.vehiclecare360.washmanagement.WashServiceItem;
import com.vehiclecare360.washmanagement.WashServiceItemRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.CommandLineRunner;
import org.springframework.context.annotation.Profile;
import org.springframework.core.annotation.Order;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.util.List;
import java.util.UUID;

@Component
@Profile("dev")
@Order(2)
public class DevDataSeeder implements CommandLineRunner {
    private static final Logger log = LoggerFactory.getLogger(DevDataSeeder.class);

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
    private final SupplierRepository supplierRepo;
    private final SparePartRepository sparePartRepo;
    private final InventoryItemRepository inventoryRepo;
    private final InventoryTransactionRepository inventoryTxRepo;

    public DevDataSeeder(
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
            WashServiceItemRepository washServiceRepo,
            SupplierRepository supplierRepo,
            SparePartRepository sparePartRepo,
            InventoryItemRepository inventoryRepo,
            InventoryTransactionRepository inventoryTxRepo
    ) {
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
        this.supplierRepo = supplierRepo;
        this.sparePartRepo = sparePartRepo;
        this.inventoryRepo = inventoryRepo;
        this.inventoryTxRepo = inventoryTxRepo;
    }

    @Override
    @Transactional
    public void run(String... args) {
        if (organizationRepository.count() > 0) {
            return;
        }

        Organization org = new Organization();
        org.setName("Apex Auto & Bike Care");
        org.setLegalName("Apex Mobility Services Pvt Ltd");
        org.setGstin("33AABCA1234F1Z5");
        org.setStateCode("33");
        org.setStateName("Tamil Nadu");
        org.setPhone("+91 98400 11223");
        org.setEmail("care@apexvehiclecare.local");
        org.setAddress("42 GST Road, Guindy, Chennai - 600032");
        org.setInvoicePrefix("APEX");
        org = organizationRepository.save(org);

        Branch branch = new Branch();
        branch.setOrganizationId(org.getId());
        branch.setCode("CHN-01");
        branch.setName("Chennai Guindy Main");
        branch.setPhone("+91 98400 11223");
        branch.setEmail("guindy@apexvehiclecare.local");
        branch.setAddress("42 GST Road, Guindy");
        branch.setCity("Chennai");
        branch.setState("Tamil Nadu");
        branch.setStateCode("33");
        branch.setPostalCode("600032");
        branch.setGstin("33AABCA1234F1Z5");
        branch.setPrimary(true);
        branch = branchRepository.save(branch);

        UUID orgId = org.getId();
        UUID branchId = branch.getId();

        User owner = createDevUser(orgId, branchId, "Karthik Sundaram", "owner@vehiclecare360.local", "9840011001", "OWNER", "Demo@123");
        createDevUser(orgId, branchId, "Priya Nair", "manager@vehiclecare360.local", "9840011002", "MANAGER", "Demo@123");
        createDevUser(orgId, branchId, "Divya Lakshmi", "reception@vehiclecare360.local", "9840011003", "RECEPTIONIST", "Demo@123");
        createDevUser(orgId, branchId, "Murugan Vel", "mechanic@vehiclecare360.local", "9840011004", "MECHANIC", "Demo@123");
        createDevUser(orgId, branchId, "Suresh Babu", "cashier@vehiclecare360.local", "9840011005", "CASHIER", "Demo@123");
        createDevUser(orgId, branchId, "Arun Kumar", "washer@vehiclecare360.local", "9840011006", "WASHER", "Demo@123");

        // Vehicle Categories
        VehicleCategory twoW = saveCategory(orgId, "TWO_WHEELER", "Two-Wheeler");
        VehicleCategory threeW = saveCategory(orgId, "THREE_WHEELER", "Three-Wheeler");
        VehicleCategory fourW = saveCategory(orgId, "FOUR_WHEELER", "Four-Wheeler");

        // Brands & Models
        seedBrandModels(orgId, twoW.getId(), "Bajaj", List.of("Pulsar 150", "Pulsar NS200", "Dominar 400", "Platina 110"));
        seedBrandModels(orgId, twoW.getId(), "Honda", List.of("Activa 6G", "CB Shine", "Unicorn", "Hornet 2.0"));
        seedBrandModels(orgId, twoW.getId(), "KTM", List.of("Duke 200", "Duke 390", "RC 200", "Adventure 390"));
        seedBrandModels(orgId, twoW.getId(), "TVS", List.of("Apache RTR 160", "Jupiter", "NTORQ 125", "Raider"));
        seedBrandModels(orgId, twoW.getId(), "Hero", List.of("Splendor Plus", "HF Deluxe", "Xpulse 200"));
        seedBrandModels(orgId, twoW.getId(), "Yamaha", List.of("FZ-S V4", "MT-15", "R15 V4", "Fascino 125"));
        seedBrandModels(orgId, twoW.getId(), "Royal Enfield", List.of("Classic 350", "Hunter 350", "Himalayan 450", "Meteor 350"));
        seedBrandModels(orgId, threeW.getId(), "Bajaj Auto", List.of("RE Compact", "Maxima Z"));
        seedBrandModels(orgId, fourW.getId(), "Maruti Suzuki", List.of("Swift", "Baleno", "Brezza", "WagonR"));
        seedBrandModels(orgId, fourW.getId(), "Hyundai", List.of("i20", "Creta", "Grand i10 Nios"));
        seedBrandModels(orgId, fourW.getId(), "Tata", List.of("Nexon", "Punch", "Tiago"));

        // Tax Slabs
        TaxConfiguration gst0 = saveTax(orgId, "GST 0% (Exempt)", "GST0", "0.00", "0.00", "0.00", "0.00", "9987");
        TaxConfiguration gst18 = saveTax(orgId, "GST 18% (Services & Standard Parts)", "GST18", "18.00", "9.00", "9.00", "18.00", "998714");
        TaxConfiguration gst28 = saveTax(orgId, "GST 28% (Auto Parts)", "GST28", "28.00", "14.00", "14.00", "28.00", "8708");

        // Service Categories & Services
        ServiceCategory genCat = saveServiceCat(orgId, "GENERAL", "General Service", "Periodic maintenance and tune-up");
        ServiceCategory engCat = saveServiceCat(orgId, "ENGINE", "Engine & Oil", "Engine oil, timing chain, diagnostics");
        ServiceCategory brkCat = saveServiceCat(orgId, "BRAKE_CHAIN", "Brakes & Chain", "Brake pad, disc, chain sprocket");
        ServiceCategory elecCat = saveServiceCat(orgId, "ELECTRICAL", "Electrical & Battery", "Wiring, starter, battery check");

        saveService(orgId, genCat.getId(), twoW.getId(), gst18.getId(), "SVC-2W-GEN", "Two-Wheeler General Service", "Full inspection, filter cleaning, chain lube, brake adjustment", "650.00", 90);
        saveService(orgId, genCat.getId(), fourW.getId(), gst18.getId(), "SVC-4W-GEN", "Car Periodic Service", "50-point check, oil & filter replacement, fluid top-up", "1800.00", 180);
        saveService(orgId, engCat.getId(), twoW.getId(), gst18.getId(), "SVC-OIL-2W", "Engine Oil Replacement", "Drain old oil, replace strainer/filter, refill synthetic oil", "250.00", 30);
        saveService(orgId, brkCat.getId(), twoW.getId(), gst18.getId(), "SVC-BRK-2W", "Brake Pad / Shoe Overhaul", "Inspect caliper, clean drum/disc, replace brake pads", "300.00", 45);
        saveService(orgId, elecCat.getId(), null, gst18.getId(), "SVC-DIAG-OBD", "Engine & Electrical Diagnostics", "ECU scan, battery load test, charging coil check", "450.00", 45);

        // Wash Packages
        saveWash(orgId, twoW.getId(), gst18.getId(), "WASH-2W-BASIC", "Bike Basic Wash", "High-pressure rinse and dry", "120.00", 20);
        saveWash(orgId, twoW.getId(), gst18.getId(), "WASH-2W-FOAM", "Bike Foam Wash", "Snow foam wash, chain brush, polish", "220.00", 30);
        saveWash(orgId, twoW.getId(), gst18.getId(), "WASH-2W-PREM", "Bike Premium Wash & Wax", "Foam wash, degreasing, ceramic spray wax", "380.00", 45);
        saveWash(orgId, fourW.getId(), gst18.getId(), "WASH-4W-BASIC", "Car Basic Wash", "Exterior pressure wash and wipe", "350.00", 30);
        saveWash(orgId, fourW.getId(), gst18.getId(), "WASH-4W-FOAM", "Car Foam & Interior Vacuum", "Snow foam exterior + interior vacuuming", "550.00", 45);
        saveWash(orgId, fourW.getId(), gst18.getId(), "WASH-4W-DETAIL", "Full Detailing & Polishing", "Interior deep clean, machine polish, wax coat", "1999.00", 150);

        // Suppliers & Parts
        Supplier sup = new Supplier();
        sup.setOrganizationId(orgId);
        sup.setName("Southern Auto Spares Distributors");
        sup.setContactPerson("Ramesh Iyer");
        sup.setPhone("9840122334");
        sup.setGstin("33AABCS9999K1Z2");
        sup = supplierRepo.save(sup);

        seedPart(orgId, branchId, sup.getId(), owner.getId(), gst18.getId(), "PART-OIL-10W40", "Motul 7100 10W40 1L", "Motul", "480.00", "650.00", "24.000", "5.000", "RACK-A1");
        seedPart(orgId, branchId, sup.getId(), owner.getId(), gst28.getId(), "PART-BRK-PAD-2W", "Front Disc Brake Pad Set", "Bosch", "220.00", "380.00", "15.000", "4.000", "RACK-B2");
        seedPart(orgId, branchId, sup.getId(), owner.getId(), gst28.getId(), "PART-CHAIN-KIT", "Timing Chain & Tensioner Kit", "Rolon", "750.00", "1150.00", "8.000", "3.000", "RACK-C1");
        seedPart(orgId, branchId, sup.getId(), owner.getId(), gst18.getId(), "PART-AIR-FLT", "Air Filter Element", "OEM", "160.00", "280.00", "20.000", "5.000", "RACK-A3");
        seedPart(orgId, branchId, sup.getId(), owner.getId(), gst28.getId(), "PART-SPK-PLUG", "Iridium Spark Plug", "NGK", "290.00", "450.00", "18.000", "4.000", "RACK-D1");

        log.info("Seeded development organization '{}', 6 role users (Demo@123), brands, services, wash packages, and spare parts.", org.getName());
    }

    private User createDevUser(UUID orgId, UUID branchId, String name, String email, String mobile, String roleCode, String rawPassword) {
        Role role = roleRepository.findByCode(roleCode).orElseThrow();
        User u = new User();
        u.setOrganizationId(orgId);
        u.setPrimaryBranchId(branchId);
        u.setFullName(name);
        u.setEmail(email);
        u.setMobile(mobile);
        u.setPasswordHash(passwordEncoder.encode(rawPassword));
        u.setPreferredLanguage("en");
        u.setActive(true);
        u.getRoles().add(role);
        u.getBranchIds().add(branchId);
        return userRepository.save(u);
    }

    private VehicleCategory saveCategory(UUID orgId, String code, String name) {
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

    private ServiceCategory saveServiceCat(UUID orgId, String code, String name, String desc) {
        ServiceCategory sc = new ServiceCategory();
        sc.setOrganizationId(orgId);
        sc.setCode(code);
        sc.setName(name);
        sc.setDescription(desc);
        return serviceCatRepo.save(sc);
    }

    private void saveService(UUID orgId, UUID catId, UUID vCatId, UUID taxId, String code, String name, String desc, String price, int mins) {
        ServiceItem s = new ServiceItem();
        s.setOrganizationId(orgId);
        s.setCategoryId(catId);
        s.setVehicleCategoryId(vCatId);
        s.setTaxConfigId(taxId);
        s.setServiceCode(code);
        s.setName(name);
        s.setDescription(desc);
        s.setLabourPrice(new BigDecimal(price));
        s.setEstimatedDurationMinutes(mins);
        serviceItemRepo.save(s);
    }

    private void saveWash(UUID orgId, UUID vCatId, UUID taxId, String code, String name, String desc, String price, int mins) {
        WashServiceItem w = new WashServiceItem();
        w.setOrganizationId(orgId);
        w.setVehicleCategoryId(vCatId);
        w.setTaxConfigId(taxId);
        w.setCode(code);
        w.setName(name);
        w.setDescription(desc);
        w.setBasePrice(new BigDecimal(price));
        w.setEstimatedMinutes(mins);
        washServiceRepo.save(w);
    }

    private void seedPart(UUID orgId, UUID branchId, UUID supplierId, UUID userId, UUID taxId,
                          String code, String name, String brand, String purchase, String selling,
                          String qty, String minQty, String bin) {
        SparePart p = new SparePart();
        p.setOrganizationId(orgId);
        p.setPartCode(code);
        p.setName(name);
        p.setBrand(brand);
        p.setManufacturer(brand);
        p.setTaxConfigId(taxId);
        p.setPurchasePrice(new BigDecimal(purchase));
        p.setSellingPrice(new BigDecimal(selling));
        p = sparePartRepo.save(p);

        InventoryItem inv = new InventoryItem();
        inv.setOrganizationId(orgId);
        inv.setBranchId(branchId);
        inv.setSparePartId(p.getId());
        inv.setCurrentStock(new BigDecimal(qty));
        inv.setMinStock(new BigDecimal(minQty));
        inv.setBinLocation(bin);
        inventoryRepo.save(inv);

        InventoryTransaction tx = new InventoryTransaction();
        tx.setOrganizationId(orgId);
        tx.setBranchId(branchId);
        tx.setSparePartId(p.getId());
        tx.setTransactionType("PURCHASE");
        tx.setQuantityDelta(new BigDecimal(qty));
        tx.setBalanceAfter(new BigDecimal(qty));
        tx.setUnitCost(new BigDecimal(purchase));
        tx.setSupplierId(supplierId);
        tx.setReferenceType("OPENING_STOCK");
        tx.setNotes("Dev initial stock");
        tx.setCreatedBy(userId);
        inventoryTxRepo.save(tx);
    }
}
