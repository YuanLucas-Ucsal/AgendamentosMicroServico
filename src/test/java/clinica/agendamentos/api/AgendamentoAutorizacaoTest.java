package clinica.agendamentos.api;

import java.util.List;
import clinica.agendamentos.service.AgendamentoService;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.context.annotation.AnnotationConfigApplicationContext;
import org.springframework.context.annotation.Bean;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.config.annotation.method.configuration.EnableMethodSecurity;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.Mockito.*;

class AgendamentoAutorizacaoTest {
    @TestConfiguration
    @EnableMethodSecurity
    static class Config {
        @Bean AgendamentoService service() { return mock(AgendamentoService.class); }
        @Bean AgendamentoController controller(AgendamentoService service) {
            return new AgendamentoController(service);
        }
    }
    private AnnotationConfigApplicationContext context;
    private AgendamentoController controller;
    private AgendamentoService service;

    @BeforeEach void preparar() {
        context = new AnnotationConfigApplicationContext(Config.class);
        controller = context.getBean(AgendamentoController.class);
        service = context.getBean(AgendamentoService.class);
    }
    @AfterEach void limpar() {
        SecurityContextHolder.clearContext();
        context.close();
    }
    private JwtAuthenticationToken autenticar(String role, Long idUsuario) {
        var builder = Jwt.withTokenValue("token-teste").header("alg", "HS256").subject("teste");
        if (idUsuario != null) builder.claim("idUsuario", idUsuario);
        var auth = new JwtAuthenticationToken(builder.build(), List.of(new SimpleGrantedAuthority(role)));
        SecurityContextHolder.getContext().setAuthentication(auth);
        return auth;
    }
    @Test void colaboradorPodeIniciarEFinalizarPropriaConsulta() {
        var auth = autenticar("ROLE_COLABORADOR", 5L);
        when(service.pertenceAoColaborador(10L, 5L)).thenReturn(true);
        controller.iniciarAtendimento(10L, auth);
        controller.finalizar(10L, auth);
        verify(service).iniciarAtendimento(10L);
        verify(service).finalizar(10L);
    }
    @Test void colaboradorNaoPodeAlterarConsultaDeOutro() {
        var auth = autenticar("ROLE_COLABORADOR", 5L);
        when(service.pertenceAoColaborador(10L, 5L)).thenReturn(false);
        assertThrows(AccessDeniedException.class, () -> controller.iniciarAtendimento(10L, auth));
        assertThrows(AccessDeniedException.class, () -> controller.finalizar(10L, auth));
        verify(service, never()).iniciarAtendimento(10L);
        verify(service, never()).finalizar(10L);
    }
    @Test void atendenteNaoPodeExecutarOperacoesClinicas() {
        var auth = autenticar("ROLE_ATENDENTE", 5L);
        assertThrows(AccessDeniedException.class, () -> controller.iniciarAtendimento(10L, auth));
        assertThrows(AccessDeniedException.class, () -> controller.finalizar(10L, auth));
        verifyNoInteractions(service);
    }
    @Test void colaboradorSemIdUsuarioNaoPodeConsultarAgenda() {
        var auth = autenticar("ROLE_COLABORADOR", null);
        assertThrows(AccessDeniedException.class, () -> controller.listar(null, auth));
        verifyNoInteractions(service);
    }
}
