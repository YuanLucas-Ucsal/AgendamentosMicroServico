package clinica.agendamentos.service;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.util.Comparator;
import java.util.List;
import java.util.Objects;

import clinica.agendamentos.api.AgendamentoRequest;
import clinica.agendamentos.api.AgendamentoResponse;
import clinica.agendamentos.api.DisponibilidadeResponse;
import clinica.agendamentos.domain.Agendamento;
import clinica.agendamentos.domain.StatusAgendamento;
import clinica.agendamentos.integration.PacienteClient;
import clinica.agendamentos.integration.AuditoriaClient;
import clinica.agendamentos.integration.ProfissionalClient;
import clinica.agendamentos.repository.AgendamentoRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
public class AgendamentoService {

    private final AgendamentoRepository repository;
    private final PacienteClient pacientes;
    private final ProfissionalClient profissionais;
    private final AuditoriaClient auditoria;

    @Transactional
    public AgendamentoResponse criar(AgendamentoRequest request) {
        Agendamento agendamento = new Agendamento();
        preencher(agendamento, request);
        agendamento.setDataCadastroAgendamento(LocalDate.now());
        agendamento.setStatus(StatusAgendamento.AGENDADO);
        AgendamentoResponse resposta = salvar(agendamento);
        auditoria.registrar("CRIACAO", resposta.idAgendamento(), "Agendamento criado");
        return resposta;
    }

    @Transactional
    public AgendamentoResponse atualizar(Long id, AgendamentoRequest request) {
        Agendamento agendamento = obterParaAtualizar(id);
        exigirStatus(agendamento, StatusAgendamento.AGENDADO);
        exigirAindaNaoChegou(agendamento);
        preencher(agendamento, request);
        AgendamentoResponse resposta = salvar(agendamento);
        auditoria.registrar("ATUALIZACAO", resposta.idAgendamento(), "Agendamento reagendado");
        return resposta;
    }

    @Transactional
    public AgendamentoResponse cancelar(Long id, String motivo) {
        Agendamento agendamento = obterParaAtualizar(id);
        exigirStatus(agendamento, StatusAgendamento.AGENDADO);
        exigirAindaNaoChegou(agendamento);
        agendamento.setStatus(StatusAgendamento.CANCELADO);
        agendamento.setMotivoCancelamento(motivo == null || motivo.isBlank()
                ? "Cancelamento administrativo" : motivo.trim());
        liberarReserva(agendamento);
        auditoria.registrar("ATUALIZACAO", agendamento.getIdAgendamento(), "Agendamento cancelado");
        return AgendamentoResponse.from(agendamento);
    }

    @Transactional(readOnly = true)
    public AgendamentoResponse buscar(Long id) {
        return AgendamentoResponse.from(obter(id));
    }

    @Transactional(readOnly = true)
    public List<AgendamentoResponse> listar(LocalDate dia, Long idColaborador) {
        List<Agendamento> agendamentos = dia == null
                ? repository.findAll()
                : repository.findByDiaAgendamentoOrderByHorarioAgendamento(dia);
        return agendamentos.stream()
                .filter(item -> idColaborador == null || idColaborador.equals(item.getIdColaborador()))
                .sorted(Comparator.comparing(Agendamento::getDiaAgendamento)
                        .thenComparing(Agendamento::getHorarioAgendamento))
                .map(AgendamentoResponse::from)
                .toList();
    }

    @Transactional(readOnly = true)
    public List<LocalTime> horariosOcupados(Long idColaborador, LocalDate dia) {
        return repository.findByDiaAgendamentoOrderByHorarioAgendamento(dia).stream()
                .filter(item -> item.getIdColaborador().equals(idColaborador))
                .filter(item -> item.getStatus() != StatusAgendamento.CANCELADO
                        && item.getStatus() != StatusAgendamento.NAO_COMPARECEU)
                .map(Agendamento::getHorarioAgendamento)
                .toList();
    }

    @Transactional(readOnly = true)
    public List<AgendamentoResponse> fila(LocalDate dia, Long idColaborador) {
        LocalDate diaConsulta = dia == null ? LocalDate.now() : dia;
        return repository.findByDiaAgendamentoAndChegadaIsNotNullOrderByChegada(diaConsulta).stream()
                .filter(item -> idColaborador == null || idColaborador.equals(item.getIdColaborador()))
                .filter(item -> item.getStatus() == StatusAgendamento.AGENDADO
                        || item.getStatus() == StatusAgendamento.EM_ATENDIMENTO)
                .map(AgendamentoResponse::from)
                .toList();
    }

    @Transactional
    public AgendamentoResponse registrarCheckin(Long id) {
        Agendamento agendamento = obterParaAtualizar(id);
        exigirStatus(agendamento, StatusAgendamento.AGENDADO);
        if (!agendamento.getDiaAgendamento().equals(LocalDate.now())) {
            throw new IllegalArgumentException("Check-in permitido somente no dia do agendamento.");
        }
        if (agendamento.getChegada() != null) {
            throw new IllegalArgumentException("Check-in já registrado.");
        }
        // Confirma que o cadastro ainda existe e está ativo; o nome guardado continua sendo o snapshot da marcação.
        pacientes.buscarAtivo(agendamento.getIdPaciente());
        agendamento.setChegada(LocalDateTime.now());
        // Importante: não alterar StatusAgendamento.AGENDADO no check-in.
        auditoria.registrar("ATUALIZACAO", agendamento.getIdAgendamento(), "Chegada registrada");
        return AgendamentoResponse.from(agendamento);
    }

    @Transactional
    public AgendamentoResponse iniciarAtendimento(Long id) {
        Agendamento agendamento = obterParaAtualizar(id);
        exigirStatus(agendamento, StatusAgendamento.AGENDADO);
        if (agendamento.getChegada() == null) {
            throw new IllegalArgumentException("O check-in precisa ser registrado antes do atendimento.");
        }
        agendamento.setStatus(StatusAgendamento.EM_ATENDIMENTO);
        auditoria.registrar("ATUALIZACAO", agendamento.getIdAgendamento(), "Atendimento iniciado");
        return AgendamentoResponse.from(agendamento);
    }

    @Transactional
    public AgendamentoResponse finalizar(Long id) {
        Agendamento agendamento = obterParaAtualizar(id);
        exigirStatus(agendamento, StatusAgendamento.EM_ATENDIMENTO);
        agendamento.setStatus(StatusAgendamento.FINALIZADO);
        auditoria.registrar("ATUALIZACAO", agendamento.getIdAgendamento(), "Atendimento finalizado");
        return AgendamentoResponse.from(agendamento);
    }

    @Transactional
    public AgendamentoResponse registrarFalta(Long id) {
        Agendamento agendamento = obterParaAtualizar(id);
        exigirStatus(agendamento, StatusAgendamento.AGENDADO);
        if (agendamento.getChegada() != null) {
            throw new IllegalArgumentException("Não é possível registrar falta após o check-in.");
        }
        LocalDateTime horario = LocalDateTime.of(agendamento.getDiaAgendamento(), agendamento.getHorarioAgendamento());
        if (!horario.isBefore(LocalDateTime.now())) {
            throw new IllegalArgumentException("O horário do agendamento ainda não passou.");
        }
        agendamento.setStatus(StatusAgendamento.NAO_COMPARECEU);
        liberarReserva(agendamento);
        auditoria.registrar("ATUALIZACAO", agendamento.getIdAgendamento(), "Não comparecimento registrado");
        return AgendamentoResponse.from(agendamento);
    }

    @Transactional(readOnly = true)
    public boolean pertenceAoColaborador(Long id, Long idColaborador) {
        return Objects.equals(obter(id).getIdColaborador(), idColaborador);
    }

    @Transactional(readOnly = true)
    public List<clinica.agendamentos.api.ProfissionalResponse> profissionais() {
        return profissionais.listar();
    }

    @Transactional(readOnly = true)
    public DisponibilidadeResponse disponibilidade(Long idColaborador, LocalDate dia) {
        ProfissionalClient.ProfissionalReferencia profissional = profissionais.validar(idColaborador);
        ProfissionalClient.EscalaDia escala = profissionais.obterEscala(idColaborador, dia);
        return new DisponibilidadeResponse(idColaborador, profissional.nomeColaborador(), dia,
                diaSemanaPt(dia), escala.possuiEscala(), escala.atendeNoDia(), escala.horarios(),
                horariosOcupados(idColaborador, dia));
    }

    private void preencher(Agendamento agendamento, AgendamentoRequest request) {
        LocalDateTime dataHora = LocalDateTime.of(request.diaAgendamento(), request.horarioAgendamento());
        if (!dataHora.isAfter(LocalDateTime.now())) {
            throw new IllegalArgumentException("Escolha uma data e horário futuros.");
        }
        if (request.horarioAgendamento().getSecond() != 0 || request.horarioAgendamento().getNano() != 0) {
            throw new IllegalArgumentException("Informe o horário com precisão de minutos.");
        }

        PacienteClient.PacienteReferencia paciente = pacientes.buscarAtivo(request.idPaciente());
        ProfissionalClient.ProfissionalReferencia profissional = profissionais.validar(request.idColaborador());
        ProfissionalClient.EscalaDia escala = profissionais.obterEscala(request.idColaborador(), request.diaAgendamento());
        validarHorarioNaEscala(request.horarioAgendamento(), escala);

        agendamento.setIdPaciente(paciente.idPaciente());
        agendamento.setNomePaciente(paciente.nomePaciente());
        agendamento.setIdColaborador(profissional.idColaborador());
        agendamento.setNomeColaborador(profissional.nomeColaborador());
        agendamento.setDiaAgendamento(request.diaAgendamento());
        agendamento.setHorarioAgendamento(request.horarioAgendamento());
        String slot = "/" + request.diaAgendamento() + "/" + request.horarioAgendamento();
        agendamento.setReservaMedico(request.idColaborador() + slot);
        agendamento.setReservaPaciente(request.idPaciente() + slot);
    }

    private void validarHorarioNaEscala(LocalTime horario, ProfissionalClient.EscalaDia escala) {
        if (!escala.possuiEscala()) return; // Compatibilidade com a regra do monólito.
        if (!escala.atendeNoDia() || escala.horarios().stream().noneMatch(item -> dentroDoHorario(horario,
                item.horarioInicio(), item.horarioFim()))) {
            throw new IllegalArgumentException("O profissional não atende nesse dia e horário, conforme a escala.");
        }
    }

    private boolean dentroDoHorario(LocalTime horario, LocalTime inicio, LocalTime fim) {
        if (inicio == null || fim == null) return false;
        int minuto = horario.toSecondOfDay() / 60;
        int inicioMinuto = inicio.toSecondOfDay() / 60;
        int fimMinuto = LocalTime.MIDNIGHT.equals(fim) ? 24 * 60 : fim.toSecondOfDay() / 60;
        return minuto >= inicioMinuto && minuto < fimMinuto;
    }

    private Agendamento obter(Long id) {
        return repository.findById(id)
                .orElseThrow(() -> new RecursoNaoEncontradoException("Agendamento não encontrado."));
    }

    private Agendamento obterParaAtualizar(Long id) {
        return repository.buscarParaAtualizar(id)
                .orElseThrow(() -> new RecursoNaoEncontradoException("Agendamento não encontrado."));
    }

    private void exigirStatus(Agendamento agendamento, StatusAgendamento esperado) {
        if (agendamento.getStatus() != esperado) {
            throw new IllegalArgumentException("Status inválido para esta operação. Status esperado: " + esperado + ".");
        }
    }

    private void exigirAindaNaoChegou(Agendamento agendamento) {
        if (agendamento.getChegada() != null) {
            throw new IllegalArgumentException("Não é permitido alterar ou cancelar após o check-in.");
        }
    }

    private void liberarReserva(Agendamento agendamento) {
        agendamento.setReservaMedico(null);
        agendamento.setReservaPaciente(null);
    }

    private AgendamentoResponse salvar(Agendamento agendamento) {
        return AgendamentoResponse.from(repository.saveAndFlush(agendamento));
    }

    private String diaSemanaPt(LocalDate dia) {
        return switch (dia.getDayOfWeek()) {
            case MONDAY -> "SEGUNDA";
            case TUESDAY -> "TERCA";
            case WEDNESDAY -> "QUARTA";
            case THURSDAY -> "QUINTA";
            case FRIDAY -> "SEXTA";
            case SATURDAY -> "SABADO";
            case SUNDAY -> "DOMINGO";
        };
    }
}
