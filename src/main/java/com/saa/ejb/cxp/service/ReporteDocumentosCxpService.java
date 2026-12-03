package com.saa.ejb.cxp.service;

import java.util.List;

import com.saa.ejb.cxp.service.dto.FilaDocumentoTercero;
import com.saa.ejb.cxp.util.DocumentosTerceroCalculo.Filtro;

import jakarta.ejb.Local;

/** Reporte de documentos por proveedor en un rango de fechas de emision. Solo lectura. */
@Local
public interface ReporteDocumentosCxpService {

    /** El archivo (PDF o XLSX segun el filtro). Lanza ReporteError (404) si no hay documentos en el rango. */
    byte[] generar(Filtro filtro) throws Exception;

    /** Las mismas filas que se imprimen, para la consulta en pantalla. Mismo ReporteError (400 tope, 404 sin documentos). */
    List<FilaDocumentoTercero> filas(Filtro filtro) throws Exception;
}
