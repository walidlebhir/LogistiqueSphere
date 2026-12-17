package org.saas.logisphere.shared.web;

import org.springframework.data.domain.Page;

import java.util.List;
import java.util.function.Function;

/**
 * Page de résultats renvoyée par les listes paginées ({@code ?page=0&size=20}).
 * Format JSON stable et documenté, au lieu de sérialiser directement {@link Page} (format interne de Spring Data).
 *
 * @param content       éléments de la page
 * @param page          numéro de page (à partir de 0)
 * @param size          taille demandée
 * @param totalElements nombre total d'éléments
 * @param totalPages    nombre total de pages
 */
public record PageResponse<T>(List<T> content, int page, int size, long totalElements, int totalPages) {

    /** Taille maximale d'une page (api-contract : listes bornées). */
    public static final int MAX_SIZE = 100;

    public static <E, T> PageResponse<T> of(Page<E> page, Function<E, T> mapper) {
        return new PageResponse<>(page.getContent().stream().map(mapper).toList(), page.getNumber(), page.getSize(),
                page.getTotalElements(), page.getTotalPages());
    }

    /** Borne la taille demandée par le client entre 1 et {@link #MAX_SIZE}. */
    public static int clampSize(int size) {
        return Math.max(1, Math.min(size, MAX_SIZE));
    }
}
