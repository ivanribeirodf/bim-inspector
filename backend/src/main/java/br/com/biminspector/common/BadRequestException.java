package br.com.biminspector.common;

/** Requisição inválida que não passa pelo Bean Validation: vira 400 na API. */
public class BadRequestException extends RuntimeException {

    public BadRequestException(String message) {
        super(message);
    }
}
