package br.com.biminspector.analysis;

/** Situação de uma execução de análise. */
public enum ValidationRunStatus {
    /** Registrada e aguardando vaga no executor. */
    PENDING,
    /** Em processamento no BIM Engine. */
    RUNNING,
    /** Concluída, com os metadados do modelo. */
    SUCCEEDED,
    /** Terminou com erro; ver errorCode e errorMessage. */
    FAILED;

    public boolean isOpen() {
        return this == PENDING || this == RUNNING;
    }
}
