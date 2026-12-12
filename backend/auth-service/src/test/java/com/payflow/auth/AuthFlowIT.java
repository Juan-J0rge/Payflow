package com.payflow.auth;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.payflow.auth.web.RefreshCookieFactory;
import jakarta.servlet.http.Cookie;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.http.MediaType;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.testcontainers.containers.GenericContainer;
import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * Fluxo completo de autenticação com PostgreSQL e Redis reais (Testcontainers):
 * cadastro → login → /me → refresh com rotação → detecção de reuso → logout → bloqueio por tentativas.
 */
@Testcontainers
@SpringBootTest
@AutoConfigureMockMvc
class AuthFlowIT {

    @Container
    @ServiceConnection
    static PostgreSQLContainer<?> postgres = new PostgreSQLContainer<>("postgres:17-alpine");

    @Container
    @ServiceConnection(name = "redis")
    static GenericContainer<?> redis = new GenericContainer<>("redis:7-alpine").withExposedPorts(6379);

    @DynamicPropertySource
    static void keyFile(DynamicPropertyRegistry registry) throws Exception {
        Path dir = Files.createTempDirectory("payflow-jwt");
        registry.add("payflow.auth.key-file", () -> dir.resolve("key.json").toString());
    }

    @Autowired
    MockMvc mvc;
    @Autowired
    ObjectMapper json;

    private String register(String email) throws Exception {
        mvc.perform(post("/api/auth/register").contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"fullName":"Ana Souza","email":"%s","password":"segredo123"}""".formatted(email)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.role").value("USER"));
        return email;
    }

    private MvcResult login(String email, String password) throws Exception {
        return mvc.perform(post("/api/auth/login").contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"email":"%s","password":"%s"}""".formatted(email, password)))
                .andReturn();
    }

    private String accessToken(MvcResult result) throws Exception {
        JsonNode body = json.readTree(result.getResponse().getContentAsString());
        return body.get("accessToken").asText();
    }

    @Test
    void fluxoCompletoDeSessao() throws Exception {
        String email = register("ana+" + UUID.randomUUID() + "@payflow.test");

        MvcResult login = login(email, "segredo123");
        assertThat(login.getResponse().getStatus()).isEqualTo(200);
        Cookie refresh1 = login.getResponse().getCookie(RefreshCookieFactory.COOKIE_NAME);
        assertThat(refresh1).isNotNull();
        assertThat(refresh1.isHttpOnly()).isTrue();

        mvc.perform(get("/api/users/me").header("Authorization", "Bearer " + accessToken(login)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.email").value(email));
        mvc.perform(get("/api/users/me")).andExpect(status().isUnauthorized());

        // Rotação: o refresh devolve um cookie NOVO.
        MvcResult refreshed = mvc.perform(post("/api/auth/refresh").cookie(refresh1))
                .andExpect(status().isOk()).andReturn();
        Cookie refresh2 = refreshed.getResponse().getCookie(RefreshCookieFactory.COOKIE_NAME);
        assertThat(refresh2.getValue()).isNotEqualTo(refresh1.getValue());

        // Reuso do token antigo → 401 e revogação de todos os tokens do usuário (inclusive o novo).
        mvc.perform(post("/api/auth/refresh").cookie(refresh1)).andExpect(status().isUnauthorized());
        mvc.perform(post("/api/auth/refresh").cookie(refresh2)).andExpect(status().isUnauthorized());

        // Novo login e logout: o refresh deixa de funcionar.
        Cookie refresh3 = login(email, "segredo123").getResponse().getCookie(RefreshCookieFactory.COOKIE_NAME);
        mvc.perform(post("/api/auth/logout").cookie(refresh3)).andExpect(status().isNoContent());
        mvc.perform(post("/api/auth/refresh").cookie(refresh3)).andExpect(status().isUnauthorized());
    }

    @Test
    void emailDuplicadoEValidacao() throws Exception {
        String email = register("bruno+" + UUID.randomUUID() + "@payflow.test");
        mvc.perform(post("/api/auth/register").contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"fullName":"Outro","email":"%s","password":"segredo123"}""".formatted(email.toUpperCase())))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("EMAIL_ALREADY_REGISTERED"));

        mvc.perform(post("/api/auth/register").contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"fullName":"Ca","email":"invalido","password":"curta"}"""))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errors.password").exists())
                .andExpect(jsonPath("$.errors.email").exists());
    }

    @Test
    void bloqueiaLoginAposCincoFalhas() throws Exception {
        String email = register("carla+" + UUID.randomUUID() + "@payflow.test");
        for (int i = 0; i < 5; i++) {
            assertThat(login(email, "errada123").getResponse().getStatus()).isEqualTo(401);
        }
        // Mesmo com a senha certa, o login fica bloqueado durante a janela.
        assertThat(login(email, "segredo123").getResponse().getStatus()).isEqualTo(429);
    }

    @Test
    void rotasDeAdminExigemPapelAdmin() throws Exception {
        String email = register("davi+" + UUID.randomUUID() + "@payflow.test");
        String userToken = accessToken(login(email, "segredo123"));
        mvc.perform(get("/api/admin/users").header("Authorization", "Bearer " + userToken))
                .andExpect(status().isForbidden());

        String adminToken = accessToken(login("admin@payflow.local", "Admin@12345"));
        mvc.perform(get("/api/admin/users").header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content").isArray());
    }

    @Test
    void jwksExpoeApenasAChavePublica() throws Exception {
        mvc.perform(get("/.well-known/jwks.json"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.keys[0].kty").value("RSA"))
                .andExpect(jsonPath("$.keys[0].d").doesNotExist());
    }
}
