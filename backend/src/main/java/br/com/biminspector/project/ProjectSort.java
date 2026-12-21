package br.com.biminspector.project;

import java.util.Set;

import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;

import br.com.biminspector.common.BadRequestException;

/**
 * Restringe a ordenação aos campos expostos, para que o cliente não ordene por atributos internos.
 */
final class ProjectSort {

    private static final Set<String> ALLOWED = Set.of("name", "code", "createdAt", "updatedAt");

    private ProjectSort() {
    }

    static Pageable sanitize(Pageable pageable) {
        for (Sort.Order order : pageable.getSort()) {
            if (!ALLOWED.contains(order.getProperty())) {
                throw new BadRequestException("Ordenação inválida: " + order.getProperty()
                        + ". Use name, code, createdAt ou updatedAt.");
            }
        }
        // Desempate estável pelo id, para a paginação não repetir nem pular itens.
        Sort sort = pageable.getSort().and(Sort.by("id"));
        return PageRequest.of(pageable.getPageNumber(), pageable.getPageSize(), sort);
    }
}
