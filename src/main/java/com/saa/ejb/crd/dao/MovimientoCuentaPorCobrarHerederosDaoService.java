package com.saa.ejb.crd.dao;

import java.util.List;

import com.saa.basico.util.EntityDao;
import com.saa.model.crd.MovimientoCuentaPorCobrarHerederos;

import jakarta.ejb.Local;

@Local
public interface MovimientoCuentaPorCobrarHerederosDaoService extends EntityDao<MovimientoCuentaPorCobrarHerederos> {

    /** Los movimientos de una cuenta, en orden de registro. */
    List<MovimientoCuentaPorCobrarHerederos> selectByCuenta(Long idCuenta) throws Throwable;

    /** Los movimientos en un estado (p. ej. REGISTRADO, para la bandeja de contabilidad). */
    List<MovimientoCuentaPorCobrarHerederos> selectByEstado(Long estado) throws Throwable;

    /** Lee el movimiento con bloqueo de escritura. */
    MovimientoCuentaPorCobrarHerederos selectParaActualizar(Long idMovimiento) throws Throwable;
}
