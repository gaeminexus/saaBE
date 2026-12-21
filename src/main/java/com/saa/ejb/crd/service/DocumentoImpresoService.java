package com.saa.ejb.crd.service;

import java.util.Map;

import com.saa.basico.util.EntityService;
import com.saa.model.crd.DocumentoImpreso;
import com.saa.model.crd.Prestamo;

import jakarta.ejb.Local;

@Local
public interface DocumentoImpresoService extends EntityService<DocumentoImpreso> {

    /** Los documentos que se imprimen con una solicitud, según su monto (ver el contrato en API-DOCUMENTOS-IMPRESOS-POR-MONTO.md). Solo lectura. */
    Map<String, Object> aplicablesDeSolicitud(Long idSolicitud) throws Throwable;

    /** Los documentos que se imprimen con un préstamo, según su monto. Solo lectura. */
    Map<String, Object> aplicablesDePrestamo(Long idPrestamo) throws Throwable;

    /** ¿El tipo de adjunto es el firmado exigido de algún documento aplicable a una solicitud (fila activa, exigeFirmado = 1, aplica S o A)? Solo lectura. */
    boolean esFirmadoExigidoDeSolicitud(Long idTipoAdjunto) throws Throwable;

    /**
     * Motivo por el que NO se puede aprobar el préstamo por falta de un documento firmado, o null si se puede. Siempre null con
     * {@code saa.crd.licitudFondosAntesDeAprobar} apagada.
     */
    String errorAlAprobar(Prestamo prestamo) throws Throwable;
}
