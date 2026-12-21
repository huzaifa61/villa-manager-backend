package com.villamanager.config;

import lombok.Getter;
import lombok.Setter;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.stereotype.Component;

@Getter
@Setter
@Component
@ConfigurationProperties(prefix = "app.email")
public class EmailProperties {
    private String provider = "auto";
    private String from = "";
    private String replyTo = "";
    private String resendApiKey = "";
    private String sendgridApiKey = "";
}
