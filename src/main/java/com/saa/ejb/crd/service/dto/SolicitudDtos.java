package com.saa.ejb.crd.service.dto;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import com.saa.model.crd.Adjunto;
import com.saa.model.crd.AprobacionPrestamo;
import com.saa.model.crd.Comentario;
import com.saa.model.crd.GarantePrestamo;
import com.saa.model.crd.PerfilEconomico;
import com.saa.model.crd.RequisitosPrestamo;
import com.saa.model.crd.SolicitudDetalle;
import com.saa.model.crd.SolicitudEvento;
import com.saa.model.crd.SolicitudPrestamo;

/**
 * Contrato de /rest/slpr (módulo de solicitudes). Los campos son públicos: Jackson los serializa tal cual y el FE recibe
 * exactamente estos nombres.
 */
public final class SolicitudDtos {

    private SolicitudDtos() {
    }

    /** Cuerpo de las acciones del ciclo (aprobar, rechazar, devolver, desistir, excepción, informe legal). */
    public static class AccionSolicitud {
        public String usuario;
        public String motivo;
        public String observacion;
        public String numeroActa;
        public java.time.LocalDate fechaActa;
        public Long idEmpresa;
        public java.time.LocalDate fechaContable;
        public Boolean vigente;
        public Boolean cubreMonto;
    }

    /** Respuesta de aprobar: la solicitud, y si el último nivel aprobó, el préstamo que nació. */
    public static class ResultadoAprobacionSolicitud {
        public SolicitudPrestamo solicitud;
        public boolean aprobacionCompleta;
        public Long nivelAprobado;
        public Integer totalNiveles;
        public String siguienteNivel;
        public String mensaje;
        /** Solo con la aprobación completa. */
        public Long idPrestamo;
        public Long idAsoprep;
        public Long estadoPrestamo;
    }

    /** La tabla simulada y su resumen. */
    public static class SimulacionSolicitud {
        public SolicitudPrestamo solicitud;
        public List<SolicitudDetalle> cuotas = new ArrayList<SolicitudDetalle>();
        public Double valorCuota;
        public Double totalInteres;
        public Double totalPrestamo;
        public LocalDateTime fechaUltimaCuota;
    }

    /** Resultado de evaluar el otorgamiento del deudor y de cada garante (la foto que se guarda). */
    public static class EvaluacionSolicitud {
        public Long idSolicitud;
        public LocalDateTime fecha;
        public EvaluacionOtorgamiento deudor;
        public List<EvaluacionGarante> garantes = new ArrayList<EvaluacionGarante>();
        /** {@code true} si la evaluación del deudor pasa (capacidad, cupo y remuneración). */
        public boolean pasa;
        public boolean hayExcepcion;
        /** Mensaje de lo que impide avanzar, o {@code null}. */
        public String impedimento;
    }

    public static class EvaluacionGarante {
        public Long idGarante;
        public Long idEntidad;
        public String nombre;
        public EvaluacionOtorgamiento evaluacion;
    }

    public static class CifraEstado {
        public Long estado;
        public String nombre;
        public long cantidad;
        public double monto;
    }

    public static class TiempoPromedio {
        public String clave;
        public long muestras;
        public double diasPromedio;
    }

    public static class Pendiente {
        public Long idSolicitud;
        public Long idEntidad;
        /** Login (SCP.PJRQ) de quien ingresó la solicitud. */
        public String usuarioRegistro;
        public Double monto;
        public LocalDateTime fechaEnvio;
        public long dias;
    }

    /** Dashboard: conteos por estado, montos y tiempos, en un período. */
    public static class ResumenSolicitudes {
        public java.time.LocalDate desde;
        public java.time.LocalDate hasta;
        public long total;
        public List<CifraEstado> porEstado = new ArrayList<CifraEstado>();
        public Map<String, Long> porOperacion = new LinkedHashMap<String, Long>();
        public Map<String, Long> porCanal = new LinkedHashMap<String, Long>();
        public double montoSolicitado;
        public double montoAprobado;
        public List<TiempoPromedio> tiempoPorEstado = new ArrayList<TiempoPromedio>();
        public List<TiempoPromedio> tiempoPorNivel = new ArrayList<TiempoPromedio>();
        public List<Pendiente> pendientesMasViejas = new ArrayList<Pendiente>();
    }

    public static class Alerta {
        public String codigo;
        /** VERDE cumple, AMBAR a revisar, ROJO bloquea. */
        public String nivel;
        public String mensaje;

        public Alerta(String codigo, String nivel, String mensaje) {
            this.codigo = codigo;
            this.nivel = nivel;
            this.mensaje = mensaje;
        }
    }

    public static class AporteResumen {
        public Long idTipoAporte;
        public String nombre;
        public Double saldo;
    }

    /** Un aporte del historial: el mes (yyyy-MM), el tipo y lo aportado en ese mes. */
    public static class AporteMes {
        public String mes;
        public Long idTipoAporte;
        public String tipo;
        public double valor;
    }

    public static class PrestamoResumen {
        public Long idPrestamo;
        public Long idAsoprep;
        public String producto;
        public Long estado;
        public Double monto;
        /** Valor original del préstamo (PRSTTTPR, el que usa el PDF del dash); no cambia {@code monto}. El FE lee montoOriginal ?? monto. */
        public Double montoOriginal;
        public Double saldoCapital;
        public Double saldoTotal;
        public Long cuotasEnMora;
        public Double valorCuota;
        public Long diasVencido;
        /** Calificación de riesgo (A1, B, ...) de {@code CalificacionRiesgoService} con los días vencidos de hoy y la escala vigente del producto; {@code null} si el producto no tiene escala. */
        public String calificacion;
        public Double porcentajeProvision;
        /** La fecha a la que se calificó (hoy): los días vencidos son los que dejó el último proceso de mora. */
        public LocalDate calificacionFecha;
    }

    public static class AnteriorResumen {
        public Long idSolicitud;
        public Long estado;
        public String estadoNombre;
        public Double monto;
        public LocalDateTime fecha;
    }

    /** Cuotas vencidas en una ventana de meses, según la fecha de los PAGOS (no la de la cuota: ver ReglaComportamientoPago). */
    public static class ComportamientoPago {
        public int ventanaMeses;
        public int diasGracia;
        public long cuotasEnVentana;
        public long aTiempo;
        public long atrasadasPagadas;
        public long vencidasImpagas;
        /** Pagadas sin ningún pago registrado: no se pueden juzgar y no entran al porcentaje. */
        public long sinFechaDePago;
        public Double porcentajeATiempo;
        public double diasPromedioDeAtraso;
        public long maximoDiasDeAtraso;
    }

    public static class ParticipeComite {
        public Long idEntidad;
        public String nombre;
        /** Cédula completa: el FE la enmascara en modo presentación. */
        public String identificacion;
        public String telefono;
        public String correo;
        public Long idEstado;
        public Long idFilial;
        /** El estado del partícipe en texto (ACTIVO, JUBILADO APORTANTE, ...). */
        public String estadoNombre;
        /** La condición: ACTIVO (en servicio), JUBILADO, CESANTE, CESANTE DESAFILIADO o FALLECIDO. */
        public String condicion;
        /** La filial (la empresa de la que es partícipe) en texto. */
        public String nombreFilial;
        /** Fecha de ingreso al fondo (PRTC.PRTCFCIF, de la última ficha); {@code null} si no la tiene. */
        public LocalDate fechaIngresoFondo;
        /** Años cumplidos de afiliación al fondo (desde {@code fechaIngresoFondo}); {@code null} si no hay fecha. */
        public Integer antiguedadAnios;
        /** Fecha de nacimiento (ENTD.ENTDFCNC, texto interpretado); {@code null} si no existe o no se entiende. */
        public LocalDate fechaNacimiento;
        /** Años cumplidos; {@code null} si no hay fecha de nacimiento. */
        public Integer edad;
        public Double remuneracion;
        /** Total de egresos mensuales de la ficha (PRTC.PRTCTTEG); null = vacío = 0. Se resta de la base de la capacidad. */
        public Double egresos;
        /** El porcentaje de la remuneración que fija la capacidad de pago (ParametroOtorgamiento), p. ej. 0.5: el FE no debe cablearlo. */
        public double porcentajeCapacidadPago;
        /** El porcentaje de la cuenta individual que fija el cupo (ParametroOtorgamiento), p. ej. 1.0. */
        public double porcentajeCupoCuentaIndividual;
        /** Aportes de los últimos 12 meses (el actual incluido), por mes y tipo; positivos, sin ajustes manuales, devoluciones, pagos de préstamo ni reversos. */
        public List<AporteMes> aportesUltimos12Meses = new ArrayList<AporteMes>();
        public List<AporteResumen> aportes = new ArrayList<AporteResumen>();
        public double totalAportes;
        public List<PrestamoResumen> prestamosVigentes = new ArrayList<PrestamoResumen>();
        public List<PrestamoResumen> prestamosCancelados = new ArrayList<PrestamoResumen>();
        public List<AnteriorResumen> solicitudesAnteriores = new ArrayList<AnteriorResumen>();
        public ComportamientoPago comportamientoPago12;
        public ComportamientoPago comportamientoPago24;
    }

    public static class OperacionQueSeCancela {
        public Long idPrestamo;
        public Long idAsoprep;
        public Double capital;
        public Double interes;
        public Double mora;
        public Double seguros;
        public Double valorSustitucion;
        public boolean puede;
        public String motivo;
    }

    public static class GaranteComite {
        public GarantePrestamo garante;
        public EvaluacionOtorgamiento evaluacion;
        public List<PrestamoResumen> prestamosVigentes = new ArrayList<PrestamoResumen>();
        public long garantiasVigentes;
    }

    public static class GarantiaReal {
        public boolean aplica;
        public String tipo;
        public Double valorAsegurado;
        public Double avaluo;
        public Double cobertura;
        public boolean hayInformeLegal;
        public Long vigente;
        public Long cubreMonto;
        public String usuarioLegal;
        public LocalDateTime fechaMarcas;
    }

    public static class RequisitoComite {
        public String requisito;
        public boolean cumplido;
        public String observacion;
    }

    public static class LineaTiempo {
        public LocalDateTime fecha;
        public String evento;
        public String usuario;
        public String detalle;
        public Long estadoNuevo;
        public String nivel;
        public String acta;
    }

    /** El agregado de GET /slpr/comite/{id}: todo lo de §12.1 en una sola llamada (los documentos se piden aparte). */
    public static class ComiteSolicitud {
        public SolicitudPrestamo solicitud;
        public String operacionNombre;
        public String producto;
        public String nivelActual;
        public long diasEnTramite;
        public List<Alerta> alertas = new ArrayList<Alerta>();
        public ParticipeComite participe;
        public EvaluacionOtorgamiento capacidadDeudor;
        public LocalDateTime fechaFoto;
        public OperacionQueSeCancela operacionQueSeCancela;
        public List<GaranteComite> garantes = new ArrayList<GaranteComite>();
        public GarantiaReal garantiaReal;
        public SimulacionSolicitud tablaSimulada;
        public List<RequisitoComite> requisitos = new ArrayList<RequisitoComite>();
        public List<Adjunto> adjuntos = new ArrayList<Adjunto>();
        public List<PerfilEconomico> perfilEconomico = new ArrayList<PerfilEconomico>();
        public List<Comentario> comentarios = new ArrayList<Comentario>();
        public List<AprobacionPrestamo> decisiones = new ArrayList<AprobacionPrestamo>();
        public List<SolicitudEvento> seguimiento = new ArrayList<SolicitudEvento>();
        public List<LineaTiempo> lineaDeTiempo = new ArrayList<LineaTiempo>();
        public EstadoAprobacionPrestamo estadoAprobacion;
        /** Sesiones de comite en que esta o se resolvio la solicitud (resolucion y razon). */
        public List<com.saa.ejb.crd.service.dto.SesionComiteDtos.SesionDeSolicitud> sesionesComite = new ArrayList<com.saa.ejb.crd.service.dto.SesionComiteDtos.SesionDeSolicitud>();
        /** Cuántas filas de requisitos hay (el detalle viene en {@code requisitos}). */
        public List<RequisitosPrestamo> requisitosFilas = new ArrayList<RequisitosPrestamo>();
    }
}
