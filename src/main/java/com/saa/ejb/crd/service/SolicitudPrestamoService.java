package com.saa.ejb.crd.service;

import java.time.LocalDate;
import java.util.List;

import com.saa.basico.util.EntityService;
import com.saa.ejb.crd.service.dto.SolicitudDtos.ComiteSolicitud;
import com.saa.ejb.crd.service.dto.SolicitudDtos.EvaluacionSolicitud;
import com.saa.ejb.crd.service.dto.SolicitudDtos.ResultadoAprobacionSolicitud;
import com.saa.ejb.crd.service.dto.SolicitudDtos.ResumenSolicitudes;
import com.saa.ejb.crd.service.dto.SolicitudDtos.SimulacionSolicitud;
import com.saa.model.crd.GarantePrestamo;
import com.saa.model.crd.SolicitudDetalle;
import com.saa.model.crd.SolicitudEvento;
import com.saa.model.crd.SolicitudPrestamo;

import jakarta.ejb.Local;

/**
 * Módulo de solicitudes (DISENO-MODULO-SOLICITUDES.md): la solicitud vive en CRD.SLPR y solo se vuelve préstamo (CRD.PRST)
 * al aprobar el último nivel. Todo detrás de {@code saa.crd.solicitudesSeparadas} (apagada): apagada, cada operación responde
 * {@code SOLICITUDES_NO_HABILITADAS} y el flujo de PRST sigue como hoy.
 *
 * <p>El servicio NO depende del REST: lo llama igual un /movil futuro (el canal va en SLPRCNAL).</p>
 */
@Local
public interface SolicitudPrestamoService extends EntityService<SolicitudPrestamo> {

    String CODIGO_NO_HABILITADO = "SOLICITUDES_NO_HABILITADAS";
    String CODIGO_NO_ENCONTRADA = "SOLICITUD_NO_ENCONTRADA";

    /**
     * Ingresa (código nulo) o corrige (en INGRESADA o DEVUELTA) una solicitud, con las mismas validaciones de
     * {@code validarAlGuardar}. No toca PRST. Si cambia el monto, plazo, tasa, producto, fecha, partícipe u original, invalida
     * las aprobaciones, borra la tabla simulada y la foto de la evaluación.
     *
     * @param canal 1 crédito (ventanilla), 2 app
     */
    SolicitudPrestamo ingresar(SolicitudPrestamo datos, String usuario, int canal) throws Throwable;

    /** Calcula la tabla simulada (SLDT) con el mismo generador del préstamo y deja el resumen en la solicitud. */
    SimulacionSolicitud simular(Long idSolicitud, String usuario) throws Throwable;

    /** Evalúa el otorgamiento del deudor y de cada garante, guarda la foto en la solicitud y dice si pasa. */
    EvaluacionSolicitud evaluar(Long idSolicitud, String usuario) throws Throwable;

    /** INGRESADA o DEVUELTA → EN_APROBACION: completitud, evaluación (o excepción) y regla de niveles resuelta. */
    SolicitudPrestamo enviar(Long idSolicitud, String usuario) throws Throwable;

    /**
     * Decisión de un nivel; con el último nivel (o sin niveles configurados) crea el préstamo en la MISMA transacción. El
     * número y la fecha del acta son obligatorios.
     */
    ResultadoAprobacionSolicitud aprobar(Long idSolicitud, String usuario, String observacion, String numeroActa,
            LocalDate fechaActa, Long idEmpresa, LocalDate fechaContable) throws Throwable;

    SolicitudPrestamo rechazar(Long idSolicitud, String usuario, String motivo, String numeroActa, LocalDate fechaActa)
            throws Throwable;

    SolicitudPrestamo devolver(Long idSolicitud, String usuario, String motivo, String numeroActa, LocalDate fechaActa)
            throws Throwable;

    /**
     * Resolucion 3 del comite (sql/442): devuelve la solicitud a la asesora (DEVUELTA) con la condicion, SIN invalidar las aprobaciones de los niveles anteriores:
     * al reenviarla vuelve al nivel de comite. Con acta (numero y fecha de la sesion).
     */
    SolicitudPrestamo devolverPorCondiciones(Long idSolicitud, String usuario, String condicion, String numeroActa, java.time.LocalDate fechaActa) throws Throwable;

    /**
     * Aprueba la solicitud ajustada que tiene una condicion del comite abierta (la UNICA forma de aprobarla; {@link #aprobar} la rechaza). Valida que el ajuste cumpla
     * los maximos. El acta es la de la sesion original.
     */
    com.saa.ejb.crd.service.dto.SolicitudDtos.ResultadoAprobacionSolicitud confirmarCondicion(Long idSolicitud, String usuario, String observacion, String numeroActa,
            java.time.LocalDate fechaActa, Long idEmpresa, java.time.LocalDate fechaContable) throws Throwable;

    SolicitudPrestamo desistir(Long idSolicitud, String usuario, String motivo) throws Throwable;

    /** Excepción de capacidad de pago: solo un usuario de un nivel Comité, con motivo. */
    SolicitudPrestamo registrarExcepcion(Long idSolicitud, String usuario, String motivo) throws Throwable;

    /** Las dos marcas del informe de Asesoría Legal (garantía vigente y cubre el monto). */
    SolicitudPrestamo marcarInformeLegal(Long idSolicitud, String usuario, boolean vigente, boolean cubreMonto) throws Throwable;

    /** Agrega o corrige el garante de la solicitud (un solo garante activo, partícipe del fondo). */
    GarantePrestamo guardarGarante(Long idSolicitud, GarantePrestamo garante, String usuario) throws Throwable;

    GarantePrestamo anularGarante(Long idSolicitud, Long idGarante, String usuario) throws Throwable;

    List<SolicitudPrestamo> porEntidad(Long idEntidad) throws Throwable;

    /** La agenda del comité y las bandejas: solicitudes en los estados indicados (por defecto EN_APROBACION). */
    List<SolicitudPrestamo> porEstados(List<Long> estados) throws Throwable;

    List<SolicitudDetalle> tablaSimulada(Long idSolicitud) throws Throwable;

    List<SolicitudEvento> seguimiento(Long idSolicitud) throws Throwable;

    /** Los adjuntos vigentes de la solicitud, como entradas para el ZIP. Lanza ADJUNTOS_NO_ENCONTRADOS si no hay ninguno. */
    List<ZipAdjuntos.Item> adjuntosParaZip(Long idSolicitud) throws Throwable;

    /** Dashboard: conteos por estado, montos y tiempos desde SLEV, en [desde, hasta]. */
    ResumenSolicitudes resumen(LocalDate desde, LocalDate hasta, Long idFilial, Long idProducto) throws Throwable;

    /**
     * El resultado de las reglas de otorgamiento (CRD.TPRQ) y de los documentos obligatorios (CRD.TPDJ) de la solicitud, calculado en el momento (no guarda nada).
     * Con {@code saa.crd.reglasOtorgamiento} apagada: {@code activa = false} y listas vacías.
     */
    com.saa.ejb.crd.service.dto.ReglasSolicitud reglas(Long idSolicitud) throws Throwable;

    /** El agregado de la pantalla del comité (solo lectura). */
    ComiteSolicitud comite(Long idSolicitud, Long idUsuario) throws Throwable;

    /** {@code true} si la solicitud esta en aprobacion y su nivel pendiente es el Comite (NVAP.NVAPCMTE = 1): la unica que se puede asignar a una sesion. */
    boolean pendienteEnComite(Long idSolicitud) throws Throwable;

    /** La regla de niveles y quién puede aprobar ahora (bandeja). */
    com.saa.ejb.crd.service.dto.EstadoAprobacionPrestamo estadoAprobacion(Long idSolicitud, Long idUsuario) throws Throwable;

    /**
     * Las hijas con idSolicitud solo se escriben con la solicitud INGRESADA o DEVUELTA: {@code SOLICITUD_NO_EDITABLE} si no, {@code SOLICITUD_NO_ENCONTRADA} si no existe.
     * Con {@code saa.crd.solicitudesSeparadas} apagada, o sin idSolicitud, no hace nada.
     */
    void exigeEditable(Long idSolicitud) throws Throwable;

    /**
     * Igual que {@link #exigeEditable}, para CREAR un adjunto: con la solicitud EN_APROBACION (2) también pasa si {@code idTipoAdjunto} es el firmado
     * exigido de un documento aplicable a la solicitud (CRD.DOIM). Cualquier otro caso responde el mismo {@code SOLICITUD_NO_EDITABLE}.
     */
    void exigeEditableParaAdjunto(Long idSolicitud, Long idTipoAdjunto) throws Throwable;

    /** La bandeja con el nivel pendiente de cada solicitud en aprobación; con {@code nivel}, solo las que lo tienen pendiente (orden del nivel). */
    List<SolicitudPrestamo> bandeja(List<Long> estados, Long idUsuario, Long nivel) throws Throwable;
}
