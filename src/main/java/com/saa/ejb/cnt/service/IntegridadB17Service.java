package com.saa.ejb.cnt.service;

import java.time.LocalDate;

import com.saa.ejb.cnt.service.dto.ControlCierre;

import jakarta.ejb.Local;

/**
 * L-7: control {@code B17_OFICIAL} del semaforo: integridad del archivo B17 que se presenta (reglas en {@link ReglaIntegridadB17}). Genera el B17 con el mismo servicio
 * que {@code POST /esrp/archivo} ({@code EstructuraReporteService.generar}) y valida SU contenido, no recalcula por otra via. Contrato:
 * docs/logica-negocio/cnt/L7-INTEGRIDAD-B17.md.
 */
@Local
public interface IntegridadB17Service {

    /**
     * ERROR con cada falla (regla, cuenta y valor); ADVERTENCIA solo por la regla de diciembre pendiente; ERROR «no se pudo generar el B17» si no se puede armar.
     * Nunca lanza; corre en transaccion propia (solo lee).
     */
    ControlCierre controlIntegridad(Long idEmpresa, LocalDate corte);
}
