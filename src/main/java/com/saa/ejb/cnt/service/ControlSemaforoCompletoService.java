package com.saa.ejb.cnt.service;

import java.time.LocalDate;
import java.util.List;

import com.saa.ejb.cnt.service.dto.ControlCierre;

import jakarta.ejb.Local;

/**
 * N-13: controles nuevos del semaforo {@code /prdo/controlCierre}: estados financieros (/esfo) contra el B17, flujo de efectivo (indirecto = directo = grupo 11 del B17) y
 * CPRM / CCPM contra el B17 y las G42 / G48. Todos de solo lectura y cada uno en su propia transaccion (REQUIRES_NEW), de modo que una falla de uno ni tumba el semaforo ni
 * a los demas: lo que no se puede medir sale como ADVERTENCIA con el motivo, nunca como OK.
 */
@Local
public interface ControlSemaforoCompletoService {

    /** Estado de situacion (y, si se configura, de resultados) de /esfo contra el B17 del mes, renglon por renglon. */
    ControlCierre controlEstadosVsB17(Long idEmpresa, LocalDate corte);

    /** Flujo de efectivo: caja final del indirecto = caja final del directo = grupo 11 del B17. */
    ControlCierre controlFlujoVsB17(Long idEmpresa, LocalDate corte);

    /** CPRM = 2.1 del B17 = G42, y CCPM = 13 - 1399 del B17 = G48. Devuelve uno o dos controles. */
    List<ControlCierre> controlesInformesVsB17YG(Long idEmpresa, LocalDate corte);
}
