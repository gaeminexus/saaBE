package com.saa.ejb.cnt.estructura;

import java.time.LocalDate;

import com.saa.ejb.cnt.service.EstadoPeriodoConsulta;

/**
 * Regla fija (sin propiedad): el ARCHIVO de una estructura de la Superintendencia solo se entrega con el período contable del mes
 * CERRADO (CNT.PRDO.PRDOCNCR = 1). Un mes abierto no se descarga ni como «preliminar»: la vista JSON, la validación y las G siguen
 * saliendo (no son el archivo). Lo usan {@code POST /esrp/archivo} y {@code POST /dtmt/generarArchivo}.
 */
public final class GuardaDescargaSuper {

    private GuardaDescargaSuper() {
    }

    /**
     * @return el texto del error (409) si el período del mes de {@code corte} no está cerrado; {@code null} si se puede descargar o si no hay
     *         fecha de corte (en ese caso el generador da su propio error de parámetro).
     */
    public static String mensajeSiNoCerrado(EstadoPeriodoConsulta consulta, Long idEmpresa, LocalDate corte) throws Throwable {
        if (corte == null) {
            return null;
        }
        EstadoPeriodoConsulta.EstadoPeriodo estado = consulta.estadoPeriodo(idEmpresa, corte.getYear(), corte.getMonthValue());
        if (estado != null && estado.isExiste() && estado.isCerrado()) {
            return null;
        }
        return "El período contable " + String.format("%04d-%02d", corte.getYear(), corte.getMonthValue())
            + " no está cerrado: los archivos de la Superintendencia solo se descargan con el mes cerrado"
            + " (cierre con POST /prdo/cerrar).";
    }
}
