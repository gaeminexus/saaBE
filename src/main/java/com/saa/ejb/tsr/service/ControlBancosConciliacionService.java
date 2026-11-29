package com.saa.ejb.tsr.service;

import java.util.List;

import com.saa.model.tsr.ResultadoBancoConciliacion;

import jakarta.ejb.Local;

/**
 * N-9 (a) / G08: el semáforo de bancos contra la CONCILIACIÓN CERRADA del mes, no contra el saldo final del extracto. Hoy
 * {@code ControlCierreServiceImpl.controlesBancos} compara el saldo contable con el saldo final del último extracto vigente: cualquier partida
 * en tránsito (un cheque girado y no cobrado, un depósito del 31 que el banco acredita el 1) da ERROR para siempre. Aquí, si hay una
 * conciliación CERRADA del mes y su saldo en libros conciliado ({@code TSR.CNCL.CNCLSLDF}) coincide con el contable, la cuenta está bien
 * aunque haya tránsito. Solo lee. El integrador engancha la llamada en {@code controlesBancos} (ese archivo no es de este pedido).
 * Contrato: docs/logica-negocio/tsr/N9-BANCOS-CONCILIACION-Y-EXTRACTOS.md.
 */
@Local
public interface ControlBancosConciliacionService {

    /**
     * Una fila por cuenta bancaria real ({@code BNCOREAL = 1}) y activa, con cuenta contable: el mismo universo de {@code controlesBancos}.
     *
     * <p><b>El saldo contable</b> ({@code saldoContable}) se calcula como lo calcula el cierre de la conciliación
     * ({@code PlanCuentaService.saldoCuentaFechaEmpresa} al último día del mes), que es lo que quedó guardado en {@code CNCLSLDF}. La SQL de
     * {@code controlesBancos} da el mismo número cuando el saldo de la mayorización coincide con la suma en vivo de los asientos; no son
     * idénticas: esta parte del saldo viene del último período MAYORIZADO (su saldo guardado, con el signo de la naturaleza) más los asientos
     * posteriores, y la SQL suma TODOS los asientos de la cuenta hasta el corte, por el número de cuenta del detalle. Mismos estados de asiento
     * (activo y reversado) y mismo límite de fecha. Para no dar un ERROR_DIFERENCIA falso se compara con el cálculo del cierre; el valor de la
     * SQL de {@code controlesBancos} va aparte en {@code saldoContableControl}, solo informativo.</p>
     *
     * <p><b>La conciliación</b> es la CERRADA ({@code CNCLESTD = 2}) del período del mes; si hay varias, la de fecha de cierre más reciente
     * (el criterio de {@code ConciliacionDaoService.selectCierreVigente}). Sin cerrada, el resultado es SIN_CONCILIACION_CERRADA y
     * {@code estadoConciliacion} trae el estado de la más reciente que haya (borrador o anulada), si hay una.</p>
     *
     * <p>Corre en su propia transacción (REQUIRES_NEW) y solo lee: si una consulta falla, no deja la del llamador en rollback-only.</p>
     *
     * @param idEmpresa Empresa contable
     * @param anio      Año
     * @param mes       Mes (1-12)
     * @return las filas, ordenadas por cuenta contable
     * @throws Throwable si no se puede leer
     */
    List<ResultadoBancoConciliacion> evaluar(Long idEmpresa, Long anio, Long mes) throws Throwable;
}
