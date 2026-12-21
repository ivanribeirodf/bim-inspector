package br.com.biminspector.common;

/** Conflito com o estado atual (por exemplo, código duplicado): vira 409 na API. */
public class ConflictException extends RuntimeException {

    public ConflictException(String message) {
        super(message);
    }
}
