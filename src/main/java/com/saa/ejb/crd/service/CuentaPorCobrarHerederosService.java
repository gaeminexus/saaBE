package com.saa.ejb.crd.service;

import java.util.List;

import com.saa.ejb.crd.service.dto.CuentaPorCobrarDtos.AccionMovimiento;
import com.saa.ejb.crd.service.dto.CuentaPorCobrarDtos.DetalleCuenta;
import com.saa.ejb.crd.service.dto.CuentaPorCobrarDtos.FilaPendienteMovimiento;
import com.saa.ejb.crd.service.dto.CuentaPorCobrarDtos.ResumenAntiguedad;
import com.saa.ejb.crd.service.dto.CuentaPorCobrarDtos.SolicitudCastigo;
import com.saa.ejb.crd.service.dto.CuentaPorCobrarDtos.SolicitudCompensacion;
import com.saa.ejb.crd.service.dto.CuentaPorCobrarDtos.SolicitudPago;
import com.saa.model.crd.CuentaPorCobrarHerederos;
import com.saa.model.crd.DesgravamenFallecimiento;
import com.saa.model.crd.MovimientoCuentaPorCobrarHerederos;

import jakarta.ejb.Local;

/**
 * La cuenta por cobrar a los herederos (DISENO-FALLECIMIENTO-PARTICIPE.md §6 y §6.1): nace al aprobar un desgravamen con faltante (la crea
 * {@code DesgravamenFallecimientoService}, en la misma transacción) y se mueve con pagos, compensaciones y castigos que registra crédito o contabilidad y
 * aprueba contabilidad. Todo detrás de {@code saa.crd.fallecimiento.cuentaPorCobrarHerederos} (apagada).
 */
@Local
public interface CuentaPorCobrarHerederosService {

    /** La crea el desgravamen aprobado: valor y saldo = el faltante; la empresa y el asiento son los del cobro de precancelación. */
    CuentaPorCobrarHerederos crear(DesgravamenFallecimiento registro, double valor, java.time.LocalDate fechaOrigen, Long idEmpresa, Long idAsiento, String usuario) throws Throwable;

    /** Anula la cuenta de un registro de desgravamen que se anula; solo si no tiene movimientos vigentes (registrados o aprobados). */
    void anularPorRegistro(Long idRegistro, String usuario, String motivo) throws Throwable;

    MovimientoCuentaPorCobrarHerederos registrarPago(Long idCuenta, SolicitudPago solicitud) throws Throwable;

    MovimientoCuentaPorCobrarHerederos registrarCompensacion(Long idCuenta, SolicitudCompensacion solicitud) throws Throwable;

    MovimientoCuentaPorCobrarHerederos registrarCastigo(Long idCuenta, SolicitudCastigo solicitud) throws Throwable;

    /** Aprueba un movimiento: genera su asiento (y, en la compensación, el movimiento negativo del aporte) y baja el saldo, todo en la misma transacción. */
    MovimientoCuentaPorCobrarHerederos aprobar(Long idMovimiento, String usuario) throws Throwable;

    MovimientoCuentaPorCobrarHerederos rechazar(Long idMovimiento, String usuario, String motivo) throws Throwable;

    /** Anula un movimiento registrado o aprobado; el aprobado reversa su asiento y devuelve el saldo. */
    MovimientoCuentaPorCobrarHerederos anular(Long idMovimiento, String usuario, String motivo) throws Throwable;

    DetalleCuenta detalle(Long idCuenta) throws Throwable;

    List<CuentaPorCobrarHerederos> porEntidad(Long idEntidad) throws Throwable;

    /** La cuenta viva de un registro de desgravamen, o {@code null}. */
    CuentaPorCobrarHerederos porRegistro(Long idRegistro) throws Throwable;

    /** El saldo vigente por tramo de antigüedad; con {@code idEmpresa}, solo esa empresa. */
    ResumenAntiguedad antiguedad(Long idEmpresa) throws Throwable;

    /** Bandeja de contabilidad: los movimientos REGISTRADO; con {@code idEmpresa}, solo los de esa empresa. */
    List<FilaPendienteMovimiento> pendientes(Long idEmpresa) throws Throwable;

    /** La lista general de la pantalla: las cuentas VIGENTES con su partícipe, saldo, fecha de origen y tramo de antigüedad; con {@code idEmpresa}, solo esa empresa. */
    List<com.saa.ejb.crd.service.dto.CuentaPorCobrarDtos.FilaVigente> vigentes(Long idEmpresa) throws Throwable;
}
