package clinica.agendamentos.integration;

import clinica.agendamentos.service.RecursoNaoEncontradoException;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.cloud.client.loadbalancer.LoadBalanced;
import org.springframework.stereotype.Component;
import org.springframework.web.client.HttpClientErrorException;
import org.springframework.web.client.RestClient;

@Component
public class PacienteClient {

    private final RestClient client;
    private final String baseUrl;

    public PacienteClient(@LoadBalanced RestClient.Builder builder,
            @Value("${integrations.recepcao.url:http://paciente}") String baseUrl) {
        this.client = builder.build();
        this.baseUrl = baseUrl.replaceAll("/$", "");
    }

    public PacienteReferencia buscarAtivo(Long idPaciente) {
        try {
            var request = client.get().uri(baseUrl + "/api/pacientes/{id}/referencia-agendamento", idPaciente);
            HttpIntegrationSupport.forwardToken(request);
            PacienteReferencia paciente = request.retrieve().body(PacienteReferencia.class);
            if (paciente == null || paciente.idPaciente() == null) {
                throw new RecursoNaoEncontradoException("Paciente não encontrado.");
            }
            if (!Boolean.TRUE.equals(paciente.statusPaciente())) {
                throw new IllegalArgumentException("Paciente inativo não pode receber novos agendamentos.");
            }
            return paciente;
        } catch (HttpClientErrorException.NotFound exception) {
            throw new RecursoNaoEncontradoException("Paciente não encontrado.");
        }
    }

    public record PacienteReferencia(Long idPaciente, String nomePaciente, Boolean statusPaciente) {}
}
