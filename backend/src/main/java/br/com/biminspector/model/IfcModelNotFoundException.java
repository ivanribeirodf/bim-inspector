package br.com.biminspector.model;

import java.util.UUID;

import br.com.biminspector.common.ResourceNotFoundException;

public class IfcModelNotFoundException extends ResourceNotFoundException {

    public IfcModelNotFoundException(UUID id) {
        super("Modelo " + id + " não encontrado");
    }
}
