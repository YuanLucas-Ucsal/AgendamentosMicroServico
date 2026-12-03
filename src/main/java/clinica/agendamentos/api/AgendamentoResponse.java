package clinica.agendamentos.api;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;

import clinica.agendamentos.domain.Agendamento;

public record AgendamentoResponse(Long idAgendamento, LocalDate diaAgendamento, LocalTime horarioAgendamento,
        String status, Long idPaciente, String nomePaciente, Long idColaborador, String nomeColaborador,
        LocalDate dataCadastroAgendamento, String motivoCancelamento, LocalDateTime chegada) {

    public static AgendamentoResponse from(Agendamento agendamento) {
        return new AgendamentoResponse(agendamento.getIdAgendamento(), agendamento.getDiaAgendamento(),
                agendamento.getHorarioAgendamento(), agendamento.getStatus().name(), agendamento.getIdPaciente(),
                agendamento.getNomePaciente(), agendamento.getIdColaborador(), agendamento.getNomeColaborador(),
                agendamento.getDataCadastroAgendamento(), agendamento.getMotivoCancelamento(), agendamento.getChegada());
    }
}
