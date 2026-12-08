package com.saa.ejb.rpr.service;

import com.saa.ejb.rpr.service.dto.ResultadoFaltantesG;

import jakarta.ejb.Local;

/**
 * L-6 (28-nov-2026) — datos del partícipe que faltan en las G de una ejecución ya generada. Se mira el DATO DE ORIGEN (ficha ENTD
 * y PRTC, EXTR, histórico de la G44), no lo grabado en la G, porque la G inventa el valor (fecha de término de la G43, 01/01/2026
 * de la G44). Los sujetos son los de las filas reales de la ejecución: CG41, CG43, CG44 y CG45. Solo lee. Diseño:
 * docs/logica-negocio/rpr/L6-DATOS-FALTANTES-ANTES-DE-GENERAR.md.
 */
@Local
public interface DatosFaltantesGService {

    /**
     * Lista los datos faltantes de la ejecución {@code codigoEjecucion}: FECHA_NACIMIENTO, GENERO y ESTADO_CIVIL (G41 y G45),
     * FECHA_INGRESO_FONDO (G41), FECHA_SALIDA (G43) y FECHA_JUBILACION (G44). Un partícipe en varias G sale una vez por campo,
     * con todas sus estructuras; orden por razón social y después por campo. Corre en su propia transacción (REQUIRES_NEW): si una
     * consulta falla, no deja la transacción del llamador en rollback-only.
     *
     * @param codigoEjecucion Código de la ejecución (RPR.EJRC)
     * @return el resultado; sin faltantes si no falta nada
     * @throws Throwable si no se puede leer
     */
    ResultadoFaltantesG listar(Long codigoEjecucion) throws Throwable;
}
