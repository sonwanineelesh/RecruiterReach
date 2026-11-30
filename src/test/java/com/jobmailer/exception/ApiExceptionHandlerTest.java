package com.jobmailer.exception;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;

import static org.hamcrest.Matchers.hasSize;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
class ApiExceptionHandlerTest {

    @Autowired
    private MockMvc mockMvc;

    @Test
    void invalidRequestReturnsActionableValidationErrors() throws Exception {
        mockMvc.perform(post("/api/emails/preview")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"subject":"","body":"","recipients":[]}
                                """))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value("Request validation failed."))
                .andExpect(jsonPath("$.details", hasSize(3)));
    }

    @Test
    void malformedJsonReturnsConsistentErrorResponse() throws Exception {
        mockMvc.perform(post("/api/emails/preview")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{invalid json"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message")
                        .value("Request body is missing or contains invalid JSON."));
    }

    @Test
    void unknownEndpointReturnsActionableNotFoundError() throws Exception {
        mockMvc.perform(get("/api/emails/unknown"))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.message").value("The requested API endpoint was not found."));
    }
}
