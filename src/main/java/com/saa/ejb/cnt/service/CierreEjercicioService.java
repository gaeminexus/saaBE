package com.saa.ejb.cnt.service;

import com.saa.ejb.cnt.service.dto.ResultadoCierreEjercicio;

import jakarta.ejb.Local;

/**
 * N-1 (auditoria 3.2, D-068, D-215): cierre del ejercicio y traslado de su resultado. Ver {@code docs/logica-negocio/cnt/N1-CIERRE-ANUAL.md}.
 */
@Local
public interface CierreEjercicioService {

    /**
     * Salda las cuentas de movimiento de los grupos 4 y 5 del ejercicio {@code anio} contra el resultado del ejercicio (3.4.03 excedente / 3.4.04 perdida) y traslada ese
     * resultado a excedentes / perdidas acumuladas (3.4.01 / 3.4.02). Dos asientos DIARIO fechados el 1 de enero de {@code anio + 1} (D-068, D-215). Cuentas por plantilla
     * (alterno 41); idempotente por marca en la observacion; por defecto simula. Con el periodo de enero cerrado no graba.
     */
    ResultadoCierreEjercicio cerrarEjercicio(Long idEmpresa, Long anio, String usuario, boolean simular) throws Throwable;
}
