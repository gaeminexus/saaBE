package com.saa.ejb.crd.service;

import java.time.LocalDate;
import java.util.List;

import com.saa.ejb.crd.service.dto.NovacionPendienteFila;

import jakarta.ejb.Local;

/**
 * Regulariza préstamos de novación que se desembolsaron con la entrega normal (por haber fallado la regla de novación
 * el día del desembolso) y dejaron vivo el préstamo anterior: revierte el asiento de entrega y ejecuta la novación con
 * la fecha contable dada. El sobrante (valor de sustitución fijado − valor real a la fecha) queda en partícipes por
 * pagar; el proceso no devuelve ni abona nada.
 */
@Local
public interface NovacionPendienteService {

    /** Con este texto empieza la observación que deja la regularización; el abono del sobrante lo busca. */
    String TEXTO_REGULARIZACION = "Novación ejecutada por regularización";

    /**
     * Procesa cada préstamo en su propia transacción (un fallo no frena a los demás). Con {@code simular} no escribe
     * nada. Devuelve una fila por préstamo, en el orden recibido y sin repetidos.
     */
    List<NovacionPendienteFila> ejecutar(List<Long> idsPrestamo, LocalDate fechaContable, String usuario, boolean simular)
            throws Throwable;

    /** Un préstamo, en una transacción nueva. No lanza por una regla de negocio: devuelve el motivo en la fila. */
    NovacionPendienteFila procesarUno(Long idPrestamo, LocalDate fechaContable, String usuario, boolean simular)
            throws Throwable;
}
