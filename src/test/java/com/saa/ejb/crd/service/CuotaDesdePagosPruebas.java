package com.saa.ejb.crd.service;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

import com.saa.model.crd.DetallePrestamo;
import com.saa.model.crd.PagoPrestamo;

/** Pruebas puras: los pagados y saldos de la cuota salen de los PGPR vigentes, no del campo de la cuota. Sin framework: sale con 1 si algo falla. */
public class CuotaDesdePagosPruebas {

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
        return a != null && Math.abs(a - b) < 0.005;
    }

    /** Cuota de capital 100, interes 20, desgravamen 5 (total 125), saldo inicial de capital 1000. */
    private static DetallePrestamo cuota() {
        DetallePrestamo c = new DetallePrestamo();
        c.setCapital(100.0);
        c.setInteres(20.0);
        c.setDesgravamen(5.0);
        c.setMora(0.0);
        c.setInteresVencido(0.0);
        c.setValorSeguroIncendio(0.0);
        c.setSaldoInicialCapital(1000.0);
        return c;
    }

    /** Cuota migrada: los pagados ya vienen llenos sin ningun pago detras. */
    private static DetallePrestamo migradaConPagadoLleno() {
        DetallePrestamo c = cuota();
        c.setCapitalPagado(100.0);
        c.setInteresPagado(20.0);
        c.setDesgravamenPagado(5.0);
        c.setMoraPagado(3.0);
        return c;
    }

    private static PagoPrestamo pago(double capital, double interes, double desgravamen, double mora) {
        PagoPrestamo p = new PagoPrestamo();
        p.setCapitalPagado(capital);
        p.setInteresPagado(interes);
        p.setDesgravamen(desgravamen);
        p.setMoraPagada(mora);
        return p;
    }

    public static void main(String[] args) {
        // 1. Cuota migrada con pagado lleno y sin PGPR: tras cobrar, pagado = lo cobrado (no el doble).
        DetallePrestamo c1 = migradaConPagadoLleno();
        CuotaDesdePagos.Sumas previas = CuotaDesdePagos.sumar(new ArrayList<PagoPrestamo>());
        CuotaDesdePagos.aplicar(c1, previas.mas(5.0, 0.0, 0.0, 20.0, 100.0, 0.0));
        verifica("migrada: capital pagado = lo cobrado", igual(c1.getCapitalPagado(), 100.0));
        verifica("migrada: interes pagado = lo cobrado", igual(c1.getInteresPagado(), 20.0));
        verifica("migrada: desgravamen pagado = lo cobrado", igual(c1.getDesgravamenPagado(), 5.0));
        verifica("migrada: la mora pagada de fantasia se va (sin PGPR de mora)", igual(c1.getMoraPagado(), 0.0));
        verifica("migrada: saldo en cero al cobrar todo", igual(c1.getSaldo(), 0.0));

        // 2. Cobro parcial: DTPRSLDO = lo que falta.
        DetallePrestamo c2 = migradaConPagadoLleno();
        CuotaDesdePagos.Resultado r2 = CuotaDesdePagos.aplicar(c2, CuotaDesdePagos.sumar(new ArrayList<PagoPrestamo>()).mas(5.0, 0.0, 0.0, 20.0, 35.0, 0.0));
        verifica("parcial: capital pagado = 35", igual(c2.getCapitalPagado(), 35.0));
        verifica("parcial: saldo = lo que falta (65)", igual(c2.getSaldo(), 65.0));
        verifica("parcial: saldo de capital = inicial - pagado", igual(c2.getSaldoCapital(), 965.0));
        verifica("parcial: saldo de interes en cero", igual(c2.getSaldoInteres(), 0.0));
        verifica("parcial: pendiente por componentes = 65", igual(r2.totalPendiente, 65.0));
        verifica("parcial: total pagado = 60", igual(r2.totalPagado, 60.0));

        // 3. Cuota con PGPR reales previos: pagado = suma de PGPR + lo de ahora.
        DetallePrestamo c3 = migradaConPagadoLleno();
        List<PagoPrestamo> previos = Arrays.asList(pago(30.0, 0.0, 0.0, 0.0), pago(20.0, 10.0, 5.0, 0.0));
        CuotaDesdePagos.aplicar(c3, CuotaDesdePagos.sumar(previos).mas(0.0, 0.0, 0.0, 10.0, 10.0, 0.0));
        verifica("con PGPR: capital = 50 + 10", igual(c3.getCapitalPagado(), 60.0));
        verifica("con PGPR: interes = 10 + 10", igual(c3.getInteresPagado(), 20.0));
        verifica("con PGPR: desgravamen = 5", igual(c3.getDesgravamenPagado(), 5.0));
        verifica("con PGPR: saldo = 125 - 85 = 40", igual(c3.getSaldo(), 40.0));

        // 4. Anulacion (recalcular): vuelve a lo de los PGPR vigentes.
        DetallePrestamo c4 = migradaConPagadoLleno();
        CuotaDesdePagos.aplicar(c4, CuotaDesdePagos.sumar(Arrays.asList(pago(30.0, 0.0, 0.0, 0.0))));
        verifica("anulacion: queda lo de los PGPR vigentes", igual(c4.getCapitalPagado(), 30.0) && igual(c4.getInteresPagado(), 0.0) && igual(c4.getSaldo(), 95.0));
        CuotaDesdePagos.aplicar(c4, CuotaDesdePagos.sumar(new ArrayList<PagoPrestamo>()));
        verifica("anulacion de todo: sin PGPR queda en cero pagado y saldo completo", igual(c4.getCapitalPagado(), 0.0) && igual(c4.getSaldo(), 125.0));

        // 5. Pagos nulos y listas nulas
        verifica("lista nula suma cero", CuotaDesdePagos.sumar(null).capital == 0.0 && CuotaDesdePagos.capitalPagado(null) == 0.0);

        // 6. Mora: cuota migrada con capital pendiente real sigue devengando (capital pendiente = capital - PGPR, no capital - campo).
        DetallePrestamo c6 = migradaConPagadoLleno();
        double pendienteViejo = c6.getCapital() - c6.getCapitalPagado();
        double pendienteReal = c6.getCapital() - CuotaDesdePagos.capitalPagado(new ArrayList<PagoPrestamo>());
        verifica("mora: con el campo lleno el capital pendiente daba 0 (el defecto)", pendienteViejo <= 0.004);
        verifica("mora: desde pagos el capital pendiente es real y devenga", pendienteReal > 0.004);
        verifica("mora: con capital realmente pagado en PGPR deja de devengar", c6.getCapital() - CuotaDesdePagos.capitalPagado(Arrays.asList(pago(100.0, 0.0, 0.0, 0.0))) <= 0.004);

        System.out.println(pruebas + " verificaciones, " + fallos + " fallos");
        if (fallos > 0) {
            System.exit(1);
        }
    }
}
