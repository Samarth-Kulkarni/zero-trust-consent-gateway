package com.zerotrust.gateway;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.zerotrust.gateway.dto.CreateConsentRequest;
import com.zerotrust.gateway.entity.ConsentEntity;
import com.zerotrust.gateway.entity.FintechAppEntity;
import com.zerotrust.gateway.entity.UserEntity;
import com.zerotrust.gateway.repository.ConsentRepository;
import com.zerotrust.gateway.repository.FintechAppRepository;
import com.zerotrust.gateway.repository.UserRepository;
import com.zerotrust.gateway.service.AuthorizationClient;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.mockito.Mockito;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Primary;
import org.springframework.http.MediaType;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;

import java.time.OffsetDateTime;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest(properties = {
    "spring.datasource.url=jdbc:h2:mem:testdb;DB_CLOSE_DELAY=-1;MODE=PostgreSQL",
    "spring.datasource.driver-class-name=org.h2.Driver",
    "spring.datasource.username=sa",
    "spring.datasource.password=",
    "spring.jpa.database-platform=org.hibernate.dialect.H2Dialect",
    "spring.jpa.hibernate.ddl-auto=none",
    "spring.flyway.enabled=false",
    "spring.security.oauth2.resourceserver.jwt.jwk-set-uri=https://dummy-jwk-set-uri"
})
@AutoConfigureMockMvc
@ActiveProfiles("test")
class ConsentLifecycleTests {

    private static final AuthorizationClient mockAuthClient = Mockito.mock(AuthorizationClient.class);
    private static final ConsentRepository mockConsentRepo = Mockito.mock(ConsentRepository.class);
    private static final UserRepository mockUserRepo = Mockito.mock(UserRepository.class);
    private static final FintechAppRepository mockAppRepo = Mockito.mock(FintechAppRepository.class);
    private static final com.zerotrust.gateway.service.AiEngineClient mockAiEngineClient = Mockito.mock(com.zerotrust.gateway.service.AiEngineClient.class);

    @TestConfiguration
    static class TestConfig {
        @Bean
        @Primary
        public AuthorizationClient testAuthorizationClient() {
            return mockAuthClient;
        }

        @Bean
        @Primary
        public ConsentRepository testConsentRepository() {
            return mockConsentRepo;
        }

        @Bean
        @Primary
        public UserRepository testUserRepository() {
            return mockUserRepo;
        }

        @Bean
        @Primary
        public FintechAppRepository testFintechAppRepository() {
            return mockAppRepo;
        }

        @Bean
        @Primary
        public com.zerotrust.gateway.service.AuditService testAuditService() {
            return Mockito.mock(com.zerotrust.gateway.service.AuditService.class);
        }

        @Bean
        @Primary
        public com.zerotrust.gateway.repository.AccessLogRepository testAccessLogRepository() {
            return Mockito.mock(com.zerotrust.gateway.repository.AccessLogRepository.class);
        }

        @Bean
        @Primary
        public com.zerotrust.gateway.repository.AuditEventRepository testAuditEventRepository() {
            return Mockito.mock(com.zerotrust.gateway.repository.AuditEventRepository.class);
        }

        @Bean
        @Primary
        public com.zerotrust.gateway.service.AiEngineClient testAiEngineClient() {
            return mockAiEngineClient;
        }
    }

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @Autowired
    private com.zerotrust.gateway.scheduler.ConsentCleanupScheduler cleanupScheduler;

    private final UUID testUserId = UUID.fromString("e4b52e6e-7b7e-4071-87a3-832f2ec43201");
    private final UUID testAppId = UUID.fromString("b0123456-7b7e-4071-87a3-832f2ec43202");
    private final UUID testConsentId = UUID.randomUUID();

    @BeforeEach
    void setupMocks() {
        Mockito.reset(mockAuthClient, mockConsentRepo, mockUserRepo, mockAppRepo, mockAiEngineClient);

        when(mockUserRepo.findById(any())).thenReturn(Optional.of(new UserEntity(testUserId, "alice@example.com", OffsetDateTime.now())));
        when(mockAppRepo.findById(any())).thenReturn(Optional.of(new FintechAppEntity(testAppId, "Budgetly", "Personal Finance", "Test App", OffsetDateTime.now())));
        when(mockAuthClient.writeTuple(any(), any(), any())).thenReturn(true);
        when(mockAuthClient.deleteTuple(any(), any(), any())).thenReturn(true);
        when(mockAiEngineClient.scoreConsent(any())).thenReturn(new com.zerotrust.gateway.dto.AiScoreResponse(
            List.of("accounts:read", "balances:read"),
            30,
            0.25,
            "LOW",
            List.of()
        ));
    }

    @Test
    @DisplayName("Sprint 1: POST /consents creates consent and writes OpenFGA tuple")
    void testCreateConsent_WritesOpenFgaTuple() throws Exception {
        when(mockConsentRepo.save(any(ConsentEntity.class))).thenAnswer(invocation -> {
            ConsentEntity entity = invocation.getArgument(0);
            return entity;
        });

        CreateConsentRequest req = new CreateConsentRequest(
            testUserId,
            testAppId,
            "account_123",
            List.of("accounts:read", "balances:read"),
            30
        );

        mockMvc.perform(post("/consents")
                .with(jwt().jwt(j -> j.claim("preferred_username", "alice")))
                .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(req)))
            .andExpect(status().isCreated())
            .andExpect(jsonPath("$.status").value("active"))
            .andExpect(jsonPath("$.appName").value("Budgetly"));

        verify(mockAuthClient).writeTuple(eq("user:alice"), eq("can_access"), eq("financial_resource:account_123"));
        verify(mockAuthClient).writeTuple(eq("app:budgetly"), eq("can_access"), eq("financial_resource:account_123"));
    }

    @Test
    @DisplayName("Sprint 1: DELETE /consents/{id} revokes consent and deletes OpenFGA tuple")
    void testRevokeConsent_DeletesOpenFgaTuple() throws Exception {
        ConsentEntity existingConsent = new ConsentEntity(
            testConsentId,
            testUserId,
            testAppId,
            new String[]{"accounts:read"},
            new String[]{"accounts:read"},
            "active",
            OffsetDateTime.now(),
            OffsetDateTime.now().plusDays(30),
            null
        );

        when(mockConsentRepo.findById(testConsentId)).thenReturn(Optional.of(existingConsent));
        when(mockConsentRepo.save(any(ConsentEntity.class))).thenAnswer(invocation -> invocation.getArgument(0));

        mockMvc.perform(delete("/consents/" + testConsentId)
                .with(jwt().jwt(j -> j.claim("preferred_username", "alice"))))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.status").value("revoked"));

        verify(mockAuthClient).deleteTuple(eq("user:alice"), eq("can_access"), eq("financial_resource:account_123"));
        verify(mockAuthClient).deleteTuple(eq("app:budgetly"), eq("can_access"), eq("financial_resource:account_123"));
    }

    @Test
    @DisplayName("Sprint 3: Stale consent scheduler sweeps expired consents and deletes OpenFGA tuples")
    void testCleanupExpiredAndStaleConsents_DeletesOpenFgaTuples() {
        ConsentEntity expiredConsent = new ConsentEntity(
            testConsentId,
            testUserId,
            testAppId,
            new String[]{"accounts:read"},
            new String[]{"accounts:read"},
            "active",
            OffsetDateTime.now().minusDays(31),
            OffsetDateTime.now().minusDays(1), // Already expired!
            OffsetDateTime.now().minusDays(20)
        );

        when(mockConsentRepo.findAll()).thenReturn(List.of(expiredConsent));

        int cleaned = cleanupScheduler.cleanupExpiredAndStaleConsents();

        org.junit.jupiter.api.Assertions.assertEquals(1, cleaned);
        org.junit.jupiter.api.Assertions.assertEquals("expired", expiredConsent.getStatus());
        verify(mockAuthClient).deleteTuple(eq("user:alice"), eq("can_access"), eq("financial_resource:account_123"));
        verify(mockAuthClient).deleteTuple(eq("app:budgetly"), eq("can_access"), eq("financial_resource:account_123"));
    }
}
