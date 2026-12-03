package clinica.agendamentos.config;

import java.nio.charset.StandardCharsets;

import javax.crypto.SecretKey;
import javax.crypto.spec.SecretKeySpec;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.security.config.annotation.method.configuration.EnableMethodSecurity;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.oauth2.jose.jws.MacAlgorithm;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.security.oauth2.jwt.NimbusJwtDecoder;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationConverter;
import org.springframework.security.oauth2.server.resource.authentication.JwtGrantedAuthoritiesConverter;
import org.springframework.security.oauth2.server.resource.web.authentication.BearerTokenAuthenticationFilter;
import org.springframework.security.web.SecurityFilterChain;

/**
 * Segurança do serviço.
 *
 * <p>O serviço não guarda senhas. Ele valida o JWT emitido pelo microsserviço security (HS256, mesmo
 * {@code JWT_SECRET}) e lê os perfis da claim {@code perfis}, como {@code ROLE_ADMINISTRADOR}. Chamadas entre
 * microsserviços usam o header {@code X-Internal-Token} (ver {@link InternalTokenFilter}). As permissões de cada
 * operação ficam nos services, com {@code @PreAuthorize}. O CORS é responsabilidade da API Gateway.
 */
@Configuration
@EnableMethodSecurity
public class SecurityConfig {

	@Bean
	public SecurityFilterChain securityFilterChain(HttpSecurity http,
			@Value("${internal.service.token:}") String tokenInterno) throws Exception {
		// API sem sessão: cada requisição traz o próprio token, por isso o CSRF não se aplica.
		http
				.csrf(csrf -> csrf.disable())
				.sessionManagement(sessao -> sessao.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
				.addFilterBefore(new InternalTokenFilter(tokenInterno), BearerTokenAuthenticationFilter.class)
				.authorizeHttpRequests(auth -> auth
						// O health check fica aberto para o Eureka e para o monitoramento.
						.requestMatchers("/actuator/health", "/actuator/health/**", "/actuator/info").permitAll()
						// Rotas /api/internal/** só atendem outros microsserviços; a gateway não as expõe.
						.requestMatchers("/api/internal/**").hasRole("SERVICO_INTERNO")
						.anyRequest().authenticated())
				.oauth2ResourceServer(oauth2 -> oauth2
						.jwt(jwt -> jwt.jwtAuthenticationConverter(jwtAuthenticationConverter())));
		return http.build();
	}

	@Bean
	public JwtDecoder jwtDecoder(@Value("${jwt.secret}") String segredo) {
		SecretKey chave = new SecretKeySpec(segredo.getBytes(StandardCharsets.UTF_8), "HmacSHA256");
		return NimbusJwtDecoder.withSecretKey(chave).macAlgorithm(MacAlgorithm.HS256).build();
	}

	/** Os perfis já chegam no token com o prefixo {@code ROLE_}, por isso nenhum prefixo é acrescentado. */
	@Bean
	public JwtAuthenticationConverter jwtAuthenticationConverter() {
		JwtGrantedAuthoritiesConverter perfis = new JwtGrantedAuthoritiesConverter();
		perfis.setAuthoritiesClaimName("perfis");
		perfis.setAuthorityPrefix("");
		JwtAuthenticationConverter conversor = new JwtAuthenticationConverter();
		conversor.setJwtGrantedAuthoritiesConverter(perfis);
		return conversor;
	}
}

