package com.enterprise.iam.config;

import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.security.config.oauth2.client.CommonOAuth2Provider;
import org.springframework.security.oauth2.client.registration.ClientRegistration;
import org.springframework.security.oauth2.client.registration.ClientRegistrationRepository;
import org.springframework.security.oauth2.client.registration.InMemoryClientRegistrationRepository;


@Configuration
@ConditionalOnProperty(prefix = "app.oauth2.google", name = "enabled", havingValue = "true")
public class OAuth2ClientConfig {

    @Bean
    ClientRegistrationRepository clientRegistrationRepository(AppProperties properties) {
        AppProperties.OAuth2.Google google = properties.oauth2().google();
        if (google.clientId() == null || google.clientId().isBlank()
                || google.clientSecret() == null || google.clientSecret().isBlank()) {
            throw new IllegalStateException(
                    "GOOGLE_OAUTH_ENABLED is true but GOOGLE_CLIENT_ID or GOOGLE_CLIENT_SECRET is missing.");
        }
        ClientRegistration registration = CommonOAuth2Provider.GOOGLE.getBuilder("google")
                .clientId(google.clientId())
                .clientSecret(google.clientSecret())
                .scope("openid", "profile", "email")
                .build();
        return new InMemoryClientRegistrationRepository(registration);
    }
}
