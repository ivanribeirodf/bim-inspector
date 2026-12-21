package br.com.biminspector.common;

/** Recurso inexistente: vira 404 na API. */
public class ResourceNotFoundException extends RuntimeException {

    public ResourceNotFoundException(String message) {
        super(message);
    }
}
