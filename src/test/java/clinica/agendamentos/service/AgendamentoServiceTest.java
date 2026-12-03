package clinica.agendamentos.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.Mockito.when;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.util.Optional;

import clinica.agendamentos.domain.Agendamento;
import clinica.agendamentos.domain.StatusAgendamento;
import clinica.agendamentos.integration.PacienteClient;
import clinica.agendamentos.integration.AuditoriaClient;
import clinica.agendamentos.integration.ProfissionalClient;
import clinica.agendamentos.repository.AgendamentoRepository;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

@ExtendWith(MockitoExtension.class)
class AgendamentoServiceTest {

    @Mock AgendamentoRepository repository;
    @Mock PacienteClient pacientes;
    @Mock ProfissionalClient profissionais;
    @Mock AuditoriaClient auditoria;
    @InjectMocks AgendamentoService service;

    @Test
    void checkinRegistraChegadaSemAlterarStatusAgendado() {
        Agendamento agendamento = agendamento();
        when(repository.buscarParaAtualizar(10L)).thenReturn(Optional.of(agendamento));
        when(pacientes.buscarAtivo(20L)).thenReturn(
                new PacienteClient.PacienteReferencia(20L, "Maria", true));

        var resposta = service.registrarCheckin(10L);

        assertEquals("AGENDADO", resposta.status());
        assertNotNull(resposta.chegada());
        assertEquals(StatusAgendamento.AGENDADO, agendamento.getStatus());
        verify(auditoria).registrar("ATUALIZACAO", 10L, "Chegada registrada");
    }

    @Test
    void checkinImpedeReagendamentoOuCancelamentoAntesDaChamada() {
        Agendamento agendamento = agendamento();
        agendamento.setChegada(LocalDateTime.now());
        when(repository.buscarParaAtualizar(10L)).thenReturn(Optional.of(agendamento));

        assertThrows(IllegalArgumentException.class, () -> service.cancelar(10L, "Teste"));
        verifyNoInteractions(auditoria);
    }

    @Test
    void chamarPacienteMoveParaEmAtendimento() {
        Agendamento agendamento = agendamento();
        agendamento.setChegada(LocalDateTime.now());
        when(repository.buscarParaAtualizar(10L)).thenReturn(Optional.of(agendamento));

        var resposta = service.iniciarAtendimento(10L);

        assertEquals("EM_ATENDIMENTO", resposta.status());
        verify(auditoria).registrar("ATUALIZACAO", 10L, "Atendimento iniciado");
    }

    @Test
    void finalizarMoveParaFinalizado() {
        Agendamento agendamento = agendamento();
        agendamento.setStatus(StatusAgendamento.EM_ATENDIMENTO);
        when(repository.buscarParaAtualizar(10L)).thenReturn(Optional.of(agendamento));

        var resposta = service.finalizar(10L);

        assertEquals("FINALIZADO", resposta.status());
        verify(auditoria).registrar("ATUALIZACAO", 10L, "Atendimento finalizado");
    }

    private Agendamento agendamento() {
        Agendamento agendamento = new Agendamento();
        agendamento.setIdAgendamento(10L);
        agendamento.setIdPaciente(20L);
        agendamento.setNomePaciente("Maria");
        agendamento.setIdColaborador(30L);
        agendamento.setNomeColaborador("Dr. Teste");
        agendamento.setDiaAgendamento(LocalDate.now());
        agendamento.setHorarioAgendamento(LocalTime.now().withSecond(0).withNano(0).plusMinutes(1));
        agendamento.setStatus(StatusAgendamento.AGENDADO);
        return agendamento;
    }
}
