package com.saa.ejb.crd.service;

import java.time.LocalDate;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import com.saa.rubros.ComponenteMovimientoInteresCuota;

/**
 * L-23c: parte pura (sin EJB ni BD) de la lectura del saldo provisionado que acota los reversos de provision (cobro, condonacion, cobro por prestamo y cobro tardio de
 * {@code ProvisionInteresServiceImpl}). Detras de {@code saa.cartera.reversoCobroSaldoALaFecha} (apagada): el saldo se lee a la FECHA CONTABLE del movimiento que se escribe
 * ({@code MVICFCCT = fecha}), no con todo el libro; asi un reverso con fecha de julio no se acota contra una constitucion de agosto y la provision de la cuota al corte de julio no
 * queda negativa.
 */
public final class SaldoReversoALaFecha {

    private SaldoReversoALaFecha() {
    }

    /** ¿El saldo se lee a la fecha del movimiento? Solo con la propiedad encendida y una fecha. Apagada: la lectura de siempre (todo el libro). */
    public static boolean leeALaFecha(boolean propiedadEncendida, LocalDate fechaContable) {
        return propiedadEncendida && fechaContable != null;
    }

    /** Filas {@code [idCuota, componente, saldo]} del DAO -> {@code idCuota -> [interes, mora]} (el mismo mapeo de {@code saldoProvisionadoPorCuotas}). */
    public static Map<Long, double[]> aMapa(List<Object[]> filas) {
        Map<Long, double[]> resultado = new HashMap<Long, double[]>();
        if (filas == null) {
            return resultado;
        }
        for (Object[] fila : filas) {
            Long idCuota = ((Number) fila[0]).longValue();
            long componente = ((Number) fila[1]).longValue();
            double saldo = fila[2] != null ? ((Number) fila[2]).doubleValue() : 0.0;
            double[] acumulado = resultado.computeIfAbsent(idCuota, k -> new double[2]);
            if (componente == ComponenteMovimientoInteresCuota.INTERES) {
                acumulado[0] = saldo;
            } else if (componente == ComponenteMovimientoInteresCuota.MORA) {
                acumulado[1] = saldo;
            }
        }
        return resultado;
    }
}
