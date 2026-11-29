package com.saa.ejb.crd.service;

/** P3-e1 (D15 b): acuerdo de condonacion pagado con aportes del garante. Pruebas puras, sin framework: sale con codigo 1 si falla. */
public class P3AportesGarantePruebas {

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
        double tol = 0.005;
        System.out.println("(a) sin garante: nada cambia");
        verifica("sin idGarante no hay error, con o sin propiedad", ReglaAcuerdoGarante.errorDeSolicitud(null, null, 100.0, tol, false) == null
                && ReglaAcuerdoGarante.errorDeSolicitud(null, null, 100.0, tol, true) == null);

        System.out.println("(b) con garante");
        verifica("propiedad apagada: se rechaza GARANTE_NO_HABILITADO (no se usan los aportes del deudor en silencio)",
                ReglaAcuerdoGarante.errorDeSolicitud(7L, "/docs/aceptacion.pdf", 100.0, tol, false).startsWith("GARANTE_NO_HABILITADO"));
        verifica("encendida, sin documento: se rechaza (documento obligatorio)", ReglaAcuerdoGarante.errorDeSolicitud(7L, null, 100.0, tol, true) != null
                && ReglaAcuerdoGarante.errorDeSolicitud(7L, "  ", 100.0, tol, true).contains("rutaDocumentoGarante"));
        verifica("encendida, sin valorPagarAportes: se rechaza", ReglaAcuerdoGarante.errorDeSolicitud(7L, "/docs/aceptacion.pdf", 0.0, tol, true) != null);
        verifica("encendida, con documento y aportes: sin error", ReglaAcuerdoGarante.errorDeSolicitud(7L, "/docs/aceptacion.pdf", 250.0, tol, true) == null);

        System.out.println("(c) solo hasta el saldo de ESE prestamo");
        verifica("aportes iguales al pago: bien", ReglaAcuerdoGarante.aportesNoPasanDelPago(250.0, 250.0, tol));
        verifica("aportes menores (el resto va por deposito): bien", ReglaAcuerdoGarante.aportesNoPasanDelPago(100.0, 250.0, tol));
        verifica("aportes mayores que el pago: se rechaza", !ReglaAcuerdoGarante.aportesNoPasanDelPago(300.0, 250.0, tol));
        verifica("la propiedad es la misma que la de vigentes (saa.acuerdo.vigentesYGarante)", "saa.acuerdo.vigentesYGarante".equals(ReglaAcuerdoVigentes.PROPIEDAD));

        System.out.println();
        System.out.println(pruebas + " verificaciones, " + fallos + " fallos");
        if (fallos > 0) {
            System.exit(1);
        }
    }
}
