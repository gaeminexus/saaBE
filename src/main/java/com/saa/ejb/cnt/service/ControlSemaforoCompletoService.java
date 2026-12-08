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

    /**
     * CJBM_VS_B17_G44 (N-13b): saldo acreedor al corte de la cuenta de jubilados de la plantilla 42 (papel 1) = total del CJBM de la ultima ejecucion RPR.EJCC del mes = total de la G44
     * de la ultima ejecucion de G del mes. ADVERTENCIA si difieren (ERROR con {@code saa.semaforo.cjbmNivelError=true}); ADVERTENCIA «no se pudo medir» sin plantilla o sin ejecucion.
     */
    ControlCierre controlJubiladosVsG44(Long idEmpresa, LocalDate corte);

    /**
     * JUBILADOS_CUENTA_VS_MODULO (lote 54): saldo acreedor al corte de la cuenta de jubilados de la plantilla 42 (papel 1) = suma de los APRT tipo 23 vigentes al corte, SIN filtrar por el estado
     * de la entidad. ERROR si difieren (lo toma el candado); ADVERTENCIA «no se pudo medir» sin plantilla.
     */
    ControlCierre controlJubiladosCuentaVsModulo(Long idEmpresa, LocalDate corte);

    /**
     * Lote #21: «facturas del TXT del periodo no registradas» (grupo CXP). Facturas del TXT del SRI cuyo periodo contable es el del corte y que no estan registradas (3), anuladas (7) ni
     * marcadas «No aceptada» (8): cantidad, total y las primeras 10 (comprobante y RUC del emisor, sin nombres). SIEMPRE ADVERTENCIA si hay, OK si no hay; nunca ERROR, nunca en el candado.
     */
    ControlCierre controlFacturasTxtNoRegistradas(Long idEmpresa, LocalDate corte);
}

