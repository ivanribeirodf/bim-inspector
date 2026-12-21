package br.com.biminspector.model;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.nio.charset.StandardCharsets;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

class IfcFileInspectorTest {

    private static String header(String schema) {
        return """
                ISO-10303-21;
                HEADER;
                FILE_DESCRIPTION(('ViewDefinition [CoordinationView]'),'2;1');
                FILE_NAME('a.ifc','2026-12-21T12:00:00',(''),(''),'','','');
                FILE_SCHEMA(('%s'));
                ENDSEC;
                DATA;
                """.formatted(schema);
    }

    private static byte[] bytes(String text) {
        return text.getBytes(StandardCharsets.UTF_8);
    }

    @ParameterizedTest
    @ValueSource(strings = {"IFC2X3", "IFC4", "ifc4", "IFC4X3", "IFC4X3_ADD2", "IFC2X3_TC1"})
    void acceptsSupportedSchemas(String schema) {
        assertThat(IfcFileInspector.inspectHeader(bytes(header(schema)), true))
                .isEqualTo(schema.toUpperCase());
    }

    @Test
    void acceptsBomLeadingCommentsAndSpacing() {
        String text = "\uFEFF  /* exportado */\r\nISO-10303-21;\r\nHEADER ;\r\n"
                + "FILE_DESCRIPTION((''),'2;1');\r\nFILE_NAME('a','',(''),(''),'','','');\r\n"
                + "FILE_SCHEMA ( ( 'IFC4' ) );\r\nENDSEC ;\r\n";
        assertThat(IfcFileInspector.inspectHeader(bytes(text), false)).isEqualTo("IFC4");
    }

    @Test
    void rejectsFilesWithoutTheStepMagic() {
        assertThatThrownBy(() -> IfcFileInspector.inspectHeader(bytes("<?xml version=\"1.0\"?><ifcXML/>"), false))
                .isInstanceOf(InvalidIfcFileException.class)
                .hasMessageContaining("ISO-10303-21");
    }

    @Test
    void rejectsBinaryContent() {
        byte[] zip = {0x50, 0x4B, 0x03, 0x04, 0x00, 0x00};
        assertThatThrownBy(() -> IfcFileInspector.inspectHeader(zip, true))
                .isInstanceOf(InvalidIfcFileException.class)
                .hasMessageContaining("binário");
    }

    @Test
    void rejectsOtherStepSchemas() {
        assertThatThrownBy(() -> IfcFileInspector.inspectHeader(bytes(header("AP214_AUTOMOTIVE_DESIGN")), true))
                .isInstanceOf(InvalidIfcFileException.class)
                .hasMessageContaining("Esquema não suportado");
    }

    @Test
    void rejectsHeaderWithoutSchema() {
        String text = header("IFC4").replace("FILE_SCHEMA(('IFC4'));", "");
        assertThatThrownBy(() -> IfcFileInspector.inspectHeader(bytes(text), true))
                .isInstanceOf(InvalidIfcFileException.class)
                .hasMessageContaining("FILE_SCHEMA");
    }

    @Test
    void rejectsHeaderThatDoesNotEnd() {
        String text = "ISO-10303-21;\nHEADER;\nFILE_DESCRIPTION((''),'2;1');\n";
        assertThatThrownBy(() -> IfcFileInspector.inspectHeader(bytes(text), true))
                .isInstanceOf(InvalidIfcFileException.class)
                .hasMessageContaining("ENDSEC");
    }

    @Test
    void trailerMustCloseTheFile() {
        IfcFileInspector.inspectTrailer(bytes("ENDSEC;\nEND-ISO-10303-21;\n\n"));
        assertThatThrownBy(() -> IfcFileInspector.inspectTrailer(bytes("#99=IFCWALL('abc',")))
                .isInstanceOf(InvalidIfcFileException.class)
                .hasMessageContaining("incompleto");
    }
}
