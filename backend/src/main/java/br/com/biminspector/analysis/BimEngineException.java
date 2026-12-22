package br.com.biminspector.analysis;

/** Falha devolvida pelo BIM Engine ou na comunicação com ele. */
class BimEngineException extends RuntimeException {

    private final String code;
    private final String engineVersion;

    BimEngineException(String code, String message, String engineVersion, Throwable cause) {
        super(message, cause);
        this.code = code;
        this.engineVersion = engineVersion;
    }

    String code() {
        return code;
    }

    String engineVersion() {
        return engineVersion;
    }
}
