package com.saa.ejb.crd.service;

import java.time.LocalDate;
import java.util.List;

import com.saa.ejb.crd.service.dto.AbonoSobranteFila;

import jakarta.ejb.Local;

/**
 * Abona a capital del préstamo NUEVO el sobrante que dejó {@link NovacionPendienteService} en partícipes por pagar:
 * la misma re-amortización del abono de siempre, con SOCIOS POR PAGAR (por plantilla) como contrapartida del asiento.
 */
@Local
public interface AbonoSobranteNovacionService {

    /** Marca que queda en la observación del pago y del evento; también es la guarda de idempotencia. */
    String MARCA = "Sobrante de novación regularizada";

    /** Un abono pedido: el préstamo nuevo y el valor (explícito, tomado de la respuesta de la ejecución). */
    class Abono {
        private Long idPrestamo;
        private Double valor;

        public Long getIdPrestamo() { return idPrestamo; }
        public void setIdPrestamo(Long idPrestamo) { this.idPrestamo = idPrestamo; }
        public Double getValor() { return valor; }
        public void setValor(Double valor) { this.valor = valor; }
    }

    /**
     * Cada préstamo en su propia transacción (un fallo no frena a los demás). Con {@code simular} no escribe nada.
     * Una fila por préstamo, en el orden recibido y sin repetidos.
     */
    List<AbonoSobranteFila> ejecutar(List<Abono> abonos, LocalDate fechaContable, Integer modalidad, String usuario,
            boolean simular) throws Throwable;

    /** Un préstamo, en una transacción nueva. No lanza por una regla de negocio: devuelve el motivo en la fila. */
    AbonoSobranteFila procesarUno(Long idPrestamo, Double valor, LocalDate fechaContable, Integer modalidad,
            String usuario, boolean simular) throws Throwable;
}
