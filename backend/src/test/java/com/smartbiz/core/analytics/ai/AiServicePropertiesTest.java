package com.smartbiz.core.analytics.ai;

import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class AiServicePropertiesTest {

    @Test
    void normalizesInternalKeyWhitespaceAndBlankValues() {
        AiServiceProperties properties = new AiServiceProperties();

        properties.setInternalKey("  test-internal-key-\n ");
        assertThat(properties.getInternalKey()).isEqualTo("test-internal-key-");

        properties.setInternalKey(" \t\n ");
        assertThat(properties.getInternalKey()).isEmpty();

        properties.setInternalKey(null);
        assertThat(properties.getInternalKey()).isEmpty();
    }
}
