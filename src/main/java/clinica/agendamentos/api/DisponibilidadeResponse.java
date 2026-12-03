package clinica.agendamentos.api;

import java.time.LocalDate;
import java.time.LocalTime;
import java.util.List;

public record DisponibilidadeResponse(Long idColaborador, String nomeColaborador, LocalDate dia,
        String diaSemana, boolean possuiEscala, boolean atendeNoDia,
        List<EscalaTrabalhoResponse> horarios, List<LocalTime> horariosOcupados) {
}
