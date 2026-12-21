package br.com.biminspector.project;

import java.util.UUID;

import br.com.biminspector.common.ResourceNotFoundException;

public class ProjectNotFoundException extends ResourceNotFoundException {

    public ProjectNotFoundException(UUID id) {
        super("Projeto " + id + " não encontrado");
    }
}
