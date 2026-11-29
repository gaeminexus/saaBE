package com.saa.ejb.crd.service;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;

/** saa.crd.accionFallecimiento / saa.crd.sepelioUnico: pruebas puras de ReglaFallecimiento (sin framework; sale con 1 si algo falla). */
public class FallecimientoPruebas {
    private static int pruebas = 0;
    private static int fallos = 0;

    private static void verifica(String n, boolean ok) {
        pruebas++;
        if (!ok) {
            fallos++;
            System.out.println("FALLA: " + n);
        }
    }

    private static final LocalDate HOY = LocalDate.of(2026, 11, 29);

    private static String registro(long estado, LocalDate deceso, boolean acta) {
        return ReglaFallecimiento.errorDeRegistro(estado, deceso, HOY, acta);
    }

    public static void main(String[] args) {
        System.clearProperty(ReglaFallecimiento.PROPIEDAD);
        System.clearProperty(ReglaFallecimiento.PROPIEDAD_SEPELIO_UNICO);
        verifica("accionFallecimiento apagada por defecto", !ReglaFallecimiento.activa());
        verifica("apagada: ACCION_NO_HABILITADA", ReglaFallecimiento.errorSiApagada().startsWith("ACCION_NO_HABILITADA"));
        verifica("sepelioUnico apagada por defecto", !ReglaFallecimiento.sepelioUnicoActivo());
        System.setProperty(ReglaFallecimiento.PROPIEDAD, "true");
        System.setProperty(ReglaFallecimiento.PROPIEDAD_SEPELIO_UNICO, "true");
        verifica("accionFallecimiento encendida", ReglaFallecimiento.activa() && ReglaFallecimiento.errorSiApagada() == null);
        verifica("sepelioUnico encendida", ReglaFallecimiento.sepelioUnicoActivo());
        System.clearProperty(ReglaFallecimiento.PROPIEDAD);
        System.clearProperty(ReglaFallecimiento.PROPIEDAD_SEPELIO_UNICO);
        verifica("los nombres de las propiedades", "saa.crd.accionFallecimiento".equals(ReglaFallecimiento.PROPIEDAD)
            && "saa.crd.sepelioUnico".equals(ReglaFallecimiento.PROPIEDAD_SEPELIO_UNICO));

        // ---- origenes: 1, 2, 4, 6, 7, 8 y 9 si; 3 y 5 no
        for (long e : new long[] { 1, 2, 4, 6, 7, 8, 9 }) {
            verifica("desde " + e + " se registra el fallecimiento", registro(e, HOY, true) == null);
        }
        verifica("ya fallecido (5): YA_FALLECIDO", registro(5, HOY, true).startsWith("YA_FALLECIDO"));
        verifica("jubilado complementario (3): ESTADO_NO_PERMITE", registro(3, HOY, true).startsWith("ESTADO_NO_PERMITE"));
        // ---- fecha y acta
        verifica("sin fecha del deceso: FECHA_INVALIDA", registro(1, null, true).startsWith("FECHA_INVALIDA"));
        verifica("fecha del deceso futura: FECHA_INVALIDA", registro(1, HOY.plusDays(1), true).startsWith("FECHA_INVALIDA"));
        verifica("deceso de hoy: pasa", registro(1, HOY, true) == null);
        verifica("deceso anterior: pasa", registro(1, HOY.minusMonths(2), true) == null);
        verifica("sin acta: DOCUMENTO_OBLIGATORIO", registro(1, HOY, false).startsWith("DOCUMENTO_OBLIGATORIO"));
        verifica("los tipos de adjunto se llaman como los crea la semilla 432",
            "ACTA DE DEFUNCION".equals(ReglaFallecimiento.ADJUNTO_ACTA_DEFUNCION) && "DECISION DE CONDONACION".equals(ReglaFallecimiento.ADJUNTO_DECISION_CONDONACION));

        // ---- sepelio unico
        verifica("sepelio: propiedad apagada, ya hay uno: se permite (como hoy)", ReglaFallecimiento.errorDeSepelioUnico(false, 1) == null);
        verifica("sepelio: encendida, no hay ninguno: se permite", ReglaFallecimiento.errorDeSepelioUnico(true, 0) == null);
        verifica("sepelio: encendida y ya hay uno vigente: SEPELIO_YA_REGISTRADO", ReglaFallecimiento.errorDeSepelioUnico(true, 1).startsWith("SEPELIO_YA_REGISTRADO"));
        verifica("sepelio: el mensaje manda anular la anterior si fue un error", ReglaFallecimiento.errorDeSepelioUnico(true, 1).contains("Anule"));

        // ---- control de cierre de la devolucion
        verifica("rendimientos retenidos: no cuentan", ReglaFallecimiento.esRendimiento(12L) && ReglaFallecimiento.esRendimiento(24L)
            && !ReglaFallecimiento.esRendimiento(11L) && !ReglaFallecimiento.esRendimiento(null));
        List<double[]> sinSaldo = new ArrayList<double[]>();
        sinSaldo.add(new double[] { 11, 0.0 });
        sinSaldo.add(new double[] { 9, 0.004 });
        sinSaldo.add(new double[] { 12, 350.0 });
        sinSaldo.add(new double[] { 24, 80.0 });
        verifica("solo quedan rendimientos y centavos: sin aviso", ReglaFallecimiento.saldoSinDevolver(sinSaldo, 0.01) == null);
        List<double[]> conSaldo = new ArrayList<double[]>(sinSaldo);
        conSaldo.add(new double[] { 27, 1000.0 });
        String aviso = ReglaFallecimiento.saldoSinDevolver(conSaldo, 0.01);
        verifica("queda el valor por entregar (27): avisa con el tipo y el valor", aviso != null && aviso.contains("tipo 27") && aviso.contains("1000.00"));
        List<double[]> cesantia = new ArrayList<double[]>();
        cesantia.add(new double[] { 11, 25.5 });
        verifica("queda cesantia: avisa", ReglaFallecimiento.saldoSinDevolver(cesantia, 0.01).contains("tipo 11"));
        verifica("sin saldos: sin aviso", ReglaFallecimiento.saldoSinDevolver(null, 0.01) == null);
        verifica("los tipos de aporte del diseno", ReglaFallecimiento.TIPO_APORTE_VALOR_POR_ENTREGAR == 27L && ReglaFallecimiento.TIPO_APORTE_CESANTIA == 11L
            && ReglaFallecimiento.TIPO_APORTE_JUBILACION == 9L);

        System.out.println(pruebas + " verificaciones, " + fallos + " fallos");
        if (fallos > 0) {
            System.exit(1);
        }
    }
}
