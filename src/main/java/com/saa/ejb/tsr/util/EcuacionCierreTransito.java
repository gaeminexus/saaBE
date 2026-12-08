package com.saa.ejb.tsr.util;

/**
 * La ecuacion del cierre de la conciliacion (confirmada por el usuario el 2026-08-27). Clase pura.
 * <pre>
 * saldoExtracto = saldoLibros - sumaTipo1(deposito en transito) + sumaTipo2(cheque girado no cobrado)
 *                             + sumaTipo3(NC banco no registrada) - sumaTipo4(ND banco no registrada)
 * </pre>
 * Ejemplo: deposito en transito 100 (tipo 1) + cheque girado no cobrado 50 (tipo 2), sin NC/ND: libros = 1000 -&gt; banco = 1000 - 100 + 50 = 950.
 * Las lineas de un grupo de ajuste NO entran a ninguna de las cuatro sumas.
 */
public final class EcuacionCierreTransito {

    private EcuacionCierreTransito() {
    }

    public static double saldoExtractoEsperado(double saldoLibros, double sumaTipo1, double sumaTipo2, double sumaTipo3, double sumaTipo4) {
        return saldoLibros - sumaTipo1 + sumaTipo2 + sumaTipo3 - sumaTipo4;
    }
}
