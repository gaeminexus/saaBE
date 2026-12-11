package com.saa.ejb.crd.serviceImpl;

import java.io.ByteArrayInputStream;
import java.io.InputStream;
import java.security.MessageDigest;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import com.saa.basico.ejb.FileService;
import com.saa.basico.ejb.UsuarioValidacionService;
import com.saa.basico.util.DatosBusqueda;
import com.saa.basico.util.IncomeException;
import com.saa.ejb.crd.dao.AdjuntoDaoService;
import com.saa.ejb.crd.dao.ContratoDaoService;
import com.saa.ejb.crd.dao.DireccionDaoService;
import com.saa.ejb.crd.dao.FirmaContratoDaoService;
import com.saa.ejb.crd.dao.FirmanteContratoDaoService;
import com.saa.ejb.crd.dao.ParticipeDaoService;
import com.saa.ejb.crd.dao.TipoAdjuntoDaoService;
import com.saa.ejb.crd.firma.ProveedorFirmaElectronica;
import com.saa.ejb.crd.firma.ProveedorFirmaException;
import com.saa.ejb.crd.firma.SecurityDataProveedor;
import com.saa.ejb.crd.service.FirmaContratoService;
import com.saa.ejb.crd.service.dto.ArchivoFirma;
import com.saa.ejb.crd.service.dto.ResultadoOperacionFirma;
import com.saa.ejb.crd.service.dto.TramiteFirma;
import com.saa.ejb.crd.util.ContratoAdhesionParametros;
import com.saa.ejb.crd.util.PosicionesFirmaContrato;
import com.saa.ejb.reporte.service.ReporteService;
import com.saa.model.crd.Adjunto;
import com.saa.model.crd.Contrato;
import com.saa.model.crd.Direccion;
import com.saa.model.crd.Entidad;
import com.saa.ejb.crd.util.ValidacionFichaParticipe;
import com.saa.model.crd.FirmaContrato;
import com.saa.model.crd.FirmanteContrato;
import com.saa.model.crd.NombreEntidadesCredito;
import com.saa.model.crd.Participe;
import com.saa.model.crd.TipoAdjunto;
import com.saa.rubros.Estado;
import com.saa.rubros.EstadoParticipeEntidad;
import com.saa.rubros.Filiales;
import com.saa.ejb.crd.dao.EntidadDaoService;
import com.saa.model.crd.HistorialSueldo;
import com.saa.rubros.EstadoContrato;
import com.saa.rubros.EstadoFirmaContrato;
import com.saa.rubros.EstadoFirmanteContrato;
import com.saa.rubros.RolFirmanteContrato;

import jakarta.ejb.EJB;
import jakarta.ejb.Stateless;
import jakarta.ejb.TransactionAttribute;
import jakarta.ejb.TransactionAttributeType;

/**
 * @see FirmaContratoService
 *
 * Un fallo del PROVEEDOR no lanza: deja el error en el trámite y confirma la transacción (un IncomeException que cruce un
 * EJB marca la transacción para deshacer y el trámite se perdería). Las validaciones sí lanzan, antes de grabar nada.
 */
@Stateless
public class FirmaContratoServiceImpl implements FirmaContratoService {

    // Códigos de error de validación (van al inicio del mensaje de IncomeException).
    static final String ERR_PARAMETRO_INVALIDO = "PARAMETRO_INVALIDO";
    static final String ERR_CONTRATO_NO_ENCONTRADO = "CONTRATO_NO_ENCONTRADO";
    static final String ERR_CONTRATO_NO_VIGENTE = "CONTRATO_NO_VIGENTE";
    static final String ERR_TRAMITE_NO_ENCONTRADO = "TRAMITE_NO_ENCONTRADO";
    static final String ERR_CODIGO_DACTILAR_INVALIDO = "CODIGO_DACTILAR_INVALIDO";
    static final String ERR_POSICION_FIRMA = "POSICION_FIRMA_NO_ENCONTRADA";
    static final String ERR_TRAMITE_VIVO_EXISTENTE = "TRAMITE_VIVO_EXISTENTE";
    static final String ERR_FIRMANTE_SIN_CONTACTO = "FIRMANTE_SIN_CONTACTO";
    static final String ERR_FORMATO_CONTRATO_PENDIENTE = "FORMATO_CONTRATO_PENDIENTE";
    static final String ERR_ESTADO_INVALIDO = "ESTADO_INVALIDO";
    static final String ERR_TIPO_ADJUNTO_NO_CONFIGURADO = "TIPO_ADJUNTO_NO_CONFIGURADO";
    static final String ERR_ARCHIVO_NO_DISPONIBLE = "ARCHIVO_NO_DISPONIBLE";
    /** Error de proceso (no del proveedor): la respuesta del proveedor no trae lo mínimo. */
    static final String ERR_RESPUESTA_PROVEEDOR_INVALIDA = "RESPUESTA_PROVEEDOR_INVALIDA";

    static final String TIPO_ADJUNTO_ORIGINAL = "CONTRATO DE ADHESION";
    static final String TIPO_ADJUNTO_FIRMADO = "CONTRATO DE ADHESION FIRMADO";

    /** Subcarpeta bajo el directorio de uploads (ver FileService.uploadFileToPath). */
    private static final String CARPETA_FIRMAS = "crd/firma-contrato";

    /** Reporte del contrato de adhesión (fase 1b). Mientras no exista su .jasper, el envío responde FORMATO_CONTRATO_PENDIENTE. */
    private static final String MODULO_REPORTE = "crd";
    private static final String REPORTE_CONTRATO = "RPRT_CNTR_ADHS";

    private static final int MAX_ERROR = 2000;

    @EJB
    private FirmaContratoDaoService firmaContratoDaoService;

    @EJB
    private FirmanteContratoDaoService firmanteContratoDaoService;

    @EJB
    private ContratoDaoService contratoDaoService;

    @EJB
    private AdjuntoDaoService adjuntoDaoService;

    @EJB
    private TipoAdjuntoDaoService tipoAdjuntoDaoService;

    @EJB
    private FileService fileService;

    @EJB
    private ReporteService reporteService;

    @EJB
    private ParticipeDaoService participeDaoService;

    @EJB
    private DireccionDaoService direccionDaoService;

    @EJB
    private EntidadDaoService entidadDaoService;

    @EJB
    private com.saa.ejb.crd.service.HistorialSueldoService historialSueldoService;

    /** U-2: todo proceso que graba valida el usuario PRIMERO (sin usuario válido no se hace nada). */
    @EJB
    private UsuarioValidacionService usuarioValidacionService;

    // ========================================================================
    // CRUD estándar
    // ========================================================================

    @Override
    public void remove(List<Long> id) throws Throwable {
        System.out.println("remove[] - FirmaContrato");
        FirmaContrato entidad = new FirmaContrato();
        for (Long registro : id) {
            firmaContratoDaoService.remove(entidad, registro);
        }
    }

    @Override
    public void save(List<FirmaContrato> lista) throws Throwable {
        System.out.println("save list - FirmaContrato");
        for (FirmaContrato registro : lista) {
            firmaContratoDaoService.save(registro, registro.getCodigo());
        }
    }

    @Override
    public FirmaContrato saveSingle(FirmaContrato firma) throws Throwable {
        System.out.println("saveSingle - FirmaContrato");
        return firmaContratoDaoService.save(firma, firma.getCodigo());
    }

    @Override
    public List<FirmaContrato> selectAll() throws Throwable {
        System.out.println("selectAll - FirmaContrato");
        List<FirmaContrato> result = firmaContratoDaoService.selectAll(NombreEntidadesCredito.FIRMA_CONTRATO);
        if (result.isEmpty()) {
            throw new IncomeException("No existen registros FirmaContrato");
        }
        return result;
    }

    @Override
    public FirmaContrato selectById(Long id) throws Throwable {
        System.out.println("selectById - FirmaContrato: " + id);
        return firmaContratoDaoService.selectById(id, NombreEntidadesCredito.FIRMA_CONTRATO);
    }

    @Override
    public List<FirmaContrato> selectByCriteria(List<DatosBusqueda> datos) throws Throwable {
        System.out.println("selectByCriteria - FirmaContrato");
        List<FirmaContrato> result = firmaContratoDaoService.selectByCriteria(datos, NombreEntidadesCredito.FIRMA_CONTRATO);
        if (result.isEmpty()) {
            throw new IncomeException("Busqueda por criterio FirmaContrato no devolvio registros");
        }
        return result;
    }

    // ========================================================================
    // Operaciones
    // ========================================================================

    @Override
    @TransactionAttribute(TransactionAttributeType.REQUIRES_NEW)
    public ResultadoOperacionFirma enviarAFirmar(Long idContrato, String usuario, String codigoDactilar) throws Throwable {
        System.out.println("enviarAFirmar - FirmaContrato - idContrato: " + idContrato);
        usuario = usuarioValidacionService.validar(usuario);
        if (idContrato == null) {
            throw new IncomeException(ERR_PARAMETRO_INVALIDO + ": idContrato es obligatorio");
        }

        Contrato contrato = contratoDaoService.find(new Contrato(), idContrato);
        if (contrato == null) {
            throw new IncomeException(ERR_CONTRATO_NO_ENCONTRADO + ": no existe el contrato " + idContrato);
        }
        if (!esContratoVigente(contrato)) {
            throw new IncomeException(ERR_CONTRATO_NO_VIGENTE + ": el contrato " + idContrato
                + " no está vigente (inactivo o con fecha de terminación ya cumplida); solo se firma un contrato vigente");
        }
        // Un solo trámite vivo por contrato (además del índice único UX_FRCN_VIVO).
        List<FirmaContrato> vivos = firmaContratoDaoService.selectVivosByContrato(idContrato);
        if (!vivos.isEmpty()) {
            throw new IncomeException(ERR_TRAMITE_VIVO_EXISTENTE + ": el contrato " + idContrato
                + " ya tiene un trámite de firma vivo (" + vivos.get(0).getCodigo()
                + "); anúlelo o espere su resultado antes de enviar otro");
        }

        // El firmante: solo el partícipe (D1). Correo personal o, si no hay, institucional; celular = móvil.
        Entidad participe = contrato.getEntidad();
        FirmanteContrato firmante = armarFirmantePartícipe(participe);
        codigoDactilar = resolverCodigoDactilar(codigoDactilar, participe);

        // El PDF se genera ANTES de grabar nada: si el formato no existe no queda ningún trámite a medias.
        Map<String, Object> parametrosPdf = parametrosContrato(contrato);
        byte[] pdf = generarPdfContrato(parametrosPdf);
        ProveedorFirmaElectronica.PosicionesFirma posiciones = posicionesFirma(parametrosPdf);
        TipoAdjunto tipoOriginal = resolverTipoAdjunto(TIPO_ADJUNTO_ORIGINAL);

        Adjunto subido = null;
        try {
            LocalDateTime ahora = LocalDateTime.now();
            FirmaContrato firma = new FirmaContrato();
            firma.setIdContrato(idContrato);
            firma.setProveedor(proveedor().nombre());
            firma.setEstado(Long.valueOf(EstadoFirmaContrato.PENDIENTE_ENVIO));
            firma.setHash(sha256(pdf));
            firma.setFechaRegistro(ahora);
            firma.setUsuarioRegistro(usuario);
            firma = firmaContratoDaoService.save(firma, null);

            subido = guardarAdjunto(pdf, nombreArchivo(idContrato, firma.getCodigo(), "original"), tipoOriginal,
                participe, firma.getCodigo(), usuario);
            firma.setIdAdjuntoOriginal(subido.getCodigo());
            firmaContratoDaoService.save(firma, firma.getCodigo());

            firmante.setIdFirma(firma.getCodigo());
            firmante = firmanteContratoDaoService.save(firmante, null);
            List<FirmanteContrato> firmantes = new ArrayList<>();
            firmantes.add(firmante);

            return enviarAlProveedor(firma, firmantes, pdf, nombreArchivo(idContrato, firma.getCodigo(), "original"), participe, usuario, codigoDactilar, posiciones);
        } catch (Throwable e) {
            borrarArchivoSilencioso(subido);
            throw e;
        }
    }

    @Override
    @TransactionAttribute(TransactionAttributeType.REQUIRES_NEW)
    public ResultadoOperacionFirma reintentarEnvio(Long idFirma, String usuario, String codigoDactilar) throws Throwable {
        System.out.println("reintentarEnvio - FirmaContrato - idFirma: " + idFirma);
        usuario = usuarioValidacionService.validar(usuario);
        FirmaContrato firma = cargar(idFirma);
        if (firma.getEstado() == null || firma.getEstado() != EstadoFirmaContrato.PENDIENTE_ENVIO) {
            throw new IncomeException(ERR_ESTADO_INVALIDO + ": solo se reintenta un trámite pendiente de envío (estado "
                + firma.getEstado() + ")");
        }
        Adjunto original = firma.getIdAdjuntoOriginal() != null
            ? adjuntoDaoService.find(new Adjunto(), firma.getIdAdjuntoOriginal()) : null;
        if (original == null) {
            throw new IncomeException(ERR_ARCHIVO_NO_DISPONIBLE + ": el trámite " + idFirma + " no tiene el PDF original guardado");
        }
        byte[] pdf = leerArchivo(original);
        if (firma.getHash() != null && !firma.getHash().equalsIgnoreCase(sha256(pdf))) {
            throw new IncomeException(ERR_ARCHIVO_NO_DISPONIBLE + ": el PDF guardado del trámite " + idFirma
                + " no coincide con su SHA-256 original; anule el trámite y envíe uno nuevo");
        }
        List<FirmanteContrato> firmantes = firmanteContratoDaoService.selectByFirma(idFirma);
        Contrato contrato = contratoDaoService.find(new Contrato(), firma.getIdContrato());
        if (contrato == null) {
            throw new IncomeException(ERR_CONTRATO_NO_ENCONTRADO + ": no existe el contrato " + firma.getIdContrato());
        }
        codigoDactilar = resolverCodigoDactilar(codigoDactilar, contrato.getEntidad());
        // Las posiciones se vuelven a calcular con los datos de hoy: si cambiaron mucho (largo de la cláusula CUARTA) la
        // página podría diferir del PDF original; en ese caso anule el trámite y envíe uno nuevo.
        ProveedorFirmaElectronica.PosicionesFirma posiciones = posicionesFirma(parametrosContrato(contrato));
        return enviarAlProveedor(firma, firmantes, pdf, original.getNombreArchivo(), contrato.getEntidad(), usuario,
            codigoDactilar, posiciones);
    }

    @Override
    @TransactionAttribute(TransactionAttributeType.REQUIRES_NEW)
    public ResultadoOperacionFirma actualizarEstado(Long idFirma, String usuario) throws Throwable {
        System.out.println("actualizarEstado - FirmaContrato - idFirma: " + idFirma);
        usuario = usuarioValidacionService.validar(usuario);
        return actualizarEstadoInterno(idFirma, usuario);
    }

    /** Usuario de auditoría del webhook (no es un usuario del sistema: el aviso no trae sesión, por eso no pasa por la validación de usuario). */
    static final String USUARIO_WEBHOOK = "WEBHOOK-SECURITYDATA";

    @Override
    @TransactionAttribute(TransactionAttributeType.REQUIRES_NEW)
    public com.saa.ejb.crd.service.dto.ResultadoWebhookFirma procesarWebhook(String processId) throws Throwable {
        FirmaContrato firma = firmaContratoDaoService.selectByIdExterno(processId);
        if (firma == null) {
            if (com.saa.ejb.crd.firma.TareasPruebaConsola.contiene(processId)) {
                return avisoDeTareaDePrueba(processId);
            }
            return new com.saa.ejb.crd.service.dto.ResultadoWebhookFirma(false, false, "processId desconocido");
        }
        long estado = firma.getEstado() != null ? firma.getEstado().longValue() : -1L;
        if (estado == EstadoFirmaContrato.FIRMADO) {
            return new com.saa.ejb.crd.service.dto.ResultadoWebhookFirma(false, false, "el trámite ya está firmado");
        }
        if (estado != EstadoFirmaContrato.ENVIADO) {
            return new com.saa.ejb.crd.service.dto.ResultadoWebhookFirma(false, false, "el trámite está en estado " + estado + ": sin acción");
        }
        // El camino de «actualizar»: pregunta al proveedor (no se confía en el aviso); maneja completado, rechazado, vencido y anulado.
        ResultadoOperacionFirma r = actualizarEstadoInterno(firma.getCodigo(), USUARIO_WEBHOOK);
        return new com.saa.ejb.crd.service.dto.ResultadoWebhookFirma(r.isExito(), !r.isExito(), r.isExito() ? r.getMensaje() : r.getMensaje());
    }

    /**
     * Aviso de una tarea creada desde la consola de pruebas (no está en FRCN, sí en {@link com.saa.ejb.crd.firma.TareasPruebaConsola}).
     * Como en el flujo real, no se confía en el aviso (solo trae el processId): status, dateEnd y pdfId salen de taskDetail. Se anota en
     * memoria y NADA más: no se graba ningún trámite ni se toca ningún partícipe. Si taskDetail falla, se anota el error y se responde
     * igual 200 (el firmado se puede bajar después desde la consola).
     */
    private com.saa.ejb.crd.service.dto.ResultadoWebhookFirma avisoDeTareaDePrueba(String processId) {
        String status = null;
        String dateEnd = null;
        List<String> pdfIds = new ArrayList<>();
        String error = null;
        try {
            com.fasterxml.jackson.databind.JsonNode detalle = com.saa.ejb.crd.firma.SecurityDataPruebas.detalleTarea(processId);
            status = detalle.path("taskStatus").asText(null);
            dateEnd = detalle.hasNonNull("dateEnd") ? detalle.get("dateEnd").asText()
                : detalle.path("notification").path("dateEnd").asText(null);
            com.fasterxml.jackson.databind.JsonNode pdfs = detalle.path("detailPdf");
            if (pdfs.isArray()) {
                for (com.fasterxml.jackson.databind.JsonNode p : pdfs) {
                    String id = p.path("pdfId").asText(null);
                    if (!vacio(id)) {
                        pdfIds.add(id);
                    }
                }
            }
        } catch (Exception e) {
            error = e.getClass().getSimpleName() + ": " + e.getMessage();
        }
        com.saa.ejb.crd.firma.TareasPruebaConsola.anotarAviso(processId, status, dateEnd, pdfIds, error);
        System.out.println("WEBHOOK SecurityData - tarea de prueba de la consola - processId: " + processId
            + " - status: " + status + (error != null ? " - sin detalle" : ""));
        return com.saa.ejb.crd.service.dto.ResultadoWebhookFirma.deTareaDePrueba("tarea de prueba de la consola");
    }

    private ResultadoOperacionFirma actualizarEstadoInterno(Long idFirma, String usuario) throws Throwable {
        FirmaContrato firma = cargar(idFirma);
        List<FirmanteContrato> firmantes = firmanteContratoDaoService.selectByFirma(idFirma);

        if (firma.getEstado() != null && firma.getEstado() == EstadoFirmaContrato.FIRMADO) {
            // Idempotente: ya firmado, no se consulta ni se descarga otra vez.
            return resultado(true, null, "El trámite ya está firmado", firma, firmantes);
        }
        if (firma.getEstado() == null || firma.getEstado() != EstadoFirmaContrato.ENVIADO) {
            throw new IncomeException(ERR_ESTADO_INVALIDO + ": solo se actualiza un trámite enviado (estado "
                + firma.getEstado() + ")");
        }

        Adjunto firmado = null;
        try {
            ResultadoOperacionFirma fallo = null;
            List<String> avisos = new ArrayList<>();
            try {
                ProveedorFirmaElectronica proveedor = proveedor();
                ProveedorFirmaElectronica.EstadoTramite estadoProveedor = proveedor.consultar(firma.getIdExterno());
                firma.setFechaUltimaConsulta(LocalDateTime.now());
                firma.setError(null);
                aplicarEstadoFirmantes(firmantes, estadoProveedor.getFirmantes());

                int nuevo = estadoProveedor.getEstado();
                if (nuevo == EstadoFirmaContrato.FIRMADO) {
                    byte[] pdfFirmado = proveedor.descargarFirmado(firma.getIdExterno());
                    if (pdfFirmado == null || pdfFirmado.length == 0) {
                        throw new ProveedorFirmaException(ERR_RESPUESTA_PROVEEDOR_INVALIDA,
                            "el proveedor devolvió el PDF firmado vacío");
                    }
                    Contrato contrato = contratoDaoService.find(new Contrato(), firma.getIdContrato());
                    firmado = registrarFirmado(firma, firmantes, pdfFirmado, contrato != null ? contrato.getEntidad() : null, usuario);
                    avisos.addAll(activarPorContratoFirmado(contrato, usuario));
                } else if (nuevo == EstadoFirmaContrato.RECHAZADO || nuevo == EstadoFirmaContrato.VENCIDO
                        || nuevo == EstadoFirmaContrato.ANULADO) {
                    firma.setEstado(Long.valueOf(nuevo));
                    if (nuevo == EstadoFirmaContrato.RECHAZADO && !vacio(estadoProveedor.getMotivoRechazo())) {
                        // Sin columna propia: el motivo del rechazo queda en FRCNERRR.
                        firma.setError(truncar("RECHAZADO: " + estadoProveedor.getMotivoRechazo()));
                    }
                }
            } catch (ProveedorFirmaException e) {
                firma.setFechaUltimaConsulta(LocalDateTime.now());
                firma.setError(truncar(e.getMessage()));
                fallo = resultado(false, e.getCodigo(), e.getMessage(), firma, firmantes);
            }

            for (FirmanteContrato f : firmantes) {
                firmanteContratoDaoService.save(f, f.getCodigo());
            }
            firmaContratoDaoService.save(firma, firma.getCodigo());
            if (fallo != null) {
                return fallo;
            }
            ResultadoOperacionFirma actualizado = resultado(true, null, "Estado actualizado", firma, firmantes);
            actualizado.setAvisos(avisos);
            return actualizado;
        } catch (Throwable e) {
            borrarArchivoSilencioso(firmado);
            throw e;
        }
    }

    @Override
    @TransactionAttribute(TransactionAttributeType.REQUIRES_NEW)
    public ResultadoOperacionFirma anular(Long idFirma, String motivo, String usuario) throws Throwable {
        System.out.println("anular - FirmaContrato - idFirma: " + idFirma);
        usuario = usuarioValidacionService.validar(usuario);
        if (motivo == null || motivo.trim().isEmpty()) {
            throw new IncomeException(ERR_PARAMETRO_INVALIDO + ": el motivo de la anulación es obligatorio");
        }
        FirmaContrato firma = cargar(idFirma);
        boolean vivo = firma.getEstado() != null
            && (firma.getEstado() == EstadoFirmaContrato.PENDIENTE_ENVIO || firma.getEstado() == EstadoFirmaContrato.ENVIADO);
        if (!vivo) {
            throw new IncomeException(ERR_ESTADO_INVALIDO + ": solo se anula un trámite vivo (estado " + firma.getEstado() + ")");
        }
        List<FirmanteContrato> firmantes = firmanteContratoDaoService.selectByFirma(idFirma);
        motivo = motivo.trim();
        if (motivo.length() > 500) {
            motivo = motivo.substring(0, 500);
        }

        if (firma.getEstado() == EstadoFirmaContrato.ENVIADO) {
            // Ya está en el proveedor: se cancela allá primero. Si falla, el trámite sigue vivo (no se cierra a ciegas).
            try {
                proveedor().anular(firma.getIdExterno(), motivo);
            } catch (ProveedorFirmaException e) {
                firma.setError(truncar(e.getMessage()));
                firmaContratoDaoService.save(firma, firma.getCodigo());
                return resultado(false, e.getCodigo(), e.getMessage(), firma, firmantes);
            }
        }
        firma.setEstado(Long.valueOf(EstadoFirmaContrato.ANULADO));
        firma.setFechaAnulacion(LocalDateTime.now());
        firma.setUsuarioAnulacion(usuario);
        firma.setMotivoAnulacion(motivo);
        firma.setError(null);
        firmaContratoDaoService.save(firma, firma.getCodigo());
        return resultado(true, null, "Trámite anulado", firma, firmantes);
    }

    @Override
    public ArchivoFirma descargar(Long idFirma, String tipo) throws Throwable {
        System.out.println("descargar - FirmaContrato - idFirma: " + idFirma + " - tipo: " + tipo);
        String t = tipo == null ? "" : tipo.trim().toUpperCase();
        if (!t.equals("ORIGINAL") && !t.equals("FIRMADO")) {
            throw new IncomeException(ERR_PARAMETRO_INVALIDO + ": tipo debe ser ORIGINAL o FIRMADO");
        }
        FirmaContrato firma = cargar(idFirma);
        Long idAdjunto = t.equals("ORIGINAL") ? firma.getIdAdjuntoOriginal() : firma.getIdAdjuntoFirmado();
        Adjunto adjunto = idAdjunto != null ? adjuntoDaoService.find(new Adjunto(), idAdjunto) : null;
        if (adjunto == null) {
            throw new IncomeException(ERR_ARCHIVO_NO_DISPONIBLE + ": el trámite " + idFirma + " no tiene PDF "
                + (t.equals("ORIGINAL") ? "original" : "firmado") + " todavía");
        }
        return new ArchivoFirma(adjunto.getNombreArchivo(),
            adjunto.getMimeType() != null ? adjunto.getMimeType() : "application/pdf", leerArchivo(adjunto));
    }

    @Override
    public List<TramiteFirma> consultarPorContrato(Long idContrato) throws Throwable {
        System.out.println("consultarPorContrato - FirmaContrato - idContrato: " + idContrato);
        if (idContrato == null) {
            throw new IncomeException(ERR_PARAMETRO_INVALIDO + ": idContrato es obligatorio");
        }
        List<TramiteFirma> historial = new ArrayList<>();
        for (FirmaContrato firma : firmaContratoDaoService.selectByContrato(idContrato)) {
            historial.add(new TramiteFirma(firma, firmanteContratoDaoService.selectByFirma(firma.getCodigo())));
        }
        return historial;
    }

    // ========================================================================
    // Piezas
    // ========================================================================

    /** El proveedor de firma. Un solo punto: la fase 2 solo completa {@link SecurityDataProveedor}. */
    private ProveedorFirmaElectronica proveedor() {
        return new SecurityDataProveedor();
    }

    /**
     * PUNTO ÚNICO para generar el PDF del contrato de adhesión (RPRT_CNTR_ADHS: contrato + Anexo I). Todo va por parámetros
     * ({@link ContratoAdhesionParametros}), sin consulta: una sola fila por generarReporteDesdeColeccion (ver CLAUDE.md,
     * reportes sin query). FORMATO_CONTRATO_PENDIENTE solo si falta el .jasper.
     */
    protected byte[] generarPdfContrato(Map<String, Object> parametros) throws Throwable {
        return reporteService.generarReporteDesdeColeccion(MODULO_REPORTE, REPORTE_CONTRATO, parametros,
            Collections.singletonList(new HashMap<String, Object>()), "PDF");
    }

    /** Parámetros del impreso del contrato. FORMATO_CONTRATO_PENDIENTE solo si falta el .jasper. */
    private Map<String, Object> parametrosContrato(Contrato contrato) throws Throwable {
        if (FirmaContratoServiceImpl.class.getResource(rutaJasper()) == null) {
            throw new IncomeException(ERR_FORMATO_CONTRATO_PENDIENTE
                + ": el formato del contrato de adhesión (" + REPORTE_CONTRATO + ") todavía no está disponible");
        }
        Long idEntidad = contrato.getEntidad() != null ? contrato.getEntidad().getCodigo() : null;
        List<Participe> participes = idEntidad != null ? participeDaoService.selectByEntidad(idEntidad) : null;
        Direccion domicilio = idEntidad != null ? direccionDaoService.selectDomicilioVigente(idEntidad) : null;
        List<Direccion> direcciones = domicilio != null ? Collections.singletonList(domicilio) : null;
        return ContratoAdhesionParametros.armar(contrato,
            participes != null && !participes.isEmpty() ? participes.get(0) : null, direcciones, null, LocalDate.now());
    }

    private static String rutaJasper() {
        return "/rep/" + MODULO_REPORTE + "/" + REPORTE_CONTRATO + ".jasper";
    }

    /** Dónde firma cada uno (página real del PDF, no fija): ver {@link PosicionesFirmaContrato}. */
    private ProveedorFirmaElectronica.PosicionesFirma posicionesFirma(Map<String, Object> parametros) throws Throwable {
        try {
            return PosicionesFirmaContrato.calcular(rutaJasper(), parametros);
        } catch (Exception e) {
            throw new IncomeException(ERR_POSICION_FIRMA + ": no se pudo ubicar la firma en el contrato: " + e.getMessage());
        }
    }

    /**
     * Código dactilar para el envío: el del cuerpo manda si viene; si no, el de la ficha del partícipe (CRD.ENTD.ENTDCDDC).
     * Si tampoco hay, CODIGO_DACTILAR_INVALIDO. Siempre 6 alfanuméricos en mayúsculas. Nunca se escribe en un log.
     */
    private static String resolverCodigoDactilar(String delCuerpo, Entidad participe) {
        String c = ValidacionFichaParticipe.normalizarCodigoDactilar(delCuerpo);
        if (c == null && participe != null) {
            c = ValidacionFichaParticipe.normalizarCodigoDactilar(participe.getCodigoDactilar());
        }
        if (c == null) {
            throw new IncomeException(ERR_CODIGO_DACTILAR_INVALIDO
                + ": el código dactilar debe tener 6 caracteres alfanuméricos (reverso de la cédula); no vino en el envío ni está en la ficha del partícipe");
        }
        return c;
    }

    @Override
    public byte[] imprimirContrato(Long idContrato) throws Throwable {
        System.out.println("imprimirContrato - FirmaContrato - idContrato: " + idContrato);
        if (idContrato == null) {
            throw new IncomeException(ERR_PARAMETRO_INVALIDO + ": idContrato es obligatorio");
        }
        Contrato contrato = contratoDaoService.find(new Contrato(), idContrato);
        if (contrato == null) {
            throw new IncomeException(ERR_CONTRATO_NO_ENCONTRADO + ": no existe el contrato " + idContrato);
        }
        // Solo lectura: el mismo armado y el mismo PDF del envío (punto único), sin proveedor, trámite ni adjunto.
        return generarPdfContrato(parametrosContrato(contrato));
    }

    /** Firmante por defecto: el partícipe. Valida cédula, nombre y al menos un medio de contacto, diciendo qué falta. */
    private FirmanteContrato armarFirmantePartícipe(Entidad participe) {
        List<String> faltan = new ArrayList<>();
        if (participe == null) {
            faltan.add("partícipe del contrato");
        } else {
            if (vacio(participe.getNumeroIdentificacion())) {
                faltan.add("cédula");
            }
            if (vacio(participe.getRazonSocial())) {
                faltan.add("nombre");
            }
        }
        String correo = null;
        String celular = null;
        if (participe != null) {
            correo = !vacio(participe.getCorreoPersonal()) ? participe.getCorreoPersonal().trim()
                : (!vacio(participe.getCorreoInstitucional()) ? participe.getCorreoInstitucional().trim() : null);
            celular = !vacio(participe.getMovil()) ? participe.getMovil().trim() : null;
            // Security Data exige correo Y celular del firmante (validación y notificación).
            if (correo == null) {
                faltan.add("correo (personal o institucional)");
            }
            if (celular == null) {
                faltan.add("celular");
            }
        }
        if (!faltan.isEmpty()) {
            throw new IncomeException(ERR_FIRMANTE_SIN_CONTACTO + ": al partícipe le falta: " + String.join(", ", faltan));
        }
        FirmanteContrato f = new FirmanteContrato();
        f.setOrden(1L);
        f.setRol(RolFirmanteContrato.PARTICIPE);
        f.setIdentificacion(participe.getNumeroIdentificacion().trim());
        f.setNombre(participe.getRazonSocial().trim());
        f.setCorreo(correo);
        f.setCelular(celular);
        f.setIdEntidad(participe.getCodigo());
        f.setEstado(Long.valueOf(EstadoFirmanteContrato.PENDIENTE));
        return f;
    }

    /**
     * Llama al proveedor. Éxito: trámite ENVIADO con su id externo. Falla del proveedor: queda en PENDIENTE_ENVIO con el
     * error (no lanza; ver la nota de la clase).
     */
    private ResultadoOperacionFirma enviarAlProveedor(FirmaContrato firma, List<FirmanteContrato> firmantes, byte[] pdf,
            String nombreDocumento, Entidad entidad, String usuario, String codigoDactilar,
            ProveedorFirmaElectronica.PosicionesFirma posiciones) throws Throwable {
        Adjunto firmado = null;
        try {
            // Datos del partícipe: la foto guardada en FRFR (una fila por trámite).
            ProveedorFirmaElectronica.DatosParticipe datos = new ProveedorFirmaElectronica.DatosParticipe();
            FirmanteContrato f = firmantes.get(0);
            datos.setIdentificacion(f.getIdentificacion());
            datos.setNombre(f.getNombre());
            datos.setCorreo(f.getCorreo());
            datos.setCelular(f.getCelular());
            datos.setCodigoDactilar(codigoDactilar); // solo en memoria: no se guarda ni se escribe en un log

            ProveedorFirmaElectronica.ResultadoEnvio r = proveedor().enviar(pdf, nombreDocumento, datos, posiciones);
            if (r == null || vacio(r.getIdExterno())) {
                throw new ProveedorFirmaException(ERR_RESPUESTA_PROVEEDOR_INVALIDA,
                    "el proveedor no devolvió el identificador del trámite");
            }
            firma.setIdExterno(r.getIdExterno());
            firma.setEstado(Long.valueOf(EstadoFirmaContrato.ENVIADO));
            firma.setFechaEnvio(LocalDateTime.now());
            firma.setError(null);
            if (r.getIdsFirmantes() != null && !r.getIdsFirmantes().isEmpty()) {
                f.setIdExterno(r.getIdsFirmantes().get(0));
            }
            String mensaje = "Enviado a firmar";
            List<String> avisos = new ArrayList<>();
            if (r.getPdfFirmado() != null && r.getPdfFirmado().length > 0) {
                // Respuesta inmediata: el proveedor ya devolvió el contrato firmado por los dos.
                firmado = registrarFirmado(firma, firmantes, r.getPdfFirmado(), entidad, usuario);
                mensaje = "Enviado y firmado";
                avisos.addAll(activarPorContratoFirmado(contratoDaoService.find(new Contrato(), firma.getIdContrato()), usuario));
            }
            for (FirmanteContrato fc : firmantes) {
                firmanteContratoDaoService.save(fc, fc.getCodigo());
            }
            firmaContratoDaoService.save(firma, firma.getCodigo());
            ResultadoOperacionFirma enviado = resultado(true, null, mensaje, firma, firmantes);
            enviado.setAvisos(avisos);
            return enviado;
        } catch (ProveedorFirmaException e) {
            firma.setError(truncar(e.getMessage()));
            firmaContratoDaoService.save(firma, firma.getCodigo());
            return resultado(false, e.getCodigo(), e.getMessage(), firma, firmantes);
        } catch (Throwable e) {
            borrarArchivoSilencioso(firmado);
            throw e;
        }
    }

    /**
     * Guarda el PDF firmado como adjunto («CONTRATO DE ADHESION FIRMADO») y cierra el trámite: FIRMADO con su fecha, y el
     * firmante FIRMADO (con la fecha que ya trajera del proveedor, o la de ahora). Sirve para la respuesta inmediata del
     * envío y para «Actualizar estado». No graba firma ni firmantes: lo hace el llamador.
     */
    private Adjunto registrarFirmado(FirmaContrato firma, List<FirmanteContrato> firmantes, byte[] pdfFirmado, Entidad entidad,
            String usuario) throws Throwable {
        Adjunto firmado = guardarAdjunto(pdfFirmado, nombreArchivo(firma.getIdContrato(), firma.getCodigo(), "firmado"),
            resolverTipoAdjunto(TIPO_ADJUNTO_FIRMADO), entidad, firma.getCodigo(), usuario);
        LocalDateTime ahora = LocalDateTime.now();
        firma.setIdAdjuntoFirmado(firmado.getCodigo());
        firma.setFechaFirma(ahora);
        firma.setEstado(Long.valueOf(EstadoFirmaContrato.FIRMADO));
        for (FirmanteContrato f : firmantes) {
            f.setEstado(Long.valueOf(EstadoFirmanteContrato.FIRMADO));
            if (f.getFechaFirma() == null) {
                f.setFechaFirma(ahora);
            }
        }
        return firmado;
    }

    private void aplicarEstadoFirmantes(List<FirmanteContrato> firmantes, List<ProveedorFirmaElectronica.EstadoFirmante> estados) {
        if (estados == null) {
            return;
        }
        for (ProveedorFirmaElectronica.EstadoFirmante e : estados) {
            for (FirmanteContrato f : firmantes) {
                if (f.getOrden() != null && f.getOrden().intValue() == e.getOrden()) {
                    f.setEstado(Long.valueOf(e.getEstado()));
                    f.setFechaFirma(e.getFechaFirma());
                }
            }
        }
    }

    /** Tamaño máximo del PDF firmado cargado a mano (10 MB). */
    static final int MAX_PDF_FIRMADO_BYTES = MAX_BYTES_FIRMADO;
    static final String ERR_PDF_INVALIDO = "PDF_INVALIDO";
    static final String ERR_TRAMITE_FIRMADO_EXISTENTE = "TRAMITE_FIRMADO_EXISTENTE";
    /** Proveedor del trámite creado por la carga manual del contrato firmado (FRCNPRVD): lo distingue de SECURITY_DATA. */
    static final String PROVEEDOR_MANUAL = "MANUAL";

    @Override
    @TransactionAttribute(TransactionAttributeType.REQUIRES_NEW)
    public ResultadoOperacionFirma cargarFirmadoManual(Long idContrato, String usuario, byte[] pdf) throws Throwable {
        System.out.println("cargarFirmadoManual - FirmaContrato - idContrato: " + idContrato);
        usuario = usuarioValidacionService.validar(usuario);
        if (idContrato == null) {
            throw new IncomeException(ERR_PARAMETRO_INVALIDO + ": idContrato es obligatorio");
        }
        if (pdf == null || pdf.length == 0) {
            throw new IncomeException(ERR_PDF_INVALIDO + ": no se recibió el PDF del contrato firmado");
        }
        if (pdf.length > MAX_PDF_FIRMADO_BYTES) {
            throw new IncomeException(ERR_PDF_INVALIDO + ": el PDF pesa más de " + (MAX_PDF_FIRMADO_BYTES / (1024 * 1024)) + " MB");
        }
        if (pdf.length < 5 || pdf[0] != '%' || pdf[1] != 'P' || pdf[2] != 'D' || pdf[3] != 'F') {
            throw new IncomeException(ERR_PDF_INVALIDO + ": el archivo no es un PDF (no empieza con %PDF)");
        }
        Contrato contrato = contratoDaoService.find(new Contrato(), idContrato);
        if (contrato == null) {
            throw new IncomeException(ERR_CONTRATO_NO_ENCONTRADO + ": no existe el contrato " + idContrato);
        }
        if (!esContratoVigente(contrato)) {
            throw new IncomeException(ERR_CONTRATO_NO_VIGENTE + ": el contrato " + idContrato
                + " no está vigente (inactivo o con fecha de terminación ya cumplida); solo se firma un contrato vigente");
        }
        // No se pisa un trámite: ni uno vivo (anúlelo antes, mismo criterio que el envío electrónico) ni uno ya firmado.
        for (FirmaContrato existente : firmaContratoDaoService.selectByContrato(idContrato)) {
            Long e = existente.getEstado();
            if (e != null && (e == EstadoFirmaContrato.PENDIENTE_ENVIO || e == EstadoFirmaContrato.ENVIADO)) {
                throw new IncomeException(ERR_TRAMITE_VIVO_EXISTENTE + ": el contrato " + idContrato
                    + " ya tiene un trámite de firma vivo (" + existente.getCodigo() + "); anúlelo antes de cargar el firmado");
            }
            if (e != null && e == EstadoFirmaContrato.FIRMADO) {
                throw new IncomeException(ERR_TRAMITE_FIRMADO_EXISTENTE + ": el contrato " + idContrato
                    + " ya tiene un contrato firmado (trámite " + existente.getCodigo() + "); no se reemplaza");
            }
        }
        TipoAdjunto tipoFirmado = resolverTipoAdjunto(TIPO_ADJUNTO_FIRMADO);
        Adjunto subido = null;
        try {
            LocalDateTime ahora = LocalDateTime.now();
            FirmaContrato firma = new FirmaContrato();
            firma.setIdContrato(idContrato);
            firma.setProveedor(PROVEEDOR_MANUAL);
            firma.setEstado(Long.valueOf(EstadoFirmaContrato.FIRMADO));
            firma.setHash(sha256(pdf));
            firma.setFechaFirma(ahora);
            firma.setFechaRegistro(ahora);
            firma.setUsuarioRegistro(usuario);
            firma = firmaContratoDaoService.save(firma, null);
            subido = guardarAdjunto(pdf, nombreArchivo(idContrato, firma.getCodigo(), "firmado"), tipoFirmado,
                contrato.getEntidad(), firma.getCodigo(), usuario);
            firma.setIdAdjuntoFirmado(subido.getCodigo());
            firma = firmaContratoDaoService.save(firma, firma.getCodigo());

            List<String> avisos = activarPorContratoFirmado(contrato, usuario);
            ResultadoOperacionFirma r = resultado(true, null, "Contrato firmado cargado", firma, new ArrayList<FirmanteContrato>());
            r.setAvisos(avisos);
            return r;
        } catch (Throwable e) {
            borrarArchivoSilencioso(subido);
            throw e;
        }
    }

    /**
     * PUNTO ÚNICO de la regla «contrato firmado → partícipe activo». Lo llaman la carga manual del firmado y el camino del
     * proveedor cuando el trámite queda FIRMADO. En la transacción del llamador. No lanza por datos faltantes: activa lo que puede
     * y devuelve avisos.
     * (a) Entidad NUEVO (9) pasa a ACTIVO (1); cualquier otro estado no se toca (un cesante o jubilado no se reactiva por esto).
     * (b) Si la entidad queda ACTIVO y no tiene historial de sueldo estado 99 (CRD.HSTR), se crea: sueldo = remuneración unificada
     *     del partícipe, porcentajes del contrato (jubilación CNTRPRAJ, cesantía CNTRPRAI), montos = sueldo × % / 100 a 2 decimales
     *     (misma lógica del script 468). Es lo que lee el archivo Petro con el rubro 242 en 0.
     * (c) En Petrocomercial el archivo exige rol Petro > 0: si falta, aviso (no se inventa).
     */
    private List<String> activarPorContratoFirmado(Contrato contrato, String usuario) throws Throwable {
        List<String> avisos = new ArrayList<>();
        Entidad ref = contrato != null ? contrato.getEntidad() : null;
        if (ref == null || ref.getCodigo() == null) {
            avisos.add("El contrato no tiene partícipe: no se activó nada.");
            return avisos;
        }
        Entidad entidad = entidadDaoService.find(new Entidad(), ref.getCodigo());
        if (entidad == null) {
            avisos.add("No existe la entidad " + ref.getCodigo() + ": no se activó nada.");
            return avisos;
        }
        long estado = entidad.getIdEstado() != null ? entidad.getIdEstado().longValue() : -1L;
        if (estado == EstadoParticipeEntidad.NUEVO) {
            entidad.setIdEstado(Long.valueOf(EstadoParticipeEntidad.ACTIVO));
            entidad = entidadDaoService.save(entidad, entidad.getCodigo());
            estado = EstadoParticipeEntidad.ACTIVO;
            avisos.add("El partícipe pasó de NUEVO a ACTIVO.");
        } else if (estado != EstadoParticipeEntidad.ACTIVO) {
            avisos.add("El partícipe está en estado " + estado + ": no se cambió (solo NUEVO pasa a ACTIVO) ni se creó su historial de sueldo.");
            return avisos;
        }

        // (b) respaldo: el historial de sueldo vigente para el archivo Petro (normalmente ya lo creó el alta del contrato). Mismo método.
        // Se consulta el motivo ANTES de crear: una IncomeException (rollback=true) que cruza el límite del EJB marca la transacción como rollback-only
        // aunque se atrape, y se deshará la carga del firmado y la activación.
        String motivoHstr = historialSueldoService.motivoNoCreable(entidad.getCodigo(), contrato.getPorcentajeAporteJubilacion(),
            contrato.getPorcentajeAporteIndividual());
        if (motivoHstr != null) {
            avisos.add("No entrará en el archivo Petro hasta corregir esto: " + motivoHstr);
        } else if (historialSueldoService.crearVigenteSiFalta(entidad.getCodigo(), contrato.getPorcentajeAporteJubilacion(),
                contrato.getPorcentajeAporteIndividual(), usuario) != null) {
            avisos.add("Se creó el historial de sueldo del partícipe para el archivo Petro.");
        }

        // (c) rol Petro en Petrocomercial
        if (entidad.getFilial() != null && entidad.getFilial().getCodigo() != null
                && entidad.getFilial().getCodigo().longValue() == Filiales.PETROCOMERCIAL
                && (entidad.getRolPetroComercial() == null || entidad.getRolPetroComercial().longValue() <= 0L)) {
            avisos.add("No entrará en el archivo Petro hasta asignarle el rol Petro (la filial Petrocomercial exige un rol mayor que 0).");
        }
        return avisos;
    }

    private ResultadoOperacionFirma resultado(boolean exito, String codigo, String mensaje, FirmaContrato firma,
            List<FirmanteContrato> firmantes) {
        ResultadoOperacionFirma r = new ResultadoOperacionFirma();
        r.setExito(exito);
        r.setCodigoError(codigo);
        r.setMensaje(mensaje);
        r.setTramite(new TramiteFirma(firma, firmantes));
        return r;
    }

    private FirmaContrato cargar(Long idFirma) throws Throwable {
        if (idFirma == null) {
            throw new IncomeException(ERR_PARAMETRO_INVALIDO + ": idFirma es obligatorio");
        }
        FirmaContrato firma = firmaContratoDaoService.find(new FirmaContrato(), idFirma);
        if (firma == null) {
            throw new IncomeException(ERR_TRAMITE_NO_ENCONTRADO + ": no existe el trámite de firma " + idFirma);
        }
        return firma;
    }

    /** Tipo de adjunto por nombre exacto y activo (igual que el certificado bancario): ni cero ni más de uno. */
    private TipoAdjunto resolverTipoAdjunto(String nombre) throws Throwable {
        List<TipoAdjunto> tipos = tipoAdjuntoDaoService.selectByNombre(nombre);
        if (tipos.size() != 1) {
            throw new IncomeException(ERR_TIPO_ADJUNTO_NO_CONFIGURADO + ": hay " + tipos.size()
                + " tipos de adjunto activos llamados '" + nombre + "' en CRD.TPDJ; debe haber exactamente uno"
                + " (docs/logica-negocio/crd/sql/376_DDL_FIRMA_ELECTRONICA_CONTRATO.sql)");
        }
        return tipos.get(0);
    }

    /** Sube el PDF a disco y crea su adjunto (ADJNIDRF = el trámite). Si el adjunto falla, borra el archivo. */
    private Adjunto guardarAdjunto(byte[] pdf, String nombre, TipoAdjunto tipo, Entidad entidad, Long idFirma, String usuario)
            throws Throwable {
        String ruta;
        try {
            ruta = fileService.uploadFileToPath(new ByteArrayInputStream(pdf), fileService.generarNombreUnico(nombre), CARPETA_FIRMAS);
        } catch (Throwable e) {
            throw new IncomeException("ERROR_ARCHIVO: no se pudo guardar el PDF del contrato: " + e.getMessage());
        }
        try {
            Adjunto adjunto = new Adjunto();
            adjunto.setEntidad(entidad);
            adjunto.setIdReferencia(idFirma);
            adjunto.setTipoAdjunto(tipo);
            adjunto.setNombreArchivo(nombre);
            adjunto.setUrlArchivo(ruta);
            adjunto.setMimeType("application/pdf");
            adjunto.setEstado(Long.valueOf(Estado.ACTIVO));
            adjunto.setFechaRegistro(LocalDateTime.now());
            adjunto.setUsuarioRegistro(usuario);
            return adjuntoDaoService.save(adjunto, null);
        } catch (Throwable e) {
            try {
                fileService.deleteFile(ruta);
            } catch (Throwable borrado) {
                System.err.println("No se pudo borrar el archivo huérfano " + ruta + ": " + borrado.getMessage());
            }
            throw e;
        }
    }

    private byte[] leerArchivo(Adjunto adjunto) throws Throwable {
        try (InputStream in = fileService.downloadFile(adjunto.getUrlArchivo())) {
            return in.readAllBytes();
        } catch (Throwable e) {
            throw new IncomeException(ERR_ARCHIVO_NO_DISPONIBLE + ": no se pudo leer el archivo " + adjunto.getNombreArchivo()
                + ": " + e.getMessage());
        }
    }

    private void borrarArchivoSilencioso(Adjunto adjunto) {
        if (adjunto == null || adjunto.getUrlArchivo() == null) {
            return;
        }
        try {
            fileService.deleteFile(adjunto.getUrlArchivo());
        } catch (Throwable borrado) {
            System.err.println("No se pudo borrar el archivo huérfano " + adjunto.getUrlArchivo() + ": " + borrado.getMessage());
        }
    }

    private static String nombreArchivo(Long idContrato, Long idFirma, String sufijo) {
        return "contrato-adhesion-" + idContrato + "-tramite-" + idFirma + "-" + sufijo + ".pdf";
    }

    private static String sha256(byte[] contenido) throws Exception {
        byte[] digest = MessageDigest.getInstance("SHA-256").digest(contenido);
        StringBuilder hex = new StringBuilder(64);
        for (byte b : digest) {
            hex.append(String.format("%02x", b));
        }
        return hex.toString();
    }

    private static String truncar(String texto) {
        if (texto == null) {
            return null;
        }
        return texto.length() > MAX_ERROR ? texto.substring(0, MAX_ERROR) : texto;
    }

    private static boolean vacio(String s) {
        return s == null || s.trim().isEmpty();
    }

    /**
     * Un contrato es firmable si está ACTIVO y, cuando tiene fecha de terminación, esa fecha todavía
     * es posterior a hoy. Un contrato creado con «Fecha Fin» a futuro (p. ej. a 5 años) sí se firma;
     * uno terminado hoy o antes, no. Única regla para el envío electrónico y la carga del firmado.
     */
    static boolean esContratoVigente(Contrato contrato) {
        if (contrato == null || contrato.getEstado() == null || contrato.getEstado() != EstadoContrato.ACTIVO) {
            return false;
        }
        return contrato.getFechaTerminacion() == null
            || contrato.getFechaTerminacion().toLocalDate().isAfter(LocalDate.now());
    }
}
