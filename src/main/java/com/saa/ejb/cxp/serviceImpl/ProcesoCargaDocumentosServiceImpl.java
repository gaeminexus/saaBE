package com.saa.ejb.cxp.serviceImpl;

import java.io.StringReader;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import javax.xml.parsers.DocumentBuilder;
import javax.xml.parsers.DocumentBuilderFactory;

import org.w3c.dom.Document;
import org.w3c.dom.Element;
import org.w3c.dom.NodeList;
import org.xml.sax.InputSource;

import com.saa.ejb.cxc.dao.FacturadorDaoService;
import com.saa.ejb.cxp.dao.CargaArchivoTxtDaoService;
import com.saa.ejb.cxp.dao.DetalleCargaTxtDaoService;
import com.saa.ejb.cxp.dao.DocumentoCxpDaoService;
import com.saa.ejb.cxp.dao.DetalleFacturaCompraDaoService;
import com.saa.ejb.cxp.dao.DetalleLiquidacionCompraCompraDaoService;
import com.saa.ejb.cxp.dao.DetalleNotaCreditoCompraDaoService;
import com.saa.ejb.cxp.dao.DetalleNotaDebitoCompraDaoService;
import com.saa.ejb.cxp.dao.DetalleRetencionCompraDaoService;
import com.saa.ejb.cxp.dao.FacturaCompraDaoService;
import com.saa.ejb.cxp.dao.FormaPagoFacturaCompraDaoService;
import com.saa.ejb.cxp.dao.LiquidacionCompraCompraDaoService;
import com.saa.ejb.cxp.dao.NotaCreditoCompraDaoService;
import com.saa.ejb.cxp.dao.NotaDebitoCompraDaoService;
import com.saa.ejb.cxp.dao.PathFacturaCompraDaoService;
import com.saa.ejb.cxp.dao.PathLiquidacionCompraCompraDaoService;
import com.saa.ejb.cxp.dao.PathNotaCreditoCompraDaoService;
import com.saa.ejb.cxp.dao.PathNotaDebitoCompraDaoService;
import com.saa.ejb.cxp.dao.PathRetencionCompraDaoService;
import com.saa.ejb.cxp.dao.RetencionCompraDaoService;
import com.saa.ejb.cxp.dao.RetencionCompraV2DaoService;
import com.saa.ejb.cxp.dao.ReembolsoFacturaCompraDaoService;
import com.saa.ejb.cxp.dao.GrupoProductoPagoDaoService;
import com.saa.ejb.cxp.dao.ProductoPagoDaoService;
import com.saa.ejb.cxp.service.ProcesoCargaDocumentosService;
import com.saa.basico.util.IncomeException;
import com.saa.model.cxc.Facturador;
import com.saa.model.cxp.GrupoProductoPago;
import com.saa.model.cxp.ProductoPago;
import com.saa.model.cnt.Periodo;
import com.saa.model.cxp.CargaArchivoTxt;
import com.saa.model.cxp.DetalleCargaTxt;
import com.saa.model.cxp.DocumentoCxp;
import com.saa.model.cxp.DetalleFacturaCompra;
import com.saa.model.cxp.DetalleLiquidacionCompraCompra;
import com.saa.model.cxp.DetalleNotaCreditoCompra;
import com.saa.model.cxp.DetalleNotaDebitoCompra;
import com.saa.model.cxp.DetalleRetencionCompra;
import com.saa.model.cxp.FacturaCompra;
import com.saa.model.cxp.FormaPagoFacturaCompra;
import com.saa.model.cxp.LiquidacionCompraCompra;
import com.saa.model.cxp.NombreEntidadesCompra;
import com.saa.model.cxp.NotaCreditoCompra;
import com.saa.model.cxp.NotaDebitoCompra;
import com.saa.model.cxp.PathFacturaCompra;
import com.saa.model.cxp.PathLiquidacionCompraCompra;
import com.saa.model.cxp.PathNotaCreditoCompra;
import com.saa.model.cxp.PathNotaDebitoCompra;
import com.saa.model.cxp.PathRetencionCompra;
import com.saa.model.cxp.RetencionCompra;
import com.saa.model.cxp.RetencionCompraV2;
import com.saa.model.cxp.ReembolsoFacturaCompra;
import com.saa.model.scp.Empresa;
import com.saa.model.scp.Usuario;
import com.saa.model.tsr.Titular;
import com.saa.rubros.AccionNovedad;
import com.saa.rubros.Estado;
import com.saa.rubros.EstadoDocumentoCxp;
import com.saa.rubros.EstadoNovedad;
import com.saa.rubros.OrigenReembolso;
import com.saa.rubros.ResultadoCargaTxt;
import com.saa.rubros.RolPersona;
import com.saa.rubros.TipoGrupoProductos;

import jakarta.ejb.EJB;
import jakarta.ejb.Stateless;
import jakarta.persistence.EntityManager;
import jakarta.persistence.PersistenceContext;

@Stateless
public class ProcesoCargaDocumentosServiceImpl implements ProcesoCargaDocumentosService {

    @PersistenceContext
    private EntityManager em;

    /** C17: anulación del asiento con la regla de período cerrado (reverso en período abierto). */
    @jakarta.ejb.EJB
    private com.saa.ejb.cnt.service.AsientoService asientoService;

    @EJB private CargaArchivoTxtDaoService   cargaArchivoTxtDaoService;
    @EJB private DetalleCargaTxtDaoService   detalleCargaTxtDaoService;
    @EJB private DocumentoCxpDaoService      documentoCxpDaoService;
    @EJB private FacturadorDaoService        facturadorDaoService;
    @EJB private com.saa.ejb.tsr.dao.PersonaCuentaContableDaoService personaCuentaContableDaoService;

    // Destinos DAO
    @EJB private FacturaCompraDaoService                  facturaCompraDaoService;
    // Anulación completa desde la bandeja: cada comprobante se anula con el servicio de su tipo.
    @EJB private com.saa.ejb.cxp.service.FacturaCompraService           facturaCompraService;
    @EJB private com.saa.ejb.cxp.service.NotaCreditoCompraService       notaCreditoCompraService;
    @EJB private com.saa.ejb.cxp.service.NotaDebitoCompraService        notaDebitoCompraService;
    @EJB private com.saa.ejb.cxp.service.LiquidacionCompraCompraService liquidacionCompraCompraService;
    @EJB private DetalleFacturaCompraDaoService           detalleFacturaCompraDaoService;
    @EJB private FormaPagoFacturaCompraDaoService         formaPagoFacturaCompraDaoService;
    @EJB private PathFacturaCompraDaoService              pathFacturaCompraDaoService;

    @EJB private NotaCreditoCompraDaoService              notaCreditoCompraDaoService;
    @EJB private DetalleNotaCreditoCompraDaoService       detalleNotaCreditoCompraDaoService;
    @EJB private PathNotaCreditoCompraDaoService          pathNotaCreditoCompraDaoService;

    @EJB private NotaDebitoCompraDaoService               notaDebitoCompraDaoService;
    @EJB private DetalleNotaDebitoCompraDaoService        detalleNotaDebitoCompraDaoService;
    @EJB private PathNotaDebitoCompraDaoService           pathNotaDebitoCompraDaoService;

    @EJB private LiquidacionCompraCompraDaoService        liquidacionCompraCompraDaoService;
    @EJB private DetalleLiquidacionCompraCompraDaoService detalleLiquidacionCompraCompraDaoService;
    @EJB private PathLiquidacionCompraCompraDaoService    pathLiquidacionCompraCompraDaoService;

    @EJB private RetencionCompraDaoService                retencionCompraDaoService;
    @EJB private DetalleRetencionCompraDaoService         detalleRetencionCompraDaoService;
    @EJB private PathRetencionCompraDaoService            pathRetencionCompraDaoService;

    @EJB private RetencionCompraV2DaoService              retencionCompraV2DaoService;

    @EJB private ReembolsoFacturaCompraDaoService         reembolsoFacturaCompraDaoService;

    @EJB private ProductoPagoDaoService                   productoPagoDaoService;
    @EJB private GrupoProductoPagoDaoService              grupoProductoPagoDaoService;

    @EJB private com.saa.ejb.tsr.dao.TitularDaoService    titularDaoService;
    @EJB private com.saa.ejb.cnt.service.AsientoContableService asientoContableService;

    @EJB private com.saa.ejb.cxp.service.AplicacionPagoCxpService aplicacionPagoCxpService;
    @EJB private com.saa.ejb.cxp.service.DocumentoSeguroCxpService documentoSeguroCxpService;

    // T3 (ATS): resuelve FCTCCSUS al registrar una factura de compra. No debe poder abortar el
    // registro del documento ni bloquear el lote -ver el uso en registrarFacturaCompra y el
    // marcado de "sustentoTributarioPendiente" en los dos call-sites de PASO 3-.
    @EJB private com.saa.ejb.cxp.service.SustentoTributarioService sustentoTributarioService;

    // El MISMO resolutor que usa la aplicación de pago, a nivel de DAO. Se llama
    // al DAO y no a AplicacionPagoCxpService.resolverFacturaCompraPorNumero
    // porque ese comunica el fallo con IncomeException, anotada
    // @ApplicationException(rollback = true): corre en esta transacción, así que
    // atraparla para devolver un bloqueante la dejaría marcada para rollback.
    // La consulta es la misma, de modo que los dos no pueden discrepar.
    @EJB private com.saa.ejb.cxp.dao.AplicacionPagoCxpDaoService aplicacionPagoCxpDaoService;

    @EJB private com.saa.ejb.cxc.service.AplicacionPagoCxcService aplicacionPagoCxcService;

    // El resolutor de la factura de VENTA, a nivel de DAO, por la misma razón que
    // el de compra: AplicacionPagoCxcService.resolverFacturaPorNumero comunica el
    // fallo con IncomeException y no se puede atrapar para continuar. La consulta
    // es la misma, así que el bloqueante y la aplicación de pago del Paso 4 no
    // pueden discrepar. Ver §11 decisión 18.
    @EJB private com.saa.ejb.cxc.dao.AplicacionPagoCxcDaoService aplicacionPagoCxcDaoService;
    // El DAO de tipos de asiento, no el servicio: TipoAsientoService.codigoByAlterno
    // comunica el "no existe" lanzando IncomeException, y esa no se puede atrapar
    // para seguir. Ver existeTipoAsiento y §11 decisión 18.
    @EJB private com.saa.ejb.cnt.dao.TipoAsientoDaoService      tipoAsientoDaoService;

    // Marcado del estado ERROR en transacción propia (REQUIRES_NEW).
    // Tiene que ser un bean DISTINTO inyectado con @EJB: si el método viviera en
    // esta misma clase, la llamada interna no pasaría por el proxy del contenedor,
    // no abriría transacción nueva y el marcado se perdería en el rollback igual
    // que antes. Ver MarcadoErrorDocumentoService.
    @EJB private com.saa.ejb.cxp.service.MarcadoErrorDocumentoService marcadoErrorDocumentoService;

    // -------------------------------------------------------
    // Estados — delegados a las interfaces de rubros (174-177)
    // -------------------------------------------------------
    private static final long ESTADO_LEIDO         = EstadoDocumentoCxp.LEIDO;
    private static final long ESTADO_XML_CARGADO   = EstadoDocumentoCxp.XML_CARGADO;
    private static final long ESTADO_REGISTRADO_BD = EstadoDocumentoCxp.REGISTRADO_BD;
    private static final long ESTADO_ERROR         = EstadoDocumentoCxp.ERROR;
    private static final long ESTADO_NOVEDAD       = EstadoDocumentoCxp.NOVEDAD;
    private static final long ESTADO_REVERTIDO     = EstadoDocumentoCxp.REVERTIDO;

    private static final long NOVEDAD_PENDIENTE    = EstadoNovedad.PENDIENTE;
    private static final long NOVEDAD_REEMPLAZADO  = EstadoNovedad.REEMPLAZADO;
    private static final long NOVEDAD_MANTENIDO    = EstadoNovedad.MANTENIDO;

    // Tipos de comprobante
    private static final String TIPO_FACTURA       = "Factura";
    private static final String TIPO_NOTA_CREDITO  = "Nota de Crédito";
    private static final String TIPO_NOTA_DEBITO   = "Nota de Débito";
    private static final String TIPO_LIQUIDACION   = "Liquidación de compra";
    private static final String TIPO_RETENCION     = "Comprobante de Retención";
    private static final String TIPO_RETENCION_V2  = "Comprobante de Retención electrónica versión 2.0";

    // =========================================================
    // FASE 1: Carga del archivo TXT
    // =========================================================
    @Override
    public Map<String, Object> cargarArchivoTxt(String contenidoTxt, String nombreArchivo,
                                                 Long idEmpresa, Long idUsuario, Long idPeriodo) throws Throwable {
        // U-3: lo primero, el usuario (idUsuario) existe; sin usuario válido no se hace nada.
        nombreUsuarioObligatorio(idUsuario);

        System.out.println("=== INICIO cargarArchivoTxt === archivo: " + nombreArchivo + " periodo=" + idPeriodo);

        Empresa empresa = em.find(Empresa.class, idEmpresa);
        Usuario usuario = em.find(Usuario.class, idUsuario);

        // Resolver período contable
        Periodo periodo = null;
        if (idPeriodo != null) {
            periodo = em.find(Periodo.class, idPeriodo);
            if (periodo == null)
                throw new Exception("Período contable no encontrado: " + idPeriodo);
        }

        // Obtener RUC del receptor desde el facturador de la empresa
        String rucReceptor = obtenerRucReceptor(idEmpresa);

        // Crear cabecera de carga
        CargaArchivoTxt cabecera = new CargaArchivoTxt();
        cabecera.setEmpresa(empresa);
        cabecera.setUsuario(usuario);
        cabecera.setFechaCarga(LocalDateTime.now());
        cabecera.setNombreArchivo(nombreArchivo);
        cabecera.setEstado(1L);
        cabecera.setPeriodoContable(periodo);
        cabecera = cargaArchivoTxtDaoService.save(cabecera, null);

        long totalRegistros = 0, nuevos = 0, duplicados = 0, novedades = 0, registradosConDiferencias = 0;
        List<Map<String, Object>> detallesResultado = new ArrayList<>();
        // Claves de acceso procesadas en ESTA carga (para detectar desaparecidos)
        java.util.Set<String> clavesEnEstaCarga = new java.util.HashSet<>();
        // Tipos de comprobante presentes en ESTA carga (para filtrar desaparecidos por tipo)
        java.util.Set<String> tiposEnEstaCarga = new java.util.HashSet<>();

        String[] lineas = contenidoTxt.split("\n");

        for (int i = 0; i < lineas.length; i++) {
            String linea = lineas[i].trim();
            if (linea.isEmpty()) continue;
            // Saltar encabezado
            if (linea.startsWith("RUC_EMISOR")) continue;

            String[] cols = linea.split("\t", -1);
            if (cols.length < 11) continue;

            totalRegistros++;

            String rucEmisor                 = cols[0].trim();
            String razonSocial               = cols[1].trim().toUpperCase();
            String tipoComprobante           = cols[2].trim();
            String serie                     = cols[3].trim();
            String claveAcceso               = cols[4].trim();
            String fechaAutorizacionStr      = cols[5].trim();
            String fechaEmisionStr           = cols[6].trim();
            String identificacionReceptor    = cols[7].trim();
            double valorSinImpuestos         = parseDouble(cols[8].trim());
            double iva                       = parseDouble(cols[9].trim());
            double importeTotal              = parseDouble(cols[10].trim());
            String numDocModificado          = cols.length > 11 ? cols[11].trim() : "";

            LocalDateTime fechaAutorizacion = parseFechaHora(fechaAutorizacionStr);
            LocalDateTime fechaEmision      = parseFechaHora(fechaEmisionStr);

            Map<String, Object> r = new HashMap<>();
            r.put("linea", i + 1);
            r.put("serie", serie);
            r.put("claveAcceso", claveAcceso);

            // Validar receptor
            if (rucReceptor != null && !identificacionReceptor.equals(rucReceptor)) {
                r.put("resultado", (long) ResultadoCargaTxt.IGNORADO);
                detallesResultado.add(r);                totalRegistros--;
                continue;
            }

            // Registrar clave como procesada en esta carga
            clavesEnEstaCarga.add(claveAcceso);
            tiposEnEstaCarga.add(tipoComprobante);

            // ── Buscar DocumentoCxp único por claveAcceso ──
            DocumentoCxp doc = buscarDocumentoPorClaveAcceso(claveAcceso);

            long resultadoLinea;
            String observacionLinea = null;

            if (doc == null) {
                // NUEVO: crear el documento maestro
                doc = new DocumentoCxp();
                doc.setEmpresa(empresa);
                doc.setRucEmisor(rucEmisor);
                doc.setRazonSocialEmisor(razonSocial);
                doc.setTipoComprobante(tipoComprobante);
                doc.setSerieComprobante(serie);
                doc.setClaveAcceso(claveAcceso);
                doc.setFechaAutorizacion(fechaAutorizacion);
                doc.setFechaEmision(fechaEmision);
                doc.setIdentificacionReceptor(identificacionReceptor);
                doc.setValorSinImpuestos(valorSinImpuestos);
                doc.setIva(iva);
                doc.setImporteTotal(importeTotal);
                doc.setNumeroDocumentoModificado(numDocModificado);
                doc.setEstadoDocumento(ESTADO_LEIDO);
                // Asignar período contable
                doc.setPeriodoContable(periodo != null ? periodo
                        : resolverPeriodoPorFecha(fechaEmision, idEmpresa));
                doc = documentoCxpDaoService.save(doc, null);
                nuevos++;
                resultadoLinea = (long) ResultadoCargaTxt.NUEVO;
            } else {
                // Ya existe: comparar valores
                // Para retenciones NO se comparan valores porque el TXT del SRI no reporta
                // totales confiables para este tipo de comprobante.
                boolean esRetencion = TIPO_RETENCION.equalsIgnoreCase(tipoComprobante)
                        || TIPO_RETENCION_V2.equalsIgnoreCase(tipoComprobante);

                String diferencias = esRetencion ? ""
                        : detectarDiferencias(doc, valorSinImpuestos, iva, importeTotal,
                                fechaAutorizacion, fechaEmision);

                if (doc.getEstadoDocumento() != null && doc.getEstadoDocumento() == EstadoDocumentoCxp.NO_ACEPTADO) {
                    // Lote #21: el fondo ya decidio no hacerse cargo: una nueva carga no cambia su estado ni genera novedad.
                    duplicados++;
                    resultadoLinea = (long) ResultadoCargaTxt.DUPLICADO;
                    observacionLinea = "Documento marcado como no aceptado por el fondo: sin cambios.";
                } else if (diferencias.isEmpty()) {
                    duplicados++;
                    resultadoLinea = (long) ResultadoCargaTxt.DUPLICADO;
                    observacionLinea = "Documento ya existía sin diferencias.";
                } else if (doc.getEstadoDocumento() == ESTADO_REGISTRADO_BD) {
                    // Documento ya registrado con asiento contable → NO modificar, solo reportar diferencia
                    registradosConDiferencias++;
                    resultadoLinea = (long) ResultadoCargaTxt.REGISTRADO_CON_DIFERENCIAS;
                    observacionLinea = "Documento ya registrado en BD con asiento contable, pero el SRI reporta valores diferentes: " + diferencias;
                    r.put("diferencias", diferencias);
                } else {
                    if (doc.getEstadoDocumento() == ESTADO_LEIDO
                            || doc.getEstadoDocumento() == ESTADO_XML_CARGADO
                            || doc.getEstadoDocumento() == ESTADO_REVERTIDO) {
                        doc.setValorSinImpuestos(valorSinImpuestos);
                        doc.setIva(iva);
                        doc.setImporteTotal(importeTotal);
                        doc.setFechaAutorizacion(fechaAutorizacion);
                        doc.setFechaEmision(fechaEmision);
                        doc.setEstadoDocumento(ESTADO_LEIDO);
                        doc.setNovedad(diferencias);
                        documentoCxpDaoService.save(doc, doc.getId());
                    } else if (doc.getEstadoDocumento() == ESTADO_NOVEDAD) {
                        doc.setNovedad(diferencias);
                        documentoCxpDaoService.save(doc, doc.getId());
                    }
                    novedades++;
                    resultadoLinea = (long) ResultadoCargaTxt.NOVEDAD;
                    r.put("diferencias", diferencias);
                }
            }

            // ── Registrar siempre la línea de esta carga ──
            DetalleCargaTxt linea2 = new DetalleCargaTxt();
            linea2.setCargaTxt(cabecera);
            linea2.setDocumento(doc);
            linea2.setValorSinImpuestosCarga(valorSinImpuestos);
            linea2.setIvaCarga(iva);
            linea2.setImporteTotalCarga(importeTotal);
            linea2.setFechaAutorizacionCarga(fechaAutorizacion);
            linea2.setFechaEmisionCarga(fechaEmision);
            linea2.setResultado(resultadoLinea);
            linea2.setObservacion(observacionLinea);
            detalleCargaTxtDaoService.save(linea2, null);

            r.put("resultado", resultadoLinea);
            r.put("idDocumentoCxp", doc.getId());
            detallesResultado.add(r);
        }

        // Actualizar cabecera con totales
        cabecera.setTotalRegistros(totalRegistros);
        cabecera.setRegistrosNuevos(nuevos);
        cabecera.setRegistrosDuplicados(duplicados);
        cabecera.setRegistrosNovedad(novedades);
        cargaArchivoTxtDaoService.save(cabecera, cabecera.getId());

        // ── Detectar documentos desaparecidos ──────────────────────────────────────
        // Si hay un periodo asociado: buscar documentos activos del mismo periodo que
        // NO aparecen en esta carga y marcarlos como NOVEDAD con motivo "DESAPARECIDO".
        long desaparecidos = 0;
        List<Map<String, Object>> desaparecidosDetalle = new ArrayList<>();
        if (periodo != null) {
            desaparecidos = detectarDocumentosDesaparecidos(
                    idEmpresa, periodo, clavesEnEstaCarga, tiposEnEstaCarga, cabecera, desaparecidosDetalle);
            // Actualizar cabecera con conteo real de novedades (incluye desaparecidos)
            cabecera.setRegistrosNovedad(novedades + desaparecidos);
            cargaArchivoTxtDaoService.save(cabecera, cabecera.getId());
        }

        Map<String, Object> resultado = new HashMap<>();
        resultado.put("idCargaTxt", cabecera.getId());
        resultado.put("nombreArchivo", nombreArchivo);
        resultado.put("totalRegistros", totalRegistros);
        resultado.put("nuevos", nuevos);
        resultado.put("duplicados", duplicados);
        resultado.put("novedades", novedades);
        resultado.put("registradosConDiferencias", registradosConDiferencias);
        resultado.put("desaparecidos", desaparecidos);
        resultado.put("detalles", detallesResultado);
        resultado.put("desaparecidosDetalle", desaparecidosDetalle);

        System.out.println("=== FIN cargarArchivoTxt === nuevos=" + nuevos
                + " duplicados=" + duplicados + " novedades=" + novedades
                + " registradosConDiferencias=" + registradosConDiferencias
                + " desaparecidos=" + desaparecidos);
        return resultado;
    }

    // =========================================================
    // FASE 2: Carga del XML  →  opera sobre DocumentoCxp
    // =========================================================
    // Método puente de compatibilidad — no está en la interfaz (usarlo internamente si es necesario)
    public Map<String, Object> cargarXmlDocumento(Long idDocumentoCxp, String contenidoXml,
                                                   String pathDestino, Long idUsuario) throws Throwable {
        // U-3: lo primero, el usuario (idUsuario) existe; sin usuario válido no se hace nada.
        nombreUsuarioObligatorio(idUsuario);
        return cargarXmlDocumento(idDocumentoCxp, contenidoXml, pathDestino, idUsuario, null);
    }

    @Override
    public Map<String, Object> cargarXmlDocumento(Long idDocumentoCxp, String contenidoXml,
                                                   String pathDestino, Long idUsuario,
                                                   Boolean esReembolsoBody) throws Throwable {
        // U-3: lo primero, el usuario (idUsuario) existe; sin usuario válido no se hace nada.
        nombreUsuarioObligatorio(idUsuario);

        System.out.println("=== cargarXmlDocumento idDocumentoCxp=" + idDocumentoCxp
                + " esReembolsoBody=" + esReembolsoBody);

        DocumentoCxp doc = documentoCxpDaoService.selectById(idDocumentoCxp,
                NombreEntidadesCompra.DOCUMENTO_CXP);
        if (doc == null)
            throw new Exception("DocumentoCxp no encontrado: " + idDocumentoCxp);
        exigirNoNoAceptado(doc);

        // ── Validar que el XML corresponde al documento esperado ──
        List<Map<String, Object>> errores = validarXmlContraDocumento(contenidoXml, doc);

        Map<String, Object> resultado = new HashMap<>();
        if (!errores.isEmpty()) {
            resultado.put("valido", false);
            resultado.put("errores", errores);
            resultado.put("documento", doc);
            System.out.println("=== cargarXmlDocumento VALIDACIÓN FALLIDA: " + errores);
            return resultado;
        }

        // ── XML válido: guardar y cambiar estado ──
        doc.setPathXml(pathDestino);
        doc.setFechaCargaXml(LocalDateTime.now());
        doc.setUsuarioCargaXml(em.find(Usuario.class, idUsuario));

        // §6.1 — Leer y persistir esReembolso en DCXP también en cargarXml.
        // El frontend usa el flujo de dos pasos: cargarXml (paso 1) + registrarBD (paso 2).
        // registrarBD lee esReembolso del documento ya persistido, no del request.
        // Por eso es CRÍTICO persistirlo aquí para que registrarBD lo encuentre.
        boolean marcadoBody = Boolean.TRUE.equals(esReembolsoBody);
        boolean yaMarcado   = doc.getEsReembolso() != null && doc.getEsReembolso() == 1L;
        boolean xmlTieneReembolsos = contenidoXml != null && contenidoXml.contains("<reembolsoDetalle>");
        if (marcadoBody || yaMarcado || xmlTieneReembolsos) {
            doc.setEsReembolso(1L);
        } else if (doc.getEsReembolso() == null) {
            doc.setEsReembolso(0L);
        }
        // OJO: si doc.getEsReembolso() ya era 1 (marcado antes desde la bandeja), NO pisarlo a 0.

        doc.setEstadoDocumento(ESTADO_XML_CARGADO);
        DocumentoCxp docActualizado = documentoCxpDaoService.save(doc, doc.getId());

        resultado.put("valido", true);
        resultado.put("documento", docActualizado);
        if (Boolean.valueOf(1L == (docActualizado.getEsReembolso() != null ? docActualizado.getEsReembolso() : 0L))) {
            resultado.put("esReembolso", true);
        }
        return resultado;
    }

    /**
     * Valida que el contenido del XML coincida con los datos esperados del DocumentoCxp.
     * Compara: claveAcceso, rucEmisor, razonSocialEmisor, importeTotal, valorSinImpuestos,
     *          iva, serieComprobante, fechaEmision.
     *
     * @return Lista de mensajes de error (vacía si todo es correcto)
     */
    private List<Map<String, Object>> validarXmlContraDocumento(String contenidoXml, DocumentoCxp doc) {
        List<Map<String, Object>> errores = new ArrayList<>();
        try {
            Document xmlDoc = parsearXmlComprobante(contenidoXml);

            // ── 1. Clave de acceso ──
            String claveXml = getXmlValueOuter(contenidoXml, "claveAccesoConsultada");
            if (claveXml.isEmpty()) claveXml = getXmlValueOuter(contenidoXml, "claveAcceso");
            if (claveXml.isEmpty()) claveXml = getXmlValue(xmlDoc, "claveAcceso");
            if (!claveXml.isEmpty() && !claveXml.equals(doc.getClaveAcceso())) {
                errores.add(errorDiff("claveAcceso", doc.getClaveAcceso(), claveXml));
            }

            // ── 2. RUC del emisor ──
            String rucXml = getXmlValue(xmlDoc, "ruc");
            if (rucXml.isEmpty()) rucXml = getXmlValue(xmlDoc, "rucEmisor");
            if (!rucXml.isEmpty() && !rucXml.equals(doc.getRucEmisor())) {
                errores.add(errorDiff("rucEmisor", doc.getRucEmisor(), rucXml));
            }

            // ── 3. Razón social del emisor ──
            // Solo se registra en log como advertencia: NO bloquea el proceso.
            // El orden de apellidos/nombres puede diferir entre el TXT del SRI y el XML (ej: persona natural).
            // La validación de identidad se garantiza con el RUC/identificación (campo 2 arriba).
            String razonXml = getXmlValue(xmlDoc, "razonSocial").toUpperCase();
            if (!razonXml.isEmpty() && doc.getRazonSocialEmisor() != null) {
                try {
                    int similitud = titularDaoService.calcularSimilitudNombre(razonXml, doc.getRazonSocialEmisor());
                    System.out.println("INFO razonSocial (similitud=" + similitud + "%): XML=[" + razonXml + "] DOC=[" + doc.getRazonSocialEmisor() + "]"
                        + (similitud < 92 ? " -- ADVERTENCIA: nombres difieren pero se continúa (identidad validada por RUC)" : ""));
                } catch (Throwable ex) {
                    System.out.println("WARN: No se pudo calcular similitud razonSocial: " + ex.getMessage());
                }
            }

            // ── 4. Número de serie / comprobante ──
            String estab      = getXmlValue(xmlDoc, "estab");
            String ptoEmi     = getXmlValue(xmlDoc, "ptoEmi");
            String secuencial = getXmlValue(xmlDoc, "secuencial");
            if (!estab.isEmpty() && !ptoEmi.isEmpty() && !secuencial.isEmpty()) {
                String serieXml = estab + "-" + ptoEmi + "-" + secuencial;
                if (doc.getSerieComprobante() != null
                        && !serieXml.equals(doc.getSerieComprobante())) {
                    errores.add(errorDiff("serieComprobante", doc.getSerieComprobante(), serieXml));
                }
            }

            // ── 5. Valor sin impuestos ──
            // Para retenciones el TXT del SRI reporta 0.0 en este campo → no comparar
            boolean esRetencionXml = TIPO_RETENCION.equalsIgnoreCase(doc.getTipoComprobante())
                    || TIPO_RETENCION_V2.equalsIgnoreCase(doc.getTipoComprobante());

            if (!esRetencionXml) {
                // ── Solo se valida importeTotal ──
                String importeTotalStr = getXmlValue(xmlDoc, "importeTotal");
                if (!importeTotalStr.isEmpty()) {
                    double importeTotalXml = parseDouble(importeTotalStr);
                    if (doc.getImporteTotal() != null
                            && Math.abs(importeTotalXml - doc.getImporteTotal()) > 0.01) {
                        errores.add(errorDiff("importeTotal",
                                String.valueOf(doc.getImporteTotal()),
                                String.valueOf(importeTotalXml)));
                    }
                }
            } // fin if (!esRetencionXml)

        } catch (Exception e) {
            Map<String, Object> err = new HashMap<>();
            err.put("campo", "xml");
            err.put("esperado", "XML válido");
            err.put("enXml", "Error al parsear: " + e.getMessage());
            errores.add(err);
        }
        return errores;
    }

    private Map<String, Object> errorDiff(String campo, String esperado, String enXml) {
        Map<String, Object> err = new HashMap<>();
        err.put("campo", campo);
        err.put("esperado", esperado);
        err.put("enXml", enXml);
        return err;
    }

    // =========================================================
    // FASE 2+3 UNIFICADA: Validar XML + Registrar en BD en un paso
    // =========================================================
    @Override
    public Map<String, Object> cargarXmlYRegistrar(Long idDocumentoCxp, String contenidoXml,
                                                    String pathDestino, Long idEmpresa,
                                                    Long idUsuario) throws Throwable {
        // U-3: lo primero, el usuario (idUsuario) existe; sin usuario válido no se hace nada.
        nombreUsuarioObligatorio(idUsuario);
        return cargarXmlYRegistrar(idDocumentoCxp, contenidoXml, pathDestino, idEmpresa, idUsuario,
                false, null);
    }

    @Override
    public Map<String, Object> cargarXmlYRegistrar(Long idDocumentoCxp, String contenidoXml,
                                                    String pathDestino, Long idEmpresa, Long idUsuario,
                                                    Boolean esSeguro, Long idDocumentoSeguro)
            throws Throwable {
        return cargarXmlYRegistrar(idDocumentoCxp, contenidoXml, pathDestino, idEmpresa, idUsuario,
                esSeguro, idDocumentoSeguro, false);
    }

    @Override
    public Map<String, Object> cargarXmlYRegistrar(Long idDocumentoCxp, String contenidoXml,
                                                    String pathDestino, Long idEmpresa, Long idUsuario,
                                                    Boolean esSeguro, Long idDocumentoSeguro, Boolean sinFactura)
            throws Throwable {
        // U-3: lo primero, el usuario (idUsuario) existe; sin usuario válido no se hace nada.
        nombreUsuarioObligatorio(idUsuario);

        System.out.println("=== cargarXmlYRegistrar idDocumentoCxp=" + idDocumentoCxp
                + " esSeguro=" + esSeguro + " sinFactura=" + sinFactura);
        boolean esSeguroEfectivo = Boolean.TRUE.equals(esSeguro);
        boolean esSinFactura = Boolean.TRUE.equals(sinFactura);

        DocumentoCxp doc = documentoCxpDaoService.selectById(idDocumentoCxp,
                NombreEntidadesCompra.DOCUMENTO_CXP);
        if (doc == null)
            throw new Exception("DocumentoCxp no encontrado: " + idDocumentoCxp);
        exigirNoNoAceptado(doc);
        exigirSinFacturaSoloEnRetencion(esSinFactura, doc);

        // Usuario real que dispara el registro: es el que queda en el asiento y en las aplicaciones.
        // Se resuelve ANTES de cambiar nada: sin idUsuario válido no se registra (nunca "SISTEMA").
        String usuarioAsiento = nombreUsuarioObligatorio(idUsuario);

        // ── 1. Validar XML contra el documento esperado ──
        List<Map<String, Object>> errores = validarXmlContraDocumento(contenidoXml, doc);
        if (!errores.isEmpty()) {
            Map<String, Object> resultado = new HashMap<>();
            resultado.put("valido", false);
            resultado.put("errores", errores);
            resultado.put("documento", doc);
            System.out.println("=== cargarXmlYRegistrar VALIDACIÓN FALLIDA: " + errores);
            return resultado;
        }

        // ── 2. Guardar path del XML y cambiar estado a XML_CARGADO ──
        doc.setPathXml(pathDestino);
        doc.setFechaCargaXml(LocalDateTime.now());
        doc.setUsuarioCargaXml(em.find(Usuario.class, idUsuario));
        // Flag de reembolso: se respeta si ya fue marcado por el usuario (DCXPESRM=1),
        // y se autodetecta desde el contenido del XML.
        boolean marcadoReembolso = doc.getEsReembolso() != null && doc.getEsReembolso() == 1L;
        boolean xmlTieneReembolsos = contenidoXml != null && contenidoXml.contains("<reembolsoDetalle>");
        if (marcadoReembolso || xmlTieneReembolsos) {
            doc.setEsReembolso(1L);
        } else if (doc.getEsReembolso() == null) {
            doc.setEsReembolso(0L);
        }
        // OJO: si doc.getEsReembolso() ya era 1 (marcado antes desde la bandeja), NO pisarlo a 0.
        doc.setEstadoDocumento(ESTADO_XML_CARGADO);
        doc = documentoCxpDaoService.save(doc, doc.getId());

        // ── 3. Registrar en tablas CXP ──
        String tipo = doc.getTipoComprobante();
        Map<String, Object> resultadoBD;

        try {
            if (TIPO_FACTURA.equalsIgnoreCase(tipo)) {
                resultadoBD = registrarFacturaCompra(doc, contenidoXml, idEmpresa, idUsuario,
                        false, null, esSeguroEfectivo, idDocumentoSeguro);
            } else if (TIPO_NOTA_CREDITO.equalsIgnoreCase(tipo)) {
                resultadoBD = registrarNotaCreditoCompra(doc, contenidoXml, idEmpresa, idUsuario,
                        esSeguroEfectivo, idDocumentoSeguro);
            } else if (TIPO_NOTA_DEBITO.equalsIgnoreCase(tipo)) {
                resultadoBD = registrarNotaDebitoCompra(doc, contenidoXml, idEmpresa, idUsuario,
                        esSeguroEfectivo, idDocumentoSeguro);
            } else if (TIPO_LIQUIDACION.equalsIgnoreCase(tipo)) {
                resultadoBD = registrarLiquidacionCompraCompra(doc, contenidoXml, idEmpresa, idUsuario);
            } else if (TIPO_RETENCION.equalsIgnoreCase(tipo) || TIPO_RETENCION_V2.equalsIgnoreCase(tipo)) {
                // Todas las retenciones recibidas se registran en RetencionCompraV2,
                // sin importar la version del comprobante: el parser tolera los dos
                // esquemas del SRI (ver obtenerDetallesRetencion / getValorDocSustento).
                // PGS.RTCM queda solo para consultar lo cargado antes de este cambio.
                resultadoBD = registrarRetencionCompraV2(doc, contenidoXml, idEmpresa, idUsuario, esSinFactura);
            } else {
                throw new Exception("Tipo de comprobante no soportado: " + tipo);
            }

            // Si el proveedor no fue encontrado → marcar ERROR y retornar sin registrar
            if (resultadoBD.containsKey("error")) {
                doc.setEstadoDocumento(ESTADO_ERROR);
                doc.setObservacion(resultadoBD.get("mensaje").toString());
                documentoCxpDaoService.save(doc, doc.getId());
                resultadoBD.put("valido", true);
                return resultadoBD;
            }

            // Si hay productos pendientes de clasificación → NO grabar en BD, esperar al usuario
            if (Boolean.TRUE.equals(resultadoBD.get("pendienteClasificacion"))) {
                doc.setEstadoDocumento(ESTADO_XML_CARGADO); // se mantiene en XML_CARGADO, no avanza
                doc.setObservacion("Productos pendientes de clasificación: " + resultadoBD.get("productosPendientes"));
                documentoCxpDaoService.save(doc, doc.getId());
                resultadoBD.put("valido", false);
                return resultadoBD;
            }

            doc.setIdDocumentoBD((Long) resultadoBD.get("idDocumentoBD"));
            doc.setTipoTablaDestino((String) resultadoBD.get("tipoTablaDestino"));
            doc.setFechaRegistroBD(LocalDateTime.now());
            doc.setUsuarioRegistroBD(em.find(Usuario.class, idUsuario));
            doc.setEstadoDocumento(ESTADO_REGISTRADO_BD);
            // T3 (ATS): no bloquea el registro, solo lo anota en la observación del documento
            // -mismo mecanismo de "pendiente por documento" que ya usa este proceso, pero sin
            // frenar el registro como sí hace pendienteClasificacion arriba-.
            if (Boolean.TRUE.equals(resultadoBD.get("sustentoTributarioPendiente"))) {
                doc.setObservacion("Sustento tributario (codSustento) sin resolver: "
                        + resultadoBD.get("advertenciaSustentoTributario"));
            }
            // P3-e2 G04: el aviso de los valores de terceros se CONCATENA, sin pisar el del sustento.
            doc.setObservacion(observacionConAvisoTerceros(doc.getObservacion(), resultadoBD.get("advertenciaValoresTerceros")));
            documentoCxpDaoService.save(doc, doc.getId());

            // ── Generar asiento contable (CXP) ────────────────────────────────
            // Solo si el registro fue exitoso (ESTADO_REGISTRADO_BD).
            // Si el asiento falla NO revertimos el registro — se advierte en el resultado.
            generarAsientoCxp(doc, usuarioAsiento, resultadoBD, idEmpresa);

        } catch (Exception e) {
            // El marcado NO puede hacerse sobre `doc` en esta transacción: al
            // re-lanzar, el rollback se lleva también el estado 4 y el documento
            // queda como si nunca hubiera fallado. Va en un bean aparte con
            // REQUIRES_NEW, que confirma el marcado por su cuenta.
            // Ver docs/logica-negocio/cxp/PLAN-CARGA-AUTOMATICA-SRI.md §7, fase 0.1.
            //
            // El try de aquí no es redundante con el que ya tiene marcarError: lo
            // que ese bean no puede atrapar es el cierre de su propia transacción,
            // que el contenedor hace después de que el método retorna. Lo que el
            // usuario tiene que ver es `e`, no un fallo del marcado.
            try {
                // N-8 (b): un rechazo por centro de costo NO deja el documento en ERROR: se revierte todo y el documento sigue XML_CARGADO,
                // para que el usuario lo reintente eligiendo el centro.
                if (!com.saa.ejb.cnt.util.CentroCostoException.esDe(e))
                marcadoErrorDocumentoService.marcarError(idDocumentoCxp,
                        "Error al registrar en BD: " + e.getMessage());
            } catch (Throwable t) {
                System.err.println("⚠ Falló el marcado en ERROR del DocumentoCxp "
                        + idDocumentoCxp + ": " + t.getMessage());
            }
            throw e;
        }

        resultadoBD.put("valido", true);
        return resultadoBD;
    }

    /**
     * C37 / D-126 (2026-11-19): deja en el resultado ({@code avisoSustentoTributario}) el aviso de la
     * regla del sustento, si lo hay. En esta carga el sustento se resuelve antes de generar el asiento,
     * así que el documento todavía no tiene centro de costo: con IVA cae a la regla del IVA (01) y lo
     * dice, para que contabilidad lo revise (D-126 da 02 si la compra es del centro de Administración).
     * No bloquea nada.
     */
    private void anotarAvisoSustento(Map<String, Object> r, String tipoDocumento, Long idDocumento) {
        try {
            com.saa.model.cxp.ResultadoSustento rs = sustentoTributarioService.evaluarSustento(tipoDocumento, idDocumento);
            if (rs != null && rs.getAviso() != null) {
                r.put("avisoSustentoTributario", rs.getAviso());
            }
        } catch (Throwable e) {
            System.out.println("ATENCION: no se pudo evaluar el aviso de codSustento de " + tipoDocumento + " "
                    + idDocumento + ": " + e.getMessage());
        }
    }

    /**
     * Obtiene el grupo "PENDIENTE DE CLASIFICAR" de la empresa.
     * Si no existe, lo crea automáticamente.
     */
    private GrupoProductoPago obtenerOCrearGrupoPendienteClasificar(Long idEmpresa) {
        try {
            @SuppressWarnings("unchecked")
            List<GrupoProductoPago> lista = em.createQuery(
                    "select g from GrupoProductoPago g " +
                    "where g.rubroTipoGrupoH = :tipo and g.empresa.codigo = :idEmpresa")
                    .setParameter("tipo", (long) TipoGrupoProductos.POR_CLASIFICAR)
                    .setParameter("idEmpresa", idEmpresa)
                    .setMaxResults(1).getResultList();
            if (!lista.isEmpty()) return lista.get(0);

            // No existe → crear automáticamente
            GrupoProductoPago grupo = new GrupoProductoPago();
            grupo.setNombre("POR CLASIFICAR");
            grupo.setRubroTipoGrupoH((long) TipoGrupoProductos.POR_CLASIFICAR);
            grupo.setEmpresa(em.find(Empresa.class, idEmpresa));
            grupo.setEstado(1L);
            return grupoProductoPagoDaoService.save(grupo, null);
        } catch (Throwable e) {
            throw new RuntimeException(
                    "No se pudo obtener/crear el grupo POR CLASIFICAR: " + e.getMessage(), e);
        }
    }

    /**
     * Busca un producto por nombre en la empresa. Si no existe lo crea en el grupo
     * "PENDIENTE DE CLASIFICAR" para no interrumpir el flujo de registro.
     */
    private ProductoPago obtenerOAutoCrearProducto(String nombre, String codigo, String codigoAux,
                                                    double precioUnitario, Long idEmpresa) {
        ProductoPago existente = buscarProductoPorNombre(nombre, idEmpresa);
        if (existente != null) {
            // Si el producto existe pero no tiene grupo asignado, asignarlo automáticamente
            if (existente.getGrupoProducto() == null) {
                GrupoProductoPago grupoPendiente = obtenerOCrearGrupoPendienteClasificar(idEmpresa);
                existente.setGrupoProducto(grupoPendiente);
                try {
                    existente = productoPagoDaoService.save(existente, existente.getId());
                    System.out.println("⚠ Producto '" + nombre + "' (ID=" + existente.getId()
                            + ") no tenía grupo asignado → asignado a POR CLASIFICAR automáticamente.");
                } catch (Throwable e) {
                    throw new RuntimeException(
                            "Error al asignar grupo al producto '" + nombre + "': " + e.getMessage(), e);
                }
            }
            return existente;
        }

        GrupoProductoPago grupoPendiente = obtenerOCrearGrupoPendienteClasificar(idEmpresa);
        ProductoPago nuevo = new ProductoPago();
        nuevo.setEmpresa(em.find(Empresa.class, idEmpresa));
        nuevo.setGrupoProducto(grupoPendiente);
        nuevo.setNombre(nombre);
        nuevo.setCodigo(codigo == null || codigo.isEmpty() ? null : codigo);
        nuevo.setCodigoAux(codigoAux == null || codigoAux.isEmpty() ? null : codigoAux);
        nuevo.setPrecioUnitario(precioUnitario);
        try {
            return productoPagoDaoService.save(nuevo, null);
        } catch (Throwable e) {
            throw new RuntimeException(
                    "Error al auto-crear producto '" + nombre + "': " + e.getMessage(), e);
        }
    }

    @Override
    public List<String> obtenerProductosPendientesDeClasificar(Long idFacturaCompra) throws Throwable {
        // Si la factura es reembolso, los pendientes se calculan desde RMBF, no desde DFCC
        @SuppressWarnings("unchecked")
        List<Long> esReembolsoList = em.createQuery(
                "select f.esReembolso from FacturaCompra f where f.id = :id")
                .setParameter("id", idFacturaCompra).setMaxResults(1).getResultList();
        boolean esReembolso = !esReembolsoList.isEmpty()
                && esReembolsoList.get(0) != null && esReembolsoList.get(0) == 1L;

        if (esReembolso) {
            @SuppressWarnings("unchecked")
            List<String> pendientes = em.createQuery(
                    "select p.nombre from ReembolsoFacturaCompra r, ProductoPago p, GrupoProductoPago g " +
                    "where p.id = r.producto and g.codigo = p.grupoProducto.codigo " +
                    "and r.factura.id = :idFactura and r.estado = 1 " +
                    "and g.rubroTipoGrupoH = :tipo")
                    .setParameter("idFactura", idFacturaCompra)
                    .setParameter("tipo", (long) TipoGrupoProductos.POR_CLASIFICAR)
                    .getResultList();
            return pendientes;
        }
        @SuppressWarnings("unchecked")
        List<String> pendientes = em.createQuery(
                "select df.descripcion from DetalleFacturaCompra df, ProductoPago p, GrupoProductoPago g " +
                "where p.id = df.producto and g.codigo = p.grupoProducto.codigo " +
                "and df.factura.id = :idFactura " +
                "and g.rubroTipoGrupoH = :tipo")
                .setParameter("idFactura", idFacturaCompra)
                .setParameter("tipo", (long) TipoGrupoProductos.POR_CLASIFICAR)
                .getResultList();
        return pendientes;
    }

    @Override
    public Map<String, String> extraerCamposBasicosXml(String contenidoXml) throws Throwable {
        Map<String, String> campos = new HashMap<>();

        String claveAcceso = getXmlValueOuter(contenidoXml, "claveAccesoConsultada");
        if (claveAcceso.isEmpty()) claveAcceso = getXmlValueOuter(contenidoXml, "claveAcceso");

        Document xmlDoc = parsearXmlComprobante(contenidoXml);

        if (claveAcceso.isEmpty()) claveAcceso = getXmlValue(xmlDoc, "claveAcceso");

        String ruc = getXmlValue(xmlDoc, "ruc");
        if (ruc.isEmpty()) ruc = getXmlValue(xmlDoc, "rucEmisor");

        String estab = getXmlValue(xmlDoc, "estab");
        String ptoEmi = getXmlValue(xmlDoc, "ptoEmi");
        String secuencial = getXmlValue(xmlDoc, "secuencial");
        String serie = (!estab.isEmpty() && !ptoEmi.isEmpty() && !secuencial.isEmpty())
                ? estab + "-" + ptoEmi + "-" + secuencial : "";

        campos.put("claveAcceso", claveAcceso);
        campos.put("rucEmisor", ruc);
        campos.put("razonSocialEmisor", getXmlValue(xmlDoc, "razonSocial"));
        campos.put("tipoComprobante", getXmlValue(xmlDoc, "codDoc"));
        campos.put("serieComprobante", serie);
        campos.put("importeTotal", getXmlValue(xmlDoc, "importeTotal"));
        return campos;
    }

    // =========================================================
    // FASE 3: Registro en BD desde XML  →  opera sobre DocumentoCxp
    // =========================================================
    @Override
    public Map<String, Object> registrarDocumentoBD(Long idDocumentoCxp,
                                                     Long idEmpresa, Long idUsuario) throws Throwable {
        // U-3: lo primero, el usuario (idUsuario) existe; sin usuario válido no se hace nada.
        nombreUsuarioObligatorio(idUsuario);
        return registrarDocumentoBD(idDocumentoCxp, idEmpresa, idUsuario, false, null);
    }

    @Override
    public Map<String, Object> registrarDocumentoBD(Long idDocumentoCxp, Long idEmpresa, Long idUsuario,
                                                      Boolean esIntermediario, Long idProductoIntermediario)
            throws Throwable {
        // U-3: lo primero, el usuario (idUsuario) existe; sin usuario válido no se hace nada.
        nombreUsuarioObligatorio(idUsuario);
        return registrarDocumentoBD(idDocumentoCxp, idEmpresa, idUsuario, esIntermediario,
                idProductoIntermediario, false, null);
    }

    @Override
    public Map<String, Object> registrarDocumentoBD(Long idDocumentoCxp, Long idEmpresa, Long idUsuario,
                                                      Boolean esIntermediario, Long idProductoIntermediario,
                                                      Boolean esSeguro, Long idDocumentoSeguro)
            throws Throwable {
        return registrarDocumentoBD(idDocumentoCxp, idEmpresa, idUsuario, esIntermediario,
                idProductoIntermediario, esSeguro, idDocumentoSeguro, false);
    }

    @Override
    public Map<String, Object> registrarDocumentoBD(Long idDocumentoCxp, Long idEmpresa, Long idUsuario,
                                                      Boolean esIntermediario, Long idProductoIntermediario,
                                                      Boolean esSeguro, Long idDocumentoSeguro, Boolean sinFactura)
            throws Throwable {

        System.out.println("=== registrarDocumentoBD idDocumentoCxp=" + idDocumentoCxp
                + " esIntermediario=" + esIntermediario + " esSeguro=" + esSeguro + " sinFactura=" + sinFactura);
        boolean esSinFactura = Boolean.TRUE.equals(sinFactura);

        DocumentoCxp doc = documentoCxpDaoService.selectById(idDocumentoCxp,
                NombreEntidadesCompra.DOCUMENTO_CXP);
        if (doc == null)
            throw new Exception("DocumentoCxp no encontrado: " + idDocumentoCxp);
        exigirNoNoAceptado(doc);
        exigirSinFacturaSoloEnRetencion(esSinFactura, doc);

        // Usuario real que dispara el registro: es el que queda en el asiento y en las aplicaciones.
        // Se resuelve ANTES de cambiar nada: sin idUsuario válido no se registra (nunca "SISTEMA").
        String usuarioAsiento = nombreUsuarioObligatorio(idUsuario);

        if (doc.getEstadoDocumento() == null || doc.getEstadoDocumento() != ESTADO_XML_CARGADO)
            throw new Exception("El documento debe tener estado XML_CARGADO (2). Estado actual: "
                    + doc.getEstadoDocumento());

        // Una factura de reembolso sin sustentos vuelve a estado 2 con la FCTC ya
        // creada (ver generarAsientoCxp). Sin esta guarda, volver a pulsar
        // "registrar" grabaria una segunda factura con su detalle. El documento se
        // completa ingresando los sustentos y contabilizando, no re-registrando.
        if (registroBDVigente(doc))
            throw new com.saa.basico.util.IncomeException("El documento ya esta registrado en "
                    + doc.getTipoTablaDestino() + " con id=" + doc.getIdDocumentoBD()
                    + ". Si es una factura de reembolso pendiente, ingrese los documentos sustento "
                    + "y contabilicela; si desea volver a registrarla, reviertala primero.");

        // D5 / §5.2 trampa (API-DOCUMENTOS-SEGUROS-CXP.md): la marca de un documento que quedó
        // pendiente de clasificar vive en la bandeja (DCXPESSG/DCXPPOSG, puesta por
        // registrarDesdeXml ANTES de intentar el registro). Si el body no trae esSeguro, se toma
        // la de la DCXP para que Gestión de Documentos no tenga que volver a marcarlo.
        boolean efectivoEsSeguro = Boolean.TRUE.equals(esSeguro)
                || (doc.getEsSeguro() != null && doc.getEsSeguro() == 1L);
        Long efectivoIdDocumentoSeguro = (idDocumentoSeguro != null) ? idDocumentoSeguro
                : doc.getIdDocumentoSeguro();

        String xmlContent = leerArchivoXml(doc);
        String tipo = doc.getTipoComprobante();
        Map<String, Object> resultado;

        try {
            if (TIPO_FACTURA.equalsIgnoreCase(tipo)) {
                resultado = registrarFacturaCompra(doc, xmlContent, idEmpresa, idUsuario,
                        Boolean.TRUE.equals(esIntermediario), idProductoIntermediario,
                        efectivoEsSeguro, efectivoIdDocumentoSeguro);
            } else if (TIPO_NOTA_CREDITO.equalsIgnoreCase(tipo)) {
                resultado = registrarNotaCreditoCompra(doc, xmlContent, idEmpresa, idUsuario,
                        efectivoEsSeguro, efectivoIdDocumentoSeguro);
            } else if (TIPO_NOTA_DEBITO.equalsIgnoreCase(tipo)) {
                resultado = registrarNotaDebitoCompra(doc, xmlContent, idEmpresa, idUsuario,
                        efectivoEsSeguro, efectivoIdDocumentoSeguro);
            } else if (TIPO_LIQUIDACION.equalsIgnoreCase(tipo)) {
                resultado = registrarLiquidacionCompraCompra(doc, xmlContent, idEmpresa, idUsuario);
            } else if (TIPO_RETENCION.equalsIgnoreCase(tipo) || TIPO_RETENCION_V2.equalsIgnoreCase(tipo)) {
                // Ver nota en el despacho de procesarDocumento: todas las
                // retenciones recibidas van a RetencionCompraV2.
                resultado = registrarRetencionCompraV2(doc, xmlContent, idEmpresa, idUsuario, esSinFactura);
            } else {
                throw new Exception("Tipo de comprobante no soportado: " + tipo);
            }

            // Si hay productos pendientes de clasificación → NO grabar en BD, esperar al usuario
            if (Boolean.TRUE.equals(resultado.get("pendienteClasificacion"))) {
                doc.setEstadoDocumento(ESTADO_XML_CARGADO); // se mantiene en XML_CARGADO
                doc.setObservacion("Productos pendientes de clasificación: " + resultado.get("productosPendientes"));
                documentoCxpDaoService.save(doc, doc.getId());
                return resultado;
            }

            doc.setIdDocumentoBD((Long) resultado.get("idDocumentoBD"));
            doc.setTipoTablaDestino((String) resultado.get("tipoTablaDestino"));
            doc.setFechaRegistroBD(LocalDateTime.now());
            doc.setUsuarioRegistroBD(em.find(Usuario.class, idUsuario));
            doc.setEstadoDocumento(ESTADO_REGISTRADO_BD);
            doc.setObservacion(null); // limpiar cualquier observación previa (ej: "Productos pendientes de clasificación")
            // T3 (ATS): igual que en procesarDocumento, no bloquea, solo anota.
            if (Boolean.TRUE.equals(resultado.get("sustentoTributarioPendiente"))) {
                doc.setObservacion("Sustento tributario (codSustento) sin resolver: "
                        + resultado.get("advertenciaSustentoTributario"));
            }
            // P3-e2 G04: el aviso de los valores de terceros se CONCATENA (despues del borrado de la observacion previa), sin pisar el del sustento.
            doc.setObservacion(observacionConAvisoTerceros(doc.getObservacion(), resultado.get("advertenciaValoresTerceros")));
            documentoCxpDaoService.save(doc, doc.getId());

            // ── Generar asiento contable (CXP) ────────────────────────────────
            // Solo si el registro fue exitoso (ESTADO_REGISTRADO_BD).
            // Si el asiento falla NO revertimos el registro — se advierte en el resultado.
            generarAsientoCxp(doc, usuarioAsiento, resultado, idEmpresa);

        } catch (Exception e) {
            // El marcado NO puede hacerse sobre `doc` en esta transacción: al
            // re-lanzar, el rollback se lleva también el estado 4 y el documento
            // queda como si nunca hubiera fallado. Va en un bean aparte con
            // REQUIRES_NEW, que confirma el marcado por su cuenta.
            // Ver docs/logica-negocio/cxp/PLAN-CARGA-AUTOMATICA-SRI.md §7, fase 0.1.
            //
            // El try de aquí no es redundante con el que ya tiene marcarError: lo
            // que ese bean no puede atrapar es el cierre de su propia transacción,
            // que el contenedor hace después de que el método retorna. Lo que el
            // usuario tiene que ver es `e`, no un fallo del marcado.
            try {
                // N-8 (b): un rechazo por centro de costo NO deja el documento en ERROR: se revierte todo y el documento sigue XML_CARGADO,
                // para que el usuario lo reintente eligiendo el centro.
                if (!com.saa.ejb.cnt.util.CentroCostoException.esDe(e))
                marcadoErrorDocumentoService.marcarError(idDocumentoCxp,
                        "Error al registrar en BD: " + e.getMessage());
            } catch (Throwable t) {
                System.err.println("⚠ Falló el marcado en ERROR del DocumentoCxp "
                        + idDocumentoCxp + ": " + t.getMessage());
            }
            throw e;
        }

        return resultado;
    }

    @Override
    public Map<String, Object> registrarDocumentoBD(Long idDocumentoCxp, Long idEmpresa, Long idUsuario,
                                                      Boolean esIntermediario, Long idProductoIntermediario,
                                                      String observacionAdicional)
            throws Throwable {
        // U-3: lo primero, el usuario (idUsuario) existe; sin usuario válido no se hace nada.
        nombreUsuarioObligatorio(idUsuario);

        System.out.println("=== registrarDocumentoBD (con observación adicional) idDocumentoCxp="
                + idDocumentoCxp);

        // Único punto que escribe DCXPOBAD (docs/.../PLAN-OBSERVACION-ASIENTO-DOCUMENTOS-CXP.md §2.1-2):
        // se carga y valida el documento ANTES de cualquier bloqueante, se normaliza y graba la
        // observación, y recién después sigue el flujo normal de registro (que vuelve a cargar el
        // documento por su cuenta). Así, si el registro se corta por productos pendientes, la
        // observación ya quedó guardada para cuando se complete.
        DocumentoCxp doc = documentoCxpDaoService.selectById(idDocumentoCxp,
                NombreEntidadesCompra.DOCUMENTO_CXP);
        if (doc == null)
            throw new Exception("DocumentoCxp no encontrado: " + idDocumentoCxp);
        exigirNoNoAceptado(doc);

        if (doc.getEstadoDocumento() == null || doc.getEstadoDocumento() != ESTADO_XML_CARGADO)
            throw new Exception("El documento debe tener estado XML_CARGADO (2). Estado actual: "
                    + doc.getEstadoDocumento());

        String obs = observacionAdicional == null ? null : observacionAdicional.trim();
        if (obs != null && obs.isEmpty())
            obs = null;
        if (obs != null && obs.length() > 500)
            throw new com.saa.basico.util.IncomeException(
                    "La observación adicional admite hasta 500 caracteres (se recibieron "
                    + obs.length() + ").");

        doc.setObservacionAdicional(obs);
        documentoCxpDaoService.save(doc, doc.getId());

        return registrarDocumentoBD(idDocumentoCxp, idEmpresa, idUsuario, esIntermediario,
                idProductoIntermediario);
    }

    @Override
    public Map<String, Object> registrarDocumentoBD(Long idDocumentoCxp, Long idEmpresa, Long idUsuario,
                                                      Boolean esIntermediario, Long idProductoIntermediario,
                                                      String observacionAdicional, Boolean esSeguro,
                                                      Long idDocumentoSeguro)
            throws Throwable {
        return registrarDocumentoBD(idDocumentoCxp, idEmpresa, idUsuario, esIntermediario,
                idProductoIntermediario, observacionAdicional, esSeguro, idDocumentoSeguro, false);
    }

    @Override
    public Map<String, Object> registrarDocumentoBD(Long idDocumentoCxp, Long idEmpresa, Long idUsuario,
                                                      Boolean esIntermediario, Long idProductoIntermediario,
                                                      String observacionAdicional, Boolean esSeguro,
                                                      Long idDocumentoSeguro, Boolean sinFactura)
            throws Throwable {
        // U-3: lo primero, el usuario (idUsuario) existe; sin usuario válido no se hace nada.
        nombreUsuarioObligatorio(idUsuario);

        System.out.println("=== registrarDocumentoBD (con observación adicional y marca de seguros) "
                + "idDocumentoCxp=" + idDocumentoCxp);

        // Mismo criterio que la sobrecarga de 6 parámetros: la observación adicional se valida y
        // graba ANTES de cualquier bloqueante, y recién después sigue el flujo normal de registro.
        DocumentoCxp doc = documentoCxpDaoService.selectById(idDocumentoCxp,
                NombreEntidadesCompra.DOCUMENTO_CXP);
        if (doc == null)
            throw new Exception("DocumentoCxp no encontrado: " + idDocumentoCxp);
        exigirNoNoAceptado(doc);

        if (doc.getEstadoDocumento() == null || doc.getEstadoDocumento() != ESTADO_XML_CARGADO)
            throw new Exception("El documento debe tener estado XML_CARGADO (2). Estado actual: "
                    + doc.getEstadoDocumento());

        String obs = observacionAdicional == null ? null : observacionAdicional.trim();
        if (obs != null && obs.isEmpty())
            obs = null;
        if (obs != null && obs.length() > 500)
            throw new com.saa.basico.util.IncomeException(
                    "La observación adicional admite hasta 500 caracteres (se recibieron "
                    + obs.length() + ").");

        doc.setObservacionAdicional(obs);
        documentoCxpDaoService.save(doc, doc.getId());

        // S29: la marca se valida ANTES de grabar la observación adicional.
        exigirSinFacturaSoloEnRetencion(Boolean.TRUE.equals(sinFactura), doc);

        return registrarDocumentoBD(idDocumentoCxp, idEmpresa, idUsuario, esIntermediario,
                idProductoIntermediario, esSeguro, idDocumentoSeguro, sinFactura);
    }

    /** S29: {@code sinFactura} solo vale para una retención recibida; para cualquier otro comprobante se rechaza antes de tocar nada. */
    private void exigirSinFacturaSoloEnRetencion(boolean sinFactura, DocumentoCxp doc) throws Throwable {
        if (sinFactura && !(TIPO_RETENCION.equalsIgnoreCase(doc.getTipoComprobante())
                || TIPO_RETENCION_V2.equalsIgnoreCase(doc.getTipoComprobante()))) {
            throw new com.saa.basico.util.IncomeException("La marca «sin factura» solo vale para una retención recibida, y el documento "
                    + doc.getId() + " es un comprobante de tipo '" + doc.getTipoComprobante() + "'. Quite la marca y vuelva a registrarlo.");
        }
    }

    // =========================================================
    // FASE 4: Resolver novedad  →  opera sobre DocumentoCxp
    // =========================================================
    // Método puente de compatibilidad — no está en la interfaz
    public Map<String, Object> resolverNovedad(Long idDocumentoCxp, Integer accion,
                                                String contenidoXml, String pathDestino,
                                                Long idUsuario) throws Throwable {
        // U-3: lo primero, el usuario (idUsuario) existe; sin usuario válido no se hace nada.
        nombreUsuarioObligatorio(idUsuario);
        return resolverNovedad(idDocumentoCxp, accion, contenidoXml, pathDestino, idUsuario, null);
    }

    @Override
    public Map<String, Object> resolverNovedad(Long idDocumentoCxp, Integer accion,
                                                String contenidoXml, String pathDestino,
                                                Long idUsuario, Boolean esReembolsoBody) throws Throwable {

        System.out.println("=== resolverNovedad idDocumentoCxp=" + idDocumentoCxp
                + " accion=" + accion + " esReembolsoBody=" + esReembolsoBody);
        // U-3: lo primero, el usuario existe (antes solo se resolvía con em.find, sin validar).
        String usuarioNovedad = nombreUsuarioObligatorio(idUsuario);

        DocumentoCxp doc = documentoCxpDaoService.selectById(idDocumentoCxp,
                NombreEntidadesCompra.DOCUMENTO_CXP);
        if (doc == null)
            throw new Exception("DocumentoCxp no encontrado: " + idDocumentoCxp);

        if (doc.getEstadoDocumento() == null || doc.getEstadoDocumento() != ESTADO_NOVEDAD)
            throw new Exception("El documento debe tener estado NOVEDAD (5). Estado actual: "
                    + doc.getEstadoDocumento());

        Map<String, Object> resultado = new HashMap<>();

        if (AccionNovedad.REEMPLAZAR == accion) {
            if (doc.getIdDocumentoBD() != null) {
                revertirRegistrosBD(doc, usuarioNovedad);
            }
            doc.setPathXml(pathDestino);
            doc.setFechaCargaXml(LocalDateTime.now());
            doc.setUsuarioCargaXml(em.find(Usuario.class, idUsuario));
            doc.setEstadoDocumento(ESTADO_XML_CARGADO);
            doc.setEstadoNovedad(NOVEDAD_REEMPLAZADO);

            // §Novedad 2 — si el frontend envía esReembolso marcado, setearlo ANTES de re-registrar.
            // Usar el mismo helper leerFlagReembolso; nunca pisar a 0 un flag ya en 1.
            if (Boolean.TRUE.equals(esReembolsoBody)) {
                doc.setEsReembolso(1L);
            } else if (doc.getEsReembolso() == null) {
                doc.setEsReembolso(0L);
            }
            // Si esReembolsoBody es null o false y el doc ya tenía 1 → no pisar

            documentoCxpDaoService.save(doc, doc.getId());

            Long idEmpresa = obtenerEmpresaPorReceptor(doc.getIdentificacionReceptor());
            resultado = registrarDocumentoBD(idDocumentoCxp, idEmpresa, idUsuario);
            resultado.put("accion", AccionNovedad.REEMPLAZAR);

        } else if (AccionNovedad.MANTENER == accion) {
            // Devolver el documento a un estado operativo (§ítem BE-5): MANTENER
            // solo tocaba estadoNovedad y dejaba estadoDocumento clavado en
            // NOVEDAD (5), donde la pantalla no ofrece ningún botón (ni
            // Registrar ni Subir XML) — el documento quedaba entrampado para
            // siempre. Mismo criterio de "tiene XML" que ya usa
            // DescargaXmlDocumentoServiceImpl:76.
            boolean tieneXml = doc.getPathXml() != null && !doc.getPathXml().trim().isEmpty();
            doc.setEstadoDocumento(tieneXml ? ESTADO_XML_CARGADO : ESTADO_LEIDO);
            doc.setEstadoNovedad(NOVEDAD_MANTENIDO);
            doc.setObservacion("Usuario decidió mantener el documento previo.");
            documentoCxpDaoService.save(doc, doc.getId());
            resultado.put("accion", AccionNovedad.MANTENER);
            resultado.put("mensaje", "Se mantiene el documento sin cambios.");
        } else {
            throw new Exception("Acción no válida. Use "
                    + AccionNovedad.REEMPLAZAR + " (REEMPLAZAR) o "
                    + AccionNovedad.MANTENER + " (MANTENER).");
        }

        return resultado;
    }

    // =========================================================
    // FASE 5: Revertir documento  →  opera sobre DocumentoCxp
    // =========================================================
    @Override
    public Map<String, Object> revertirDocumento(Long idDocumentoCxp, Long idUsuario) throws Throwable {

        System.out.println("=== revertirDocumento idDocumentoCxp=" + idDocumentoCxp);
        // U-3: lo primero, el usuario existe.
        String usuarioReversion = nombreUsuarioObligatorio(idUsuario);

        DocumentoCxp doc = documentoCxpDaoService.selectById(idDocumentoCxp,
                NombreEntidadesCompra.DOCUMENTO_CXP);
        if (doc == null)
            throw new Exception("DocumentoCxp no encontrado: " + idDocumentoCxp);

        if (doc.getEstadoDocumento() == null || doc.getEstadoDocumento() != ESTADO_REGISTRADO_BD)
            throw new Exception("Solo se pueden revertir documentos con estado REGISTRADO_BD (3). Estado actual: "
                    + doc.getEstadoDocumento());

        revertirRegistrosBD(doc, usuarioReversion);

        doc.setEstadoDocumento(ESTADO_REVERTIDO);
        doc.setFechaReversion(LocalDateTime.now());
        doc.setUsuarioReversion(em.find(Usuario.class, idUsuario));
        documentoCxpDaoService.save(doc, doc.getId());

        Map<String, Object> resultado = new HashMap<>();
        resultado.put("mensaje", "Documento revertido correctamente.");
        resultado.put("idDocumentoCxp", idDocumentoCxp);
        resultado.put("idDocumentoBD", doc.getIdDocumentoBD());
        resultado.put("tipoTablaDestino", doc.getTipoTablaDestino());
        return resultado;
    }

    // =========================================================
    // Caso B — recontabilizar, en dos pasos
    //
    // Los dos pasos son deliberados (decisión del usuario, 2026-08-31): entre uno y otro es
    // cuando se corrige la cuenta contable del grupo de producto, que es el motivo por el que
    // se recontabiliza. Un solo botón no dejaría espacio para eso.
    //
    // NINGUNO DE LOS DOS BORRA NADA. La factura, sus detalles y sus paths quedan intactos: lo
    // único que cambia es el asiento. Se puede hacer así porque DetalleFacturaCompra no guarda
    // ninguna cuenta contable — generarAsientoFacturaCompra las resuelve del catálogo cada vez
    // que corre. Reprocesar el XML habría recreado una factura idéntica y, de paso, exigido
    // borrar la factura vieja: justo el ORA-02292 que originó este frente.
    // =========================================================

    /** PASO 1 del caso B. Anula el asiento y deja el documento pendiente de contabilizar. */
    @Override
    public Map<String, Object> anularContabilidadDocumento(Long idDocumentoCxp, String motivo,
            Long idUsuario) throws Throwable {
        // U-3: lo primero, el usuario (idUsuario) existe; sin usuario válido no se hace nada.
        nombreUsuarioObligatorio(idUsuario);

        System.out.println("=== anularContabilidadDocumento idDocumentoCxp=" + idDocumentoCxp);

        DocumentoCxp doc = documentoCxpDaoService.selectById(idDocumentoCxp,
                NombreEntidadesCompra.DOCUMENTO_CXP);
        if (doc == null)
            throw new Exception("DocumentoCxp no encontrado: " + idDocumentoCxp);

        if (doc.getEstadoDocumento() == null || doc.getEstadoDocumento() != ESTADO_REGISTRADO_BD)
            throw new com.saa.basico.util.IncomeException(
                    "Solo se puede anular la contabilidad de documentos en estado REGISTRADO_BD (3). "
                    + "Estado actual: " + doc.getEstadoDocumento());

        // El pago se anula APARTE (decisión del usuario): acá sólo se verifica que no quede
        // ninguno vigente. Un pago vivo contra un asiento anulado dejaría la factura pagada y
        // sin contrapartida contable, que es un descuadre que no avisa.
        validarSinPagosVigentes(doc, "anular la contabilidad");

        anularAsientoDeDocumento(doc.getTipoTablaDestino(), doc.getIdDocumentoBD(), nombreUsuarioObligatorio(idUsuario),
                motivo != null && !motivo.trim().isEmpty() ? motivo.trim()
                        : "Anulación de la contabilidad del documento cargado " + idDocumentoCxp);

        doc.setEstadoDocumento(ESTADO_XML_CARGADO);
        doc.setObservacion("CONTABILIDAD ANULADA" + (motivo != null && !motivo.trim().isEmpty()
                ? ": " + motivo.trim() : "") + " — pendiente de recontabilizar.");
        documentoCxpDaoService.save(doc, doc.getId());

        Map<String, Object> resultado = new HashMap<>();
        resultado.put("exito", true);
        resultado.put("idDocumentoCxp", idDocumentoCxp);
        resultado.put("estadoDocumento", doc.getEstadoDocumento());
        resultado.put("mensaje", "FACTURA_COMPRA".equals(doc.getTipoTablaDestino())
                ? "Contabilidad anulada. Corrija las cuentas del grupo de producto "
                        + "y luego use Recontabilizar para generar el asiento nuevo."
                : "Contabilidad anulada. Este tipo de documento no se puede recontabilizar: si el emisor lo anuló, "
                        + "use Anular; si necesita un asiento nuevo, avise a sistemas.");
        return resultado;
    }

    /** PASO 2 del caso B. Genera el asiento nuevo con las cuentas ya corregidas. */
    @Override
    public Map<String, Object> recontabilizarDocumento(Long idDocumentoCxp, Long idUsuario)
            throws Throwable {

        System.out.println("=== recontabilizarDocumento idDocumentoCxp=" + idDocumentoCxp);

        // Usuario real que dispara la recontabilización (nunca "SISTEMA"): se valida antes de tocar nada.
        String usuario = nombreUsuarioObligatorio(idUsuario);

        DocumentoCxp doc = documentoCxpDaoService.selectById(idDocumentoCxp,
                NombreEntidadesCompra.DOCUMENTO_CXP);
        if (doc == null)
            throw new Exception("DocumentoCxp no encontrado: " + idDocumentoCxp);

        validarRecontabilizable(doc);

        Long idDocBD = doc.getIdDocumentoBD();
        FacturaCompra fc = em.find(FacturaCompra.class, idDocBD);
        if (fc == null)
            throw new Exception("La factura " + idDocBD + " ya no existe.");

        Long idEmpresa = doc.getEmpresa() != null ? doc.getEmpresa().getCodigo() : null;
        if (idEmpresa == null)
            throw new com.saa.basico.util.IncomeException(
                    "El documento no tiene empresa asignada; no se puede contabilizar.");

        com.saa.model.cnt.Asiento asiento;
        try {
            asiento = asientoContableService.generarAsientoFacturaCompra(
                    idDocBD, idEmpresa,
                    com.saa.rubros.TipoAsientos.FACTURAS_COMPRA,
                    // El asiento lleva LocalDate y la factura guarda LocalDateTime.
                    // Mismo recorte que hace el registro original (:1933).
                    fc.getFecha() != null ? fc.getFecha().toLocalDate() : java.time.LocalDate.now(),
                    conObservacionAdicional("Factura compra (recontabilizada): "
                            + nvlStr(fc.getNumero(), String.valueOf(idDocBD)), doc),
                    usuario);
        } catch (Throwable t) {
            // Se deja el documento en XML_CARGADO: si la cuenta sigue mal, el usuario corrige y
            // vuelve a intentar sin tener que rehacer el paso 1.
            throw new com.saa.basico.util.IncomeException(
                    "No se pudo generar el asiento: " + t.getMessage()
                    + ". El documento queda pendiente de contabilizar; corrija y reintente.");
        }

        doc.setEstadoDocumento(ESTADO_REGISTRADO_BD);
        doc.setObservacion("Recontabilizado" + (asiento != null && asiento.getNumeroAlterno() != null
                ? " — asiento " + asiento.getNumeroAlterno() : "") + ".");
        documentoCxpDaoService.save(doc, doc.getId());

        Map<String, Object> resultado = new HashMap<>();
        resultado.put("exito", true);
        resultado.put("idDocumentoCxp", idDocumentoCxp);
        resultado.put("estadoDocumento", doc.getEstadoDocumento());
        resultado.put("asiento", asiento != null ? asiento.getNumeroAlterno() : null);
        resultado.put("mensaje", "Documento recontabilizado correctamente.");
        return resultado;
    }

    /** Condiciones para contabilizar una factura como de intermediario: producto, grupo y cuenta contable. Vacía = se puede. */
    private List<Map<String, Object>> bloqueantesProductoIntermediario(Long idProductoIntermediario) {
        List<Map<String, Object>> bloqueantes = new ArrayList<>();
        if (idProductoIntermediario == null) {
            bloqueantes.add(bloqueanteIntermediario("INTERMEDIARIO_SIN_PRODUCTO",
                    "Una factura de intermediario necesita el producto al que se contabiliza."));
            return bloqueantes;
        }
        ProductoPago producto = em.find(ProductoPago.class, idProductoIntermediario);
        if (producto == null) {
            bloqueantes.add(bloqueanteIntermediario("INTERMEDIARIO_PRODUCTO_INEXISTENTE",
                    "Producto ID " + idProductoIntermediario + " no encontrado en BD."));
        } else if (producto.getGrupoProducto() == null) {
            bloqueantes.add(bloqueanteIntermediario("INTERMEDIARIO_SIN_GRUPO", "Producto '" + producto.getNombre()
                    + "' no tiene grupo asignado. Clasifíquelo antes de registrar la factura de intermediario."));
        } else if (producto.getGrupoProducto().getPlanCuenta() == null) {
            bloqueantes.add(bloqueanteIntermediario("INTERMEDIARIO_SIN_CUENTA_CONTABLE", "GrupoProductoPago '"
                    + producto.getGrupoProducto().getNombre() + "' (producto: '" + producto.getNombre()
                    + "') no tiene cuenta contable."));
        }
        return bloqueantes;
    }

    private static Map<String, Object> bloqueanteIntermediario(String tipo, String detalle) {
        Map<String, Object> b = new HashMap<>();
        b.put("tipo", tipo);
        b.put("detalle", detalle);
        return b;
    }

    /** Cambia la marca de intermediario de una factura descontabilizada y la recontabiliza, todo o nada. */
    @Override
    public Map<String, Object> recontabilizarComo(Long idDocumentoCxp, Boolean esIntermediario,
            Long idProductoIntermediario, Boolean esSeguro, Long idUsuario) throws Throwable {

        System.out.println("=== recontabilizarComo idDocumentoCxp=" + idDocumentoCxp
                + " esIntermediario=" + esIntermediario + " producto=" + idProductoIntermediario + " esSeguro=" + esSeguro);

        // U-3: lo primero, el usuario existe.
        nombreUsuarioObligatorio(idUsuario);
        if (esIntermediario == null) {
            // Sin el dato no se asume "apagar": quitaría la marca sin que nadie lo pida.
            throw new com.saa.basico.util.IncomeException("Debe indicar esIntermediario (true o false).");
        }

        DocumentoCxp doc = documentoCxpDaoService.selectById(idDocumentoCxp,
                NombreEntidadesCompra.DOCUMENTO_CXP);
        if (doc == null)
            throw new com.saa.basico.util.IncomeException("DocumentoCxp no encontrado: " + idDocumentoCxp);
        validarRecontabilizable(doc);

        if (Boolean.TRUE.equals(esSeguro) && (!esIntermediario || !bloqueantesProductoIntermediario(idProductoIntermediario).isEmpty())) {
            List<Map<String, Object>> motivos = esIntermediario
                    ? bloqueantesProductoIntermediario(idProductoIntermediario) : new ArrayList<>();
            throw new com.saa.basico.util.IncomeException(
                    "Una factura de seguros se contabiliza por el total: elija el producto de la póliza"
                    + (motivos.isEmpty() ? "" : " (" + motivos.get(0).get("tipo") + ": " + motivos.get(0).get("detalle") + ")"));
        }

        if (esIntermediario) {
            List<Map<String, Object>> bloqueantes = bloqueantesProductoIntermediario(idProductoIntermediario);
            if (!bloqueantes.isEmpty()) {
                throw new com.saa.basico.util.IncomeException(bloqueantes.get(0).get("tipo") + ": "
                        + bloqueantes.get(0).get("detalle"));
            }
        }

        FacturaCompra fc = em.find(FacturaCompra.class, doc.getIdDocumentoBD());
        if (fc == null)
            throw new com.saa.basico.util.IncomeException("La factura " + doc.getIdDocumentoBD() + " ya no existe.");
        // La marca de seguros se decide antes de escribir nada. null = no se toca; idDocumentoSeguro no se toca nunca.
        long estadoSeguro = fc.getEstadoSeguro() != null ? fc.getEstadoSeguro() : com.saa.rubros.EstadoSeguroDocumentoCxp.NO_ES_SEGURO;
        String aviso = null;
        if (Boolean.TRUE.equals(esSeguro) && estadoSeguro == com.saa.rubros.EstadoSeguroDocumentoCxp.NO_ES_SEGURO) {
            if (documentoSeguroCxpService.tienePagos(fc)) {
                fc.setEstadoSeguro(Long.valueOf(com.saa.rubros.EstadoSeguroDocumentoCxp.LIBERADO));
                aviso = "La factura ya tenía pagos: queda marcada de seguros pero no se puede bloquear.";
            } else {
                fc.setEstadoSeguro(Long.valueOf(com.saa.rubros.EstadoSeguroDocumentoCxp.BLOQUEADO));
            }
        } else if (Boolean.FALSE.equals(esSeguro) && estadoSeguro != com.saa.rubros.EstadoSeguroDocumentoCxp.NO_ES_SEGURO) {
            if (fc.getIdDocumentoSeguro() != null) {
                throw new com.saa.basico.util.IncomeException(
                        "La factura está enlazada a una póliza de Crédito: el desenlace lo hace Crédito");
            }
            fc.setEstadoSeguro(Long.valueOf(com.saa.rubros.EstadoSeguroDocumentoCxp.NO_ES_SEGURO));
        }

        fc.setEsIntermediario(esIntermediario ? 1L : 0L);
        fc.setIdProductoIntermediario(esIntermediario ? idProductoIntermediario : null);
        facturaCompraDaoService.save(fc, fc.getId());

        // La decisión explícita queda también en la DCXP (el registro la lee de ahí tras revertir). DCXPPOSG no se toca.
        if (esSeguro != null) {
            doc.setEsSeguro(esSeguro ? 1L : 0L);
            documentoCxpDaoService.save(doc, doc.getId());
        }

        // Misma transacción: si el asiento falla, IncomeException hace rollback y la marca tampoco queda.
        Map<String, Object> resultado = recontabilizarDocumento(idDocumentoCxp, idUsuario);
        resultado.put("esIntermediario", esIntermediario);
        resultado.put("idProductoIntermediario", fc.getIdProductoIntermediario());
        resultado.put("estadoSeguro", fc.getEstadoSeguro());
        resultado.put("aviso", aviso);
        return resultado;
    }

    /** Solo se recontabiliza una factura de compra con la contabilidad anulada, y nunca una factura anulada. */
    private void validarRecontabilizable(DocumentoCxp doc) {
        // Antes que el estado del documento: al anular la factura su DCXP pasa a ANULADO(7), y el mensaje de estado
        // mandaria a «usar primero Anular contabilidad».
        if ("FACTURA_COMPRA".equals(doc.getTipoTablaDestino()) && doc.getIdDocumentoBD() != null) {
            exigirFacturaNoAnulada(em.find(FacturaCompra.class, doc.getIdDocumentoBD()));
        }

        if (doc.getEstadoDocumento() == null || doc.getEstadoDocumento() != ESTADO_XML_CARGADO)
            throw new com.saa.basico.util.IncomeException(
                    "Solo se puede recontabilizar un documento con la contabilidad anulada "
                    + "(estado XML_CARGADO, 2). Estado actual: " + doc.getEstadoDocumento()
                    + ". Use primero Anular contabilidad.");

        if (!"FACTURA_COMPRA".equals(doc.getTipoTablaDestino()))
            throw new com.saa.basico.util.IncomeException(
                    "La recontabilización sólo está implementada para facturas de compra. "
                    + "Tipo de este documento: " + doc.getTipoTablaDestino());
    }

    /** Una factura anulada (ESTADOEMISION 3 o ESTADO inactivo) no lleva asiento. */
    private void exigirFacturaNoAnulada(FacturaCompra fc) {
        if (fc != null && (Long.valueOf(3L).equals(fc.getEstadoEmision())
                || Long.valueOf(Estado.INACTIVO).equals(fc.getEstado()))) {
            throw new com.saa.basico.util.IncomeException("FACTURA_ANULADA: la factura de compra N° "
                    + nvlStr(fc.getNumero(), String.valueOf(fc.getId()))
                    + " está anulada: no se le puede generar un asiento.");
        }
    }

    /** Lote #21: ningun camino de registro acepta un documento «No aceptado»: hay que revertir la marca primero. */
    private void exigirNoNoAceptado(DocumentoCxp doc) {
        if (doc != null && doc.getEstadoDocumento() != null && doc.getEstadoDocumento() == EstadoDocumentoCxp.NO_ACEPTADO) {
            throw new com.saa.basico.util.IncomeException("NO_ACEPTADO: el documento " + doc.getId() + " esta marcado como no aceptado por el fondo"
                    + (doc.getMotivoNoAceptado() != null ? " (" + doc.getMotivoNoAceptado() + ")" : "") + ". Revierta la marca antes de procesarlo.");
        }
    }

    @Override
    public Map<String, Object> noAceptarDocumentos(List<Long> ids, String motivo, Long idUsuario) throws Throwable {
        // U-3: lo primero, el usuario existe; sin usuario valido no se hace nada.
        nombreUsuarioObligatorio(idUsuario);
        System.out.println("=== noAceptarDocumentos ids=" + ids + " idUsuario=" + idUsuario);
        if (ids == null || ids.isEmpty()) {
            throw new com.saa.basico.util.IncomeException("Indique al menos un documento.");
        }
        String motivoValido;
        try {
            motivoValido = com.saa.ejb.cxp.service.ReglaDocumentoNoAceptado.motivoValido(motivo);
        } catch (IllegalArgumentException e) {
            throw new com.saa.basico.util.IncomeException(e.getMessage());
        }
        Usuario usuario = em.find(Usuario.class, idUsuario);
        List<Long> marcados = new ArrayList<Long>();
        List<Map<String, Object>> omitidos = new ArrayList<Map<String, Object>>();
        for (Long id : ids) {
            String razon = null;
            DocumentoCxp doc = null;
            try {
                doc = documentoCxpDaoService.selectById(id, NombreEntidadesCompra.DOCUMENTO_CXP);
            } catch (jakarta.persistence.NoResultException e) {
                razon = "Documento no encontrado.";
            }
            if (doc != null) {
                Long estado = doc.getEstadoDocumento();
                if (!com.saa.ejb.cxp.service.ReglaDocumentoNoAceptado.puedeNoAceptarse(estado)) {
                    razon = estado != null && estado == EstadoDocumentoCxp.NO_ACEPTADO ? "Ya esta marcado como no aceptado."
                            : "Solo se puede marcar un documento no registrado (estados 1, 2, 4, 5 y 6); este esta en el estado " + estado + ".";
                } else if (doc.getIdDocumentoBD() != null && tieneRegistroVigente(id)) {
                    razon = "Tiene un registro vigente en las tablas destino: no se puede marcar como no aceptado.";
                } else {
                    doc.setEstadoAnteriorNoAceptado(estado);
                    doc.setEstadoDocumento(EstadoDocumentoCxp.NO_ACEPTADO);
                    doc.setMotivoNoAceptado(motivoValido);
                    doc.setFechaNoAceptado(LocalDateTime.now());
                    doc.setUsuarioNoAceptado(usuario);
                    doc.setFechaReversionNoAceptado(null);
                    doc.setUsuarioReversionNoAceptado(null);
                    documentoCxpDaoService.save(doc, doc.getId());
                    marcados.add(id);
                }
            }
            if (razon != null) {
                Map<String, Object> o = new HashMap<String, Object>();
                o.put("idDocumentoCxp", id);
                o.put("motivo", razon);
                omitidos.add(o);
            }
        }
        Map<String, Object> resultado = new HashMap<String, Object>();
        resultado.put("exito", !marcados.isEmpty());
        resultado.put("marcados", marcados);
        resultado.put("omitidos", omitidos);
        resultado.put("mensaje", marcados.size() + " documento(s) marcado(s) como no aceptado(s)" + (omitidos.isEmpty() ? "." : "; " + omitidos.size() + " omitido(s)."));
        return resultado;
    }

    @Override
    public Map<String, Object> revertirNoAceptado(Long idDocumentoCxp, Long idUsuario) throws Throwable {
        nombreUsuarioObligatorio(idUsuario);
        System.out.println("=== revertirNoAceptado idDocumentoCxp=" + idDocumentoCxp + " idUsuario=" + idUsuario);
        DocumentoCxp doc = documentoCxpDaoService.selectById(idDocumentoCxp, NombreEntidadesCompra.DOCUMENTO_CXP);
        if (doc == null) {
            throw new Exception("DocumentoCxp no encontrado: " + idDocumentoCxp);
        }
        if (doc.getEstadoDocumento() == null || doc.getEstadoDocumento() != EstadoDocumentoCxp.NO_ACEPTADO) {
            throw new com.saa.basico.util.IncomeException("El documento no esta marcado como no aceptado (estado " + doc.getEstadoDocumento() + ").");
        }
        long vuelveA = com.saa.ejb.cxp.service.ReglaDocumentoNoAceptado.estadoAlRevertir(doc.getEstadoAnteriorNoAceptado());
        doc.setEstadoDocumento(vuelveA);
        doc.setFechaReversionNoAceptado(LocalDateTime.now());
        doc.setUsuarioReversionNoAceptado(em.find(Usuario.class, idUsuario));
        documentoCxpDaoService.save(doc, doc.getId());
        Map<String, Object> resultado = new HashMap<String, Object>();
        resultado.put("exito", true);
        resultado.put("idDocumentoCxp", idDocumentoCxp);
        resultado.put("estadoDocumento", vuelveA);
        resultado.put("mensaje", "Se revirtio la marca «No aceptada»: el documento vuelve al estado " + vuelveA + ".");
        return resultado;
    }

    /** PASO final del caso A. Marca el documento como anulado, que es TERMINAL. */
    @Override
    public Map<String, Object> marcarDocumentoAnulado(Long idDocumentoCxp, String motivo,
            Long idUsuario) throws Throwable {
        return marcarDocumentoAnulado(idDocumentoCxp, motivo, idUsuario, false);
    }

    @Override
    public Map<String, Object> marcarDocumentoAnulado(Long idDocumentoCxp, String motivo,
            Long idUsuario, boolean anularEnCascada) throws Throwable {
        // U-3: lo primero, el usuario (idUsuario) existe; sin usuario válido no se hace nada.
        String usuario = nombreUsuarioObligatorio(idUsuario);

        System.out.println("=== marcarDocumentoAnulado idDocumentoCxp=" + idDocumentoCxp
                + " anularEnCascada=" + anularEnCascada);

        DocumentoCxp doc = documentoCxpDaoService.selectById(idDocumentoCxp,
                NombreEntidadesCompra.DOCUMENTO_CXP);
        if (doc == null)
            throw new Exception("DocumentoCxp no encontrado: " + idDocumentoCxp);

        String tipoDoc = doc.getTipoTablaDestino();
        Long idDocBD = doc.getIdDocumentoBD();
        boolean yaEstabaEnSiete = doc.getEstadoDocumento() != null
                && doc.getEstadoDocumento() == EstadoDocumentoCxp.ANULADO;
        // null = detrás no hay comprobante que anular: sin registrar, fila borrada, ya anulado o una retención.
        ComprobanteVivo vivo = comprobanteVivo(tipoDoc, idDocBD);

        Map<String, Object> resultado = new HashMap<>();
        resultado.put("exito", true);
        resultado.put("idDocumentoCxp", idDocumentoCxp);
        resultado.put("sinCambios", false);

        if (yaEstabaEnSiete && vivo == null) {
            resultado.put("estadoDocumento", doc.getEstadoDocumento());
            resultado.put("sinCambios", true);
            resultado.put("mensaje", "El documento ya estaba anulado y no tiene ningún comprobante vivo.");
            return resultado;
        }

        String queSeInactivo = null;
        if (vivo != null) {
            // El servicio del tipo anula comprobante y asiento, con sus guardas de movimientos. Misma transacción:
            // su IncomeException deshace todo.
            Map<String, Object> anulado = anularComprobante(vivo, motivo, usuario, idUsuario, anularEnCascada);
            if (!Boolean.TRUE.equals(anulado.get("exito"))) {
                throw new com.saa.basico.util.IncomeException(String.valueOf(anulado.get("mensaje")));
            }
            if (anulado.get("movimientosReversados") != null) {
                resultado.put("movimientosReversados", anulado.get("movimientosReversados"));
            }
            Map<String, Object> comprobante = new HashMap<>();
            comprobante.put("tipo", tipoDoc);
            comprobante.put("id", idDocBD);
            comprobante.put("numero", vivo.numero);
            resultado.put("comprobanteAnulado", comprobante);
        } else {
            validarSinPagosVigentes(doc, "anular el documento");

            // docs/logica-negocio/cxp/ANULAR-DOCUMENTO-DESDE-BANDEJA.md §3.1.1: un documento registrado con
            // el asiento todavía vivo no se anula: quedaría un asiento sin documento. Primero la contabilidad.
            if (tipoDoc != null && idDocBD != null) {
                com.saa.model.cnt.Asiento asientoVivo = obtenerAsientoDeDocumento(tipoDoc, idDocBD);
                if (asientoVivo != null && asientoVivo.getEstado() != null
                        && asientoVivo.getEstado().intValue() != com.saa.rubros.EstadoAsiento.ANULADO
                        && asientoVivo.getEstado().intValue() != com.saa.rubros.EstadoAsiento.REVERSADO) {
                    throw new com.saa.basico.util.IncomeException("El documento tiene la contabilidad activa (asiento "
                            + nvlStr(asientoVivo.getNumeroAlterno(), String.valueOf(asientoVivo.getCodigo()))
                            + "). Anule primero la contabilidad.");
                }
            }

            // §3.1.2: la retención recibida ya registrada se inactiva (cabecera y detalles) para que el ATS
            // no la declare, y se reversa su aplicación sobre la factura de venta si quedó activa. Todo en
            // esta misma transacción: si algo falla, no se anula nada.
            if (idDocBD != null && ("RETENCION_COMPRA_V2".equals(tipoDoc) || "RETENCION_COMPRA".equals(tipoDoc))) {
                queSeInactivo = inactivarRetencionRecibida(tipoDoc, idDocBD, doc, motivo, idUsuario);
            }
        }

        doc.setEstadoDocumento(EstadoDocumentoCxp.ANULADO);
        doc.setObservacion("ANULADO" + (motivo != null && !motivo.trim().isEmpty()
                ? ": " + motivo.trim() : "") + ".");
        documentoCxpDaoService.save(doc, doc.getId());

        resultado.put("estadoDocumento", doc.getEstadoDocumento());
        resultado.put("mensaje", "Documento anulado"
                + (vivo != null ? ", junto con " + vivo.descripcion + " N° " + vivo.numero : "")
                + ". Este estado es definitivo: no se puede reprocesar."
                + (queSeInactivo != null ? " " + queSeInactivo : ""));
        return resultado;
    }

    /** Comprobante de compra registrado detrás de un DocumentoCxp y todavía sin anular. */
    private static final class ComprobanteVivo {
        String tipo;
        Long id;
        String numero;
        String descripcion;
    }

    /**
     * El comprobante (factura, liquidación, NC o ND) al que apunta un DocumentoCxp, si existe y está vivo. La fila puede
     * no existir: revertir la borra y no limpia DCXPIDBD.
     */
    private ComprobanteVivo comprobanteVivo(String tipo, Long idDocBD) {
        if (tipo == null || idDocBD == null) return null;
        String numero;
        String descripcion;
        Long estado;
        Long emision;
        switch (tipo) {
            case "FACTURA_COMPRA": {
                FacturaCompra x = em.find(FacturaCompra.class, idDocBD);
                if (x == null) return null;
                numero = x.getNumero(); estado = x.getEstado(); emision = x.getEstadoEmision();
                descripcion = "la factura de compra";
                break;
            }
            case "LIQUIDACION_COMPRA_COMPRA": {
                com.saa.model.cxp.LiquidacionCompraCompra x = em.find(com.saa.model.cxp.LiquidacionCompraCompra.class, idDocBD);
                if (x == null) return null;
                numero = x.getNumero(); estado = x.getEstado(); emision = x.getEstadoEmision();
                descripcion = "la liquidación de compra";
                break;
            }
            case "NOTA_CREDITO_COMPRA": {
                com.saa.model.cxp.NotaCreditoCompra x = em.find(com.saa.model.cxp.NotaCreditoCompra.class, idDocBD);
                if (x == null) return null;
                numero = x.getNumero(); estado = x.getEstado(); emision = x.getEstadoEmision();
                descripcion = "la nota de crédito de compra";
                break;
            }
            case "NOTA_DEBITO_COMPRA": {
                com.saa.model.cxp.NotaDebitoCompra x = em.find(com.saa.model.cxp.NotaDebitoCompra.class, idDocBD);
                if (x == null) return null;
                numero = x.getNumero(); estado = x.getEstado(); emision = x.getEstadoEmision();
                descripcion = "la nota de débito de compra";
                break;
            }
            default:
                return null;
        }
        if (Long.valueOf(3L).equals(emision) || Long.valueOf(Estado.INACTIVO).equals(estado)) return null;
        ComprobanteVivo vivo = new ComprobanteVivo();
        vivo.tipo = tipo;
        vivo.id = idDocBD;
        vivo.numero = nvlStr(numero, String.valueOf(idDocBD));
        vivo.descripcion = descripcion;
        return vivo;
    }

    private Map<String, Object> anularComprobante(ComprobanteVivo vivo, String motivo, String usuario,
            Long idUsuario, boolean anularEnCascada) throws Throwable {
        switch (vivo.tipo) {
            case "FACTURA_COMPRA":
                return facturaCompraService.anularFacturaCompra(vivo.id, motivo, usuario, idUsuario, anularEnCascada);
            case "LIQUIDACION_COMPRA_COMPRA":
                return liquidacionCompraCompraService.anularLiquidacionCompra(vivo.id, motivo, usuario, idUsuario, anularEnCascada);
            case "NOTA_CREDITO_COMPRA":
                return notaCreditoCompraService.anularNotaCreditoCompra(vivo.id, motivo, usuario, idUsuario, anularEnCascada);
            default:
                return notaDebitoCompraService.anularNotaDebitoCompra(vivo.id, motivo, usuario, idUsuario, anularEnCascada);
        }
    }

    @Override
    public List<Map<String, Object>> listarAnuladosConComprobanteVivo() throws Throwable {
        System.out.println("=== listarAnuladosConComprobanteVivo");
        List<DocumentoCxp> anulados = em.createQuery(
                "select d from DocumentoCxp d where d.estadoDocumento = :anulado and d.idDocumentoBD is not null "
                + "and d.tipoTablaDestino in ('FACTURA_COMPRA', 'LIQUIDACION_COMPRA_COMPRA', 'NOTA_CREDITO_COMPRA', 'NOTA_DEBITO_COMPRA') "
                + "order by d.id", DocumentoCxp.class)
                .setParameter("anulado", Long.valueOf(EstadoDocumentoCxp.ANULADO))
                .getResultList();
        List<Map<String, Object>> lista = new ArrayList<>();
        for (DocumentoCxp doc : anulados) {
            ComprobanteVivo vivo = comprobanteVivo(doc.getTipoTablaDestino(), doc.getIdDocumentoBD());
            if (vivo == null) continue;
            Map<String, Object> fila = new java.util.LinkedHashMap<>();
            fila.put("idDocumentoCxp", doc.getId());
            fila.put("idEmpresa", doc.getEmpresa() != null ? doc.getEmpresa().getCodigo() : null);
            fila.put("serieComprobante", doc.getSerieComprobante());
            fila.put("tipoTablaDestino", doc.getTipoTablaDestino());
            fila.put("idComprobante", doc.getIdDocumentoBD());
            fila.put("numero", vivo.numero);
            fila.put("observacion", doc.getObservacion());
            lista.add(fila);
        }
        return lista;
    }

    /**
     * Inactiva (estado 0) la retención recibida registrada y todos sus detalles, y reversa la
     * aplicación ACTIVA que esa retención tenga sobre la factura de venta (APLC), con el reverso que ya
     * existe en cxc (recalcula el estado de la factura). anularAsientoDeDocumento NO reversa la APLC ni
     * toca estas tablas, por eso la APLC puede estar viva aquí. Misma transacción que quien llama.
     *
     * @return texto para el mensaje de respuesta: qué se inactivó
     */
    private String inactivarRetencionRecibida(String tipo, Long idRetencion, DocumentoCxp doc, String motivo,
            Long idUsuario) throws Throwable {
        boolean esV2 = "RETENCION_COMPRA_V2".equals(tipo);
        String motivoReverso = "Anulación del documento " + doc.getId() + " desde la bandeja"
                + (motivo != null && !motivo.trim().isEmpty() ? ": " + motivo.trim() : "");

        // Primero la aplicación sobre la factura de venta (si no hay ninguna activa, devuelve 0)
        // S29: una retención sin factura no tiene aplicación sobre ninguna factura de venta que reversar.
        int aplicacionesReversadas = esRetencionSinFactura(tipo, idRetencion) ? 0
                : aplicacionPagoCxcService.revertirAplicacionesDeDocumentoSinAsiento(
                        esV2 ? "RETENCION_V2" : "RETENCION", idRetencion, motivoReverso, idUsuario);

        int detalles;
        int cabeceras;
        if (esV2) {
            detalles = em.createQuery("update DetalleRetencionCompraV2 d set d.estado = :inactivo "
                    + "where d.retencionCompraV2.id = :id and d.estado = :activo")
                    .setParameter("inactivo", Long.valueOf(Estado.INACTIVO))
                    .setParameter("activo", Long.valueOf(Estado.ACTIVO))
                    .setParameter("id", idRetencion).executeUpdate();
            cabeceras = em.createQuery("update RetencionCompraV2 r set r.estado = :inactivo "
                    + "where r.id = :id and r.estado = :activo")
                    .setParameter("inactivo", Long.valueOf(Estado.INACTIVO))
                    .setParameter("activo", Long.valueOf(Estado.ACTIVO))
                    .setParameter("id", idRetencion).executeUpdate();
        } else {
            detalles = em.createQuery("update DetalleRetencionCompra d set d.estado = :inactivo "
                    + "where d.retencion.id = :id and d.estado = :activo")
                    .setParameter("inactivo", Long.valueOf(Estado.INACTIVO))
                    .setParameter("activo", Long.valueOf(Estado.ACTIVO))
                    .setParameter("id", idRetencion).executeUpdate();
            cabeceras = em.createQuery("update RetencionCompra r set r.estado = :inactivo "
                    + "where r.id = :id and r.estado = :activo")
                    .setParameter("inactivo", Long.valueOf(Estado.INACTIVO))
                    .setParameter("activo", Long.valueOf(Estado.ACTIVO))
                    .setParameter("id", idRetencion).executeUpdate();
        }
        em.flush();

        System.out.println("✓ Retención recibida " + tipo + " id=" + idRetencion + " inactivada: cabecera="
                + cabeceras + " | detalles=" + detalles + " | aplicaciones reversadas=" + aplicacionesReversadas);

        return "Retención inactivada (" + detalles + " detalle(s)): no se declarará en el ATS."
                + (aplicacionesReversadas > 0
                        ? " Se reversó " + aplicacionesReversadas + " aplicación(es) sobre la factura de venta."
                        : "");
    }

    /**
     * Asiento contable del documento ya registrado en su tabla, o null si no tiene. Mismo criterio por
     * tipo que {@link #anularAsientoDeDocumento}.
     */
    private com.saa.model.cnt.Asiento obtenerAsientoDeDocumento(String tipo, Long idDocBD) {
        switch (tipo) {
            case "FACTURA_COMPRA": {
                FacturaCompra fc = em.find(FacturaCompra.class, idDocBD);
                return fc != null ? fc.getAsiento() : null;
            }
            case "NOTA_CREDITO_COMPRA": {
                com.saa.model.cxp.NotaCreditoCompra nc = em.find(com.saa.model.cxp.NotaCreditoCompra.class, idDocBD);
                return nc != null ? nc.getAsiento() : null;
            }
            case "NOTA_DEBITO_COMPRA": {
                com.saa.model.cxp.NotaDebitoCompra nd = em.find(com.saa.model.cxp.NotaDebitoCompra.class, idDocBD);
                return nd != null ? nd.getAsiento() : null;
            }
            case "LIQUIDACION_COMPRA_COMPRA": {
                com.saa.model.cxp.LiquidacionCompraCompra lq = em.find(com.saa.model.cxp.LiquidacionCompraCompra.class, idDocBD);
                return lq != null ? lq.getAsiento() : null;
            }
            case "RETENCION_COMPRA": {
                com.saa.model.cxp.RetencionCompra rc = em.find(com.saa.model.cxp.RetencionCompra.class, idDocBD);
                return rc != null ? rc.getAsiento() : null;
            }
            case "RETENCION_COMPRA_V2": {
                com.saa.model.cxp.RetencionCompraV2 rc = em.find(com.saa.model.cxp.RetencionCompraV2.class, idDocBD);
                return rc != null ? rc.getAsiento() : null;
            }
            default:
                return null;
        }
    }

    /**
     * Bloquea si la factura tiene pagos programados que no estén ANULADOS o RECHAZADOS.
     *
     * <p>El usuario anula el pago por su cuenta antes de estas operaciones (decisión del
     * 2026-08-31), así que acá no se anula nada: sólo se comprueba. Un pago vigente contra un
     * asiento anulado dejaría la factura pagada sin contrapartida contable — un descuadre que
     * no da ningún error.
     */
    private void validarSinPagosVigentes(DocumentoCxp doc, String queSeIntenta) throws Throwable {
        if (!"FACTURA_COMPRA".equals(doc.getTipoTablaDestino()) || doc.getIdDocumentoBD() == null) return;

        @SuppressWarnings("unchecked")
        java.util.List<com.saa.model.cxp.PagoProgramado> pagos = em.createQuery(
                "select p from PagoProgramado p where p.facturaCompra.id = :id "
                + "and (p.estado is null or p.estado not in (:anulado, :rechazado))")
                .setParameter("id", doc.getIdDocumentoBD())
                .setParameter("anulado", (long) com.saa.rubros.EstadoPagoProgramado.ANULADO)
                .setParameter("rechazado", (long) com.saa.rubros.EstadoPagoProgramado.RECHAZADO)
                .getResultList();

        if (pagos != null && !pagos.isEmpty()) {
            StringBuilder ids = new StringBuilder();
            for (com.saa.model.cxp.PagoProgramado p : pagos) {
                if (ids.length() > 0) ids.append(", ");
                ids.append(p.getId()).append(" (estado ").append(p.getEstado()).append(")");
            }
            throw new com.saa.basico.util.IncomeException(
                    "No se puede " + queSeIntenta + ": la factura tiene " + pagos.size()
                    + " pago(s) programado(s) vigente(s) [" + ids + "]. Anúlelos primero desde "
                    + "la bandeja de pagos.");
        }
    }

    /**
     * Nombre del usuario (SCP.PJRQ, PJRQNMBR: el mismo que muestra el asiento) a partir de su id, para
     * grabarlo en el asiento y en las aplicaciones de lo que dispara una persona desde la bandeja. Mismo
     * patrón que el resto del proyecto (em.find(Usuario) + getNombre), pero SIN el relleno "SISTEMA":
     * idUsuario nulo o inexistente es un error de negocio, no un usuario automático.
     */
    private String nombreUsuarioObligatorio(Long idUsuario) throws Throwable {
        if (idUsuario == null) {
            throw new com.saa.basico.util.IncomeException(
                    "Debe indicar el usuario (idUsuario) que realiza la operación: queda registrado en el asiento.");
        }
        Usuario usuario = em.find(Usuario.class, idUsuario);
        if (usuario == null || usuario.getNombre() == null || usuario.getNombre().trim().isEmpty()) {
            throw new com.saa.basico.util.IncomeException(
                    "No se encontró el usuario con ID " + idUsuario + ": no se puede registrar la operación.");
        }
        return usuario.getNombre().trim();
    }

    private String nvlStr(String v, String porDefecto) {
        return (v != null && !v.trim().isEmpty()) ? v : porDefecto;
    }

    // docs/logica-negocio/cxp/PLAN-OBSERVACION-ASIENTO-DOCUMENTOS-CXP.md §2.4-5: todo asiento de
    // un documento CXP agrega " | {observación adicional}" cuando el documento la tiene (la del
    // usuario, DCXP.DCXPOBAD — no DCXPOBSR, que es del sistema). Una sola función, usada en
    // generarAsientoCxp, contabilizarReembolso y recontabilizarDocumento. ASNT.ASNTOBSR es de
    // 2000: si el resultado se pasa, se corta ahí.
    private String conObservacionAdicional(String base, DocumentoCxp doc) {
        if (doc == null || doc.getObservacionAdicional() == null) return base;
        String obs = doc.getObservacionAdicional().trim();
        if (obs.isEmpty()) return base;
        String resultado = base + " | " + obs;
        return resultado.length() > 2000 ? resultado.substring(0, 2000) : resultado;
    }

    // =========================================================
    // Consultas
    // =========================================================
    @Override
    public Map<String, Object> obtenerResumenCarga(Long idCargaTxt) throws Throwable {
        CargaArchivoTxt cabecera = cargaArchivoTxtDaoService.selectById(idCargaTxt,
                NombreEntidadesCompra.CARGA_ARCHIVO_TXT);
        if (cabecera == null) throw new Exception("CargaArchivoTxt no encontrada: " + idCargaTxt);

        @SuppressWarnings("unchecked")
        List<DetalleCargaTxt> lineas = em.createQuery(
                "select d from DetalleCargaTxt d where d.cargaTxt.id = :id order by d.id")
                .setParameter("id", idCargaTxt)
                .getResultList();

        Map<String, Object> resultado = new HashMap<>();
        resultado.put("cabecera", cabecera);
        resultado.put("lineas", lineas);
        return resultado;
    }

    @Override
    public DocumentoCxp obtenerDocumentoPorId(Long id) throws Throwable {
        return documentoCxpDaoService.selectById(id, NombreEntidadesCompra.DOCUMENTO_CXP);
    }

    @Override
    public boolean tieneRegistroVigente(Long idDocumentoCxp) throws Throwable {
        System.out.println("=== tieneRegistroVigente idDocumentoCxp=" + idDocumentoCxp);
        if (idDocumentoCxp == null) return false;
        // em.find y no selectById: aquel resuelve con getSingleResult y lanza
        // NoResultException cuando la fila no está, y aquí un documento que no
        // existe es simplemente un "no" — este método no lanza por eso.
        DocumentoCxp doc = em.find(DocumentoCxp.class, idDocumentoCxp);
        if (doc == null) return false;
        return registroBDVigente(doc);
    }

    @Override
    public DetalleCargaTxt obtenerDetallePorId(Long id) throws Throwable {
        return detalleCargaTxtDaoService.selectById(id, NombreEntidadesCompra.DETALLE_CARGA_TXT);
    }

    @Override
    public List<DocumentoCxp> obtenerNovedadesPendientes(Long idEmpresa) throws Throwable {
        @SuppressWarnings("unchecked")
        List<DocumentoCxp> lista = em.createNamedQuery("DocumentoCxpNovedadesPendientes")
                .setParameter("idEmpresa", idEmpresa)
                .getResultList();
        return lista;
    }

    // =========================================================
    // FASE 3b: Crear productos faltantes y registrar
    // =========================================================
    @Override
    public Map<String, Object> crearProductosYRegistrar(Long idDocumentoCxp, Long idEmpresa,
            Long idUsuario, List<Map<String, Object>> productosConGrupo) throws Throwable {
        // U-3: lo primero, el usuario (idUsuario) existe; sin usuario válido no se hace nada.
        nombreUsuarioObligatorio(idUsuario);

        System.out.println("=== crearProductosYRegistrar idDocumentoCxp=" + idDocumentoCxp);

        DocumentoCxp doc = documentoCxpDaoService.selectById(idDocumentoCxp,
                NombreEntidadesCompra.DOCUMENTO_CXP);
        if (doc == null)
            throw new Exception("DocumentoCxp no encontrado: " + idDocumentoCxp);
        exigirNoNoAceptado(doc);

        Empresa empresa = em.find(Empresa.class, idEmpresa);

        for (Map<String, Object> prod : productosConGrupo) {
            String nombre     = (String) prod.get("nombre");
            String codigo     = prod.get("codigo") != null ? prod.get("codigo").toString() : "";
            String codigoAux  = prod.get("codigoAux") != null ? prod.get("codigoAux").toString() : "";
            double precioUnit = prod.get("precioUnitario") != null
                    ? Double.parseDouble(prod.get("precioUnitario").toString()) : 0.0;
            Long idGrupo      = prod.get("idGrupo") != null
                    ? Long.valueOf(prod.get("idGrupo").toString()) : null;

            if (idGrupo == null)
                throw new Exception("El producto '" + nombre + "' no tiene grupo asignado.");

            GrupoProductoPago grupo = em.find(GrupoProductoPago.class, idGrupo);
            if (grupo == null)
                throw new Exception("GrupoProductoPago con id=" + idGrupo + " no existe.");

            if (buscarProductoPorNombre(nombre, idEmpresa) == null) {
                ProductoPago nuevo = new ProductoPago();
                nuevo.setEmpresa(empresa);
                nuevo.setGrupoProducto(grupo);
                nuevo.setNombre(nombre);
                nuevo.setCodigo(codigo.isEmpty() ? null : codigo);
                nuevo.setCodigoAux(codigoAux.isEmpty() ? null : codigoAux);
                nuevo.setPrecioUnitario(precioUnit);
                productoPagoDaoService.save(nuevo, null);
            }
        }

        return registrarDocumentoBD(idDocumentoCxp, idEmpresa, idUsuario);
    }

    // =========================================================
    // Métodos privados de registro por tipo de comprobante
    // (igual que antes pero reciben DocumentoCxp en lugar de DetalleCargaTxt)
    // =========================================================

    private Map<String, Object> registrarFacturaCompra(DocumentoCxp doc, String xmlContent,
                                                        Long idEmpresa, Long idUsuario) throws Throwable {
        return registrarFacturaCompra(doc, xmlContent, idEmpresa, idUsuario, false, null, false, null);
    }

    /**
     * Igual que {@link #registrarFacturaCompra(DocumentoCxp, String, Long, Long)}, con la opción
     * de marcar la factura como de INTERMEDIARIO
     * (docs/logica-negocio/cxp/DISENO-FACTURA-INTERMEDIARIO.md), y/o de SEGUROS
     * (docs/logica-negocio/cxp/API-DOCUMENTOS-SEGUROS-CXP.md). Válida el producto ANTES de
     * crear cualquier registro (proveedor/producto auto-creados, FacturaCompra, detalles): un
     * bloqueante acá no debe dejar huérfanos a medio crear.
     */
    private Map<String, Object> registrarFacturaCompra(DocumentoCxp doc, String xmlContent,
                                                        Long idEmpresa, Long idUsuario,
                                                        boolean esIntermediario, Long idProductoIntermediario,
                                                        boolean esSeguro, Long idDocumentoSeguro)
            throws Throwable {
        Document xmlDoc = parsearXmlComprobante(xmlContent);
        Empresa empresa = em.find(Empresa.class, idEmpresa);
        Usuario usuario = em.find(Usuario.class, idUsuario);

        // ── Factura de intermediario: validar ANTES de crear nada ────────────
        // Se decide al registrar (no al subir el XML, a diferencia de esReembolso),
        // así que no hay nada persistido que leer: el producto viene del request.
        // Ninguno de los tres casos cae a un valor por defecto — ver §4 del diseño.
        //
        // Mismo patrón que PRODUCTOS_SIN_CLASIFICAR / GRUPOS_SIN_CUENTA_CONTABLE
        // más abajo, no IncomeException: es un dato que el usuario corrige en la
        // pantalla y reintenta, no un fallo del proceso. Lanzar acá caería en el
        // catch de registrarDocumentoBD, que marca el DocumentoCxp en ERROR
        // (DCXPESTD) y lo saca de XML_CARGADO — sin poder reintentar "Registrar"
        // directamente. Corregido tras el hallazgo del 2026-09-02: la primera
        // versión de este bloque lanzaba IncomeException.
        if (esIntermediario) {
            List<Map<String, Object>> bloqueantesIntermediario = bloqueantesProductoIntermediario(idProductoIntermediario);
            if (!bloqueantesIntermediario.isEmpty()) {
                System.out.println("⚠ Registro de FacturaCompra (intermediario) detenido. Bloqueantes: "
                        + bloqueantesIntermediario);
                Map<String, Object> r = new HashMap<>();
                r.put("pendienteClasificacion", true);
                r.put("bloqueantes", bloqueantesIntermediario);
                // registrarDocumentoBD arma la observación del documento leyendo esta clave
                // (:850) sin distinguir el origen del bloqueante — se puebla acá con el
                // detalle de cada uno para que esa observación diga algo útil en vez de
                // "...: null" (la clave sólo existe en la ruta de PRODUCTOS_SIN_CLASIFICAR).
                List<String> detallesIntermediario = new ArrayList<>();
                for (Map<String, Object> b : bloqueantesIntermediario) {
                    detallesIntermediario.add(String.valueOf(b.get("detalle")));
                }
                r.put("productosPendientes", detallesIntermediario);
                r.put("mensaje", "No se puede registrar la factura de intermediario. Hay "
                        + bloqueantesIntermediario.size() + " condición(es) bloqueante(s) que deben "
                        + "resolverse primero.");
                return r;
            }
        }

        // ── Detección de reembolso de gastos (SRI ANEXO 5) ───────────────────
        // OJO: <codDocReembolso> existe también DENTRO de cada <reembolsoDetalle>;
        // leerlo desde <infoFactura> específicamente, NO con getXmlValue(xmlDoc, ...)
        // que toma la primera ocurrencia del documento.
        String codDocReembolsoCab = "";
        NodeList infoFacturaList = xmlDoc.getElementsByTagName("infoFactura");
        Element infoFactura = infoFacturaList.getLength() > 0 ? (Element) infoFacturaList.item(0) : null;
        if (infoFactura != null) {
            codDocReembolsoCab = getElementValue(infoFactura, "codDocReembolso");
        }
        NodeList reembolsosXml = xmlDoc.getElementsByTagName("reembolsoDetalle");
        boolean marcadoReembolso = doc.getEsReembolso() != null && doc.getEsReembolso() == 1L;
        boolean esReembolso = marcadoReembolso
                || (codDocReembolsoCab != null && !codDocReembolsoCab.isEmpty())
                || reembolsosXml.getLength() > 0;

        // Traza de la deteccion: sin esto, "la factura quedo sin registros en RMBF"
        // no se puede distinguir de "el XML no traia sustentos" mirando el log.
        System.out.println("registrarFacturaCompra reembolso -> DCXPESRM=" + doc.getEsReembolso()
                + " codDocReembolso(cab)=[" + codDocReembolsoCab + "]"
                + " nodos <reembolsoDetalle>=" + reembolsosXml.getLength()
                + " => esReembolso=" + esReembolso);

        // El XML trae el bloque pero el DOM no lo ve: sintoma de que se esta
        // parseando un contenido distinto al que se cree (archivo viejo en disco,
        // <comprobante> que no corresponde). Es un error, no un caso de negocio.
        if (reembolsosXml.getLength() == 0 && xmlContent != null
                && xmlContent.contains("reembolsoDetalle")) {
            System.out.println("✖ El texto del XML contiene 'reembolsoDetalle' pero el documento "
                    + "parseado no tiene ningun nodo. Revise el archivo apuntado por DCXPPTXM: "
                    + doc.getPathXml());
        }

        // ══════════════════════════════════════════════════════════════════
        // PASO 1 — Acciones automáticas (siempre se ejecutan)
        // ══════════════════════════════════════════════════════════════════
        Titular titular = obtenerOAutoCrearProveedor(doc.getRucEmisor(), doc.getRazonSocialEmisor(), xmlDoc, idUsuario);

        NodeList detallesXml = xmlDoc.getElementsByTagName("detalle");
        List<ProductoPago> productosDetalle = new ArrayList<>();

        for (int i = 0; i < detallesXml.getLength(); i++) {
            Element el = (Element) detallesXml.item(i);
            ProductoPago producto = obtenerOAutoCrearProducto(
                    getElementValue(el, "descripcion"),
                    getElementValue(el, "codigoPrincipal"),
                    getElementValue(el, "codigoAuxiliar"),
                    parseDouble(getElementValue(el, "precioUnitario")),
                    idEmpresa);
            productosDetalle.add(producto);
        }

        // Resolución de productos de los sustentos de reembolso (PASO 1 reembolso)
        List<ProductoPago> productosReembolso = new ArrayList<>();
        if (esReembolso) {
            for (int i = 0; i < reembolsosXml.getLength(); i++) {
                Element el = (Element) reembolsosXml.item(i);
                String idProv = getElementValue(el, "identificacionProveedorReembolso");
                String nombreProd = "REEMBOLSO " + idProv;
                // OJO: el XSD del SRI no define <totalDocReembolso>; el total del
                // sustento solo existe como suma de sus <detalleImpuesto>.
                ProductoPago prod = obtenerOAutoCrearProducto(nombreProd, idProv, null,
                        totalDocumentoReembolso(el), idEmpresa);
                productosReembolso.add(prod);
            }
        }

        // ══════════════════════════════════════════════════════════════════
        // PASO 2 — Validaciones previas al registro en BD
        //   · Titular debe tener cuenta contable de facturación (CxP)
        //   · Cada producto debe estar en un grupo ≠ POR_CLASIFICAR
        //   · Ese grupo debe tener cuenta contable asignada
        // Si alguna validación falla → retornar bloqueantes sin grabar nada.
        // ══════════════════════════════════════════════════════════════════
        List<Map<String, Object>> bloqueantes = new ArrayList<>();

        // 2a. Cuenta contable del proveedor
        boolean titularTieneCuenta = verificarCuentaContableProveedor(titular.getCodigo(), idEmpresa);
        if (!titularTieneCuenta) {
            Map<String, Object> b = new HashMap<>();
            b.put("tipo", "PROVEEDOR_SIN_CUENTA");
            b.put("detalle", "El proveedor '" + com.saa.ejb.cxc.util.NombreTitular.de(titular) + "' (RUC: " + titular.getIdentificacion()
                    + ") no tiene cuenta contable CxP asignada. Configúrela en Contabilidad → Cuentas por Titular.");
            bloqueantes.add(b);
        }

        // 2b. Verificar que existe el TipoAsiento para FACTURA_COMPRA (generación contable)
        boolean generaConta = verificarGeneraConta(idEmpresa);
        if (generaConta
                && !existeTipoAsiento(com.saa.rubros.TipoAsientos.FACTURAS_COMPRA, idEmpresa)) {
            bloqueantes.add(bloqueanteTipoAsiento(
                    com.saa.rubros.TipoAsientos.FACTURAS_COMPRA, "Facturas de Compra"));
        }

        // 2b. Productos en POR_CLASIFICAR o sin cuenta contable en su grupo
        List<String> productosSinClasificar = new ArrayList<>();
        List<String> gruposSinCuenta = new ArrayList<>();

        // Cuando es reembolso: solo los productos de sustentos bloquean;
        // los del detalle normal NO bloquean (no participan del asiento).
        List<ProductoPago> productosParaValidar = esReembolso ? productosReembolso : productosDetalle;

        for (ProductoPago producto : productosParaValidar) {
            GrupoProductoPago grupo = producto.getGrupoProducto();
            if (grupo == null
                    || (grupo.getRubroTipoGrupoH() != null
                        && grupo.getRubroTipoGrupoH() == TipoGrupoProductos.POR_CLASIFICAR)) {
                productosSinClasificar.add(producto.getNombre());
            } else if (grupo.getPlanCuenta() == null) {
                gruposSinCuenta.add("Grupo '" + grupo.getNombre() + "' (producto: '" + producto.getNombre() + "')");
            }
        }

        if (!productosSinClasificar.isEmpty()) {
            Map<String, Object> b = new HashMap<>();
            b.put("tipo", "PRODUCTOS_SIN_CLASIFICAR");
            b.put("detalle", "Los siguientes productos están en el grupo POR CLASIFICAR y deben ser reclasificados: "
                    + productosSinClasificar);
            b.put("productos", productosSinClasificar);
            bloqueantes.add(b);
        }

        if (!gruposSinCuenta.isEmpty()) {
            Map<String, Object> b = new HashMap<>();
            b.put("tipo", "GRUPOS_SIN_CUENTA_CONTABLE");
            b.put("detalle", "Los siguientes grupos de producto no tienen cuenta contable asignada: "
                    + gruposSinCuenta);
            b.put("grupos", gruposSinCuenta);
            bloqueantes.add(b);
        }

        // Si hay bloqueantes → cortar sin grabar nada
        if (!bloqueantes.isEmpty()) {
            System.out.println("⚠ Registro de FacturaCompra detenido. Bloqueantes: " + bloqueantes);
            Map<String, Object> r = new HashMap<>();
            r.put("pendienteClasificacion", true);
            r.put("bloqueantes", bloqueantes);
            // Mantener retrocompatibilidad con el campo productosPendientes
            r.put("productosPendientes", productosSinClasificar);
            r.put("mensaje", "No se puede registrar la factura. Hay " + bloqueantes.size()
                    + " condición(es) bloqueante(s) que deben resolverse primero.");
            return r;
        }

        // ══════════════════════════════════════════════════════════════════
        // PASO 3 — Todas las condiciones OK → grabar en BD
        // ══════════════════════════════════════════════════════════════════
        String numeroAutorizacion = getXmlValueOuter(xmlContent, "numeroAutorizacion");
        if (numeroAutorizacion.isEmpty()) numeroAutorizacion = doc.getClaveAcceso();
        String fechaAutorizacionStr = getXmlValueOuter(xmlContent, "fechaAutorizacion");

        String codDoc      = getXmlValue(xmlDoc, "codDoc");
        String estab       = getXmlValue(xmlDoc, "estab");
        String ptoEmi      = getXmlValue(xmlDoc, "ptoEmi");
        String secuencial  = getXmlValue(xmlDoc, "secuencial");
        String ambienteStr = getXmlValue(xmlDoc, "ambiente");
        String fechaEmisionStr = getXmlValue(xmlDoc, "fechaEmision");
        double totalSinImp    = parseDouble(getXmlValue(xmlDoc, "totalSinImpuestos"));
        double totalDescuento = parseDouble(getXmlValue(xmlDoc, "totalDescuento"));
        double importeTotal   = parseDouble(getXmlValue(xmlDoc, "importeTotal"));

        FacturaCompra factura = new FacturaCompra();
        factura.setEmpresa(empresa);
        factura.setTipoComprobante(codDoc.isEmpty() ? "01" : codDoc);
        factura.setClave(doc.getClaveAcceso());
        factura.setNumero(doc.getSerieComprobante());
        factura.setNumEstablecimiento(estab);
        factura.setNumPtoEmision(ptoEmi);
        factura.setSecuencial(secuencial);
        factura.setAmbiente(parseLong(ambienteStr));
        factura.setFecha(parseFechaHora(fechaEmisionStr));
        factura.setFechaAutorizacion(parseFechaHora(fechaAutorizacionStr));
        factura.setAutorizacion(numeroAutorizacion);
        factura.setSubtotal(totalSinImp);
        factura.setTotal(importeTotal);
        factura.setDescuento(totalDescuento);
        factura.setTitular(titular);
        factura.setUsuario(usuario);
        factura.setEstado(Long.valueOf(Estado.ACTIVO));
        factura.setEstadoEmision(2L);

        // ── Reembolso de gastos ──────────────────────────────────────────────
        if (esReembolso) {
            factura.setEsReembolso(1L);
            factura.setCodDocReembolso(
                    (codDocReembolsoCab == null || codDocReembolsoCab.isEmpty()) ? "41" : codDocReembolsoCab);
            if (infoFactura != null) {
                factura.setTotalComprobantesReembolso(
                        parseDouble(getElementValue(infoFactura, "totalComprobantesReembolso")));
                factura.setTotalBaseImponibleReembolso(
                        parseDouble(getElementValue(infoFactura, "totalBaseImponibleReembolso")));
                factura.setTotalImpuestoReembolso(
                        parseDouble(getElementValue(infoFactura, "totalImpuestoReembolso")));
            }
        } else {
            factura.setEsReembolso(0L);
        }

        // ── Factura de intermediario ──────────────────────────────────────────
        // Ya validado (producto, grupo y cuenta contable existen) antes de llegar
        // acá; el asiento (generarAsientoFacturaCompraIntermediario) es el que usa
        // idProductoIntermediario para resolver la cuenta del DEBE.
        if (esIntermediario) {
            factura.setEsIntermediario(1L);
            factura.setIdProductoIntermediario(idProductoIntermediario);
        }

        // ── Factura de seguros (D1 API-DOCUMENTOS-SEGUROS-CXP.md): BLOQUEADA hasta que
        // crédito la libere. El enlace al POSGCDGO puede llegar ya acá (registrarDesdeXml) o
        // quedar en null hasta que crédito lo setee con `enlazar`.
        if (esSeguro) {
            factura.setEstadoSeguro(Long.valueOf(com.saa.rubros.EstadoSeguroDocumentoCxp.BLOQUEADO));
            factura.setIdDocumentoSeguro(idDocumentoSeguro);
        }

        // ── IVA de la cabecera (<totalConImpuestos>) ──────────────────────────
        Double[] ivaCab = leerIvaCabecera(xmlDoc, "totalImpuesto");
        if (ivaCab != null) {
            factura.setvIVA(ivaCab[0]);
            factura.setpIVA(ivaCab[1]);
        }
        factura = facturaCompraDaoService.save(factura, null);

        // ── Reparto de bases por tarifa (ATS ítem 36) ─────────────────────────
        // El detalle ya trae codigoIVASRI por linea: BasesPorTarifa acumula la base de cada
        // bucket (0%, no objeto, exento, 5%, 8%) para volcarla a la cabecera despues del bucle,
        // ANTES del bloque de terceros de mas abajo -si corriera despues, el "+= totalTerceros"
        // de ese bloque sumaria dos veces las lineas de terceros, que todavia no existen aca-.
        // BE-6 (PLAN-CLASIFICACION-POR-TARIFA-COMPRAS.md): una sola regla de reparto, la misma
        // de NC, ND y liquidacion.
        BasesPorTarifa bases = new BasesPorTarifa("Factura de compra");

        for (int i = 0; i < detallesXml.getLength(); i++) {
            Element el = (Element) detallesXml.item(i);
            double cantidad    = parseDouble(getElementValue(el, "cantidad"));
            double precioUnit  = parseDouble(getElementValue(el, "precioUnitario"));
            double descuento   = parseDouble(getElementValue(el, "descuento"));
            double precioTotal = parseDouble(getElementValue(el, "precioTotalSinImpuesto"));
            Long porcIVA = null; double valIVA = 0.0; Long codigoIVASRI = null;
            NodeList impDet = el.getElementsByTagName("impuesto");
            if (impDet.getLength() > 0) {
                Element impEl = (Element) impDet.item(0);
                String codigoTipoImp = getElementValue(impEl, "codigo");
                // codigo=2 significa IVA → usar codigoPorcentaje para buscar en TSRI lsri=17
                if ("2".equals(codigoTipoImp)) {
                    codigoIVASRI = parseLong(getElementValue(impEl, "codigoPorcentaje"));
                }
                porcIVA = parseLong(getElementValue(impEl, "tarifa"));
                valIVA  = parseDouble(getElementValue(impEl, "valor"));
            }
            bases.acumular(i, codigoIVASRI, precioTotal);
            DetalleFacturaCompra df = new DetalleFacturaCompra();
            df.setFactura(factura);
            df.setDescripcion(getElementValue(el, "descripcion"));
            df.setCantidad(cantidad);
            df.setValor(precioUnit);
            df.setSubTotal(precioTotal);
            df.setDescuento(descuento);
            df.setBaseImponible(precioTotal);
            df.setCodigoIVASRI(codigoIVASRI);
            df.setPorcentajeIVA(porcIVA);
            df.setValorIVA(valIVA);
            df.setTotal(precioTotal + valIVA);
            df.setProducto(productosDetalle.get(i).getId());
            df.setEstado(Long.valueOf(Estado.ACTIVO));
            detalleFacturaCompraDaoService.save(df, null);
        }

        if (bases.hayBase()) {
            factura.setSubcero(nvlDouble(factura.getSubcero()) + bases.base0());
            factura.setSubnoobj(nvlDouble(factura.getSubnoobj()) + bases.noObjeto());
            factura.setSubexent(nvlDouble(factura.getSubexent()) + bases.exenta());
            factura.setSubtotal5(nvlDouble(factura.getSubtotal5()) + bases.base5());
            factura.setSubtotal8(nvlDouble(factura.getSubtotal8()) + bases.base8());
            factura = facturaCompraDaoService.save(factura, factura.getId());
        }

        // ══════════════════════════════════════════════════════════════════
        // Valores recaudados por cuenta de terceros (bomberos / basura)
        // ══════════════════════════════════════════════════════════════════
        // Las planillas electricas cobran estos rubros por cuenta de un
        // tercero y NO los incluyen en <importeTotal>. Si no se registran,
        // la factura queda por menos de lo que realmente se debe pagar y el
        // saldo del modulo no coincide con el contable.
        //
        // Se agregan como detalles adicionales apuntando al MISMO producto
        // del primer detalle: asi heredan su grupo y, por lo tanto, su
        // cuenta contable (generarAsientoFacturaCompra agrupa el DEBE por
        // GrupoProductoPago y calcula el HABER como la suma de los DEBE,
        // de modo que el asiento sigue cuadrando solo).
        String observacionTerceros = null;
        List<String> avisosTerceros = new ArrayList<>();
        List<Object[]> valoresTerceros = leerValoresTerceros(xmlDoc, avisosTerceros);
        if (!valoresTerceros.isEmpty() && productosDetalle.isEmpty()) {
            avisosTerceros.add(avisoTercerosSinDetalle(valoresTerceros.size()));
        }
        if (!valoresTerceros.isEmpty() && !productosDetalle.isEmpty()) {

            Long idProductoBase = productosDetalle.get(0).getId();
            double totalTerceros = 0.0;
            StringBuilder detalleTerceros = new StringBuilder();

            for (Object[] concepto : valoresTerceros) {
                String nombreConcepto = (String) concepto[0];
                double valorConcepto  = (Double) concepto[1];

                DetalleFacturaCompra dt = new DetalleFacturaCompra();
                dt.setFactura(factura);
                dt.setDescripcion(nombreConcepto);
                dt.setCantidad(1.0);
                dt.setValor(valorConcepto);
                dt.setSubTotal(valorConcepto);
                dt.setDescuento(0.0);
                dt.setBaseImponible(valorConcepto);
                // No es objeto de IVA (codigoPorcentaje 6 del SRI, Tabla 17), no tarifa 0%: criterio del
                // auditor de ASOPREP, PLAN-SRI-URGENTE-2026-09-21.md §2quater.
                dt.setCodigoIVASRI(6L);
                dt.setPorcentajeIVA(0L);
                dt.setValorIVA(0.0);
                dt.setTotal(valorConcepto);
                dt.setProducto(idProductoBase);
                dt.setEstado(Long.valueOf(Estado.ACTIVO));
                detalleFacturaCompraDaoService.save(dt, null);

                totalTerceros += valorConcepto;
                if (detalleTerceros.length() > 0) detalleTerceros.append(", ");
                detalleTerceros.append(nombreConcepto).append(": ")
                               .append(String.format(java.util.Locale.US, "%.2f", valorConcepto));
            }

            // El valor es no objeto de IVA -> suma al subtotal (que es el total sin impuestos, todo
            // incluido), a la base NO OBJETO (SUBNOOBJ, no a SUBCERO) y al total de la factura. El
            // total DEBE crecer: es lo que realmente se le debe al proveedor y lo que el asiento va
            // a registrar en la CxP.
            factura.setSubtotal(nvlDouble(factura.getSubtotal()) + totalTerceros);
            factura.setSubnoobj(nvlDouble(factura.getSubnoobj()) + totalTerceros);
            factura.setTotal(nvlDouble(factura.getTotal()) + totalTerceros);
            factura = facturaCompraDaoService.save(factura, factura.getId());

            observacionTerceros = "Se agregaron valores recaudados por terceros no incluidos en el "
                    + "importe total del XML (" + detalleTerceros + "). Total factura: "
                    + String.format(java.util.Locale.US, "%.2f", importeTotal) + " -> "
                    + String.format(java.util.Locale.US, "%.2f", factura.getTotal()) + ".";
            System.out.println("✓ " + observacionTerceros);
        }

        NodeList pagos = xmlDoc.getElementsByTagName("pago");
        for (int i = 0; i < pagos.getLength(); i++) {
            Element el = (Element) pagos.item(i);
            FormaPagoFacturaCompra fp = new FormaPagoFacturaCompra();
            fp.setFactura(factura);
            fp.setFormaPago(getElementValue(el, "formaPago"));
            fp.setValor(parseDouble(getElementValue(el, "total")));
            fp.setPlazo(parseLong(getElementValue(el, "plazo")));
            fp.setUnidadTiempo(getElementValue(el, "unidadTiempo"));
            formaPagoFacturaCompraDaoService.save(fp, null);
        }

        PathFacturaCompra pathFc = new PathFacturaCompra();
        pathFc.setFactura(factura);
        pathFc.setPath(doc.getPathXml());
        pathFc.setAlterno(1L);
        pathFacturaCompraDaoService.save(pathFc, null);

        // ── Grabar sustentos de reembolso desde XML ──────────────────────────
        int reembolsosLeidos = 0;
        if (esReembolso) {
            reembolsosLeidos = grabarReembolsosDesdeXml(xmlDoc, factura, productosReembolso);
        }

        // ── T3 (ATS): resolver codSustento (FCTCCSUS) ────────────────────────
        // Todas las lineas ya estan grabadas (incluidas las de valores de terceros), asi que
        // este es el primer momento en que "el grupo con mayor base imponible" tiene sentido.
        // NO bloquea el lote si no se puede resolver -decision explicita, distinta del
        // bloqueante PROVEEDOR_SIN_CUENTA del PASO 2-: se deja nulo y se marca como pendiente,
        // siguiendo el mismo mecanismo no bloqueante que ya usa "advertenciaReembolso" arriba.
        boolean sustentoPendiente = false;
        try {
            sustentoPendiente = sustentoTributarioService.resolverSiFalta(factura) == null;
        } catch (Throwable e) {
            System.out.println("ATENCION: fallo la resolucion de codSustento de la factura "
                    + factura.getId() + ": " + e.getMessage());
            sustentoPendiente = true;
        }

        Map<String, Object> r = new HashMap<>();
        r.put("idDocumentoBD", factura.getId());
        r.put("tipoTablaDestino", "FACTURA_COMPRA");
        r.put("mensaje", "FacturaCompra registrada correctamente con id=" + factura.getId() + ".");
        r.put("productosPendientes", new ArrayList<>());
        r.put("pendienteClasificacion", false);
        if (observacionTerceros != null) r.put("valoresTerceros", observacionTerceros);
        if (!avisosTerceros.isEmpty()) r.put("advertenciaValoresTerceros", String.join(" ", avisosTerceros));
        anotarAvisoSustento(r, com.saa.ejb.cxp.service.SustentoTributarioService.FACTURA, factura.getId());
        if (sustentoPendiente) {
            r.put("sustentoTributarioPendiente", true);
            r.put("advertenciaSustentoTributario", "La factura " + factura.getId() + " quedo sin"
                    + " codSustento (Tabla 5 del ATS) resuelto: ninguna de sus lineas pertenece a"
                    + " un grupo de producto con sustento por defecto configurado, o hubo un error"
                    + " al resolverlo. Corrijalo con PUT /rest/fctc/sustento/" + factura.getId()
                    + " antes de generar el ATS.");
        }

        if (esReembolso) {
            r.put("esReembolso", true);
            r.put("reembolsosLeidos", reembolsosLeidos);
            if (reembolsosLeidos == 0) {
                System.out.println("⚠ Factura " + factura.getId() + " marcada como reembolso pero el XML "
                        + "no trae sustentos: PGS.RMBF queda vacia y la factura NO se contabiliza. "
                        + "Los sustentos deben ingresarse a mano (POST /rest/rmbf) y luego "
                        + "recalcularTotalesReembolso + contabilizarReembolso.");
                r.put("reembolsoManualPendiente", true);
                r.put("advertenciaReembolso",
                    "La factura fue marcada como reembolso de gastos pero el XML no contiene el bloque <reembolsos>. "
                    + "Ingrese los documentos sustento desde Gestión de Documentos y luego contabilice.");
            }
        }
        return r;
    }

    /**
     * Devuelve 0.0 si el valor es nulo. Para acumular sobre campos de la
     * factura que pueden venir sin inicializar.
     * @param valor : Valor a evaluar
     * @return      : El valor, o 0.0 si es nulo
     */
    private double nvlDouble(Double valor) {
        return (valor != null) ? valor : 0.0;
    }

    // =========================================================
    // Reembolso de gastos — métodos privados
    // =========================================================

    /**
     * Lee los <reembolsoDetalle> del XML y los graba en PGS.RMBF (uno por documento sustento).
     * Los <detalleImpuesto> se aplanan: codigo=2 (IVA) con tarifa>0 suma a base gravada, con
     * tarifa=0 a base cero; codigo=3 (ICE) suma a valor ICE; otros codigos suman su base a base
     * cero. Si hay varias tarifas gravadas se conserva la del bloque de mayor impuesto (mismo
     * criterio que leerIvaCabecera).
     * @param productosReembolso productos resueltos en el PASO 1, indexados igual que los nodos
     * @return numero de registros grabados
     */
    private int grabarReembolsosDesdeXml(Document xmlDoc, FacturaCompra factura,
            List<ProductoPago> productosReembolso) throws Throwable {
        NodeList reembolsos = xmlDoc.getElementsByTagName("reembolsoDetalle");
        System.out.println("grabarReembolsosDesdeXml factura=" + factura.getId()
                + " sustentos en el XML=" + reembolsos.getLength());
        int grabados = 0;
        for (int i = 0; i < reembolsos.getLength(); i++) {
            Element el = (Element) reembolsos.item(i);
            ReembolsoFacturaCompra r = new ReembolsoFacturaCompra();
            r.setFactura(factura);
            r.setTipoIdentificacionProveedor(getElementValue(el, "tipoIdentificacionProveedorReembolso"));
            r.setIdentificacionProveedor(getElementValue(el, "identificacionProveedorReembolso"));
            r.setCodPaisPago(getElementValue(el, "codPaisPagoProveedorReembolso"));
            r.setTipoProveedor(getElementValue(el, "tipoProveedorReembolso"));
            r.setCodDoc(getElementValue(el, "codDocReembolso"));
            r.setEstablecimiento(getElementValue(el, "estabDocReembolso"));
            r.setPuntoEmision(getElementValue(el, "ptoEmiDocReembolso"));
            r.setSecuencial(getElementValue(el, "secuencialDocReembolso"));
            // El tag oficial es "numeroautorizacionDocReemb" (minuscula, ver XSD);
            // tolerar la variante "numeroAutorizacionDocReemb" de algunos emisores.
            String numAut = getElementValue(el, "numeroautorizacionDocReemb");
            if (numAut == null || numAut.isEmpty()) numAut = getElementValue(el, "numeroAutorizacionDocReemb");
            r.setNumeroAutorizacion(numAut);
            LocalDateTime fe = parseFechaHora(getElementValue(el, "fechaEmisionDocReembolso"));
            r.setFechaEmision(fe != null ? fe.toLocalDate() : null);

            double baseCero = 0.0, baseGravada = 0.0, valorIva = 0.0, valorIce = 0.0;
            double tarifaIva = 0.0, mayorImpuesto = -1.0;
            NodeList imps = el.getElementsByTagName("detalleImpuesto");
            for (int j = 0; j < imps.getLength(); j++) {
                Element impEl = (Element) imps.item(j);
                String codigo = getElementValue(impEl, "codigo");
                double base   = parseDouble(getElementValue(impEl, "baseImponibleReembolso"));
                double imp    = parseDouble(getElementValue(impEl, "impuestoReembolso"));
                double tarifa = parseDouble(getElementValue(impEl, "tarifa"));
                if ("2".equals(codigo)) {           // IVA
                    if (tarifa > 0) {
                        baseGravada += base;
                        valorIva    += imp;
                        if (imp > mayorImpuesto) { mayorImpuesto = imp; tarifaIva = tarifa; }
                    } else {
                        baseCero += base;
                    }
                } else if ("3".equals(codigo)) {    // ICE
                    valorIce += imp;
                } else {
                    baseCero += base;
                }
            }
            r.setBaseImponibleCero(baseCero);
            r.setBaseImponibleGravada(baseGravada);
            r.setTarifaIva(baseGravada > 0 ? tarifaIva : null);
            r.setValorIva(valorIva);
            r.setValorIce(valorIce);
            r.setTotal(baseCero + baseGravada + valorIva + valorIce);
            if (i < productosReembolso.size()) {
                r.setProducto(productosReembolso.get(i).getId());
            }
            r.setOrigen(Long.valueOf(OrigenReembolso.XML));
            r.setEstado(Long.valueOf(Estado.ACTIVO));
            reembolsoFacturaCompraDaoService.save(r, null);
            grabados++;
            System.out.println("  RMBF <- " + r.getIdentificacionProveedor()
                    + " " + r.getEstablecimiento() + "-" + r.getPuntoEmision() + "-" + r.getSecuencial()
                    + " total=" + r.getTotal() + " producto=" + r.getProducto());
        }
        System.out.println("grabarReembolsosDesdeXml grabados=" + grabados);
        return grabados;
    }

    /**
     * Total de un documento sustento de reembolso: la suma de las bases y los
     * impuestos de sus &lt;detalleImpuesto&gt;. El XSD del SRI (ANEXO 5) no
     * declara ningun elemento con el total del sustento, asi que hay que
     * calcularlo.
     * @param el : Elemento &lt;reembolsoDetalle&gt;
     * @return   : Total del documento sustento
     */
    private double totalDocumentoReembolso(Element el) {
        double total = 0.0;
        NodeList imps = el.getElementsByTagName("detalleImpuesto");
        for (int j = 0; j < imps.getLength(); j++) {
            Element impEl = (Element) imps.item(j);
            total += parseDouble(getElementValue(impEl, "baseImponibleReembolso"));
            total += parseDouble(getElementValue(impEl, "impuestoReembolso"));
        }
        return total;
    }

    // =========================================================
    // Reembolso de gastos — métodos de negocio (§6.5)
    // =========================================================

    @Override
    public Map<String, Object> marcarReembolso(Long idDocumentoCxp, boolean esReembolso, Long idUsuario) throws Throwable {
        // U-3: lo primero, el usuario (idUsuario) existe; sin usuario válido no se hace nada.
        nombreUsuarioObligatorio(idUsuario);
        System.out.println("marcarReembolso idDocumentoCxp=" + idDocumentoCxp + " esReembolso=" + esReembolso);
        DocumentoCxp doc = documentoCxpDaoService.selectById(idDocumentoCxp, NombreEntidadesCompra.DOCUMENTO_CXP);
        if (doc == null) throw new com.saa.basico.util.IncomeException("DocumentoCxp no encontrado: " + idDocumentoCxp);
        exigirNoNoAceptado(doc);

        Map<String, Object> resultado = new java.util.HashMap<>();

        if (esReembolso) {
            doc.setEsReembolso(1L);
            documentoCxpDaoService.save(doc, doc.getId());
            // Si ya está registrado como FACTURA_COMPRA, cascadear
            if ("FACTURA_COMPRA".equals(doc.getTipoTablaDestino()) && doc.getIdDocumentoBD() != null) {
                FacturaCompra fc = em.find(FacturaCompra.class, doc.getIdDocumentoBD());
                if (fc != null) {
                    // Verificar que no tenga pagos aplicados
                    java.util.List<com.saa.model.cxp.AplicacionPagoCxp> aplic =
                            aplicacionPagoCxpService.consultarPorFactura(doc.getIdDocumentoBD(), true);
                    if (aplic != null && !aplic.isEmpty())
                        throw new com.saa.basico.util.IncomeException(
                                "La factura de compra tiene " + aplic.size()
                                + " pago(s) aplicados. Reverse primero esos pagos antes de marcarla como reembolso.");
                    // Si tiene asiento activo → anularlo
                    anularAsientoDeDocumento("FACTURA_COMPRA", doc.getIdDocumentoBD(), nombreUsuarioObligatorio(idUsuario),
                            "Cambio de marca de reembolso del documento cargado " + doc.getId());
                    fc.setEsReembolso(1L);
                    if (fc.getCodDocReembolso() == null) fc.setCodDocReembolso("41");
                    facturaCompraDaoService.save(fc, fc.getId());
                    // Verificar si debe generar conta
                    boolean generaConta = verificarGeneraConta(doc.getEmpresa().getCodigo());
                    if (generaConta) {
                        doc.setEstadoDocumento(ESTADO_XML_CARGADO);
                        doc.setObservacion("REEMBOLSO: pendiente ingreso de documentos sustento y contabilizacion");
                        documentoCxpDaoService.save(doc, doc.getId());
                    }
                    resultado.put("idFacturaCompra", fc.getId());
                }
            }
            resultado.put("esReembolso", true);
        } else {
            // Desmarcar: verificar que no haya RMBF activos
            if ("FACTURA_COMPRA".equals(doc.getTipoTablaDestino()) && doc.getIdDocumentoBD() != null) {
                long countRmbf = ((Number) em.createQuery(
                        "select count(r) from ReembolsoFacturaCompra r where r.factura.id = :id and r.estado = 1")
                        .setParameter("id", doc.getIdDocumentoBD()).getSingleResult()).longValue();
                if (countRmbf > 0)
                    throw new com.saa.basico.util.IncomeException(
                            "Elimine primero los documentos de reembolso (" + countRmbf + ") antes de desmarcar la factura.");
                FacturaCompra fc = em.find(FacturaCompra.class, doc.getIdDocumentoBD());
                if (fc != null) {
                    fc.setEsReembolso(0L);
                    fc.setCodDocReembolso(null);
                    fc.setTotalComprobantesReembolso(null);
                    fc.setTotalBaseImponibleReembolso(null);
                    fc.setTotalImpuestoReembolso(null);
                    facturaCompraDaoService.save(fc, fc.getId());
                }
            }
            doc.setEsReembolso(0L);
            documentoCxpDaoService.save(doc, doc.getId());
            resultado.put("esReembolso", false);
        }
        resultado.put("idDocumentoCxp", idDocumentoCxp);
        resultado.put("estadoDocumento", doc.getEstadoDocumento());
        return resultado;
    }

    @Override
    public Map<String, Object> contabilizarReembolso(Long idFacturaCompra, Long idEmpresa, Long idUsuario) throws Throwable {
        System.out.println("contabilizarReembolso idFacturaCompra=" + idFacturaCompra + " empresa=" + idEmpresa);
        // Usuario real que dispara la contabilización (nunca "SISTEMA"): se valida antes de tocar nada.
        String usuario = nombreUsuarioObligatorio(idUsuario);
        FacturaCompra fc = em.find(FacturaCompra.class, idFacturaCompra);
        if (fc == null) throw new com.saa.basico.util.IncomeException("FacturaCompra no encontrada: " + idFacturaCompra);
        exigirFacturaNoAnulada(fc);

        @SuppressWarnings("unchecked")
        java.util.List<ReembolsoFacturaCompra> reembolsos = em.createNamedQuery(
                "ReembolsoFacturaCompraByFactura", ReembolsoFacturaCompra.class)
                .setParameter("idFactura", idFacturaCompra).getResultList();

        // Precondición 1: al menos un RMBF activo
        if (reembolsos == null || reembolsos.isEmpty()) {
            // §Novedad 3 — usar la misma estructura de bloqueantes del PASO 2
            java.util.List<java.util.Map<String, Object>> bloqueantes = new java.util.ArrayList<>();
            java.util.Map<String, Object> b = new java.util.HashMap<>();
            b.put("tipo", "SIN_DOCUMENTOS_SUSTENTO");
            b.put("detalle", "La factura no tiene documentos sustento registrados en RMBF. "
                    + "Ingrese los documentos sustento antes de contabilizar.");
            b.put("productos", java.util.Collections.emptyList());
            bloqueantes.add(b);
            java.util.Map<String, Object> r = new java.util.HashMap<>();
            r.put("pendienteClasificacion", true);
            r.put("bloqueantes", bloqueantes);
            r.put("productosPendientes", java.util.Collections.emptyList());
            r.put("mensaje", "No se puede contabilizar. Hay 1 condición bloqueante.");
            return r;
        }

        // Precondición 2: todos los productos clasificados y con cuenta contable
        // §Novedad 3 — armar bloqueantes con EXACTAMENTE la misma estructura que el PASO 2
        java.util.List<String> pendientes = new java.util.ArrayList<>();
        java.util.List<String> sinCuenta = new java.util.ArrayList<>();
        for (ReembolsoFacturaCompra r : reembolsos) {
            if (r.getProducto() == null) { pendientes.add("(sin producto)"); continue; }
            ProductoPago p = em.find(ProductoPago.class, r.getProducto());
            if (p == null || p.getGrupoProducto() == null
                    || (p.getGrupoProducto().getRubroTipoGrupoH() != null
                        && p.getGrupoProducto().getRubroTipoGrupoH() == TipoGrupoProductos.POR_CLASIFICAR)) {
                pendientes.add(p != null ? p.getNombre() : "(id=" + r.getProducto() + ")");
            } else if (p.getGrupoProducto().getPlanCuenta() == null) {
                sinCuenta.add("Grupo '" + p.getGrupoProducto().getNombre() + "' (producto: '" + (p.getNombre() != null ? p.getNombre() : "") + "')");
            }
        }

        // Precondición 3: cuadratura
        double sumRmbf = reembolsos.stream().mapToDouble(r -> r.getTotal() != null ? r.getTotal() : 0.0).sum();
        double totalFc = fc.getTotal() != null ? fc.getTotal() : 0.0;
        double diferencia = Math.abs(sumRmbf - totalFc);

        // Armar bloqueantes (misma estructura del PASO 2)
        java.util.List<java.util.Map<String, Object>> bloqueantes = new java.util.ArrayList<>();
        if (!pendientes.isEmpty()) {
            java.util.Map<String, Object> b = new java.util.HashMap<>();
            b.put("tipo", "PRODUCTOS_SIN_CLASIFICAR");
            b.put("detalle", "Los siguientes productos están en el grupo POR CLASIFICAR y deben ser reclasificados: " + pendientes);
            b.put("productos", pendientes);
            bloqueantes.add(b);
        }
        if (!sinCuenta.isEmpty()) {
            java.util.Map<String, Object> b = new java.util.HashMap<>();
            b.put("tipo", "GRUPOS_SIN_CUENTA_CONTABLE");
            b.put("detalle", "Los siguientes grupos de producto no tienen cuenta contable asignada: " + sinCuenta);
            b.put("grupos", sinCuenta);
            bloqueantes.add(b);
        }
        if (diferencia > 0.01) {
            java.util.Map<String, Object> b = new java.util.HashMap<>();
            b.put("tipo", "DESCUADRE_REEMBOLSO");
            b.put("detalle", String.format(
                    "Descuadre de %.2f (sum RMBF=%.2f vs factura.total=%.2f). "
                    + "Ajuste los documentos sustento antes de contabilizar.", diferencia, sumRmbf, totalFc));
            b.put("diferencia", diferencia);
            b.put("sumRmbf", sumRmbf);
            b.put("totalFactura", totalFc);
            bloqueantes.add(b);
        }

        if (!bloqueantes.isEmpty()) {
            System.out.println("⚠ contabilizarReembolso detenido. Bloqueantes: " + bloqueantes);
            java.util.Map<String, Object> r = new java.util.HashMap<>();
            r.put("pendienteClasificacion", true);
            r.put("bloqueantes", bloqueantes);
            r.put("productosPendientes", pendientes);
            r.put("mensaje", "No se puede contabilizar la factura de reembolso. Hay "
                    + bloqueantes.size() + " condición(es) bloqueante(s).");
            return r;
        }
        if (diferencia > 0.01)
            throw new com.saa.basico.util.IncomeException(String.format(
                    "REEMBOLSO: descuadre de %.2f (sum RMBF=%.2f vs factura.total=%.2f). "
                    + "Ajuste los documentos sustento antes de contabilizar.", diferencia, sumRmbf, totalFc));

        // DocumentoCxp del que sale la observación adicional del usuario. Antes se buscaba
        // DESPUÉS del asiento, sólo para actualizar estado; se adelanta para poder armar la
        // observación, y se reusa abajo para no repetir la consulta ni el selectById.
        @SuppressWarnings("unchecked")
        java.util.List<Long> dcxpIds = em.createQuery(
                "select d.id from DocumentoCxp d where d.idDocumentoBD = :id and d.tipoTablaDestino = 'FACTURA_COMPRA'")
                .setParameter("id", idFacturaCompra).getResultList();
        DocumentoCxp doc = !dcxpIds.isEmpty()
                ? documentoCxpDaoService.selectById(dcxpIds.get(0), NombreEntidadesCompra.DOCUMENTO_CXP)
                : null;

        // Generar asiento
        java.time.LocalDate fechaDoc = fc.getFecha() != null ? fc.getFecha().toLocalDate() : java.time.LocalDate.now();
        String obs = conObservacionAdicional("Factura reembolso: " + (fc.getNumero() != null ? fc.getNumero() : fc.getClave())
                + " | Proveedor: " + (fc.getTitular() != null ? com.saa.ejb.cxc.util.NombreTitular.de(fc.getTitular()) : ""), doc);
        com.saa.model.cnt.Asiento asiento = asientoContableService.generarAsientoFacturaCompra(
                idFacturaCompra, idEmpresa, com.saa.rubros.TipoAsientos.FACTURAS_COMPRA,
                fechaDoc, obs, usuario);

        // Actualizar FCTC con referencia al asiento y pasar DCXP a estado 3
        fc.setAsiento(asiento);
        facturaCompraDaoService.save(fc, fc.getId());

        // Actualizar el DocumentoCxp ya cargado arriba (si existe)
        if (doc != null) {
            doc.setEstadoDocumento(ESTADO_REGISTRADO_BD);
            doc.setObservacion(null);
            if (doc.getFechaRegistroBD() == null) doc.setFechaRegistroBD(java.time.LocalDateTime.now());
            documentoCxpDaoService.save(doc, doc.getId());
        }

        Map<String, Object> resultado = new java.util.HashMap<>();
        resultado.put("idFacturaCompra", idFacturaCompra);
        resultado.put("asiento", asiento != null ? asiento.getCodigo() : null);
        resultado.put("cantidadReembolsos", reembolsos.size());
        resultado.put("diferencia", diferencia);
        resultado.put("cuadra", diferencia <= 0.01);
        return resultado;
    }

    @Override
    public Map<String, Object> recalcularTotalesReembolso(Long idFacturaCompra) throws Throwable {
        System.out.println("recalcularTotalesReembolso idFacturaCompra=" + idFacturaCompra);
        FacturaCompra fc = em.find(FacturaCompra.class, idFacturaCompra);
        if (fc == null) throw new com.saa.basico.util.IncomeException("FacturaCompra no encontrada: " + idFacturaCompra);

        @SuppressWarnings("unchecked")
        java.util.List<ReembolsoFacturaCompra> reembolsos = em.createNamedQuery(
                "ReembolsoFacturaCompraByFactura", ReembolsoFacturaCompra.class)
                .setParameter("idFactura", idFacturaCompra).getResultList();

        double totalComp = 0.0, totalBase = 0.0, totalImp = 0.0;
        for (ReembolsoFacturaCompra r : reembolsos) {
            totalComp += r.getTotal() != null ? r.getTotal() : 0.0;
            totalBase += (r.getBaseImponibleCero() != null ? r.getBaseImponibleCero() : 0.0)
                       + (r.getBaseImponibleGravada() != null ? r.getBaseImponibleGravada() : 0.0);
            totalImp  += (r.getValorIva() != null ? r.getValorIva() : 0.0)
                       + (r.getValorIce() != null ? r.getValorIce() : 0.0);
        }
        fc.setTotalComprobantesReembolso(Math.round(totalComp * 100.0) / 100.0);
        fc.setTotalBaseImponibleReembolso(Math.round(totalBase * 100.0) / 100.0);
        fc.setTotalImpuestoReembolso(Math.round(totalImp * 100.0) / 100.0);
        facturaCompraDaoService.save(fc, fc.getId());

        double diferencia = Math.abs(totalComp - (fc.getTotal() != null ? fc.getTotal() : 0.0));
        Map<String, Object> resultado = new java.util.HashMap<>();
        resultado.put("idFacturaCompra", idFacturaCompra);
        resultado.put("cantidadReembolsos", reembolsos.size());
        resultado.put("totalComprobantesReembolso", fc.getTotalComprobantesReembolso());
        resultado.put("totalBaseImponibleReembolso", fc.getTotalBaseImponibleReembolso());
        resultado.put("totalImpuestoReembolso", fc.getTotalImpuestoReembolso());
        resultado.put("importeTotalFactura", fc.getTotal());
        resultado.put("diferencia", Math.round(diferencia * 100.0) / 100.0);
        resultado.put("cuadra", diferencia <= 0.01);
        return resultado;
    }

    @Override
    public ProductoPago crearProductoPorClasificar(String nombre, String codigo, Long idEmpresa) throws Throwable {
        System.out.println("crearProductoPorClasificar nombre=" + nombre + " codigo=" + codigo + " empresa=" + idEmpresa);
        // Si ya existe un producto con ese código, devolverlo sin crear
        if (codigo != null && !codigo.isEmpty()) {
            @SuppressWarnings("unchecked")
            java.util.List<ProductoPago> existentes = em.createQuery(
                    "select p from ProductoPago p where p.codigo = :codigo and p.empresa.codigo = :emp")
                    .setParameter("codigo", codigo).setParameter("emp", idEmpresa)
                    .setMaxResults(1).getResultList();
            if (!existentes.isEmpty()) return existentes.get(0);
        }
        return obtenerOAutoCrearProducto(nombre, codigo, null, 0.0, idEmpresa);
    }

    /**
     * Lee el IVA declarado en la CABECERA del comprobante.
     *
     * Es el valor que se contabiliza en el asiento (ver
     * AsientoContableServiceImpl.distribuirIvaCabecera), asi que debe quedar
     * completo: el XML trae un bloque de impuesto por cada tarifa y hay que
     * sumarlos todos, no quedarse con el primero. Solo cuentan los de IVA
     * (codigo=2); ICE (3) e IRBPNR (5) van a otras cuentas.
     *
     * El nombre del bloque cambia segun el comprobante: la factura, la nota de
     * credito y la liquidacion usan <totalConImpuestos><totalImpuesto>, la nota
     * de debito usa <impuestos><impuesto>. En la ND no hay <detalle>, asi que
     * buscar "impuesto" en todo el documento no arrastra impuestos de linea.
     *
     * La tarifa que se devuelve es la del bloque de mayor valor. Si el bloque no
     * la trae (esquemas del SRI anteriores a la 1.1.0 solo llevan
     * <codigoPorcentaje>) se deduce del codigo de porcentaje, porque de esa
     * tarifa depende que el asiento encuentre la cuenta de IVA cuando los
     * detalles no desglosan el impuesto.
     *
     * @param xmlDoc       : XML del comprobante ya parseado
     * @param tagImpuesto  : Nombre del bloque de impuesto de la cabecera
     * @return             : Arreglo {valorIVA, tarifa}, o null si la cabecera no
     *                       declara IVA
     */
    private Double[] leerIvaCabecera(Document xmlDoc, String tagImpuesto) {
        NodeList impuestos = xmlDoc.getElementsByTagName(tagImpuesto);
        double valorTotal = 0.0;
        double mayorValor = -1.0;
        Double tarifa     = null;
        boolean hayIva    = false;

        for (int i = 0; i < impuestos.getLength(); i++) {
            Element impEl = (Element) impuestos.item(i);
            String codigoImp = getElementValue(impEl, "codigo");
            // Si el XML no trae <codigo> (esquemas antiguos) se asume IVA
            if (!codigoImp.isEmpty() && !"2".equals(codigoImp)) continue;

            double valorImp = parseDouble(getElementValue(impEl, "valor"));
            hayIva = true;
            valorTotal += valorImp;

            if (valorImp > mayorValor) {
                mayorValor = valorImp;
                String tarifaStr = getElementValue(impEl, "tarifa");
                tarifa = !tarifaStr.isEmpty()
                        ? parseDouble(tarifaStr)
                        : tarifaDesdeCodigoPorcentaje(getElementValue(impEl, "codigoPorcentaje"));
            }
        }

        if (!hayIva) return null;
        return new Double[] { Math.round(valorTotal * 100.0) / 100.0, tarifa };
    }

    // BasesPorTarifa (la regla de reparto por tarifa) vive en su propia clase del paquete, BasesPorTarifa.java:
    // la comparte el registro manual de nota de venta (FacturaCompraServiceImpl, BE-8).

    /**
     * Reparte por tarifa la base imponible declarada en el bloque de impuestos de CABECERA del XML
     * -ATS item 36, BE-6-. Pensado para NotaDebitoCompra: su detalle son
     * motivo/razon/valor, sin ningun impuesto por linea (a diferencia de factura/NC/liquidacion, que
     * si lo traen y reparten a nivel de detalle), asi que la unica base por tarifa disponible en el
     * XML de una ND es esta, la de cabecera. Es el mismo bloque que ya lee {@link #leerIvaCabecera};
     * aqui se usa ademas el campo baseImponible. Solo grupos de IVA (codigo 2 o sin codigo); la
     * clasificacion la hace {@link BasesPorTarifa#acumular}.
     * @param xmlDoc      : XML ya parseado del comprobante
     * @param tagImpuesto : Nombre del tag de cada grupo ("totalImpuesto" o "impuesto")
     * @param bases       : Acumulador de salida
     */
    private void repartirBasesCabecera(Document xmlDoc, String tagImpuesto, BasesPorTarifa bases) {
        NodeList grupos = xmlDoc.getElementsByTagName(tagImpuesto);
        for (int i = 0; i < grupos.getLength(); i++) {
            Element g = (Element) grupos.item(i);
            String codigoImp = getElementValue(g, "codigo");
            if (!codigoImp.isEmpty() && !"2".equals(codigoImp)) continue; // solo IVA, mismo criterio que leerIvaCabecera
            bases.acumular(i, parseLong(getElementValue(g, "codigoPorcentaje")),
                    parseDouble(getElementValue(g, "baseImponible")));
        }
    }

    /**
     * Deduce la tarifa de IVA a partir del <codigoPorcentaje> del SRI, para los
     * XML cuya cabecera no incluye <tarifa>.
     * @param codigoPorcentaje : Codigo de porcentaje del SRI (tabla 17)
     * @return                 : Tarifa en porcentaje, o null si no se reconoce
     */
    private Double tarifaDesdeCodigoPorcentaje(String codigoPorcentaje) {
        if (codigoPorcentaje == null || codigoPorcentaje.isEmpty()) return null;
        switch (codigoPorcentaje.trim()) {
            case "0": return 0.0;    // IVA 0%
            case "2": return 12.0;   // IVA 12% (historico)
            case "3": return 14.0;   // IVA 14% (historico)
            case "4": return 15.0;   // IVA 15%
            case "5": return 5.0;    // IVA 5%
            case "6": return 0.0;    // No objeto de impuesto
            case "7": return 0.0;    // Exento de IVA
            case "8": return 8.0;    // IVA tarifa especial 8%
            default:  return null;
        }
    }

    /**
     * Devuelve la fecha de emisión del documento ya registrado en su tabla
     * específica. Esa fecha se tomó del XML (&lt;fechaEmision&gt;) al registrarlo,
     * asi que es la fuente correcta para fechar el asiento contable — a
     * diferencia de DocumentoCxp.fechaEmision, que viene de la columna 6 del
     * TXT del SRI y puede faltar o no parsearse.
     *
     * @param tipo     : Tipo de tabla destino (DocumentoCxp.tipoTablaDestino)
     * @param idDocBD  : Id del documento en su tabla especifica
     * @return         : Fecha de emision, o null si no se pudo obtener
     */
    private java.time.LocalDate obtenerFechaDocumento(String tipo, Long idDocBD) {
        if (tipo == null || idDocBD == null) return null;

        String entidad;
        switch (tipo) {
            case "FACTURA_COMPRA":            entidad = "FacturaCompra";           break;
            case "NOTA_CREDITO_COMPRA":       entidad = "NotaCreditoCompra";       break;
            case "NOTA_DEBITO_COMPRA":        entidad = "NotaDebitoCompra";        break;
            case "LIQUIDACION_COMPRA_COMPRA": entidad = "LiquidacionCompraCompra"; break;
            case "RETENCION_COMPRA":          entidad = "RetencionCompra";         break;
            case "RETENCION_COMPRA_V2":       entidad = "RetencionCompraV2";       break;
            default: return null;
        }

        try {
            List<?> resultado = em.createQuery(
                    "select d.fecha from " + entidad + " d where d.id = :id")
                    .setParameter("id", idDocBD)
                    .setMaxResults(1)
                    .getResultList();
            if (!resultado.isEmpty() && resultado.get(0) != null) {
                return ((LocalDateTime) resultado.get(0)).toLocalDate();
            }
        } catch (Exception e) {
            System.err.println("⚠ obtenerFechaDocumento (" + tipo + ", id=" + idDocBD + "): "
                    + e.getMessage());
        }
        return null;
    }

    /**
     * Verifica si el titular tiene cuenta contable CxP (tipoCuenta=1) asignada
     * para la empresa EN SU ROL DE PROVEEDOR.
     * <p>
     * Usa {@code AsientoContableService.existeCuentaConRolEstricto} en vez de
     * llamar directo a {@code PersonaCuentaContableDaoService
     * .selectByTitularRolTipoCuenta}: ese DAO tiene un fallback "sin filtro
     * de rol" (compatibilidad con datos antiguos) que devolvía la cuenta de
     * CLIENTE del titular cuando no encontraba la de PROVEEDOR — el
     * comentario original de este método ya advertía el síntoma
     * ("un titular que sólo es cliente pasaba la validación con la cuenta
     * de cliente"), pero la implementación de entonces seguía llamando al
     * DAO tolerante, así que el fallback igual se disparaba por debajo.
     * Medido contra la base: 61 de 87 titulares con cuenta sólo la tienen
     * bajo rol Proveedor y 24 sólo bajo Cliente — el hueco era real y
     * frecuente, no un caso de borde.
     * <p>
     * No aborta la carga completa si falla: es un bloqueante MÁS del
     * documento (PROVEEDOR_SIN_CUENTA, ver el llamador), que deja ese
     * documento en XML_CARGADO con el motivo y sigue con el resto del lote
     * — mismo patrón que docs/general/CORRECCION_MANEJO_EXCEPCIONES_DAO.md.
     * {@code existeCuentaConRolEstricto} ya captura sus propios errores de
     * BD y devuelve {@code false} sin propagar, así que un timeout aquí
     * tampoco tumba el lote: sólo bloquea este documento con el mismo
     * mensaje que "no tiene cuenta".
     */
    private boolean verificarCuentaContableProveedor(Long codigoTitular, Long idEmpresa) {
        try {
            return asientoContableService.existeCuentaConRolEstricto(
                    codigoTitular, idEmpresa, 1L, RolPersona.PROVEEDOR);
        } catch (Throwable e) {
            System.err.println("⚠ verificarCuentaContableProveedor: " + e.getMessage());
            return false;
        }
    }

    /**
     * Verifica si el titular tiene cuenta contable CxC (tipoCuenta=1) asignada
     * para la empresa EN SU ROL DE CLIENTE. Gemelo de
     * {@link #verificarCuentaContableProveedor}, para el emisor de una
     * retención recibida: ahí el emisor es un CLIENTE (nos retiene a nosotros),
     * no un proveedor — ver
     * docs/logica-negocio/cxp/PLAN-RETENCION-RECIBIDA-ES-DE-CLIENTE.md.
     * Mismo comportamiento ante error: no propaga, devuelve {@code false} y
     * el llamador lo traduce en un bloqueante MÁS del documento
     * (CLIENTE_SIN_CUENTA), no en un aborto del lote.
     */
    private boolean verificarCuentaContableCliente(Long codigoTitular, Long idEmpresa) {
        try {
            return asientoContableService.existeCuentaConRolEstricto(
                    codigoTitular, idEmpresa, 1L, RolPersona.CLIENTE);
        } catch (Throwable e) {
            System.err.println("⚠ verificarCuentaContableCliente: " + e.getMessage());
            return false;
        }
    }

    /**
     * Verifica si la empresa tiene generación contable habilitada (Facturador.generaConta=1).
     */
    private boolean verificarGeneraConta(Long idEmpresa) {
        try {
            @SuppressWarnings("unchecked")
            List<Long> lista = em.createQuery(
                    "SELECT f.generaConta FROM Facturador f "
                    + "WHERE f.empresa.codigo = :idEmpresa AND f.estado = 1")
                    .setParameter("idEmpresa", idEmpresa)
                    .setMaxResults(1).getResultList();
            return !lista.isEmpty() && Long.valueOf(1L).equals(lista.get(0));
        } catch (Exception e) {
            System.err.println("⚠ verificarGeneraConta: " + e.getMessage());
            return false;
        }
    }

    /**
     * ¿Existe la plantilla de asiento con ese código alterno para la empresa?
     *
     * <p>
     * <b>Consulta el DAO, no {@code TipoAsientoService.codigoByAlterno}</b>, y el
     * motivo es el de la §11 decisión 18: aquel método <b>lanza</b>
     * {@code IncomeException} cuando no encuentra la plantilla
     * ({@code TipoAsientoServiceImpl:120}) — nunca devuelve {@code null}—, y esa
     * excepción está anotada {@code @ApplicationException(rollback = true)}. Al
     * cruzar la frontera del EJB el contenedor marca <b>esta</b> transacción para
     * rollback antes de entregárnosla, y atraparla no la desmarca: el bloqueante
     * se armaba bien pero el commit fallaba después con
     * {@code EJBTransactionRolledbackException} y el REST devolvía un 500 opaco.
     * </p>
     *
     * <p>
     * El DAO ejecuta exactamente la misma consulta y devuelve lista vacía, así que
     * el veredicto es el mismo sin condenar la transacción. Un fallo real de base
     * se registra y se responde {@code false}: con la base caída da igual, y si
     * fuera un problema puntual el bloqueante avisa en vez de dejar pasar un
     * documento sin plantilla.
     * </p>
     *
     * @param codigoAlterno : Código alterno de la plantilla
     * @param idEmpresa     : Id de la empresa contable
     * @return              : true si la plantilla existe
     */
    private boolean existeTipoAsiento(int codigoAlterno, Long idEmpresa) {
        try {
            List<com.saa.model.cnt.TipoAsiento> tipos =
                    tipoAsientoDaoService.selectByAlterno(codigoAlterno, idEmpresa);
            return tipos != null && !tipos.isEmpty();
        } catch (Throwable e) {
            System.err.println("⚠ existeTipoAsiento (alterno=" + codigoAlterno
                    + ", empresa=" + idEmpresa + "): " + e.getMessage());
            return false;
        }
    }

    // =========================================================
    // Bloqueantes comunes a NC, ND y Liquidación
    // =========================================================
    /**
     * Agrega los dos bloqueantes que comparten todos los documentos de compra:
     * el proveedor tiene que tener cuenta contable CxP, y —si la empresa lleva
     * contabilidad— tiene que existir la plantilla de asiento del tipo.
     *
     * <p>
     * Son los mismos que ya aplicaba {@code registrarFacturaCompra}; aquí se
     * extraen para que NC, ND y Liquidación no los escriban tres veces y no
     * puedan divergir entre sí.
     * </p>
     *
     * @param bloqueantes   : Lista donde se acumulan
     * @param titular       : Proveedor emisor del documento
     * @param idEmpresa     : Id de la empresa contable
     * @param codigoAlterno : Código alterno del TipoAsiento que usará este documento
     * @param etiquetaTipo  : Nombre del tipo para el mensaje ("Notas de Crédito de Compra")
     */
    private void agregarBloqueantesComunesCompra(List<Map<String, Object>> bloqueantes,
            Titular titular, Long idEmpresa, int codigoAlterno, String etiquetaTipo) {

        // Cuenta contable CxP del proveedor
        if (titular == null || !verificarCuentaContableProveedor(titular.getCodigo(), idEmpresa)) {
            Map<String, Object> b = new HashMap<>();
            b.put("tipo", "PROVEEDOR_SIN_CUENTA");
            b.put("detalle", "El proveedor '" + (titular != null ? com.saa.ejb.cxc.util.NombreTitular.de(titular) : "?")
                    + "' (RUC: " + (titular != null ? titular.getIdentificacion() : "?")
                    + ") no tiene cuenta contable CxP asignada."
                    + " Configúrela en Contabilidad → Cuentas por Titular.");
            bloqueantes.add(b);
        }

        // Plantilla de asiento del tipo. Solo cuando la empresa genera
        // contabilidad: si generaConta no es 1 no se va a emitir ningún asiento,
        // así que exigir la plantilla bloquearía documentos que hoy se registran
        // sin problema.
        if (!verificarGeneraConta(idEmpresa)) return;

        if (!existeTipoAsiento(codigoAlterno, idEmpresa))
            bloqueantes.add(bloqueanteTipoAsiento(codigoAlterno, etiquetaTipo));
    }

    private Map<String, Object> bloqueanteTipoAsiento(int codigoAlterno, String etiquetaTipo) {
        Map<String, Object> b = new HashMap<>();
        b.put("tipo", "TIPO_ASIENTO_NO_CONFIGURADO");
        b.put("detalle", "No existe el Tipo de Asiento con código alterno " + codigoAlterno
                + " para " + etiquetaTipo + ". Configúrelo en Contabilidad → Tipos de Asiento.");
        return b;
    }

    /**
     * Bloqueante de la factura de compra que una NC o una ND afecta: tiene que
     * existir, y tiene que ser una sola.
     *
     * <p>
     * <b>Por qué se resuelve por el DAO y no por
     * {@code AplicacionPagoCxpService.resolverFacturaCompraPorNumero}</b>, que es
     * el método que después usa la aplicación de pago: los dos leen exactamente
     * la misma consulta —{@code selectFacturaByNumero}, que compara el número sin
     * guiones, de modo que '001-001-000000123' y '001001000000123' son el mismo
     * documento—, así que no pueden discrepar. Lo que cambia es que el servicio
     * comunica el fallo con una {@code IncomeException}, y esa está anotada
     * {@code @ApplicationException(rollback = true)}: como corre en ESTA
     * transacción, atraparla la dejaría marcada para rollback y el retorno
     * estructurado se perdería junto con el proveedor recién autocreado. El
     * criterio de las tres condiciones es el mismo que aplica aquel método.
     * </p>
     *
     * @param bloqueantes      : Lista donde se acumulan
     * @param numDocModificado : Número de la factura afectada, tal como viene en el XML
     * @param titular          : Proveedor emisor
     * @param idEmpresa        : Id de la empresa contable
     * @param etiquetaDoc      : "nota de crédito" o "nota de débito", para el mensaje
     */
    private void agregarBloqueanteFacturaAfectada(List<Map<String, Object>> bloqueantes,
            String numDocModificado, Titular titular, Long idEmpresa, String etiquetaDoc) {

        String solucion = "Cargue primero la factura de compra afectada. El número se compara"
                + " sin guiones, así que '001-001-000000123' y '001001000000123' son"
                + " equivalentes.";

        if (numDocModificado == null || numDocModificado.trim().isEmpty()) {
            Map<String, Object> b = new HashMap<>();
            b.put("tipo", "FACTURA_COMPRA_NO_ENCONTRADA");
            b.put("detalle", "El XML de la " + etiquetaDoc + " no indica el número de la factura"
                    + " de compra que modifica (<numDocModificado> vacío), así que no hay"
                    + " forma de saber a qué documento afecta.");
            b.put("solucion", "Revise el XML con el proveedor: sin ese dato no se puede"
                    + " registrar el abono ni generar la contabilidad.");
            bloqueantes.add(b);
            System.out.println("⚠ BLOQUEANTE factura afectada: numDocModificado vacío");
            return;
        }

        Long idTitular = titular != null ? titular.getCodigo() : null;
        List<FacturaCompra> candidatas;
        try {
            candidatas = aplicacionPagoCxpDaoService
                    .selectFacturaByNumero(numDocModificado, idTitular, idEmpresa);
        } catch (Throwable e) {
            Map<String, Object> b = new HashMap<>();
            b.put("tipo", "FACTURA_COMPRA_NO_ENCONTRADA");
            b.put("mensaje", e.getMessage());
            b.put("detalle", "No se pudo buscar la factura de compra N° " + numDocModificado
                    + " que afecta esta " + etiquetaDoc + ": " + e.getMessage());
            b.put("solucion", solucion);
            bloqueantes.add(b);
            System.out.println("⚠ BLOQUEANTE factura afectada (error de consulta): " + e.getMessage());
            return;
        }

        if (candidatas == null || candidatas.isEmpty()) {
            Map<String, Object> b = new HashMap<>();
            b.put("tipo", "FACTURA_COMPRA_NO_ENCONTRADA");
            b.put("detalle", "No existe en el sistema la factura de compra N° " + numDocModificado
                    + " del proveedor '" + (titular != null ? com.saa.ejb.cxc.util.NombreTitular.de(titular) : "?")
                    + "', que es la que esta " + etiquetaDoc + " modifica.");
            b.put("solucion", solucion);
            bloqueantes.add(b);
            System.out.println("⚠ BLOQUEANTE factura afectada no encontrada: N° "
                    + numDocModificado + " titular=" + idTitular);
            return;
        }

        if (candidatas.size() > 1) {
            List<String> ids = new ArrayList<>();
            for (FacturaCompra fc : candidatas) ids.add(String.valueOf(fc.getId()));
            Map<String, Object> b = new HashMap<>();
            b.put("tipo", "FACTURA_COMPRA_NO_ENCONTRADA");
            b.put("detalle", "Existe más de una factura de compra con el número "
                    + numDocModificado + " para el mismo proveedor (ids " + ids + "),"
                    + " así que no se puede saber cuál modifica esta " + etiquetaDoc + ".");
            b.put("solucion", "Revise los documentos duplicados en Cuentas por Pagar y anule"
                    + " o corrija el que sobre.");
            b.put("facturas", ids);
            bloqueantes.add(b);
            System.out.println("⚠ BLOQUEANTE factura afectada duplicada: N° "
                    + numDocModificado + " ids=" + ids);
            return;
        }

        System.out.println("✓ Factura de compra afectada resuelta: id="
                + candidatas.get(0).getId() + " | buscado='" + numDocModificado + "'");
    }

    /**
     * Bloqueante de la factura de <b>venta</b> que una retención recibida abona:
     * tiene que existir, y tiene que ser una sola.
     *
     * <p>
     * Se resuelve con {@code AplicacionPagoCxcDaoService.selectFacturaByNumero},
     * que es la consulta que usa después la aplicación de pago del Paso 4 —
     * compara el número <b>sin guiones</b>, así que el SRI puede mandar
     * '001001000000784' y encontrar el '001-001-000000784' de {@code CBR.FCTR}—,
     * de modo que el bloqueante y el cobro no pueden discrepar.
     * </p>
     *
     * <p>
     * <b>No se llama a {@code AplicacionPagoCxcService.resolverFacturaPorNumero}</b>,
     * que sería el equivalente a nivel de servicio, y este es el motivo: comunica
     * el fallo con {@code IncomeException}, anotada
     * {@code @ApplicationException(rollback = true)}. Al cruzar la frontera del
     * EJB el contenedor marca <b>esta</b> transacción para rollback antes de
     * entregarnos la excepción, y atraparla no la desmarca: el método retornaría
     * su mapa de bloqueantes, el contenedor encontraría la marca al hacer commit
     * y el REST devolvería un 500 opaco en vez del 422 con {@code bloqueantes}.
     * Así estuvo desde el 2026-08-13 hasta el 2026-08-23. Ver §11 decisión 18.
     * </p>
     *
     * @param bloqueantes       : Lista donde se acumulan
     * @param numDocSustento    : Número de la factura de venta, tal como viene en el XML
     * @param numAutDocSustento : Autorización del sustento, solo para el mensaje
     * @param idEmpresa         : Id de la empresa contable
     * @param etiquetaLog       : "doc sustento" o "doc sustento V2", para la traza
     * @return                  : la {@code Factura} resuelta cuando hay exactamente una (ÍTEM 15,
     *                            2026-09-15, docs/logica-negocio/tsr/AUDITORIA-ESTADO-CUENTA-TITULAR.md
     *                            C2) — {@code null} si no se pudo resolver (número vacío, no existe,
     *                            más de una, o error de consulta), que es también cuando se agrega el
     *                            bloqueante. El llamador de V2 usa el titular de esta factura como
     *                            proveedor de la retención; el de V1 sigue ignorando el retorno.
     */
    private com.saa.model.cxc.Factura agregarBloqueanteFacturaVenta(List<Map<String, Object>> bloqueantes,
            String numDocSustento, String numAutDocSustento, Long idEmpresa, String etiquetaLog) {

        String numero = numDocSustento != null ? numDocSustento.trim() : "";
        String motivo;

        if (numero.isEmpty()) {
            motivo = "El documento no indica el número de la factura a la que afecta. "
                    + "No es posible registrar el cobro ni generar la contabilidad.";
        } else {
            List<com.saa.model.cxc.Factura> facturas;
            try {
                facturas = aplicacionPagoCxcDaoService.selectFacturaByNumero(numero, null, idEmpresa);
            } catch (Throwable ex) {
                facturas = null;
                System.err.println("⚠ Error consultando la factura de venta N° " + numero
                        + ": " + ex.getMessage());
            }

            if (facturas == null || facturas.isEmpty()) {
                motivo = "No existe en el sistema la factura de venta N° " + numero
                        + ". No se puede registrar el documento que la afecta.";
            } else if (facturas.size() > 1) {
                motivo = "Existe más de una factura de venta con el número " + numero
                        + ". Revise los documentos duplicados.";
            } else {
                System.out.println("✓ Documento sustento resuelto en CXC (" + etiquetaLog
                        + "): factura id=" + facturas.get(0).getId()
                        + " | numero=" + facturas.get(0).getNumero()
                        + " | buscado='" + numero + "'");
                return facturas.get(0);
            }
        }

        Map<String, Object> b = new HashMap<>();
        b.put("tipo", "FACTURA_VENTA_NO_ENCONTRADA");
        b.put("mensaje", motivo);
        b.put("detalle", "No se pudo resolver la factura de venta a la que afecta esta "
                + "retención. Número: '" + numero + "' | Autorización: '"
                + numAutDocSustento + "'. Emita o cargue primero la factura.");
        b.put("solucion", "Verifique que la factura de venta exista en CXC. El número se "
                + "compara sin guiones, así que '001001000000784' y '001-001-000000784' "
                + "son equivalentes.");
        bloqueantes.add(b);
        System.out.println("⚠ BLOQUEANTE " + etiquetaLog + ": " + motivo
                + " | Número: '" + numero + "' | Autorización: '" + numAutDocSustento + "'");
        return null;
    }

    /**
     * Arma el retorno estructurado que corta el registro sin grabar nada. Misma
     * forma que devuelve {@code registrarFacturaCompra}, que es la que el 422 de
     * {@code registrarBD} y el lote de la fase 3 ya saben leer.
     *
     * @param bloqueantes : Condiciones que impiden registrar
     * @param etiquetaDoc : "la nota de crédito", "la liquidación de compra", …
     * @return            : Mapa con pendienteClasificacion, bloqueantes y mensaje
     */
    private Map<String, Object> cortarPorBloqueantes(List<Map<String, Object>> bloqueantes,
            String etiquetaDoc) {
        System.out.println("⚠ Registro de " + etiquetaDoc + " detenido. Bloqueantes: " + bloqueantes);
        Map<String, Object> r = new HashMap<>();
        r.put("pendienteClasificacion", true);
        r.put("bloqueantes", bloqueantes);
        r.put("mensaje", "No se puede registrar " + etiquetaDoc + ". Hay " + bloqueantes.size()
                + " condición(es) bloqueante(s) que deben resolverse primero.");
        return r;
    }


    private Map<String, Object> registrarNotaCreditoCompra(DocumentoCxp doc, String xmlContent,
                                                            Long idEmpresa, Long idUsuario,
                                                            boolean esSeguro, Long idDocumentoSeguro)
            throws Throwable {
        Document xmlDoc = parsearXmlComprobante(xmlContent);
        Empresa empresa = em.find(Empresa.class, idEmpresa);
        Usuario usuario = em.find(Usuario.class, idUsuario);

        Titular titular = obtenerOAutoCrearProveedor(doc.getRucEmisor(), doc.getRazonSocialEmisor(), xmlDoc, idUsuario);

        String numDocModificado = getXmlValue(xmlDoc, "numDocModificado");

        // ══════════════════════════════════════════════════════════════════
        // PASO 2 — Validaciones bloqueantes (sin grabar nada si alguna falla)
        // Antes esto reventaba con una excepción y el frontend recibía un 500
        // con texto plano; dentro de un lote de 50 eso es ruido inservible.
        // Ver §9 defecto 3.
        // ══════════════════════════════════════════════════════════════════
        List<Map<String, Object>> bloqueantes = new ArrayList<>();
        agregarBloqueantesComunesCompra(bloqueantes, titular, idEmpresa,
                com.saa.rubros.TipoAsientos.NOTAS_CREDITO_COMPRA, "Notas de Crédito de Compra");
        agregarBloqueanteFacturaAfectada(bloqueantes, numDocModificado, titular, idEmpresa,
                "nota de crédito");

        if (!bloqueantes.isEmpty())
            return cortarPorBloqueantes(bloqueantes, "la nota de crédito");

        // ══════════════════════════════════════════════════════════════════
        // PASO 3 — Todas las condiciones OK → grabar en BD
        // ══════════════════════════════════════════════════════════════════
        String numeroAutorizacion = getXmlValueOuter(xmlContent, "numeroAutorizacion");
        if (numeroAutorizacion.isEmpty()) numeroAutorizacion = doc.getClaveAcceso();
        String fechaAutorizacionStr = getXmlValueOuter(xmlContent, "fechaAutorizacion");

        NotaCreditoCompra nc = new NotaCreditoCompra();
        nc.setEmpresa(empresa);
        nc.setTipoComprobante(getXmlValue(xmlDoc, "codDoc"));
        nc.setClave(doc.getClaveAcceso());
        nc.setNumero(doc.getSerieComprobante());
        nc.setNumEstablecimiento(getXmlValue(xmlDoc, "estab"));
        nc.setNumPtoEmision(getXmlValue(xmlDoc, "ptoEmi"));
        nc.setSecuencial(getXmlValue(xmlDoc, "secuencial"));
        nc.setAmbiente(parseLong(getXmlValue(xmlDoc, "ambiente")));
        nc.setFecha(fechaEmisionNotaCompra(xmlDoc, doc));
        nc.setFechaAutorizacion(parseFechaHora(fechaAutorizacionStr));
        nc.setAutorizacion(numeroAutorizacion);
        nc.setObservacion(getXmlValue(xmlDoc, "motivo"));
        nc.setTipoDocModificado(getXmlValue(xmlDoc, "codDocModificado"));
        nc.setNumDocModificado(numDocModificado);
        nc.setFechaEmisionDM(parseFechaHora(getXmlValue(xmlDoc, "fechaEmisionDocSustento")));
        nc.setSubtotal(parseDouble(getXmlValue(xmlDoc, "totalSinImpuestos")));
        // El total de la NC es <valorModificacion>; <importeTotal> es de la
        // factura y no existe en el esquema de nota de credito del SRI.
        String totalNcStr = getXmlValue(xmlDoc, "valorModificacion");
        if (totalNcStr.isEmpty()) totalNcStr = getXmlValue(xmlDoc, "importeTotal");
        nc.setTotal(parseDouble(totalNcStr));
        // IVA de la cabecera: es el que se contabiliza (ver leerIvaCabecera)
        Double[] ivaCabNc = leerIvaCabecera(xmlDoc, "totalImpuesto");
        if (ivaCabNc != null) {
            nc.setvIVA(ivaCabNc[0]);
            nc.setpIVA(ivaCabNc[1]);
        }
        nc.setTitular(titular);
        nc.setUsuario(usuario);
        nc.setEstado(Long.valueOf(Estado.ACTIVO));
        nc.setEstadoEmision(2L);

        // D4 (API-DOCUMENTOS-SEGUROS-CXP.md): la NC de seguros se marca y se APLICA igual que
        // hoy -- la marca solo informa a crédito que falta liberarla.
        if (esSeguro) {
            nc.setEstadoSeguro(Long.valueOf(com.saa.rubros.EstadoSeguroDocumentoCxp.BLOQUEADO));
            nc.setIdDocumentoSeguro(idDocumentoSeguro);
        }

        // La factura de compra afectada ya se verificó en el PASO 2 como
        // bloqueante FACTURA_COMPRA_NO_ENCONTRADA, con la misma consulta que usa
        // después la aplicación de pago. Si llegamos aquí, existe y es una sola.

        nc = notaCreditoCompraDaoService.save(nc, null);

        // ── Reparto de bases por tarifa (ATS ítem 36) ─────────────────────────
        // DetalleNotaCreditoCompra NO tiene columna codigoIVASRI (verificado: a
        // diferencia de DetalleFacturaCompra, esta entidad nunca la tuvo), asi
        // que se lee codigoPorcentaje del mismo <impuesto> por linea que ya se
        // consulta abajo para tarifa/valor -mismo bloque XML, un campo mas- solo
        // para decidir el reparto; no se persiste (no hay donde). Antes del
        // bloque de terceros: esta entidad no tiene ese mecanismo, no aplica.
        BasesPorTarifa bases = new BasesPorTarifa("Nota de credito de compra");

        NodeList detallesXml = xmlDoc.getElementsByTagName("detalle");
        for (int i = 0; i < detallesXml.getLength(); i++) {
            Element el = (Element) detallesXml.item(i);
            Long porcIVA = null; double valIVA = 0.0; Long codigoIVASRINc = null;
            double precioTotalNc = parseDouble(getElementValue(el, "precioTotalSinImpuesto"));
            NodeList impDet = el.getElementsByTagName("impuesto");
            if (impDet.getLength() > 0) {
                Element impEl = (Element) impDet.item(0);
                codigoIVASRINc = parseLong(getElementValue(impEl, "codigoPorcentaje"));
                porcIVA = parseLong(getElementValue(impEl, "tarifa"));
                valIVA  = parseDouble(getElementValue(impEl, "valor"));
            }
            bases.acumular(i, codigoIVASRINc, precioTotalNc);
            DetalleNotaCreditoCompra d = new DetalleNotaCreditoCompra();
            d.setNotaCredito(nc);
            d.setDescripcion(getElementValue(el, "descripcion"));
            d.setCantidad(parseDouble(getElementValue(el, "cantidad")));
            d.setValor(parseDouble(getElementValue(el, "precioUnitario")));
            d.setSubTotal(precioTotalNc);
            d.setDescuento(parseDouble(getElementValue(el, "descuento")));
            d.setBaseImponible(precioTotalNc);
            d.setPorcentajeIVA(porcIVA);
            d.setValorIVA(valIVA);
            d.setTotal(precioTotalNc + valIVA);
            d.setEstado(Long.valueOf(Estado.ACTIVO));
            detalleNotaCreditoCompraDaoService.save(d, null);
        }

        if (bases.hayBase()) {
            nc.setSubcero(nvlDouble(nc.getSubcero()) + bases.base0());
            nc.setSubnoobj(nvlDouble(nc.getSubnoobj()) + bases.noObjeto());
            nc.setSubexent(nvlDouble(nc.getSubexent()) + bases.exenta());
            nc.setSubtotal5(nvlDouble(nc.getSubtotal5()) + bases.base5());
            nc.setSubtotal8(nvlDouble(nc.getSubtotal8()) + bases.base8());
            nc = notaCreditoCompraDaoService.save(nc, nc.getId());
        }

        PathNotaCreditoCompra path = new PathNotaCreditoCompra();
        path.setNotaCredito(nc);
        path.setPath(doc.getPathXml());
        path.setAlterno(1L);
        pathNotaCreditoCompraDaoService.save(path, null);

        // ── codSustento (ATS, Tabla 5) extendido a NTCC (2026-08-28) ──────────
        // No bloquea el registro si falla -mismo criterio que FacturaCompra-.
        boolean sustentoPendienteNc = false;
        try {
            sustentoPendienteNc = sustentoTributarioService.resolverSiFaltaNotaCredito(nc) == null;
        } catch (Throwable e) {
            System.out.println("ATENCION: fallo la resolucion de codSustento de la nota de credito "
                    + nc.getId() + ": " + e.getMessage());
            sustentoPendienteNc = true;
        }

        Map<String, Object> r = new HashMap<>();
        r.put("idDocumentoBD", nc.getId());
        r.put("tipoTablaDestino", "NOTA_CREDITO_COMPRA");
        r.put("mensaje", "NotaCreditoCompra registrada con id=" + nc.getId());
        anotarAvisoSustento(r, com.saa.ejb.cxp.service.SustentoTributarioService.NOTA_CREDITO, nc.getId());
        if (sustentoPendienteNc) {
            r.put("sustentoTributarioPendiente", true);
            r.put("advertenciaSustentoTributario", "La nota de credito " + nc.getId() + " quedo sin"
                    + " codSustento (Tabla 5 del ATS) resuelto. Corrijalo con PUT"
                    + " /rest/ntcc/sustento/" + nc.getId() + " antes de generar el ATS.");
        }
        return r;
    }

    private Map<String, Object> registrarNotaDebitoCompra(DocumentoCxp doc, String xmlContent,
                                                           Long idEmpresa, Long idUsuario,
                                                           boolean esSeguro, Long idDocumentoSeguro)
            throws Throwable {
        Document xmlDoc = parsearXmlComprobante(xmlContent);
        Empresa empresa = em.find(Empresa.class, idEmpresa);
        Usuario usuario = em.find(Usuario.class, idUsuario);

        Titular titular = obtenerOAutoCrearProveedor(doc.getRucEmisor(), doc.getRazonSocialEmisor(), xmlDoc, idUsuario);

        String numDocModificado = getXmlValue(xmlDoc, "numDocModificado");

        // ══════════════════════════════════════════════════════════════════
        // PASO 2 — Validaciones bloqueantes (sin grabar nada si alguna falla)
        // Ver §9 defecto 3: antes esto reventaba con un 500 de texto plano.
        // ══════════════════════════════════════════════════════════════════
        List<Map<String, Object>> bloqueantes = new ArrayList<>();
        agregarBloqueantesComunesCompra(bloqueantes, titular, idEmpresa,
                com.saa.rubros.TipoAsientos.NOTAS_DEBITO_COMPRA, "Notas de Débito de Compra");
        agregarBloqueanteFacturaAfectada(bloqueantes, numDocModificado, titular, idEmpresa,
                "nota de débito");

        if (!bloqueantes.isEmpty())
            return cortarPorBloqueantes(bloqueantes, "la nota de débito");

        // ══════════════════════════════════════════════════════════════════
        // PASO 3 — Todas las condiciones OK → grabar en BD
        // ══════════════════════════════════════════════════════════════════
        String numeroAutorizacion = getXmlValueOuter(xmlContent, "numeroAutorizacion");
        if (numeroAutorizacion.isEmpty()) numeroAutorizacion = doc.getClaveAcceso();
        String fechaAutorizacionStr = getXmlValueOuter(xmlContent, "fechaAutorizacion");

        NotaDebitoCompra nd = new NotaDebitoCompra();
        nd.setEmpresa(empresa);
        nd.setTipoComprobante(getXmlValue(xmlDoc, "codDoc"));
        nd.setClave(doc.getClaveAcceso());
        nd.setNumero(doc.getSerieComprobante());
        nd.setNumEstablecimiento(getXmlValue(xmlDoc, "estab"));
        nd.setNumPtoEmision(getXmlValue(xmlDoc, "ptoEmi"));
        nd.setSecuencial(getXmlValue(xmlDoc, "secuencial"));
        nd.setAmbiente(parseLong(getXmlValue(xmlDoc, "ambiente")));
        nd.setFecha(fechaEmisionNotaCompra(xmlDoc, doc));
        nd.setFechaAutorizacion(parseFechaHora(fechaAutorizacionStr));
        nd.setAutorizacion(numeroAutorizacion);
        nd.setObservacion(getXmlValue(xmlDoc, "motivo"));
        nd.setTipoDocModificado(getXmlValue(xmlDoc, "codDocModificado"));
        nd.setNumDocModificado(numDocModificado);
        nd.setFechaEmisionDM(parseFechaHora(getXmlValue(xmlDoc, "fechaEmisionDocSustento")));
        nd.setSubtotal(parseDouble(getXmlValue(xmlDoc, "totalSinImpuestos")));
        // El total de la ND es <valorTotal>; <importeTotal> es de la factura y
        // no existe en el esquema de nota de debito del SRI.
        String totalNdStr = getXmlValue(xmlDoc, "valorTotal");
        if (totalNdStr.isEmpty()) totalNdStr = getXmlValue(xmlDoc, "importeTotal");
        nd.setTotal(parseDouble(totalNdStr));
        // IVA de la cabecera: la ND lo declara en <impuestos><impuesto> y sus
        // <motivo> vienen sin impuesto, asi que es la unica fuente del IVA.
        Double[] ivaCabNd = leerIvaCabecera(xmlDoc, "impuesto");
        if (ivaCabNd != null) {
            nd.setvIVA(ivaCabNd[0]);
            nd.setpIVA(ivaCabNd[1]);
        }
        nd.setTitular(titular);
        nd.setUsuario(usuario);
        nd.setEstado(Long.valueOf(Estado.ACTIVO));
        nd.setEstadoEmision(2L);

        // D3 (API-DOCUMENTOS-SEGUROS-CXP.md): la ND de seguros se contabiliza igual, pero el
        // salto de la aplicación a la factura (no debe subir su saldo) vive en
        // registrarAplicacionPagoCxp, que lee estadoSeguro de esta misma fila.
        if (esSeguro) {
            nd.setEstadoSeguro(Long.valueOf(com.saa.rubros.EstadoSeguroDocumentoCxp.BLOQUEADO));
            nd.setIdDocumentoSeguro(idDocumentoSeguro);
        }

        // La factura de compra afectada ya se verificó en el PASO 2 como
        // bloqueante FACTURA_COMPRA_NO_ENCONTRADA.

        nd = notaDebitoCompraDaoService.save(nd, null);

        NodeList motivos = xmlDoc.getElementsByTagName("motivo");
        for (int i = 0; i < motivos.getLength(); i++) {
            Element el = (Element) motivos.item(i);
            DetalleNotaDebitoCompra d = new DetalleNotaDebitoCompra();
            d.setNotaDebito(nd);
            d.setDescripcion(getElementValue(el, "razon"));
            double val = parseDouble(getElementValue(el, "valor"));
            d.setValor(val);
            d.setSubTotal(val);
            d.setTotal(val);
            d.setEstado(Long.valueOf(Estado.ACTIVO));
            detalleNotaDebitoCompraDaoService.save(d, null);
        }

        // ── Reparto de bases por tarifa (ATS ítem 36) ─────────────────────────
        // La ND no tiene <impuesto> por linea (ver javadoc de repartirBasesCabecera):
        // se reparte desde el bloque de impuestos de cabecera, el mismo que ya
        // usa leerIvaCabecera para el IVA total de arriba.
        BasesPorTarifa bases = new BasesPorTarifa("Nota de debito de compra");
        repartirBasesCabecera(xmlDoc, "impuesto", bases);
        if (bases.hayBase()) {
            nd.setSubcero(nvlDouble(nd.getSubcero()) + bases.base0());
            nd.setSubnoobj(nvlDouble(nd.getSubnoobj()) + bases.noObjeto());
            nd.setSubexent(nvlDouble(nd.getSubexent()) + bases.exenta());
            nd.setSubtotal5(nvlDouble(nd.getSubtotal5()) + bases.base5());
            nd.setSubtotal8(nvlDouble(nd.getSubtotal8()) + bases.base8());
            nd = notaDebitoCompraDaoService.save(nd, nd.getId());
        }

        PathNotaDebitoCompra path = new PathNotaDebitoCompra();
        path.setNotaDebito(nd);
        path.setPath(doc.getPathXml());
        path.setAlterno(1L);
        pathNotaDebitoCompraDaoService.save(path, null);

        // ── codSustento (ATS, Tabla 5) extendido a NTDC (2026-08-28) ──────────
        // Sin excepcion por grupo -DetalleNotaDebitoCompra no tiene columna de
        // producto-, siempre regla base del IVA. No bloquea el registro si falla.
        boolean sustentoPendienteNd = false;
        try {
            sustentoPendienteNd = sustentoTributarioService.resolverSiFaltaNotaDebito(nd) == null;
        } catch (Throwable e) {
            System.out.println("ATENCION: fallo la resolucion de codSustento de la nota de debito "
                    + nd.getId() + ": " + e.getMessage());
            sustentoPendienteNd = true;
        }

        Map<String, Object> r = new HashMap<>();
        r.put("idDocumentoBD", nd.getId());
        r.put("tipoTablaDestino", "NOTA_DEBITO_COMPRA");
        r.put("mensaje", "NotaDebitoCompra registrada con id=" + nd.getId());
        anotarAvisoSustento(r, com.saa.ejb.cxp.service.SustentoTributarioService.NOTA_DEBITO, nd.getId());
        if (sustentoPendienteNd) {
            r.put("sustentoTributarioPendiente", true);
            r.put("advertenciaSustentoTributario", "La nota de debito " + nd.getId() + " quedo sin"
                    + " codSustento (Tabla 5 del ATS) resuelto. Corrijalo con PUT"
                    + " /rest/ntdc/sustento/" + nd.getId() + " antes de generar el ATS.");
        }
        return r;
    }

    private Map<String, Object> registrarLiquidacionCompraCompra(DocumentoCxp doc, String xmlContent,
                                                                  Long idEmpresa, Long idUsuario) throws Throwable {
        Document xmlDoc = parsearXmlComprobante(xmlContent);
        Empresa empresa = em.find(Empresa.class, idEmpresa);
        Usuario usuario = em.find(Usuario.class, idUsuario);

        Titular titular = obtenerOAutoCrearProveedor(doc.getRucEmisor(), doc.getRazonSocialEmisor(), xmlDoc, idUsuario);

        // ══════════════════════════════════════════════════════════════════
        // PASO 2 — Validaciones bloqueantes (sin grabar nada si alguna falla)
        // Ver §9 defecto 3. La liquidación no modifica ningún documento previo,
        // así que solo lleva los dos bloqueantes comunes.
        // ══════════════════════════════════════════════════════════════════
        List<Map<String, Object>> bloqueantes = new ArrayList<>();
        agregarBloqueantesComunesCompra(bloqueantes, titular, idEmpresa,
                com.saa.rubros.TipoAsientos.LIQUIDACIONES_COMPRA_RECIBIDAS,
                "Liquidaciones de Compra recibidas");

        if (!bloqueantes.isEmpty())
            return cortarPorBloqueantes(bloqueantes, "la liquidación de compra");

        // ══════════════════════════════════════════════════════════════════
        // PASO 3 — Todas las condiciones OK → grabar en BD
        // ══════════════════════════════════════════════════════════════════
        String numeroAutorizacion = getXmlValueOuter(xmlContent, "numeroAutorizacion");
        if (numeroAutorizacion.isEmpty()) numeroAutorizacion = doc.getClaveAcceso();
        String fechaAutorizacionStr = getXmlValueOuter(xmlContent, "fechaAutorizacion");

        LiquidacionCompraCompra lq = new LiquidacionCompraCompra();
        lq.setEmpresa(empresa);
        lq.setTipoComprobante(getXmlValue(xmlDoc, "codDoc"));
        lq.setClave(doc.getClaveAcceso());
        lq.setNumero(doc.getSerieComprobante());
        lq.setNumEstablecimiento(getXmlValue(xmlDoc, "estab"));
        lq.setNumPtoEmision(getXmlValue(xmlDoc, "ptoEmi"));
        lq.setSecuencial(getXmlValue(xmlDoc, "secuencial"));
        lq.setAmbiente(parseLong(getXmlValue(xmlDoc, "ambiente")));
        lq.setFecha(parseFechaHora(getXmlValue(xmlDoc, "fechaEmision")));
        lq.setFechaAutorizacion(parseFechaHora(fechaAutorizacionStr));
        lq.setAutorizacion(numeroAutorizacion);
        lq.setSubtotal(parseDouble(getXmlValue(xmlDoc, "totalSinImpuestos")));
        lq.setTotal(parseDouble(getXmlValue(xmlDoc, "importeTotal")));
        // IVA de la cabecera: es el que se contabiliza (ver leerIvaCabecera)
        Double[] ivaCabLq = leerIvaCabecera(xmlDoc, "totalImpuesto");
        if (ivaCabLq != null) {
            lq.setvIVA(ivaCabLq[0]);
            lq.setpIVA(ivaCabLq[1]);
        }
        lq.setTitular(titular);
        lq.setUsuario(usuario);
        lq.setEstado(Long.valueOf(Estado.ACTIVO));
        lq.setEstadoEmision(2L);
        lq = liquidacionCompraCompraDaoService.save(lq, null);

        // ── Reparto de bases por tarifa (ATS ítem 36) ─────────────────────────
        // Mismo caso que NotaCreditoCompra: DetalleLiquidacionCompraCompra no
        // tiene columna codigoIVASRI, se lee codigoPorcentaje del <impuesto> por
        // linea solo para decidir el reparto, sin persistirlo.
        BasesPorTarifa bases = new BasesPorTarifa("Liquidacion de compra");

        NodeList detallesXml = xmlDoc.getElementsByTagName("detalle");
        for (int i = 0; i < detallesXml.getLength(); i++) {
            Element el = (Element) detallesXml.item(i);
            Long porcIVA = null; double valIVA = 0.0; Long codigoIVASRILq = null;
            double precioTotalLq = parseDouble(getElementValue(el, "precioTotalSinImpuesto"));
            NodeList impDet = el.getElementsByTagName("impuesto");
            if (impDet.getLength() > 0) {
                Element impEl = (Element) impDet.item(0);
                codigoIVASRILq = parseLong(getElementValue(impEl, "codigoPorcentaje"));
                porcIVA = parseLong(getElementValue(impEl, "tarifa"));
                valIVA  = parseDouble(getElementValue(impEl, "valor"));
            }
            bases.acumular(i, codigoIVASRILq, precioTotalLq);
            DetalleLiquidacionCompraCompra d = new DetalleLiquidacionCompraCompra();
            d.setLiquidacion(lq);
            d.setDescripcion(getElementValue(el, "descripcion"));
            d.setCantidad(parseDouble(getElementValue(el, "cantidad")));
            d.setValor(parseDouble(getElementValue(el, "precioUnitario")));
            d.setSubTotal(precioTotalLq);
            d.setPorcentajeIVA(porcIVA);
            d.setValorIVA(valIVA);
            d.setTotal(precioTotalLq + valIVA);
            d.setEstado(Long.valueOf(Estado.ACTIVO));
            detalleLiquidacionCompraCompraDaoService.save(d, null);
        }

        if (bases.hayBase()) {
            lq.setSubcero(nvlDouble(lq.getSubcero()) + bases.base0());
            lq.setSubnoobj(nvlDouble(lq.getSubnoobj()) + bases.noObjeto());
            lq.setSubexent(nvlDouble(lq.getSubexent()) + bases.exenta());
            lq.setSubtotal5(nvlDouble(lq.getSubtotal5()) + bases.base5());
            lq.setSubtotal8(nvlDouble(lq.getSubtotal8()) + bases.base8());
            lq = liquidacionCompraCompraDaoService.save(lq, lq.getId());
        }

        PathLiquidacionCompraCompra path = new PathLiquidacionCompraCompra();
        path.setLiquidacion(lq);
        path.setPath(doc.getPathXml());
        path.setAlterno(1L);
        pathLiquidacionCompraCompraDaoService.save(path, null);

        // ── codSustento (ATS, Tabla 5) extendido a LQCC (2026-08-28) ──────────
        // Las lineas de esta carga automatica no traen producto (el XML del SRI no lo
        // declara), asi que la excepcion por grupo no aplica aqui y siempre resuelve por
        // la regla base del IVA -consistente, no es un error-. No bloquea el registro.
        boolean sustentoPendienteLq = false;
        try {
            sustentoPendienteLq = sustentoTributarioService.resolverSiFaltaLiquidacion(lq) == null;
        } catch (Throwable e) {
            System.out.println("ATENCION: fallo la resolucion de codSustento de la liquidacion "
                    + lq.getId() + ": " + e.getMessage());
            sustentoPendienteLq = true;
        }

        Map<String, Object> r = new HashMap<>();
        r.put("idDocumentoBD", lq.getId());
        r.put("tipoTablaDestino", "LIQUIDACION_COMPRA_COMPRA");
        r.put("mensaje", "LiquidacionCompraCompra registrada con id=" + lq.getId());
        anotarAvisoSustento(r, com.saa.ejb.cxp.service.SustentoTributarioService.LIQUIDACION, lq.getId());
        if (sustentoPendienteLq) {
            r.put("sustentoTributarioPendiente", true);
            r.put("advertenciaSustentoTributario", "La liquidacion " + lq.getId() + " quedo sin"
                    + " codSustento (Tabla 5 del ATS) resuelto. Corrijalo con PUT"
                    + " /rest/lqcc/sustento/" + lq.getId() + " antes de generar el ATS.");
        }
        return r;
    }

    private Map<String, Object> registrarRetencionCompra(DocumentoCxp doc, String xmlContent,
                                                         Long idEmpresa, Long idUsuario) throws Throwable {
        Document xmlDoc = parsearXmlComprobante(xmlContent);
        Empresa empresa = em.find(Empresa.class, idEmpresa);
        Usuario usuario = em.find(Usuario.class, idUsuario);

        // ══════════════════════════════════════════════════════════════════
        // PASO 1 — Obtener cliente y leer nodos del XML para validación
        // ══════════════════════════════════════════════════════════════════
        Titular cliente = obtenerOAutoCrearCliente(doc.getRucEmisor(), doc.getRazonSocialEmisor(), xmlDoc, idUsuario);

        NodeList retenciones = obtenerDetallesRetencion(xmlDoc);

        // Datos del documento sustento (para validación cruzada con CXC)
        String numAutDocSustento = getXmlValue(xmlDoc, "numAutDocSustento");
        String numDocSustento    = getXmlValue(xmlDoc, "numDocSustento");

        // ══════════════════════════════════════════════════════════════════
        // PASO 2 — Validaciones bloqueantes (sin grabar nada si alguna falla)
        // ══════════════════════════════════════════════════════════════════
        List<Map<String, Object>> bloqueantes = new ArrayList<>();

        // 2a. Cuenta contable CxC del cliente (el emisor de una retención
        //     recibida es un CLIENTE, no un proveedor — ver
        //     docs/logica-negocio/cxp/PLAN-RETENCION-RECIBIDA-ES-DE-CLIENTE.md)
        boolean titularTieneCuenta = verificarCuentaContableCliente(cliente.getCodigo(), idEmpresa);
        if (!titularTieneCuenta) {
            Map<String, Object> b = new HashMap<>();
            b.put("tipo", "CLIENTE_SIN_CUENTA");
            b.put("detalle", "El cliente '" + cliente.getNombre() + "' (RUC: " + cliente.getIdentificacion()
                    + ") no tiene cuenta contable CxC asignada. Configúrela en Contabilidad → Cuentas por Titular.");
            bloqueantes.add(b);
        }

        // 2b. Tipo de asiento para Retenciones de Compra configurado en BD.
        //     Solo cuando la empresa genera contabilidad: con generaConta = 0 no se
        //     va a emitir ningún asiento, así que exigir la plantilla impediría
        //     registrar el documento por una razón que no aplica. Misma guarda que
        //     usan la factura de compra y agregarBloqueantesComunesCompra.
        if (verificarGeneraConta(idEmpresa)
                && !existeTipoAsiento(com.saa.rubros.TipoAsientos.RETENCIONES_RECIBIDAS, idEmpresa)) {
            bloqueantes.add(bloqueanteTipoAsiento(
                    com.saa.rubros.TipoAsientos.RETENCIONES_RECIBIDAS, "Retenciones de Compra"));
        }

        // 2c. Cada código de retención del XML debe tener cuenta en TSRI (PGS)
        //     codigo=1 (Renta) → lsri.tabla='608' | codigo=2 (IVA) → lsri.tabla='20'
        List<String> codigosSinCuenta = new ArrayList<>();
        for (int i = 0; i < retenciones.getLength(); i++) {
            Element el = (Element) retenciones.item(i);
            String codImpuesto  = getElementValue(el, "codigo");
            String codRetencion = getElementValue(el, "codigoRetencion");
            String lsriTabla = "1".equals(codImpuesto) ? "608" : ("2".equals(codImpuesto) ? "20" : null);
            if (lsriTabla == null) {
                codigosSinCuenta.add("Tipo de impuesto desconocido: codigo=" + codImpuesto
                        + " (codigoRetencion=" + codRetencion + ")");
                continue;
            }
            try {
                List<?> cuentas = em.createQuery(
                        "SELECT t.planCuenta FROM TsriCompra t "
                        + "WHERE t.lsri.tabla = :lsri AND t.codigo = :cod "
                        + "AND t.estado = 1 AND t.planCuenta IS NOT NULL")
                        .setParameter("lsri", lsriTabla)
                        .setParameter("cod", codRetencion)
                        .setMaxResults(1).getResultList();
                if (cuentas.isEmpty() || cuentas.get(0) == null) {
                    codigosSinCuenta.add("codigoRetencion=" + codRetencion
                            + " (tipo=" + codImpuesto + ", lsri=" + lsriTabla + ")");
                }
            } catch (Exception ex) {
                codigosSinCuenta.add("codigoRetencion=" + codRetencion
                        + " (error al consultar TSRI: " + ex.getMessage() + ")");
            }
        }
        if (!codigosSinCuenta.isEmpty()) {
            Map<String, Object> b = new HashMap<>();
            b.put("tipo", "CODIGOS_RETENCION_SIN_CUENTA");
            b.put("detalle", "Los siguientes códigos de retención no tienen cuenta contable en TSRI: "
                    + codigosSinCuenta
                    + ". Configúrelos en Compras → Tipos SRI.");
            b.put("codigos", codigosSinCuenta);
            bloqueantes.add(b);
        }

        // 2d. BLOQUEANTE: la retención abona una factura de VENTA (CXC), que debe
        //     existir. Se resuelve con la misma consulta que usa después la
        //     aplicación de pago, pero por el DAO: ver agregarBloqueanteFacturaVenta
        //     y §11 decisión 18 — el resolutor de servicio lanza IncomeException y
        //     atraparla dejaba la transacción condenada.
        if (!numDocSustento.isEmpty() || !numAutDocSustento.isEmpty()) {
            agregarBloqueanteFacturaVenta(bloqueantes, numDocSustento, numAutDocSustento,
                    idEmpresa, "doc sustento");
        }

        // Si hay bloqueantes → cortar sin grabar nada
        if (!bloqueantes.isEmpty()) {
            System.out.println("⚠ Registro de RetencionCompra detenido. Bloqueantes: " + bloqueantes);
            Map<String, Object> r = new HashMap<>();
            r.put("pendienteClasificacion", true);
            r.put("bloqueantes", bloqueantes);
            r.put("mensaje", "No se puede registrar la retención. Hay " + bloqueantes.size()
                    + " condición(es) bloqueante(s) que deben resolverse primero.");
            return r;
        }

        // ══════════════════════════════════════════════════════════════════
        // PASO 3 — Todas las condiciones OK → grabar en BD
        // ══════════════════════════════════════════════════════════════════
        String numeroAutorizacion = getXmlValueOuter(xmlContent, "numeroAutorizacion");
        if (numeroAutorizacion.isEmpty()) numeroAutorizacion = doc.getClaveAcceso();
        String fechaAutorizacionStr = getXmlValueOuter(xmlContent, "fechaAutorizacion");

        double totalRetenido = calculaTotalRetenido(retenciones, doc);

        RetencionCompra rc = new RetencionCompra();
        rc.setEmpresa(empresa);
        rc.setTipoComprobante(getXmlValue(xmlDoc, "codDoc"));
        rc.setClave(doc.getClaveAcceso());
        rc.setNumero(doc.getSerieComprobante());
        rc.setNumEstablecimiento(getXmlValue(xmlDoc, "estab"));
        rc.setNumPtoEmision(getXmlValue(xmlDoc, "ptoEmi"));
        rc.setSecuencial(getXmlValue(xmlDoc, "secuencial"));
        rc.setAmbiente(parseLong(getXmlValue(xmlDoc, "ambiente")));
        rc.setFecha(parseFechaHora(getXmlValue(xmlDoc, "fechaEmision")));
        rc.setFechaAutorizacion(parseFechaHora(fechaAutorizacionStr));
        rc.setAutorizacion(numeroAutorizacion);
        rc.setPeriodoFiscal(getXmlValue(xmlDoc, "periodoFiscal"));
        rc.setTotal(totalRetenido);
        rc.setProveedor(cliente);
        rc.setUsuario(usuario);
        rc.setEstado(Long.valueOf(Estado.ACTIVO));
        rc.setEstadoEmision(2L);
        rc = retencionCompraDaoService.save(rc, null);

        for (int i = 0; i < retenciones.getLength(); i++) {
            Element el = (Element) retenciones.item(i);
            DetalleRetencionCompra d = new DetalleRetencionCompra();
            d.setRetencion(rc);
            d.setCodImpuesto(getElementValue(el, "codigo"));
            d.setCodRetencion(getElementValue(el, "codigoRetencion"));
            d.setBaseImponible(parseDouble(getElementValue(el, "baseImponible")));
            d.setPorcentajeReten(parseDouble(getElementValue(el, "porcentajeRetener")));
            d.setValorReten(parseDouble(getElementValue(el, "valorRetenido")));
            // Documento sustento: es lo que permite localizar despues la factura
            // de venta a la que esta retencion abona. Sin esto el detalle queda
            // huerfano y no se puede registrar el cobro.
            d.setTipoDocReten(getValorDocSustento(el, xmlDoc, "codDocSustento"));
            d.setNumDocReten(getValorDocSustento(el, xmlDoc, "numDocSustento"));
            d.setFechaEmiDoc(parseFecha(getValorDocSustento(el, xmlDoc, "fechaEmisionDocSustento")));
            d.setEstado(Long.valueOf(Estado.ACTIVO));
            detalleRetencionCompraDaoService.save(d, null);
        }

        PathRetencionCompra path = new PathRetencionCompra();
        path.setRetencion(rc);
        path.setPath(doc.getPathXml());
        path.setAlterno(1L);
        pathRetencionCompraDaoService.save(path, null);

        Map<String, Object> r = new HashMap<>();
        r.put("idDocumentoBD", rc.getId());
        r.put("tipoTablaDestino", "RETENCION_COMPRA");
        r.put("mensaje", "RetencionCompra registrada con id=" + rc.getId());
        return r;
    }

    /**
     * @param sinFactura S29: retención recibida que NO afecta a ninguna factura de venta (p. ej. renta que el banco retiene sobre los
     *                   intereses de una inversión). No se exige CxC del cliente, no se busca la factura sustento ni se valida el
     *                   multidocumento; queda marcada en RCV2.SINFACTURA para el asiento, la aplicación de pago, el ATS y la anulación.
     */
    private Map<String, Object> registrarRetencionCompraV2(DocumentoCxp doc, String xmlContent,
                                                           Long idEmpresa, Long idUsuario, boolean sinFactura) throws Throwable {
        Document xmlDoc = parsearXmlComprobante(xmlContent);
        Empresa empresa = em.find(Empresa.class, idEmpresa);
        Usuario usuario = em.find(Usuario.class, idUsuario);

        // ══════════════════════════════════════════════════════════════════
        // PASO 1 — Obtener cliente y leer nodos del XML para validación
        // ══════════════════════════════════════════════════════════════════
        Titular cliente = obtenerOAutoCrearCliente(doc.getRucEmisor(), doc.getRazonSocialEmisor(), xmlDoc, idUsuario);

        NodeList retenciones = obtenerDetallesRetencion(xmlDoc);

        // Datos del documento sustento (para validación cruzada con CXC)
        String numAutDocSustento = getXmlValue(xmlDoc, "numAutDocSustento");
        String numDocSustento    = getXmlValue(xmlDoc, "numDocSustento");

        // ══════════════════════════════════════════════════════════════════
        // PASO 2 — Validaciones bloqueantes (sin grabar nada si alguna falla)
        // ══════════════════════════════════════════════════════════════════
        List<Map<String, Object>> bloqueantes = new ArrayList<>();

        // 2a. Cuenta contable CxC del cliente (el emisor de una retención
        //     recibida es un CLIENTE, no un proveedor — ver
        //     docs/logica-negocio/cxp/PLAN-RETENCION-RECIBIDA-ES-DE-CLIENTE.md)
        // S29: sin factura de venta no hay CxC del cliente: el HABER va a la línea de plantilla de rendimientos financieros.
        boolean titularTieneCuenta = sinFactura || verificarCuentaContableCliente(cliente.getCodigo(), idEmpresa);
        if (!titularTieneCuenta) {
            Map<String, Object> b = new HashMap<>();
            b.put("tipo", "CLIENTE_SIN_CUENTA");
            b.put("detalle", "El cliente '" + cliente.getNombre() + "' (RUC: " + cliente.getIdentificacion()
                    + ") no tiene cuenta contable CxC asignada. Configúrela en Contabilidad → Cuentas por Titular.");
            bloqueantes.add(b);
        }

        // 2b. Tipo de asiento para Retenciones de Compra V2 configurado en BD.
        //     Solo si la empresa genera contabilidad — ver la nota equivalente en
        //     registrarRetencionCompra.
        if (verificarGeneraConta(idEmpresa)
                && !existeTipoAsiento(com.saa.rubros.TipoAsientos.RETENCIONES_RECIBIDAS_V2, idEmpresa)) {
            bloqueantes.add(bloqueanteTipoAsiento(
                    com.saa.rubros.TipoAsientos.RETENCIONES_RECIBIDAS_V2,
                    "Retenciones de Compra V2"));
        }

        // 2b'. S29: la línea de plantilla del HABER (rendimientos financieros) debe existir antes de registrar, no al contabilizar.
        if (sinFactura && verificarGeneraConta(idEmpresa)) {
            String faltaLinea = asientoContableService.mensajeCuentaRendimientosSinFactura(idEmpresa);
            if (faltaLinea != null) {
                Map<String, Object> b = new HashMap<>();
                b.put("tipo", "PLANTILLA_RENDIMIENTOS_SIN_LINEA");
                b.put("detalle", "No se puede registrar la retención sin factura: " + faltaLinea);
                bloqueantes.add(b);
            }
        }

        // 2c. Cada código de retención del XML debe tener cuenta en TSRI
        List<String> codigosSinCuenta = new ArrayList<>();
        for (int i = 0; i < retenciones.getLength(); i++) {
            Element el = (Element) retenciones.item(i);
            String codImpuesto  = getElementValue(el, "codigo");
            String codRetencion = getElementValue(el, "codigoRetencion");
            String lsriTabla = "1".equals(codImpuesto) ? "608" : ("2".equals(codImpuesto) ? "20" : null);
            if (lsriTabla == null) {
                codigosSinCuenta.add("Tipo de impuesto desconocido: codigo=" + codImpuesto
                        + " (codigoRetencion=" + codRetencion + ")");
                continue;
            }
            try {
                List<?> cuentas = em.createQuery(
                        "SELECT t.planCuenta FROM TsriCompra t "
                        + "WHERE t.lsri.tabla = :lsri AND t.codigo = :cod "
                        + "AND t.estado = 1 AND t.planCuenta IS NOT NULL")
                        .setParameter("lsri", lsriTabla)
                        .setParameter("cod", codRetencion)
                        .setMaxResults(1).getResultList();
                if (cuentas.isEmpty() || cuentas.get(0) == null) {
                    codigosSinCuenta.add("codigoRetencion=" + codRetencion
                            + " (tipo=" + codImpuesto + ", lsri=" + lsriTabla + ")");
                }
            } catch (Exception ex) {
                codigosSinCuenta.add("codigoRetencion=" + codRetencion
                        + " (error al consultar TSRI: " + ex.getMessage() + ")");
            }
        }
        if (!codigosSinCuenta.isEmpty()) {
            Map<String, Object> b = new HashMap<>();
            b.put("tipo", "CODIGOS_RETENCION_SIN_CUENTA");
            b.put("detalle", "Los siguientes códigos de retención no tienen cuenta contable en TSRI: "
                    + codigosSinCuenta
                    + ". Configúrelos en Compras → Tipos SRI.");
            b.put("codigos", codigosSinCuenta);
            bloqueantes.add(b);
        }

        // 2d. BLOQUEANTE: la retención abona una factura de VENTA (CXC), así que
        //     esa factura debe existir antes de registrar la retención.
        //     Se resuelve con el MISMO método que usará la aplicación de pago del
        //     Paso 4 (AplicacionPagoCxcService.resolverFacturaPorNumero →
        //     selectFacturaByNumero), que compara el número SIN GUIONES: el SRI
        //     manda '001001000000784' y en CBR.FCTR está como
        //     '001-001-000000784'. Antes se comparaba el número tal cual con un
        //     COUNT propio, así que la validación fallaba aunque la factura
        //     existiera. Reutilizar el resolutor garantiza que el bloqueante y la
        //     aplicación de pago nunca discrepen.
        //     Solo se valida si la empresa genera contabilidad: con generaConta=0
        //     no hay asiento ni aplicación de pago, y la factura no hace falta.
        //
        // ÍTEM 15 (2026-09-15, docs/logica-negocio/tsr/AUDITORIA-ESTADO-CUENTA-TITULAR.md C2):
        // si este paso resuelve la factura, se guarda para usar su titular como proveedor de la
        // retención más abajo (PASO 3) -- antes se usaba siempre `cliente` (buscarTitularPorRuc,
        // primero por RUC, sin orden), que puede ser un titular distinto al de la factura si hay
        // duplicados o la factura quedó emitida a cédula y la retención llega con RUC.
        com.saa.model.cxc.Factura facturaSustento = null;
        // S29: sin factura de venta no hay factura que buscar ni multidocumento que bloquear.
        if (!sinFactura && verificarGeneraConta(idEmpresa)) {
            // Números de documento sustento presentes en el XML. Se comparan tal
            // cual (sin normalizar) porque así los distingue el Paso 4, que lee
            // 'select distinct d.numDocReten' de los detalles ya grabados.
            java.util.LinkedHashSet<String> numerosSustento = new java.util.LinkedHashSet<>();
            for (int i = 0; i < retenciones.getLength(); i++) {
                String num = getValorDocSustento((Element) retenciones.item(i), xmlDoc, "numDocSustento");
                if (num != null && !num.trim().isEmpty()) numerosSustento.add(num.trim());
            }
            if (numerosSustento.isEmpty() && !numDocSustento.isEmpty()) {
                numerosSustento.add(numDocSustento.trim());
            }

            if (numerosSustento.size() > 1) {
                Map<String, Object> b = new HashMap<>();
                b.put("tipo", "RETENCION_MULTIDOCUMENTO");
                b.put("mensaje", "La retención afecta a " + numerosSustento.size()
                        + " documentos sustento distintos " + numerosSustento
                        + ". El registro automático del cobro solo está soportado para "
                        + "retenciones de un solo documento sustento.");
                b.put("solucion", "Registre la retención manualmente o divídala por documento.");
                b.put("numeros", new ArrayList<>(numerosSustento));
                bloqueantes.add(b);
                System.out.println("⚠ BLOQUEANTE doc sustento V2 (multidocumento): " + numerosSustento);
            } else {
                String numSustento = numerosSustento.isEmpty() ? "" : numerosSustento.iterator().next();
                facturaSustento = agregarBloqueanteFacturaVenta(bloqueantes, numSustento, numAutDocSustento,
                        idEmpresa, "doc sustento V2");
            }
        }

        // Si hay bloqueantes → cortar sin grabar nada
        if (!bloqueantes.isEmpty()) {
            System.out.println("⚠ Registro de RetencionCompraV2 detenido. Bloqueantes: " + bloqueantes);
            Map<String, Object> r = new HashMap<>();
            r.put("pendienteClasificacion", true);
            r.put("bloqueantes", bloqueantes);
            r.put("mensaje", "No se puede registrar la retención V2. Hay " + bloqueantes.size()
                    + " condición(es) bloqueante(s) que deben resolverse primero.");
            return r;
        }

        // ══════════════════════════════════════════════════════════════════
        // PASO 3 — Todas las condiciones OK → grabar en BD
        // ══════════════════════════════════════════════════════════════════
        String numeroAutorizacion = getXmlValueOuter(xmlContent, "numeroAutorizacion");
        if (numeroAutorizacion.isEmpty()) numeroAutorizacion = doc.getClaveAcceso();
        String fechaAutorizacionStr = getXmlValueOuter(xmlContent, "fechaAutorizacion");

        double totalRetenido = calculaTotalRetenido(retenciones, doc);

        RetencionCompraV2 rc = new RetencionCompraV2();
        rc.setEmpresa(empresa);
        rc.setTipoComprobante(getXmlValue(xmlDoc, "codDoc"));
        rc.setClave(doc.getClaveAcceso());
        rc.setNumero(doc.getSerieComprobante());
        rc.setNumEstablecimiento(getXmlValue(xmlDoc, "estab"));
        rc.setNumPtoEmision(getXmlValue(xmlDoc, "ptoEmi"));
        rc.setSecuencial(getXmlValue(xmlDoc, "secuencial"));
        rc.setAmbiente(parseLong(getXmlValue(xmlDoc, "ambiente")));
        rc.setFecha(parseFechaHora(getXmlValue(xmlDoc, "fechaEmision")));
        rc.setFechaAutorizacion(parseFechaHora(fechaAutorizacionStr));
        rc.setAutorizacion(numeroAutorizacion);
        rc.setPeriodoFiscal(getXmlValue(xmlDoc, "periodoFiscal"));
        rc.setTotal(totalRetenido);
        rc.setSinFactura(sinFactura ? 1L : 0L);

        // ÍTEM 15 (2026-09-15, AUDITORIA-ESTADO-CUENTA-TITULAR.md C2): si el PASO 2d resolvió la
        // factura sustento, la retención queda en el titular de ESA factura, no en el que dio
        // buscarTitularPorRuc -- que puede ser otro registro (duplicado, o la factura emitida a
        // cédula mientras la retención llega con RUC). No se crea titular nuevo ni se toca
        // buscarTitularPorRuc; si la factura no se resolvió (generaConta=0, sin doc sustento, o
        // más de un documento sustento) se deja el comportamiento de siempre.
        Titular proveedorRetencion = cliente;
        if (facturaSustento != null && facturaSustento.getTitular() != null) {
            Titular titularFactura = facturaSustento.getTitular();
            proveedorRetencion = titularFactura;
            if (cliente != null && cliente.getCodigo() != null && titularFactura.getCodigo() != null
                    && !titularFactura.getCodigo().equals(cliente.getCodigo())) {
                System.out.println("⚠ RetencionCompraV2: el titular de buscarTitularPorRuc (id="
                        + cliente.getCodigo() + ") difiere del titular de la factura sustento (id="
                        + titularFactura.getCodigo() + " | factura=" + facturaSustento.getId()
                        + "); se usa el de la factura.");
            }
        } else {
            System.out.println("ℹ RetencionCompraV2: no se resolvió la factura sustento en el PASO 2d "
                    + "(generaConta=0, sin documento sustento, o múltiples documentos); proveedor = "
                    + "titular de buscarTitularPorRuc (id=" + (cliente != null ? cliente.getCodigo() : null) + ").");
        }
        rc.setProveedor(proveedorRetencion);
        rc.setUsuario(usuario);
        rc.setEstado(Long.valueOf(Estado.ACTIVO));
        rc.setEstadoEmision(2L);
        rc = retencionCompraV2DaoService.save(rc, null);

        // BE-5 (2026-09-21): el TXT del SRI trae valorSinImpuestos, iva e importeTotal en 0.00 para un
        // comprobante de retención, y así lo grabó la carga en DocumentoCxp -- la bandeja y Consulta de
        // Documentos mostraban Subtotal/IVA/Total en cero. El único número con sentido es lo retenido:
        // va a importeTotal (el llamador guarda `doc` justo después de registrar). valorSinImpuestos e
        // iva se quedan en 0: una retención no tiene subtotal ni IVA, y ponerlo ahí sería mentir en otra
        // casilla. Ningún lector se rompe: la comparación contra el TXT (detectarDiferencias y la
        // validación del XML) se salta las retenciones a propósito, así que una recarga no lo pisa.
        doc.setImporteTotal(totalRetenido);

        // Grabar detalles de retención V2
        for (int i = 0; i < retenciones.getLength(); i++) {
            Element el = (Element) retenciones.item(i);
            com.saa.model.cxp.DetalleRetencionCompraV2 d = new com.saa.model.cxp.DetalleRetencionCompraV2();
            d.setRetencionCompraV2(rc);
            d.setCodImpuesto(getElementValue(el, "codigo"));
            d.setCodRetencion(getElementValue(el, "codigoRetencion"));
            d.setBaseImponible(parseDouble(getElementValue(el, "baseImponible")));
            d.setPorcentajeReten(parseDouble(getElementValue(el, "porcentajeRetener")));
            d.setValorReten(parseDouble(getElementValue(el, "valorRetenido")));
            // Documento sustento: en el esquema v2 vive en el <docSustento> que
            // envuelve a cada <retencion>, no dentro del propio detalle.
            d.setTipoDocReten(getValorDocSustento(el, xmlDoc, "codDocSustento"));
            d.setNumDocReten(getValorDocSustento(el, xmlDoc, "numDocSustento"));
            d.setFechaEmiDoc(parseFecha(getValorDocSustento(el, xmlDoc, "fechaEmisionDocSustento")));
            d.setEstado(Long.valueOf(Estado.ACTIVO));
            em.persist(d);
        }

        // TODO: Pendiente crear entidad PathRetencionCompraV2 para guardar el path.
        // Por ahora no se persiste path para evitar FK nula.

        Map<String, Object> r = new HashMap<>();
        r.put("idDocumentoBD", rc.getId());
        r.put("tipoTablaDestino", "RETENCION_COMPRA_V2");
        r.put("mensaje", "RetencionCompraV2 registrada con id=" + rc.getId());
        return r;
    }

    // =========================================================
    // Reversión de registros en tablas destino
    // =========================================================
    /**
     * Indica si el documento ya tiene una fila viva en su tabla destino.
     *
     * <p>
     * No basta con mirar {@code idDocumentoBD}: al revertir se borra la fila
     * pero el campo se conserva apuntando a un id muerto (ver
     * {@link #revertirRegistrosBD}), asi que hay que preguntar por la fila.
     * </p>
     *
     * @param doc : Documento de la bandeja
     * @return    : true si la fila destino todavia existe
     */
    private boolean registroBDVigente(DocumentoCxp doc) {
        String tipo  = doc.getTipoTablaDestino();
        Long idDocBD = doc.getIdDocumentoBD();
        if (tipo == null || idDocBD == null) return false;

        String entidad;
        switch (tipo) {
            case "FACTURA_COMPRA":            entidad = "FacturaCompra";           break;
            case "NOTA_CREDITO_COMPRA":       entidad = "NotaCreditoCompra";       break;
            case "NOTA_DEBITO_COMPRA":        entidad = "NotaDebitoCompra";        break;
            case "LIQUIDACION_COMPRA_COMPRA": entidad = "LiquidacionCompraCompra"; break;
            case "RETENCION_COMPRA":          entidad = "RetencionCompra";         break;
            case "RETENCION_COMPRA_V2":       entidad = "RetencionCompraV2";       break;
            default: return false;
        }
        try {
            long existe = ((Number) em.createQuery(
                    "select count(e) from " + entidad + " e where e.id = :id")
                    .setParameter("id", idDocBD).getSingleResult()).longValue();
            return existe > 0;
        } catch (Throwable e) {
            System.out.println("Error verificando registro vigente " + entidad + " id=" + idDocBD
                    + ": " + e.getMessage());
            return false;
        }
    }

    private void revertirRegistrosBD(DocumentoCxp doc, String usuario) throws Throwable {
        String tipo = doc.getTipoTablaDestino();
        Long idDocBD = doc.getIdDocumentoBD();
        if (tipo == null || idDocBD == null) return;

        System.out.println("Revirtiendo tipo=" + tipo + " idDoc=" + idDocBD);

        // ── Filas que sobreviven y apuntan al documento ────────────────────────
        // Va ANTES de cualquier escritura: lo que no se puede borrar se dice con un mensaje y no con un ORA-02292.
        validarSinHistorialQueImpideBorrar(tipo, idDocBD);

        // ── Eliminar las aplicaciones de pago que generó este documento ────────
        // Se hace ANTES de borrar el documento para no chocar con las FK. El
        // servicio marca la aplicación como reversada (para que el trigger
        // recalcule el estado de pago de la factura) y luego la borra.
        if ("NOTA_CREDITO_COMPRA".equals(tipo)) {
            aplicacionPagoCxpService.eliminarAplicacionesDeDocumento("NOTA_CREDITO", idDocBD, usuario);
        } else if ("NOTA_DEBITO_COMPRA".equals(tipo)) {
            aplicacionPagoCxpService.eliminarAplicacionesDeDocumento("NOTA_DEBITO", idDocBD, usuario);
        } else if ("RETENCION_COMPRA".equals(tipo)) {
            aplicacionPagoCxcService.eliminarAplicacionesDeDocumento("RETENCION", idDocBD, usuario);
        } else if ("RETENCION_COMPRA_V2".equals(tipo)) {
            if (!esRetencionSinFactura(tipo, idDocBD)) { // S29: sin factura no hay aplicación que eliminar
                aplicacionPagoCxcService.eliminarAplicacionesDeDocumento("RETENCION_V2", idDocBD, usuario);
            }
        } else if ("FACTURA_COMPRA".equals(tipo)) {
            // No se puede borrar una factura que ya tiene pagos o abonos aplicados.
            java.util.List<com.saa.model.cxp.AplicacionPagoCxp> aplicaciones =
                    aplicacionPagoCxpService.consultarPorFactura(idDocBD, true);
            if (aplicaciones != null && !aplicaciones.isEmpty()) {
                throw new com.saa.basico.util.IncomeException("La factura de compra tiene " + aplicaciones.size()
                        + " pago(s) o abono(s) aplicados. Reverse primero esos pagos "
                        + "(retenciones, notas, anticipos o transferencias) antes de revertir "
                        + "el documento.");
            }

            // Las reversadas siguen en PGS.APLP apuntando a la factura (son historial, pueden tener su asiento de
            // reverso): no se borran, así que la factura tampoco se puede borrar. Aquí ya no queda ninguna activa.
            java.util.List<com.saa.model.cxp.AplicacionPagoCxp> reversadas =
                    aplicacionPagoCxpService.consultarPorFactura(idDocBD, false);
            if (reversadas != null && !reversadas.isEmpty()) {
                throw errorAplicacionesReversadas("la factura de compra",
                        reversadas.stream().map(a -> a.getTipoDocPago()).collect(java.util.stream.Collectors.toList()));
            }

            // ── Las dos FK que faltaban, y que se tratan distinto a propósito ──────
            //
            // Este bloque nació de un ORA-02292 en producción (2026-08-31): la guarda de arriba
            // cubre PGS.APLP pero no PGS.PGTR, así que el DELETE de la factura chocaba con la FK
            // de un pago programado. Al barrer las siete entidades que referencian FacturaCompra
            // aparecieron DOS sin cubrir, no una — PGNG habría fallado en el intento siguiente.
            //
            // Reciben tratamiento distinto porque su propio modelo lo dice:
            //  · PagoProgramado declara su FK EXCLUYENTE con egreso y anticipo, así que ponerla
            //    en null lo dejaría sin ninguna de las tres y rompería su invariante → se bloquea.
            //  · PagoNegociacion declara la suya OPCIONAL ("se relaciona si el proveedor ya emitió
            //    la factura") → se desvincula y el pago vuelve a ser un anticipo sin factura, que
            //    es un estado válido para él.

            @SuppressWarnings("unchecked")
            java.util.List<com.saa.model.cxp.PagoProgramado> pagos = em.createQuery(
                    "select p from PagoProgramado p where p.facturaCompra.id = :id")
                    .setParameter("id", idDocBD).getResultList();
            if (pagos != null && !pagos.isEmpty()) {
                StringBuilder ids = new StringBuilder();
                for (com.saa.model.cxp.PagoProgramado p : pagos) {
                    if (ids.length() > 0) ids.append(", ");
                    ids.append(p.getId()).append(" (estado ").append(p.getEstado()).append(")");
                }
                // Anular un pago NO borra su fila: queda en ANULADO(5) y la FK sigue apuntando.
                // Por eso el mensaje distingue las dos salidas reales en vez de pedir "reverse
                // el pago", que es lo que el usuario ya hizo cuando llega hasta acá.
                throw new com.saa.basico.util.IncomeException(
                        "No se puede revertir: la factura tiene " + pagos.size() + " pago(s) programado(s) "
                        + "asociado(s) [" + ids + "]. Anular un pago no borra su registro, así que la "
                        + "factura no se puede eliminar. " + SALIDAS_SIN_REVERSION);
            }

            int desvinculados = em.createQuery(
                    "update PagoNegociacion p set p.facturaCompra = null where p.facturaCompra.id = :id")
                    .setParameter("id", idDocBD).executeUpdate();
            if (desvinculados > 0) {
                System.out.println("Desvinculados " + desvinculados + " pago(s) de negociación de la factura "
                        + idDocBD + " (la relación es opcional; el pago sobrevive como anticipo sin factura).");
            }
        }

        // ── Anular asiento contable vinculado ──────────────────────────────────
        anularAsientoDeDocumento(tipo, idDocBD, usuario, "Reversión del documento cargado " + doc.getId());

        switch (tipo) {
            case "FACTURA_COMPRA":
                // Borrar reembolsos ANTES del detalle y la cabecera (FK FK_RMBF_FACTURA)
                em.createQuery("delete from ReembolsoFacturaCompra r where r.factura.id = :id")
                        .setParameter("id", idDocBD).executeUpdate();
                em.createQuery("delete from DetalleFacturaCompra d where d.factura.id = :id").setParameter("id", idDocBD).executeUpdate();
                em.createQuery("delete from FormaPagoFacturaCompra f where f.factura.id = :id").setParameter("id", idDocBD).executeUpdate();
                em.createQuery("delete from PathFacturaCompra p where p.factura.id = :id").setParameter("id", idDocBD).executeUpdate();
                em.createQuery("delete from FacturaCompra f where f.id = :id").setParameter("id", idDocBD).executeUpdate();
                break;
            case "NOTA_CREDITO_COMPRA":
                em.createQuery("delete from DetalleNotaCreditoCompra d where d.notaCredito.id = :id").setParameter("id", idDocBD).executeUpdate();
                em.createQuery("delete from PathNotaCreditoCompra p where p.notaCredito.id = :id").setParameter("id", idDocBD).executeUpdate();
                em.createQuery("delete from NotaCreditoCompra n where n.id = :id").setParameter("id", idDocBD).executeUpdate();
                break;
            case "NOTA_DEBITO_COMPRA":
                em.createQuery("delete from DetalleNotaDebitoCompra d where d.notaDebito.id = :id").setParameter("id", idDocBD).executeUpdate();
                em.createQuery("delete from PathNotaDebitoCompra p where p.notaDebito.id = :id").setParameter("id", idDocBD).executeUpdate();
                em.createQuery("delete from NotaDebitoCompra n where n.id = :id").setParameter("id", idDocBD).executeUpdate();
                break;
            case "LIQUIDACION_COMPRA_COMPRA":
                em.createQuery("delete from DetalleLiquidacionCompraCompra d where d.liquidacion.id = :id").setParameter("id", idDocBD).executeUpdate();
                em.createQuery("delete from PathLiquidacionCompraCompra p where p.liquidacion.id = :id").setParameter("id", idDocBD).executeUpdate();
                em.createQuery("delete from LiquidacionCompraCompra l where l.id = :id").setParameter("id", idDocBD).executeUpdate();
                break;
            case "RETENCION_COMPRA":
                em.createQuery("delete from DetalleRetencionCompra d where d.retencion.id = :id").setParameter("id", idDocBD).executeUpdate();
                em.createQuery("delete from PathRetencionCompra p where p.retencion.id = :id").setParameter("id", idDocBD).executeUpdate();
                em.createQuery("delete from RetencionCompra r where r.id = :id").setParameter("id", idDocBD).executeUpdate();
                break;
            case "RETENCION_COMPRA_V2":
                // El detalle se borra primero por la FK DRC2.RETENCIONV2 -> RCV2.ID.
                // (No hay PathRetencionCompraV2: la ruta del XML queda en DocumentoCxp.)
                em.createQuery("delete from DetalleRetencionCompraV2 d where d.retencionCompraV2.id = :id").setParameter("id", idDocBD).executeUpdate();
                em.createQuery("delete from RetencionCompraV2 r where r.id = :id").setParameter("id", idDocBD).executeUpdate();
                break;
            default:
                throw new Exception("Tipo de tabla destino no reconocido para reversión: " + tipo);
        }
    }

    /** Qué hacer cuando un documento ya no se puede eliminar porque algo sigue apuntando a él. */
    private static final String SALIDAS_SIN_REVERSION = "Según lo que necesite hacer: para dejar el documento anulado "
            + "use la ANULACIÓN del documento; para rehacer el asiento con las cuentas corregidas use ANULAR "
            + "CONTABILIDAD y luego RECONTABILIZAR. La reversión sólo aplica a documentos sin movimiento.";

    /**
     * Rechaza la reversión cuando quedan filas que la reversión no borra y que apuntan al documento. La factura de
     * compra tiene sus propias guardas en {@link #revertirRegistrosBD}. En notas y retenciones las aplicaciones
     * ACTIVAS sí las elimina la reversión; las demás quedan.
     */
    private void validarSinHistorialQueImpideBorrar(String tipo, Long idDocBD) throws Throwable {
        switch (tipo) {
            case "NOTA_CREDITO_COMPRA": {
                rechazarSiHayReversadas("la nota de crédito", "AplicacionPagoCxp", "notaCredito", idDocBD);
                long lineas = ((Number) em.createQuery(
                        "select count(d) from DetalleDevolucionAnticipo d where d.notaCredito.id = :id")
                        .setParameter("id", idDocBD).getSingleResult()).longValue();
                if (lineas > 0) {
                    throw new com.saa.basico.util.IncomeException("No se puede revertir: la nota de crédito consta en "
                            + lineas + " línea(s) de devolución de anticipos, así que no se puede eliminar. "
                            + SALIDAS_SIN_REVERSION);
                }
                break;
            }
            case "NOTA_DEBITO_COMPRA":
                rechazarSiHayReversadas("la nota de débito", "AplicacionPagoCxp", "notaDebito", idDocBD);
                break;
            case "RETENCION_COMPRA":
                rechazarSiHayReversadas("la retención", "AplicacionPagoCxc", "retencion", idDocBD);
                break;
            case "RETENCION_COMPRA_V2":
                rechazarSiHayReversadas("la retención", "AplicacionPagoCxc", "retencionV2", idDocBD);
                break;
            case "LIQUIDACION_COMPRA_COMPRA": {
                // La reversión no elimina aplicaciones de una liquidación: cualquiera, activa o no, bloquea.
                java.util.List<com.saa.model.cxp.AplicacionPagoCxp> aplicaciones =
                        aplicacionPagoCxpService.consultarPorLiquidacion(idDocBD, true);
                if (aplicaciones != null && !aplicaciones.isEmpty()) {
                    throw new com.saa.basico.util.IncomeException("La liquidación de compra tiene " + aplicaciones.size()
                            + " pago(s) o abono(s) aplicados. Reverse primero esos pagos antes de revertir el documento.");
                }
                aplicaciones = aplicacionPagoCxpService.consultarPorLiquidacion(idDocBD, false);
                if (aplicaciones != null && !aplicaciones.isEmpty()) {
                    throw errorAplicacionesReversadas("la liquidación de compra",
                            aplicaciones.stream().map(a -> a.getTipoDocPago()).collect(java.util.stream.Collectors.toList()));
                }
                long pagos = ((Number) em.createQuery(
                        "select count(p) from PagoProgramado p where p.liquidacionCompra.id = :id")
                        .setParameter("id", idDocBD).getSingleResult()).longValue();
                if (pagos > 0) {
                    throw new com.saa.basico.util.IncomeException("No se puede revertir: la liquidación de compra tiene "
                            + pagos + " pago(s) programado(s) asociado(s). Anular un pago no borra su registro, así que "
                            + "la liquidación no se puede eliminar. " + SALIDAS_SIN_REVERSION);
                }
                break;
            }
            default:
                break;
        }
    }

    private void rechazarSiHayReversadas(String documento, String entidad, String campo, Long idDocBD) throws Throwable {
        java.util.List<?> tipos = em.createQuery("select a.tipoDocPago from " + entidad + " a where a." + campo
                + ".id = :id and (a.estado is null or a.estado <> " + com.saa.rubros.EstadoAplicacionPago.ACTIVO + ")")
                .setParameter("id", idDocBD).getResultList();
        if (tipos != null && !tipos.isEmpty()) {
            throw errorAplicacionesReversadas(documento,
                    tipos.stream().map(t -> (Long) t).collect(java.util.stream.Collectors.toList()));
        }
    }

    /** Mensaje con cuántas aplicaciones reversadas hay y de qué tipo (rubro TipoDocPagoAplicacion). */
    private com.saa.basico.util.IncomeException errorAplicacionesReversadas(String documento, java.util.List<Long> tipos) {
        java.util.Map<String, Integer> porTipo = new java.util.LinkedHashMap<>();
        for (Long tipo : tipos) {
            porTipo.merge(nombreTipoAplicacion(tipo), 1, Integer::sum);
        }
        String detalle = porTipo.entrySet().stream().map(e -> e.getValue() + " de " + e.getKey())
                .collect(java.util.stream.Collectors.joining(", "));
        return new com.saa.basico.util.IncomeException("No se puede revertir: " + documento + " tiene " + tipos.size()
                + " aplicación(es) reversada(s) (" + detalle + "). Reversar una aplicación no borra su registro, así que "
                + documento + " no se puede eliminar. " + SALIDAS_SIN_REVERSION);
    }

    private static String nombreTipoAplicacion(Long tipo) {
        switch (tipo != null ? tipo.intValue() : 0) {
            case com.saa.rubros.TipoDocPagoAplicacion.COBRO_DIRECTO: return "pago o cobro directo";
            case com.saa.rubros.TipoDocPagoAplicacion.NOTA_CREDITO:  return "nota de crédito";
            case com.saa.rubros.TipoDocPagoAplicacion.RETENCION:     return "retención";
            case com.saa.rubros.TipoDocPagoAplicacion.ANTICIPO:      return "anticipo";
            case com.saa.rubros.TipoDocPagoAplicacion.NOTA_DEBITO:   return "nota de débito";
            case com.saa.rubros.TipoDocPagoAplicacion.CAJA_CHICA:    return "caja chica";
            default:                                                 return "tipo no identificado";
        }
    }

    /**
     * Anula el asiento contable vinculado al documento CXP cambiando su estado a ANULADO (2).
     * Si el documento no tiene asiento vinculado, o ese asiento ya está anulado o reversado, no hace nada.
     * Deja quién, cuándo y por qué (ASNTUSAN, ASNTFCAN, ASNTMTAN).
     */
    private void anularAsientoDeDocumento(String tipo, Long idDocBD, String usuario, String motivo) throws Throwable {
        // U-5b: sin try/catch: si el asiento falla, falla el proceso entero (nada queda sin asiento).
        com.saa.model.cnt.Asiento asiento = null;
        switch (tipo) {
            case "FACTURA_COMPRA": {
                FacturaCompra fc = em.find(FacturaCompra.class, idDocBD);
                if (fc != null) asiento = fc.getAsiento();
                break;
            }
            case "NOTA_CREDITO_COMPRA": {
                com.saa.model.cxp.NotaCreditoCompra nc = em.find(com.saa.model.cxp.NotaCreditoCompra.class, idDocBD);
                if (nc != null) asiento = nc.getAsiento();
                break;
            }
            case "NOTA_DEBITO_COMPRA": {
                com.saa.model.cxp.NotaDebitoCompra nd = em.find(com.saa.model.cxp.NotaDebitoCompra.class, idDocBD);
                if (nd != null) asiento = nd.getAsiento();
                break;
            }
            case "LIQUIDACION_COMPRA_COMPRA": {
                com.saa.model.cxp.LiquidacionCompraCompra lq = em.find(com.saa.model.cxp.LiquidacionCompraCompra.class, idDocBD);
                if (lq != null) asiento = lq.getAsiento();
                break;
            }
            case "RETENCION_COMPRA": {
                com.saa.model.cxp.RetencionCompra rc = em.find(com.saa.model.cxp.RetencionCompra.class, idDocBD);
                if (rc != null) asiento = rc.getAsiento();
                break;
            }
            case "RETENCION_COMPRA_V2": {
                com.saa.model.cxp.RetencionCompraV2 rc = em.find(com.saa.model.cxp.RetencionCompraV2.class, idDocBD);
                if (rc != null) asiento = rc.getAsiento();
                break;
            }
        }
        if (asiento != null && (Long.valueOf(com.saa.rubros.EstadoAsiento.ANULADO).equals(asiento.getEstado())
                || Long.valueOf(com.saa.rubros.EstadoAsiento.REVERSADO).equals(asiento.getEstado()))) {
            // En período cerrado anulaAsientoDeDocumento reversa: repetirlo generaría un segundo reverso.
            System.out.println("ℹ Asiento " + asiento.getNumeroAlterno() + " ya estaba anulado o reversado, no se toca.");
        } else if (asiento != null) {
            asiento.setEstado((long) com.saa.rubros.EstadoAsiento.ANULADO);
            asiento.setUsuarioAnulacion(usuario); // U-5b: la anulación queda a nombre de quien revierte (validado), sin relleno
            asiento.setFechaAnulacion(LocalDateTime.now());
            String motivoFinal = motivo.trim();
            asiento.setMotivoAnulacion(motivoFinal.length() > 1000 ? motivoFinal.substring(0, 1000) : motivoFinal);
            asientoService.anulaAsientoDeDocumento(asiento); // C17: período cerrado -> reverso en período abierto
            System.out.println("✓ Asiento " + asiento.getNumeroAlterno() + " anulado por reversión del documento " + tipo + " id=" + idDocBD);
        } else {
            System.out.println("ℹ Documento " + tipo + " id=" + idDocBD + " no tiene asiento vinculado, nada que anular.");
        }
    }

    // =========================================================
    // Métodos utilitarios privados
    // =========================================================

    private String obtenerRucReceptor(Long idEmpresa) {
        try {
            @SuppressWarnings("unchecked")
            List<Facturador> lista = em.createQuery(
                    "select f from Facturador f where f.empresa.codigo = :idEmpresa and f.estado = 1")
                    .setParameter("idEmpresa", idEmpresa).setMaxResults(1).getResultList();
            return lista.isEmpty() ? null : lista.get(0).getNumDoc();
        } catch (Exception e) { return null; }
    }

    private Long obtenerEmpresaPorReceptor(String rucReceptor) {
        try {
            @SuppressWarnings("unchecked")
            List<Long> lista = em.createQuery(
                    "select f.empresa.codigo from Facturador f where f.numDoc = :ruc and f.estado = 1")
                    .setParameter("ruc", rucReceptor).setMaxResults(1).getResultList();
            return lista.isEmpty() ? null : lista.get(0);
        } catch (Exception e) { return null; }
    }

    private DocumentoCxp buscarDocumentoPorClaveAcceso(String claveAcceso) {
        try {
            @SuppressWarnings("unchecked")
            List<DocumentoCxp> lista = em.createQuery(
                    "select d from DocumentoCxp d where d.claveAcceso = :clave")
                    .setParameter("clave", claveAcceso).setMaxResults(1).getResultList();
            return lista.isEmpty() ? null : lista.get(0);
        } catch (Exception e) { return null; }
    }

    /**
     * Resuelve el período contable para una fecha de emisión dada.
     * Busca en CNT.PRDO el período cuyo mes y año coinciden con la fecha de emisión
     * y que pertenezca a la empresa indicada.
     * Retorna null si no encuentra un período.
     */
    private Periodo resolverPeriodoPorFecha(LocalDateTime fechaEmision, Long idEmpresa) {
        if (fechaEmision == null || idEmpresa == null) return null;
        try {
            @SuppressWarnings("unchecked")
            List<Periodo> lista = em.createNamedQuery("PeriodoByEmpresaMesAnio")
                    .setParameter("idEmpresa", idEmpresa)
                    .setParameter("mes", (long) fechaEmision.getMonthValue())
                    .setParameter("anio", (long) fechaEmision.getYear())
                    .setMaxResults(1).getResultList();
            return lista.isEmpty() ? null : lista.get(0);
        } catch (Exception e) {
            System.out.println("WARN resolverPeriodoPorFecha: " + e.getMessage());
            return null;
        }
    }

    /**
     * Detecta documentos del mismo período que estaban activos (no REVERTIDOS) en
     * cargas anteriores y NO aparecen en la carga actual (clavesEnEstaCarga).
     * Los marca como NOVEDAD con motivo "DESAPARECIDO_EN_CARGA".
     * Registra una DetalleCargaTxt con resultado "DESAPARECIDO" para cada uno.
     *
     * @return cantidad de documentos desaparecidos detectados
     */
    @SuppressWarnings("unchecked")
    private long detectarDocumentosDesaparecidos(Long idEmpresa, Periodo periodo,
            java.util.Set<String> clavesEnEstaCarga, java.util.Set<String> tiposEnEstaCarga,
            CargaArchivoTxt cabecera, List<Map<String, Object>> desaparecidosDetalle) {
        long count = 0;
        try {
            // Buscar TODOS los documentos activos del período del mismo tipo
            // (incluye estado 3 para reportarlos como REGISTRADO_DESAPARECIDO)
            List<DocumentoCxp> activosDelPeriodo = em.createQuery(
                    "SELECT e FROM DocumentoCxp e "
                    + "WHERE e.empresa.codigo = :idEmpresa "
                    + "AND e.periodoContable.codigo = :idPeriodo "
                    + "AND e.tipoComprobante IN :tipos "
                    + "AND e.estadoDocumento NOT IN (6, 8) "  // excluir REVERTIDO y NO_ACEPTADO (lote #21)
                    + "ORDER BY e.id DESC")
                    .setParameter("idEmpresa", idEmpresa)
                    .setParameter("idPeriodo", periodo.getCodigo())
                    .setParameter("tipos", tiposEnEstaCarga)
                    .getResultList();

            for (DocumentoCxp doc : activosDelPeriodo) {
                if (clavesEnEstaCarga.contains(doc.getClaveAcceso())) continue;

                boolean yaRegistrado = doc.getEstadoDocumento() == ESTADO_REGISTRADO_BD;

                if (yaRegistrado) {
                    // Documento ya procesado con asiento → solo reportar, NO cambiar estado
                    String motivo = "REGISTRADO_DESAPARECIDO: Documento ya registrado en BD con asiento contable "
                            + "pero no apareció en la carga " + cabecera.getId()
                            + " del período " + periodo.getCodigo()
                            + ". Verificar con el proveedor o el SRI.";

                    DetalleCargaTxt linea = new DetalleCargaTxt();
                    linea.setCargaTxt(cabecera);
                    linea.setDocumento(doc);
                    linea.setResultado((long) ResultadoCargaTxt.REGISTRADO_DESAPARECIDO);
                    linea.setObservacion(motivo);
                    try {
                        detalleCargaTxtDaoService.save(linea, null);
                    } catch (Throwable e) {
                        System.out.println("WARN detectarDesaparecidos (registrado) detalle: " + e.getMessage());
                    }

                    Map<String, Object> d = new HashMap<>();
                    d.put("idDocumentoCxp", doc.getId());
                    d.put("claveAcceso", doc.getClaveAcceso());
                    d.put("serie", doc.getSerieComprobante());
                    d.put("resultado", "REGISTRADO_DESAPARECIDO");
                    d.put("novedad", motivo);
                    desaparecidosDetalle.add(d);
                    // No se incrementa count porque no es una novedad pendiente de acción

                } else {
                    // Documento pendiente de procesar → marcar como NOVEDAD DESAPARECIDO
                    String motivoAnterior = doc.getNovedad() != null ? doc.getNovedad() : "";
                    String motivo = "DESAPARECIDO_EN_CARGA: No apareció en la carga " + cabecera.getId()
                            + " del período " + periodo.getCodigo()
                            + (motivoAnterior.isEmpty() ? "" : " | Novedad previa: " + motivoAnterior);

                    if (doc.getEstadoDocumento() == ESTADO_LEIDO
                            || doc.getEstadoDocumento() == ESTADO_XML_CARGADO
                            || doc.getEstadoDocumento() == ESTADO_NOVEDAD) {
                        doc.setEstadoDocumento(ESTADO_NOVEDAD);
                        doc.setEstadoNovedad(NOVEDAD_PENDIENTE);
                    }
                    doc.setNovedad(motivo);
                    try {
                        documentoCxpDaoService.save(doc, doc.getId());
                    } catch (Throwable e) {
                        System.out.println("WARN detectarDocumentosDesaparecidos save: " + e.getMessage());
                    }

                    DetalleCargaTxt linea = new DetalleCargaTxt();
                    linea.setCargaTxt(cabecera);
                    linea.setDocumento(doc);
                    linea.setResultado((long) ResultadoCargaTxt.DESAPARECIDO);
                    linea.setObservacion(motivo);
                    try {
                        detalleCargaTxtDaoService.save(linea, null);
                    } catch (Throwable e) {
                        System.out.println("WARN detectarDocumentosDesaparecidos detalle: " + e.getMessage());
                    }

                    Map<String, Object> d = new HashMap<>();
                    d.put("idDocumentoCxp", doc.getId());
                    d.put("claveAcceso", doc.getClaveAcceso());
                    d.put("serie", doc.getSerieComprobante());
                    d.put("resultado", "DESAPARECIDO");
                    d.put("novedad", motivo);
                    desaparecidosDetalle.add(d);
                    count++;
                }
            }
        } catch (Exception e) {
            System.out.println("WARN detectarDocumentosDesaparecidos: " + e.getMessage());
        }
        return count;
    }

    private String detectarDiferencias(DocumentoCxp doc, double valorSinImpuestos,
                                        double iva, double importeTotal,
                                        LocalDateTime fechaAutorizacion, LocalDateTime fechaEmision) {
        List<String> diffs = new ArrayList<>();
        if (doc.getValorSinImpuestos() != null && Math.abs(doc.getValorSinImpuestos() - valorSinImpuestos) > 0.001)
            diffs.add("valorSinImpuestos: previo=" + doc.getValorSinImpuestos() + " nuevo=" + valorSinImpuestos);
        if (doc.getIva() != null && Math.abs(doc.getIva() - iva) > 0.001)
            diffs.add("iva: previo=" + doc.getIva() + " nuevo=" + iva);
        if (doc.getImporteTotal() != null && Math.abs(doc.getImporteTotal() - importeTotal) > 0.001)
            diffs.add("importeTotal: previo=" + doc.getImporteTotal() + " nuevo=" + importeTotal);
        if (fechaEmision != null && doc.getFechaEmision() != null && !doc.getFechaEmision().equals(fechaEmision))
            diffs.add("fechaEmision: previo=" + doc.getFechaEmision() + " nuevo=" + fechaEmision);
        return String.join(" | ", diffs);
    }

    @SuppressWarnings("unused")
	private Map<String, Object> errorTitular(String codigoError, String ruc, Long idTitular) {
        Map<String, Object> error = new HashMap<>();
        error.put("error", codigoError);
        if ("TITULAR_NO_ENCONTRADO".equals(codigoError))
            error.put("mensaje", "El emisor con RUC " + ruc + " no existe en TSR. Créelo como Proveedor.");
        else
            error.put("mensaje", "El titular con RUC " + ruc + " existe en TSR pero NO tiene rol de Proveedor.");
        error.put("rucEmisor", ruc);
        if (idTitular != null) error.put("idTitular", idTitular);
        return error;
    }

    private Titular buscarTitularPorRuc(String ruc) {
        try {
            @SuppressWarnings("unchecked")
            List<Titular> lista = em.createQuery(
                    "select t from Titular t where t.identificacion = :ruc")
                    .setParameter("ruc", ruc).setMaxResults(1).getResultList();
            return lista.isEmpty() ? null : lista.get(0);
        } catch (Exception e) { return null; }
    }

    /**
     * Busca un Titular con el RUC dado. Si no existe lo crea con rol de Proveedor.
     * Si existe pero no tiene rol de Proveedor, se lo asigna y lo actualiza en BD.
     * <p>
     * Datos que se toman del XML para crear el Titular (en orden de preferencia):
     * <ul>
     *   <li>{@code razonSocial} — campo razonSocial del infoTributaria (personas jurídicas)</li>
     *   <li>{@code nombreComercial} — si razonSocial está vacío</li>
     *   <li>{@code razonSocialEmisor} — del DocumentoCxp (venido del TXT), como último recurso</li>
     * </ul>
     * El tipo de identificación se detecta por la longitud del RUC:
     * <ul>
     *   <li>13 dígitos → RUC (rubroTipoIdentificacionH = 2)</li>
     *   <li>10 dígitos → Cédula (rubroTipoIdentificacionH = 1)</li>
     *   <li>otro → Pasaporte/Exterior (rubroTipoIdentificacionH = 3)</li>
     * </ul>
     *
     * @param ruc              Número de identificación del emisor
     * @param razonSocialTxt   Razón social venida del TXT (fallback si el XML no la tiene)
     * @param xmlDoc           Document XML ya parseado del comprobante
     * @param idUsuario        ID del usuario que está procesando
     * @return Titular existente o recién creado, siempre con tipoProveedor = 1
     */
    private Titular obtenerOAutoCrearProveedor(String ruc, String razonSocialTxt,
                                                Document xmlDoc, Long idUsuario) {
        // 1. Buscar titular existente por RUC/identificación
        Titular titular = buscarTitularPorRuc(ruc);

        if (titular != null) {
            // Existe: verificar si ya tiene rol de Proveedor
            if (!Long.valueOf(1L).equals(titular.getTipoProveedor())) {
                // Asignar rol de Proveedor y actualizar
                titular.setTipoProveedor(1L);
                try {
                    titularDaoService.save(titular, titular.getCodigo());
                    System.out.println("✓ Rol de Proveedor asignado a Titular existente: "
                            + ruc + " | id=" + titular.getCodigo());
                } catch (Throwable e) {
                    System.err.println("⚠ No se pudo asignar rol Proveedor al Titular id="
                            + titular.getCodigo() + ": " + e.getMessage());
                }
            } else {
                System.out.println("ℹ Titular ya tiene rol de Proveedor: " + ruc + " | id=" + titular.getCodigo()
                        + " | nombre=" + com.saa.ejb.cxc.util.NombreTitular.de(titular));
            }
            return titular;
        }

        // 2. No existe → crear automáticamente con los datos del XML/TXT
        System.out.println("Auto-creando Titular-Proveedor para RUC: " + ruc);

        // Obtener la razón social del XML (infoTributaria)
        String razonSocial = getXmlValue(xmlDoc, "razonSocial");
        if (razonSocial.isEmpty()) razonSocial = getXmlValue(xmlDoc, "nombreComercial");
        if (razonSocial.isEmpty() && razonSocialTxt != null && !razonSocialTxt.isEmpty())
            razonSocial = razonSocialTxt;
        if (razonSocial.isEmpty()) razonSocial = ruc; // último recurso
        razonSocial = razonSocial.toUpperCase();

        // Datos adicionales del XML si están disponibles
        String telefono  = getXmlValue(xmlDoc, "telefono");
        String email     = getXmlValue(xmlDoc, "correoElectronico");
        String direccion = getXmlValue(xmlDoc, "dirEstablecimiento");
        if (direccion.isEmpty()) direccion = getXmlValue(xmlDoc, "dirMatriz");

        // Determinar tipo de identificación por longitud
        // rubroTipoIdentificacionH: según Rubro 36 del sistema
        //   1 = Cédula (10 dígitos), 2 = RUC (13 dígitos), 3 = Pasaporte/Exterior
        Long tipoIdentif;
        if (ruc != null && ruc.length() == 13) {
            tipoIdentif = 2L; // RUC
        } else if (ruc != null && ruc.length() == 10) {
            tipoIdentif = 1L; // Cédula
        } else {
            tipoIdentif = 3L; // Pasaporte / Exterior
        }

        Titular nuevo = new Titular();
        nuevo.setIdentificacion(ruc);
        nuevo.setNombre(razonSocial);
        nuevo.setRazonSocial(razonSocial);
        nuevo.setTipoProveedor(1L);      // rol Proveedor
        nuevo.setTipoCliente(0L);        // no es cliente por defecto
        nuevo.setEstado(1L);             // activo
        nuevo.setRubroTipoIdentificacionH(tipoIdentif);
        if (!telefono.isEmpty())  nuevo.setTelefono(telefono);
        if (!email.isEmpty())     nuevo.setEmail(email);
        if (!direccion.isEmpty()) nuevo.setDireccion(direccion);

        try {
            nuevo = titularDaoService.save(nuevo, null);
            System.out.println("✓ Titular-Proveedor creado automáticamente: "
                    + ruc + " | " + razonSocial + " | id=" + nuevo.getCodigo());
        } catch (Throwable e) {
            // Si falla el guardado, lanzar excepción para que el documento quede en ERROR
            throw new RuntimeException("Error al auto-crear Titular-Proveedor para RUC "
                    + ruc + ": " + e.getMessage(), e);
        }

        return nuevo;
    }

    /**
     * Busca un Titular con el RUC dado. Si no existe lo crea con rol de
     * Cliente. Si existe pero no tiene rol de Cliente, se lo asigna y lo
     * actualiza en BD — SIN tocar el rol Proveedor si ya lo tiene: un mismo
     * titular puede ser cliente y proveedor a la vez, y este método SUMA el
     * rol que falta, nunca reemplaza.
     * <p>
     * Gemelo de {@link #obtenerOAutoCrearProveedor}, deliberadamente NO
     * fusionado con parámetro de rol: lo usan sólo los dos métodos de
     * retención, porque ahí el emisor del comprobante es quien nos retiene
     * —un CLIENTE— y no el proveedor que asume el resto de la carga (factura,
     * NC, ND, liquidación) — ver
     * docs/logica-negocio/cxp/PLAN-RETENCION-RECIBIDA-ES-DE-CLIENTE.md.
     * Datos del XML/TXT y detección del tipo de identificación: igual que el
     * gemelo.
     *
     * @param ruc              Número de identificación del emisor
     * @param razonSocialTxt   Razón social venida del TXT (fallback si el XML no la tiene)
     * @param xmlDoc           Document XML ya parseado del comprobante
     * @param idUsuario        ID del usuario que está procesando
     * @return Titular existente o recién creado, siempre con tipoCliente = 1
     */
    private Titular obtenerOAutoCrearCliente(String ruc, String razonSocialTxt,
                                              Document xmlDoc, Long idUsuario) {
        // 1. Buscar titular existente por RUC/identificación
        Titular titular = buscarTitularPorRuc(ruc);

        if (titular != null) {
            // Existe: verificar si ya tiene rol de Cliente (sin tocar Proveedor)
            if (!Long.valueOf(1L).equals(titular.getTipoCliente())) {
                titular.setTipoCliente(1L);
                try {
                    titularDaoService.save(titular, titular.getCodigo());
                    System.out.println("✓ Rol de Cliente asignado a Titular existente: "
                            + ruc + " | id=" + titular.getCodigo());
                } catch (Throwable e) {
                    System.err.println("⚠ No se pudo asignar rol Cliente al Titular id="
                            + titular.getCodigo() + ": " + e.getMessage());
                }
            } else {
                System.out.println("ℹ Titular ya tiene rol de Cliente: " + ruc + " | id=" + titular.getCodigo()
                        + " | nombre=" + com.saa.ejb.cxc.util.NombreTitular.de(titular));
            }
            return titular;
        }

        // 2. No existe → crear automáticamente con los datos del XML/TXT
        System.out.println("Auto-creando Titular-Cliente para RUC: " + ruc);

        String razonSocial = getXmlValue(xmlDoc, "razonSocial");
        if (razonSocial.isEmpty()) razonSocial = getXmlValue(xmlDoc, "nombreComercial");
        if (razonSocial.isEmpty() && razonSocialTxt != null && !razonSocialTxt.isEmpty())
            razonSocial = razonSocialTxt;
        if (razonSocial.isEmpty()) razonSocial = ruc; // último recurso
        razonSocial = razonSocial.toUpperCase();

        String telefono  = getXmlValue(xmlDoc, "telefono");
        String email     = getXmlValue(xmlDoc, "correoElectronico");
        String direccion = getXmlValue(xmlDoc, "dirEstablecimiento");
        if (direccion.isEmpty()) direccion = getXmlValue(xmlDoc, "dirMatriz");

        Long tipoIdentif;
        if (ruc != null && ruc.length() == 13) {
            tipoIdentif = 2L; // RUC
        } else if (ruc != null && ruc.length() == 10) {
            tipoIdentif = 1L; // Cédula
        } else {
            tipoIdentif = 3L; // Pasaporte / Exterior
        }

        Titular nuevo = new Titular();
        nuevo.setIdentificacion(ruc);
        nuevo.setNombre(razonSocial);
        nuevo.setRazonSocial(razonSocial);
        nuevo.setTipoProveedor(0L);      // no es proveedor por defecto
        nuevo.setTipoCliente(1L);        // rol Cliente
        nuevo.setEstado(1L);             // activo
        nuevo.setRubroTipoIdentificacionH(tipoIdentif);
        if (!telefono.isEmpty())  nuevo.setTelefono(telefono);
        if (!email.isEmpty())     nuevo.setEmail(email);
        if (!direccion.isEmpty()) nuevo.setDireccion(direccion);

        try {
            nuevo = titularDaoService.save(nuevo, null);
            System.out.println("✓ Titular-Cliente creado automáticamente: "
                    + ruc + " | " + razonSocial + " | id=" + nuevo.getCodigo());
        } catch (Throwable e) {
            throw new RuntimeException("Error al auto-crear Titular-Cliente para RUC "
                    + ruc + ": " + e.getMessage(), e);
        }

        return nuevo;
    }

    /**
     * Lee del disco el XML al que apunta el documento.
     *
     * <p>
     * Comprueba que el archivo esté <b>antes</b> de leerlo, y no por prolijidad.
     * Si se deja que falle {@code Files.readAllBytes}, la
     * {@code NoSuchFileException} llega con la ruta a secas como {@code getMessage()}
     * —sin verbo y sin sujeto—, y eso es exactamente lo que termina copiado en la
     * {@code observacion} del documento: <i>"Error al registrar en BD:
     * C:\Users\...\xxx.xml"</i>. Uno por uno se tolera porque el usuario tiene el
     * contexto delante; en un lote de cincuenta, cincuenta observaciones que solo
     * traen una ruta no le dicen nada a nadie.
     * </p>
     *
     * <p>
     * El caso que lo destapó: documentos cargados a mano en otra máquina, con
     * {@code pathXml} <b>absoluto</b> apuntando a una raíz de subidas que en este
     * servidor no existe. Se reconocen por {@code origenXml} nulo.
     * </p>
     *
     * @param doc        : Documento cuyo XML se quiere leer
     * @return           : Contenido del archivo
     * @throws Exception : Con un mensaje que se explica solo y dice qué hacer
     */
    private String leerArchivoXml(DocumentoCxp doc) throws Exception {

        String referencia = referenciaDocumento(doc);
        String path = doc != null ? doc.getPathXml() : null;

        if (path == null || path.trim().isEmpty())
            throw new Exception("El documento " + referencia + " no tiene registrada la ruta de "
                    + "su XML. Vuelva a subir el archivo desde la pantalla de carga.");

        java.nio.file.Path archivo = java.nio.file.Paths.get(path.trim());

        if (!java.nio.file.Files.exists(archivo))
            throw new Exception("No se encuentra el archivo XML del documento " + referencia
                    + ". La ruta registrada es [" + path + "] y ahí no hay nada: el archivo se "
                    + "guardó en otra ubicación o en otro servidor. Vuelva a subir el XML desde "
                    + "la pantalla de carga para que quede en la raíz de subidas de este servidor.");

        if (!java.nio.file.Files.isReadable(archivo))
            throw new Exception("El archivo XML del documento " + referencia + " existe pero no "
                    + "se puede leer: [" + path + "]. Revise los permisos del archivo, o vuelva "
                    + "a subirlo desde la pantalla de carga.");

        try {
            return new String(java.nio.file.Files.readAllBytes(archivo));
        } catch (java.io.IOException e) {
            throw new Exception("No se pudo leer el archivo XML del documento " + referencia
                    + " [" + path + "]: " + e.getMessage(), e);
        }
    }

    // =========================================================
    // ÍTEM 24 (2026-09-16, docs/logica-negocio/cxp/API-DESCARGA-XML-Y-DESGLOSE-IVA.md §2):
    // descargar el XML original de un documento CXP -- sólo lectura.
    // =========================================================

    @Override
    public Map<String, Object> obtenerXmlDocumento(Long idDocumentoCxp) throws Throwable {
        System.out.println("=== obtenerXmlDocumento idDocumentoCxp=" + idDocumentoCxp);

        DocumentoCxp doc = documentoCxpDaoService.selectById(idDocumentoCxp, NombreEntidadesCompra.DOCUMENTO_CXP);
        if (doc == null) {
            return null;
        }

        String referencia = referenciaDocumento(doc);

        String path = doc.getPathXml();
        if (path == null || path.trim().isEmpty()) {
            path = pathXmlDesdeDocumentoDestino(doc);
        }

        Map<String, Object> resultado = new HashMap<>();
        if (path == null || path.trim().isEmpty()) {
            resultado.put("encontrado", false);
            resultado.put("mensaje", "El documento " + referencia + " no tiene XML: se registró a "
                    + "mano, sin comprobante electrónico.");
            return resultado;
        }
        String pathOriginal = path.trim();

        java.nio.file.Path archivo = resolverRutaXml(pathOriginal);
        if (archivo == null || !java.nio.file.Files.exists(archivo) || !java.nio.file.Files.isRegularFile(archivo)) {
            // Mismo mensaje tanto si la ruta se sale de la raíz de subida como si, estando
            // adentro, el archivo no existe -- no hay que darle a quien llama una pista de la
            // estructura de directorios del servidor.
            resultado.put("encontrado", false);
            resultado.put("mensaje", "El XML del documento " + referencia + " no está en el "
                    + "servidor (ruta: " + pathOriginal + ").");
            return resultado;
        }

        byte[] contenido;
        try {
            contenido = java.nio.file.Files.readAllBytes(archivo);
        } catch (java.io.IOException e) {
            resultado.put("encontrado", false);
            resultado.put("mensaje", "El XML del documento " + referencia + " no está en el "
                    + "servidor (ruta: " + pathOriginal + ").");
            return resultado;
        }

        String nombreArchivo = (archivo.getFileName() != null) ? archivo.getFileName().toString() : null;
        if (nombreArchivo == null || nombreArchivo.trim().isEmpty()) {
            String serie = doc.getSerieComprobante();
            nombreArchivo = (serie != null && !serie.trim().isEmpty() ? serie : "documento") + ".xml";
        }

        resultado.put("encontrado", true);
        resultado.put("nombreArchivo", nombreArchivo);
        resultado.put("contenidoBase64", java.util.Base64.getEncoder().encodeToString(contenido));
        resultado.put("mimeType", "application/xml");
        resultado.put("tamanoBytes", contenido.length);
        System.out.println("✓ XML resuelto para el documento " + referencia + ": " + pathOriginal
                + " (" + contenido.length + " bytes)");
        return resultado;
    }

    /**
     * Fila más reciente de {@code Path*} del documento destino según {@code tipoTablaDestino} --
     * {@code alterno} NO sirve como criterio de "más reciente": está hardcodeado a 1 en las
     * CUATRO tablas y en los CUATRO puntos donde se graba (verificado con grep de
     * {@code setAlterno} en esta clase), así que nunca distingue nada. Se usa el {@code id} más
     * alto (autogenerado, monótono creciente) en su lugar.
     */
    private String pathXmlDesdeDocumentoDestino(DocumentoCxp doc) {
        if (doc.getIdDocumentoBD() == null || doc.getTipoTablaDestino() == null) {
            return null;
        }
        String jpql;
        switch (doc.getTipoTablaDestino()) {
            case "FACTURA_COMPRA":
                jpql = "select p.path from PathFacturaCompra p where p.factura.id = :id order by p.id desc";
                break;
            case "NOTA_CREDITO_COMPRA":
                jpql = "select p.path from PathNotaCreditoCompra p where p.notaCredito.id = :id order by p.id desc";
                break;
            case "NOTA_DEBITO_COMPRA":
                jpql = "select p.path from PathNotaDebitoCompra p where p.notaDebito.id = :id order by p.id desc";
                break;
            case "LIQUIDACION_COMPRA_COMPRA":
                jpql = "select p.path from PathLiquidacionCompraCompra p where p.liquidacion.id = :id order by p.id desc";
                break;
            default:
                // RETENCION_COMPRA/RETENCION_COMPRA_V2: sin Path* propio, la ruta vive sólo en
                // DocumentoCxp.pathXml (ver el comentario de revertirRegistrosBD para RCV2).
                return null;
        }
        @SuppressWarnings("unchecked")
        List<String> paths = em.createQuery(jpql)
                .setParameter("id", doc.getIdDocumentoBD())
                .setMaxResults(1)
                .getResultList();
        return paths.isEmpty() ? null : paths.get(0);
    }

    /**
     * Ruta absoluta se usa TAL CUAL (sólo normalizada); ruta relativa se resuelve contra la raíz
     * de subida. En los dos casos, si la ruta resuelta queda fuera de esa raíz, devuelve
     * {@code null} -- este endpoint recibe un id y devuelve un archivo, no un paseo por el disco
     * del servidor.
     */
    private java.nio.file.Path resolverRutaXml(String path) {
        java.nio.file.Path candidato = java.nio.file.Paths.get(path);
        java.nio.file.Path base = java.nio.file.Paths.get(getBaseUploadDirectory()).normalize().toAbsolutePath();

        java.nio.file.Path resuelto = candidato.isAbsolute()
                ? candidato.normalize()
                : base.resolve(candidato).normalize();

        if (!resuelto.toAbsolutePath().startsWith(base)) {
            return null;
        }
        return resuelto;
    }

    /**
     * Mismo criterio que {@code FileServiceImpl.getUploadDirectory():36} (propiedad de sistema,
     * variable de entorno, default por SO) -- duplicado a propósito: ese método es privado y
     * estático en otra clase, y ya está duplicado así en {@code RetencionV2ServiceImpl} y otras
     * cinco clases de {@code cxc} (grep de {@code getBaseUploadDirectory}), mismo patrón.
     */
    private String getBaseUploadDirectory() {
        String uploadDir = System.getProperty("saa.upload.dir");
        if (uploadDir != null && !uploadDir.trim().isEmpty()) {
            return uploadDir.endsWith("/") || uploadDir.endsWith("\\") ? uploadDir : uploadDir + "/";
        }
        uploadDir = System.getenv("SAA_UPLOAD_DIR");
        if (uploadDir != null && !uploadDir.trim().isEmpty()) {
            return uploadDir.endsWith("/") || uploadDir.endsWith("\\") ? uploadDir : uploadDir + "/";
        }
        String userHome = System.getProperty("user.home");
        String osName = System.getProperty("os.name").toLowerCase();
        return osName.contains("windows") ? userHome + "/saa-uploads/" : "/opt/saa-uploads/";
    }

    /**
     * Cómo se nombra un documento en un mensaje de error para que el usuario lo
     * reconozca en la grilla: la serie es lo que ve en pantalla, y el id es lo
     * que sirve para buscarlo en la base.
     *
     * @param doc : Documento, puede ser nulo
     * @return    : Texto como {@code "001-002-000012345 (id=901)"}
     */
    private String referenciaDocumento(DocumentoCxp doc) {
        if (doc == null) return "(desconocido)";

        String nombre = doc.getSerieComprobante() != null && !doc.getSerieComprobante().isEmpty()
                ? doc.getSerieComprobante()
                : doc.getClaveAcceso();

        return (nombre != null ? nombre : "sin serie") + " (id=" + doc.getId() + ")";
    }

    private Document parsearXmlComprobante(String xmlCompleto) throws Exception {
        DocumentBuilderFactory factory = DocumentBuilderFactory.newInstance();
        factory.setNamespaceAware(false);
        DocumentBuilder builder = factory.newDocumentBuilder();
        Document docOuter = builder.parse(new InputSource(new StringReader(xmlCompleto)));
        NodeList comprobantes = docOuter.getElementsByTagName("comprobante");
        if (comprobantes.getLength() > 0) {
            String cdataContent = comprobantes.item(0).getTextContent();
            if (cdataContent != null && !cdataContent.trim().isEmpty())
                return builder.parse(new InputSource(new StringReader(cdataContent.trim())));
        }
        return docOuter;
    }

    /**
     * Lee de &lt;infoAdicional&gt; los valores que la empresa emisora cobra por
     * cuenta de terceros y que NO estan incluidos en el importeTotal del
     * comprobante. Caso tipico: las planillas electricas (CNEL), que
     * recaudan la contribucion al cuerpo de bomberos y la tasa de
     * recoleccion de basura.
     *
     * Ejemplo de lo que trae el XML:
     *   &lt;campoAdicional nombre="CONTRIBUCION BOMBEROS"&gt;2.41&lt;/campoAdicional&gt;
     *   &lt;campoAdicional nombre="TASA RECOLECCION BASURA"&gt;0.00&lt;/campoAdicional&gt;
     *   &lt;campoAdicional nombre="FORMA DE PAGO TERCEROS BASURA Y BOMBEROS"&gt;SIN UTILIZACION...&lt;/campoAdicional&gt;
     *   &lt;campoAdicional nombre="TOTAL FORMA DE PAGO TERCEROS BASURA Y BOMBEROS"&gt;2.41&lt;/campoAdicional&gt;
     *
     * Se toman SOLO los conceptos individuales (bomberos, basura). Los
     * campos "FORMA DE PAGO..." se excluyen a proposito: uno es texto y el
     * otro es el TOTAL de los anteriores — sumarlo duplicaria el valor.
     *
     * @param xmlDoc : Documento XML del comprobante
     * @param avisos : (P3-e2 G04) recibe un texto por cada caso en que un valor de terceros se pierde SIN excepcion: el catch, o un campo
     *                 BOMBERO/BASURA que trae texto y se lee como 0 (p. ej. «$ 2,41» o «1.234,56»). Puede ser nulo.
     * @return       : Lista de [nombre, valor] con valor &gt; 0; vacia si no aplica
     */
    private List<Object[]> leerValoresTerceros(Document xmlDoc, List<String> avisos) {
        List<Object[]> valores = new ArrayList<>();
        try {
            NodeList campos = xmlDoc.getElementsByTagName("campoAdicional");
            for (int i = 0; i < campos.getLength(); i++) {
                Element campo = (Element) campos.item(i);
                String nombre = campo.getAttribute("nombre");
                String nombreNorm = normalizarParaComparacion(nombre);

                boolean esConceptoTercero = nombreNorm.contains("BOMBERO") || nombreNorm.contains("BASURA");
                // "FORMA DE PAGO TERCEROS..." y "TOTAL FORMA DE PAGO TERCEROS..."
                // no son conceptos, son la forma de pago y el total agregado.
                boolean esFormaPagoOTotal = nombreNorm.contains("FORMA DE PAGO");

                if (esConceptoTercero && !esFormaPagoOTotal) {
                    String texto = (campo.getFirstChild() != null)
                            ? campo.getFirstChild().getNodeValue() : null;
                    double valor = parseDouble(texto != null ? texto.trim() : null);
                    if (valor > 0) {
                        valores.add(new Object[]{ nombre.trim(), valor });
                    } else if (avisos != null && texto != null && texto.matches("(?s).*[1-9].*")) {
                        // Trae un numero distinto de cero pero no se pudo leer (formato con «$», separador de miles...): se perderia sin ruido.
                        avisos.add("El campo adicional «" + nombre.trim() + "» trae «" + texto.trim() + "» y se leyo como 0: ese valor de terceros no se registro."
                                + " Corrija el formato (numero con punto decimal, sin «$» ni separador de miles).");
                    }
                }
            }
        } catch (Exception e) {
            System.err.println("⚠ leerValoresTerceros: " + e.getMessage());
            if (avisos != null) {
                avisos.add("No se pudieron leer los valores de terceros (bomberos, basura) de la planilla: " + e.getMessage());
            }
        }
        return valores;
    }

    /**
     * Normaliza una cadena para comparación: convierte a mayúsculas y elimina tildes/diacríticos.
     * Ej: "CORPORACIÓN" → "CORPORACION", "Eléctrica" → "ELECTRICA"
     */
	private String normalizarParaComparacion(String s) {
        if (s == null) return "";
        String normalizado = java.text.Normalizer.normalize(s.toUpperCase(),
                java.text.Normalizer.Form.NFD);
        return normalizado.replaceAll("\\p{InCombiningDiacriticalMarks}", "").trim();
    }

    /**
     * Fecha de emisión de una NC o ND de compra. En el XML del SRI la etiqueta es
     * {@code <fechaEmision>}, la misma de factura, liquidación y retención;
     * {@code <fechaEmisionDocSustento>} es la de la factura modificada y es otro elemento
     * ({@code getElementsByTagName} compara el nombre completo). Si el XML no la trae o no
     * se puede leer, se usa la de la fila de carga.
     */
    private LocalDateTime fechaEmisionNotaCompra(Document xmlDoc, DocumentoCxp doc) {
        LocalDateTime fecha = parseFechaHora(getXmlValue(xmlDoc, "fechaEmision"));
        return fecha != null ? fecha : doc.getFechaEmision();
    }

    private String getXmlValueOuter(String xmlCompleto, String tag) {
        try {
            DocumentBuilderFactory factory = DocumentBuilderFactory.newInstance();
            factory.setNamespaceAware(false);
            Document doc = factory.newDocumentBuilder().parse(new InputSource(new StringReader(xmlCompleto)));
            NodeList nl = doc.getElementsByTagName(tag);
            if (nl.getLength() > 0 && nl.item(0).getFirstChild() != null)
                return nl.item(0).getFirstChild().getNodeValue().trim();
        } catch (Exception e) { /* ignorar */ }
        return "";
    }

    private String getXmlValue(Document doc, String tag) {
        try {
            NodeList nl = doc.getElementsByTagName(tag);
            if (nl.getLength() > 0 && nl.item(0).getFirstChild() != null)
                return nl.item(0).getFirstChild().getNodeValue().trim();
        } catch (Exception e) { /* ignorar */ }
        return "";
    }

    private String getElementValue(Element el, String tag) {
        try {
            NodeList nl = el.getElementsByTagName(tag);
            if (nl.getLength() > 0 && nl.item(0).getFirstChild() != null)
                return nl.item(0).getFirstChild().getNodeValue().trim();
        } catch (Exception e) { /* ignorar */ }
        return "";
    }

    /**
     * Obtiene un dato del documento sustento correspondiente a UN detalle de
     * retención. El SRI lo ubica en distinto lugar según la versión del
     * comprobante de retención:
     *
     *   v1.x : dentro del propio &lt;impuesto&gt;
     *          &lt;impuesto&gt;...&lt;numDocSustento&gt;001001000000123&lt;/numDocSustento&gt;&lt;/impuesto&gt;
     *
     *   v2.0 : en el &lt;docSustento&gt; que envuelve al &lt;retencion&gt;
     *          &lt;docSustento&gt;&lt;numDocSustento&gt;...&lt;/numDocSustento&gt;
     *              &lt;retenciones&gt;&lt;retencion&gt;...&lt;/retencion&gt;&lt;/retenciones&gt;&lt;/docSustento&gt;
     *
     * Se busca primero dentro del detalle, luego subiendo hasta el
     * &lt;docSustento&gt; que lo contiene, y como último recurso se toma el primer
     * valor del documento (sirve para retenciones de un solo sustento).
     *
     * @param detalle : Elemento del detalle (&lt;impuesto&gt; o &lt;retencion&gt;)
     * @param xmlDoc  : Documento XML completo, para el fallback
     * @param tag     : Nombre del tag a buscar (numDocSustento, codDocSustento, ...)
     * @return        : Valor encontrado, o cadena vacía
     */
    private String getValorDocSustento(Element detalle, Document xmlDoc, String tag) {
        // 1. Dentro del propio detalle (esquema v1)
        String valor = getElementValue(detalle, tag);
        if (valor != null && !valor.isEmpty()) return valor;

        // 2. En el <docSustento> que lo envuelve (esquema v2)
        org.w3c.dom.Node padre = detalle.getParentNode();
        while (padre != null) {
            if (padre instanceof Element && "docSustento".equals(padre.getNodeName())) {
                valor = getElementValue((Element) padre, tag);
                if (valor != null && !valor.isEmpty()) return valor;
                break;
            }
            padre = padre.getParentNode();
        }

        // 3. Primer valor del documento (retención con un solo sustento)
        return getXmlValue(xmlDoc, tag);
    }

    /**
     * Devuelve los elementos de detalle de una retención recibida, tolerando
     * las dos versiones del esquema del SRI: &lt;retencion&gt; (v2) y, si no hay
     * ninguno, &lt;impuesto&gt; (v1). Antes solo se leía &lt;retencion&gt;, por lo que
     * un comprobante v1 no generaba ningún detalle.
     * @param xmlDoc : Documento XML del comprobante
     * @return       : Lista de elementos de detalle
     */
    private NodeList obtenerDetallesRetencion(Document xmlDoc) {
        NodeList nl = xmlDoc.getElementsByTagName("retencion");
        if (nl != null && nl.getLength() > 0) return nl;
        return xmlDoc.getElementsByTagName("impuesto");
    }

    /** P3-e2 G04: el aviso cuando hay valores de terceros pero la factura no tiene detalle de productos donde colgarlos. */
    static String avisoTercerosSinDetalle(int cantidad) {
        return "La planilla trae " + cantidad + " valor(es) de terceros pero la factura no tiene detalle de productos: no se registraron.";
    }

    /** DCXPOBSR mide 2000 BYTES. */
    static final int LIMITE_OBSERVACION_DCXP = 2000;

    /**
     * P3-e2 G04: agrega a la observacion del documento el aviso de los valores de terceros, sin pisar lo que ya tenia (p. ej. el aviso del sustento),
     * separado por « | » y truncado por BYTES UTF-8 a 2000. Sin aviso devuelve la observacion tal cual.
     */
    static String observacionConAvisoTerceros(String actual, Object aviso) {
        if (aviso == null || aviso.toString().isBlank()) {
            return actual;
        }
        String nuevo = "Valores de terceros: " + aviso.toString().trim();
        String completo = (actual == null || actual.isBlank()) ? nuevo : actual + " | " + nuevo;
        return com.saa.ejb.rpr.util.TextoBytes.truncarBytes(completo, LIMITE_OBSERVACION_DCXP);
    }

    private double parseDouble(String val) {
        try { return val == null || val.isEmpty() ? 0.0 : Double.parseDouble(val.replace(",", ".")); }
        catch (Exception e) { return 0.0; }
    }

    private Long parseLong(String val) {
        try { return val == null || val.isEmpty() ? null : Long.parseLong(val.trim()); }
        catch (Exception e) { return null; }
    }

    private LocalDateTime parseFechaHora(String val) {
        if (val == null || val.isEmpty()) return null;
        String v = val.trim().replaceAll("[+-]\\d{2}:\\d{2}$", "").trim();
        // Intentar primero formatos con fecha Y hora
        String[] formatosConHora = {
            "dd/MM/yyyy HH:mm:ss",
            "yyyy-MM-dd HH:mm:ss", "yyyy-MM-dd'T'HH:mm:ss"
        };
        for (String fmt : formatosConHora) {
            try { return LocalDateTime.parse(v, DateTimeFormatter.ofPattern(fmt)); }
            catch (Exception ignored) {}
        }
        // Intentar formatos solo-fecha (sin hora) → convertir a medianoche
        String[] formatosSoloFecha = {
            "dd/MM/yyyy", "yyyy-MM-dd", "dd-MM-yyyy"
        };
        for (String fmt : formatosSoloFecha) {
            try { return LocalDate.parse(v, DateTimeFormatter.ofPattern(fmt)).atStartOfDay(); }
            catch (Exception ignored) {}
        }
        // Último recurso: ISO básico
        try { return LocalDate.parse(v).atStartOfDay(); }
        catch (Exception ignored) {}
        return null;
    }

    @SuppressWarnings("unused")
	private LocalDate parseFecha(String val) {
        if (val == null || val.isEmpty()) return null;
        for (String fmt : new String[]{"dd/MM/yyyy", "yyyy-MM-dd"}) {
            try { return LocalDate.parse(val.trim(), DateTimeFormatter.ofPattern(fmt)); }
            catch (Exception ignored) {}
        }
        return null;
    }

    /**
     * Calcula el total de una retención recibida sumando los {@code <valorRetenido>}
     * de sus detalles.
     * <p>
     * No se usa {@code DocumentoCxp.importeTotal} porque el comprobante de
     * retención del SRI no trae {@code <importeTotal>} y la columna
     * IMPORTE_TOTAL del TXT llega en {@code 0.00}: la cabecera quedaba con total
     * cero y la aplicación de pago fallaba con "El monto a aplicar no puede ser
     * cero". La suma de los valores retenidos es además el mismo valor que
     * {@code generarAsientoRetencionCompra(V2)} usa para el lado HABER del
     * asiento, así que cabecera, asiento y aplicación de pago quedan alineados.
     *
     * @param retenciones : Nodos {@code <retencion>} / {@code <impuesto>} del XML
     * @param doc         : Documento CXP, solo para el respaldo de importeTotal
     * @return            : Total retenido, redondeado a 2 decimales
     */
    private double calculaTotalRetenido(NodeList retenciones, DocumentoCxp doc) {
        double total = 0.0;
        for (int i = 0; i < retenciones.getLength(); i++) {
            total += parseDouble(getElementValue((Element) retenciones.item(i), "valorRetenido"));
        }
        // La columna es NUMBER(18,2): se redondea aquí para que el valor en memoria
        // (el que valida la aplicación de pago contra el saldo) sea el mismo que
        // el que queda grabado.
        total = Math.round(total * 100.0) / 100.0;

        if (total == 0.0 && doc.getImporteTotal() != null && doc.getImporteTotal() != 0.0) {
            System.out.println("⚠ La retención " + doc.getSerieComprobante()
                    + " no tiene valores retenidos en el XML; se usa el importe total del TXT: "
                    + doc.getImporteTotal());
            return doc.getImporteTotal();
        }
        System.out.println("Total retenido calculado para " + doc.getSerieComprobante()
                + ": " + total + " (" + retenciones.getLength() + " detalle(s))");
        return total;
    }

    /**
     * Número de la factura de VENTA a la que afecta una retención recibida, para
     * ponerlo en la observación del asiento.
     * <p>
     * Devuelve el número tal como está en CBR.FCTR (con guiones,
     * '001-001-000000784') porque es el que se reconoce en el sistema; el
     * documento sustento del XML llega sin guiones. Si la factura no se puede
     * resolver devuelve el número crudo del sustento, que es mejor que nada: la
     * observación es informativa y no debe hacer fallar el asiento.
     * <p>
     * Ojo con el nombre del campo padre del detalle: es {@code retencion} en V1 y
     * {@code retencionCompraV2} en V2 (columna DRC2.RETENCIONV2).
     *
     * @param tipo      : RETENCION_COMPRA o RETENCION_COMPRA_V2
     * @param idDocBD   : Id de la retención en su tabla
     * @param idEmpresa : Id de la empresa
     * @return          : Número de la factura afectada, null si no se pudo determinar
     */
    private String obtenerFacturaAfectadaRetencion(String tipo, Long idDocBD, Long idEmpresa) {
        String numDocSustento = null;
        try {
            // S29: una retención sin factura no tiene factura afectada: no se llama a resolverFacturaPorNumero (su IncomeException con rollback
            // marcaría la transacción aunque se capture).
            if (esRetencionSinFactura(tipo, idDocBD)) {
                return null;
            }
            boolean esV2 = "RETENCION_COMPRA_V2".equals(tipo);
            String entidadDetalle = esV2 ? "DetalleRetencionCompraV2" : "DetalleRetencionCompra";
            String campoCabecera  = esV2 ? "retencionCompraV2"        : "retencion";

            @SuppressWarnings("unchecked")
            List<String> numeros = em.createQuery(
                    " select distinct d.numDocReten from " + entidadDetalle + " d " +
                    " where  d." + campoCabecera + ".id = :idRetencion " +
                    " and    d.numDocReten is not null ")
                    .setParameter("idRetencion", idDocBD)
                    .getResultList();

            if (numeros.isEmpty()) {
                System.out.println("ℹ La retención " + tipo + " id=" + idDocBD
                        + " no tiene documento sustento en sus detalles; "
                        + "la observación del asiento va sin número de factura.");
                return null;
            }
            // Con más de un sustento no hay una sola factura que nombrar (el
            // bloqueante RETENCION_MULTIDOCUMENTO lo impide en V2, pero puede
            // haber datos históricos): se listan los números crudos.
            if (numeros.size() > 1) {
                return String.join(", ", numeros);
            }

            numDocSustento = numeros.get(0);
            return aplicacionPagoCxcService
                    .resolverFacturaPorNumero(numDocSustento, null, idEmpresa).getNumero();

        } catch (Throwable e) {
            System.err.println("⚠ No se pudo resolver la factura afectada por la retención "
                    + tipo + " id=" + idDocBD + ": " + e.getMessage()
                    + ". Se usa el número del documento sustento tal como vino en el XML.");
            return numDocSustento;
        }
    }

    /** S29: true si la retención recibida V2 está marcada sin factura de venta (RCV2.SINFACTURA = 1). */
    private boolean esRetencionSinFactura(String tipo, Long idDocBD) {
        if (!"RETENCION_COMPRA_V2".equals(tipo) || idDocBD == null) {
            return false;
        }
        RetencionCompraV2 rc = em.find(RetencionCompraV2.class, idDocBD);
        return rc != null && rc.esSinFactura();
    }

    private ProductoPago buscarProductoPorNombre(String nombre, Long idEmpresa) {
        if (nombre == null || nombre.trim().isEmpty()) return null;
        try {
            @SuppressWarnings("unchecked")
            List<ProductoPago> lista = em.createQuery(
                    "select p from ProductoPago p where lower(p.nombre) = lower(:nombre) " +
                    "and p.empresa.codigo = :idEmpresa")
                    .setParameter("nombre", nombre.trim())
                    .setParameter("idEmpresa", idEmpresa).setMaxResults(1).getResultList();
            return lista.isEmpty() ? null : lista.get(0);
        } catch (Exception e) { return null; }
    }

    // =========================================================
    // Generación de asiento contable para documentos CXP
    // =========================================================

    /**
     * Intenta generar el asiento contable para un documento CXP recién registrado.
     * <p>
     * Se invoca automáticamente después de que el {@code DocumentoCxp} pasa a estado
     * {@code ESTADO_REGISTRADO_BD (3)}. Si el asiento falla, el error se registra como
     * advertencia en el mapa de resultado pero <b>NO revierte</b> el registro del documento.
     * <p>
     * Condición para generar asiento: la empresa receptora ({@code idEmpresa}) debe tener
     * un {@code Facturador} con {@code generaConta = 1}.
     * <p>
     * TODO — Para activar cada tipo de asiento, implementar el método correspondiente en
     *        {@code AsientoContableService} con la plantilla y auxiliares definidos en BD.
     *
     * @param doc       DocumentoCxp ya en estado REGISTRADO_BD
     * @param resultado Mapa de respuesta donde se añadirán "asiento" o "advertenciaAsiento"
     * @param idEmpresa ID de la empresa receptora (empresa contable)
     */
    private void generarAsientoCxp(DocumentoCxp doc, String usuario,
                                    Map<String, Object> resultado,
                                    Long idEmpresa) throws Exception {
        try {
            // Verificar si la empresa tiene facturador con generaConta=1
            @SuppressWarnings("unchecked")
            List<Long> lista = em.createQuery(
                    "select f.generaConta from Facturador f " +
                    "where f.empresa.codigo = :idEmpresa and f.estado = 1")
                    .setParameter("idEmpresa", idEmpresa)
                    .setMaxResults(1)
                    .getResultList();

            if (lista.isEmpty() || !Long.valueOf(1L).equals(lista.get(0))) {
                // La empresa no tiene generación contable habilitada → omitir asiento
                return;
            }

            Long idDocBD   = doc.getIdDocumentoBD();
            String tipo    = doc.getTipoTablaDestino();
            String serie   = doc.getSerieComprobante() != null ? doc.getSerieComprobante() : doc.getClaveAcceso();

            // ── Fecha contable: SIEMPRE la fecha de emisión del documento ──────
            // Se toma del documento ya registrado, cuya fecha viene del XML
            // (<fechaEmision>), que es la fuente autoritativa. Como respaldo se
            // usa la del TXT (DocumentoCxp.fechaEmision), que puede venir vacía
            // o con un formato no reconocido.
            // Si no hay ninguna de las dos NO se genera el asiento: antes se
            // caía a la fecha de hoy en silencio, lo que contabilizaba el
            // documento en un período equivocado sin que nadie se enterara.
            java.time.LocalDate fechaDoc = obtenerFechaDocumento(tipo, idDocBD);
            if (fechaDoc == null && doc.getFechaEmision() != null) {
                fechaDoc = doc.getFechaEmision().toLocalDate();
                System.out.println("⚠ El documento " + serie + " no tiene fecha propia; "
                        + "se usa la fecha de emisión del TXT: " + fechaDoc);
            }
            if (fechaDoc == null) {
                throw new Exception("No se pudo determinar la fecha de emisión del documento "
                        + serie + " (tipo " + tipo + "). No se genera el asiento contable para "
                        + "no registrarlo en un período equivocado. Verifique la fecha del "
                        + "documento y vuelva a procesarlo.");
            }
            String emisor  = doc.getRazonSocialEmisor() != null ? doc.getRazonSocialEmisor() : doc.getRucEmisor();

            System.out.println("Generando asiento CXP | tipo=" + tipo
                    + " | idDocBD=" + idDocBD + " | empresa=" + idEmpresa);

            com.saa.model.cnt.Asiento asiento = null;

            // ── Observación del asiento ───────────────────────────────────────
            // En una retención recibida la contraparte NO es un proveedor: es el
            // CLIENTE que nos retuvo sobre una factura de VENTA. El documento
            // entra por la carga de CXP, pero contablemente afecta a CXC, así que
            // la observación debe decir "Cliente" e indicar la factura afectada
            // para que se pueda rastrear el asiento hasta ella.
            boolean esRetencion = "RETENCION_COMPRA".equals(tipo)
                    || "RETENCION_COMPRA_V2".equals(tipo);
            boolean retencionSinFactura = esRetencionSinFactura(tipo, idDocBD);
            String obsBase = serie + (retencionSinFactura ? " | Retención sin factura | Emisor: "
                    : (esRetencion ? " | Cliente: " : " | Proveedor: ")) + emisor;
            if (esRetencion) {
                String facturaAfectada = obtenerFacturaAfectadaRetencion(tipo, idDocBD, idEmpresa);
                if (facturaAfectada != null && !facturaAfectada.isEmpty()) {
                    obsBase += " | Factura: " + facturaAfectada;
                }
            }
            obsBase = conObservacionAdicional(obsBase, doc);

            if ("FACTURA_COMPRA".equals(tipo)) {
                // Si la factura es reembolso con contabilización pendiente (sin RMBF o descuadre),
                // NO generar el asiento; dejar doc en estado 2 con observación descriptiva.
                FacturaCompra fcCheck = em.find(FacturaCompra.class, idDocBD);
                if (fcCheck != null && fcCheck.getEsReembolso() != null && fcCheck.getEsReembolso() == 1L) {
                    @SuppressWarnings("unchecked")
                    long countRmbf = ((Number) em.createQuery(
                            "select count(r) from ReembolsoFacturaCompra r where r.factura.id = :id and r.estado = 1")
                            .setParameter("id", idDocBD).getSingleResult()).longValue();
                    if (countRmbf == 0) {
                        // Sin sustentos → pendiente de ingreso manual
                        resultado.put("contabilizacionPendiente", true);
                        resultado.put("motivoContabilizacionPendiente",
                                "REEMBOLSO: pendiente ingreso de documentos sustento y contabilizacion");
                        doc.setEstadoDocumento(ESTADO_XML_CARGADO);
                        doc.setObservacion("REEMBOLSO: pendiente ingreso de documentos sustento y contabilizacion");
                        try { documentoCxpDaoService.save(doc, doc.getId()); }
                        catch (Throwable t) { throw new Exception("Error guardando DCXP pendiente: " + t.getMessage(), t); }
                        return;
                    }
                    // Hay sustentos: verificar cuadratura
                    double sumRmbf = ((Number) em.createQuery(
                            "select coalesce(sum(r.total),0) from ReembolsoFacturaCompra r where r.factura.id = :id and r.estado = 1")
                            .setParameter("id", idDocBD).getSingleResult()).doubleValue();
                    double totalFc = fcCheck.getTotal() != null ? fcCheck.getTotal() : 0.0;
                    double dif = Math.abs(sumRmbf - totalFc);
                    if (dif > 0.01) {
                        String motivo = String.format("REEMBOLSO: descuadre de %.2f (sum RMBF=%.2f vs total=%.2f)", dif, sumRmbf, totalFc);
                        resultado.put("contabilizacionPendiente", true);
                        resultado.put("motivoContabilizacionPendiente", motivo);
                        doc.setEstadoDocumento(ESTADO_XML_CARGADO);
                        doc.setObservacion(motivo);
                        try { documentoCxpDaoService.save(doc, doc.getId()); }
                        catch (Throwable t) { throw new Exception("Error guardando DCXP descuadre: " + t.getMessage(), t); }
                        return;
                    }
                }
                try { asiento = asientoContableService.generarAsientoFacturaCompra(
                        idDocBD, idEmpresa,
                        com.saa.rubros.TipoAsientos.FACTURAS_COMPRA,
                        fechaDoc, "Factura compra: " + obsBase, usuario); }
                catch (UnsupportedOperationException uoe) { throw uoe; }
                catch (Throwable t) { throw new Exception(t.getMessage(), t); }

            } else if ("NOTA_CREDITO_COMPRA".equals(tipo)) {
                // TODO: AuxiliarUno DEBE:  cuenta CxP del proveedor
                // TODO: AuxiliarUno HABER: cuenta de gasto/costo del grupo + cuenta IVA
                try { asiento = asientoContableService.generarAsientoNotaCreditoCompra(
                        idDocBD, idEmpresa,
                        com.saa.rubros.TipoAsientos.NOTAS_CREDITO_COMPRA,
                        fechaDoc, "NC compra: " + obsBase, usuario); }
                catch (UnsupportedOperationException uoe) { throw uoe; }
                catch (Throwable t) { throw new Exception(t.getMessage(), t); }

            } else if ("NOTA_DEBITO_COMPRA".equals(tipo)) {
                // TODO: AuxiliarUno DEBE:  cuenta de gasto/motivo del débito
                // TODO: AuxiliarUno HABER: cuenta CxP del proveedor
                try { asiento = asientoContableService.generarAsientoNotaDebitoCompra(
                        idDocBD, idEmpresa,
                        com.saa.rubros.TipoAsientos.NOTAS_DEBITO_COMPRA,
                        fechaDoc, "ND compra: " + obsBase, usuario); }
                catch (UnsupportedOperationException uoe) { throw uoe; }
                catch (Throwable t) { throw new Exception(t.getMessage(), t); }

            } else if ("LIQUIDACION_COMPRA_COMPRA".equals(tipo)) {
                // TODO: AuxiliarUno DEBE:  cuenta de gasto/costo del grupo + IVA compras
                // TODO: AuxiliarUno HABER: cuenta CxP del prestador de servicio
                try { asiento = asientoContableService.generarAsientoLiquidacionCompraCompra(
                        idDocBD, idEmpresa,
                        com.saa.rubros.TipoAsientos.LIQUIDACIONES_COMPRA_RECIBIDAS,
                        fechaDoc, "Liquidación compra: " + obsBase, usuario); }
                catch (UnsupportedOperationException uoe) { throw uoe; }
                catch (Throwable t) { throw new Exception(t.getMessage(), t); }

            } else if ("RETENCION_COMPRA".equals(tipo)) {
                // TODO: AuxiliarUno DEBE:  cuenta de retención recibida por código SRI
                // TODO: AuxiliarUno HABER: CxC del cliente (monto retenido)
                try { asiento = asientoContableService.generarAsientoRetencionCompra(
                        idDocBD, idEmpresa,
                        com.saa.rubros.TipoAsientos.RETENCIONES_RECIBIDAS,
                        fechaDoc, "Retención compra: " + obsBase, usuario); }
                catch (UnsupportedOperationException uoe) { throw uoe; }
                catch (Throwable t) { throw new Exception(t.getMessage(), t); }

            } else if ("RETENCION_COMPRA_V2".equals(tipo)) {
                // TODO: AuxiliarUno DEBE:  cuenta de retención recibida por código SRI
                // TODO: AuxiliarUno HABER: CxC del cliente (monto retenido)
                try { asiento = asientoContableService.generarAsientoRetencionCompraV2(
                        idDocBD, idEmpresa,
                        com.saa.rubros.TipoAsientos.RETENCIONES_RECIBIDAS_V2,
                        fechaDoc, "Retención compra V2: " + obsBase, usuario); }
                catch (UnsupportedOperationException uoe) { throw uoe; }
                catch (Throwable t) { throw new Exception(t.getMessage(), t); }
            }

            if (asiento != null) {
                resultado.put("asiento", asiento.getNumeroAlterno());
                resultado.put("idAsiento", asiento.getCodigo());
                System.out.println("✓ Asiento CXP generado: " + asiento.getNumeroAlterno()
                        + " | tipo=" + tipo);

                // ── Grabar FK ASIENTO de vuelta en la tabla específica del documento ──
                // Esto completa la trazabilidad: documento → asiento contable
                try {
                    grabarAsientoEnDocumento(tipo, idDocBD, asiento);
                } catch (Exception ex) {
                    System.err.println("⚠ Asiento generado pero no se pudo grabar FK en documento "
                            + tipo + " id=" + idDocBD + ": " + ex.getMessage());
                    resultado.put("advertenciaAsientoFK",
                            "Asiento generado (" + asiento.getNumeroAlterno()
                            + ") pero no se pudo vincular al documento: " + ex.getMessage());
                }

                // ── Registrar el abono/cargo sobre la factura de compra ───────
                // Va en la misma transacción que el asiento: si el pago no se
                // puede registrar, se revierte todo el registro del documento.
                registrarAplicacionPagoCxp(tipo, idDocBD, asiento, idEmpresa, usuario, resultado);
            }

        } catch (UnsupportedOperationException uoe) {
            // Stubs aún no implementados → advertencia informativa, no bloquea
            resultado.put("advertenciaAsiento",
                    "El asiento contable aún no está configurado para '"
                    + doc.getTipoTablaDestino() + "': " + uoe.getMessage()
                    + ". Configure la plantilla en Contabilidad → Tipos de Asiento.");
            System.out.println("ℹ Asiento CXP pendiente de configurar para tipo="
                    + doc.getTipoTablaDestino());

        } catch (RuntimeException e) {
            // Error de negocio (asiento descuadrado, cuenta no configurada, IncomeException, usuario inválido…)
            // → propagar para revertir toda la transacción (factura + asiento)
            System.err.println("⚠ Error generando asiento CXP tipo=" + doc.getTipoTablaDestino()
                    + ": " + e.getMessage());
            throw e;
        } catch (Exception e) {
            // U-5b (#16): una Exception CHECKED no es @ApplicationException y NO marca rollback: el flujo terminaba en
            // COMMIT con el documento registrado sin asiento (y marcarError fallaba con ORA-00054 por la fila bloqueada).
            // Se convierte en IncomeException (rollback=true): el documento no queda registrado sin su asiento.
            System.err.println("⚠ Error generando asiento CXP tipo=" + doc.getTipoTablaDestino()
                    + ": " + e.getMessage());
            throw new com.saa.basico.util.IncomeException(e.getMessage() != null ? e.getMessage()
                    : "No se pudo generar el asiento contable del documento " + doc.getTipoTablaDestino());
        }
    }

    /**
     * Graba el FK del asiento contable generado de vuelta en la tabla cabecera
     * del documento CXP correspondiente (campo ASIENTO agregado en tarea 1.1).
     * Esto completa la trazabilidad bidireccional: documento ↔ asiento contable.
     */
    /**
     * Registra el abono (nota de crédito) o el cargo (nota de débito) sobre la
     * factura de compra afectada, en la misma transacción del asiento contable.
     * Si el documento no tiene factura afectada o el monto no cuadra, propaga la
     * excepción para que se revierta todo el registro del documento.
     *
     * @param tipo       : Tipo de tabla destino del documento
     * @param idDocBD    : Id del documento en su tabla específica
     * @param asiento    : Asiento contable recién generado
     * @param idEmpresa  : Id de la empresa
     * @param resultado  : Mapa de resultado del proceso, para informar al frontend
     * @throws Exception : Si no se puede registrar la aplicación de pago
     */
    private void registrarAplicacionPagoCxp(String tipo, Long idDocBD,
            com.saa.model.cnt.Asiento asiento, Long idEmpresa, String usuario,
            Map<String, Object> resultado) throws Exception {
        try {
            if ("NOTA_CREDITO_COMPRA".equals(tipo)) {
                com.saa.model.cxp.NotaCreditoCompra nc =
                        em.find(com.saa.model.cxp.NotaCreditoCompra.class, idDocBD);
                if (nc != null) {
                    // Una NC que excede el saldo de su factura se registra igual (no bloquea): se aplica
                    // solo hasta el saldo y el resto queda como saldo de la NC. Si excede, el servicio
                    // pone advertenciaAplicacion en el resultado (la clave solo existe en ese caso).
                    // Ver docs/logica-negocio/cxp/NC-EXCEDE-SALDO-FACTURA.md §3.
                    com.saa.model.cxp.AplicacionPagoCxp aplicada =
                            aplicacionPagoCxpService.aplicarNotaCredito(nc, asiento, idEmpresa, usuario, resultado);
                    resultado.put("aplicacionPago", aplicada != null
                            ? "Nota de crédito aplicada a la factura afectada."
                            : "Nota de crédito registrada sin aplicar: la factura afectada no tiene saldo.");
                }
            } else if ("NOTA_DEBITO_COMPRA".equals(tipo)) {
                com.saa.model.cxp.NotaDebitoCompra nd =
                        em.find(com.saa.model.cxp.NotaDebitoCompra.class, idDocBD);
                if (nd != null) {
                    // D3 (API-DOCUMENTOS-SEGUROS-CXP.md): una ND de seguros BLOQUEADA se
                    // contabiliza (el asiento ya se generó arriba) pero NO se aplica a la
                    // factura -- no debe subirle el saldo hasta que crédito la libere.
                    if (nd.getEstadoSeguro() != null
                            && nd.getEstadoSeguro().longValue() == com.saa.rubros.EstadoSeguroDocumentoCxp.BLOQUEADO) {
                        resultado.put("aplicacionPago", "Nota de débito de seguros: contabilizada, "
                                + "sin aplicar a la factura hasta que crédito la libere.");
                    } else {
                        aplicacionPagoCxpService.aplicarNotaDebito(nd, asiento, idEmpresa, usuario);
                        resultado.put("aplicacionPago", "Nota de débito aplicada a la factura afectada.");
                    }
                }
            } else if ("RETENCION_COMPRA".equals(tipo)) {
                // La retención que nos emite el cliente abona una factura de VENTA.
                com.saa.model.cxp.RetencionCompra rc =
                        em.find(com.saa.model.cxp.RetencionCompra.class, idDocBD);
                if (rc != null) {
                    aplicacionPagoCxcService.aplicarRetencionRecibida(rc, asiento, idEmpresa, usuario);
                    resultado.put("aplicacionPago", "Retención aplicada a la factura de venta afectada.");
                }
            } else if ("RETENCION_COMPRA_V2".equals(tipo)) {
                com.saa.model.cxp.RetencionCompraV2 rc2 =
                        em.find(com.saa.model.cxp.RetencionCompraV2.class, idDocBD);
                if (rc2 != null && rc2.esSinFactura()) {
                    // S29: sin factura de venta no hay aplicación (APLC) que registrar.
                    resultado.put("aplicacionPago", "Retención sin factura: contabilizada sin aplicar a ninguna factura de venta.");
                } else if (rc2 != null) {
                    aplicacionPagoCxcService.aplicarRetencionRecibidaV2(rc2, asiento, idEmpresa, usuario);
                    resultado.put("aplicacionPago", "Retención V2 aplicada a la factura de venta afectada.");
                }
            }
        } catch (Throwable t) {
            System.err.println("⚠ Error registrando la aplicación de pago para " + tipo
                    + " id=" + idDocBD + ": " + t.getMessage());
            throw new Exception(t.getMessage(), t);
        }
    }

    private void grabarAsientoEnDocumento(String tipo, Long idDocBD,
                                           com.saa.model.cnt.Asiento asiento) {
        switch (tipo) {
            case "FACTURA_COMPRA": {
                FacturaCompra fc = em.find(FacturaCompra.class, idDocBD);
                if (fc != null) { fc.setAsiento(asiento); em.merge(fc); }
                break;
            }
            case "NOTA_CREDITO_COMPRA": {
                com.saa.model.cxp.NotaCreditoCompra nc =
                        em.find(com.saa.model.cxp.NotaCreditoCompra.class, idDocBD);
                if (nc != null) { nc.setAsiento(asiento); em.merge(nc); }
                break;
            }
            case "NOTA_DEBITO_COMPRA": {
                com.saa.model.cxp.NotaDebitoCompra nd =
                        em.find(com.saa.model.cxp.NotaDebitoCompra.class, idDocBD);
                if (nd != null) { nd.setAsiento(asiento); em.merge(nd); }
                break;
            }
            case "LIQUIDACION_COMPRA_COMPRA": {
                LiquidacionCompraCompra lq =
                        em.find(LiquidacionCompraCompra.class, idDocBD);
                if (lq != null) { lq.setAsiento(asiento); em.merge(lq); }
                break;
            }
            case "RETENCION_COMPRA": {
                RetencionCompra rc = em.find(RetencionCompra.class, idDocBD);
                if (rc != null) { rc.setAsiento(asiento); em.merge(rc); }
                break;
            }
            case "RETENCION_COMPRA_V2": {
                RetencionCompraV2 rc = em.find(RetencionCompraV2.class, idDocBD);
                if (rc != null) { rc.setAsiento(asiento); em.merge(rc); }
                break;
            }
            default:
                System.out.println("WARN grabarAsientoEnDocumento: tipo desconocido=" + tipo);
        }
        System.out.println("✓ FK ASIENTO grabado en " + tipo + " id=" + idDocBD
                + " → asiento id=" + asiento.getCodigo());
    }
}
