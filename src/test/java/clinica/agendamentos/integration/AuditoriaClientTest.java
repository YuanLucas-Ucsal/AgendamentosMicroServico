package clinica.agendamentos.integration;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.AfterEach;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import java.util.List;
import org.springframework.http.HttpMethod;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;
import org.springframework.web.client.RestClient;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.*;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess;

class AuditoriaClientTest {
    @AfterEach
    void limparContexto() {
        SecurityContextHolder.clearContext();
    }

    @Test
    void enviaContratoSomenteAposCommit() {
        var jwt = Jwt.withTokenValue("token-teste").header("alg", "HS256")
                .subject("12345678901").claim("idUsuario", 42L)
                .claim("usuarioId", 99L).claim("nome", "Usuario de teste").build();
        SecurityContextHolder.getContext().setAuthentication(new JwtAuthenticationToken(jwt,
                List.of(new SimpleGrantedAuthority("ROLE_ATENDENTE"))));
        var builder = RestClient.builder();
        var server = MockRestServiceServer.bindTo(builder).build();
        var client = new AuditoriaClient(builder, "http://auditoria-relatorios", "/api/internal/logs", "chave-teste", "agendamento");
        server.expect(requestTo("http://auditoria-relatorios/api/internal/logs"))
                .andExpect(method(HttpMethod.POST))
                .andExpect(header("X-Internal-Key", "chave-teste"))
                .andExpect(jsonPath("$.servicoOrigem").value("agendamento"))
                .andExpect(jsonPath("$.acao").value("ATUALIZACAO"))
                .andExpect(jsonPath("$.entidade").value("AGENDAMENTO"))
                .andExpect(jsonPath("$.idEntidade").value(10))
                .andExpect(jsonPath("$.descricao").value("Chegada registrada"))
                .andExpect(jsonPath("$.idUsuario").value(42))
                .andExpect(jsonPath("$.nomeUsuario").value("Usuario de teste"))
                .andExpect(jsonPath("$.cpfUsuario").value("12345678901"))
                .andExpect(jsonPath("$.servico").doesNotExist())
                .andExpect(jsonPath("$.dataHora").doesNotExist())
                .andRespond(withSuccess());
        TransactionSynchronizationManager.initSynchronization();
        TransactionSynchronizationManager.setActualTransactionActive(true);
        try {
            client.registrar("ATUALIZACAO", 10L, "Chegada registrada");
            var synchronizations = TransactionSynchronizationManager.getSynchronizations();
            assertEquals(1, synchronizations.size());
            // O evento deve preservar o autor mesmo se o contexto for limpo antes do callback.
            SecurityContextHolder.clearContext();
            synchronizations.forEach(TransactionSynchronization::afterCommit);
            server.verify();
        } finally {
            TransactionSynchronizationManager.clearSynchronization();
            TransactionSynchronizationManager.setActualTransactionActive(false);
        }
    }

    @Test
    void rollbackNaoEnviaEvento() {
        var builder = RestClient.builder();
        var server = MockRestServiceServer.bindTo(builder).build();
        var client = new AuditoriaClient(builder, "http://auditoria-relatorios", "/api/internal/logs", "chave-teste", "agendamento");
        TransactionSynchronizationManager.initSynchronization();
        TransactionSynchronizationManager.setActualTransactionActive(true);
        try {
            client.registrar("CRIACAO", 10L, "Agendamento criado");
            TransactionSynchronizationManager.getSynchronizations().forEach(s -> s.afterCompletion(TransactionSynchronization.STATUS_ROLLED_BACK));
            server.verify();
        } finally {
            TransactionSynchronizationManager.clearSynchronization();
            TransactionSynchronizationManager.setActualTransactionActive(false);
        }
    }
}
