package com.saa.ejb.cxc.service;

import com.saa.ejb.cxp.util.DocumentosTerceroCalculo.Filtro;

import jakarta.ejb.Local;

/** Reporte de documentos por cliente en un rango de fechas de emision. Solo lectura. */
@Local
public interface ReporteDocumentosCxcService {

    /** El archivo (PDF o XLSX segun el filtro). Lanza ReporteError (404) si no hay documentos en el rango. */
    byte[] generar(Filtro filtro) throws Exception;
}
