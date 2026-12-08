package com.saa.ejb.crd.service;

import java.io.InputStream;
import java.time.LocalDate;

import com.saa.ejb.crd.service.dto.CesantiaDtos.PreviaCesante;
import com.saa.ejb.crd.service.dto.CesantiaDtos.ResultadoCesantia;

import jakarta.ejb.Local;

/**
 * Acciones «Pasar a cesante» y «Reintegrar a activo» del partícipe. Detrás de {@code saa.crd.accionesCesante} (apagada). Sin
 * tabla nueva: el estado va en ENTD, la fecha y el motivo de salida en PRTC (PRTCFCSL, PRTCMTSL), el documento en ADJN (tipos
 * «DOCUMENTO DE CESANTIA» y «DOCUMENTO DE REINGRESO», script semilla 430) y la bitácora en CMNT.
 */
@Local
public interface CesantiaParticipeService {

    /** Solo lectura: los préstamos vigentes (operación, saldo, cuota) y los aportes que Petro dejaría de descontar. */
    PreviaCesante previaCesante(Long idEntidad) throws Throwable;

    /**
     * ACTIVO / ACTIVO EN MORA / NUEVO → CESANTE. Documento y fecha de salida obligatorios; con préstamos vigentes exige
     * {@code confirmar = true} (se advierte, no se bloquea). Una sola transacción: estado, fecha y motivo de salida, adjunto y
     * bitácora, o nada.
     */
    ResultadoCesantia pasarACesante(Long idEntidad, LocalDate fechaSalida, String observaciones, boolean confirmar,
            InputStream archivo, String nombreArchivo, String usuario) throws Throwable;

    /**
     * CESANTE → ACTIVO (o ACTIVO EN MORA si tiene cuotas en mora). Documento, fecha de reingreso y motivo obligatorios. La
     * fecha de salida anterior queda dentro del motivo de salida y PRTCFCSL en nulo.
     */
    ResultadoCesantia reintegrarActivo(Long idEntidad, LocalDate fechaReingreso, String motivo, InputStream archivo,
            String nombreArchivo, String usuario) throws Throwable;
}
