package com.framehost.email.config;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.stereotype.Component;

// Register this configuration class as a Spring bean.
@Component

// Read values from framehost.email.resend.
@ConfigurationProperties(prefix = "framehost.email.resend")
public class ResendProperties {

    private boolean enabled;
    private String apiKey;
    private String from;

    public boolean isEnabled() {
        return enabled;
    }

    public void setEnabled(boolean enabled) {
        this.enabled = enabled;
    }

    public String getApiKey() {
        return apiKey;
    }

    public void setApiKey(String apiKey) {
        this.apiKey = apiKey;
    }

    public String getFrom() {
        return from;
    }

    public void setFrom(String from) {
        this.from = from;
    }
}
