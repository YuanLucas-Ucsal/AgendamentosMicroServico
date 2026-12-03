package clinica.agendamentos.api;

import java.time.LocalDate;
import java.time.LocalTime;

import jakarta.validation.constraints.FutureOrPresent;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;

public record AgendamentoRequest(
        @NotNull @Positive Long idPaciente,
        @NotNull @Positive Long idColaborador,
        @NotNull @FutureOrPresent LocalDate diaAgendamento,
        @NotNull LocalTime horarioAgendamento) {
}
