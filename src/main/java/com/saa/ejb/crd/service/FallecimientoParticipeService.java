package com.saa.ejb.crd.service;

import java.io.InputStream;
import java.time.LocalDate;

import com.saa.ejb.crd.service.dto.FallecimientoDtos.PreviaFallecimiento;
import com.saa.ejb.crd.service.dto.FallecimientoDtos.ResultadoFallecimiento;

import jakarta.ejb.Local;

/**
 * Registro del fallecimiento del partícipe (DISENO-FALLECIMIENTO-PARTICIPE.md §1.1). Detrás de {@code saa.crd.accionFallecimiento}
 * (apagada). Sin tabla nueva: el estado 5 en ENTD, la fecha y la causa del deceso en PRTC (PRTCFCHF, PRTCCSFL), el acta en ADJN
 * (tipo «ACTA DE DEFUNCION», semilla 432) y la bitácora en CMNT.
 */
@Local
public interface FallecimientoParticipeService {

    /**
     * Solo lectura: los préstamos vivos con su saldo a la fecha del deceso, los aportes por tipo (cesantía, jubilación,
     * rendimientos, por entregar) y los beneficiarios. Advierte si no tiene beneficiarios activos o ya tiene sepelio.
     *
     * @param fechaDeceso la fecha con la que se calcula el saldo; {@code null} = hoy
     */
    PreviaFallecimiento previaFallecimiento(Long idEntidad, LocalDate fechaDeceso) throws Throwable;

    /**
     * Pasa al partícipe a CESANTE_FALLECIDO (5) desde cualquier estado vivo. Acta de defunción y fecha del deceso obligatorias.
     * Una sola transacción: estado, fecha y causa del deceso, adjunto y bitácora, o nada.
     */
    ResultadoFallecimiento registrarFallecimiento(Long idEntidad, LocalDate fechaDeceso, String causa, String observaciones,
            InputStream archivo, String nombreArchivo, String usuario) throws Throwable;
}
