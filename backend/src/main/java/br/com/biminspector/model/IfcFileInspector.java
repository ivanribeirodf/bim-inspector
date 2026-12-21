package br.com.biminspector.model;

import java.nio.charset.StandardCharsets;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Confere se o conteúdo é um arquivo IFC em STEP físico (ISO 10303-21), sem confiar na extensão.
 * Lê só o começo do arquivo (cabeçalho) e o fim (marcador de término); a validação completa do
 * modelo fica para o BIM Engine.
 */
final class IfcFileInspector {

    /** Bytes lidos do fim do arquivo para procurar o marcador de término. */
    static final int TAIL_SIZE = 1024;

    private static final String MAGIC = "ISO-10303-21;";
    private static final String TRAILER = "END-ISO-10303-21;";
    private static final Pattern COMMENT = Pattern.compile("/\\*.*?\\*/", Pattern.DOTALL);
    private static final Pattern HEADER_START = Pattern.compile("^\\s*HEADER\\s*;");
    private static final Pattern END_SECTION = Pattern.compile("ENDSEC\\s*;");
    private static final Pattern FILE_SCHEMA = Pattern.compile(
            "FILE_SCHEMA\\s*\\(\\s*\\(\\s*'([^']*)'", Pattern.CASE_INSENSITIVE);
    /** IFC2X3, IFC4, IFC4X1 a IFC4X3 e variantes como IFC2X3_TC1 ou IFC4X3_ADD2. */
    private static final Pattern IFC_SCHEMA = Pattern.compile("IFC(2X3|4|4X[1-3])(_[A-Z0-9]+)*");

    private IfcFileInspector() {
    }

    /**
     * Valida o começo do arquivo e devolve o esquema IFC declarado.
     *
     * @param head primeiros bytes do arquivo
     * @param truncated se o arquivo continua além de {@code head}
     */
    static String inspectHeader(byte[] head, boolean truncated) {
        int offset = startsWithUtf8Bom(head) ? 3 : 0;
        for (int i = offset; i < head.length; i++) {
            int b = head[i] & 0xFF;
            if (b < 0x20 && b != '\t' && b != '\n' && b != '\r') {
                throw new InvalidIfcFileException("O arquivo tem conteúdo binário e não é um IFC em texto (STEP)");
            }
        }
        String text = new String(head, offset, head.length - offset, StandardCharsets.ISO_8859_1);
        text = COMMENT.matcher(text).replaceAll(" ").stripLeading();

        if (!text.startsWith(MAGIC)) {
            throw new InvalidIfcFileException(
                    "O arquivo não começa com ISO-10303-21; e não é um IFC em formato STEP");
        }
        String afterMagic = text.substring(MAGIC.length());
        Matcher headerStart = HEADER_START.matcher(afterMagic);
        if (!headerStart.find()) {
            throw new InvalidIfcFileException("Seção HEADER não encontrada no início do arquivo");
        }
        Matcher end = END_SECTION.matcher(afterMagic);
        if (!end.find(headerStart.end())) {
            throw new InvalidIfcFileException(truncated
                    ? "O cabeçalho do IFC é grande demais ou não termina com ENDSEC;"
                    : "O cabeçalho do IFC está incompleto (falta ENDSEC;)");
        }
        String header = afterMagic.substring(headerStart.end(), end.start());
        String upper = header.toUpperCase(Locale.ROOT);
        if (!upper.contains("FILE_DESCRIPTION") || !upper.contains("FILE_NAME")) {
            throw new InvalidIfcFileException("O cabeçalho do IFC não tem FILE_DESCRIPTION e FILE_NAME");
        }
        Matcher schema = FILE_SCHEMA.matcher(header);
        if (!schema.find()) {
            throw new InvalidIfcFileException("O cabeçalho do IFC não declara FILE_SCHEMA");
        }
        String declared = schema.group(1).strip().toUpperCase(Locale.ROOT);
        if (!IFC_SCHEMA.matcher(declared).matches()) {
            throw new InvalidIfcFileException("Esquema não suportado: " + truncate(declared)
                    + ". Use IFC2X3, IFC4 ou IFC4X3.");
        }
        return declared;
    }

    /** Confere o marcador de término, que falta em arquivos cortados no meio. */
    static void inspectTrailer(byte[] tail) {
        String text = COMMENT.matcher(new String(tail, StandardCharsets.ISO_8859_1)).replaceAll(" ").strip();
        if (!text.endsWith(TRAILER)) {
            throw new InvalidIfcFileException("O arquivo não termina com END-ISO-10303-21; e parece incompleto");
        }
    }

    private static boolean startsWithUtf8Bom(byte[] bytes) {
        return bytes.length >= 3 && (bytes[0] & 0xFF) == 0xEF && (bytes[1] & 0xFF) == 0xBB
                && (bytes[2] & 0xFF) == 0xBF;
    }

    private static String truncate(String value) {
        return value.length() > 30 ? value.substring(0, 30) + "…" : value;
    }
}
