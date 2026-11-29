package com.saa.ejb.crd.service;

import java.time.LocalDate;

import com.saa.ejb.crd.service.dto.VistaPreviaCascada;

import jakarta.ejb.Local;

/**
 * D11 y D16, FASE 1 (P3-e1): vistas previas de SOLO LECTURA. No escribe nada ni re-aplica ningun pago: dice que eventos posteriores serian re-aplicables en la fase 2 y cual lo impide.
 * Contrato REST: {@code GET /prst/reversoCascada/vistaPrevia/{idEvento}?idEmpresa=} y {@code GET /prst/abono/vistaPreviaPosteriores/{idPrestamo}?fecha=&idEmpresa=}.
 */
@Local
public interface VistaPreviaCascadaService {

    /** D11: el evento a reversar y los eventos vigentes POSTERIORES del prestamo, en el orden en que se re-aplicarian. */
    VistaPreviaCascada reversoEnCascada(Long idEvento, Long idEmpresa) throws Throwable;

    /** D16: los eventos vigentes del prestamo con fecha POSTERIOR a la del abono (pagos anticipados que la re-amortizacion no puede mover hoy). */
    VistaPreviaCascada abonoConPosteriores(Long idPrestamo, LocalDate fechaAbono, Long idEmpresa) throws Throwable;
}
