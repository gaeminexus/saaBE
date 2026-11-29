package com.saa.ejb.crd.service;

/** P3-e1 D18: pruebas puras de ReglaDescuentoIndebidoPetro (sin framework; sale con 1 si algo falla). */
public class P3D18Pruebas {
    private static int pruebas = 0;
    private static int fallos = 0;

    private static void verifica(String n, boolean ok) {
        pruebas++;
        if (!ok) {
            fallos++;
            System.out.println("FALLA: " + n);
        }
    }

    public static void main(String[] args) {
        System.clearProperty(ReglaDescuentoIndebidoPetro.PROPIEDAD);
        verifica("apagada por defecto", !ReglaDescuentoIndebidoPetro.activa());
        verifica("apagada: la marca se rechaza", ReglaDescuentoIndebidoPetro.errorDeMarca("PAGO_DE_MAS", 10.0, 10.0, "m", "u", false) != null);
        System.setProperty(ReglaDescuentoIndebidoPetro.PROPIEDAD, "true");
        verifica("encendida", ReglaDescuentoIndebidoPetro.activa());
        verifica("marca valida", ReglaDescuentoIndebidoPetro.errorDeMarca("DESCUENTO_INDEBIDO", 10.0, 10.0, "motivo", "usr", false) == null);
        verifica("destino invalido", ReglaDescuentoIndebidoPetro.errorDeMarca("OTRO", 10.0, 10.0, "m", "u", false) != null);
        verifica("sin motivo", ReglaDescuentoIndebidoPetro.errorDeMarca("PAGO_DE_MAS", 10.0, 10.0, " ", "u", false) != null);
        verifica("sin usuario", ReglaDescuentoIndebidoPetro.errorDeMarca("PAGO_DE_MAS", 10.0, 10.0, "m", null, false) != null);
        verifica("valor mayor a lo descontado", ReglaDescuentoIndebidoPetro.errorDeMarca("PAGO_DE_MAS", 11.0, 10.0, "m", "u", false) != null);
        verifica("valor cero", ReglaDescuentoIndebidoPetro.errorDeMarca("PAGO_DE_MAS", 0.0, 10.0, "m", "u", false) != null);
        verifica("ya marcada no se remarca", ReglaDescuentoIndebidoPetro.errorDeMarca("PAGO_DE_MAS", 10.0, 10.0, "m", "u", true) != null);
        System.clearProperty(ReglaDescuentoIndebidoPetro.PROPIEDAD);

        verifica("AH es aporte, puente aux1 3", ReglaDescuentoIndebidoPetro.esAporte("AH") && ReglaDescuentoIndebidoPetro.esAporte(" ah ") && ReglaDescuentoIndebidoPetro.lineaPuente("AH") == 3);
        verifica("otro producto es cuota, puente aux1 4", !ReglaDescuentoIndebidoPetro.esAporte("PH") && ReglaDescuentoIndebidoPetro.lineaPuente("PH") == 4 && ReglaDescuentoIndebidoPetro.lineaPuente(null) == 4);
        verifica("lineas de destino 62 y 63", ReglaDescuentoIndebidoPetro.lineaDestino("DESCUENTO_INDEBIDO") == 62 && ReglaDescuentoIndebidoPetro.lineaDestino("PAGO_DE_MAS") == 63);
        verifica("indebido: puente al DEBE; pago de mas: puente al HABER", ReglaDescuentoIndebidoPetro.puenteAlDebe("DESCUENTO_INDEBIDO") && !ReglaDescuentoIndebidoPetro.puenteAlDebe("PAGO_DE_MAS"));
        verifica("candidata: sin prestamo y descontada", ReglaDescuentoIndebidoPetro.esCandidata(false, 0L, 0L, 50.0));
        verifica("candidata: con prestamo y novedad", ReglaDescuentoIndebidoPetro.esCandidata(true, 3L, 0L, 50.0));
        verifica("no candidata: con prestamo y sin novedad", !ReglaDescuentoIndebidoPetro.esCandidata(true, 0L, null, 50.0));
        verifica("no candidata: nada descontado", !ReglaDescuentoIndebidoPetro.esCandidata(false, 1L, 1L, 0.0));

        System.out.println(pruebas + " verificaciones, " + fallos + " fallos");
        if (fallos > 0) {
            System.exit(1);
        }
    }
}
