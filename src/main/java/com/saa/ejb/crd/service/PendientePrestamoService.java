package com.saa.ejb.crd.service;

import java.time.LocalDate;

import com.saa.ejb.crd.service.dto.PendientePrestamoALaFecha;

import jakarta.ejb.Local;

/** Consulta de lo que un cobro aplicaria a un prestamo con una fecha de pago dada. SOLO LECTURA. */
@Local
public interface PendientePrestamoService {

    /**
     * @param idPrestamo PRSTCDGO
     * @param fecha      fecha de pago; {@code null} = hoy
     * @return pendiente por cuota y totales, con la mora recalculada a {@code fecha}; {@code null} si no existe el prestamo
     */
    PendientePrestamoALaFecha pendienteALaFecha(Long idPrestamo, LocalDate fecha) throws Throwable;
}
