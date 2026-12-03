package com.saa.ejb.crd.service.dto;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import com.saa.model.crd.SesionComite;

/** Contrato de /rest/sscm (sesiones de comite). Campos publicos: Jackson los serializa tal cual. */
public final class SesionComiteDtos {

    private SesionComiteDtos() {
    }

    /** Una solicitud asignada a la sesion, con su resolucion. */
    public static class FilaSesion {
        public Long idAsignacion;
        public Long orden;
        public Long idSolicitud;
        public Long idEntidad;
        /** Login (SCP.PJRQ) de quien ingresó la solicitud. */
        public String usuarioRegistro;
        public String participe;
        public String identificacion;
        public String producto;
        public String operacion;
        public Double montoSolicitado;
        public Long plazo;
        public Double valorCuota;
        public Long estadoSolicitud;
        public String estadoSolicitudNombre;
        public Long resolucion;
        public String resolucionNombre;
        public String razon;
        public String usuarioResolucion;
        public LocalDateTime fechaResolucion;
        public Double montoMaximo;
        public Double cuotaMaxima;
        public Double montoOriginal;
        public Double cuotaOriginal;
        /** Solo en resolucion 3: 1 confirmada, 2 el cliente no acepto; nulo = condicion abierta (esperando al cliente y la asesora). */
        public Long confirmacion;
        public String confirmacionNombre;
        public boolean condicionAbierta;
    }

    /** Asistente en la lectura (GET /sscm/detalle/{id}): solo para el acta. */
    public static class AsistenteDto {
        public Long codigo;
        public Long orden;
        public String nombre;
        public String cargo;
        public String correo;
    }

    /** Una fila de firmas del acta (numeral 7). Getters: JRBeanCollectionDataSource los lee por propiedad. */
    public static class FilaFirma {
        private int numero;
        private String nombre = "";
        private String cargo = "";
        private String correo = "";

        public FilaFirma() { }
        public FilaFirma(int numero, String nombre, String cargo, String correo) {
            this.numero = numero;
            this.nombre = nombre != null ? nombre : "";
            this.cargo = cargo != null ? cargo : "";
            this.correo = correo != null ? correo : "";
        }
        public int getNumero() { return numero; }
        public String getNombre() { return nombre; }
        public String getCargo() { return cargo; }
        public String getCorreo() { return correo; }
    }

    public static class DetalleSesion {
        public SesionComite sesion;
        public List<AsistenteDto> asistentes = new ArrayList<AsistenteDto>();
        public String tipoNombre;
        public String estadoNombre;
        public List<FilaSesion> solicitudes = new ArrayList<FilaSesion>();
        public int pendientes;
        public int resueltas;
        public Double montoTotal;
    }

    /** Lo que se ve en la solicitud: en que sesion se resolvio (o esta asignada) y por que. */
    public static class SesionDeSolicitud {
        public Long idSesion;
        public String numero;
        public LocalDate fecha;
        public String tema;
        public String tipoNombre;
        public String estadoSesion;
        public Long resolucion;
        public String resolucionNombre;
        public String razon;
        public String usuarioResolucion;
        public LocalDateTime fechaResolucion;
        public Double montoMaximo;
        public Double cuotaMaxima;
        public Long confirmacion;
        public String confirmacionNombre;
        public boolean condicionAbierta;
    }

    public static class ResolucionItem {
        public Long idSolicitud;
        public Long resolucion;
        /** Razon (negado) o condicion escrita (aprobado con condiciones). */
        public String razon;
        /** Solo resolucion 3, opcionales: topes estructurados de la condicion. */
        public Double montoMaximo;
        public Double cuotaMaxima;
    }

    /** Cuerpo de {@code POST /sscm/{id}/confirmar/{idSolicitud}}. */
    public static class ConfirmacionCuerpo {
        public String usuario;
        public String observacion;
        public Long idEmpresa;
        public LocalDate fechaContable;
    }

    /** Cuerpo de {@code POST /sscm/{id}/noAceptada/{idSolicitud}}: el cliente no acepto la condicion. {@code accion}: NEGAR o DESISTIR. */
    public static class NoAceptadaCuerpo {
        public String usuario;
        public String accion;
        public String razon;
    }

    /** Cuerpo de la resolucion en lote (y de la individual con un solo item). */
    public static class ResolucionLote {
        public String usuario;
        public Long idEmpresa;
        public LocalDate fechaContable;
        public List<ResolucionItem> items = new ArrayList<ResolucionItem>();
    }

    public static class ResultadoResolucion {
        public Long idSolicitud;
        public boolean ok;
        public String mensaje;
        public Long resolucion;
        public String resolucionNombre;
        /** Solo al aprobar: si con esta decision se completo la aprobacion y nacio el prestamo. */
        public boolean aprobacionCompleta;
        public Long idPrestamo;
        /** Resolucion 3: la solicitud quedo DEVUELTA a la asesora con la condicion y esperando la confirmacion del comite. */
        public boolean condicionAbierta;
    }

    /** Una fila del acta (resoluciones) y de su anexo 1. Getters: JRBeanCollectionDataSource los lee por propiedad. */
    public static class FilaActa {
        private int numero;
        private Long idSolicitud;
        private String participe;
        private String resolucion;
        private String montoSolicitado;
        private String plazo;
        private String cuota;
        private String valoresALiquidar;
        private String netoADepositar;

        public int getNumero() { return numero; }
        public void setNumero(int numero) { this.numero = numero; }
        public Long getIdSolicitud() { return idSolicitud; }
        public void setIdSolicitud(Long idSolicitud) { this.idSolicitud = idSolicitud; }
        public String getParticipe() { return participe; }
        public void setParticipe(String participe) { this.participe = participe; }
        public String getResolucion() { return resolucion; }
        public void setResolucion(String resolucion) { this.resolucion = resolucion; }
        public String getMontoSolicitado() { return montoSolicitado; }
        public void setMontoSolicitado(String montoSolicitado) { this.montoSolicitado = montoSolicitado; }
        public String getPlazo() { return plazo; }
        public void setPlazo(String plazo) { this.plazo = plazo; }
        public String getCuota() { return cuota; }
        public void setCuota(String cuota) { this.cuota = cuota; }
        public String getValoresALiquidar() { return valoresALiquidar; }
        public void setValoresALiquidar(String valoresALiquidar) { this.valoresALiquidar = valoresALiquidar; }
        public String getNetoADepositar() { return netoADepositar; }
        public void setNetoADepositar(String netoADepositar) { this.netoADepositar = netoADepositar; }
    }

    /** Parametros y filas del acta, listos para el reporte. */
    public static class DatosActa {
        public Map<String, Object> parametros = new HashMap<String, Object>();
        public List<FilaActa> filas = new ArrayList<FilaActa>();
    }
}
