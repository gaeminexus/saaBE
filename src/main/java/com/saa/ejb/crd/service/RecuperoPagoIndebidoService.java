package com.saa.ejb.crd.service;

import com.saa.ejb.crd.service.dto.ResultadoRecuperoPagoIndebido;
import com.saa.ejb.crd.service.dto.SolicitudRecuperoPagoIndebido;

import jakarta.ejb.Local;

/**
 * N-6b (D-251): recupero de pagos duplicados o sin sustento a partícipes. Se DEBITA de la cuenta individual del partícipe (cesantía personal primero, jubilación personal si no alcanza), siempre con el
 * aporte NEGATIVO en el módulo además del asiento. Es el único camino del aporte negativo: {@code AporteService.saveSingle} y {@code registrarAporte} siguen rechazándolo.
 * Ver {@code docs/logica-negocio/crd/N6-CUENTAS-INDIVIDUALES.md} §3.
 */
@Local
public interface RecuperoPagoIndebidoService {

    ResultadoRecuperoPagoIndebido recuperar(SolicitudRecuperoPagoIndebido solicitud) throws Throwable;
}
