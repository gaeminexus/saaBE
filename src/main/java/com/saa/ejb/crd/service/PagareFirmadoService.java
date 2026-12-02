package com.saa.ejb.crd.service;

import java.util.Map;

import jakarta.ejb.Local;

/** Firma del pagare de un prestamo aprobado (sql/447, contrato crd/API-PAGARE-FIRMADO.md). */
@Local
public interface PagareFirmadoService {

    /** Registra la firma: exige APROBADO, un adjunto vigente PAGARE_FIRMADO y una fecha valida. */
    Map<String, Object> registrar(Long idPrestamo, String usuario, java.time.LocalDate fechaFirma) throws Throwable;

    /** Anula el registro mientras la orden de desembolso no se haya pagado. */
    Map<String, Object> anular(Long idPrestamo, String usuario, String motivo) throws Throwable;

    /** {registrado, fechaFirma, usuario, fechaRegistro, idAdjunto, nombreArchivo}. */
    Map<String, Object> consultar(Long idPrestamo) throws Throwable;

    /** El candado de Tesoreria: null si se puede pagar la orden de desembolso de ese prestamo; si no, el motivo. */
    String errorParaDesembolso(Long idPrestamo) throws Throwable;
}
