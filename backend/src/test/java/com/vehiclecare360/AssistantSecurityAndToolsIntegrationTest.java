package com.vehiclecare360;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.vehiclecare360.branch.Branch;
import com.vehiclecare360.branch.BranchRepository;
import com.vehiclecare360.identity.Role;
import com.vehiclecare360.identity.RoleRepository;
import com.vehiclecare360.identity.User;
import com.vehiclecare360.identity.UserRepository;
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
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@Transactional
class AssistantSecurityAndToolsIntegrationTest {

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

    private UUID orgAId, branchAId, orgBId, branchBId;
    private UUID vCatId, brandId, modelId;
    private String ownerAToken, mechanicAToken, ownerBToken;

    @BeforeEach
    void setup() throws Exception {
        Organization orgA = new Organization();
        orgA.setName("AI Care Org A");
        orgA.setInvoicePrefix("AIA");
        orgA = orgRepo.save(orgA);
        orgAId = orgA.getId();

        Branch branchA = new Branch();
        branchA.setOrganizationId(orgAId);
        branchA.setCode("AIA-01");
        branchA.setName("AI Main A");
        branchA.setPrimary(true);
        branchA = branchRepo.save(branchA);
        branchAId = branchA.getId();

        createUser(orgAId, branchAId, "owner.ai@vc360.test", "OWNER", "Owner AI");
        createUser(orgAId, branchAId, "mech.ai@vc360.test", "MECHANIC", "Mech AI");

        Organization orgB = new Organization();
        orgB.setName("AI Care Org B");
        orgB.setInvoicePrefix("AIB");
        orgB = orgRepo.save(orgB);
        orgBId = orgB.getId();

        Branch branchB = new Branch();
        branchB.setOrganizationId(orgBId);
        branchB.setCode("AIB-01");
        branchB.setName("AI Main B");
        branchB.setPrimary(true);
        branchB = branchRepo.save(branchB);
        branchBId = branchB.getId();
        createUser(orgBId, branchBId, "ownerB.ai@vc360.test", "OWNER", "Owner B AI");

        VehicleCategory vc = new VehicleCategory();
        vc.setOrganizationId(orgAId);
        vc.setCode("TWO_WHEELER");
        vc.setName("Two-Wheeler");
        vCatId = vCatRepo.save(vc).getId();

        VehicleBrand vb = new VehicleBrand();
        vb.setOrganizationId(orgAId);
        vb.setName("Yamaha");
        brandId = vBrandRepo.save(vb).getId();

        VehicleModel vm = new VehicleModel();
        vm.setOrganizationId(orgAId);
        vm.setCategoryId(vCatId);
        vm.setBrandId(brandId);
        vm.setName("R15 V4");
        modelId = vModelRepo.save(vm).getId();

        ownerAToken = login("owner.ai@vc360.test");
        mechanicAToken = login("mech.ai@vc360.test");
        ownerBToken = login("ownerB.ai@vc360.test");
    }

    @Test
    void enforcesRbacAndTenantIsolationAcrossAssistantQueries() throws Exception {
        // Seed customer, vehicle, and job card in Org A
        String custRes = mockMvc.perform(post("/api/v1/customers")
                        .header("Authorization", "Bearer " + ownerAToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"fullName\":\"Vignesh Rider\",\"primaryMobile\":\"9876500001\"}"))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        String customerId = objectMapper.readTree(custRes).path("data").path("id").asText();

        String vehRes = mockMvc.perform(post("/api/v1/vehicles")
                        .header("Authorization", "Bearer " + ownerAToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(String.format("{\"customerId\":\"%s\",\"categoryId\":\"%s\",\"brandId\":\"%s\",\"modelId\":\"%s\",\"registrationNumber\":\"TN09AI7777\",\"vinNumber\":\"MD9VIN123456789\"}",
                                customerId, vCatId, brandId, modelId)))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        String vehicleId = objectMapper.readTree(vehRes).path("data").path("id").asText();

        mockMvc.perform(post("/api/v1/job-cards")
                        .header("Authorization", "Bearer " + ownerAToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(String.format("{\"customerId\":\"%s\",\"vehicleId\":\"%s\",\"odometerReading\":3500,\"complaints\":[{\"complaintText\":\"Chain noise\",\"severity\":\"MEDIUM\"}]}",
                                customerId, vehicleId)))
                .andExpect(status().isOk());

        // Capabilities differ cleanly by role
        String mechCaps = mockMvc.perform(get("/api/v1/assistant/capabilities")
                        .header("Authorization", "Bearer " + mechanicAToken))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        assertThat(objectMapper.readTree(mechCaps).path("data").path("canViewFinancial").asBoolean()).isFalse();

        String ownerCaps = mockMvc.perform(get("/api/v1/assistant/capabilities")
                        .header("Authorization", "Bearer " + ownerAToken))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        assertThat(objectMapper.readTree(ownerCaps).path("data").path("canViewFinancial").asBoolean()).isTrue();

        // Owner A queries TN09AI7777 via assistant (English) -> gets interactive vehicle card
        String vehChat = mockMvc.perform(post("/api/v1/assistant/chat")
                        .header("Authorization", "Bearer " + ownerAToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"message\":\"Show history for TN09AI7777\",\"language\":\"en\"}"))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        JsonNode vehChatData = objectMapper.readTree(vehChat).path("data");
        assertThat(vehChatData.path("cards").size()).isGreaterThan(0);
        assertThat(vehChatData.path("cards").get(0).path("title").asText()).contains("TN09AI7777");

        // Owner A queries today summary in Tamil
        String taChat = mockMvc.perform(post("/api/v1/assistant/chat")
                        .header("Authorization", "Bearer " + ownerAToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"message\":\"இன்றைய வேலை அட்டை நிலை என்ன?\",\"language\":\"ta\"}"))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        assertThat(objectMapper.readTree(taChat).path("data").path("language").asText()).isEqualTo("ta");
        assertThat(objectMapper.readTree(taChat).path("data").path("cards").size()).isGreaterThan(0);

        // Mechanic CANNOT query financial invoices via assistant
        String mechFin = mockMvc.perform(post("/api/v1/assistant/chat")
                        .header("Authorization", "Bearer " + mechanicAToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"message\":\"Show outstanding invoices and revenue\",\"language\":\"en\"}"))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        assertThat(objectMapper.readTree(mechFin).path("data").path("replyText").asText()).containsIgnoringCase("permission");
        assertThat(objectMapper.readTree(mechFin).path("data").path("cards").size()).isEqualTo(0);

        // Tenant B CANNOT see Org A's TN09AI7777 vehicle
        String orgBChat = mockMvc.perform(post("/api/v1/assistant/chat")
                        .header("Authorization", "Bearer " + ownerBToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"message\":\"Show history for TN09AI7777\",\"language\":\"en\"}"))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        assertThat(objectMapper.readTree(orgBChat).path("data").path("cards").size()).isEqualTo(0);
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
