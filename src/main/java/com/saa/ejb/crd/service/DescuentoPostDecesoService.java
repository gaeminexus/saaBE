package com.saa.ejb.crd.service;

import com.saa.ejb.crd.service.dto.FallecimientoDtos.DescuentosPostDeceso;

import jakarta.ejb.Local;

/**
 * Lo que Petro sigue descontando después del fallecimiento (DISENO-FALLECIMIENTO-PARTICIPE.md §1.3). Detrás de
 * {@code saa.crd.accionFallecimiento} (apagada). Hoy solo la DETECCIÓN, de solo lectura: los pagos de préstamo (PGPR con carga, no
 * anulados) y los aportes positivos de carga cuya fecha es posterior al día del deceso.
 */
@Local
public interface DescuentoPostDecesoService {

    /** Solo lectura. El partícipe tiene que estar registrado como fallecido (con su fecha de deceso). */
    DescuentosPostDeceso detectar(Long idEntidad) throws Throwable;
}
