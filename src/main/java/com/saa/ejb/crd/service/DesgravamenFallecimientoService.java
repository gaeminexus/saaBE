package com.saa.ejb.crd.service;

import java.util.List;

import com.saa.ejb.crd.service.dto.FallecimientoDtos.PreviaDesgravamen;
import com.saa.ejb.crd.service.dto.FallecimientoDtos.SolicitudDesgravamen;
import com.saa.model.crd.DesgravamenFallecimiento;

import jakarta.ejb.Local;

/**
 * El desgravamen que paga la aseguradora por el fallecimiento del partícipe (DISENO-FALLECIMIENTO-PARTICIPE.md §1.2). Detrás de
 * {@code saa.crd.accionFallecimiento} (apagada). La previa es de solo lectura; el registro (CRD.DSFL, tipo 1) lo hace crédito y lo
 * aprueba contabilidad: al aprobarse invoca, en la MISMA transacción, el cobro de precancelación (CBCR) con su aprobación y su proceso;
 * si un paso falla se revierte todo.
 *
 * <p>Cubierto hoy: lo recibido igual al valor a la fecha del deceso, y el faltante cubierto con la cuenta individual (cesantía y luego
 * jubilación). La condonación (ACCN) y el exceso (3 destinos) responden {@code FLUJO_NO_DISPONIBLE} al aprobar.</p>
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

    /** Registra el desgravamen (REGISTRADO): calcula y guarda el reparto, sin tocar contabilidad ni el préstamo. */
    DesgravamenFallecimiento registrar(Long idPrestamo, SolicitudDesgravamen solicitud) throws Throwable;

    /** Contabilidad aprueba: genera el cobro, lo aprueba y lo procesa en la misma transacción. Todo o nada. */
    DesgravamenFallecimiento aprobar(Long idRegistro, String usuario) throws Throwable;

    /** Rechaza un registro REGISTRADO. Motivo obligatorio. */
    DesgravamenFallecimiento rechazar(Long idRegistro, String usuario, String motivo) throws Throwable;

    /** Anula un registro REGISTRADO, o uno APROBADO reversando su cobro. Motivo obligatorio. */
    DesgravamenFallecimiento anular(Long idRegistro, String usuario, String motivo) throws Throwable;

    DesgravamenFallecimiento selectById(Long idRegistro) throws Throwable;

    List<DesgravamenFallecimiento> porEntidad(Long idEntidad) throws Throwable;

    /**
     * Registra (tipo 2, REGISTRADO) la devolución a los herederos de los aportes de carga posteriores al deceso, según el alcance. NO mueve nada:
     * al aprobar contabilidad, cada aporte se reclasifica al tipo «EXCEDENTE DE DESGRAVAMEN POR ENTREGAR» (movimiento negativo del tipo original,
     * positivo del nuevo y un asiento pasivo contra pasivo por plantilla y CTAP). Detrás de saa.crd.fallecimiento.devolverPostDeceso (apagada).
     */
    DesgravamenFallecimiento registrarDevolucionPostDeceso(Long idEntidad, com.saa.ejb.crd.service.dto.FallecimientoDtos.SolicitudDevolucionPostDeceso solicitud)
            throws Throwable;

    /** Bandeja de contabilidad: los REGISTRADO de los dos tipos, con empresa resuelta; con {@code idEmpresa} solo los de esa empresa (los que no se pudo resolver, solo sin filtro). */
    java.util.List<com.saa.ejb.crd.service.dto.FallecimientoDtos.FilaPendienteDsfl> pendientes(Long idEmpresa) throws Throwable;
}
