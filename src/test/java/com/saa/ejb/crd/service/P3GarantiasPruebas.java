package com.saa.ejb.crd.service;

import java.time.LocalDate;

/** P3-e1 (K01 la garantia pasa al nuevo y K03 pagare de la reestructuracion). Pruebas puras, sin framework: sale con codigo 1 si falla. */
public class P3GarantiasPruebas {

    private static int pruebas = 0;
    private static int fallos = 0;

    private static void verifica(String nombre, boolean ok) {
        pruebas++;
        if (!ok) {
            fallos++;
        }
        System.out.println((ok ? "  ok: " : "  FALLA: ") + nombre);
    }

    public static void main(String[] args) {
        System.out.println("(a) K03: pagare de la reestructuracion");
        System.clearProperty(ReglaPagareReestructuracion.PROPIEDAD);
        verifica("apagada por defecto", !ReglaPagareReestructuracion.activa());
        for (int a : new int[] { 4, 5, 6, 7, 10, 11, 14, 15 }) {
            verifica("alterno " + a + " es reestructuracion", ReglaPagareReestructuracion.esReestructuracion(a));
        }
        verifica("la novacion (2 y 3) NO es reestructuracion (ya lleva su pagare)", !ReglaPagareReestructuracion.esReestructuracion(2) && !ReglaPagareReestructuracion.esReestructuracion(3));
        verifica("apagada: no aplica a ninguna", !ReglaPagareReestructuracion.aplica(false, 4) && !ReglaPagareReestructuracion.aplica(false, 15));
        verifica("encendida: aplica a la reestructuracion y no a la novacion", ReglaPagareReestructuracion.aplica(true, 6) && !ReglaPagareReestructuracion.aplica(true, 2));
        verifica("las lineas nuevas son 16, 17, 18 y 19 (las 1-15 ya estan en uso)", ReglaPagareReestructuracion.ORDEN_SALE_ORIGINAL == 16 && ReglaPagareReestructuracion.GARANTIA_SALE_ORIGINAL == 17
                && ReglaPagareReestructuracion.ORDEN_ENTRA_NUEVO == 18 && ReglaPagareReestructuracion.GARANTIA_ENTRA_NUEVO == 19);
        verifica("original sin monto entregado: error", ReglaPagareReestructuracion.errorDeMontoOriginal(0.0, 0.01) != null && ReglaPagareReestructuracion.errorDeMontoOriginal(5000.0, 0.01) == null);

        System.out.println("(b) K01: la garantia pasa al nuevo");
        System.clearProperty(ReglaGarantiaSustitucion.PROPIEDAD);
        verifica("apagada por defecto", !ReglaGarantiaSustitucion.activa());
        verifica("solo hipotecario y prendario tienen bien", ReglaGarantiaSustitucion.aplicaALaFamilia("HIPOTECARIO") && ReglaGarantiaSustitucion.aplicaALaFamilia("prendario")
                && !ReglaGarantiaSustitucion.aplicaALaFamilia("QUIROGRAFARIO") && !ReglaGarantiaSustitucion.aplicaALaFamilia(null));
        verifica("valor anterior: el de las lineas de entrega manda", ReglaGarantiaSustitucion.valorAnterior(90000.0, 80000.0, 70000.0) == 90000.0);
        verifica("valor anterior: sin entrega, el avaluo", ReglaGarantiaSustitucion.valorAnterior(0.0, 80000.0, 70000.0) == 80000.0);
        verifica("valor anterior: sin entrega ni avaluo, la suma asegurada", ReglaGarantiaSustitucion.valorAnterior(0.0, null, 70000.0) == 70000.0);
        verifica("valor anterior: nada = 0", ReglaGarantiaSustitucion.valorAnterior(0.0, null, null) == 0.0);
        verifica("valor nuevo: si no viene, se conserva el anterior", ReglaGarantiaSustitucion.valorNuevo(null, 90000.0) == 90000.0 && ReglaGarantiaSustitucion.valorNuevo(0.0, 90000.0) == 90000.0);
        verifica("valor nuevo: el del prestamo nuevo (reavaluo)", ReglaGarantiaSustitucion.valorNuevo(110000.0, 90000.0) == 110000.0);
        verifica("diferencia: aumento 20000", ReglaGarantiaSustitucion.diferencia(90000.0, 110000.0) == 20000.0);
        verifica("diferencia: baja -15000", ReglaGarantiaSustitucion.diferencia(90000.0, 75000.0) == -15000.0);
        verifica("diferencia: igual = 0 (sin asiento)", ReglaGarantiaSustitucion.diferencia(90000.0, 90000.004) == 0.0);
        verifica("aumento: orden de cartera al DEBE (como la entrega); baja: al HABER (como el levantamiento)", ReglaGarantiaSustitucion.ordenCarteraAlDebe(20000.0)
                && !ReglaGarantiaSustitucion.ordenCarteraAlDebe(-15000.0));
        String c = ReglaGarantiaSustitucion.constancia(11L, 22L, 90000.0, 110000.0, "USUARIO1", LocalDate.of(2026, 11, 29));
        verifica("la constancia trae anterior, nuevo, usuario y fecha", c.contains("valorAnterior=90000.0") && c.contains("valorNuevo=110000.0") && c.contains("USUARIO1") && c.contains("2026-11-29"));

        System.out.println();
        System.out.println(pruebas + " verificaciones, " + fallos + " fallos");
        if (fallos > 0) {
            System.exit(1);
        }
    }
}
