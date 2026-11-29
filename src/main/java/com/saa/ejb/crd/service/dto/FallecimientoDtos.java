package com.saa.ejb.crd.service.dto;

import java.util.ArrayList;
import java.util.List;

import com.saa.model.crd.Adjunto;
import com.saa.model.crd.Entidad;

/** Contrato del fallecimiento del partícipe (campos públicos: Jackson los serializa tal cual). */
public final class FallecimientoDtos {

    private FallecimientoDtos() {
    }

    public static class PrestamoAlDeceso {
        public Long idPrestamo;
        /** Número de operación (idAsoprep). */
        public Long idAsoprep;
        public String producto;
        public Long estado;
        /** Saldo a la fecha del deceso: capital, interés, mora, desgravamen y seguro de incendio hasta esa fecha. */
        public double capital;
        public double interes;
        public double mora;
        public double desgravamen;
        public double seguroIncendio;
        public double total;
    }

    public static class AporteDelFallecido {
        public Long idTipoAporte;
        public String nombre;
        public Double saldo;
        /** CESANTIA, JUBILACION, RENDIMIENTO (se queda en la cuenta), POR_ENTREGAR (sepelio, tipo 27) u OTRO. */
        public String clase;
    }

    public static class BeneficiarioResumen {
        public Long idBeneficiario;
        public String nombre;
        public java.math.BigDecimal porcentaje;
    }

    /** GET /entd/{id}/previaFallecimiento: solo lectura. */
    public static class PreviaFallecimiento {
        public Long idEntidad;
        public Long estadoActual;
        public boolean puede;
        public String motivo;
        /** Fecha del deceso con la que se calculó el saldo (la que vino, o hoy). */
        public java.time.LocalDate fechaDeceso;
        public List<PrestamoAlDeceso> prestamosVivos = new ArrayList<PrestamoAlDeceso>();
        public double totalDeudaAlDeceso;
        public List<AporteDelFallecido> aportes = new ArrayList<AporteDelFallecido>();
        public List<BeneficiarioResumen> beneficiarios = new ArrayList<BeneficiarioResumen>();
        public boolean sepelioRegistrado;
        public List<String> advertencias = new ArrayList<String>();
    }

    public static class ResultadoFallecimiento {
        public Entidad entidad;
        public Adjunto acta;
        public Long estadoAnterior;
        public Long estadoNuevo;
        public int prestamosVivos;
        public List<String> advertencias = new ArrayList<String>();
    }

    /** GET /prst/{id}/previaDesgravamen: el reparto de lo que paga la aseguradora; solo lectura. */
    public static class PreviaDesgravamen {
        public Long idPrestamo;
        public Long idAsoprep;
        public Long idEntidad;
        public java.time.LocalDate fechaDeceso;
        /** Precancelación a la fecha del deceso: capital + interés hasta esa fecha (sin mora si el préstamo está congelado). */
        public double valorADeceso;
        public double capitalADeceso;
        public double interesADeceso;
        public double recibido;
        /** Lo recibido que se aplica al préstamo. */
        public double aplicadoDesgravamen;
        public double saldoCesantia;
        public double saldoJubilacion;
        public double desdeCesantia;
        public double desdeJubilacion;
        public double condonar;
        public double limiteCondonacion;
        public boolean requiereDecisionEscrita;
        public double exceso;
        /** Lo que Petro descontó sobre ESTE préstamo después del deceso (de la detección): reduce lo que debe y por eso aparece en el exceso. */
        public double excesoPorDescuentosPosterioresAlDeceso;
        /** Destinos posibles del exceso, solo si lo hay. */
        public List<String> destinosExceso = new ArrayList<String>();
        public List<String> advertencias = new ArrayList<String>();
    }

    /** Un descuento de carga Petro posterior al deceso. */
    public static class DescuentoPostDeceso {
        /** PAGO (PGPR de un préstamo) o APORTE (APRT de un tipo de aporte). */
        public String clase;
        public Long id;
        public Long idPrestamo;
        public Long idAsoprep;
        public Long idTipoAporte;
        public String tipoAporte;
        public Long idCarga;
        public java.time.LocalDateTime fecha;
        public double valor;
        /** Días después del deceso. */
        public long diasDespuesDelDeceso;
    }

    /** GET /entd/{id}/descuentosPostDeceso: solo lectura. */
    public static class DescuentosPostDeceso {
        public Long idEntidad;
        public java.time.LocalDate fechaDeceso;
        public List<DescuentoPostDeceso> descuentos = new ArrayList<DescuentoPostDeceso>();
        public double totalPagos;
        public double totalAportes;
        public double total;
        public List<String> advertencias = new ArrayList<String>();
    }

    /** Cuerpo de POST /prst/{id}/aplicarDesgravamen. */
    public static class SolicitudDesgravamen {
        public Double valorRecibido;
        public java.time.LocalDate fechaCredito;
        public Long idCuentaBancaria;
        public String referencia;
        public String rutaRespaldo;
        /** OTRO_PRESTAMO, BENEFICIARIOS u OTROS_INGRESOS: obligatorio si lo recibido excede el saldo. */
        public String destinoExceso;
        public Long idPrestamoDestino;
        public String usuarioResponsable;
        public String motivoCondonacion;
        public Long idAdjuntoDecision;
        public String observacion;
        public String usuario;
    }

    /** Cuerpo de aprobar, rechazar y anular un registro. */
    public static class AccionDesgravamen {
        public String usuario;
        public String motivo;
    }

    /** Cuerpo de POST /dsfl/postDeceso/{idEntidad}: los aportes de carga posteriores al deceso que se devuelven a los herederos. */
    public static class SolicitudDevolucionPostDeceso {
        /** TODO_POSTERIOR o SOLO_DESPUES_DEL_DESGRAVAMEN: OBLIGATORIO, sin valor por defecto. */
        public String alcance;
        public List<Long> idsAporte = new ArrayList<Long>();
        public String observacion;
        public String usuario;
    }
}
