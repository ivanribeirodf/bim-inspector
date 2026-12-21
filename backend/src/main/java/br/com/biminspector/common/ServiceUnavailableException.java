package br.com.biminspector.common;

/** Serviço temporariamente sem capacidade de atender: vira 503 na API. */
public class ServiceUnavailableException extends RuntimeException {

    public ServiceUnavailableException(String message) {
        super(message);
    }
}
