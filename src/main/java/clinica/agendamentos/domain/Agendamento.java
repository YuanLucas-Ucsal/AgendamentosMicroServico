package clinica.agendamentos.domain;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import jakarta.persistence.Version;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

@Entity
@Table(name = "agendamentos", schema = "agendamentos")
@Getter
@Setter
@NoArgsConstructor
public class Agendamento {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long idAgendamento;

    // Snapshot do paciente: sem @ManyToOne, @JoinColumn ou FK para o banco de Recepção.
    @Column(nullable = false)
    private Long idPaciente;

    @Column(nullable = false, length = 150)
    private String nomePaciente;

    @Column(nullable = false)
    private Long idColaborador;

    @Column(nullable = false, length = 150)
    private String nomeColaborador;

    @Column(nullable = false)
    private LocalDate diaAgendamento;

    @Column(nullable = false)
    private LocalTime horarioAgendamento;

    @Column(nullable = false)
    private LocalDate dataCadastroAgendamento = LocalDate.now();

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 30)
    private StatusAgendamento status = StatusAgendamento.AGENDADO;

    @Column(length = 500)
    private String motivoCancelamento;

    // Check-in não muda o status: permanece AGENDADO até o profissional iniciar o atendimento.
    private LocalDateTime chegada;

    @Column(unique = true, length = 80)
    private String reservaMedico;

    @Column(unique = true, length = 80)
    private String reservaPaciente;

    @Version
    private Long versao;
}
