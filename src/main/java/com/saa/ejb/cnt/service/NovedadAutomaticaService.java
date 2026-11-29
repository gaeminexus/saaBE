package com.saa.ejb.cnt.service;

import com.saa.ejb.cnt.service.dto.ResultadoNovedadAutomatica;
import com.saa.ejb.cnt.service.dto.SolicitudNovedadAutomatica;

import jakarta.ejb.Local;

/**
 * C25-auto: servicio estable para crear UNA novedad del seguimiento (C25) desde un flujo de negocio (N-4b exception del cierre de cartera, N-14 excedente de Petro, C52 saldo contrario).
 * Se apoya en {@code SeguimientoNovedadService#cargarLote} (la unica entrada de creacion del seguimiento) con un lote de una novedad en BORRADOR.
 * <ul>
 * <li>Detras de {@code saa.novedades.c25Automatica}, apagada: apagada no hace nada ({@code desactivada}).</li>
 * <li><b>Nunca lanza</b> y nunca deshace la operacion del llamador: la fachada suspende la transaccion del llamador, crea en una transaccion NUEVA y atrapa toda falla; el resultado dice
 * «novedad no creada: ...; abrala a mano con el codigo X».</li>
 * <li><b>Idempotente</b> por clave: la misma clave no crea una segunda novedad (reintentos y re-procesos).</li>
 * </ul>
 */
@Local
public interface NovedadAutomaticaService {

    ResultadoNovedadAutomatica crear(SolicitudNovedadAutomatica solicitud);
}
