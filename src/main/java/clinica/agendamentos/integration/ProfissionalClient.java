package clinica.agendamentos.integration;

import java.time.LocalDate;
import java.time.LocalTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;

import clinica.agendamentos.api.EscalaTrabalhoResponse;
import clinica.agendamentos.api.ProfissionalResponse;
import clinica.agendamentos.service.RecursoNaoEncontradoException;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.ParameterizedTypeReference;
import org.springframework.stereotype.Component;
import org.springframework.web.client.HttpClientErrorException;
import org.springframework.web.client.RestClient;

@Component
public class ProfissionalClient {

    private final RestClient client;
    private final String baseUrl;
    private final String detalhePath;
    private final String listaPath;
    private final String escalaPath;

    public ProfissionalClient(RestClient.Builder builder,
            @Value("${integrations.profissionais.url:http://ms-profissionais}") String baseUrl,
            @Value("${integrations.profissionais.detail-path:/api/profissionais/{id}}") String detalhePath,
            @Value("${integrations.profissionais.list-path:/api/profissionais?ativo=true}") String listaPath,
            @Value("${integrations.profissionais.scale-path:/api/profissionais/{id}/escala}") String escalaPath) {
        this.client = builder.build();
        this.baseUrl = baseUrl.replaceAll("/$", "");
        this.detalhePath = detalhePath;
        this.listaPath = listaPath;
        this.escalaPath = escalaPath;
    }

    public ProfissionalReferencia validar(Long idColaborador) {
        try {
            var request = client.get().uri(baseUrl + detalhePath, idColaborador);
            HttpIntegrationSupport.forwardToken(request);
            Map<String, Object> profissional = request.retrieve()
                    .body(new ParameterizedTypeReference<Map<String, Object>>() {});
            if (profissional == null) throw new RecursoNaoEncontradoException("Profissional não encontrado.");

            if (!ativo(profissional)) {
                throw new IllegalArgumentException("O profissional informado está inativo.");
            }
            if (!profissionalDaSaude(profissional)) {
                throw new IllegalArgumentException("O colaborador informado não é um profissional da saúde.");
            }

            String nome = primeiroTexto(profissional, "nomeColaborador", "nomeUsuario", "nome");
            if (nome == null || nome.isBlank()) {
                throw new IllegalArgumentException("O serviço de profissionais não retornou o nome do colaborador.");
            }
            return new ProfissionalReferencia(idColaborador, nome,
                    textoProfissional(profissional, "especialidade"),
                    textoProfissional(profissional, "tipoConselho"));
        } catch (HttpClientErrorException.NotFound exception) {
            throw new RecursoNaoEncontradoException("Profissional não encontrado.");
        }
    }

    public List<ProfissionalResponse> listar() {
        var request = client.get().uri(baseUrl + listaPath);
        HttpIntegrationSupport.forwardToken(request);
        List<Map<String, Object>> profissionais = request.retrieve()
                .body(new ParameterizedTypeReference<List<Map<String, Object>>>() {});
        if (profissionais == null) return List.of();
        return profissionais.stream()
                .filter(ProfissionalClient::ativo)
                .filter(ProfissionalClient::profissionalDaSaude)
                .map(item -> new ProfissionalResponse(numero(item, "idUsuario", "idColaborador", "id"),
                        primeiroTexto(item, "nomeUsuario", "nomeColaborador", "nome"),
                        textoProfissional(item, "especialidade"), textoProfissional(item, "tipoConselho")))
                .filter(item -> item.idUsuario() != null && item.nomeUsuario() != null)
                .toList();
    }

    public EscalaDia obterEscala(Long idColaborador, LocalDate dia) {
        var request = client.get().uri(baseUrl + escalaPath, idColaborador);
        HttpIntegrationSupport.forwardToken(request);
        Map<String, Object> resposta = request.retrieve()
                .body(new ParameterizedTypeReference<Map<String, Object>>() {});
        List<Map<String, Object>> todos = maps(resposta == null ? null : resposta.get("horarios"));
        List<EscalaTrabalhoResponse> doDia = new ArrayList<>();
        String diaSemana = dia.getDayOfWeek().name();
        // O monólito usa nomes portugueses, na mesma ordem de DayOfWeek.
        diaSemana = switch (dia.getDayOfWeek()) {
            case MONDAY -> "SEGUNDA";
            case TUESDAY -> "TERCA";
            case WEDNESDAY -> "QUARTA";
            case THURSDAY -> "QUINTA";
            case FRIDAY -> "SEXTA";
            case SATURDAY -> "SABADO";
            case SUNDAY -> "DOMINGO";
        };
        for (Map<String, Object> item : todos) {
            String diaItem = texto(item, "diaSemana", "diaSemanaEscala");
            EscalaTrabalhoResponse escala = new EscalaTrabalhoResponse(
                    numero(item, "idEscalaTrabalho", "id"), diaItem,
                    horario(item, "horarioInicio", "horarioInicioEscala"),
                    horario(item, "horarioFim", "horarioFimEscala"),
                    texto(item, "turno", "turnoEscala"), longValue(item.get("duracaoMinutos")));
            if (diaSemana.equalsIgnoreCase(String.valueOf(diaItem))) doDia.add(escala);
        }
        return new EscalaDia(!todos.isEmpty(), !todos.isEmpty() ? !doDia.isEmpty() : true, List.copyOf(doDia));
    }

    private static boolean ativo(Map<String, Object> data) {
        Object value = first(data, "statusUsuario", "statusProfissional", "ativo", "status");
        return Boolean.TRUE.equals(value) || "ATIVO".equalsIgnoreCase(String.valueOf(value));
    }

    private static boolean profissionalDaSaude(Map<String, Object> data) {
        Object nested = data.get("colaborador");
        if (nested instanceof Map<?, ?>) return true; // Contrato UsuarioResponse do monólito.
        String categoria = primeiroTexto(data, "categoriaProfissional", "tipoProfissional", "tipo", "funcaoUsuario");
        if (categoria != null) {
            String normalized = categoria.toUpperCase(Locale.ROOT);
            if (normalized.contains("SAUDE") || normalized.contains("SAÚDE") || normalized.contains("MEDIC")
                    || normalized.contains("ENFERM") || normalized.contains("FISIOTER") || normalized.contains("ODONTO")) {
                return true;
            }
        }
        return texto(data, "especialidade") != null &&
                (texto(data, "tipoConselho") != null || texto(data, "numeroConselho") != null);
    }

    private static String textoProfissional(Map<String, Object> data, String key) {
        String direct = texto(data, key);
        if (direct != null) return direct;
        Object nested = data.get("colaborador");
        if (nested instanceof Map<?, ?> map && map.get(key) != null) {
            return String.valueOf(map.get(key));
        }
        return null;
    }

    private static Object first(Map<String, Object> data, String... keys) {
        for (String key : keys) if (data.containsKey(key) && data.get(key) != null) return data.get(key);
        return null;
    }

    private static String texto(Map<String, Object> data, String... keys) {
        Object value = first(data, keys);
        return value == null ? null : String.valueOf(value);
    }

    private static String primeiroTexto(Map<String, Object> data, String... keys) {
        return texto(data, keys);
    }

    private static Long numero(Map<String, Object> data, String... keys) {
        Object value = first(data, keys);
        if (value == null) return null;
        return value instanceof Number number ? number.longValue() : Long.valueOf(value.toString());
    }

    private static Long longValue(Object value) {
        if (value == null) return null;
        return value instanceof Number number ? number.longValue() : Long.valueOf(value.toString());
    }

    private static LocalTime horario(Map<String, Object> data, String... keys) {
        String value = texto(data, keys);
        return value == null ? null : LocalTime.parse(value);
    }

    @SuppressWarnings("unchecked")
    private static List<Map<String, Object>> maps(Object raw) {
        if (!(raw instanceof List<?> values)) return List.of();
        return values.stream().filter(Map.class::isInstance).map(value -> (Map<String, Object>) value).toList();
    }

    public record ProfissionalReferencia(Long idColaborador, String nomeColaborador,
                                         String especialidade, String tipoConselho) {}
    public record EscalaDia(boolean possuiEscala, boolean atendeNoDia, List<EscalaTrabalhoResponse> horarios) {}
}
