package br.com.biminspector.project;

import br.com.biminspector.common.ConflictException;

public class DuplicateProjectCodeException extends ConflictException {

    public DuplicateProjectCodeException(String code) {
        super("Já existe um projeto com o código " + code);
    }
}
