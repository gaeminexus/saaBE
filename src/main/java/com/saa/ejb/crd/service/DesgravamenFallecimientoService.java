package com.saa.ejb.crd.service;

import com.saa.ejb.crd.service.dto.FallecimientoDtos.PreviaDesgravamen;

import jakarta.ejb.Local;

/**
 * El desgravamen que paga la aseguradora por el fallecimiento del partícipe (DISENO-FALLECIMIENTO-PARTICIPE.md §1.2). Detrás de
 * {@code saa.crd.accionFallecimiento} (apagada). Esta interfaz tiene hoy la PREVIA (solo lectura): el reparto de lo recibido contra
 * la deuda a la fecha del deceso, la cuenta individual y la condonación. El registro y su aprobación por contabilidad esperan la
 * autorización de la tabla del registro.
 */
@Local
public interface DesgravamenFallecimientoService {

    /**
     * Cómo se repartiría {@code valorRecibido} sobre el préstamo: contra su saldo a la fecha del deceso, el faltante desde cesantía y
     * jubilación (no rendimientos), lo que se condonaría, y el exceso con sus destinos. No escribe nada.
     *
     * @param valorRecibido lo que pagó la aseguradora; {@code null} o 0 = solo el saldo a la fecha del deceso
     */
    PreviaDesgravamen previaDesgravamen(Long idPrestamo, Double valorRecibido) throws Throwable;
}
