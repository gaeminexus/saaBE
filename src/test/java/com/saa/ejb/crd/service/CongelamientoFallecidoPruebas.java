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

        System.out.println(pruebas + " verificaciones, " + fallos + " fallos");
        if (fallos > 0) {
            System.exit(1);
        }
    }
}
