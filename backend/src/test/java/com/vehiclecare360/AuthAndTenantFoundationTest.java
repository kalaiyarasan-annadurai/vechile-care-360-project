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
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@Transactional
class AuthAndTenantFoundationTest {

    @Autowired MockMvc mockMvc;
    @Autowired ObjectMapper objectMapper;
    @Autowired OrganizationRepository orgRepo;
    @Autowired BranchRepository branchRepo;
    @Autowired UserRepository userRepo;
    @Autowired RoleRepository roleRepo;
    @Autowired PasswordEncoder passwordEncoder;

    @Test
    void loginRefreshAndBranchValidationWork() throws Exception {
        Organization org = new Organization();
        org.setName("Test Auto Care");
        org = orgRepo.save(org);

        Branch branch = new Branch();
        branch.setOrganizationId(org.getId());
        branch.setCode("T-01");
        branch.setName("Test Branch");
        branch.setPrimary(true);
        branch = branchRepo.save(branch);

        Role ownerRole = roleRepo.findByCode("OWNER").orElseThrow();
        User owner = new User();
        owner.setOrganizationId(org.getId());
        owner.setPrimaryBranchId(branch.getId());
        owner.setFullName("Test Owner");
        owner.setEmail("owner@testcare.local");
        owner.setPasswordHash(passwordEncoder.encode("Secret@123"));
        owner.getRoles().add(ownerRole);
        owner.getBranchIds().add(branch.getId());
        userRepo.save(owner);

        String loginRes = mockMvc.perform(post("/api/v1/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"owner@testcare.local\",\"password\":\"Secret@123\"}"))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();

        JsonNode root = objectMapper.readTree(loginRes);
        String accessToken = root.path("data").path("accessToken").asText();
        String refreshToken = root.path("data").path("refreshToken").asText();
        assertThat(accessToken).isNotBlank();
        assertThat(refreshToken).isNotBlank();

        mockMvc.perform(get("/api/v1/auth/me")
                        .header("Authorization", "Bearer " + accessToken)
                        .header("X-Branch-Id", branch.getId().toString()))
                .andExpect(status().isOk());

        // Cross-org / invalid branch ID rejected
        Organization otherOrg = new Organization();
        otherOrg.setName("Other Org");
        otherOrg = orgRepo.save(otherOrg);
        Branch otherBranch = new Branch();
        otherBranch.setOrganizationId(otherOrg.getId());
        otherBranch.setCode("O-01");
        otherBranch.setName("Other Branch");
        otherBranch = branchRepo.save(otherBranch);

        mockMvc.perform(get("/api/v1/auth/me")
                        .header("Authorization", "Bearer " + accessToken)
                        .header("X-Branch-Id", otherBranch.getId().toString()))
                .andExpect(status().isForbidden());
    }
}
