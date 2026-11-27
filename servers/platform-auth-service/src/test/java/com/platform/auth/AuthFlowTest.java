package com.platform.auth;

import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.startsWith;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.redirectedUrl;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("dev")
class AuthFlowTest {

    @Autowired
    MockMvc mvc;

    @Test
    void unauthenticatedBrowserRequestIsInterceptedToLoginPage() throws Exception {
        mvc.perform(get("/admin"))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/login?returnTo=/admin"));
    }

    @Test
    void unauthenticatedApiRequestGets401() throws Exception {
        mvc.perform(get("/api/v1/other")).andExpect(status().isUnauthorized());
    }

    @Test
    void loginPageListsConfiguredModels() throws Exception {
        mvc.perform(get("/login")).andExpect(status().isOk())
                .andExpect(org.springframework.test.web.servlet.result.MockMvcResultMatchers.content().string(containsString("Username")));
    }

    @Test
    void formLoginReturnsToOriginalPageAndAdminCanOpenAdmin() throws Exception {
        MockHttpSession session = new MockHttpSession();
        mvc.perform(get("/login").param("returnTo", "/admin").session(session)).andExpect(status().isOk());
        MvcResult login = mvc.perform(post("/login").param("username", "admin").param("password", "admin123")
                        .session(session).with(csrf()))
                .andExpect(status().is3xxRedirection()).andExpect(redirectedUrl("/admin")).andReturn();
        mvc.perform(get("/admin").session((MockHttpSession) login.getRequest().getSession()))
                .andExpect(status().isOk());
    }

    @Test
    void nonAdminCannotOpenAdmin() throws Exception {
        MockHttpSession session = new MockHttpSession();
        MvcResult login = mvc.perform(post("/login").param("username", "alice").param("password", "alice123")
                .session(session).with(csrf())).andExpect(status().is3xxRedirection()).andReturn();
        mvc.perform(get("/admin").session((MockHttpSession) login.getRequest().getSession()))
                .andExpect(status().isForbidden());
    }

    @Test
    void wrongPasswordIsRejected() throws Exception {
        mvc.perform(post("/login").param("username", "alice").param("password", "nope").with(csrf()))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void externalReturnToIsIgnored() throws Exception {
        MockHttpSession session = new MockHttpSession();
        mvc.perform(get("/login").param("returnTo", "//evil.example.com").session(session)).andExpect(status().isOk());
        mvc.perform(post("/login").param("username", "alice").param("password", "alice123")
                        .session(session).with(csrf()))
                .andExpect(redirectedUrl("/"));
    }

    @Test
    void backendAppExchangesCredentialsForJwtAndIntrospectsIt() throws Exception {
        String body = """
                {"client_id":"demo-app","client_secret":"demo-secret","grant_type":"credentials",
                 "method":"jaas","username":"alice","password":"alice123"}""";
        MvcResult r = mvc.perform(post("/api/v1/auth/token").contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isOk()).andExpect(jsonPath("$.token_type").value("Bearer")).andReturn();
        String token = com.jayway.jsonpath.JsonPath.read(r.getResponse().getContentAsString(), "$.access_token");

        mvc.perform(post("/api/v1/auth/introspect").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"client_id\":\"demo-app\",\"client_secret\":\"demo-secret\",\"token\":\"" + token + "\"}"))
                .andExpect(jsonPath("$.active").value(true)).andExpect(jsonPath("$.sub").value("alice"));
        mvc.perform(get("/.well-known/jwks.json")).andExpect(jsonPath("$.keys[0].kty").value("RSA"));
        // The same JWT works as a bearer credential for protected endpoints.
        mvc.perform(get("/admin").header("Authorization", "Bearer " + token)).andExpect(status().isForbidden());
    }

    @Test
    void tokenEndpointRejectsBadClientSecret() throws Exception {
        mvc.perform(post("/api/v1/auth/token").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"client_id\":\"demo-app\",\"client_secret\":\"wrong\",\"grant_type\":\"credentials\"}"))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void appInitiatedBrowserFlowDeliversOneTimeCodeToRegisteredRedirect() throws Exception {
        MockHttpSession session = new MockHttpSession();
        mvc.perform(get("/api/v1/auth/authorize").param("client_id", "demo-app")
                        .param("redirect_uri", "http://localhost:8080/callback").param("state", "xyz").session(session))
                .andExpect(redirectedUrl("/login"));
        MvcResult done = mvc.perform(post("/login").param("username", "alice").param("password", "alice123")
                        .session(session).with(csrf()))
                .andExpect(status().is3xxRedirection())
                .andExpect(header().string("Location", startsWith("http://localhost:8080/callback?code=")))
                .andExpect(header().string("Location", containsString("state=xyz"))).andReturn();
        String location = done.getResponse().getRedirectedUrl();
        String code = location.substring(location.indexOf("code=") + 5, location.indexOf("&state"));

        String exchange = "{\"client_id\":\"demo-app\",\"client_secret\":\"demo-secret\",\"grant_type\":\"authorization_code\",\"code\":\"" + code + "\"}";
        mvc.perform(post("/api/v1/auth/token").contentType(MediaType.APPLICATION_JSON).content(exchange)).andExpect(status().isOk());
        // Codes are single use.
        mvc.perform(post("/api/v1/auth/token").contentType(MediaType.APPLICATION_JSON).content(exchange)).andExpect(status().isUnauthorized());
    }

    @Test
    void authorizeRejectsUnregisteredRedirectUri() throws Exception {
        mvc.perform(get("/api/v1/auth/authorize").param("client_id", "demo-app")
                .param("redirect_uri", "http://evil.example.com/cb")).andExpect(status().isBadRequest());
    }
}
