package clinica.agendamentos.api;

import java.time.LocalTime;

public record EscalaTrabalhoResponse(Long idEscalaTrabalho, String diaSemana, LocalTime horarioInicio,
        LocalTime horarioFim, String turno, Long duracaoMinutos) {
}
