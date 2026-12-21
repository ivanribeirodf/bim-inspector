package br.com.biminspector.storage;

/** Falha ao falar com o armazenamento de objetos: vira 503 na API. */
public class StorageException extends RuntimeException {

    public StorageException(String message, Throwable cause) {
        super(message, cause);
    }
}
