package se.lexicon.springboot_practice;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.context.WebApplicationContext;

import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.*;
import static org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers.springSecurity;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;

@ActiveProfiles("test")
@SpringBootTest(properties = "spring.security.user.password=test-password-only")
class SecurityIntegrationTests {
    @Autowired
    private WebApplicationContext context;
    private MockMvc mvc;

    @BeforeEach
    void setUp() {
        mvc = MockMvcBuilders.webAppContextSetup(context).apply(springSecurity()).build();
    }

    @Test
    void homeIsPublicAndApiRequiresAuthentication() throws Exception {
        mvc.perform(get("/")).andExpect(status().isOk());
        for (String path : new String[]{"/api/books", "/api/members", "/api/borrow/overdue", "/api/csrf"}) {
            mvc.perform(get(path)).andExpect(status().isUnauthorized());
        }
        mvc.perform(get("/api/books").with(httpBasic("librarian", "wrong-password")))
                .andExpect(status().isUnauthorized());
        mvc.perform(get("/api/books").with(httpBasic("librarian", "test-password-only")))
                .andExpect(status().isOk())
                .andExpect(header().string("X-Content-Type-Options", "nosniff"))
                .andExpect(header().string("X-Frame-Options", "DENY"));
    }

    @Test
    void ordinaryUsersCannotAccessMemberOrLendingDataOrModifyBooks() throws Exception {
        mvc.perform(get("/api/books").with(user("reader").roles("USER"))).andExpect(status().isOk());
        for (String path : new String[]{"/api/members", "/api/borrow/history/1", "/api/borrow/overdue"}) {
            mvc.perform(get(path).with(user("reader").roles("USER"))).andExpect(status().isForbidden());
        }
        mvc.perform(post("/api/books").with(user("reader").roles("USER")).with(csrf())
                .contentType(MediaType.APPLICATION_JSON).content("{\"title\":\"Test\",\"author\":\"Author\"}"))
                .andExpect(status().isForbidden());
    }

    @Test
    void librarianWritesRequireValidCsrfToken() throws Exception {
        mvc.perform(post("/api/books").with(user("staff").roles("LIBRARIAN")))
                .andExpect(status().isForbidden());
        mvc.perform(post("/api/books").with(user("staff").roles("LIBRARIAN")).with(csrf().useInvalidToken()))
                .andExpect(status().isForbidden());
        mvc.perform(post("/api/books").with(user("staff").roles("LIBRARIAN")).with(csrf())
                .contentType(MediaType.APPLICATION_JSON).content("{\"title\":\"Test\",\"author\":\"Author\"}"))
                .andExpect(status().isCreated());
        mvc.perform(get("/api/csrf").with(user("staff").roles("LIBRARIAN")))
                .andExpect(status().isOk()).andExpect(jsonPath("$.token").isNotEmpty());
    }

    @Test
    void clientCanUseIssuedCsrfTokenWithItsSession() throws Exception {
        var result = mvc.perform(get("/api/csrf")
                        .with(httpBasic("librarian", "test-password-only")))
                .andExpect(status().isOk()).andReturn();
        String body = result.getResponse().getContentAsString();
        String token = com.jayway.jsonpath.JsonPath.read(body, "$.token");
        String header = com.jayway.jsonpath.JsonPath.read(body, "$.headerName");
        MockHttpSession session = assertInstanceOf(MockHttpSession.class,
                result.getRequest().getSession(false), "Fetching a CSRF token must create a session");
        mvc.perform(post("/api/books")
                        .with(httpBasic("librarian", "test-password-only"))
                        .session(session)
                        .header(header, token).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"title\":\"CSRF client test\",\"author\":\"Author\"}"))
                .andExpect(status().isCreated());
    }

    @Test
    void unlistedRoutesAndConsoleAreDeniedEvenToStaff() throws Exception {
        for (String path : new String[]{"/h2-console", "/h2-console/", "/unlisted"}) {
            mvc.perform(get(path).with(user("staff").roles("LIBRARIAN")))
                    .andExpect(status().isForbidden());
        }
    }
}
