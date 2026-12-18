package com.vehiclecare360.assistant;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.vehiclecare360.audit.AuditService;
import com.vehiclecare360.common.exception.BusinessException;
import com.vehiclecare360.common.tenant.TenantContext;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.web.client.RestClient;

import java.util.*;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

@Service
public class AssistantService {

    private static final Logger log = LoggerFactory.getLogger(AssistantService.class);
    private static final Pattern REG_NO_PATTERN = Pattern.compile("\\b[A-Z]{2}\\s?\\d{1,2}\\s?[A-Z]{0,3}\\s?\\d{3,4}\\b", Pattern.CASE_INSENSITIVE);
    private static final Pattern JOB_NO_PATTERN = Pattern.compile("\\bJC[-\\s]?[A-Z0-9-]{3,}\\b", Pattern.CASE_INSENSITIVE);
    private static final Pattern MOBILE_PATTERN = Pattern.compile("\\b\\d{10}\\b");

    private final AssistantToolsService toolsService;
    private final AuditService auditService;
    private final ObjectMapper objectMapper;
    private final RestClient restClient;
    private final String geminiApiKey;
    private final String geminiModel;

    public AssistantService(
            AssistantToolsService toolsService,
            AuditService auditService,
            ObjectMapper objectMapper,
            @Value("${vc360.assistant.gemini-api-key:}") String geminiApiKey,
            @Value("${vc360.assistant.gemini-model:gemini-3.5-flash-lite}") String geminiModel,
            @Value("${vc360.assistant.gemini-base-url:https://generativelanguage.googleapis.com}") String geminiBaseUrl
    ) {
        this.toolsService = toolsService;
        this.auditService = auditService;
        this.objectMapper = objectMapper;
        this.geminiApiKey = geminiApiKey != null ? geminiApiKey.trim() : "";
        this.geminiModel = geminiModel != null && !geminiModel.isBlank() ? geminiModel.trim() : "gemini-3.5-flash-lite";
        this.restClient = RestClient.builder().baseUrl(geminiBaseUrl).build();
    }

    public CapabilitiesDto getCapabilities() {
        return new CapabilitiesDto(
                !geminiApiKey.isBlank(),
                geminiModel,
                TenantContext.hasPermission("REPORT_VIEW_FINANCIAL"),
                TenantContext.hasPermission("INVENTORY_READ"),
                TenantContext.hasPermission("WASH_READ"),
                TenantContext.hasPermission("VEHICLE_READ"),
                TenantContext.hasPermission("JOBCARD_READ")
        );
    }

    public AssistantChatResponse chat(AssistantChatRequest req) {
        String lang = "ta".equalsIgnoreCase(req.language()) ? "ta" : "en";
        String userText = req.message() != null ? req.message().trim() : "";
        boolean hasAudio = req.audioBase64() != null && !req.audioBase64().isBlank();

        if (userText.isBlank() && !hasAudio) {
            throw new BusinessException("PROMPT_REQUIRED", "Provide a text message or voice recording.");
        }
        if (hasAudio && req.audioBase64().length() > 8_000_000) {
            throw new BusinessException("AUDIO_TOO_LARGE", "Voice clip must be under 6 MB.");
        }

        List<AssistantToolsService.AssistantCard> collectedCards = new ArrayList<>();
        List<String> toolsUsed = new ArrayList<>();

        AssistantChatResponse response;
        if (!geminiApiKey.isBlank()) {
            try {
                response = callGeminiWithTools(userText, req.audioBase64(), req.audioMimeType(), lang, req.history(), collectedCards, toolsUsed);
            } catch (Exception ex) {
                log.warn("Gemini assistant call failed, falling back to deterministic assistant: {}", ex.getMessage());
                response = deterministicFallback(userText, hasAudio, lang, collectedCards, toolsUsed, true);
            }
        } else {
            response = deterministicFallback(userText, hasAudio, lang, collectedCards, toolsUsed, false);
        }

        auditService.log(
                "ASSISTANT_QUERY",
                "ASSISTANT",
                TenantContext.getBranchId().toString(),
                "Assistant query (" + lang + ") via " + response.mode() + " tools=" + String.join(",", toolsUsed)
        );
        return response;
    }

    private AssistantChatResponse callGeminiWithTools(
            String userText,
            String audioBase64,
            String audioMimeType,
            String lang,
            List<ChatTurn> history,
            List<AssistantToolsService.AssistantCard> collectedCards,
            List<String> toolsUsed
    ) throws Exception {
        List<Map<String, Object>> contents = new ArrayList<>();
        if (history != null) {
            int start = Math.max(0, history.size() - 6);
            for (int i = start; i < history.size(); i++) {
                ChatTurn turn = history.get(i);
                if (turn.text() == null || turn.text().isBlank()) continue;
                String role = "assistant".equalsIgnoreCase(turn.role()) ? "model" : "user";
                contents.add(Map.of("role", role, "parts", List.of(Map.of("text", turn.text()))));
            }
        }

        List<Map<String, Object>> userParts = new ArrayList<>();
        if (audioBase64 != null && !audioBase64.isBlank()) {
            String mime = audioMimeType != null && !audioMimeType.isBlank() ? audioMimeType : "audio/webm";
            userParts.add(Map.of("inlineData", Map.of("mimeType", mime, "data", audioBase64)));
        }
        userParts.add(Map.of("text", !userText.isBlank() ? userText : "Please transcribe and answer my voice query."));
        contents.add(Map.of("role", "user", "parts", userParts));

        String finalText = "";
        for (int round = 0; round < 4; round++) {
            Map<String, Object> body = new LinkedHashMap<>();
            body.put("systemInstruction", Map.of("parts", List.of(Map.of("text", buildSystemPrompt(lang)))));
            body.put("contents", contents);
            body.put("tools", List.of(Map.of("functionDeclarations", buildToolDeclarations())));
            body.put("generationConfig", Map.of("temperature", 0.3, "maxOutputTokens", 700));

            String raw = restClient.post()
                    .uri("/v1beta/models/{model}:generateContent?key={key}", geminiModel, geminiApiKey)
                    .body(body)
                    .retrieve()
                    .body(String.class);

            JsonNode root = objectMapper.readTree(raw);
            JsonNode candidate = root.path("candidates").path(0);
            JsonNode contentNode = candidate.path("content");
            JsonNode partsNode = contentNode.path("parts");
            if (!partsNode.isArray() || partsNode.isEmpty()) {
                break;
            }

            List<Map<String, Object>> modelPartsForHistory = new ArrayList<>();
            List<Map<String, Object>> fnResponseParts = new ArrayList<>();
            StringBuilder textBuf = new StringBuilder();

            for (JsonNode p : partsNode) {
                if (p.has("functionCall")) {
                    JsonNode fc = p.get("functionCall");
                    String fnName = fc.path("name").asText();
                    @SuppressWarnings("unchecked")
                    Map<String, Object> fnArgs = objectMapper.convertValue(fc.path("args"), Map.class);
                    toolsUsed.add(fnName);

                    var result = toolsService.executeTool(fnName, fnArgs);
                    collectedCards.addAll(result.cards());

                    @SuppressWarnings("unchecked")
                    Map<String, Object> rawPart = objectMapper.convertValue(p, Map.class);
                    modelPartsForHistory.add(rawPart);
                    fnResponseParts.add(Map.of("functionResponse", Map.of(
                            "name", fnName,
                            "response", Map.of("result", result.data())
                    )));
                } else if (p.has("text")) {
                    String txt = p.path("text").asText("");
                    textBuf.append(txt);
                    @SuppressWarnings("unchecked")
                    Map<String, Object> rawPart = objectMapper.convertValue(p, Map.class);
                    modelPartsForHistory.add(rawPart);
                }
            }

            if (!fnResponseParts.isEmpty()) {
                contents.add(Map.of("role", "model", "parts", modelPartsForHistory));
                contents.add(Map.of("role", "user", "parts", fnResponseParts));
            } else {
                finalText = textBuf.toString().trim();
                break;
            }
        }

        if (finalText.isBlank()) {
            finalText = lang.equals("ta")
                    ? "உங்கள் கோரிக்கைக்குப் பதில் தயாரிக்க முடியவில்லை. மீண்டும் முயற்சிக்கவும்."
                    : "Could not compose an answer right now. Please try asking again.";
        }

        List<AssistantToolsService.AssistantCard> dedupedCards = dedupeCards(collectedCards);
        return new AssistantChatResponse(
                finalText,
                toSpeechFriendly(finalText),
                userText,
                lang,
                "GEMINI_AI",
                toolsUsed,
                dedupedCards
        );
    }

    private AssistantChatResponse deterministicFallback(
            String userText,
            boolean hasAudio,
            String lang,
            List<AssistantToolsService.AssistantCard> cards,
            List<String> toolsUsed,
            boolean apiError
    ) {
        if (hasAudio && userText.isBlank()) {
            String msg = lang.equals("ta")
                    ? "நேரடி ஆடியோ பகுப்பாய்வுக்கு GEMINI_API_KEY தேவை. உலாவி மைக் (Chrome/Android) அல்லது உரை வழியாகக் கேட்கவும்."
                    : "Server audio transcription requires GEMINI_API_KEY. Please use the live browser mic (Chrome/Android) or type your question.";
            return new AssistantChatResponse(msg, msg, "", lang, "LOCAL_LOOKUP", List.of(), List.of());
        }

        String qLower = userText.toLowerCase();
        String regMatch = extractMatch(REG_NO_PATTERN, userText);
        String jobMatch = extractMatch(JOB_NO_PATTERN, userText);
        String mobileMatch = extractMatch(MOBILE_PATTERN, userText);

        StringBuilder reply = new StringBuilder();

        if (jobMatch != null) {
            toolsUsed.add("get_job_card_detail");
            var res = toolsService.getJobCardDetail(jobMatch);
            cards.addAll(res.cards());
            if (res.allowed()) {
                Map<String, Object> d = res.data();
                reply.append(lang.equals("ta")
                        ? String.format("வேலை அட்டை %s நிலை: %s. வாகனம்: %s (%s). வாடிக்கையாளர்: %s (%s). மெக்கானிக்: %s.",
                        d.get("jobCardNumber"), d.get("status"), d.get("registrationNumber"), d.get("vehicle"),
                        d.get("customerName"), d.get("customerMobile"), d.get("assignedMechanic"))
                        : String.format("Job Card %s is currently %s for %s (%s). Customer: %s (%s). Assigned Mechanic: %s.",
                        d.get("jobCardNumber"), d.get("status"), d.get("registrationNumber"), d.get("vehicle"),
                        d.get("customerName"), d.get("customerMobile"), d.get("assignedMechanic")));
            } else {
                reply.append(res.data().get("message"));
            }
        } else if (regMatch != null || mobileMatch != null || containsAny(qLower, "history", "vehicle", "bike", "car", "வரலாறு", "வாகனம்")) {
            String searchQ = regMatch != null ? regMatch : (mobileMatch != null ? mobileMatch : extractKeywordSubject(userText));
            toolsUsed.add("search_vehicle_history");
            var res = toolsService.searchVehicleHistory(searchQ);
            cards.addAll(res.cards());
            if (!res.allowed()) {
                reply.append(res.data().get("message"));
            } else if (((Number) res.data().get("count")).intValue() == 0) {
                reply.append(lang.equals("ta")
                        ? "பொருந்தும் வாகனப் பதிவு எதுவும் கிடைக்கவில்லை."
                        : "No matching vehicle or service history was found.");
            } else {
                reply.append(lang.equals("ta")
                        ? res.data().get("count") + " வாகன விவரம்/வரலாறு கீழே கொடுக்கப்பட்டுள்ளது."
                        : "Found " + res.data().get("count") + " matching vehicle record(s). Check the card below to open full service history.");
            }
        } else if (containsAny(qLower, "low stock", "stock", "part", "spare", "inventory", "சரக்கு", "உதிரி")) {
            boolean lowOnly = containsAny(qLower, "low", "alert", "shortage", "குறை");
            toolsUsed.add("get_inventory_status");
            var res = toolsService.getInventoryStatus("", lowOnly);
            cards.addAll(res.cards());
            reply.append(!res.allowed()
                    ? String.valueOf(res.data().get("message"))
                    : (lang.equals("ta")
                    ? res.data().get("count") + " உதிரிபாக பதிவுகள் கண்டறியப்பட்டன."
                    : "Found " + res.data().get("count") + (lowOnly ? " low-stock spare part(s)." : " spare part item(s).")));
        } else if (containsAny(qLower, "wash", "foam", "token", "வாஷ்", "டோக்கன்")) {
            toolsUsed.add("get_wash_queue");
            var res = toolsService.getWashQueue("");
            cards.addAll(res.cards());
            reply.append(!res.allowed()
                    ? String.valueOf(res.data().get("message"))
                    : (lang.equals("ta")
                    ? "வாட்டர் வாஷ் வரிசையில் " + res.data().get("count") + " பதிவுகள் உள்ளன."
                    : "There are " + res.data().get("count") + " recent water wash booking(s)."));
        } else if (containsAny(qLower, "invoice", "bill", "due", "outstanding", "revenue", "cash", "payment", "பில்", "வருமானம்", "நிலுவை")) {
            boolean outOnly = containsAny(qLower, "due", "outstanding", "pending", "நிலுவை");
            toolsUsed.add("get_financial_and_invoices");
            var res = toolsService.getFinancialAndInvoices("", outOnly);
            cards.addAll(res.cards());
            reply.append(!res.allowed()
                    ? String.valueOf(res.data().get("message"))
                    : (lang.equals("ta")
                    ? res.data().get("count") + " பில் விவரங்கள் கீழே உள்ளன."
                    : "Found " + res.data().get("count") + " invoice record(s) in your branch."));
        } else if (containsAny(qLower, "job", "today", "summary", "dashboard", "ready", "status", "வேலை", "இன்று", "முகப்பு")) {
            toolsUsed.add("get_dashboard_summary");
            var res = toolsService.getDashboardSummary();
            cards.addAll(res.cards());
            Map<String, Object> d = res.data();
            reply.append(lang.equals("ta")
                    ? String.format("இன்று %s வேலை அட்டைகள், %s செயலில் உள்ளன, %s ஒப்படைக்கத் தயார்.",
                    d.getOrDefault("todayJobCards", 0), d.getOrDefault("jobsInProgress", 0), d.getOrDefault("readyForDelivery", 0))
                    : String.format("Today's status: %s job cards received, %s active in workshop, and %s ready for delivery.",
                    d.getOrDefault("todayJobCards", 0), d.getOrDefault("jobsInProgress", 0), d.getOrDefault("readyForDelivery", 0)));
        } else {
            String note = apiError
                    ? "Gemini API unavailable right now; using direct shop lookup. "
                    : "Configure GEMINI_API_KEY on the backend to unlock full natural AI conversation & 2-wheeler technical Q&A. ";
            reply.append(lang.equals("ta")
                    ? "வாகன எண் (எ.கா. TN09AB1234), வேலை அட்டை எண், வாஷ், சரக்கு அல்லது இன்றைய நிலை பற்றி கேளுங்கள். பொது 2-வீலர் தொழில்நுட்ப கேள்விகளுக்கு GEMINI_API_KEY அமைக்கவும்."
                    : note + "Meanwhile, try asking about a registration number (e.g. TN09AB1234), job cards, wash queue, low stock, or invoices.");
        }

        String text = reply.toString();
        return new AssistantChatResponse(text, toSpeechFriendly(text), userText, lang, "LOCAL_LOOKUP", toolsUsed, dedupeCards(cards));
    }

    private String buildSystemPrompt(String lang) {
        return """
                You are the VehicleCare 360 Voice & Workshop Assistant for an Indian multi-vehicle service center (two-wheelers, scooters, motorcycles, three-wheelers, and cars).
                Target response language: %s (if user writes/speaks Tamil or Tanglish, respond naturally in Tamil unless they ask in English; if English, respond cleanly in English).

                RULES:
                1. Strictly READ-ONLY: Never claim you modified, created, billed, or updated any database record. Direct staff to the appropriate app screen if they ask to make changes.
                2. Always use the provided tools for ANY shop-specific question (customers, vehicles, service history, job cards, wash queue, spare parts/stock, service prices, invoices, revenue, appointments). Never invent or estimate shop numbers.
                3. Respect RBAC: If a tool returns ACCESS_DENIED, politely inform the user they do not have permission for that data.
                4. General 2-wheeler & automotive Q&A: If the question is general technical/mechanical doubt (e.g. engine oil grade, tappet noise, chain slack, spark plug, BS6 FI warning, battery voltage, brake pads, foam wash tips), provide concise, practical guidance for service center staff and mention verifying exact OEM service manual specs for tolerances.
                5. Keep answers concise, clear, and easy to hear read aloud on a mobile phone in a busy workshop.
                """.formatted("ta".equals(lang) ? "Tamil (தமிழ்)" : "English");
    }

    private List<Map<String, Object>> buildToolDeclarations() {
        return List.of(
                fnDecl("get_dashboard_summary", "Get today's job card counts, active washes, low stock alerts, upcoming appointments, and branch billing/cash totals (if permitted).", Map.of(), List.of()),
                fnDecl("search_vehicle_history", "Search vehicles and retrieve longitudinal service history (complaints, diagnoses, repairs, replaced parts, odometer) by registration number, brand/model, customer mobile, or name.",
                        Map.of("query", Map.of("type", "STRING", "description", "Vehicle registration number, model, customer mobile, or name")), List.of("query")),
                fnDecl("search_customers", "Search customers by name or mobile number.",
                        Map.of("query", Map.of("type", "STRING", "description", "Customer name or mobile")), List.of("query")),
                fnDecl("search_job_cards", "List or search job cards in the current branch by query or status (e.g. VEHICLE_RECEIVED, REPAIR_IN_PROGRESS, QUALITY_CHECK, READY_FOR_DELIVERY).",
                        Map.of(
                                "query", Map.of("type", "STRING", "description", "Optional job card number, reg no, customer name/mobile"),
                                "status", Map.of("type", "STRING", "description", "Optional status filter")
                        ), List.of()),
                fnDecl("get_job_card_detail", "Get detailed complaints, diagnoses, repairs, and issued spare parts for a specific job card number.",
                        Map.of("jobCardNumber", Map.of("type", "STRING", "description", "Job card number e.g. JC-2026-0001")), List.of("jobCardNumber")),
                fnDecl("get_wash_queue", "Get water wash queue bookings and statuses.",
                        Map.of("status", Map.of("type", "STRING", "description", "Optional status e.g. RECEIVED, IN_PROGRESS, QUALITY_CHECK, COMPLETED")), List.of()),
                fnDecl("get_inventory_status", "Search spare parts inventory and check low-stock alerts.",
                        Map.of(
                                "query", Map.of("type", "STRING", "description", "Optional part name, code, or brand"),
                                "lowStockOnly", Map.of("type", "BOOLEAN", "description", "True to list only low stock parts")
                        ), List.of()),
                fnDecl("get_service_and_wash_catalog", "Get configured service packages, labour prices, and water wash prices.",
                        Map.of("query", Map.of("type", "STRING", "description", "Optional keyword")), List.of()),
                fnDecl("get_financial_and_invoices", "Search invoices, balance dues, and financial totals (requires financial/invoice permission).",
                        Map.of(
                                "query", Map.of("type", "STRING", "description", "Optional invoice number, customer name, or reg no"),
                                "outstandingOnly", Map.of("type", "BOOLEAN", "description", "True to list only unpaid/partially paid invoices")
                        ), List.of()),
                fnDecl("get_appointments", "Get upcoming service appointments.",
                        Map.of("query", Map.of("type", "STRING", "description", "Optional customer name or reg no")), List.of())
        );
    }

    private Map<String, Object> fnDecl(String name, String description, Map<String, Object> props, List<String> required) {
        Map<String, Object> params = new LinkedHashMap<>();
        params.put("type", "OBJECT");
        params.put("properties", props);
        if (!required.isEmpty()) {
            params.put("required", required);
        }
        return Map.of("name", name, "description", description, "parameters", params);
    }

    private List<AssistantToolsService.AssistantCard> dedupeCards(List<AssistantToolsService.AssistantCard> cards) {
        Map<String, AssistantToolsService.AssistantCard> unique = new LinkedHashMap<>();
        for (var c : cards) {
            unique.putIfAbsent(c.type() + "::" + c.title() + "::" + c.route(), c);
        }
        return new ArrayList<>(unique.values()).stream().limit(8).toList();
    }

    private String toSpeechFriendly(String text) {
        return text.replaceAll("[*#_`]", "").replaceAll("\\s+", " ").trim();
    }

    private String extractMatch(Pattern p, String input) {
        Matcher m = p.matcher(input);
        return m.find() ? m.group().trim() : null;
    }

    private boolean containsAny(String haystack, String... needles) {
        for (String n : needles) {
            if (haystack.contains(n)) return true;
        }
        return false;
    }

    private String extractKeywordSubject(String input) {
        return input.replaceAll("(?i)\\b(show|check|get|find|history|service|for|of|vehicle|bike|car|status)\\b", "")
                .replaceAll("\\s+", " ").trim();
    }

    public record ChatTurn(String role, String text) {}

    public record AssistantChatRequest(
            String message,
            String audioBase64,
            String audioMimeType,
            String language,
            List<ChatTurn> history
    ) {}

    public record AssistantChatResponse(
            String replyText,
            String speechText,
            String transcript,
            String language,
            String mode,
            List<String> toolsUsed,
            List<AssistantToolsService.AssistantCard> cards
    ) {}

    public record CapabilitiesDto(
            boolean geminiConfigured,
            String model,
            boolean canViewFinancial,
            boolean canViewInventory,
            boolean canViewWash,
            boolean canViewVehicles,
            boolean canViewJobCards
    ) {}
}
