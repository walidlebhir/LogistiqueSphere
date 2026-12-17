package org.saas.logisphere.customer.config;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.saas.logisphere.customer.service.ApiKeyService;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;
import java.nio.charset.StandardCharsets;

/**
 * Authentifie l'API publique B2B ({@code /api/v1/integration/**}) par l'en-tête {@code X-Api-Key}.
 * <ul>
 *   <li>clé absente, inconnue, révoquée ou expirée → 401 {@code INVALID_API_KEY} (même message dans tous les cas) ;</li>
 *   <li>limite de débit dépassée → 429 {@code RATE_LIMITED} + {@code Retry-After} ;</li>
 *   <li>sinon le principal {@code ApiKeyPrincipal} (organisation + droits) est placé dans le contexte de sécurité.</li>
 * </ul>
 * Les réponses d'erreur suivent le format ProblemDetail (RFC 9457) avec la propriété {@code code}.
 */
class ApiKeyAuthenticationFilter extends OncePerRequestFilter {

    static final String HEADER = "X-Api-Key";

    private final ApiKeyService apiKeys;

    ApiKeyAuthenticationFilter(ApiKeyService apiKeys) {
        this.apiKeys = apiKeys;
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
            throws ServletException, IOException {
        var result = apiKeys.authenticate(request.getHeader(HEADER), request.getMethod(), request.getRequestURI());
        if (!result.succeeded()) {
            if ("RATE_LIMITED".equals(result.failureCode())) {
                response.setHeader("Retry-After", Long.toString(result.retryAfterSeconds()));
                problem(response, HttpStatus.TOO_MANY_REQUESTS, "RATE_LIMITED",
                        "Limite d'appels de la clé atteinte, réessayez plus tard");
            } else {
                problem(response, HttpStatus.UNAUTHORIZED, "INVALID_API_KEY", "Clé d'API absente ou invalide");
            }
            return;
        }
        var authorities = result.principal().scopes().stream()
                .map(scope -> new SimpleGrantedAuthority("SCOPE_" + scope)).toList();
        var authentication = UsernamePasswordAuthenticationToken.authenticated(result.principal(), null, authorities);
        SecurityContextHolder.getContext().setAuthentication(authentication);
        try {
            chain.doFilter(request, response);
        } finally {
            SecurityContextHolder.clearContext();
        }
    }

    private static void problem(HttpServletResponse response, HttpStatus status, String code, String detail)
            throws IOException {
        response.setStatus(status.value());
        response.setContentType(MediaType.APPLICATION_PROBLEM_JSON_VALUE);
        response.setCharacterEncoding(StandardCharsets.UTF_8.name());
        response.getWriter().write("{\"type\":\"about:blank\",\"title\":\"" + status.getReasonPhrase()
                + "\",\"status\":" + status.value() + ",\"detail\":\"" + detail + "\",\"code\":\"" + code + "\"}");
    }
}
