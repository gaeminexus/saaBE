package com.saa.ejb.asoprep.serviceImpl;

import java.nio.ByteBuffer;
import java.nio.charset.CharacterCodingException;
import java.nio.charset.CodingErrorAction;
import java.nio.charset.StandardCharsets;

/**
 * Tildes (28-nov-2026): de los bytes de un archivo de Petro al texto, DETECTANDO la codificación. Los archivos de siempre vienen en ISO-8859-1
 * (la Ñ es el byte 0xD1) y así se leen idénticos; si Petro manda un mes en UTF-8, la Ñ (0xC3 0x91) se lee bien en vez de grabarse como «Ã‘».
 * Clase pura (sin base): la usa {@code CargaArchivoPetroServiceImpl} desde sus dos lectores de texto y se prueba sin framework.
 *
 * <p>Orden: (1) BOM UTF-8 (EF BB BF) → UTF-8 sin el BOM; (2) UTF-8 ESTRICTO (un byte inválido no se reemplaza, se informa); si es válido,
 * UTF-8; (3) si no, ISO-8859-1 (que no falla nunca), como hasta hoy. Un archivo solo ASCII es UTF-8 válido y sale igual por cualquiera.</p>
 */
public final class DecodificadorTextoPetro {

    public static final String UTF8_CON_BOM = "UTF-8 con BOM";
    public static final String UTF8 = "UTF-8";
    public static final String ISO_8859_1 = "ISO-8859-1";

    /** El texto y la codificación con la que se leyó. */
    public static final class Resultado {
        private final String texto;
        private final String codificacion;

        Resultado(String texto, String codificacion) {
            this.texto = texto;
            this.codificacion = codificacion;
        }

        public String getTexto() { return texto; }
        public String getCodificacion() { return codificacion; }
    }

    private DecodificadorTextoPetro() {
    }

    /** {@code true} si los bytes empiezan con el BOM de UTF-8. */
    static boolean tieneBomUtf8(byte[] b) {
        return b != null && b.length >= 3 && (b[0] & 0xFF) == 0xEF && (b[1] & 0xFF) == 0xBB && (b[2] & 0xFF) == 0xBF;
    }

    /** Decodifica los bytes: BOM UTF-8, UTF-8 estricto o ISO-8859-1 (ver la clase). Bytes nulos se tratan como un archivo vacío. */
    public static Resultado decodificar(byte[] bytes) {
        if (bytes == null || bytes.length == 0) {
            return new Resultado("", UTF8);
        }
        if (tieneBomUtf8(bytes)) {
            return new Resultado(new String(bytes, 3, bytes.length - 3, StandardCharsets.UTF_8), UTF8_CON_BOM);
        }
        try {
            String texto = StandardCharsets.UTF_8.newDecoder()
                    .onMalformedInput(CodingErrorAction.REPORT)
                    .onUnmappableCharacter(CodingErrorAction.REPORT)
                    .decode(ByteBuffer.wrap(bytes)).toString();
            return new Resultado(texto, UTF8);
        } catch (CharacterCodingException e) {
            return new Resultado(new String(bytes, StandardCharsets.ISO_8859_1), ISO_8859_1);
        }
    }
}
