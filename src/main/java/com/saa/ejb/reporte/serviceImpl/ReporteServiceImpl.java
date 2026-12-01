package com.saa.ejb.reporte.serviceImpl;

import java.awt.Image;
import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.math.BigDecimal;
import java.sql.Connection;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.time.format.DateTimeParseException;
import java.util.List;
import java.util.Map;
import java.util.logging.Level;
import java.util.logging.Logger;

import javax.imageio.ImageIO;
import javax.naming.InitialContext;
import javax.naming.NamingException;
import javax.sql.DataSource;

import com.saa.ejb.reporte.service.ReporteService;
import com.saa.model.reporte.ReporteLoteItem;

import jakarta.ejb.Stateless;
import jakarta.ejb.TransactionAttribute;
import jakarta.ejb.TransactionAttributeType;
import net.sf.jasperreports.engine.JRParameter;
import net.sf.jasperreports.engine.JasperExportManager;
import net.sf.jasperreports.engine.JasperFillManager;
import net.sf.jasperreports.engine.JasperPrint;
import net.sf.jasperreports.engine.JasperReport;
import net.sf.jasperreports.engine.data.JRBeanCollectionDataSource;
import net.sf.jasperreports.engine.export.HtmlExporter;
import net.sf.jasperreports.pdf.JRPdfExporter;
import net.sf.jasperreports.engine.export.ooxml.JRDocxExporter;
import net.sf.jasperreports.engine.export.ooxml.JRXlsxExporter;
import net.sf.jasperreports.engine.util.JRLoader;
import net.sf.jasperreports.export.SimpleExporterInput;
import net.sf.jasperreports.export.SimpleHtmlExporterOutput;
import net.sf.jasperreports.export.SimpleOutputStreamExporterOutput;
import net.sf.jasperreports.export.SimpleXlsxReportConfiguration;

/**
 * Servicio para la generación de reportes JasperReports
 */
@Stateless
public class ReporteServiceImpl implements ReporteService {
    
    private static final Logger LOGGER = Logger.getLogger(ReporteServiceImpl.class.getName());
    
    // Candidatos típicos de DataSource en WildFly
    private static final List<String> DS_CANDIDATES = List.of(
            "java:jboss/datasources/SaaDS",
            "java:/SaaDS",
            "java:/jdbc/SaaDS",
            "java:jboss/datasources/OracleDS",
            "java:/OracleDS",
            "java:/jdbc/OracleDS"
    );
    
    /**
     * Busca el DataSource mediante JNDI
     */
    private DataSource lookupDataSource() throws NamingException {
        InitialContext ctx = new InitialContext();
        NamingException last = null;

        for (String jndi : DS_CANDIDATES) {
            try {
                Object obj = ctx.lookup(jndi);
                if (obj instanceof DataSource ds) {
                    LOGGER.log(Level.INFO, "DataSource encontrado en: {0}", jndi);
                    return ds;
                }
            } catch (NamingException e) {
                last = e;
            }
        }
        throw (last != null) ? last : new NamingException("No DataSource encontrado en: " + DS_CANDIDATES);
    }
    
    /**
     * Genera un reporte basado en el módulo, nombre y parámetros proporcionados
     * 
     * @param modulo Módulo del reporte (cnt, tsr, crd, cxc, cxp, rhh)
     * @param nombreReporte Nombre del archivo jrxml sin extensión
     * @param parametros Parámetros para el reporte
     * @param formato Formato de salida (PDF, EXCEL, HTML)
     * @return Bytes del reporte generado
     * @throws Exception Si ocurre un error al generar el reporte
     */
    @TransactionAttribute(TransactionAttributeType.REQUIRES_NEW)
    public byte[] generarReporte(String modulo, String nombreReporte, 
                                  Map<String, Object> parametros, String formato) throws Exception {
        JasperPrint jasperPrint = llenarReporte(modulo, nombreReporte, parametros);
        try {
            // Exportar según el formato solicitado
            return exportarReporte(jasperPrint, formato);
        } catch (Exception e) {
            LOGGER.log(Level.SEVERE, "Error al generar reporte", e);
            throw new Exception("Error al generar el reporte: " + e.getMessage(), e);
        }
    }

    /**
     * Genera UN solo PDF con varios reportes, en el orden pedido (DISENO-IMPRESOS-OTORGAMIENTO.md §4).
     * Cada reporte se llena con {@link #llenarReporte}, exactamente el mismo camino de
     * {@link #generarReporte} (misma inyección de P_IMAGEN, misma conversión de tipos, misma
     * conexión JDBC); después se exporta una sola vez. Si uno falla, falla todo y el mensaje dice cuál.
     */
    @TransactionAttribute(TransactionAttributeType.REQUIRES_NEW)
    public byte[] generarReporteLote(String modulo, List<ReporteLoteItem> reportes) throws Exception {
        List<JasperPrint> impresos = new java.util.ArrayList<>();
        for (ReporteLoteItem item : reportes) {
            try {
                impresos.add(llenarReporte(modulo, item.getNombreReporte(), item.getParametros()));
            } catch (Exception e) {
                throw new Exception("Falló el reporte " + item.getNombreReporte() + " del lote: " + e.getMessage(), e);
            }
        }
        try {
            ByteArrayOutputStream salida = new ByteArrayOutputStream();
            JRPdfExporter exporter = new JRPdfExporter();
            exporter.setExporterInput(SimpleExporterInput.getInstance(impresos));
            exporter.setExporterOutput(new SimpleOutputStreamExporterOutput(salida));
            exporter.exportReport();
            return salida.toByteArray();
        } catch (Exception e) {
            LOGGER.log(Level.SEVERE, "Error al exportar el lote de reportes", e);
            throw new Exception("Error al exportar el lote de reportes: " + e.getMessage(), e);
        }
    }

    /**
     * Carga el .jasper, inyecta el logo, convierte los tipos de los parámetros y llena el reporte
     * con la conexión JDBC. Es el cuerpo común de {@link #generarReporte} y {@link #generarReporteLote}.
     */
    private JasperPrint llenarReporte(String modulo, String nombreReporte,
                                      Map<String, Object> parametros) throws Exception {
        if (parametros == null) {
            parametros = new java.util.HashMap<>();
        }
        
        // ── Alias de reportes ────────────────────────────────────────────────
        // La retención simple no tiene JRXML propio: siempre se usa el V2.
        // Se renombra el reporte y se adapta el parámetro de ID para que Jasper
        // encuentre el archivo y filtre correctamente.
        if ("RPRT_RIDE_RETENCION".equals(nombreReporte)) {
            nombreReporte = "RPRT_RIDE_RETENCION_V2";
            if (parametros.containsKey("P_ID_RETENCION") && !parametros.containsKey("P_ID_RETENCION_V2")) {
                parametros.put("P_ID_RETENCION_V2", parametros.get("P_ID_RETENCION"));
            }
            LOGGER.log(Level.INFO, "Alias aplicado: RPRT_RIDE_RETENCION → RPRT_RIDE_RETENCION_V2");
        }
        // ────────────────────────────────────────────────────────────────────

        LOGGER.log(Level.INFO, "Generando reporte: modulo={0}, nombre={1}", 
                   new Object[]{modulo, nombreReporte});
        
        Connection conn = null;
        try {
            JasperReport jasperReport = null;

            // 1. Intentar cargar el .jasper precompilado
            String rutaJasper = String.format("/rep/%s/%s.jasper", modulo, nombreReporte);
            InputStream reportStream = getClass().getResourceAsStream(rutaJasper);
            if (reportStream != null) {
                try {
                    jasperReport = (JasperReport) JRLoader.loadObject(reportStream);
                    LOGGER.log(Level.INFO, "Reporte cargado desde .jasper: {0}", rutaJasper);
                } catch (Exception e) {
                    LOGGER.log(Level.WARNING,
                        "No se pudo cargar .jasper (posible incompatibilidad de versión). " +
                        "Compilando desde .jrxml en runtime. Causa: {0}", e.getMessage());
                    jasperReport = null;
                } finally {
                    try { reportStream.close(); } catch (Exception ignored) {}
                }
            }

            // 2. Si el .jasper falló o no existe, compilar el .jrxml en runtime
            if (jasperReport == null) {
                String rutaJrxml = String.format("/rep/%s/%s.jrxml", modulo, nombreReporte);
                InputStream jrxmlStream = getClass().getResourceAsStream(rutaJrxml);
                if (jrxmlStream == null) {
                    throw new IllegalArgumentException(
                        "No se encontró el reporte: " + rutaJrxml);
                }
                LOGGER.log(Level.INFO, "Compilando reporte desde .jrxml: {0}", rutaJrxml);

                // CRÍTICO: fijar el classloader del deployment como ContextClassLoader
                // antes de compilar. Sin esto, javac/JDT no encuentra las clases de
                // JasperReports y falla con "package does not exist".
                ClassLoader originalCL = Thread.currentThread().getContextClassLoader();
                Thread.currentThread().setContextClassLoader(getClass().getClassLoader());
                try {
                    // Forzar Janino como compilador: JRJdtCompiler falla en WildFly
                    // por aislamiento de classloaders. JRJaninoCompiler no tiene esa dependencia.
                    System.setProperty(
                        net.sf.jasperreports.engine.design.JRCompiler.COMPILER_PREFIX + "java",
                        "net.sf.jasperreports.engine.design.JRJaninoCompiler"
                    );
                    jasperReport = net.sf.jasperreports.engine.JasperCompileManager.compileReport(jrxmlStream);
                } finally {
                    Thread.currentThread().setContextClassLoader(originalCL);
                    try { jrxmlStream.close(); } catch (Exception ignored) {}
                }
            }
            
            // Agregar ruta de imágenes a los parámetros (si el frontend no la envió o es null)
            if (!parametros.containsKey("P_IMAGEN") || parametros.get("P_IMAGEN") == null) {
                // Cargar la imagen como objeto java.awt.Image para compatibilidad con evaluationTime="Report"
                try {
                    InputStream imageStream = getClass().getResourceAsStream("/rep/img/logo_aso.jpeg");
                    if (imageStream != null) {
                        Image image = ImageIO.read(imageStream);
                        imageStream.close();
                        
                        if (image != null) {
                            parametros.put("P_IMAGEN", image);
                            LOGGER.log(Level.INFO, "Imagen cargada como java.awt.Image: {0}x{1}", 
                                      new Object[]{image.getWidth(null), image.getHeight(null)});
                        } else {
                            LOGGER.log(Level.WARNING, "No se pudo decodificar la imagen logo_aso.jpeg");
                        }
                    } else {
                        LOGGER.log(Level.WARNING, "No se pudo encontrar la imagen en /rep/img/logo_aso.jpeg");
                    }
                } catch (Exception e) {
                    LOGGER.log(Level.WARNING, "Error al cargar imagen: {0}", e.getMessage());
                }
            } else {
                LOGGER.log(Level.INFO, "P_IMAGEN ya proporcionado por el frontend: {0}", parametros.get("P_IMAGEN"));
            }
            
            // Agregar ruta de imágenes genérica (por si acaso se usa en el reporte)
            String rutaImagenes = getClass().getResource("/rep/img/").toString();
            parametros.put("RUTA_IMAGENES", rutaImagenes);
            parametros.put("SUBREPORT_DIR", getClass().getResource("/rep/" + modulo + "/").toString());
            
            // Obtener conexión a la base de datos
            DataSource dataSource = lookupDataSource();
            conn = dataSource.getConnection();
            
            // Convertir tipos de parámetros para que coincidan con los declarados en el .jasper
            // (Jackson deserializa números como Integer; Jasper puede declarar Long, etc.)
            convertirTiposParametros(jasperReport, parametros);

            // Llenar el reporte con datos
            return JasperFillManager.fillReport(jasperReport, parametros, conn);
            
        } catch (Exception e) {
            LOGGER.log(Level.SEVERE, "Error al generar reporte", e);
            throw new Exception("Error al generar el reporte: " + e.getMessage(), e);
        } finally {
            if (conn != null) {
                try {
                    conn.close();
                } catch (Exception e) {
                    LOGGER.log(Level.WARNING, "Error al cerrar conexión", e);
                }
            }
        }
    }
    
    /**
     * Llena un reporte con una colección de JavaBeans (ver javadoc de la interfaz). Aditivo:
     * método nuevo, no toca {@link #generarReporte}. A propósito NO llama a
     * {@link #lookupDataSource()} ni pide ninguna {@code Connection} — un reporte de simulación
     * no tiene nada que consultar en la base, y si el datasource estuviera caído no tiene que
     * arrastrar a este camino con él.
     */
    @TransactionAttribute(TransactionAttributeType.REQUIRES_NEW)
    public byte[] generarReporteDesdeColeccion(String modulo, String nombreReporte,
            Map<String, Object> parametros, List<?> datos, String formato) throws Exception {
        return exportarReporte(llenarDesdeColeccion(modulo, nombreReporte, parametros, datos, formato), formato);
    }

    /**
     * Varios reportes del mismo modulo, cada uno con sus parametros y su coleccion, en UN solo PDF y en el orden pedido (acta de comite con su
     * anexo en hoja aparte). Cada uno se llena igual que {@link #generarReporteDesdeColeccion}; si uno falla, falla todo y el mensaje dice cual.
     */
    @TransactionAttribute(TransactionAttributeType.REQUIRES_NEW)
    public byte[] generarReportesDesdeColeccion(String modulo, List<String> nombres, List<Map<String, Object>> parametros,
            List<List<?>> datos) throws Exception {
        List<JasperPrint> impresos = new java.util.ArrayList<>();
        for (int i = 0; i < nombres.size(); i++) {
            try {
                impresos.add(llenarDesdeColeccion(modulo, nombres.get(i), parametros.get(i), datos.get(i), "PDF"));
            } catch (Exception e) {
                throw new Exception("Fallo el reporte " + nombres.get(i) + " del conjunto: " + e.getMessage(), e);
            }
        }
        ByteArrayOutputStream salida = new ByteArrayOutputStream();
        JRPdfExporter exporter = new JRPdfExporter();
        exporter.setExporterInput(SimpleExporterInput.getInstance(impresos));
        exporter.setExporterOutput(new SimpleOutputStreamExporterOutput(salida));
        exporter.exportReport();
        return salida.toByteArray();
    }

    private JasperPrint llenarDesdeColeccion(String modulo, String nombreReporte,
            Map<String, Object> parametros, List<?> datos, String formato) throws Exception {

        LOGGER.log(Level.INFO, "Generando reporte desde colección: modulo={0}, nombre={1}, formato={2}, filas={3}",
                   new Object[]{modulo, nombreReporte, formato, datos != null ? datos.size() : 0});

        // Solo el .jasper: en JasperReports 7.0.3 no hay compilación en tiempo de ejecución que
        // funcione (ver CLAUDE.md), así que este camino nuevo no intenta la rama .jrxml.
        String rutaJasper = String.format("/rep/%s/%s.jasper", modulo, nombreReporte);
        InputStream reportStream = getClass().getResourceAsStream(rutaJasper);
        if (reportStream == null) {
            throw new IllegalArgumentException(
                "No se encontró el reporte compilado: " + rutaJasper
                + " (el .jasper es obligatorio; no hay compilación de .jrxml en tiempo de ejecución)");
        }
        JasperReport jasperReport;
        try {
            jasperReport = (JasperReport) JRLoader.loadObject(reportStream);
            LOGGER.log(Level.INFO, "Reporte cargado desde .jasper: {0}", rutaJasper);
        } finally {
            try { reportStream.close(); } catch (Exception ignored) {}
        }

        // Logo: mismo criterio que generarReporte (P_IMAGEN se omite, el backend lo inyecta).
        if (!parametros.containsKey("P_IMAGEN") || parametros.get("P_IMAGEN") == null) {
            try {
                InputStream imageStream = getClass().getResourceAsStream("/rep/img/logo_aso.jpeg");
                if (imageStream != null) {
                    Image image = ImageIO.read(imageStream);
                    imageStream.close();
                    if (image != null) {
                        parametros.put("P_IMAGEN", image);
                    }
                }
            } catch (Exception e) {
                LOGGER.log(Level.WARNING, "Error al cargar imagen: {0}", e.getMessage());
            }
        }
        parametros.put("RUTA_IMAGENES", getClass().getResource("/rep/img/").toString());
        parametros.put("SUBREPORT_DIR", getClass().getResource("/rep/" + modulo + "/").toString());

        convertirTiposParametros(jasperReport, parametros);

        JRBeanCollectionDataSource dataSource =
            new JRBeanCollectionDataSource(datos != null ? datos : java.util.Collections.emptyList());

        return JasperFillManager.fillReport(jasperReport, parametros, dataSource);
    }

    /**
     * Convierte los valores del mapa de parámetros al tipo declarado en el .jasper.
     * Jackson deserializa números JSON como Integer por defecto; si el reporte declara
     * un parámetro como Long, BigDecimal, etc., se produce un ClassCastException en
     * JasperFillManager. Este método corrige esa discrepancia.
     */
    private void convertirTiposParametros(JasperReport jasperReport, Map<String, Object> parametros) {
        for (JRParameter jrParam : jasperReport.getParameters()) {
            String nombre = jrParam.getName();
            Class<?> tipoEsperado = jrParam.getValueClass();
            if (!parametros.containsKey(nombre)) continue;
            Object valor = parametros.get(nombre);
            if (valor == null) continue;
            try {
                if (tipoEsperado == Long.class && valor instanceof Number) {
                    parametros.put(nombre, ((Number) valor).longValue());
                } else if (tipoEsperado == Integer.class && valor instanceof Number) {
                    parametros.put(nombre, ((Number) valor).intValue());
                } else if (tipoEsperado == Double.class && valor instanceof Number) {
                    parametros.put(nombre, ((Number) valor).doubleValue());
                } else if (tipoEsperado == Float.class && valor instanceof Number) {
                    parametros.put(nombre, ((Number) valor).floatValue());
                } else if (tipoEsperado == BigDecimal.class && valor instanceof Number) {
                    parametros.put(nombre, new BigDecimal(valor.toString()));
                } else if (tipoEsperado == Short.class && valor instanceof Number) {
                    parametros.put(nombre, ((Number) valor).shortValue());
                } else if (tipoEsperado == String.class && !(valor instanceof String)) {
                    parametros.put(nombre, valor.toString());
                // 2026-09-08: sin esto, un parámetro de fecha declarado en el .jasper como
                // java.util.Date/java.sql.Date/java.sql.Timestamp que llega como String del
                // JSON (p.ej. RPRT_INFR_DVAP, P_FECHA_DESDE="2026-01-01") revienta con
                // ClassCastException dentro de JasperFillManager — este método no tenía
                // ninguna rama de fecha, solo números y String. Acepta "yyyy-MM-dd" y también
                // ISO con hora sin zona, porque los dos circulan en el proyecto. Si el String
                // no parsea con ninguno de los dos, se deja tal cual y falla como hoy: no se
                // inventa un valor por defecto ni "hoy" — un reporte con una fecha
                // silenciosamente distinta de la pedida es peor que uno que no sale.
                } else if (isTipoFecha(tipoEsperado) && valor instanceof String && !((String) valor).isEmpty()) {
                    LocalDateTime fecha = parsearFechaParametro((String) valor);
                    if (fecha != null) {
                        if (tipoEsperado == java.util.Date.class) {
                            // LocalDate -> atStartOfDay() -> zona del sistema, NUNCA un
                            // desplazamiento de zona horaria (CLAUDE.md: ya paso con
                            // LocalDateTime y Jackson, corrio la fecha un dia sin error).
                            parametros.put(nombre,
                                    java.util.Date.from(fecha.atZone(ZoneId.systemDefault()).toInstant()));
                        } else if (tipoEsperado == java.sql.Date.class) {
                            // valueOf(LocalDate) es literal, sin conversion de zona.
                            parametros.put(nombre, java.sql.Date.valueOf(fecha.toLocalDate()));
                        } else if (tipoEsperado == java.sql.Timestamp.class) {
                            // valueOf(LocalDateTime) es literal, sin conversion de zona.
                            parametros.put(nombre, java.sql.Timestamp.valueOf(fecha));
                        }
                    }
                }
            } catch (Exception e) {
                LOGGER.log(Level.WARNING, "No se pudo convertir parámetro ''{0}'' al tipo {1}: {2}",
                        new Object[]{nombre, tipoEsperado.getSimpleName(), e.getMessage()});
            }
        }
    }

    /** {@code true} si el .jasper declara el parámetro como alguno de los tres tipos de fecha
     * que JasperFillManager acepta ({@code java.util.Date}, {@code java.sql.Date} y
     * {@code java.sql.Timestamp}) — ver el comentario de {@link #convertirTiposParametros}. */
    private boolean isTipoFecha(Class<?> tipoEsperado) {
        return tipoEsperado == java.util.Date.class
                || tipoEsperado == java.sql.Date.class
                || tipoEsperado == java.sql.Timestamp.class;
    }

    /**
     * Parsea un parámetro de fecha que llegó como String del JSON: acepta {@code yyyy-MM-dd}
     * o ISO local con hora (sin zona). {@code null} si no matchea ninguno de los dos formatos
     * — el llamador deja el valor original tal cual en ese caso, para que falle exactamente
     * como fallaba antes de esta corrección (nunca se inventa una fecha).
     */
    private LocalDateTime parsearFechaParametro(String valor) {
        try {
            return LocalDate.parse(valor).atStartOfDay();
        } catch (DateTimeParseException eFecha) {
            try {
                return LocalDateTime.parse(valor);
            } catch (DateTimeParseException eFechaHora) {
                return null;
            }
        }
    }

    /**
     * Exporta el reporte al formato especificado
     */
    private byte[] exportarReporte(JasperPrint jasperPrint, String formato) throws Exception {
        
        String formatoUpper = formato != null ? formato.toUpperCase() : "PDF";
        
        switch (formatoUpper) {
            case "PDF":
                return JasperExportManager.exportReportToPdf(jasperPrint);
                
            case "EXCEL":
            case "XLS":
            case "XLSX":
                return exportarExcel(jasperPrint);
                
            case "HTML":
                return exportarHtml(jasperPrint);

            // Aditivo (API-PASE-A-PLAZO-VENCIDO.md §8, 2026-09-30): PDF, EXCEL y HTML no cambian.
            case "DOCX":
                return exportarDocx(jasperPrint);

            default:
                LOGGER.log(Level.WARNING, "Formato no soportado: {0}, usando PDF", formato);
                return JasperExportManager.exportReportToPdf(jasperPrint);
        }
    }
    
    /**
     * Exporta el reporte a formato Excel
     */
    private byte[] exportarExcel(JasperPrint jasperPrint) throws Exception {
        
        ByteArrayOutputStream outputStream = new ByteArrayOutputStream();
        
        JRXlsxExporter exporter = new JRXlsxExporter();
        exporter.setExporterInput(new SimpleExporterInput(jasperPrint));
        exporter.setExporterOutput(new SimpleOutputStreamExporterOutput(outputStream));
        
        SimpleXlsxReportConfiguration configuration = new SimpleXlsxReportConfiguration();
        configuration.setOnePagePerSheet(false);
        configuration.setDetectCellType(true);
        configuration.setCollapseRowSpan(false);
        
        exporter.setConfiguration(configuration);
        exporter.exportReport();
        
        return outputStream.toByteArray();
    }
    
    /**
     * Exporta el reporte a formato Word (.docx). Aditivo: solo se agrega este método y el
     * {@code case "DOCX"} de {@link #exportarReporte}; PDF, EXCEL y HTML no se tocan
     * (API-PASE-A-PLAZO-VENCIDO.md §8).
     */
    private byte[] exportarDocx(JasperPrint jasperPrint) throws Exception {
        ByteArrayOutputStream outputStream = new ByteArrayOutputStream();

        JRDocxExporter exporter = new JRDocxExporter();
        exporter.setExporterInput(new SimpleExporterInput(jasperPrint));
        exporter.setExporterOutput(new SimpleOutputStreamExporterOutput(outputStream));
        exporter.exportReport();

        return outputStream.toByteArray();
    }

    /**
     * Exporta el reporte a formato HTML
     */
    private byte[] exportarHtml(JasperPrint jasperPrint) throws Exception {
        ByteArrayOutputStream outputStream = new ByteArrayOutputStream();
        
        HtmlExporter exporter = new HtmlExporter();
        exporter.setExporterInput(new SimpleExporterInput(jasperPrint));
        exporter.setExporterOutput(new SimpleHtmlExporterOutput(outputStream));
        exporter.exportReport();
        
        return outputStream.toByteArray();
    }
    
    /**
     * Valida que el módulo sea válido
     */
    public boolean esModuloValido(String modulo) {
        return modulo != null && 
               (modulo.equals("cnt") || modulo.equals("tsr") || modulo.equals("crd") || 
                modulo.equals("cxc") || modulo.equals("cxp") || modulo.equals("rhh"));
    }
}
