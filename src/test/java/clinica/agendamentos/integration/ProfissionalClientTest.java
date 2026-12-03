package clinica.agendamentos.integration;

import java.time.LocalDate;
import java.time.LocalTime;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.RestClient;
import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.*;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess;

class ProfissionalClientTest {
    private MockRestServiceServer server;
    private ProfissionalClient client;
    private final LocalDate dia = LocalDate.of(2027, 1, 4);

    @BeforeEach
    void setup() {
        var builder = RestClient.builder();
        server = MockRestServiceServer.bindTo(builder).build();
        client = new ProfissionalClient(builder, "http://profissionais", "/api/colaboradores/{id}",
                "/api/colaboradores?ativo=true", "/api/colaboradores/{id}/disponibilidade?dia={dia}");
    }

    @Test
    void listaUsaStatusColaboradorEMapeiaIdParaFront() {
        server.expect(requestTo("http://profissionais/api/colaboradores?ativo=true"))
                .andRespond(withSuccess("""
                    [{"idColaborador":5,"nomeColaborador":"Ana","statusColaborador":true,"especialidade":"Clínica","tipoConselho":"CRM"},
                     {"idColaborador":6,"nomeColaborador":"Bia","statusColaborador":false}]
                    """, MediaType.APPLICATION_JSON));
        var lista = client.listar();
        assertEquals(1, lista.size());
        assertEquals(5L, lista.getFirst().idUsuario());
        assertEquals("Ana", lista.getFirst().nomeUsuario());
        server.verify();
    }

    @Test
    void detalheAceitaStatusColaboradorAtivo() {
        server.expect(requestTo("http://profissionais/api/colaboradores/5"))
                .andRespond(withSuccess("""
                    {"idColaborador":5,"nomeColaborador":"Ana","statusColaborador":true,"especialidade":"Clínica","tipoConselho":"CRM"}
                    """, MediaType.APPLICATION_JSON));
        assertEquals("Ana", client.validar(5L).nomeColaborador());
        server.verify();
    }

    @Test
    void detalheRecusaInativo() {
        server.expect(requestTo("http://profissionais/api/colaboradores/5"))
                .andRespond(withSuccess("""
                    {"idColaborador":5,"nomeColaborador":"Ana","statusColaborador":false}
                    """, MediaType.APPLICATION_JSON));
        assertThrows(IllegalArgumentException.class, () -> client.validar(5L));
        server.verify();
    }

    @Test
    void diaSemExpedienteNaoEProfissionalSemEscala() {
        server.expect(requestTo("http://profissionais/api/colaboradores/5/disponibilidade?dia=2027-01-04"))
                .andRespond(withSuccess("""
                    {"idColaborador":5,"nomeColaborador":"Ana","statusColaborador":true,"dia":"2027-01-04","diaSemana":"SEGUNDA","possuiEscala":true,"atendeNoDia":false,"horarios":[]}
                    """, MediaType.APPLICATION_JSON));
        var escala = client.obterEscala(5L, dia);
        assertTrue(escala.possuiEscala());
        assertFalse(escala.atendeNoDia());
        server.verify();
    }

    @Test
    void profissionalSemEscalaMantemRegraDoDaniel() {
        server.expect(requestTo("http://profissionais/api/colaboradores/5/disponibilidade?dia=2027-01-04"))
                .andRespond(withSuccess("""
                    {"possuiEscala":false,"atendeNoDia":true,"horarios":[]}
                    """, MediaType.APPLICATION_JSON));
        var escala = client.obterEscala(5L, dia);
        assertFalse(escala.possuiEscala());
        assertTrue(escala.atendeNoDia());
        server.verify();
    }

    @Test
    void disponibilidadeMapeiaHorarioDoDia() {
        server.expect(requestTo("http://profissionais/api/colaboradores/5/disponibilidade?dia=2027-01-04"))
                .andRespond(withSuccess("""
                    {"possuiEscala":true,"atendeNoDia":true,"horarios":[{"idEscalaTrabalho":9,"diaSemana":"SEGUNDA","horarioInicio":"08:00:00","horarioFim":"12:00:00","turno":"MANHA","duracaoMinutos":240}]}
                    """, MediaType.APPLICATION_JSON));
        var escala = client.obterEscala(5L, dia);
        assertEquals(LocalTime.of(8, 0), escala.horarios().getFirst().horarioInicio());
        assertEquals(240L, escala.horarios().getFirst().duracaoMinutos());
        server.verify();
    }
}
