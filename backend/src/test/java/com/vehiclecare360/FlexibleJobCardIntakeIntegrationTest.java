package com.vehiclecare360;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.vehiclecare360.branch.Branch;
import com.vehiclecare360.branch.BranchRepository;
import com.vehiclecare360.customer.Customer;
import com.vehiclecare360.customer.CustomerRepository;
import com.vehiclecare360.identity.Role;
import com.vehiclecare360.identity.RoleRepository;
import com.vehiclecare360.identity.User;
import com.vehiclecare360.identity.UserRepository;
import com.vehiclecare360.jobcard.JobCard;
import com.vehiclecare360.jobcard.JobCardRepository;
import com.vehiclecare360.organization.Organization;
import com.vehiclecare360.organization.OrganizationRepository;
import com.vehiclecare360.servicecatalog.*;
import com.vehiclecare360.vehicle.*;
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
class FlexibleJobCardIntakeIntegrationTest {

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
    @Autowired CustomerRepository customerRepo;
    @Autowired VehicleRepository vehicleRepo;
    @Autowired JobCardRepository jobCardRepo;

    private UUID orgId, branchId, orgBId, branchBId;
    private UUID vCatId, brandId, modelId, serviceId, mechanicId;
    private String receptionistToken, ownerToken, mechanicToken, cashierToken, ownerBToken;

    @BeforeEach
    void setup() throws Exception {
        Organization org = new Organization();
        org.setName("Flex Care Org");
        org.setInvoicePrefix("FLEX");
        org = orgRepo.save(org);
        orgId = org.getId();

        Branch branch = new Branch();
        branch.setOrganizationId(orgId);
        branch.setCode("FLX-01");
        branch.setName("Flex Main");
        branch.setPrimary(true);
        branch = branchRepo.save(branch);
        branchId = branch.getId();

        createUser(orgId, branchId, "owner.flex@vc360.test", "OWNER", "Owner Flex");
        createUser(orgId, branchId, "recep.flex@vc360.test", "RECEPTIONIST", "Reception Flex");
        User mech = createUser(orgId, branchId, "mech.flex@vc360.test", "MECHANIC", "Mech Flex");
        mechanicId = mech.getId();
        createUser(orgId, branchId, "cashier.flex@vc360.test", "CASHIER", "Cashier Flex");

        Organization orgB = new Organization();
        orgB.setName("Other Org");
        orgB.setInvoicePrefix("OTH");
        orgB = orgRepo.save(orgB);
        orgBId = orgB.getId();

        Branch branchB = new Branch();
        branchB.setOrganizationId(orgBId);
        branchB.setCode("OTH-01");
        branchB.setName("Other Main");
        branchB.setPrimary(true);
        branchB = branchRepo.save(branchB);
        branchBId = branchB.getId();
        createUser(orgBId, branchBId, "ownerB.flex@vc360.test", "OWNER", "Owner B");

        VehicleCategory vc = new VehicleCategory();
        vc.setOrganizationId(orgId);
        vc.setCode("TWO_WHEELER");
        vc.setName("Two-Wheeler");
        vCatId = vCatRepo.save(vc).getId();

        VehicleBrand vb = new VehicleBrand();
        vb.setOrganizationId(orgId);
        vb.setName("Bajaj");
        brandId = vBrandRepo.save(vb).getId();

        VehicleModel vm = new VehicleModel();
        vm.setOrganizationId(orgId);
        vm.setCategoryId(vCatId);
        vm.setBrandId(brandId);
        vm.setName("Pulsar N160");
        modelId = vModelRepo.save(vm).getId();

        TaxConfiguration tax = new TaxConfiguration();
        tax.setOrganizationId(orgId);
        tax.setCode("GST18F");
        tax.setName("GST 18%");
        tax.setTotalRate(new BigDecimal("18.00"));
        tax.setCgstRate(new BigDecimal("9.00"));
        tax.setSgstRate(new BigDecimal("9.00"));
        tax.setIgstRate(new BigDecimal("18.00"));
        tax = taxRepo.save(tax);

        ServiceCategory sc = new ServiceCategory();
        sc.setOrganizationId(orgId);
        sc.setCode("GENF");
        sc.setName("General Service");
        sc = sCatRepo.save(sc);

        ServiceItem si = new ServiceItem();
        si.setOrganizationId(orgId);
        si.setCategoryId(sc.getId());
        si.setServiceCode("GEN-FLEX");
        si.setName("General Checkup");
        si.setLabourPrice(new BigDecimal("450.00"));
        si.setTaxConfigId(tax.getId());
        serviceId = serviceRepo.save(si).getId();

        ownerToken = login("owner.flex@vc360.test");
        receptionistToken = login("recep.flex@vc360.test");
        mechanicToken = login("mech.flex@vc360.test");
        cashierToken = login("cashier.flex@vc360.test");
        ownerBToken = login("ownerB.flex@vc360.test");
    }

    @Test
    void allSevenIntakeScenariosDuplicatesMismatchLinkingAndBilling() throws Exception {
        // Pre-create Customer A + Vehicle A
        String custRes = mockMvc.perform(post("/api/v1/customers")
                        .header("Authorization", "Bearer " + receptionistToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"fullName\":\"Arjun Master\",\"primaryMobile\":\"9811111111\"}"))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        String existingCustomerId = objectMapper.readTree(custRes).path("data").path("id").asText();

        String vehRes = mockMvc.perform(post("/api/v1/vehicles")
                        .header("Authorization", "Bearer " + receptionistToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(String.format("{\"customerId\":\"%s\",\"categoryId\":\"%s\",\"brandId\":\"%s\",\"modelId\":\"%s\",\"registrationNumber\":\"TN09FL1001\"}",
                                existingCustomerId, vCatId, brandId, modelId)))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        String existingVehicleId = objectMapper.readTree(vehRes).path("data").path("id").asText();

        // Scenario 1: Existing Customer + Existing Vehicle + Idempotency Key
        String s1Body = String.format("""
                {"customerMode":"EXISTING","customerId":"%s",
                 "vehicleMode":"EXISTING","vehicleId":"%s",
                 "serviceTypeId":"%s","odometerReading":4200,
                 "idempotencyKey":"idem-key-1","complaints":[{"complaintText":"Routine oil check","severity":"LOW"}]}
                """, existingCustomerId, existingVehicleId, serviceId);
        String s1Res1 = mockMvc.perform(post("/api/v1/job-cards")
                        .header("Authorization", "Bearer " + receptionistToken)
                        .contentType(MediaType.APPLICATION_JSON).content(s1Body))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        String s1Res2 = mockMvc.perform(post("/api/v1/job-cards")
                        .header("Authorization", "Bearer " + receptionistToken)
                        .contentType(MediaType.APPLICATION_JSON).content(s1Body))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        assertThat(objectMapper.readTree(s1Res1).path("data").path("summary").path("id").asText())
                .isEqualTo(objectMapper.readTree(s1Res2).path("data").path("summary").path("id").asText());

        // Scenario 2: Quick Customer (optional mobile) + Quick Vehicle with formatted Registration Number
        String s2Body = String.format("""
                {"customerMode":"QUICK_REGISTER",
                 "customerInput":{"fullName":"Bala Quick","primaryMobile":"9822222222"},
                 "vehicleMode":"QUICK_REGISTER",
                 "vehicleInput":{"categoryId":"%s","brandId":"%s","modelName":"Pulsar 150","registrationNumber":"tn70d5313"},
                 "odometerReading":150,"complaints":[{"complaintText":"New bike check","severity":"MEDIUM"}]}
                """, vCatId, brandId);
        String s2Res = mockMvc.perform(post("/api/v1/job-cards")
                        .header("Authorization", "Bearer " + receptionistToken)
                        .contentType(MediaType.APPLICATION_JSON).content(s2Body))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        JsonNode s2Summary = objectMapper.readTree(s2Res).path("data").path("summary");
        assertThat(s2Summary.path("customerRegistered").asBoolean()).isTrue();
        assertThat(s2Summary.path("customerIncomplete").asBoolean()).isTrue();
        assertThat(s2Summary.path("vehicleRegistered").asBoolean()).isTrue();
        assertThat(s2Summary.path("vehicleIncomplete").asBoolean()).isTrue();
        assertThat(s2Summary.path("registrationNumber").asText()).isEqualTo("TN 70 D 5313");
        assertThat(objectMapper.readTree(s2Res).path("data").path("vehicleSnapshot").path("modelName").asText()).isEqualTo("Pulsar 150");

        // Duplicate mobile check during quick creation rejects unless useExistingIfDuplicate=true
        String dupRejectBody = String.format("""
                {"customerMode":"QUICK_REGISTER",
                 "customerInput":{"fullName":"Bala Duplicate","primaryMobile":"9822222222","useExistingIfDuplicate":false},
                 "vehicleMode":"JOB_CARD_ONLY",
                 "vehicleInput":{"brandName":"Honda","modelName":"Activa"},
                 "complaints":[{"complaintText":"Brake sound","severity":"MEDIUM"}]}
                """);
        mockMvc.perform(post("/api/v1/job-cards")
                        .header("Authorization", "Bearer " + receptionistToken)
                        .contentType(MediaType.APPLICATION_JSON).content(dupRejectBody))
                .andExpect(status().isConflict());

        // Scenario 3: Existing Customer + Quick Vehicle with useExistingIfDuplicate
        String s3Body = String.format("""
                {"customerMode":"QUICK_REGISTER",
                 "customerInput":{"fullName":"Bala Ignored","primaryMobile":"9822222222","useExistingIfDuplicate":true},
                 "vehicleMode":"QUICK_REGISTER",
                 "vehicleInput":{"categoryId":"%s","brandId":"%s","registrationNumber":"TN10ZZ9988"},
                 "complaints":[{"complaintText":"Chain noise","severity":"MEDIUM"}]}
                """, vCatId, brandId);
        String s3Res = mockMvc.perform(post("/api/v1/job-cards")
                        .header("Authorization", "Bearer " + receptionistToken)
                        .contentType(MediaType.APPLICATION_JSON).content(s3Body))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        assertThat(objectMapper.readTree(s3Res).path("data").path("summary").path("customerId").asText())
                .isEqualTo(s2Summary.path("customerId").asText());

        // Scenario 4: Quick Customer + Existing Vehicle (ownership mismatch blocked then overridden by owner)
        String s4Mismatch = String.format("""
                {"customerMode":"QUICK_REGISTER",
                 "customerInput":{"fullName":"Relative Rider","primaryMobile":"9833333333"},
                 "vehicleMode":"EXISTING","vehicleId":"%s",
                 "complaints":[{"complaintText":"Brought friend's bike","severity":"MEDIUM"}]}
                """, existingVehicleId);
        mockMvc.perform(post("/api/v1/job-cards")
                        .header("Authorization", "Bearer " + receptionistToken)
                        .contentType(MediaType.APPLICATION_JSON).content(s4Mismatch))
                .andExpect(status().isConflict());

        String s4Override = String.format("""
                {"customerMode":"QUICK_REGISTER",
                 "customerInput":{"fullName":"Relative Rider Override","primaryMobile":"9833333334"},
                 "vehicleMode":"EXISTING","vehicleId":"%s",
                 "ownershipMismatchOverride":true,"ownershipMismatchReason":"Owner son dropped vehicle",
                 "complaints":[{"complaintText":"Brought father's bike","severity":"MEDIUM"}]}
                """, existingVehicleId);
        String s4Res = mockMvc.perform(post("/api/v1/job-cards")
                        .header("Authorization", "Bearer " + ownerToken)
                        .contentType(MediaType.APPLICATION_JSON).content(s4Override))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        assertThat(objectMapper.readTree(s4Res).path("data").path("ownershipMismatchOverride").asBoolean()).isTrue();

        // Scenario 5 & 7: Both Customer & Vehicle Job-Card-Only (no master records created!)
        long custCountBefore = customerRepo.count();
        long vehCountBefore = vehicleRepo.count();
        String s5Body = """
                {"customerMode":"JOB_CARD_ONLY",
                 "customerInput":{"fullName":"Karthik Walkin","primaryMobile":"9844444444"},
                 "vehicleMode":"JOB_CARD_ONLY",
                 "vehicleInput":{"categoryName":"Two-Wheeler","brandName":"TVS","modelName":"Apache RTR 160","registrationNumber":"TN22JC5555"},
                 "complaints":[{"complaintText":"Clutch slipping","severity":"HIGH"}]}
                """;
        String s5Res = mockMvc.perform(post("/api/v1/job-cards")
                        .header("Authorization", "Bearer " + receptionistToken)
                        .contentType(MediaType.APPLICATION_JSON).content(s5Body))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        JsonNode s5Data = objectMapper.readTree(s5Res).path("data").path("summary");
        String jcOnlyId = s5Data.path("id").asText();
        assertThat(customerRepo.count()).isEqualTo(custCountBefore);
        assertThat(vehicleRepo.count()).isEqualTo(vehCountBefore);
        assertThat(s5Data.path("customerRegistered").asBoolean()).isFalse();
        assertThat(s5Data.path("vehicleRegistered").asBoolean()).isFalse();
        assertThat(s5Data.path("customerName").asText()).isEqualTo("Karthik Walkin");
        assertThat(s5Data.path("registrationNumber").asText()).isEqualTo("TN 22 JC 5555");

        // Scenario 6: Existing Customer + Job-Card-Only Vehicle (mandatory reg number)
        String s6Body = String.format("""
                {"customerMode":"EXISTING","customerId":"%s",
                 "vehicleMode":"JOB_CARD_ONLY",
                 "vehicleInput":{"brandName":"Honda","modelName":"Shine","registrationNumber":"tn11bs4050"},
                 "complaints":[{"complaintText":"Mirror replacement","severity":"LOW"}]}
                """, existingCustomerId);
        String s6Res = mockMvc.perform(post("/api/v1/job-cards")
                        .header("Authorization", "Bearer " + receptionistToken)
                        .contentType(MediaType.APPLICATION_JSON).content(s6Body))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        assertThat(objectMapper.readTree(s6Res).path("data").path("summary").path("customerRegistered").asBoolean()).isTrue();
        assertThat(objectMapper.readTree(s6Res).path("data").path("summary").path("vehicleRegistered").asBoolean()).isFalse();

        // Scenario 15 (Billing compatibility for job-card-only): Add labour + create Estimate + Invoice!
        mockMvc.perform(post("/api/v1/job-cards/" + jcOnlyId + "/labour")
                        .header("Authorization", "Bearer " + receptionistToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(String.format("{\"serviceId\":\"%s\"}", serviceId)))
                .andExpect(status().isOk());

        String estRes = mockMvc.perform(post("/api/v1/estimates")
                        .header("Authorization", "Bearer " + receptionistToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(String.format("{\"jobCardId\":\"%s\"}", jcOnlyId)))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        String estId = objectMapper.readTree(estRes).path("data").path("id").asText();
        assertThat(objectMapper.readTree(estRes).path("data").path("customerName").asText()).isEqualTo("Karthik Walkin");

        String invRes = mockMvc.perform(post("/api/v1/invoices")
                        .header("Authorization", "Bearer " + cashierToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(String.format("{\"estimateId\":\"%s\"}", estId)))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        assertThat(objectMapper.readTree(invRes).path("data").path("customerName").asText()).isEqualTo("Karthik Walkin");

        // Scenarios 8, 9, 10, 11: Link Job-Card-Only Job Card later & preserve original snapshots
        String linkCustRes = mockMvc.perform(post("/api/v1/job-cards/" + jcOnlyId + "/link-customer")
                        .header("Authorization", "Bearer " + receptionistToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"fullName\":\"Karthik Registered\",\"primaryMobile\":\"9844444444\",\"city\":\"Chennai\",\"email\":\"karthik@vc360.test\"}"))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        JsonNode linkedCustJc = objectMapper.readTree(linkCustRes).path("data");
        assertThat(linkedCustJc.path("summary").path("customerRegistered").asBoolean()).isTrue();
        assertThat(linkedCustJc.path("summary").path("customerIncomplete").asBoolean()).isFalse();
        assertThat(linkedCustJc.path("customerSnapshot").path("fullName").asText()).isEqualTo("Karthik Walkin");

        String linkVehRes = mockMvc.perform(post("/api/v1/job-cards/" + jcOnlyId + "/link-vehicle")
                        .header("Authorization", "Bearer " + receptionistToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(String.format("{\"categoryId\":\"%s\",\"brandId\":\"%s\",\"modelId\":\"%s\",\"registrationNumber\":\"TN22JC5555\",\"colour\":\"Blue\"}",
                                vCatId, brandId, modelId)))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        JsonNode linkedVehJc = objectMapper.readTree(linkVehRes).path("data");
        assertThat(linkedVehJc.path("summary").path("vehicleRegistered").asBoolean()).isTrue();
        assertThat(linkedVehJc.path("vehicleSnapshot").path("brandName").asText()).isEqualTo("TVS");
        assertThat(linkedVehJc.path("vehicleSnapshot").path("registrationNumber").asText()).isEqualTo("TN 22 JC 5555");

        // Complete missing customer details later on quick-created customer
        String quickCustId = s2Summary.path("customerId").asText();
        String updatedCust = mockMvc.perform(put("/api/v1/customers/" + quickCustId)
                        .header("Authorization", "Bearer " + receptionistToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"fullName\":\"Bala Full Profile\",\"primaryMobile\":\"9822222222\",\"city\":\"Madurai\",\"address\":\"12 Main St\"}"))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        assertThat(objectMapper.readTree(updatedCust).path("data").path("incomplete").asBoolean()).isFalse();

        // Scenario 13: Unauthorized role (Mechanic cannot link customer or create job card; Tenant B gets 404)
        mockMvc.perform(post("/api/v1/job-cards/" + jcOnlyId + "/link-customer")
                        .header("Authorization", "Bearer " + mechanicToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"fullName\":\"Nope\",\"primaryMobile\":\"9999999999\"}"))
                .andExpect(status().isForbidden());

        mockMvc.perform(get("/api/v1/job-cards/" + jcOnlyId)
                        .header("Authorization", "Bearer " + ownerBToken))
                .andExpect(status().isNotFound());

        // Scenario 15: Reporting service-performance handles nullable vehicle_id without failing
        mockMvc.perform(get("/api/v1/reports/service-performance")
                        .header("Authorization", "Bearer " + ownerToken))
                .andExpect(status().isOk());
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
