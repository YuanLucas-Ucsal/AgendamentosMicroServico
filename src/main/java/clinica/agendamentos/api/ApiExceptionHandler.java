package clinica.agendamentos.api;

import java.time.LocalDateTime;
import java.util.LinkedHashMap;
import java.util.Map;

import clinica.agendamentos.service.RecursoNaoEncontradoException;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.dao.OptimisticLockingFailureException;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.authentication.AuthenticationCredentialsNotFoundException;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.client.RestClientResponseException;
import org.springframework.web.client.ResourceAccessException;

@RestControllerAdvice
public class ApiExceptionHandler {

    @ExceptionHandler(RecursoNaoEncontradoException.class)
    ResponseEntity<ErroResponse> notFound(Exception exception) {
        return response(HttpStatus.NOT_FOUND, exception.getMessage(), Map.of());
    }

    @ExceptionHandler(IllegalArgumentException.class)
    ResponseEntity<ErroResponse> badRequest(Exception exception) {
        return response(HttpStatus.BAD_REQUEST, exception.getMessage(), Map.of());
    }

    @ExceptionHandler(AccessDeniedException.class)
    ResponseEntity<ErroResponse> forbidden(Exception exception) {
        return response(HttpStatus.FORBIDDEN, exception.getMessage(), Map.of());
    }

    @ExceptionHandler(AuthenticationCredentialsNotFoundException.class)
    ResponseEntity<ErroResponse> unauthorized(Exception exception) {
        return response(HttpStatus.UNAUTHORIZED, "Autenticação necessária.", Map.of());
    }

    @ExceptionHandler({OptimisticLockingFailureException.class, DataIntegrityViolationException.class})
    ResponseEntity<ErroResponse> conflict(Exception exception) {
        return response(HttpStatus.CONFLICT,
                "O registro foi alterado simultaneamente ou o horário já está reservado. Atualize os dados e tente novamente.",
                Map.of());
    }

    @ExceptionHandler(MethodArgumentNotValidException.class)
    ResponseEntity<ErroResponse> validation(MethodArgumentNotValidException exception) {
        Map<String, String> fields = new LinkedHashMap<>();
        exception.getBindingResult().getFieldErrors()
                .forEach(error -> fields.putIfAbsent(error.getField(), error.getDefaultMessage()));
        return response(HttpStatus.BAD_REQUEST, "Dados inválidos.", fields);
    }

    @ExceptionHandler(ResourceAccessException.class)
    ResponseEntity<ErroResponse> serviceUnavailable(ResourceAccessException exception) {
        return response(HttpStatus.SERVICE_UNAVAILABLE,
                "Um serviço dependente está indisponível. Tente novamente mais tarde.", Map.of());
    }

    @ExceptionHandler(RestClientResponseException.class)
    ResponseEntity<ErroResponse> dependencyError(RestClientResponseException exception) {
        return response(HttpStatus.BAD_GATEWAY,
                "Um serviço dependente recusou ou não conseguiu processar a solicitação.", Map.of());
    }

    @ExceptionHandler(org.springframework.web.server.ResponseStatusException.class)
    ResponseEntity<ErroResponse> invalidUpstream(org.springframework.web.server.ResponseStatusException exception) {
        return response(HttpStatus.BAD_GATEWAY, exception.getReason(), Map.of());
    }

    @ExceptionHandler(Exception.class)
    ResponseEntity<ErroResponse> unexpected(Exception exception) {
        return response(HttpStatus.INTERNAL_SERVER_ERROR, "Ocorreu um erro interno.", Map.of());
    }

    private ResponseEntity<ErroResponse> response(HttpStatus status, String message, Map<String, String> fields) {
        return ResponseEntity.status(status).body(
                new ErroResponse(LocalDateTime.now(), status.value(),
                        message == null || message.isBlank() ? status.getReasonPhrase() : message, fields));
    }

    public record ErroResponse(LocalDateTime timestamp, int status, String mensagem, Map<String, String> campos) {
    }
}
