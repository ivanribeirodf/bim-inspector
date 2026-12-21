package br.com.biminspector.common;

/** Corpo da requisição acima do limite aceito: vira 413 na API. */
public class PayloadTooLargeException extends RuntimeException {

    public PayloadTooLargeException(String message) {
        super(message);
    }
}
