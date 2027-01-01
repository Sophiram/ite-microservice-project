package kh.edu.istad.platform.business.controller;

import jakarta.servlet.Filter;
import kh.edu.istad.platform.business.config.SecurityConfig;
import org.junit.jupiter.api.Test;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.mock.web.MockServletContext;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.context.support.AnnotationConfigWebApplicationContext;
import org.springframework.web.servlet.config.annotation.EnableWebMvc;

import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.not;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

class DemoControllerTest {
    @Configuration
    @EnableWebMvc
    static class TestConfig {
        @Bean
        JwtDecoder decoder() {
            return token -> Jwt.withTokenValue(token).header("alg", "none").subject("sample").build();
        }
    }

    @Test
    void requiresAuthenticationAndNeverEchoesTheBearerToken() throws Exception {
        try (var context = new AnnotationConfigWebApplicationContext()) {
            context.setServletContext(new MockServletContext());
            context.register(TestConfig.class, SecurityConfig.class, DemoController.class);
            context.refresh();
            var mvc = MockMvcBuilders.webAppContextSetup(context)
                    .addFilters(context.getBean("springSecurityFilterChain", Filter.class)).build();

            mvc.perform(get("/api/demo")).andExpect(status().isUnauthorized());
            mvc.perform(get("/api/demo").header("Authorization", "Bearer synthetic"))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.businessId").isNotEmpty())
                    .andExpect(jsonPath("$.status").value("ACTIVE"))
                    .andExpect(jsonPath("$.accessToken").doesNotExist())
                    .andExpect(content().string(not(containsString("synthetic"))));
        }
    }
}
