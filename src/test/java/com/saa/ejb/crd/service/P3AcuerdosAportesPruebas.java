package com.saa.ejb.crd.service;

import com.saa.rubros.CrdLineaAsiento;

/** P3-e1 (E04, D15 a y K02). Pruebas puras, sin framework: sale con codigo 1 si falla. */
public class P3AcuerdosAportesPruebas {

    private static int pruebas = 0;
    private static int fallos = 0;

    private static void verifica(String nombre, boolean ok) {
        pruebas++;
        if (!ok) {
            fallos++;
        }
        System.out.println((ok ? "  ok: " : "  FALLA: ") + nombre);
    }

    private static boolean es(Integer a, int b) {
        return a != null && a.intValue() == b;
    }

    public static void main(String[] args) {
        System.out.println("(a) E04: un solo mapa de tipo de aporte para el cruce");
        verifica("11 cesantia -> 50", es(CrdLineaAsiento.aux1ParaTipoAporteCruce(11L), 50));
        verifica("9 jubilacion -> 51", es(CrdLineaAsiento.aux1ParaTipoAporteCruce(9L), 51));
        verifica("2 adicional -> 52", es(CrdLineaAsiento.aux1ParaTipoAporteCruce(2L), 52));
        verifica("23 pension complementaria -> 53", es(CrdLineaAsiento.aux1ParaTipoAporteCruce(23L), 53));
        verifica("22 y 21 retiro voluntario -> 54 y 55", es(CrdLineaAsiento.aux1ParaTipoAporteCruce(22L), 54) && es(CrdLineaAsiento.aux1ParaTipoAporteCruce(21L), 55));
        verifica("12 rendimiento cesantia -> 56 (el que faltaba en el cruce)", es(CrdLineaAsiento.aux1ParaTipoAporteCruce(12L), 56));
        verifica("24 rendimiento jubilacion -> 57", es(CrdLineaAsiento.aux1ParaTipoAporteCruce(24L), 57));
        verifica("13 y 14 patronales -> 58 y 59 (los del cruce)", es(CrdLineaAsiento.aux1ParaTipoAporteCruce(13L), 58) && es(CrdLineaAsiento.aux1ParaTipoAporteCruce(14L), 59));
        verifica("tipo sin linea o nulo -> null", CrdLineaAsiento.aux1ParaTipoAporteCruce(99L) == null && CrdLineaAsiento.aux1ParaTipoAporteCruce(null) == null);
        verifica("el mapa de Petro NO cambia (13 y 14 siguen sin linea en Petro)", CrdLineaAsiento.aux1ParaTipoAporte(13L) == null && CrdLineaAsiento.aux1ParaTipoAporte(14L) == null
                && es(CrdLineaAsiento.aux1ParaTipoAporte(12L), 56));
        System.clearProperty(MapaTipoAporteCruce.PROPIEDAD);
        verifica("saa.aportes.cruceMapaUnico apagada por defecto", !MapaTipoAporteCruce.activa());
        System.setProperty(MapaTipoAporteCruce.PROPIEDAD, "true");
        verifica("encendida con true", MapaTipoAporteCruce.activa());
        System.clearProperty(MapaTipoAporteCruce.PROPIEDAD);

        System.out.println("(b) D15 (a): acuerdo sobre prestamo VIGENTE");
        System.clearProperty(ReglaAcuerdoVigentes.PROPIEDAD);
        verifica("apagada por defecto", !ReglaAcuerdoVigentes.activa());
        verifica("apagada: un VIGENTE (2) NO se admite", !ReglaAcuerdoVigentes.esVigenteAdmitido(2L, false));
        verifica("encendida: un VIGENTE (2) si", ReglaAcuerdoVigentes.esVigenteAdmitido(2L, true));
        verifica("encendida: EN_MORA (11) y DE_PLAZO_VENCIDO (8) siguen por la regla de siempre (no son «vigente admitido»)",
                !ReglaAcuerdoVigentes.esVigenteAdmitido(11L, true) && !ReglaAcuerdoVigentes.esVigenteAdmitido(8L, true));
        verifica("encendida: otros estados (cancelado 3, nulo) no se admiten", !ReglaAcuerdoVigentes.esVigenteAdmitido(3L, true) && !ReglaAcuerdoVigentes.esVigenteAdmitido(null, true));
        verifica("sin motivo: error MOTIVO_REQUERIDO", ReglaAcuerdoVigentes.errorDeMotivo(null) != null && ReglaAcuerdoVigentes.errorDeMotivo("   ").startsWith("MOTIVO_REQUERIDO"));
        verifica("motivo corto (< 10): error", ReglaAcuerdoVigentes.errorDeMotivo("corto") != null);
        verifica("motivo de 10 o mas: sin error", ReglaAcuerdoVigentes.errorDeMotivo("acuerdo aprobado por credito") == null);
        String marcada = ReglaAcuerdoVigentes.observacionMarcada("acuerdo aprobado por credito");
        verifica("la observacion queda marcada una sola vez", marcada.startsWith(ReglaAcuerdoVigentes.MARCA) && ReglaAcuerdoVigentes.observacionMarcada(marcada).equals(marcada));

        System.out.println("(c) K02: avaluo del hipotecario");
        System.clearProperty(ReglaAvaluoHipotecario.PROPIEDAD);
        verifica("apagada por defecto", !ReglaAvaluoHipotecario.activa());
        verifica("apagada: sin avaluo no se rechaza (como hoy)", ReglaAvaluoHipotecario.errorAlAprobar("HIPOTECARIO", null, false) == null);
        verifica("encendida: hipotecario sin avaluo se rechaza", ReglaAvaluoHipotecario.errorAlAprobar("HIPOTECARIO", null, true).startsWith("AVALUO_REQUERIDO"));
        verifica("encendida: avaluo 0 se rechaza", ReglaAvaluoHipotecario.errorAlAprobar("hipotecario", 0.0, true) != null);
        verifica("encendida: avaluo > 0 pasa", ReglaAvaluoHipotecario.errorAlAprobar("HIPOTECARIO", 85000.0, true) == null);
        verifica("encendida: quirografario y prendario no exigen avaluo", ReglaAvaluoHipotecario.errorAlAprobar("QUIROGRAFARIO", null, true) == null
                && ReglaAvaluoHipotecario.errorAlAprobar("PRENDARIO", null, true) == null);
        verifica("encendida: un guardado sin avaluo conserva el guardado", ReglaAvaluoHipotecario.aGuardar(null, 70000.0, true) == 70000.0);
        verifica("encendida: el avaluo del cuerpo gana", ReglaAvaluoHipotecario.aGuardar(90000.0, 70000.0, true) == 90000.0);
        verifica("apagada: un cuerpo sin avaluo lo deja nulo (como hoy)", ReglaAvaluoHipotecario.aGuardar(null, 70000.0, false) == null);

        System.out.println();
        System.out.println(pruebas + " verificaciones, " + fallos + " fallos");
        if (fallos > 0) {
            System.exit(1);
        }
    }
}
