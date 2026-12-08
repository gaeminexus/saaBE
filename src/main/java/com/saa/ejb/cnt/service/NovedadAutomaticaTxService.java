package com.saa.ejb.cnt.service;

import com.saa.ejb.cnt.service.dto.ResultadoNovedadAutomatica;
import com.saa.ejb.cnt.service.dto.SolicitudNovedadAutomatica;

import jakarta.ejb.Local;

/** C25-auto: la parte que escribe, en su propia transaccion ({@code REQUIRES_NEW}). Solo la llama {@link NovedadAutomaticaService}. */
@Local
public interface NovedadAutomaticaTxService {

    ResultadoNovedadAutomatica crearEnNuevaTransaccion(SolicitudNovedadAutomatica solicitud) throws Exception;
}
