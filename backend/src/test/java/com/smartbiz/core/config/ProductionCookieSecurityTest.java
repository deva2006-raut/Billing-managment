package com.smartbiz.core.config;

import com.smartbiz.core.SmartBizApplication;
import jakarta.servlet.Filter;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.BeanCreationException;
import org.springframework.boot.WebApplicationType;
import org.springframework.boot.builder.SpringApplicationBuilder;
import org.springframework.boot.web.servlet.FilterRegistrationBean;
import org.springframework.context.ConfigurableApplicationContext;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.context.WebApplicationContext;
import org.springframework.web.filter.ForwardedHeaderFilter;

import java.util.List;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicReference;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers.springSecurity;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

class ProductionCookieSecurityTest {

    @Test
    void localTestProfileAllowsHttpCookiesForLocalhostDevelopment() throws Exception {
        try (ConfigurableApplicationContext ctx = new SpringApplicationBuilder(SmartBizApplication.class)
                .profiles("test")
                .web(WebApplicationType.SERVLET)
                .run("--server.port=0")) {

            MockMvc mvc = MockMvcBuilders.webAppContextSetup((WebApplicationContext) ctx)
                    .apply(springSecurity())
                    .build();

            MvcResult csrfRes = mvc.perform(get("/api/v1/auth/csrf"))
                    .andExpect(status().isOk())
                    .andReturn();
            List<String> csrfCookies = csrfRes.getResponse().getHeaders("Set-Cookie");
            assertThat(csrfCookies).anySatisfy(c -> {
                assertThat(c).contains("XSRF-TOKEN=");
                assertThat(c).doesNotContainIgnoringCase("; Secure");
            });

            String email = "devcookie+" + UUID.randomUUID() + "@smartbiz.test";
            MvcResult regRes = mvc.perform(post("/api/v1/auth/register")
                            .contentType(MediaType.APPLICATION_JSON)
                            .content("""
                                    {
                                      "fullName": "Dev Cookie",
                                      "email": "%s",
                                      "password": "Password123!",
                                      "businessName": "Dev HTTP Biz"
                                    }
                                    """.formatted(email)))
                    .andExpect(status().isCreated())
                    .andReturn();
            List<String> refreshCookies = regRes.getResponse().getHeaders("Set-Cookie");
            assertThat(refreshCookies).anySatisfy(c -> {
                assertThat(c).contains("smartbiz_refresh_token=");
                assertThat(c).contains("HttpOnly");
                assertThat(c).doesNotContainIgnoringCase("; Secure");
            });
        }
    }

    @Test
    void prodProfileEnforcesSecureRefreshAndCsrfCookiesAndHonorsForwardedHttpsHeaders() throws Exception {
        // Test profile provides in-memory H2 datasource; prod profile (applied last) must override cookie settings to Secure=true.
        try (ConfigurableApplicationContext ctx = new SpringApplicationBuilder(SmartBizApplication.class)
                .profiles("test", "prod")
                .web(WebApplicationType.SERVLET)
                .run(
                        "--server.port=0",
                        "--spring.datasource.url=jdbc:h2:mem:prod_cookie_verify;MODE=PostgreSQL;DATABASE_TO_LOWER=TRUE;DEFAULT_NULL_ORDERING=HIGH;DB_CLOSE_DELAY=-1",
                        "--spring.datasource.driver-class-name=org.h2.Driver",
                        "--spring.datasource.username=sa",
                        "--spring.datasource.password="
                )) {

            FilterRegistrationBean<?> forwardedReg = ctx.getBean("forwardedHeaderFilter", FilterRegistrationBean.class);
            assertThat(forwardedReg.getFilter()).isInstanceOf(ForwardedHeaderFilter.class);
            Filter forwardedHeaderFilter = forwardedReg.getFilter();
            AtomicBoolean seenSecure = new AtomicBoolean(false);
            AtomicReference<String> seenScheme = new AtomicReference<>();
            Filter captureFilter = (req, res, chain) -> {
                seenSecure.set(req.isSecure());
                seenScheme.set(req.getScheme());
                chain.doFilter(req, res);
            };
            MockMvc mvc = MockMvcBuilders.webAppContextSetup((WebApplicationContext) ctx)
                    .addFilters(forwardedHeaderFilter, captureFilter)
                    .apply(springSecurity())
                    .build();

            MvcResult csrfRes = mvc.perform(get("/api/v1/auth/csrf")
                            .header("X-Forwarded-Proto", "https")
                            .header("X-Forwarded-Host", "app.smartbiz.example"))
                    .andExpect(status().isOk())
                    .andReturn();

            List<String> csrfCookies = csrfRes.getResponse().getHeaders("Set-Cookie");
            assertThat(csrfCookies).anySatisfy(c -> {
                assertThat(c).contains("XSRF-TOKEN=");
                assertThat(c).containsIgnoringCase("Secure");
            });

            String email = "prodcookie+" + UUID.randomUUID() + "@smartbiz.test";
            MvcResult regRes = mvc.perform(post("/api/v1/auth/register")
                            .header("X-Forwarded-Proto", "https")
                            .contentType(MediaType.APPLICATION_JSON)
                            .content("""
                                    {
                                      "fullName": "Prod Cookie",
                                      "email": "%s",
                                      "password": "Password123!",
                                      "businessName": "Prod HTTPS Biz"
                                    }
                                    """.formatted(email)))
                    .andExpect(status().isCreated())
                    .andReturn();

            List<String> refreshCookies = regRes.getResponse().getHeaders("Set-Cookie");
            assertThat(refreshCookies).anySatisfy(c -> {
                assertThat(c).contains("smartbiz_refresh_token=");
                assertThat(c).contains("HttpOnly");
                assertThat(c).contains("SameSite=Strict");
                assertThat(c).containsIgnoringCase("Secure");
            });
            assertThat(refreshCookies).anySatisfy(c -> {
                assertThat(c).contains("smartbiz_session_hint=1");
                assertThat(c).doesNotContainIgnoringCase("HttpOnly");
                assertThat(c).contains("SameSite=Strict");
                assertThat(c).containsIgnoringCase("Secure");
            });

            // ForwardedHeaderFilter must expose reverse-proxy HTTPS state to downstream security/controllers
            assertThat(seenSecure.get()).isTrue();
            assertThat(seenScheme.get()).isEqualTo("https");
        }
    }

    @Test
    void prodProfileRejectsStartupIfRefreshOrCsrfCookieSecureIsDisabled() {
        assertThatThrownBy(() -> {
            try (ConfigurableApplicationContext ignored = new SpringApplicationBuilder(SmartBizApplication.class)
                    .profiles("test", "prod")
                    .web(WebApplicationType.SERVLET)
                    .run(
                            "--server.port=0",
                            "--spring.datasource.url=jdbc:h2:mem:prod_fail_refresh;MODE=PostgreSQL;DATABASE_TO_LOWER=TRUE;DEFAULT_NULL_ORDERING=HIGH;DB_CLOSE_DELAY=-1",
                            "--spring.datasource.driver-class-name=org.h2.Driver",
                            "--spring.datasource.username=sa",
                            "--spring.datasource.password=",
                            "--smartbiz.jwt.refresh-cookie-secure=false"
                    )) {
                // Should fail before reaching here
            }
        }).isInstanceOf(BeanCreationException.class)
                .hasRootCauseInstanceOf(IllegalStateException.class)
                .hasRootCauseMessage("Production profile ('prod') requires smartbiz.jwt.refresh-cookie-secure=true.");

        assertThatThrownBy(() -> {
            try (ConfigurableApplicationContext ignored = new SpringApplicationBuilder(SmartBizApplication.class)
                    .profiles("test", "prod")
                    .web(WebApplicationType.SERVLET)
                    .run(
                            "--server.port=0",
                            "--spring.datasource.url=jdbc:h2:mem:prod_fail_csrf;MODE=PostgreSQL;DATABASE_TO_LOWER=TRUE;DEFAULT_NULL_ORDERING=HIGH;DB_CLOSE_DELAY=-1",
                            "--spring.datasource.driver-class-name=org.h2.Driver",
                            "--spring.datasource.username=sa",
                            "--spring.datasource.password=",
                            "--smartbiz.security.csrf-cookie-secure=false"
                    )) {
                // Should fail before reaching here
            }
        }).isInstanceOf(BeanCreationException.class)
                .hasRootCauseInstanceOf(IllegalStateException.class)
                .hasRootCauseMessage("Production profile ('prod') requires smartbiz.security.csrf-cookie-secure=true.");
    }
}
