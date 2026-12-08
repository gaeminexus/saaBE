package com.saa.ejb.crd.dao;

import java.util.List;

import com.saa.basico.util.EntityDao;
import com.saa.model.crd.CuentaPorCobrarHerederos;

import jakarta.ejb.Local;

@Local
public interface CuentaPorCobrarHerederosDaoService extends EntityDao<CuentaPorCobrarHerederos> {

    /** Las cuentas de un partícipe, de la más nueva a la más vieja. */
    List<CuentaPorCobrarHerederos> selectByEntidad(Long idEntidad) throws Throwable;

    /** La cuenta viva (no anulada) de un registro de desgravamen, o {@code null}. */
    CuentaPorCobrarHerederos selectVivaByRegistro(Long idRegistro) throws Throwable;

    /** Las cuentas VIGENTES, con filtro opcional de empresa. */
    List<CuentaPorCobrarHerederos> selectVigentes(Long idEmpresa) throws Throwable;

    /** Lee la cuenta con bloqueo de escritura (FOR UPDATE): dos aprobaciones simultáneas se serializan. */
    CuentaPorCobrarHerederos selectParaActualizar(Long idCuenta) throws Throwable;
}
