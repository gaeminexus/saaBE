package com.saa.ejb.tsr.serviceImpl;

import java.util.ArrayList;
import java.util.List;

import com.saa.model.tsr.ResultadoBancoConciliacion;

/**
 * N-9 (a): pruebas sin framework de lo puro de {@link ControlBancosConciliacionServiceImpl}: que conciliacion se elige, el resultado y la
 * diferencia. Las consultas las prueba el lider en su copia. Correr: {@code sh tools/pruebas/correr-pruebas-n9.sh}.
 */
public class ControlBancosConciliacionPruebas {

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

    /** Fila {cuenta, codigo CNCL, estado, saldo libros, fecha cierre}. */
    private static Object[] fila(long codigo, Integer estado, Double saldoLibros) {
        return new Object[] { 1L, Long.valueOf(codigo), estado == null ? null : Long.valueOf(estado), saldoLibros, null };
    }

    private static ResultadoBancoConciliacion r(double saldoContable) {
        ResultadoBancoConciliacion x = new ResultadoBancoConciliacion();
        x.setSaldoContable(saldoContable);
        return x;
    }

    public static void main(String[] args) {
        System.out.println("(a) que conciliacion se elige");
        verifica("sin filas: ninguna", ControlBancosConciliacionServiceImpl.elegirConciliacion(null) == null
                && ControlBancosConciliacionServiceImpl.elegirConciliacion(new ArrayList<>()) == null);
        List<Object[]> v = new ArrayList<>();
        v.add(fila(10, 2, 100.0)); // cerrada vieja
        v.add(fila(11, 3, 100.0)); // anulada
        v.add(fila(12, 2, 250.0)); // cerrada mas reciente
        v.add(fila(13, 1, 0.0));   // borrador mas reciente aun
        verifica("la CERRADA mas reciente gana, aunque haya un borrador despues",
                ((Number) ControlBancosConciliacionServiceImpl.elegirConciliacion(v)[1]).longValue() == 12L);
        List<Object[]> sinCerrada = new ArrayList<>();
        sinCerrada.add(fila(20, 3, 50.0));
        sinCerrada.add(fila(21, 1, 0.0));
        verifica("sin cerrada: la ultima de cualquier estado (21)",
                ((Number) ControlBancosConciliacionServiceImpl.elegirConciliacion(sinCerrada)[1]).longValue() == 21L);

        System.out.println("(b) resultado");
        ResultadoBancoConciliacion ok = r(1000.00);
        ControlBancosConciliacionServiceImpl.aplicaConciliacion(ok, fila(12, 2, 1000.00));
        verifica("cerrada y coincide: OK", ResultadoBancoConciliacion.OK.equals(ok.getResultado()));
        verifica("OK con conciliacion, saldo conciliado y diferencia 0",
                ok.getConciliacion() == 12L && ok.getSaldoConciliado() == 1000.00 && ok.getDiferencia() == 0.0 && ok.getEstadoConciliacion() == 2L);
        ResultadoBancoConciliacion centavo = r(1000.004);
        ControlBancosConciliacionServiceImpl.aplicaConciliacion(centavo, fila(12, 2, 1000.00));
        verifica("diferencia menor a un centavo: OK", ResultadoBancoConciliacion.OK.equals(centavo.getResultado()));
        ResultadoBancoConciliacion internacional = r(-2351.20);
        ControlBancosConciliacionServiceImpl.aplicaConciliacion(internacional, fila(12, 2, -2351.20));
        verifica("el caso Internacional (negativo, con transito) coincide con su conciliacion: OK", ResultadoBancoConciliacion.OK.equals(internacional.getResultado()));
        ResultadoBancoConciliacion difiere = r(1000.00);
        ControlBancosConciliacionServiceImpl.aplicaConciliacion(difiere, fila(12, 2, 900.00));
        verifica("cerrada pero no coincide: ERROR_DIFERENCIA", ResultadoBancoConciliacion.ERROR_DIFERENCIA.equals(difiere.getResultado()));
        verifica("la diferencia es contable menos conciliado: 100.00", difiere.getDiferencia() == 100.00);
        ResultadoBancoConciliacion unCentavo = r(1000.01);
        ControlBancosConciliacionServiceImpl.aplicaConciliacion(unCentavo, fila(12, 2, 1000.00));
        verifica("un centavo exacto ya es diferencia", ResultadoBancoConciliacion.ERROR_DIFERENCIA.equals(unCentavo.getResultado()));
        ResultadoBancoConciliacion ninguna = r(500.00);
        ControlBancosConciliacionServiceImpl.aplicaConciliacion(ninguna, null);
        verifica("sin conciliacion: SIN_CONCILIACION_CERRADA", ResultadoBancoConciliacion.SIN_CONCILIACION_CERRADA.equals(ninguna.getResultado()));
        verifica("sin conciliacion: no hay codigo, estado, saldo conciliado ni diferencia",
                ninguna.getConciliacion() == null && ninguna.getEstadoConciliacion() == null && ninguna.getSaldoConciliado() == null && ninguna.getDiferencia() == null);
        ResultadoBancoConciliacion borrador = r(500.00);
        ControlBancosConciliacionServiceImpl.aplicaConciliacion(borrador, fila(30, 1, 500.00));
        verifica("solo borrador: SIN_CONCILIACION_CERRADA, pero informa su estado (1)",
                ResultadoBancoConciliacion.SIN_CONCILIACION_CERRADA.equals(borrador.getResultado()) && borrador.getEstadoConciliacion() == 1L
                && borrador.getConciliacion() == 30L && borrador.getSaldoConciliado() == null);
        ResultadoBancoConciliacion anulada = r(500.00);
        ControlBancosConciliacionServiceImpl.aplicaConciliacion(anulada, fila(31, 3, 500.00));
        verifica("anulada: SIN_CONCILIACION_CERRADA, no cuenta aunque el saldo coincida",
                ResultadoBancoConciliacion.SIN_CONCILIACION_CERRADA.equals(anulada.getResultado()) && anulada.getEstadoConciliacion() == 3L);
        verifica("resultadoDe: cerrada con diferencia nula no es OK", ResultadoBancoConciliacion.SIN_CONCILIACION_CERRADA.equals(
                ControlBancosConciliacionServiceImpl.resultadoDe(true, null)));

        System.out.println();
        System.out.println("Pruebas: " + pruebas + ", fallos: " + fallos);
        if (fallos > 0) {
            System.exit(1);
        }
    }
}
