package com.saa.ejb.crd.service;

import java.util.List;

import com.saa.ejb.crd.service.dto.DescuentoIndebidoFila;
import com.saa.ejb.crd.service.dto.SolicitudMarcaDescuento;

import jakarta.ejb.Local;

/**
 * D18 (P3-e1): listado y marca de filas de una carga Petro/ARCH cuyo descuento es INDEBIDO o es un PAGO DE MAS, con el asiento de reclasificación.
 * Contrato REST: {@code GET /cargaArchivoPetro/descuentoIndebido/{idCarga}?todas=} y {@code POST /cargaArchivoPetro/descuentoIndebido/marcar}.
 */
@Local
public interface DescuentoIndebidoPetroService {

    /** Las filas candidatas de la carga (o todas las descontadas con {@code todas}), con su marca actual. Solo lectura. */
    List<DescuentoIndebidoFila> listar(Long idCarga, boolean todas) throws Throwable;

    /** Marca la fila con su destino y genera el asiento de reclasificación. Una sola vez por fila. */
    DescuentoIndebidoFila marcar(SolicitudMarcaDescuento solicitud) throws Throwable;
}
