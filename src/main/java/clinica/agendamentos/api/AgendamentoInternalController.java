package clinica.agendamentos.api;

import java.time.LocalDate;
import java.util.List;

import clinica.agendamentos.service.AgendamentoService;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.Authentication;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.web.bind.annotation.*;

/** Endpoints de integração chamados exclusivamente pelo ms-recepcao / ms-atendimento. */
@RestController
@RequestMapping("/internal/agendamentos")
@RequiredArgsConstructor
public class AgendamentoInternalController {

    private final AgendamentoService service;

    @PatchMapping("/{id}/check-in")
    @PreAuthorize("hasAnyRole('ADMINISTRADOR','ATENDENTE')")
    public AgendamentoResponse checkin(@PathVariable Long id) {
        return service.registrarCheckin(id);
    }

    @GetMapping("/fila")
    @PreAuthorize("hasAnyRole('ADMINISTRADOR','ATENDENTE','COLABORADOR','MEDICO')")
    public List<AgendamentoResponse> fila(@RequestParam(required = false) LocalDate dia,
            @RequestParam(required = false) Long idColaborador, Authentication authentication) {
        if (authentication.getAuthorities().stream().anyMatch(authority ->
                authority.getAuthority().equals("ROLE_COLABORADOR") || authority.getAuthority().equals("ROLE_MEDICO"))) {
            if (!(authentication.getPrincipal() instanceof Jwt jwt)) {
                throw new AccessDeniedException("Token sem identificação do profissional.");
            }
            Object id = jwt.getClaim("idColaborador");
            if (id == null) id = jwt.getClaim("idUsuario");
            if (id == null) throw new AccessDeniedException("O JWT do profissional precisa conter idColaborador.");
            Long ownId = Long.valueOf(id.toString());
            if (idColaborador != null && !idColaborador.equals(ownId)) {
                throw new AccessDeniedException("Acesso permitido somente à própria fila.");
            }
            idColaborador = ownId;
        }
        return service.fila(dia, idColaborador);
    }
}
