package com.saa.ejb.crd.service;

import com.saa.ejb.crd.service.dto.ResultadoNormalizacionSaldoOtros;

import jakarta.ejb.Local;

/**
 * N-5 (auditoria C03): herramienta de la normalizacion C35-02 del {@code DTPRSLOT} sin respaldo, que destraba el bloqueo del cierre de cartera
 * ({@code exigeSaldoOtrosRespaldado}) sin el SQL manual. Ver {@code docs/logica-negocio/crd/N5-NORMALIZAR-SALDO-OTROS.md}.
 */
@Local
public interface NormalizacionSaldoOtrosService {

    /**
     * Lista (simular) o normaliza las cuotas con {@code DTPRSLOT} sin respaldo del mes {@code anio-mes}, con LA MISMA consulta que usa el bloqueo del cierre
     * ({@code CierreCarteraDaoService#selectSaldoOtrosSinRespaldo}). Aplicar exige usuario valido y motivo, y un mes cuya cartera no este cerrada; es idempotente.
     */
    ResultadoNormalizacionSaldoOtros normalizar(Long idEmpresa, Long anio, Long mes, String usuario, String motivo, boolean simular) throws Throwable;

    /**
     * Reverso (C35-02b): restaura desde {@code CRD.HDTP} (motivo SLOT_SIN_RESPALDO_C35, sin evento) el {@code DTPRSLOT} de las cuotas de un prestamo, solo donde nadie lo toco despues, y
     * borra ese rastro. Por defecto simula.
     */
    ResultadoNormalizacionSaldoOtros reversar(Long idEmpresa, Long idPrestamo, String usuario, String motivo, boolean simular) throws Throwable;
}
