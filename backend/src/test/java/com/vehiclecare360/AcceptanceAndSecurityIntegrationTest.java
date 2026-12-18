package com.vehiclecare360;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.vehiclecare360.branch.Branch;
import com.vehiclecare360.branch.BranchRepository;
import com.vehiclecare360.identity.Role;
import com.vehiclecare360.identity.RoleRepository;
import com.vehiclecare360.identity.User;
import com.vehiclecare360.identity.UserRepository;
import com.vehiclecare360.inventory.*;
import com.vehiclecare360.organization.Organization;
import com.vehiclecare360.organization.OrganizationRepository;
import com.vehiclecare360.servicecatalog.*;
import com.vehiclecare360.vehicle.*;
import com.vehiclecare360.washmanagement.WashServiceItem;
import com.vehiclecare360.washmanagement.WashServiceItemRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@Transactional
class AcceptanceAndSecurityIntegrationTest {

    @Autowired MockMvc mockMvc;
    @Autowired ObjectMapper objectMapper;
    @Autowired OrganizationRepository orgRepo;
    @Autowired BranchRepository branchRepo;
    @Autowired UserRepository userRepo;
    @Autowired RoleRepository roleRepo;
    @Autowired PasswordEncoder passwordEncoder;
    @Autowired VehicleCategoryRepository vCatRepo;
    @Autowired VehicleBrandRepository vBrandRepo;
    @Autowired VehicleModelRepository vModelRepo;
    @Autowired TaxConfigurationRepository taxRepo;
    @Autowired ServiceCategoryRepository sCatRepo;
    @Autowired ServiceItemRepository serviceRepo;
    @Autowired WashServiceItemRepository washServiceRepo;
    @Autowired SparePartRepository partRepo;
    @Autowired InventoryItemRepository inventoryRepo;

    private UUID orgAId, branchAId, orgBId, branchBId;
    private UUID vCatId, brandId, modelId, serviceId, washServiceId, partId;
    private UUID mechanicId, washerId;
    private String ownerAToken, mechanicAToken, cashierAToken, ownerBToken;

    @BeforeEach
    void setupOrgs() throws Exception {
        Organization orgA = new Organization();
        orgA.setName("Org A Care");
        orgA.setInvoicePrefix("ORGA");
        orgA = orgRepo.save(orgA);
        orgAId = orgA.getId();

        Branch branchA = new Branch();
        branchA.setOrganizationId(orgAId);
        branchA.setCode("A-01");
        branchA.setName("Org A Main");
        branchA.setPrimary(true);
        branchA = branchRepo.save(branchA);
        branchAId = branchA.getId();

        createUser(orgAId, branchAId, "ownerA@vc360.test", "OWNER", "Owner A");
        User mech = createUser(orgAId, branchAId, "mechA@vc360.test", "MECHANIC", "Mech A");
        mechanicId = mech.getId();
        createUser(orgAId, branchAId, "cashierA@vc360.test", "CASHIER", "Cashier A");
        User washer = createUser(orgAId, branchAId, "washerA@vc360.test", "WASHER", "Washer A");
        washerId = washer.getId();

        VehicleCategory vc = new VehicleCategory();
        vc.setOrganizationId(orgAId);
        vc.setCode("TWO_WHEELER");
        vc.setName("Two-Wheeler");
        vc = vCatRepo.save(vc);
        vCatId = vc.getId();

        VehicleBrand vb = new VehicleBrand();
        vb.setOrganizationId(orgAId);
        vb.setName("Yamaha");
        vb = vBrandRepo.save(vb);
        brandId = vb.getId();

        VehicleModel vm = new VehicleModel();
        vm.setOrganizationId(orgAId);
        vm.setBrandId(brandId);
        vm.setCategoryId(vCatId);
        vm.setName("MT-15");
        vm = vModelRepo.save(vm);
        modelId = vm.getId();

        TaxConfiguration tax18 = new TaxConfiguration();
        tax18.setOrganizationId(orgAId);
        tax18.setCode("GST18");
        tax18.setName("GST 18%");
        tax18.setTotalRate(new BigDecimal("18.00"));
        tax18.setCgstRate(new BigDecimal("9.00"));
        tax18.setSgstRate(new BigDecimal("9.00"));
        tax18.setIgstRate(new BigDecimal("18.00"));
        tax18 = taxRepo.save(tax18);

        ServiceCategory sc = new ServiceCategory();
        sc.setOrganizationId(orgAId);
        sc.setCode("GEN");
        sc.setName("General");
        sc = sCatRepo.save(sc);

        ServiceItem si = new ServiceItem();
        si.setOrganizationId(orgAId);
        si.setCategoryId(sc.getId());
        si.setTaxConfigId(tax18.getId());
        si.setServiceCode("GEN-01");
        si.setName("General Service");
        si.setLabourPrice(new BigDecimal("600.00"));
        si = serviceRepo.save(si);
        serviceId = si.getId();

        WashServiceItem ws = new WashServiceItem();
        ws.setOrganizationId(orgAId);
        ws.setTaxConfigId(tax18.getId());
        ws.setCode("W-FOAM");
        ws.setName("Bike Foam Wash");
        ws.setBasePrice(new BigDecimal("200.00"));
        ws = washServiceRepo.save(ws);
        washServiceId = ws.getId();

        SparePart sp = new SparePart();
        sp.setOrganizationId(orgAId);
        sp.setPartCode("CHAIN-01");
        sp.setName("Timing Chain Kit");
        sp.setTaxConfigId(tax18.getId());
        sp.setPurchasePrice(new BigDecimal("700.00"));
        sp.setSellingPrice(new BigDecimal("1000.00"));
        sp = partRepo.save(sp);
        partId = sp.getId();

        InventoryItem inv = new InventoryItem();
        inv.setOrganizationId(orgAId);
        inv.setBranchId(branchAId);
        inv.setSparePartId(partId);
        inv.setCurrentStock(new BigDecimal("10.000"));
        inv.setMinStock(new BigDecimal("2.000"));
        inventoryRepo.save(inv);

        Organization orgB = new Organization();
        orgB.setName("Org B Care");
        orgB = orgRepo.save(orgB);
        orgBId = orgB.getId();

        Branch branchB = new Branch();
        branchB.setOrganizationId(orgBId);
        branchB.setCode("B-01");
        branchB.setName("Org B Main");
        branchB.setPrimary(true);
        branchB = branchRepo.save(branchB);
        branchBId = branchB.getId();
        createUser(orgBId, branchBId, "ownerB@vc360.test", "OWNER", "Owner B");

        ownerAToken = login("ownerA@vc360.test");
        mechanicAToken = login("mechA@vc360.test");
        cashierAToken = login("cashierA@vc360.test");
        ownerBToken = login("ownerB@vc360.test");
    }

    @Test
    void fullEndToEndWorkflowWithRbacAndTenantIsolation() throws Exception {
        // 1. Register new customer
        String custRes = mockMvc.perform(post("/api/v1/customers")
                        .header("Authorization", "Bearer " + ownerAToken)
                        .header("X-Branch-Id", branchAId.toString())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"fullName":"Rajesh Kannan","primaryMobile":"9876543210","city":"Chennai","state":"Tamil Nadu","serviceConsent":true}
                                """))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
        String customerId = objectMapper.readTree(custRes).path("data").path("id").asText();

        // 2. Register two vehicles for same customer
        String v1Res = mockMvc.perform(post("/api/v1/vehicles")
                        .header("Authorization", "Bearer " + ownerAToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(String.format("""
                                {"customerId":"%s","categoryId":"%s","brandId":"%s","modelId":"%s","registrationNumber":"TN 09 AB 1234","currentOdometer":12500,"vinNumber":"VIN1234567890"}
                                """, customerId, vCatId, brandId, modelId)))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
        String vehicle1Id = objectMapper.readTree(v1Res).path("data").path("id").asText();

        String v2Res = mockMvc.perform(post("/api/v1/vehicles")
                        .header("Authorization", "Bearer " + ownerAToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(String.format("""
                                {"customerId":"%s","categoryId":"%s","brandId":"%s","modelId":"%s","registrationNumber":"TN-09-XY-9876","currentOdometer":4200}
                                """, customerId, vCatId, brandId, modelId)))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
        String vehicle2Id = objectMapper.readTree(v2Res).path("data").path("id").asText();

        // 3. Create job card for vehicle 1 with complaint
        String jcRes = mockMvc.perform(post("/api/v1/job-cards")
                        .header("Authorization", "Bearer " + ownerAToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(String.format("""
                                {"customerId":"%s","vehicleId":"%s","odometerReading":12650,"fuelLevel":"HALF","complaints":[{"complaintText":"Engine makes unusual noise","severity":"HIGH"}]}
                                """, customerId, vehicle1Id)))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
        String jobCardId = objectMapper.readTree(jcRes).path("data").path("summary").path("id").asText();

        // 4 & 5. Assign mechanic, record inspection & diagnosis (append-only v1 -> v2)
        mockMvc.perform(patch("/api/v1/job-cards/" + jobCardId + "/assign-mechanic")
                        .header("Authorization", "Bearer " + ownerAToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(String.format("{\"mechanicId\":\"%s\"}", mechanicId)))
                .andExpect(status().isOk());

        mockMvc.perform(post("/api/v1/job-cards/" + jobCardId + "/inspections")
                        .header("Authorization", "Bearer " + mechanicAToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"findings\":\"Noise observed near engine timing area\"}"))
                .andExpect(status().isOk());

        String diag1Res = mockMvc.perform(post("/api/v1/job-cards/" + jobCardId + "/diagnoses")
                        .header("Authorization", "Bearer " + mechanicAToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"title\":\"Timing chain wear\",\"details\":\"Timing chain wear suspected\",\"confidenceStatus\":\"SUSPECTED\"}"))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
        String diag1Id = objectMapper.readTree(diag1Res).path("data").path("diagnoses").get(0).path("id").asText();

        mockMvc.perform(post("/api/v1/job-cards/" + jobCardId + "/diagnoses")
                        .header("Authorization", "Bearer " + mechanicAToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(String.format("{\"title\":\"Timing chain kit faulty\",\"details\":\"Confirmed stretched timing chain\",\"confidenceStatus\":\"CONFIRMED\",\"parentDiagnosisId\":\"%s\"}", diag1Id)))
                .andExpect(status().isOk());

        // 6. Add labour, create & approve estimate
        mockMvc.perform(post("/api/v1/job-cards/" + jobCardId + "/labour")
                        .header("Authorization", "Bearer " + ownerAToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(String.format("{\"serviceId\":\"%s\",\"hours\":1}", serviceId)))
                .andExpect(status().isOk());

        mockMvc.perform(post("/api/v1/job-cards/" + jobCardId + "/parts")
                        .header("Authorization", "Bearer " + mechanicAToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(String.format("{\"sparePartId\":\"%s\",\"quantity\":1}", partId)))
                .andExpect(status().isOk());

        // Verify inventory decremented from 10 to 9
        var invAfter = inventoryRepo.findByBranchIdAndSparePartId(branchAId, partId).orElseThrow();
        assertThat(invAfter.getCurrentStock()).isEqualByComparingTo("9.000");

        String estRes = mockMvc.perform(post("/api/v1/estimates")
                        .header("Authorization", "Bearer " + ownerAToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(String.format("{\"jobCardId\":\"%s\"}", jobCardId)))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
        String estimateId = objectMapper.readTree(estRes).path("data").path("id").asText();

        mockMvc.perform(post("/api/v1/job-cards/" + jobCardId + "/approval")
                        .header("Authorization", "Bearer " + ownerAToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"approved\":true,\"approvedByName\":\"Rajesh Kannan\"}"))
                .andExpect(status().isOk());

        // 7 & 8. Record repair & quality check -> ready for delivery
        mockMvc.perform(patch("/api/v1/job-cards/" + jobCardId + "/status")
                        .header("Authorization", "Bearer " + mechanicAToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"status\":\"REPAIR_IN_PROGRESS\"}"))
                .andExpect(status().isOk());

        mockMvc.perform(post("/api/v1/job-cards/" + jobCardId + "/repairs")
                        .header("Authorization", "Bearer " + mechanicAToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(String.format("{\"diagnosisId\":\"%s\",\"description\":\"Timing chain kit replaced and tested\",\"qualityCheckNotes\":\"Road test passed, zero rattle\",\"markCompleted\":true}", diag1Id)))
                .andExpect(status().isOk());

        mockMvc.perform(patch("/api/v1/job-cards/" + jobCardId + "/status")
                        .header("Authorization", "Bearer " + mechanicAToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"status\":\"QUALITY_CHECK\"}"))
                .andExpect(status().isOk());

        mockMvc.perform(patch("/api/v1/job-cards/" + jobCardId + "/status")
                        .header("Authorization", "Bearer " + ownerAToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"status\":\"READY_FOR_DELIVERY\"}"))
                .andExpect(status().isOk());

        // 9. Generate GST invoice as Cashier (600 + 1000 = 1600 taxable + 18% GST = 1888.00)
        String invRes = mockMvc.perform(post("/api/v1/invoices")
                        .header("Authorization", "Bearer " + cashierAToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(String.format("{\"jobCardId\":\"%s\",\"estimateId\":\"%s\",\"invoiceType\":\"GST_TAX_INVOICE\"}", jobCardId, estimateId)))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
        JsonNode invData = objectMapper.readTree(invRes).path("data");
        String invoiceId = invData.path("id").asText();
        assertThat(invData.path("grandTotal").decimalValue()).isEqualByComparingTo("1888.00");
        assertThat(invData.path("cgstAmount").decimalValue()).isEqualByComparingTo("144.00");
        assertThat(invData.path("sgstAmount").decimalValue()).isEqualByComparingTo("144.00");

        // 10 & 11. Partial payment + idempotency check + remaining payment
        mockMvc.perform(post("/api/v1/invoices/" + invoiceId + "/payments")
                        .header("Authorization", "Bearer " + cashierAToken)
                        .header("Idempotency-Key", "pay-1-key")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"paymentMethod\":\"UPI\",\"amount\":1000.00,\"referenceNumber\":\"UTR111\"}"))
                .andExpect(status().isOk());

        // Repeat with same Idempotency-Key should not double-charge
        mockMvc.perform(post("/api/v1/invoices/" + invoiceId + "/payments")
                        .header("Authorization", "Bearer " + cashierAToken)
                        .header("Idempotency-Key", "pay-1-key")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"paymentMethod\":\"UPI\",\"amount\":1000.00,\"referenceNumber\":\"UTR111\"}"))
                .andExpect(status().isOk());

        String pay2Res = mockMvc.perform(post("/api/v1/invoices/" + invoiceId + "/payments")
                        .header("Authorization", "Bearer " + cashierAToken)
                        .header("Idempotency-Key", "pay-2-key")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"paymentMethod\":\"CASH\",\"amount\":888.00}"))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
        assertThat(objectMapper.readTree(pay2Res).path("data").path("amount").decimalValue()).isEqualByComparingTo("888.00");

        String invAfterPay = mockMvc.perform(get("/api/v1/invoices/" + invoiceId)
                        .header("Authorization", "Bearer " + cashierAToken))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
        assertThat(objectMapper.readTree(invAfterPay).path("data").path("status").asText()).isEqualTo("PAID");
        assertThat(objectMapper.readTree(invAfterPay).path("data").path("balanceDue").decimalValue()).isEqualByComparingTo("0.00");

        // 12. Deliver vehicle
        mockMvc.perform(patch("/api/v1/job-cards/" + jobCardId + "/status")
                        .header("Authorization", "Bearer " + ownerAToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"status\":\"DELIVERED\"}"))
                .andExpect(status().isOk());

        // 13 & 14. Search same vehicle with normalized format (tn09ab1234) and verify complete service history
        String searchRes = mockMvc.perform(get("/api/v1/vehicles/search?query=tn09ab1234")
                        .header("Authorization", "Bearer " + ownerAToken))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
        assertThat(objectMapper.readTree(searchRes).path("data").path("content").size()).isEqualTo(1);

        String histRes = mockMvc.perform(get("/api/v1/vehicles/" + vehicle1Id + "/history")
                        .header("Authorization", "Bearer " + ownerAToken))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
        JsonNode histData = objectMapper.readTree(histRes).path("data");
        assertThat(histData.path("jobVisits").size()).isEqualTo(1);
        assertThat(histData.path("jobVisits").get(0).path("diagnoses").size()).isEqualTo(2);
        assertThat(histData.path("jobVisits").get(0).path("repairs").size()).isEqualTo(1);
        assertThat(histData.path("jobVisits").get(0).path("partsReplaced").size()).isEqualTo(1);

        // 15 & 16. Wash booking for vehicle 2 -> complete -> bill
        String washRes = mockMvc.perform(post("/api/v1/wash-bookings")
                        .header("Authorization", "Bearer " + ownerAToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(String.format("{\"washServiceId\":\"%s\",\"vehicleId\":\"%s\",\"assignedWasherId\":\"%s\"}",
                                washServiceId, vehicle2Id, washerId)))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
        String washId = objectMapper.readTree(washRes).path("data").path("id").asText();

        mockMvc.perform(patch("/api/v1/wash-bookings/" + washId + "/status")
                        .header("Authorization", "Bearer " + ownerAToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"status\":\"COMPLETED\"}"))
                .andExpect(status().isOk());

        mockMvc.perform(post("/api/v1/invoices")
                        .header("Authorization", "Bearer " + cashierAToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(String.format("{\"washBookingId\":\"%s\"}", washId)))
                .andExpect(status().isOk());

        // 17. Mechanic CANNOT access restricted financial endpoints or unmasked VIN
        mockMvc.perform(get("/api/v1/reports/revenue").header("Authorization", "Bearer " + mechanicAToken))
                .andExpect(status().isForbidden());
        mockMvc.perform(get("/api/v1/invoices").header("Authorization", "Bearer " + mechanicAToken))
                .andExpect(status().isForbidden());
        mockMvc.perform(get("/api/v1/expenses").header("Authorization", "Bearer " + mechanicAToken))
                .andExpect(status().isForbidden());

        String mechVehRes = mockMvc.perform(get("/api/v1/vehicles/" + vehicle1Id)
                        .header("Authorization", "Bearer " + mechanicAToken))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
        assertThat(objectMapper.readTree(mechVehRes).path("data").path("vinNumber").asText()).startsWith("****");

        String mechDash = mockMvc.perform(get("/api/v1/reports/dashboard")
                        .header("Authorization", "Bearer " + mechanicAToken))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
        assertThat(objectMapper.readTree(mechDash).path("data").path("todayBilledRevenue").isNull()).isTrue();

        // 18. Tenant Isolation: Org B CANNOT access Org A customers, vehicles, job cards, or invoices
        mockMvc.perform(get("/api/v1/customers/" + customerId).header("Authorization", "Bearer " + ownerBToken))
                .andExpect(status().isNotFound());
        mockMvc.perform(get("/api/v1/vehicles/" + vehicle1Id + "/history").header("Authorization", "Bearer " + ownerBToken))
                .andExpect(status().isNotFound());
        mockMvc.perform(get("/api/v1/job-cards/" + jobCardId).header("Authorization", "Bearer " + ownerBToken))
                .andExpect(status().isNotFound());
        mockMvc.perform(get("/api/v1/invoices/" + invoiceId).header("Authorization", "Bearer " + ownerBToken))
                .andExpect(status().isNotFound());
    }

    private User createUser(UUID orgId, UUID branchId, String email, String roleCode, String name) {
        Role role = roleRepo.findByCode(roleCode).orElseThrow();
        User u = new User();
        u.setOrganizationId(orgId);
        u.setPrimaryBranchId(branchId);
        u.setFullName(name);
        u.setEmail(email);
        u.setPasswordHash(passwordEncoder.encode("Secret@123"));
        u.getRoles().add(role);
        u.getBranchIds().add(branchId);
        return userRepo.save(u);
    }

    private String login(String email) throws Exception {
        String res = mockMvc.perform(post("/api/v1/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(String.format("{\"email\":\"%s\",\"password\":\"Secret@123\"}", email)))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
        return objectMapper.readTree(res).path("data").path("accessToken").asText();
    }
}
