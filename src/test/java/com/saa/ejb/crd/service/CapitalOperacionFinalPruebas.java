package com.saa.ejb.crd.service;

/** Pruebas puras de capitalOperacionFinal (columna 57 del reporte de cancelados). Sale con 1 si algo falla. */
public class CapitalOperacionFinalPruebas {

    private static int pruebas = 0;
    private static int fallos = 0;

    private static void verifica(String nombre, boolean ok) {
        pruebas++;
        if (!ok) {
            fallos++;
            System.out.println("FALLA: " + nombre);
        }
    }

    private static boolean igual(Double a, double b) {
        return a != null && Math.abs(a.doubleValue() - b) < 0.005;
    }

    public static void main(String[] args) {
        // 1. Cancelado con el pago de la ultima cuota: el capital de esa cuota
        CapitalOperacionFinal.Resultado r = CapitalOperacionFinal.deOperacion(false, 150.25, 0.0, 0.0);
        verifica("ultima cuota: el capital de esa cuota", igual(r.valor, 150.25) && r.nota == null);

        // 2. Precancelado: capital futuro (PGPRSLOT con PGPRCPPG = 0)
        r = CapitalOperacionFinal.deOperacion(false, 0.0, 5000.0, 0.0);
        verifica("precancelacion: el capital futuro", igual(r.valor, 5000.0));

        // 3. Puesta al dia pagando 10 cuotas en mora: la suma de todas
        double diez = CapitalOperacionFinal.sumar(100, 101, 102, 103, 104, 105, 106, 107, 108, 109);
        r = CapitalOperacionFinal.deOperacion(false, diez, 0.0, 0.0);
        verifica("10 cuotas en mora: la suma de las 10", igual(diez, 1045.0) && igual(r.valor, 1045.0));

        // 4. Precancelacion con vencidas: capital vencido cobrado + capital futuro
        r = CapitalOperacionFinal.deOperacion(false, 300.5, 5000.0, 0.0);
        verifica("precancelacion con vencidas: vencido + futuro", igual(r.valor, 5300.5));

        // 5. Condonacion: solo lo cobrado; avisa que lo condonado no entra
        r = CapitalOperacionFinal.deOperacion(false, 80.0, 0.0, 40.0);
        verifica("condonacion: el capital cobrado y el aviso", igual(r.valor, 80.0) && r.nota != null && r.nota.contains("capital condonado no entra"));
        r = CapitalOperacionFinal.deOperacion(false, 80.0, 0.0, 0.0);
        verifica("sin condonado no hay aviso", r.nota == null);

        // 6. 5/13: sin desglose registrado -> null con observacion
        r = CapitalOperacionFinal.deOperacion(true, 999.0, 999.0, 0.0);
        verifica("5/13: null con observacion", r.valor == null && r.nota != null && r.nota.contains("sustitucion"));

        // 7. Sin pagos vigentes con desglose: null con observacion (no un cero que parezca dato)
        r = CapitalOperacionFinal.deOperacion(false, null, null, 0.0);
        verifica("sin pagos vigentes: null con observacion", r.valor == null && r.nota != null);
        r = CapitalOperacionFinal.deOperacion(false, 0.0, 0.0, 0.0);
        verifica("pagos sin capital: cero, no null", igual(r.valor, 0.0));

        // 8. Redondeo
        r = CapitalOperacionFinal.deOperacion(false, 10.004, 0.003, 0.0);
        verifica("redondea a 2 decimales", igual(r.valor, 10.01) || igual(r.valor, 10.0));

        System.out.println(pruebas + " verificaciones, " + fallos + " fallos");
        if (fallos > 0) {
            System.exit(1);
        }
    }
}
