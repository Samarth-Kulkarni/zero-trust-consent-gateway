package com.zerotrust.gateway;

import com.zerotrust.gateway.service.AuthorizationClient;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Primary;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;

import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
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
class GatewaySecurityTests {

    private static final com.zerotrust.gateway.repository.ConsentRepository mockConsentRepo = org.mockito.Mockito.mock(com.zerotrust.gateway.repository.ConsentRepository.class);

    @TestConfiguration
    static class TestConfig {
        @Bean
        @Primary
        public AuthorizationClient testAuthorizationClient() {
            return new AuthorizationClient() {
                @Override
                public boolean check(String user, String relation, String object) {
                    return "financial_resource:account_123".equals(object);
                }
                @Override
                public boolean writeTuple(String user, String relation, String object) {
                    return true;
                }
                @Override
                public boolean deleteTuple(String user, String relation, String object) {
                    return true;
                }
            };
        }

        @Bean
        @Primary
        public com.zerotrust.gateway.repository.ConsentRepository testConsentRepository() {
            return mockConsentRepo;
        }

        @Bean
        @Primary
        public com.zerotrust.gateway.service.AuditService testAuditService() {
            return org.mockito.Mockito.mock(com.zerotrust.gateway.service.AuditService.class);
        }

        @Bean
        @Primary
        public com.zerotrust.gateway.repository.UserRepository testUserRepository() {
            return org.mockito.Mockito.mock(com.zerotrust.gateway.repository.UserRepository.class);
        }

        @Bean
        @Primary
        public com.zerotrust.gateway.repository.FintechAppRepository testFintechAppRepository() {
            return org.mockito.Mockito.mock(com.zerotrust.gateway.repository.FintechAppRepository.class);
        }

        @Bean
        @Primary
        public com.zerotrust.gateway.repository.AccessLogRepository testAccessLogRepository() {
            return org.mockito.Mockito.mock(com.zerotrust.gateway.repository.AccessLogRepository.class);
        }

        @Bean
        @Primary
        public com.zerotrust.gateway.repository.AuditEventRepository testAuditEventRepository() {
            return org.mockito.Mockito.mock(com.zerotrust.gateway.repository.AuditEventRepository.class);
        }

        @Bean
        @Primary
        public com.zerotrust.gateway.service.AiEngineClient testAiEngineClient() {
            return org.mockito.Mockito.mock(com.zerotrust.gateway.service.AiEngineClient.class);
        }
    }

    @Autowired
    private MockMvc mockMvc;

    @org.junit.jupiter.api.BeforeEach
    void resetMocks() {
        org.mockito.Mockito.reset(mockConsentRepo);
    }

    @Test
    @DisplayName("Case 1: Valid Keycloak Token + Authorized OpenFGA Tuple -> 200 OK")
    void testCase1_ValidToken_AuthorizedTuple_Returns200() throws Exception {
        mockMvc.perform(get("/resource/account_123")
                .with(jwt().jwt(j -> j.claim("preferred_username", "alice"))))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.status").value("AUTHORIZED"))
            .andExpect(jsonPath("$.resourceId").value("account_123"))
            .andExpect(jsonPath("$.caller").value("user:alice"));
    }

    @Test
    @DisplayName("Case 2: Valid Keycloak Token + Unauthorized OpenFGA Tuple -> 403 (not_authorized)")
    void testCase2_ValidToken_UnauthorizedTuple_Returns403NotAuthorized() throws Exception {
        mockMvc.perform(get("/resource/account_999")
                .with(jwt().jwt(j -> j.claim("preferred_username", "alice"))))
            .andExpect(status().isForbidden())
            .andExpect(jsonPath("$.error").value("not_authorized"))
            .andExpect(jsonPath("$.status").value(403));
    }

    @Test
    @DisplayName("Case 3: Missing or Invalid Token -> 403 (invalid_token)")
    void testCase3_MissingToken_Returns403InvalidToken() throws Exception {
        mockMvc.perform(get("/resource/account_123"))
            .andExpect(status().isForbidden())
            .andExpect(jsonPath("$.error").value("invalid_token"))
            .andExpect(jsonPath("$.status").value(403));
    }

    @Test
    @DisplayName("Case 4: Valid Token + Authorized OpenFGA Tuple BUT Revoked in DB (Gate 3) -> 403 (consent_revoked)")
    void testCase4_ValidToken_AuthorizedTuple_RevokedInDb_Returns403ConsentRevoked() throws Exception {
        java.util.UUID testUserId = java.util.UUID.fromString("e4b52e6e-7b7e-4071-87a3-832f2ec43201");
        com.zerotrust.gateway.entity.ConsentEntity revokedConsent = new com.zerotrust.gateway.entity.ConsentEntity(
            java.util.UUID.randomUUID(),
            testUserId,
            java.util.UUID.randomUUID(),
            new String[]{"accounts:read"},
            new String[]{"accounts:read"},
            "revoked",
            java.time.OffsetDateTime.now().minusDays(1),
            java.time.OffsetDateTime.now().plusDays(29),
            null
        );

        org.mockito.Mockito.when(mockConsentRepo.findByUserId(org.mockito.ArgumentMatchers.any()))
            .thenReturn(java.util.List.of(revokedConsent));

        mockMvc.perform(get("/resource/account_123")
                .with(jwt().jwt(j -> j.claim("preferred_username", "alice").subject(testUserId.toString()))))
            .andExpect(status().isForbidden())
            .andExpect(jsonPath("$.error").value("consent_revoked"))
            .andExpect(jsonPath("$.status").value(403));
    }
}
