package br.com.biminspector.model;

import br.com.biminspector.common.BadRequestException;

/** O arquivo enviado não é um IFC aceito (extensão, tamanho ou conteúdo). */
public class InvalidIfcFileException extends BadRequestException {

    public InvalidIfcFileException(String message) {
        super(message);
    }
}
