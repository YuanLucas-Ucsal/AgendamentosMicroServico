package clinica.agendamentos.config;

import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.oauth2.jwt.Jwt;

/** Identificação a partir exclusivamente de claims do JWT autenticado. */
public final class IdentidadeJwt {
    private IdentidadeJwt() {}

    public static Autor autorAtual() {
        var authentication = SecurityContextHolder.getContext().getAuthentication();
        if (authentication == null || !authentication.isAuthenticated()
                || !(authentication.getPrincipal() instanceof Jwt jwt)) {
            return new Autor(null, null, null);
        }
        // ID de usuário (não o ID do paciente nem do profissional da consulta).
        Object id = jwt.getClaim("idUsuario");
        if (id == null) id = jwt.getClaim("usuarioId");
        String nome = texto(jwt.getClaim("nome"));
        if (nome == null) nome = texto(jwt.getClaim("nomeUsuario"));
        String cpf = cpf(jwt.getClaim("cpfUsuario"));
        if (cpf == null) cpf = cpf(jwt.getClaim("cpf"));
        // O administrativo usa sub como CPF. Não envie e-mail/login como CPF.
        if (cpf == null) cpf = cpf(jwt.getSubject());
        return new Autor(idPositivo(id), nome, cpf);
    }

    private static Long idPositivo(Object id) {
        if (id == null) return null;
        try {
            long valor = Long.parseLong(id.toString());
            return valor > 0 ? valor : null;
        } catch (NumberFormatException ex) {
            return null;
        }
    }

    private static String texto(Object valor) {
        return valor instanceof String s && !s.isBlank() ? s : null;
    }

    private static String cpf(Object valor) {
        String s = texto(valor);
        if (s == null) return null;
        // Aceita apenas o formato de CPF, sem presumir que qualquer subject seja um CPF.
        String digitos = s.replace(".", "").replace("-", "");
        return digitos.matches("[0-9]{11}") ? digitos : null;
    }

    public record Autor(Long idUsuario, String nomeUsuario, String cpfUsuario) {}
}
