package com.smartbiz.core.security;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletRequestWrapper;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockHttpServletRequest;

import static org.assertj.core.api.Assertions.assertThat;

class ClientIpResolverTest {

    @Test
    void directPeerIsUsedWhenNoTrustedProxyIsConfigured() {
        ClientIpResolver resolver = new ClientIpResolver("");
        MockHttpServletRequest request = new MockHttpServletRequest();
        request.setRemoteAddr("198.51.100.7");
        request.addHeader("X-Forwarded-For", "203.0.113.5");

        assertThat(resolver.resolve(request)).isEqualTo("198.51.100.7");
    }

    @Test
    void untrustedDirectPeerIgnoresForwardedHeader() {
        ClientIpResolver resolver = new ClientIpResolver("10.0.0.0/8, 127.0.0.1");
        MockHttpServletRequest request = new MockHttpServletRequest();
        request.setRemoteAddr("192.0.2.10");
        request.addHeader("X-Forwarded-For", "203.0.113.5");

        assertThat(resolver.resolve(request)).isEqualTo("192.0.2.10");
    }

    @Test
    void trustedProxyUsesRightmostUntrustedForwardedAddress() {
        ClientIpResolver resolver = new ClientIpResolver("10.0.0.0/8, 127.0.0.1");
        MockHttpServletRequest request = new MockHttpServletRequest();
        request.setRemoteAddr("10.1.2.3");
        request.addHeader("X-Forwarded-For", "203.0.113.9, 10.2.3.4");

        assertThat(resolver.resolve(request)).isEqualTo("203.0.113.9");
    }

    @Test
    void trustedProxyUsesSingleForwardedAddress() {
        ClientIpResolver resolver = new ClientIpResolver("127.0.0.1/32");
        MockHttpServletRequest request = new MockHttpServletRequest();
        request.setRemoteAddr("127.0.0.1");
        request.addHeader("X-Forwarded-For", "203.0.113.15");

        assertThat(resolver.resolve(request)).isEqualTo("203.0.113.15");
    }

    @Test
    void invalidForwardedAddressFallsBackToDirectPeer() {
        ClientIpResolver resolver = new ClientIpResolver("127.0.0.1/32");
        MockHttpServletRequest request = new MockHttpServletRequest();
        request.setRemoteAddr("127.0.0.1");
        request.addHeader("X-Forwarded-For", "not-an-ip, 203.0.113.15");

        assertThat(resolver.resolve(request)).isEqualTo("203.0.113.15");

        request.removeHeader("X-Forwarded-For");
        request.addHeader("X-Forwarded-For", "not-an-ip");

        assertThat(resolver.resolve(request)).isEqualTo("127.0.0.1");
    }

    @Test
    void unwrapsServletWrappersBeforeReadingPeerAndHeader() {
        ClientIpResolver resolver = new ClientIpResolver("");
        MockHttpServletRequest original = new MockHttpServletRequest();
        original.setRemoteAddr("198.51.100.8");
        original.addHeader("X-Forwarded-For", "203.0.113.5");
        HttpServletRequest wrapper = new HttpServletRequestWrapper(original) {
            @Override
            public String getRemoteAddr() {
                return "203.0.113.5";
            }
        };

        assertThat(resolver.resolve(wrapper)).isEqualTo("198.51.100.8");
    }
}
