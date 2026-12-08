package com.saa.ejb.crd.service.dto;

import java.util.ArrayList;
import java.util.List;

import com.saa.model.crd.CuentaPorCobrarHerederos;
import com.saa.model.crd.MovimientoCuentaPorCobrarHerederos;

/** Contrato de la cuenta por cobrar a los herederos (campos públicos: Jackson los serializa tal cual). */
public final class CuentaPorCobrarDtos {

    private CuentaPorCobrarDtos() {
    }

    /** Cuerpo de POST /cphd/{id}/pago: los herederos pagan (banco contra la cuenta por cobrar). */
    public static class SolicitudPago {
        public Double valor;
        /** Fecha contable del pago (yyyy-MM-dd); por defecto hoy; no futura ni de un mes cerrado. */
        public java.time.LocalDate fecha;
        public Long idCuentaBancaria;
        public String referencia;
        public String rutaRespaldo;
        public String usuario;
    }

    /** Cuerpo de POST /cphd/{id}/compensacion: se descuenta de lo que se iba a entregar a los herederos (solo «EXCEDENTE DE DESGRAVAMEN POR ENTREGAR»). */
    public static class SolicitudCompensacion {
        public Double valor;
        public java.time.LocalDate fecha;
        /** El tipo por entregar; por defecto «EXCEDENTE DE DESGRAVAMEN POR ENTREGAR». El sepelio responde SEPELIO_NO_COMPENSABLE. */
        public Long idTipoAporte;
        public String usuario;
    }

    /** Cuerpo de POST /cphd/{id}/castigo: salida de lo incobrable, con la decisión escrita completa. */
    public static class SolicitudCastigo {
        /** Por defecto, todo el saldo. */
        public Double valor;
        public java.time.LocalDate fecha;
        public Long idAdjuntoDecision;
        public String usuarioResponsable;
        public String motivo;
        public String usuario;
    }

    /** Cuerpo de aprobar, rechazar y anular un movimiento. */
    public static class AccionMovimiento {
        public String usuario;
        public String motivo;
    }

    /** GET /cphd/getId/{id}: la cuenta, sus movimientos y lo calculado (antigüedad y saldo disponible). */
    public static class DetalleCuenta {
        public CuentaPorCobrarHerederos cuenta;
        public List<MovimientoCuentaPorCobrarHerederos> movimientos = new ArrayList<MovimientoCuentaPorCobrarHerederos>();
        public String nombreParticipe;
        public String cedulaParticipe;
        public Long idAsoprep;
        public long antiguedadDias;
        public String tramoAntiguedad;
        /** Lo registrado y todavía sin aprobar (reserva saldo). */
        public double comprometido;
        /** Saldo − comprometido: lo que todavía se puede mover. */
        public double saldoDisponible;
    }

    public static class TramoAntiguedad {
        public String tramo;
        public int cuentas;
        public double saldo;
    }

    /** GET /cphd/antiguedad?idEmpresa=: el saldo vigente por tramo de antigüedad. */
    public static class ResumenAntiguedad {
        public Long idEmpresa;
        public List<TramoAntiguedad> tramos = new ArrayList<TramoAntiguedad>();
        public int totalCuentas;
        public double totalSaldo;
    }

    /** Una fila de la bandeja de contabilidad (GET /cphd/pendientes): un movimiento REGISTRADO. */
    public static class FilaPendienteMovimiento {
        public Long id;
        public Long idCuenta;
        public Long tipoMovimiento;
        public String tipo;
        public Long idEntidad;
        public String nombreParticipe;
        public String cedulaParticipe;
        public double valor;
        public java.time.LocalDate fecha;
        public String usuarioRegistro;
        public java.time.LocalDateTime fechaRegistro;
        public Long idEmpresa;
    }

    /** Una fila de la lista general de la pantalla (GET /cphd/vigentes): una cuenta VIGENTE con su partícipe y su antigüedad. */
    public static class FilaVigente {
        public Long id;
        public Long idRegistro;
        public Long idEntidad;
        public String nombreParticipe;
        public String cedulaParticipe;
        public Long idPrestamo;
        public Long idAsoprep;
        public double valorOriginal;
        public double saldo;
        public java.time.LocalDate fechaOrigen;
        public long antiguedadDias;
        public String tramoAntiguedad;
        public Long idEmpresa;
    }
}
