package com.saa.ejb.crd.service;

import java.util.List;

/** N-6: pruebas sin framework de la prelacion de aportes de un pago ({@link PrelacionAportesPago}) y de la marca del par original + contra. Correr: {@code sh tools/pruebas/correr-pruebas-n6.sh}. */
public class PrelacionAportesPagoPruebas {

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

    public static void main(String[] args) {
        System.out.println("(a) tipos: 11 cesantia personal, 9 jubilacion personal; rendimiento = familia RE");
        verifica("codigos", PrelacionAportesPago.CESANTIA_PERSONAL == 11L && PrelacionAportesPago.JUBILACION_PERSONAL == 9L);
        verifica("RE es rendimiento (cualquier caso, con espacios)", PrelacionAportesPago.esRendimiento("RE") && PrelacionAportesPago.esRendimiento(" re "));
        verifica("CE, JU, PE y nulo no son rendimiento", !PrelacionAportesPago.esRendimiento("CE") && !PrelacionAportesPago.esRendimiento("JU") && !PrelacionAportesPago.esRendimiento("PE") && !PrelacionAportesPago.esRendimiento(null));

        System.out.println("(b) faltante de cuota de prueba: consume primero cesantia");
        List<PrelacionAportesPago.Renglon> r = PrelacionAportesPago.desglosePorPrelacion(80.00, 500.00, 300.00);
        verifica("cabe en la cesantia: un solo renglon, el 11", r != null && r.size() == 1 && r.get(0).idTipoAporte == 11L && r.get(0).valor == 80.00);
        r = PrelacionAportesPago.desglosePorPrelacion(80.00, 50.00, 300.00);
        verifica("cesantia 50,00 y el resto 30,00 de jubilacion", r != null && r.size() == 2 && r.get(0).idTipoAporte == 11L && r.get(0).valor == 50.00 && r.get(1).idTipoAporte == 9L && r.get(1).valor == 30.00);
        r = PrelacionAportesPago.desglosePorPrelacion(80.00, 0.00, 300.00);
        verifica("sin cesantia: todo de jubilacion", r != null && r.size() == 1 && r.get(0).idTipoAporte == 9L && r.get(0).valor == 80.00);
        verifica("entre las dos no alcanza: null", PrelacionAportesPago.desglosePorPrelacion(500.00, 100.00, 200.00) == null);
        verifica("faltante cero: sin renglones", PrelacionAportesPago.desglosePorPrelacion(0.0, 100.00, 100.00).isEmpty());
        boolean soloPersonales = true;
        for (PrelacionAportesPago.Renglon x : PrelacionAportesPago.desglosePorPrelacion(400.00, 250.00, 250.00)) {
            soloPersonales &= x.idTipoAporte == 11L || x.idTipoAporte == 9L;
        }
        verifica("nunca arma un tipo de rendimiento", soloPersonales);

        System.out.println("(c) prelacion estricta de un desglose explicito (propiedad saa.pagoAportes.prelacionCesantiaEstricta)");
        verifica("pide jubilacion habiendo cesantia sin consumir: viola", PrelacionAportesPago.violaPrelacion(0.0, 50.0, 200.0));
        verifica("consume toda la cesantia y despues jubilacion: no viola", !PrelacionAportesPago.violaPrelacion(200.0, 50.0, 200.0));
        verifica("sin jubilacion: no viola", !PrelacionAportesPago.violaPrelacion(10.0, 0.0, 200.0));
        verifica("sin saldo de cesantia: jubilacion libre", !PrelacionAportesPago.violaPrelacion(0.0, 50.0, 0.0));

        System.out.println("(d) el reverso de un aporte deja el par original + contra fuera de lo vigente (marca de AporteVigenteSql)");
        String glosa = "REVERSO APORTE 77 (" + com.saa.ejb.crd.daoImpl.AporteVigenteSql.MARCA_GLOSA_CONTRA + 77 + ") - motivo";
        verifica("la glosa contiene la marca que usa VIGENTE_SQL", glosa.contains("reverso APRT 77") && com.saa.ejb.crd.daoImpl.AporteVigenteSql.VIGENTE_SQL.contains("reverso APRT "));
        verifica("el tipo de movimiento de la contra es 5 (REVERSO), como pide VIGENTE_SQL", com.saa.rubros.CrdTipoMovimientoAporte.REVERSO == 5);

        System.out.println("(e) D-251: recupero de un pago indebido, mismo reparto que la prelacion (cesantia, luego jubilacion; nunca negativa)");
        List<PrelacionAportesPago.Renglon> rec = PrelacionAportesPago.desglosePorPrelacion(140.00, 0.00, 500.00);
        verifica("sin cesantia (caso 5247): todo de jubilacion", rec != null && rec.size() == 1 && rec.get(0).idTipoAporte == 9L && rec.get(0).valor == 140.00);
        rec = PrelacionAportesPago.desglosePorPrelacion(387.54, 1000.00, 300.00);
        verifica("con cesantia suficiente (caso 5609): resta de la cesantia primero", rec != null && rec.size() == 1 && rec.get(0).idTipoAporte == 11L && rec.get(0).valor == 387.54);
        rec = PrelacionAportesPago.desglosePorPrelacion(94.83, 60.00, 300.00);
        verifica("cesantia 60,00 y el resto de jubilacion", rec != null && rec.size() == 2 && rec.get(0).valor == 60.00 && rec.get(1).valor == 34.83);
        verifica("cesantia en cero y sin jubilacion (caso 6298, D-250): se rechaza, va a cuenta por cobrar", PrelacionAportesPago.desglosePorPrelacion(8337.60, 0.00, 0.00) == null);
        double suma = 0.0;
        for (PrelacionAportesPago.Renglon x : PrelacionAportesPago.desglosePorPrelacion(94.83, 60.00, 300.00)) {
            suma += x.valor;
        }
        verifica("el asiento cuadra: la suma de los debitos (los APRT negativos) = lo recuperado = el haber de la contrapartida", Math.round(suma * 100) == Math.round(94.83 * 100));

        System.out.println();
        System.out.println(pruebas + " verificaciones, " + fallos + " fallos");
        if (fallos > 0) {
            System.exit(1);
        }
    }
}
