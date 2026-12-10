package pe.edu.upt.autorent.conexion.seguridad;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnExpression;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.security.config.oauth2.client.CommonOAuth2Provider;
import org.springframework.security.oauth2.client.registration.ClientRegistrationRepository;
import org.springframework.security.oauth2.client.registration.InMemoryClientRegistrationRepository;

/**
 * Inicio de sesión con Google (OAuth 2.0 / OpenID Connect). Solo se activa si hay GOOGLE_CLIENT_ID y
 * GOOGLE_CLIENT_SECRET; si no, la aplicación funciona igual sin el botón de Google.
 * Dirección de retorno que se registra en Google Cloud: {dominio}/login/oauth2/code/google
 */
@Configuration
@ConditionalOnExpression("!'${autorent.google.client-id:}'.isBlank() and !'${autorent.google.client-secret:}'.isBlank()")
public class GoogleOAuthConfig {
    @Bean
    ClientRegistrationRepository clientRegistrationRepository(
            @Value("${autorent.google.client-id}") String clientId,
            @Value("${autorent.google.client-secret}") String clientSecret) {
        return new InMemoryClientRegistrationRepository(CommonOAuth2Provider.GOOGLE.getBuilder("google")
                .clientId(clientId.strip())
                .clientSecret(clientSecret.strip())
                .scope("openid", "profile", "email")
                .build());
    }
}
