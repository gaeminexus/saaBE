package com.saa.ejb.crd.service;

import java.time.LocalDate;

/** saa.crd.fallecimiento.congelarPrestamos: pruebas puras de ReglaCongelamientoFallecido (sin framework; sale con 1 si algo falla). */
public class CongelamientoFallecidoPruebas {
    private static int pruebas = 0;
    private static int fallos = 0;

    private static void verifica(String n, boolean ok) {
        pruebas++;
        if (!ok) {
            fallos++;
            System.out.println("FALLA: " + n);
        }
    }

    private static final LocalDate DECESO = LocalDate.of(2026, 10, 15);

    public static void main(String[] args) {
        System.clearProperty(ReglaCongelamientoFallecido.PROPIEDAD);
        verifica("apagada por defecto", !ReglaCongelamientoFallecido.activa());
        verifica("la propiedad se llama saa.crd.fallecimiento.congelarPrestamos", "saa.crd.fallecimiento.congelarPrestamos".equals(ReglaCongelamientoFallecido.PROPIEDAD));
        System.setProperty(ReglaCongelamientoFallecido.PROPIEDAD, "true");
        verifica("encendida", ReglaCongelamientoFallecido.activa());
        System.clearProperty(ReglaCongelamientoFallecido.PROPIEDAD);

        // ---- APAGADA: identico a hoy
        LocalDate corteNov = LocalDate.of(2026, 11, 30);
        verifica("apagada: la mora se calcula a la fecha dada aunque haya congelamiento", ReglaCongelamientoFallecido.fechaEfectiva(false, corteNov, DECESO).equals(corteNov));
        verifica("apagada: el interes de la cuota posterior no se condona", !ReglaCongelamientoFallecido.interesCondonado(false, LocalDate.of(2026, 11, 15), DECESO));
        verifica("apagada: el SQL del corte es el mismo String", ReglaCongelamientoFallecido.sqlCorteEfectivo(false, ":corte").equals(":corte"));
        verifica("apagada: sin condicion extra de interes", ReglaCongelamientoFallecido.sqlInteresCondonadoExtra(false).isEmpty());
        String plvn = " (d.DTPRFCVN > (SELECT 1 FROM DUAL)) ";
        verifica("apagada: la expresion de interes condonado es la MISMA cadena", ReglaCongelamientoFallecido.conInteresCondonadoExtra(plvn, false) == plvn);
        verifica("por defecto (sin propiedad) usa las mismas funciones apagadas", ReglaCongelamientoFallecido.fechaEfectiva(corteNov, DECESO).equals(corteNov)
            && ReglaCongelamientoFallecido.sqlCorteEfectivo(":corte").equals(":corte") && ReglaCongelamientoFallecido.sqlInteresCondonadoExtra().isEmpty());

        // ---- ENCENDIDA: la mora se frena en el deceso
        verifica("encendida: un corte posterior al deceso calcula la mora al deceso", ReglaCongelamientoFallecido.fechaEfectiva(true, corteNov, DECESO).equals(DECESO));
        verifica("encendida: un corte igual al deceso", ReglaCongelamientoFallecido.fechaEfectiva(true, DECESO, DECESO).equals(DECESO));
        verifica("encendida sin fecha de congelamiento (no fallecido): igual que hoy", ReglaCongelamientoFallecido.fechaEfectiva(true, corteNov, null).equals(corteNov));
        verifica("encendida sin fecha dada: nula", ReglaCongelamientoFallecido.fechaEfectiva(true, null, DECESO) == null);
        // ---- CIERRE DE UN MES ANTERIOR AL DECESO, con la propiedad encendida = idéntico
        LocalDate corteSep = LocalDate.of(2026, 9, 30);
        verifica("encendida, cierre de un mes anterior al deceso: la mora al corte es la de siempre", ReglaCongelamientoFallecido.fechaEfectiva(true, corteSep, DECESO).equals(corteSep));
        verifica("encendida, cierre anterior al deceso: ninguna cuota hasta el corte es posterior al deceso (interes igual que hoy)",
            !ReglaCongelamientoFallecido.interesCondonado(true, corteSep, DECESO) && !ReglaCongelamientoFallecido.interesCondonado(true, LocalDate.of(2026, 9, 1), DECESO));
        verifica("encendida: una cuota que vence el dia del deceso conserva su interes", !ReglaCongelamientoFallecido.interesCondonado(true, DECESO, DECESO));

        // ---- ENCENDIDA: el interes de las cuotas posteriores
        verifica("encendida: la cuota que vence despues del deceso no devenga interes", ReglaCongelamientoFallecido.interesCondonado(true, DECESO.plusDays(1), DECESO));
        verifica("encendida: la cuota vencida antes del deceso queda como esta", !ReglaCongelamientoFallecido.interesCondonado(true, DECESO.minusDays(20), DECESO));
        verifica("encendida: sin congelamiento no se condona nada", !ReglaCongelamientoFallecido.interesCondonado(true, corteNov, null));
        verifica("encendida: el SQL de mora usa LEAST con la columna del prestamo", ReglaCongelamientoFallecido.sqlCorteEfectivo(true, ":corte").equals("LEAST(:corte, NVL(p.PRSTFCCG, :corte))"));
        String extra = ReglaCongelamientoFallecido.sqlInteresCondonadoExtra(true);
        verifica("encendida: la condicion extra va con OR, exige la fecha y compara el vencimiento", extra.contains("OR") && extra.contains("p.PRSTFCCG IS NOT NULL") && extra.contains("d.DTPRFCVN > p.PRSTFCCG"));
        String unida = ReglaCongelamientoFallecido.conInteresCondonadoExtra(plvn, true);
        verifica("encendida: la expresion unida conserva la de plazo vencido (rige la fecha mas temprana de las dos)", unida.contains(plvn.trim()) && unida.contains("OR") && unida.trim().startsWith("(") && unida.trim().endsWith(")"));
        verifica("encendida: el corte historico no ve el congelamiento si el deceso es posterior (LEAST(corte, fecha) = corte)",
            ReglaCongelamientoFallecido.fechaEfectiva(true, corteSep, DECESO).equals(corteSep));

        // ---- ALIAS: toda consulta que arma moraBruta()/condonado() (encendida usa p.PRSTFCCG) tiene CRD.PRST con alias p en su FROM/JOIN
        verificaAliasDelCierre();

        // ---- R1: la reanudacion del devengo (PRSTFCRN). Apagada o con PRSTFCRN nula, EXACTAMENTE lo de antes.
        LocalDate fccg = LocalDate.of(2026, 10, 3);
        LocalDate fcrn = LocalDate.of(2026, 12, 3);
        verifica("R1 apagada: la fecha efectiva de la cuota es la de siempre", ReglaCongelamientoFallecido.fechaEfectivaCuota(true, false, LocalDate.of(2027, 1, 3), LocalDate.of(2026, 9, 15), fccg, fcrn)
            .equals(ReglaCongelamientoFallecido.fechaEfectiva(true, LocalDate.of(2027, 1, 3), fccg)));
        verifica("R1 sin PRSTFCRN: la de siempre", ReglaCongelamientoFallecido.fechaEfectivaCuota(true, true, LocalDate.of(2027, 1, 3), LocalDate.of(2026, 9, 15), fccg, null)
            .equals(fccg));
        verifica("R1 apagada: el SQL del corte efectivo es el de siempre", ReglaCongelamientoFallecido.sqlCorteEfectivo(true, false, ":corte").equals("LEAST(:corte, NVL(p.PRSTFCCG, :corte))")
            && ReglaCongelamientoFallecido.sqlCorteEfectivo(false, true, ":corte").equals(":corte"));
        verifica("R1 apagada: el SQL de interes condonado es el de siempre", ReglaCongelamientoFallecido.sqlInteresCondonadoExtra(true, false).equals(ReglaCongelamientoFallecido.sqlInteresCondonadoExtra(true))
            && ReglaCongelamientoFallecido.sqlInteresCondonadoExtra(true, false).equals(" OR (p.PRSTFCCG IS NOT NULL AND d.DTPRFCVN > p.PRSTFCCG) ")
            && ReglaCongelamientoFallecido.conInteresCondonadoExtra("X", true, false).equals(ReglaCongelamientoFallecido.conInteresCondonadoExtra("X", true))
            && ReglaCongelamientoFallecido.conInteresCondonadoExtra("X", false, true).equals("X"));
        verifica("R1 apagada: la fecha de nivel prestamo es la de siempre", ReglaCongelamientoFallecido.fechaEfectivaPrestamo(true, false, LocalDate.of(2027, 1, 3), fccg, fcrn).equals(fccg));
        verifica("R1 la propiedad es propia y apagada", !ReglaCongelamientoFallecido.reanudacionActiva() && "saa.crd.fallecimiento.garanteSaldoVivo".equals(ReglaCongelamientoFallecido.PROPIEDAD_REANUDACION));
        // dias de mora de una cuota = dias entre el vencimiento y el corte menos los del periodo congelado [FCCG, FCRN)
        LocalDate corte = LocalDate.of(2027, 1, 3);
        LocalDate v1 = LocalDate.of(2026, 9, 15);
        long dias1 = java.time.temporal.ChronoUnit.DAYS.between(v1, ReglaCongelamientoFallecido.fechaEfectivaCuota(true, true, corte, v1, fccg, fcrn));
        verifica("R1 cuota vencida antes del deceso: 110 dias menos los 61 congelados = 49", dias1 == 49L);
        LocalDate v2 = LocalDate.of(2026, 11, 15);
        long dias2 = java.time.temporal.ChronoUnit.DAYS.between(v2, ReglaCongelamientoFallecido.fechaEfectivaCuota(true, true, LocalDate.of(2026, 12, 20), v2, fccg, fcrn));
        verifica("R1 cuota que vencio dentro del periodo congelado: cuenta solo desde la reanudacion (17 dias)", dias2 == 17L);
        LocalDate v3 = LocalDate.of(2026, 12, 15);
        verifica("R1 cuota posterior a la reanudacion: todos sus dias", ReglaCongelamientoFallecido.fechaEfectivaCuota(true, true, LocalDate.of(2027, 1, 15), v3, fccg, fcrn).equals(LocalDate.of(2027, 1, 15)));
        verifica("R1 corte dentro del periodo congelado: igual que el congelamiento de siempre",
            ReglaCongelamientoFallecido.fechaEfectivaCuota(true, true, LocalDate.of(2026, 11, 1), v1, fccg, fcrn).equals(fccg));
        verifica("R1 corte antes del deceso: no ve nada", ReglaCongelamientoFallecido.fechaEfectivaCuota(true, true, LocalDate.of(2026, 9, 30), v1, fccg, fcrn).equals(LocalDate.of(2026, 9, 30)));
        verifica("R1 nivel prestamo: desde la reanudacion no se limita, antes si", ReglaCongelamientoFallecido.fechaEfectivaPrestamo(true, true, LocalDate.of(2027, 1, 3), fccg, fcrn).equals(LocalDate.of(2027, 1, 3))
            && ReglaCongelamientoFallecido.fechaEfectivaPrestamo(true, true, LocalDate.of(2026, 11, 1), fccg, fcrn).equals(fccg)
            && ReglaCongelamientoFallecido.fechaEfectivaPrestamo(true, true, fcrn, fccg, fcrn).equals(fcrn));
        // interes: se condona si el vencimiento cae en (FCCG, FCRN]
        verifica("R1 interes: vence dentro del periodo, se condona", ReglaCongelamientoFallecido.interesCondonado(true, true, LocalDate.of(2026, 11, 15), fccg, fcrn));
        verifica("R1 interes: vence el mismo dia de la reanudacion, se condona", ReglaCongelamientoFallecido.interesCondonado(true, true, fcrn, fccg, fcrn));
        verifica("R1 interes: vence despues de la reanudacion, devenga", !ReglaCongelamientoFallecido.interesCondonado(true, true, fcrn.plusDays(1), fccg, fcrn));
        verifica("R1 interes: vencida antes del deceso, como estaba", !ReglaCongelamientoFallecido.interesCondonado(true, true, LocalDate.of(2026, 9, 15), fccg, fcrn));
        verifica("R1 interes sin PRSTFCRN o apagada: la regla de siempre (todo lo posterior al deceso)", ReglaCongelamientoFallecido.interesCondonado(true, true, LocalDate.of(2027, 3, 1), fccg, null)
            && ReglaCongelamientoFallecido.interesCondonado(true, false, LocalDate.of(2027, 3, 1), fccg, fcrn));
        // SQL con reanudacion: usa PRSTFCRN y los alias del cierre
        String ce = ReglaCongelamientoFallecido.sqlCorteEfectivo(true, true, ":corte");
        verifica("R1 SQL del corte efectivo por fila: cae al LEAST de siempre sin PRSTFCRN y usa PRSTFCRN y d.DTPRFCVN con ella", ce.contains("p.PRSTFCRN IS NULL THEN LEAST(:corte, NVL(p.PRSTFCCG, :corte))")
            && ce.contains("GREATEST(TRUNC(d.DTPRFCVN)") && ce.startsWith("(CASE") && ce.endsWith("END)"));
        verifica("R1 SQL de interes con reanudacion: la ventana", ReglaCongelamientoFallecido.sqlInteresCondonadoExtra(true, true).contains("d.DTPRFCVN <= p.PRSTFCRN"));

        System.out.println(pruebas + " verificaciones, " + fallos + " fallos");
        if (fallos > 0) {
            System.exit(1);
        }
    }

    /**
     * Prueba de fuente: con la propiedad encendida moraBruta/condonado/la rama inicioDevengo escriben {@code p.PRSTFCCG}; si una consulta
     * que las usa no tuviera {@code CRD.PRST p} reventaria con ORA-00904. Se parte el DAO en sus metodos y se exige el alias en cada uno.
     */
    private static void verificaAliasDelCierre() {
        java.nio.file.Path fuente = java.nio.file.Paths.get(System.getProperty("user.dir"),
            "src", "main", "java", "com", "saa", "ejb", "crd", "daoImpl", "CierreCarteraDaoServiceImpl.java");
        String texto;
        try {
            texto = new String(java.nio.file.Files.readAllBytes(fuente), java.nio.charset.StandardCharsets.UTF_8);
        } catch (java.io.IOException e) {
            verifica("se pudo leer el DAO del cierre para la prueba de alias (" + fuente + ")", false);
            return;
        }
        // Cada metodo publico del DAO empieza en una linea «public ... (»; el cuerpo llega hasta el siguiente.
        java.util.regex.Matcher m = java.util.regex.Pattern.compile("(?m)^    public [^\\n]*\\(").matcher(texto);
        java.util.List<Integer> inicios = new java.util.ArrayList<Integer>();
        while (m.find()) {
            inicios.add(m.start());
        }
        inicios.add(texto.length());
        int usos = 0;
        for (int i = 0; i + 1 < inicios.size(); i++) {
            String cuerpo = texto.substring(inicios.get(i), inicios.get(i + 1));
            boolean usaHelper = cuerpo.contains("moraBruta(") || cuerpo.contains("condonado(");
            if (!usaHelper) {
                continue;
            }
            usos++;
            String firma = cuerpo.substring(0, Math.min(cuerpo.indexOf('\n') > 0 ? cuerpo.indexOf('\n') : cuerpo.length(), 90)).trim();
            verifica("alias p de CRD.PRST en la consulta que usa moraBruta/condonado: " + firma,
                cuerpo.contains("CRD.PRST p ") || cuerpo.contains("CRD.PRST p\n") || cuerpo.contains("CRD.PRST p\""));
        }
        verifica("la prueba de alias encontro las consultas del cierre (hay al menos 8)", usos >= 8);
        // La rama inicioDevengo de selectMoraPorDevengarAlCorte tambien usa p.PRSTFCCG (por sqlCorteEfectivo): su FROM tiene el alias.
        verifica("la rama inicioDevengo usa sqlCorteEfectivo", texto.contains("sqlCorteEfectivo(\":corte\")") && texto.contains("GREATEST(TRUNC(d.DTPRFCVN), :inicioMora)"));
    }
}
