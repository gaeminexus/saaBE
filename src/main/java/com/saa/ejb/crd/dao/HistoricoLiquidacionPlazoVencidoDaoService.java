package com.saa.ejb.crd.dao;

import java.util.List;

import com.saa.basico.util.EntityDao;
import com.saa.model.crd.HistoricoLiquidacionPlazoVencido;

import jakarta.ejb.Local;

@Local
public interface HistoricoLiquidacionPlazoVencidoDaoService extends EntityDao<HistoricoLiquidacionPlazoVencido> {

    /**
     * Las liquidaciones reemplazadas de una declaración, de la versión 1 en adelante.
     *
     * @param idDeclaracion código de la declaración (CRD.PLVN)
     * @return filas de CRD.LQPV (vacía si nunca se reliquidó)
     * @throws Throwable Si ocurre un error
     */
    List<HistoricoLiquidacionPlazoVencido> selectByDeclaracion(Long idDeclaracion) throws Throwable;
}
