package com.saa.ejb.crd.service;

import java.util.List;

import com.saa.ejb.cnt.service.dto.ControlCierre;

import jakarta.ejb.Local;

/**
 * L-8: control por TIPO de la provision de cartera: cada cuenta de provision de la plantilla 37 (1.3.99.05/10/15) contra la provision constituida de la G48 de su tipo
 * (Q, P, H). Complementa a {@code B17_1399_VS_G48} (el total). Solo lectura. Contrato: docs/logica-negocio/crd/L8-PROVISION-Y-1402-AL-CENTAVO.md.
 */
@Local
public interface ControlProvisionCarteraService {

    /**
     * Control {@code B17_1399_VS_G48_TIPO}: ERROR si alguna cuenta de provision difiere de la G48 de su(s) tipo(s) en mas de 0,005; ADVERTENCIA si no se pudo medir.
     * Corre en transaccion propia: si una consulta falla no marca rollback de la del semaforo ni la del candado.
     */
    List<ControlCierre> controlesCierre(Long idEmpresa, Long anio, Long mes, Long ejrdG48);
}
