package com.saa.ejb.crd.service;

/** P3-e1 D18 (corregido en P5): pruebas puras de ReglaDescuentoIndebidoPetro (sin framework; sale con 1 si algo falla). */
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

    private static String err(String causa, String forma, Double valor, Double sinAplicar, String motivo, String usuario, boolean ya, Long tipo) {
        return ReglaDescuentoIndebidoPetro.errorDeMarca(causa, forma, valor, sinAplicar, motivo, usuario, ya, tipo);
    }

    public static void main(String[] args) {
        System.clearProperty(ReglaDescuentoIndebidoPetro.PROPIEDAD);
        System.clearProperty(ReglaDescuentoIndebidoPetro.PROPIEDAD_TRES_DESTINOS);
        verifica("apagada por defecto", !ReglaDescuentoIndebidoPetro.activa() && !ReglaDescuentoIndebidoPetro.tresDestinosActiva());
        verifica("apagada: la marca se rechaza", err("PAGO_DE_MAS", "DEVOLUCION", 30.0, 30.0, "m", "u", false, null) != null);
        System.setProperty(ReglaDescuentoIndebidoPetro.PROPIEDAD, "true");
        verifica("encendida", ReglaDescuentoIndebidoPetro.activa());
        verifica("devolver es valida (las dos causas)", err("DESCUENTO_INDEBIDO", "DEVOLUCION", 30.0, 30.0, "m", "u", false, null) == null
            && err("PAGO_DE_MAS", null, 30.0, 30.0, "m", "u", false, null) == null);
        verifica("sin forma = devolver", "DEVOLUCION".equals(ReglaDescuentoIndebidoPetro.formaEfectiva(null)) && "DEVOLUCION".equals(ReglaDescuentoIndebidoPetro.formaEfectiva(" ")));
        verifica("siguiente cuota rechazada con tresDestinos apagada", err("PAGO_DE_MAS", "SIGUIENTE_CUOTA", 30.0, 30.0, "m", "u", false, null) != null);
        verifica("aporte rechazado con tresDestinos apagada", err("PAGO_DE_MAS", "APORTE", 30.0, 30.0, "m", "u", false, 11L) != null);
        System.setProperty(ReglaDescuentoIndebidoPetro.PROPIEDAD_TRES_DESTINOS, "true");
        verifica("siguiente cuota valida con tresDestinos", err("PAGO_DE_MAS", "SIGUIENTE_CUOTA", 30.0, 30.0, "m", "u", false, null) == null);
        verifica("aporte cesantia valido", err("DESCUENTO_INDEBIDO", "APORTE", 30.0, 30.0, "m", "u", false, 11L) == null);
        verifica("aporte jubilacion valido", err("DESCUENTO_INDEBIDO", "APORTE", 30.0, 30.0, "m", "u", false, 9L) == null);
        verifica("aporte sin tipo", err("PAGO_DE_MAS", "APORTE", 30.0, 30.0, "m", "u", false, null) != null);
        verifica("aporte de otro tipo (12)", err("PAGO_DE_MAS", "APORTE", 30.0, 30.0, "m", "u", false, 12L) != null);
        verifica("tipo de aporte solo con APORTE", err("PAGO_DE_MAS", "DEVOLUCION", 30.0, 30.0, "m", "u", false, 11L) != null);
        verifica("forma invalida", err("PAGO_DE_MAS", "OTRA", 30.0, 30.0, "m", "u", false, null) != null);
        verifica("causa invalida", err("OTRO", "DEVOLUCION", 30.0, 30.0, "m", "u", false, null) != null);
        verifica("sin motivo", err("PAGO_DE_MAS", "DEVOLUCION", 30.0, 30.0, " ", "u", false, null) != null);
        verifica("sin usuario", err("PAGO_DE_MAS", "DEVOLUCION", 30.0, 30.0, "m", null, false, null) != null);
        verifica("valor cero", err("PAGO_DE_MAS", "DEVOLUCION", 0.0, 30.0, "m", "u", false, null) != null);
        verifica("30,00 sin aplicar: 30,00 pasa", err("PAGO_DE_MAS", "DEVOLUCION", 30.0, 30.0, "m", "u", false, null) == null);
        verifica("30,01 con 30,00 sin aplicar se rechaza", err("PAGO_DE_MAS", "DEVOLUCION", 30.01, 30.0, "m", "u", false, null) != null);
        verifica("mayor que lo sin aplicar se rechaza", err("DESCUENTO_INDEBIDO", "DEVOLUCION", 50.0, 30.0, "m", "u", false, null) != null);
        verifica("ya marcada no se remarca", err("PAGO_DE_MAS", "DEVOLUCION", 10.0, 30.0, "m", "u", true, null) != null);
        System.clearProperty(ReglaDescuentoIndebidoPetro.PROPIEDAD);
        System.clearProperty(ReglaDescuentoIndebidoPetro.PROPIEDAD_TRES_DESTINOS);

        verifica("AH es aporte, puente aux1 3", ReglaDescuentoIndebidoPetro.esAporte("AH") && ReglaDescuentoIndebidoPetro.esAporte(" ah ") && ReglaDescuentoIndebidoPetro.lineaPuente("AH") == 3);
        verifica("otro producto es cuota, puente aux1 4", !ReglaDescuentoIndebidoPetro.esAporte("PH") && ReglaDescuentoIndebidoPetro.lineaPuente("PH") == 4 && ReglaDescuentoIndebidoPetro.lineaPuente(null) == 4);
        verifica("devolver va a la linea 61 para las dos causas", ReglaDescuentoIndebidoPetro.lineaDevolucion() == 61);
        verifica("sin aplicar: 230 descontado - 200 aplicado = 30", ReglaDescuentoIndebidoPetro.saldoSinAplicar(230.0, 120.0, 0.0, 80.0) == 30.0);
        verifica("sin aplicar nunca negativo", ReglaDescuentoIndebidoPetro.saldoSinAplicar(100.0, 120.0, 0.0, 0.0) == 0.0);
        verifica("sin aplicar con total nulo", ReglaDescuentoIndebidoPetro.saldoSinAplicar(null, 0.0, 0.0, 0.0) == 0.0);
        verifica("anulable: devolucion sin pagar", ReglaDescuentoIndebidoPetro.esAnulable("DEVOLUCION", false) && ReglaDescuentoIndebidoPetro.esAnulable(null, false));
        verifica("no anulable: devolucion pagada", !ReglaDescuentoIndebidoPetro.esAnulable("DEVOLUCION", true));
        verifica("no anulable: siguiente cuota / aporte", !ReglaDescuentoIndebidoPetro.esAnulable("SIGUIENTE_CUOTA", false) && !ReglaDescuentoIndebidoPetro.esAnulable("APORTE", false));
        // Caso real: CRD.PXCA.PRSTCDGO vacío en todas las filas. La candidata depende de lo sin aplicar, no del préstamo de la fila.
        verifica("candidata: descontado 100, aplicado 100 (sin aplicar 0) y sin novedades: NO", !ReglaDescuentoIndebidoPetro.esCandidata(100.0, 0.0, 0L, 0L));
        verifica("candidata: descontado 100, aplicado 70 (sin aplicar 30)", ReglaDescuentoIndebidoPetro.esCandidata(100.0, 30.0, 0L, null));
        verifica("candidata: aplicado todo pero con novedad de carga", ReglaDescuentoIndebidoPetro.esCandidata(100.0, 0.0, 2L, 0L));
        verifica("candidata: aplicado todo pero con novedad financiera", ReglaDescuentoIndebidoPetro.esCandidata(100.0, 0.0, null, 1L));
        verifica("no candidata: nada descontado aunque haya novedades", !ReglaDescuentoIndebidoPetro.esCandidata(0.0, 0.0, 1L, 1L) && !ReglaDescuentoIndebidoPetro.esCandidata(null, 0.0, 1L, 1L));
        java.util.Set<Long> productoPh = new java.util.HashSet<Long>(java.util.Arrays.asList(7L));
        verifica("pago con prestamo de fila nulo: es de la fila por (participe, producto)", ReglaDescuentoIndebidoPetro.pagoEsDeLaFila(5L, 7L, 900L, 5L, productoPh, null));
        verifica("pago de otro participe no es de la fila", !ReglaDescuentoIndebidoPetro.pagoEsDeLaFila(6L, 7L, 900L, 5L, productoPh, null));
        verifica("pago de otro producto no es de la fila", !ReglaDescuentoIndebidoPetro.pagoEsDeLaFila(5L, 8L, 901L, 5L, productoPh, null));
        verifica("pago sin producto no es de la fila", !ReglaDescuentoIndebidoPetro.pagoEsDeLaFila(5L, null, 901L, 5L, productoPh, null));
        verifica("fila ARCH con prestamo: solo cuenta ese prestamo", ReglaDescuentoIndebidoPetro.pagoEsDeLaFila(5L, 7L, 900L, 5L, productoPh, 900L) && !ReglaDescuentoIndebidoPetro.pagoEsDeLaFila(5L, 7L, 901L, 5L, productoPh, 900L));

        System.out.println(pruebas + " verificaciones, " + fallos + " fallos");
        if (fallos > 0) {
            System.exit(1);
        }
    }
}
