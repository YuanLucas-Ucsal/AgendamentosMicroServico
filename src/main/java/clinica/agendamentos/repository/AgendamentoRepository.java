package clinica.agendamentos.repository;

import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

import clinica.agendamentos.domain.Agendamento;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import jakarta.persistence.LockModeType;

public interface AgendamentoRepository extends JpaRepository<Agendamento, Long> {

    List<Agendamento> findByDiaAgendamentoOrderByHorarioAgendamento(LocalDate diaAgendamento);

    List<Agendamento> findByDiaAgendamentoAndChegadaIsNotNullOrderByChegada(LocalDate diaAgendamento);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select a from Agendamento a where a.idAgendamento = :id")
    Optional<Agendamento> buscarParaAtualizar(@Param("id") Long id);
}
