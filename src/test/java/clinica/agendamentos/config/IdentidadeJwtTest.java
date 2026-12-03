package clinica.agendamentos.config;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import java.util.List;
import static org.junit.jupiter.api.Assertions.*;

class IdentidadeJwtTest {
    @AfterEach void limpar() { SecurityContextHolder.clearContext(); }

    private void autenticar(Jwt jwt) {
        SecurityContextHolder.getContext().setAuthentication(new JwtAuthenticationToken(jwt,
                List.of(new SimpleGrantedAuthority("ROLE_ATENDENTE"))));
    }

    @Test void aceitaUsuarioIdLegadoParaAuditoria() {
        autenticar(Jwt.withTokenValue("teste").header("alg", "HS256").subject("login@example.com")
                .claim("usuarioId", "17").claim("nomeUsuario", "Nome Teste")
                .claim("cpf", "123.456.789-01").build());
        var autor = IdentidadeJwt.autorAtual();
        assertEquals(17L, autor.idUsuario());
        assertEquals("Nome Teste", autor.nomeUsuario());
        assertEquals("12345678901", autor.cpfUsuario());
    }

    @Test void naoConfundeLoginOuIdColaboradorComIdentidadeDoUsuario() {
        autenticar(Jwt.withTokenValue("teste").header("alg", "HS256").subject("login@example.com")
                .claim("idColaborador", 17L).build());
        var autor = IdentidadeJwt.autorAtual();
        assertNull(autor.idUsuario());
        assertNull(autor.cpfUsuario());
        assertNull(autor.nomeUsuario());
    }

    @Test void idInvalidoNaoGeraIdentidadeFicticia() {
        autenticar(Jwt.withTokenValue("teste").header("alg", "HS256").subject("login")
                .claim("idUsuario", "invalido").build());
        assertNull(IdentidadeJwt.autorAtual().idUsuario());
    }

    @Test void semTokenNaoInventaAutor() {
        assertEquals(new IdentidadeJwt.Autor(null, null, null), IdentidadeJwt.autorAtual());
    }
}
