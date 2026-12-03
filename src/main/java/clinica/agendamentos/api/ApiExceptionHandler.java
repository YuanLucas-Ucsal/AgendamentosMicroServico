package clinica.agendamentos.api;

import java.util.LinkedHashMap;
import java.util.Map;

import clinica.agendamentos.service.RecursoNaoEncontradoException;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.dao.OptimisticLockingFailureException;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.client.RestClientResponseException;
import org.springframework.web.client.ResourceAccessException;

@RestControllerAdvice
public class ApiExceptionHandler {

    @ExceptionHandler(RecursoNaoEncontradoException.class)
    ResponseEntity<Map<String, Object>> notFound(Exception ex) {
        return response(HttpStatus.NOT_FOUND, ex.getMessage());
    }

    @ExceptionHandler(IllegalArgumentException.class)
    ResponseEntity<Map<String, Object>> badRequest(Exception ex) {
        return response(HttpStatus.BAD_REQUEST, ex.getMessage());
    }

    @ExceptionHandler(AccessDeniedException.class)
    ResponseEntity<Map<String, Object>> forbidden(Exception ex) {
        return response(HttpStatus.FORBIDDEN, "Acesso não permitido para este perfil.");
    }

    @ExceptionHandler({OptimisticLockingFailureException.class, DataIntegrityViolationException.class})
    ResponseEntity<Map<String, Object>> conflict(Exception ex) {
        return response(HttpStatus.CONFLICT,
                "O registro foi alterado simultaneamente ou o horário já está reservado. Atualize os dados e tente novamente.");
    }

    @ExceptionHandler(MethodArgumentNotValidException.class)
    ResponseEntity<Map<String, Object>> validation(MethodArgumentNotValidException ex) {
        String details = ex.getBindingResult().getFieldErrors().stream()
                .map(error -> error.getField() + ": " + error.getDefaultMessage())
                .reduce((a, b) -> a + "; " + b).orElse("Dados inválidos.");
        return response(HttpStatus.BAD_REQUEST, details);
    }

    @ExceptionHandler(ResourceAccessException.class)
    ResponseEntity<Map<String, Object>> serviceUnavailable(ResourceAccessException ex) {
        return response(HttpStatus.SERVICE_UNAVAILABLE,
                "Um serviço dependente está indisponível. Tente novamente mais tarde.");
    }

    @ExceptionHandler(RestClientResponseException.class)
    ResponseEntity<Map<String, Object>> dependencyError(RestClientResponseException ex) {
        HttpStatus status = ex.getStatusCode().is4xxClientError()
                ? HttpStatus.BAD_GATEWAY : HttpStatus.SERVICE_UNAVAILABLE;
        return response(status, "Um serviço dependente recusou ou não conseguiu processar a solicitação.");
    }

    @ExceptionHandler(Exception.class)
    ResponseEntity<Map<String, Object>> unexpected(Exception ex) {
        return response(HttpStatus.INTERNAL_SERVER_ERROR, "Ocorreu um erro interno.");
    }

    private ResponseEntity<Map<String, Object>> response(HttpStatus status, String message) {
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("erro", message == null || message.isBlank() ? status.getReasonPhrase() : message);
        body.put("status", status.value());
        return ResponseEntity.status(status).body(body);
    }
}
