package clinica.agendamentos.api;

import java.net.URI;
import java.time.LocalDate;
import java.time.LocalTime;
import java.util.List;
import java.util.Objects;

import clinica.agendamentos.service.AgendamentoService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.Authentication;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/agendamentos")
@RequiredArgsConstructor
public class AgendamentoController {

    private final AgendamentoService service;

    @PostMapping
    @PreAuthorize("hasAnyRole('ADMINISTRADOR','ATENDENTE')")
    public ResponseEntity<AgendamentoResponse> criar(@RequestBody @Valid AgendamentoRequest request) {
        AgendamentoResponse agendamento = service.criar(request);
        return ResponseEntity.created(URI.create("/api/agendamentos/" + agendamento.idAgendamento())).body(agendamento);
    }

    @GetMapping
    @PreAuthorize("hasAnyRole('ADMINISTRADOR','ATENDENTE','COLABORADOR')")
    public List<AgendamentoResponse> listar(@RequestParam(required = false) LocalDate dia,
                                            Authentication authentication) {
        Long filtroColaborador = isProfessional(authentication) ? collaboratorId(authentication) : null;
        return service.listar(dia, filtroColaborador);
    }

    @GetMapping("/{id}")
    @PreAuthorize("hasAnyRole('ADMINISTRADOR','ATENDENTE','COLABORADOR')")
    public AgendamentoResponse buscar(@PathVariable Long id, Authentication authentication) {
        validarProprietario(id, authentication);
        return service.buscar(id);
    }

    @PutMapping("/{id}")
    @PreAuthorize("hasAnyRole('ADMINISTRADOR','ATENDENTE')")
    public AgendamentoResponse atualizar(@PathVariable Long id, @RequestBody @Valid AgendamentoRequest request) {
        return service.atualizar(id, request);
    }

    @PatchMapping("/{id}/cancelar")
    @PreAuthorize("hasAnyRole('ADMINISTRADOR','ATENDENTE')")
    public AgendamentoResponse cancelar(@PathVariable Long id,
                                        @RequestParam(required = false) String motivo) {
        return service.cancelar(id, motivo);
    }

    @PatchMapping("/{id}/falta")
    @PreAuthorize("hasAnyRole('ADMINISTRADOR','ATENDENTE')")
    public AgendamentoResponse falta(@PathVariable Long id) {
        return service.registrarFalta(id);
    }

    @GetMapping("/horarios-ocupados")
    @PreAuthorize("hasAnyRole('ADMINISTRADOR','ATENDENTE','COLABORADOR')")
    public List<LocalTime> horariosOcupados(@RequestParam Long idColaborador,
                                           @RequestParam LocalDate dia,
                                           Authentication authentication) {
        if (isProfessional(authentication) && !Objects.equals(idColaborador, collaboratorId(authentication))) {
            throw new AccessDeniedException("O profissional só pode consultar a própria agenda.");
        }
        return service.horariosOcupados(idColaborador, dia);
    }

    @GetMapping("/profissionais")
    @PreAuthorize("hasAnyRole('ADMINISTRADOR','ATENDENTE')")
    public List<ProfissionalResponse> profissionais() {
        return service.profissionais();
    }

    @GetMapping("/profissionais/{idColaborador}/disponibilidade")
    @PreAuthorize("hasAnyRole('ADMINISTRADOR','ATENDENTE','COLABORADOR')")
    public DisponibilidadeResponse disponibilidade(@PathVariable Long idColaborador,
            @RequestParam LocalDate dia, Authentication authentication) {
        if (isProfessional(authentication) && !Objects.equals(idColaborador, collaboratorId(authentication))) {
            throw new AccessDeniedException("O profissional só pode consultar a própria disponibilidade.");
        }
        return service.disponibilidade(idColaborador, dia);
    }

    // Rota consumida pelo microsserviço de Atendimento no momento em que o médico chama o paciente.
    @PatchMapping({"/{id}/iniciar-atendimento", "/{id}/em-atendimento"})
    @PreAuthorize("hasAnyRole('ADMINISTRADOR','COLABORADOR')")
    public AgendamentoResponse iniciarAtendimento(@PathVariable Long id, Authentication authentication) {
        validarProprietario(id, authentication);
        return service.iniciarAtendimento(id);
    }

    // Rota consumida pelo microsserviço de Atendimento ao encerrar a consulta.
    @PatchMapping("/{id}/finalizar")
    @PreAuthorize("hasAnyRole('ADMINISTRADOR','COLABORADOR')")
    public AgendamentoResponse finalizar(@PathVariable Long id, Authentication authentication) {
        validarProprietario(id, authentication);
        return service.finalizar(id);
    }

    private boolean isProfessional(Authentication authentication) {
        return authentication.getAuthorities().stream().anyMatch(authority ->
                authority.getAuthority().equals("ROLE_COLABORADOR"));
    }

    private Long collaboratorId(Authentication authentication) {
        if (!(authentication.getPrincipal() instanceof Jwt jwt)) {
            throw new AccessDeniedException("Token sem identificação do profissional.");
        }
        Object id = jwt.getClaim("idUsuario");
        if (id == null) id = jwt.getClaim("idColaborador"); // compatibilidade com tokens antigos
        if (id == null) throw new AccessDeniedException("O JWT do colaborador precisa conter a claim idUsuario.");
        try {
            Long valor = Long.valueOf(id.toString());
            if (valor <= 0) throw new NumberFormatException();
            return valor;
        } catch (NumberFormatException ex) {
            throw new AccessDeniedException("A claim idUsuario do colaborador é inválida.");
        }
    }

    private void validarProprietario(Long id, Authentication authentication) {
        if (isProfessional(authentication)
                && !service.pertenceAoColaborador(id, collaboratorId(authentication))) {
            throw new AccessDeniedException("Acesso permitido somente à própria agenda.");
        }
    }
}
