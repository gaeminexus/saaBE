package com.saa.ejb.tsr.parser;

import java.time.LocalDate;

/**
 * N-9 (b): pruebas sin framework del lector de fechas del importador de extractos (dia/mes/anio, mes/dia/anio con 1 o 2 digitos, serial de
 * Excel) y del mensaje con fila y columna. Correr: {@code sh tools/pruebas/correr-pruebas-n9.sh}.
 */
public class FechasExtractoPruebas {

    private static int fallos = 0;
    private static int pruebas = 0;

    private static void verifica(String nombre, boolean condicion) {
        pruebas++;
        if (!condicion) {
            fallos++;
            System.out.println("  FALLA: " + nombre);
        } else {
            System.out.println("  ok: " + nombre);
        }
    }

    private static LocalDate dmy(String t) {
        return AbstractExcelStatementParser.fechaDeTexto(t, AbstractExcelStatementParser.PARSER_DMY);
    }

    private static LocalDate mdy(String t) {
        return AbstractExcelStatementParser.fechaDeTexto(t, AbstractExcelStatementParser.PARSER_MDY);
    }

    private static ExtractoFormatoException falla(java.util.function.Supplier<LocalDate> s) {
        try {
            s.get();
        } catch (ExtractoFormatoException e) {
            return e;
        }
        return null;
    }

    public static void main(String[] args) {
        System.out.println("(a) dia/mes/anio: acepta 1 o 2 digitos, orden fijo");
        verifica("06/01/2026 es 6 de enero", LocalDate.of(2026, 1, 6).equals(dmy("06/01/2026")));
        verifica("6/1/2026 es 6 de enero (lo que antes reventaba)", LocalDate.of(2026, 1, 6).equals(dmy("6/1/2026")));
        verifica("31/12/2025", LocalDate.of(2025, 12, 31).equals(dmy("31/12/2025")));
        verifica("con espacios ' 6/1/2026 '", LocalDate.of(2026, 1, 6).equals(dmy(" 6/1/2026 ")));
        verifica("03/06/2026 sigue siendo 3 de junio (nunca se infiere el orden)", LocalDate.of(2026, 6, 3).equals(dmy("03/06/2026")));
        verifica("13/01/2026: dia 13 en DMY sirve", LocalDate.of(2026, 1, 13).equals(dmy("13/01/2026")));
        verifica("01/13/2026 en DMY NO sirve (mes 13)", falla(() -> dmy("01/13/2026")) != null);

        System.out.println("(b) mes/dia/anio: acepta 1 o 2 digitos, orden fijo");
        verifica("06/01/2026 es 1 de junio", LocalDate.of(2026, 6, 1).equals(mdy("06/01/2026")));
        verifica("6/1/2026 es 1 de junio", LocalDate.of(2026, 6, 1).equals(mdy("6/1/2026")));
        verifica("12/31/2025", LocalDate.of(2025, 12, 31).equals(mdy("12/31/2025")));
        verifica("31/12/2025 en MDY NO sirve (mes 31)", falla(() -> mdy("31/12/2025")) != null);
        verifica("el mismo texto da fechas distintas segun el orden del banco",
                !dmy("03/06/2026").equals(mdy("03/06/2026")));

        System.out.println("(c) serial de Excel: entero o decimal, solo entre 2000 y 2100");
        LocalDate serial = AbstractExcelStatementParser.fechaDeSerial(45991.0, "45991");
        verifica("45991 es una fecha de 2025: " + serial, serial.getYear() == 2025);
        verifica("'45991' da lo mismo en DMY y en MDY", dmy("45991").equals(mdy("45991")) && dmy("45991").equals(serial));
        verifica("'45991.0' (decimal) da la misma fecha", dmy("45991.0").equals(serial));
        verifica("'45991.75' (con hora) da la misma fecha", dmy("45991.75").equals(serial));
        verifica("esSerialTexto: '45991' y '45991.0' si; '6/1/2026', '-5' y '1,5' no",
                AbstractExcelStatementParser.esSerialTexto("45991") && AbstractExcelStatementParser.esSerialTexto("45991.0")
                && !AbstractExcelStatementParser.esSerialTexto("6/1/2026") && !AbstractExcelStatementParser.esSerialTexto("-5")
                && !AbstractExcelStatementParser.esSerialTexto("1,5"));
        verifica("serial 36526 (2000-01-01) es el limite inferior valido", LocalDate.of(2000, 1, 1).equals(dmy("36526")));
        verifica("serial 36525 (1999-12-31): fuera de rango", falla(() -> dmy("36525")) != null);
        verifica("'2026' suelto NO se lee como serial (daria 1905): excepcion", falla(() -> dmy("2026")) != null);
        verifica("'45991' si es una fecha", dmy("45991") != null && dmy("45991").getYear() == 2025);
        verifica("serial 0 (1899): fuera de rango", falla(() -> dmy("0")) != null);
        verifica("serial 20260106 (yyyyMMdd como numero): fuera de rango", falla(() -> dmy("20260106")) != null);
        verifica("serial 99999999: fuera de rango", falla(() -> dmy("99999999")) != null);
        verifica("serial 73415 (2100-12-31) es el limite superior valido", LocalDate.of(2100, 12, 31).equals(dmy("73415")));
        verifica("serial 73416 (2101-01-01): fuera de rango", falla(() -> dmy("73416")) != null);
        verifica("serial 80000 (anio 2119): fuera de rango", falla(() -> dmy("80000")) != null);
        verifica("serial 73050 (anio 2099 o 2100) valido", dmy("73050").getYear() == 2099 || dmy("73050").getYear() == 2100);
        ExtractoFormatoException dosMil = falla(() -> dmy("2026"));
        verifica("el error de '2026' puede llevar fila y columna", dosMil != null && dosMil.conUbicacion(9L, "D").getMessage().startsWith("EXTRACTO_FORMATO_INVALIDO: fila 9, columna D: "));

        System.out.println("(d) vacio, nulo y basura");
        verifica("nulo da null", dmy(null) == null);
        verifica("vacio da null", dmy("") == null);
        verifica("en blanco da null", dmy("   ") == null);
        ExtractoFormatoException basura = falla(() -> dmy("hola mundo"));
        verifica("texto basura lanza ExtractoFormatoException", basura != null);
        verifica("el valor del error es el texto", basura != null && "hola mundo".equals(basura.getValor()));
        verifica("sin ubicacion todavia: fila y columna nulas", basura != null && basura.getFila() == null && basura.getColumna() == null);

        System.out.println("(e) mensaje con fila y columna");
        ExtractoFormatoException ub = basura.conUbicacion(14L, "C");
        verifica("conUbicacion pone fila 14 y columna C", ub.getFila() == 14L && "C".equals(ub.getColumna()));
        verifica("el mensaje empieza con EXTRACTO_FORMATO_INVALIDO: fila 14, columna C", ub.getMessage().startsWith("EXTRACTO_FORMATO_INVALIDO: fila 14, columna C: "));
        verifica("el mensaje trae el valor entre comillas", ub.getMessage().endsWith("(valor: 'hola mundo')"));
        ExtractoFormatoException primera = basura.conUbicacion(null, "B").conUbicacion(20L, "Z");
        verifica("completar dos veces no pisa lo que ya estaba (columna B se queda, fila 20 se agrega)",
                primera.getFila() == 20L && "B".equals(primera.getColumna()));
        verifica("sin ubicacion el mensaje dice '?'", basura.getMessage().startsWith("EXTRACTO_FORMATO_INVALIDO: fila ?, columna ?: "));
        verifica("letra de columna: 0 es A, 2 es C, 26 es AA",
                "A".equals(AbstractExcelStatementParser.letraColumna(0)) && "C".equals(AbstractExcelStatementParser.letraColumna(2))
                && "AA".equals(AbstractExcelStatementParser.letraColumna(26)));
        verifica("es una IncomeException: los REST ya la responden 400", ub instanceof com.saa.basico.util.IncomeException);

        System.out.println("(f) lo que se imprime no cambia: los formatos de ESCRIBIR siguen con dos digitos");
        verifica("FORMATO_DMY imprime 06/01/2026", "06/01/2026".equals(AbstractExcelStatementParser.FORMATO_DMY.format(LocalDate.of(2026, 1, 6))));
        verifica("FORMATO_MDY imprime 01/06/2026", "01/06/2026".equals(AbstractExcelStatementParser.FORMATO_MDY.format(LocalDate.of(2026, 1, 6))));

        System.out.println();
        System.out.println("Pruebas: " + pruebas + ", fallos: " + fallos);
        if (fallos > 0) {
            System.exit(1);
        }
    }
}
