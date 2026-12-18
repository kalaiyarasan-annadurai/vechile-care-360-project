package com.vehiclecare360.assistant;

import com.vehiclecare360.common.api.ApiResponse;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/v1/assistant")
public class AssistantController {

    private final AssistantService assistantService;

    public AssistantController(AssistantService assistantService) {
        this.assistantService = assistantService;
    }

    @GetMapping("/capabilities")
    @PreAuthorize("isAuthenticated()")
    public ApiResponse<AssistantService.CapabilitiesDto> capabilities() {
        return ApiResponse.ok(assistantService.getCapabilities());
    }

    @PostMapping("/chat")
    @PreAuthorize("isAuthenticated()")
    public ApiResponse<AssistantService.AssistantChatResponse> chat(@RequestBody AssistantService.AssistantChatRequest req) {
        return ApiResponse.ok(assistantService.chat(req));
    }
}
