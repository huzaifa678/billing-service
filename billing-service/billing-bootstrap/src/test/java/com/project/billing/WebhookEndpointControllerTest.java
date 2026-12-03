package com.project.billing;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.project.billing.adapter.in.rest.webhook.WebhookEndpointController;
import com.project.billing.adapter.in.rest.webhook.WebhookEndpointRestMapper;
import com.project.billing.adapter.in.rest.webhook.dto.RegisterWebhookEndpointRequest;
import com.project.billing.application.webhook.port.in.WebhookEndpointManagementUseCase;
import com.project.billing.application.webhook.port.in.WebhookEndpointQueries;
import com.project.billing.domain.shared.CustomerId;
import com.project.billing.domain.webhook.WebhookEndpoint;
import com.project.billing.domain.webhook.WebhookEndpointId;
import com.project.billing.domain.webhook.WebhookEventType;
import com.project.billing.domain.webhook.exception.WebhookEndpointNotFoundException;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import java.time.Instant;
import java.util.EnumSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@WebMvcTest(controllers = WebhookEndpointController.class)
@Import(WebhookEndpointRestMapper.class)
@ActiveProfiles("test")
class WebhookEndpointControllerTest {

    private static final String USER_ID = "X-User-Id";

    private final ObjectMapper objectMapper = new ObjectMapper().findAndRegisterModules();

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private WebhookEndpointManagementUseCase management;
    @MockitoBean
    private WebhookEndpointQueries queries;

    private static WebhookEndpoint endpoint(UUID customerId, String secret) {
        return WebhookEndpoint.reconstitute(
                WebhookEndpointId.of(UUID.randomUUID()),
                CustomerId.of(customerId),
                "https://acme.example.com/hook",
                secret,
                EnumSet.of(WebhookEventType.INVOICE_PAID),
                true,
                Instant.now(),
                Instant.now()
        );
    }

    @Test
    void register_returnsCreatedWithSecret() throws Exception {
        UUID customerId = UUID.randomUUID();
        when(management.register(any())).thenReturn(endpoint(customerId, "whsec_new"));

        RegisterWebhookEndpointRequest request = new RegisterWebhookEndpointRequest(
                "https://acme.example.com/hook",
                Set.of(WebhookEventType.INVOICE_PAID, WebhookEventType.INVOICE_FAILED));

        mockMvc.perform(post("/api/v1/billing/webhooks")
                        .header(USER_ID, customerId.toString())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(request)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.id").exists())
                .andExpect(jsonPath("$.customerId").value(customerId.toString()))
                .andExpect(jsonPath("$.secret").value("whsec_new"));
    }

    @Test
    void register_missingIdentityHeader_returnsBadRequest() throws Exception {
        RegisterWebhookEndpointRequest request = new RegisterWebhookEndpointRequest(
                "https://acme.example.com/hook", Set.of(WebhookEventType.INVOICE_PAID));

        mockMvc.perform(post("/api/v1/billing/webhooks")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(request)))
                .andExpect(status().isBadRequest());
    }

    @Test
    void register_nonHttpsUrl_returnsBadRequest() throws Exception {
        mockMvc.perform(post("/api/v1/billing/webhooks")
                        .header(USER_ID, UUID.randomUUID().toString())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"url\":\"http://insecure.example.com\",\"eventTypes\":[\"INVOICE_PAID\"]}"))
                .andExpect(status().isBadRequest());
    }

    @Test
    void register_emptyEventTypes_returnsBadRequest() throws Exception {
        mockMvc.perform(post("/api/v1/billing/webhooks")
                        .header(USER_ID, UUID.randomUUID().toString())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"url\":\"https://acme.example.com/hook\",\"eventTypes\":[]}"))
                .andExpect(status().isBadRequest());
    }

    @Test
    void list_returnsCallersEndpointsWithoutSecret() throws Exception {
        UUID customerId = UUID.randomUUID();
        when(queries.listByCustomer(customerId))
                .thenReturn(List.of(endpoint(customerId, "whsec_a"), endpoint(customerId, "whsec_b")));

        mockMvc.perform(get("/api/v1/billing/webhooks").header(USER_ID, customerId.toString()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(2))
                .andExpect(jsonPath("$[0].secret").doesNotExist());
        verify(queries).listByCustomer(customerId);
    }

    @Test
    void get_returnsEndpointWithoutSecret() throws Exception {
        UUID id = UUID.randomUUID();
        UUID customerId = UUID.randomUUID();
        when(queries.getById(id, customerId)).thenReturn(endpoint(customerId, "whsec_hidden"));

        mockMvc.perform(get("/api/v1/billing/webhooks/{id}", id).header(USER_ID, customerId.toString()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").exists())
                .andExpect(jsonPath("$.secret").doesNotExist());
    }

    @Test
    void get_unknownOrNotOwned_returnsNotFound() throws Exception {
        UUID id = UUID.randomUUID();
        UUID customerId = UUID.randomUUID();
        when(queries.getById(id, customerId)).thenThrow(WebhookEndpointNotFoundException.of(id.toString()));

        mockMvc.perform(get("/api/v1/billing/webhooks/{id}", id).header(USER_ID, customerId.toString()))
                .andExpect(status().isNotFound());
    }

    @Test
    void rotateSecret_returnsNewSecret() throws Exception {
        UUID id = UUID.randomUUID();
        UUID customerId = UUID.randomUUID();
        when(management.rotateSecret(id, customerId)).thenReturn(endpoint(customerId, "whsec_rotated"));

        mockMvc.perform(post("/api/v1/billing/webhooks/{id}/rotate-secret", id)
                        .header(USER_ID, customerId.toString()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.secret").value("whsec_rotated"));
    }

    @Test
    void delete_returnsNoContent() throws Exception {
        UUID id = UUID.randomUUID();
        UUID customerId = UUID.randomUUID();

        mockMvc.perform(delete("/api/v1/billing/webhooks/{id}", id).header(USER_ID, customerId.toString()))
                .andExpect(status().isNoContent());

        verify(management).delete(id, customerId);
    }
}
