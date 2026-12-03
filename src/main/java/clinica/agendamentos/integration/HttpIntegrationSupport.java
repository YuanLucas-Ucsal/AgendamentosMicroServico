package clinica.agendamentos.integration;

import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.client.RestClient;

final class HttpIntegrationSupport {
    private HttpIntegrationSupport() {}

    static void forwardToken(RestClient.RequestHeadersSpec<?> request) {
        var authentication = SecurityContextHolder.getContext().getAuthentication();
        if (authentication != null && authentication.getPrincipal() instanceof Jwt jwt) {
            request.header("Authorization", "Bearer " + jwt.getTokenValue());
        }
    }
}
