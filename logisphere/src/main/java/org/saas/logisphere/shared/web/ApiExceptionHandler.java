package org.saas.logisphere.shared.web;

import org.saas.logisphere.shared.domain.AuthenticationFailedException;
import org.saas.logisphere.shared.domain.ConflictException;
import org.saas.logisphere.shared.domain.DomainException;
import org.saas.logisphere.shared.domain.ForbiddenOperationException;
import org.saas.logisphere.shared.domain.InvalidStateTransitionException;
import org.saas.logisphere.shared.domain.NotFoundException;
import org.saas.logisphere.shared.domain.QuotaExceededException;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.orm.ObjectOptimisticLockingFailureException;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException;

import java.util.LinkedHashMap;
import java.util.Map;

/**
 * Traduit les exceptions métier en réponses HTTP au format RFC 9457 (ProblemDetail), identiques pour tous les modules.
 * <p>
 * Chaque réponse porte une propriété {@code code} stable que le front peut traduire :
 * <ul>
 *   <li>400 {@code VALIDATION_ERROR} (+ {@code errors} champ → message) ou {@code MALFORMED_REQUEST}</li>
 *   <li>401 {@code UNAUTHENTICATED}</li>
 *   <li>403 {@code FORBIDDEN}, {@code QUOTA_EXCEEDED} (+ {@code metric}, {@code limit})</li>
 *   <li>404 {@code NOT_FOUND} : ressource inexistante <b>ou d'un autre tenant</b> (RG-TR-12)</li>
 *   <li>409 {@code CONFLICT}, {@code STALE_VERSION}, {@code INVALID_TRANSITION}</li>
 *   <li>422 {@code BUSINESS_RULE} ou un code métier précis (ex. {@code LICENSE_EXPIRED})</li>
 * </ul>
 * Aucune pile d'appel ni détail SQL n'est renvoyé au client.
 */
@RestControllerAdvice
public class ApiExceptionHandler {

    @ExceptionHandler(NotFoundException.class)
    ProblemDetail notFound(NotFoundException e) {
        return problem(HttpStatus.NOT_FOUND, e.getMessage(), codeOr(e, "NOT_FOUND"));
    }

    @ExceptionHandler(ConflictException.class)
    ProblemDetail conflict(ConflictException e) {
        return problem(HttpStatus.CONFLICT, e.getMessage(), codeOr(e, "CONFLICT"));
    }

    /** Verrou optimiste (RG-TR-42) : quelqu'un a modifié la ressource entre-temps, l'interface doit recharger. */
    @ExceptionHandler(ObjectOptimisticLockingFailureException.class)
    ProblemDetail staleVersion(ObjectOptimisticLockingFailureException e) {
        return problem(HttpStatus.CONFLICT, "La ressource a été modifiée entre-temps ; rechargez et réessayez",
                "STALE_VERSION");
    }

    /** Contrainte unique ou clé étrangère violée en base (doublon détecté par PostgreSQL). */
    @ExceptionHandler(DataIntegrityViolationException.class)
    ProblemDetail integrity(DataIntegrityViolationException e) {
        return problem(HttpStatus.CONFLICT, "La ressource existe déjà ou est encore référencée", "CONFLICT");
    }

    @ExceptionHandler(QuotaExceededException.class)
    ProblemDetail quota(QuotaExceededException e) {
        ProblemDetail problem = problem(HttpStatus.FORBIDDEN, e.getMessage(), "QUOTA_EXCEEDED");
        problem.setProperty("metric", e.getMetric());
        problem.setProperty("limit", e.getLimit());
        return problem;
    }

    @ExceptionHandler(ForbiddenOperationException.class)
    ProblemDetail forbidden(ForbiddenOperationException e) {
        return problem(HttpStatus.FORBIDDEN, e.getMessage(), codeOr(e, "FORBIDDEN"));
    }

    @ExceptionHandler(AuthenticationFailedException.class)
    ProblemDetail unauthorized(AuthenticationFailedException e) {
        return problem(HttpStatus.UNAUTHORIZED, e.getMessage(), codeOr(e, "UNAUTHENTICATED"));
    }

    @ExceptionHandler(InvalidStateTransitionException.class)
    ProblemDetail invalidTransition(InvalidStateTransitionException e) {
        return problem(HttpStatus.CONFLICT, e.getMessage(), "INVALID_TRANSITION");
    }

    @ExceptionHandler(DomainException.class)
    ProblemDetail domain(DomainException e) {
        return problem(HttpStatus.UNPROCESSABLE_ENTITY, e.getMessage(), codeOr(e, "BUSINESS_RULE"));
    }

    @ExceptionHandler(MethodArgumentNotValidException.class)
    ProblemDetail validation(MethodArgumentNotValidException e) {
        ProblemDetail problem = problem(HttpStatus.BAD_REQUEST, "Requête invalide", "VALIDATION_ERROR");
        Map<String, String> errors = new LinkedHashMap<>();
        e.getBindingResult().getFieldErrors().forEach(f -> errors.putIfAbsent(f.getField(), f.getDefaultMessage()));
        problem.setProperty("errors", errors);
        return problem;
    }

    /** JSON mal formé ou de mauvais type : on ne renvoie pas le détail de l'analyseur au client. */
    @ExceptionHandler(HttpMessageNotReadableException.class)
    ProblemDetail unreadable(HttpMessageNotReadableException e) {
        return problem(HttpStatus.BAD_REQUEST, "Corps de requête illisible ou mal formé", "MALFORMED_REQUEST");
    }

    /** Paramètre de chemin ou de requête du mauvais type (ex. UUID ou date invalide, statut inconnu). */
    @ExceptionHandler(MethodArgumentTypeMismatchException.class)
    ProblemDetail typeMismatch(MethodArgumentTypeMismatchException e) {
        return problem(HttpStatus.BAD_REQUEST, "Paramètre invalide : " + e.getName(), "MALFORMED_REQUEST");
    }

    private static String codeOr(DomainException e, String fallback) {
        return e.getCode() != null ? e.getCode() : fallback;
    }

    private static ProblemDetail problem(HttpStatus status, String detail, String code) {
        ProblemDetail problem = ProblemDetail.forStatusAndDetail(status, detail);
        problem.setProperty("code", code);
        return problem;
    }
}
