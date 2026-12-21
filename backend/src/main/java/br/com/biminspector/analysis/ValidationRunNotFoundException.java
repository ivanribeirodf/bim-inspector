package br.com.biminspector.analysis;

import java.util.UUID;

import br.com.biminspector.common.ResourceNotFoundException;

public class ValidationRunNotFoundException extends ResourceNotFoundException {

    public ValidationRunNotFoundException(UUID id) {
        super("Análise " + id + " não encontrada");
    }
}
