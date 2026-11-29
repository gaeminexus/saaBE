package com.saa.ejb.crd.service;

import com.saa.ejb.crd.service.dto.ResultadoControlPgpcFondo;

import jakarta.ejb.Local;

/**
 * N-7 (b) / F07 / D-111 (8): control de pensiones. Un PGPC devengado (asiento de devengo en PGPCNMDV) debe tener su débito de fondo: el
 * aporte tipo 23 enlazado en PGPCIDAP, vigente y que no sea un contra-movimiento. Solo lee. Contrato:
 * docs/logica-negocio/crd/N7-PENSIONES-REVERSO-DEVENGO-Y-CONTROL.md.
 *
 * <p>Para el integrador (semáforo de {@code /prdo/controlCierre}): código sugerido {@code PGPC_SIN_DEBITO_FONDO}, nivel sugerido ERROR.</p>
 */
@Local
public interface ControlPensionFondoService {

    /**
     * PGPC del período, no anulado y devengado en la empresa, cuyo débito de fondo no existe: {@code PGPCIDAP} nulo, o el aporte
     * enlazado no es tipo 23, o está anulado ({@code APRTIDST = 0}), o es un contra-movimiento (tipo de movimiento REVERSO).
     *
     * <p>Se excluyen a propósito: (1) la pensión pendiente de pago, sea retenida sin cuenta certificada (C32) o rechazada que volvió a
     * pendiente. Se tratan IGUAL porque terminan en el mismo estado: REGISTRADA, sin orden de pago ({@code PGPCIDPG} nulo), sin aporte
     * enlazado ({@code PGPCIDAP} nulo) y con {@code PGPCVLRT > 0}. En la retenida el negativo nunca existió (sin cuenta certificada no se
     * debita la pensión neta); en la rechazada ya fue contra-movido. En las dos el «por pagar» sigue en el mayor a propósito y el débito
     * de fondo se hace cuando se paga. Una sola condición los cubre sin tener que distinguirlos. (2) Los PGPC anulados.</p>
     *
     * <p>Corre en su propia transacción (REQUIRES_NEW) y solo lee, para no dejar la del llamador en rollback-only si una consulta falla.</p>
     *
     * @param idEmpresa Empresa contable (se filtra por la empresa del asiento de devengo: PGPC no la trae)
     * @param anio      Año del período
     * @param mes       Mes del período (1-12)
     * @return cantidad, valor total (suma de {@code PGPCVLRR}) y hasta 10 códigos de PGPC de ejemplo
     * @throws Throwable si no se puede leer
     */
    ResultadoControlPgpcFondo pgpcSinDebitoDeFondo(Long idEmpresa, Long anio, Long mes) throws Throwable;
}
