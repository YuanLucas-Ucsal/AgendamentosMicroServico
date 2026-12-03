package clinica.agendamentos.integration;

import java.util.LinkedHashMap;
import java.util.Map;

import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.cloud.client.loadbalancer.LoadBalanced;
import org.springframework.stereotype.Component;
import clinica.agendamentos.config.IdentidadeJwt;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;
import org.springframework.web.client.RestClient;

@Component
@Slf4j
public class AuditoriaClient {

    private final RestClient client;
    private final String endpoint;
    private final String internalKey;
    private final String servicoOrigem;

    public AuditoriaClient(@LoadBalanced RestClient.Builder builder,
            @Value("${integrations.auditoria.url:http://auditoria-relatorios}") String baseUrl,
            @Value("${integrations.auditoria.events-path:/api/internal/logs}") String path,
            @Value("${integrations.auditoria.internal-key:}") String internalKey,
            @Value("${spring.application.name:agendamento}") String servicoOrigem) {
        this.client = builder.build();
        this.endpoint = baseUrl.replaceAll("/$", "") + path;
        this.internalKey = internalKey;
        this.servicoOrigem = servicoOrigem;
    }

    public void registrar(String acao, Long idAgendamento, String descricao) {
        if (internalKey == null || internalKey.isBlank()) {
            log.error("Evento de auditoria {} não enviado: INTERNAL_API_KEY não foi configurada (AUDITORIA_INTERNAL_KEY é aceita como alternativa).", acao);
            return;
        }

        Map<String, Object> dados = new LinkedHashMap<>();
        dados.put("servicoOrigem", servicoOrigem);
        dados.put("acao", acao);
        dados.put("entidade", "AGENDAMENTO");
        dados.put("idEntidade", idAgendamento);
        dados.put("descricao", descricao);

        // Capture o autor antes do commit; não consulte o contexto dentro do callback.
        var autor = IdentidadeJwt.autorAtual();
        dados.put("idUsuario", autor.idUsuario());
        dados.put("nomeUsuario", autor.nomeUsuario());
        dados.put("cpfUsuario", autor.cpfUsuario());

        if (TransactionSynchronizationManager.isActualTransactionActive()
                && TransactionSynchronizationManager.isSynchronizationActive()) {
            TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
                @Override
                public void afterCommit() {
                    enviar(acao, dados);
                }
            });
        } else {
            enviar(acao, dados);
        }
    }

    private void enviar(String acao, Map<String, Object> dados) {
        try {
            client.post()
                    .uri(endpoint)
                    .header("X-Internal-Key", internalKey)
                    .body(dados)
                    .retrieve()
                    .toBodilessEntity();
        } catch (Exception exception) {
            // A auditoria não deve desfazer uma alteração válida já confirmada.
            log.error("Não foi possível enviar o evento {} ao auditoria-relatorios: {}",
                    acao, exception.getMessage());
        }
    }
}
