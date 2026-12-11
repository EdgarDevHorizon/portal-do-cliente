package br.com.qwerty.portal.shared.error;

import java.sql.SQLException;
import java.util.List;
import java.util.Map;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.dao.OptimisticLockingFailureException;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.http.ProblemDetail;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.web.ErrorResponse;
import org.springframework.web.HttpRequestMethodNotSupportedException;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException;
import org.springframework.web.multipart.MaxUploadSizeExceededException;
import org.springframework.web.multipart.support.MissingServletRequestPartException;
import org.springframework.web.servlet.resource.NoResourceFoundException;

/** Converte excecoes em respostas RFC 9457 (problem+json) com o campo "code". */
@RestControllerAdvice
public class GlobalExceptionHandler {

    private static final Logger log = LoggerFactory.getLogger(GlobalExceptionHandler.class);

    @ExceptionHandler(ApiException.class)
    ResponseEntity<ProblemDetail> handleApi(ApiException ex) {
        ProblemDetail pd = problem(ex.status(), ex.code(), ex.getMessage());
        ex.properties().forEach(pd::setProperty);
        ResponseEntity.BodyBuilder response = ResponseEntity.status(ex.status());
        if (ex instanceof RateLimitedException limited) {
            response.header(HttpHeaders.RETRY_AFTER, String.valueOf(limited.retryAfterSeconds()));
        }
        return response.contentType(MediaType.APPLICATION_PROBLEM_JSON).body(pd);
    }

    @ExceptionHandler(MaxUploadSizeExceededException.class)
    ProblemDetail handleTooLarge(MaxUploadSizeExceededException ex) {
        return problem(HttpStatus.CONTENT_TOO_LARGE, "file_too_large", "O arquivo excede o tamanho maximo");
    }

    @ExceptionHandler(MissingServletRequestPartException.class)
    ProblemDetail handleMissingPart(MissingServletRequestPartException ex) {
        return problem(HttpStatus.BAD_REQUEST, "validation_error", "Arquivo ausente na requisicao");
    }

    @ExceptionHandler(MethodArgumentNotValidException.class)
    ProblemDetail handleValidation(MethodArgumentNotValidException ex) {
        ProblemDetail pd = problem(HttpStatus.BAD_REQUEST, "validation_error", "Dados invalidos");
        List<Map<String, String>> errors = ex.getBindingResult().getFieldErrors().stream()
                .map(fe -> Map.of("field", fe.getField(),
                        "message", fe.getDefaultMessage() == null ? "invalido" : fe.getDefaultMessage()))
                .toList();
        pd.setProperty("errors", errors);
        return pd;
    }

    @ExceptionHandler(HttpMessageNotReadableException.class)
    ProblemDetail handleUnreadable(HttpMessageNotReadableException ex) {
        return problem(HttpStatus.BAD_REQUEST, "validation_error", "Corpo da requisicao invalido");
    }

    /** Um id malformado na URL e tratado como recurso inexistente. */
    @ExceptionHandler({MethodArgumentTypeMismatchException.class, NoResourceFoundException.class})
    ProblemDetail handleNotFound(Exception ex) {
        return problem(HttpStatus.NOT_FOUND, "not_found", "Recurso nao encontrado");
    }

    @ExceptionHandler(HttpRequestMethodNotSupportedException.class)
    ProblemDetail handleMethod(HttpRequestMethodNotSupportedException ex) {
        return problem(HttpStatus.METHOD_NOT_ALLOWED, "method_not_allowed", "Metodo nao suportado");
    }

    @ExceptionHandler(DataIntegrityViolationException.class)
    ProblemDetail handleIntegrity(DataIntegrityViolationException ex) {
        // A mensagem do banco traz os valores da linha (ex.: e-mail); registramos so o tipo e o SQLState.
        Throwable cause = ex.getMostSpecificCause();
        String sqlState = cause instanceof SQLException sql ? sql.getSQLState() : null;
        log.warn("Violacao de integridade: {} (SQLState {})", cause.getClass().getSimpleName(), sqlState);
        return problem(HttpStatus.CONFLICT, "conflict", "A operacao conflita com o estado atual");
    }

    /**
     * Duas gravacoes simultaneas na mesma linha com @Version (ex.: duas pessoas editando
     * o mesmo registro): a segunda perde e recebe 409, nao 500.
     */
    @ExceptionHandler(OptimisticLockingFailureException.class)
    ProblemDetail handleOptimisticLock(OptimisticLockingFailureException ex) {
        log.info("Conflito de concorrencia: {}", ex.getClass().getSimpleName());
        return problem(HttpStatus.CONFLICT, "concurrent_update",
                "Este item foi alterado ao mesmo tempo por outra operacao. Atualize e tente de novo");
    }

    @ExceptionHandler(Exception.class)
    ProblemDetail handleUnexpected(Exception ex) {
        // Erros de requisicao do Spring MVC (415, 406, header obrigatorio ausente...) mantem o status 4xx.
        if (ex instanceof ErrorResponse er && er.getStatusCode().is4xxClientError()) {
            HttpStatus status = HttpStatus.valueOf(er.getStatusCode().value());
            return problem(status, clientErrorCode(status), "Requisicao invalida");
        }
        log.error("Erro inesperado", ex);
        return problem(HttpStatus.INTERNAL_SERVER_ERROR, "internal_error", "Erro interno");
    }

    private static String clientErrorCode(HttpStatus status) {
        return switch (status) {
            case BAD_REQUEST -> "validation_error";
            case NOT_FOUND -> "not_found";
            case UNSUPPORTED_MEDIA_TYPE -> "unsupported_media_type";
            case NOT_ACCEPTABLE -> "not_acceptable";
            default -> "bad_request";
        };
    }

    public static ProblemDetail problem(HttpStatus status, String code, String detail) {
        ProblemDetail pd = ProblemDetail.forStatusAndDetail(status, detail);
        pd.setTitle(status.getReasonPhrase());
        pd.setProperty("code", code);
        return pd;
    }
}
