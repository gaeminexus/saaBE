package com.saa.ejb.sri.serviceImpl;

import java.io.ByteArrayOutputStream;
import java.io.StringWriter;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.YearMonth;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Base64;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;

import javax.xml.stream.XMLOutputFactory;
import javax.xml.stream.XMLStreamWriter;

import com.saa.basico.util.IncomeException;
import com.saa.ejb.sri.service.GeneradorAtsService;
import com.saa.ejb.sri.service.dto.AirAts;
import com.saa.ejb.sri.service.dto.AnuladoAts;
import com.saa.ejb.sri.service.dto.CompraAts;
import com.saa.ejb.sri.service.dto.CompraExcluidaAts;
import com.saa.ejb.sri.service.dto.DetalleAts;
import com.saa.ejb.sri.service.dto.ResultadoGeneracionAts;
import com.saa.ejb.sri.service.dto.VentaAts;
import com.saa.model.cxc.Establecimiento;
import com.saa.model.cxc.Facturador;
import com.saa.model.cxc.DetalleRetencionV2;
import com.saa.model.cxc.NotaCredito;
import com.saa.model.cxc.NotaDebito;
import com.saa.model.cxc.Factura;
import com.saa.model.cxc.RetencionV2;
import com.saa.model.cxp.FacturaCompra;
import com.saa.model.cxp.LiquidacionCompraCompra;
import com.saa.model.cxp.NotaCreditoCompra;
import com.saa.model.cxp.NotaDebitoCompra;
import com.saa.ejb.sri.util.TextoAts;
import com.saa.model.tsr.Titular;
import com.saa.rubros.Estado;
import com.saa.rubros.Rubros;
import com.saa.rubros.TipoIdentificacion;

import jakarta.ejb.EJB;
import jakarta.ejb.Stateless;
import jakarta.persistence.EntityManager;
import jakarta.persistence.PersistenceContext;
import jakarta.persistence.Query;
import jakarta.persistence.TypedQuery;

/**
 * Implementación de {@link GeneradorAtsService}. Ver el javadoc de la interfaz para el alcance
 * (qué genera y qué no) y docs/logica-negocio/sri/LEVANTAMIENTO-ATS-103-104.md §10 para el
 * contrato completo, incluida la limitación de {@code &lt;anulados&gt;} (no se puede distinguir
 * una anulación interna de una baja hecha en el portal del SRI — se documenta ahí, no aquí).
 *
 * <p><b>Estructura y nombres de elementos del XML del ATS</b> (raíz {@code &lt;iva&gt;},
 * {@code &lt;compras&gt;/&lt;detalleCompras&gt;}, {@code &lt;ventas&gt;/&lt;detalleVentas&gt;},
 * {@code &lt;anulados&gt;/&lt;detalleAnulados&gt;}) vienen del esquema público del ATS que el
 * SRI usa desde hace años — no cambian por instalación, a diferencia de las Tablas de catálogo
 * (2,4,5,11,13,14,20,21) que sí varían y de las que este documento solo tiene verificadas
 * 2,4,5,11,14 (§3.6). Nunca se validó contra el XSD oficial ni contra el validador del SRI: no
 * enviar un ATS real generado por este servicio sin esa prueba primero.</p>
 */
@Stateless
public class GeneradorAtsServiceImpl implements GeneradorAtsService {

    @PersistenceContext
    private EntityManager em;

    // ÍTEM 31 (2026-09-11): para derivar tipoCliente desde el rubro 35 (Tipo de Persona) cuando
    // tipoProveedorAts (Tabla 14) está vacío -- ver resolverTipoClienteVenta.
    @EJB
    private com.saa.basico.ejb.DetalleRubroService detalleRubroService;

    // C37 / D-126 (2026-11-19): un documento de compra sin codSustento guardado se declara con lo que da
    // la regla (sin guardarlo); si ni la regla lo resuelve, el ATS no se genera -ver sustentoParaAts-.
    @EJB
    private com.saa.ejb.cxp.service.SustentoTributarioService sustentoTributarioService;

    private static final int MAX_BYTES_ZIP = 8 * 1024 * 1024;

    /**
     * Tabla 4/5 del catálogo ATS (CATALOGO-ATS.md §4): sustentos válidos por tipo de
     * comprobante, solo los cuatro tipos de {@code &lt;compras&gt;} de esta empresa. Claves en
     * formato de 2 dígitos ("01","03","04","05"), igual que se graba {@code tipoComprobante} en
     * este sistema (ver {@code LiquidacionCompraServiceImpl.writeInfoTributaria}, que pasa "03"
     * literal) -- el catálogo los lista sin cero a la izquierda ("1","3","4","5"), es solo
     * formato de la tabla, no un código distinto.
     */
    private static final Map<String, Set<String>> SUSTENTOS_VALIDOS_POR_COMPROBANTE;
    static {
        Map<String, Set<String>> m = new LinkedHashMap<String, Set<String>>();
        Set<String> facturaYNotas = new java.util.HashSet<String>(Arrays.asList(
                "01", "02", "03", "04", "05", "06", "07", "08", "09", "14", "15", "00"));
        Set<String> liquidacion = new java.util.HashSet<String>(Arrays.asList(
                "01", "02", "03", "04", "05", "06", "07", "08", "14", "15"));
        m.put("01", facturaYNotas); // Factura
        m.put("03", liquidacion);   // Liquidación de compra
        m.put("04", facturaYNotas); // Nota de crédito
        m.put("05", facturaYNotas); // Nota de débito
        SUSTENTOS_VALIDOS_POR_COMPROBANTE = m;
    }

    @Override
    public ResultadoGeneracionAts generarAts(Long idFacturador, int anio, int mes) throws Throwable {
        ArmadoAts a = armar(idFacturador, anio, mes, true);

        String nombreArchivoXml = String.format("AT%02d%04d.xml", mes, anio);
        String nombreArchivoZip = String.format("AT%02d%04d.zip", mes, anio);
        byte[] zip = empaquetar(nombreArchivoXml, a.xml);

        if (zip.length > MAX_BYTES_ZIP) {
            a.avisos.add("El ZIP generado pesa " + zip.length + " bytes, supera el máximo de "
                    + MAX_BYTES_ZIP + " (8 MB) que acepta el portal del SRI (§3.1). Este servicio "
                    + "no divide el período: hay que revisar el volumen antes de enviar.");
        }

        ResultadoGeneracionAts resultado = new ResultadoGeneracionAts();
        resultado.setNombreArchivo(nombreArchivoZip);
        resultado.setContenidoBase64(Base64.getEncoder().encodeToString(zip));
        resultado.setTamanoBytes(zip.length);
        resultado.setTotalCompras(a.compras.size());
        resultado.setTotalVentas(a.ventas.size());
        resultado.setTotalAnulados(a.anulados.size());
        resultado.setTotalVentasDeclarado(redondear(a.totalVentasDeclarado));
        resultado.setAvisos(a.avisos);

        System.out.println("✓ ATS generado: " + nombreArchivoZip + " | compras=" + a.compras.size()
                + " | ventas(agrupadas)=" + a.ventas.size() + " | anulados=" + a.anulados.size()
                + " | avisos=" + a.avisos.size());
        return resultado;
    }

    /**
     * Extracción pura de {@link #generarAts} (§3.2 de docs/logica-negocio/sri/API-DETALLE-ATS.md):
     * arma compras, ventas, anulados, retenciones y el XML del ATS, sin empaquetar el ZIP. La usan
     * tanto {@link #generarAts} como {@link #detalleAts} — así los avisos y los enlaces de retención
     * de la pantalla de detalle son exactamente los mismos que los del archivo.
     *
     * @param estricto	C37: true (archivo) detiene la generación si queda alguna compra sin codSustento;
     *					false (pantalla de detalle) la deja en avisos para que se pueda ver y corregir.
     */
    private ArmadoAts armar(Long idFacturador, int anio, int mes, boolean estricto) throws Throwable {
        System.out.println("=== generarAts | facturador=" + idFacturador + " | periodo=" + mes + "/" + anio + " ===");

        if (idFacturador == null) {
            throw new IncomeException("Debe indicar el facturador.");
        }
        if (mes < 1 || mes > 12) {
            throw new IncomeException("El mes debe estar entre 1 y 12.");
        }
        Facturador facturador = em.find(Facturador.class, idFacturador);
        if (facturador == null) {
            throw new IncomeException("No se encontró el facturador con ID: " + idFacturador);
        }
        if (facturador.getEmpresa() == null) {
            throw new IncomeException("El facturador " + idFacturador + " no tiene empresa asignada.");
        }
        Long idEmpresa = facturador.getEmpresa().getCodigo();

        YearMonth periodo = YearMonth.of(anio, mes);
        LocalDate desde = periodo.atDay(1);
        LocalDate hasta = periodo.atEndOfMonth();
        LocalDateTime desdeDT = desde.atStartOfDay();
        LocalDateTime hastaDT = hasta.atTime(23, 59, 59);

        List<String> avisos = new ArrayList<String>();

        // Tabla 1 (CATALOGO-ATS.md §2): un facturador RIMPE semestral declara el ATS por
        // SEMESTRE, no por mes -- Mes solo puede ser "06" o "12" para ese régimen. Este
        // generador siempre arma un período mensual; si el facturador es RIMPE, hay que
        // confirmar el régimen exacto (semestral vs. no) antes de usar el mes tal cual.
        if (Long.valueOf(1L).equals(facturador.getRimpe())
                || Long.valueOf(1L).equals(facturador.getPopularRimpe())) {
            avisos.add("El facturador está marcado como RIMPE (rimpe=" + facturador.getRimpe()
                    + ", popularRimpe=" + facturador.getPopularRimpe() + "). Si el régimen es RIMPE "
                    + "semestral, el ATS se declara por semestre, no por mes (Mes solo admite '06' o "
                    + "'12') — este generador siempre arma un período mensual; confirmar el régimen "
                    + "exacto con contabilidad antes de usar este ZIP para ese caso.");
        }

        List<LineaCompra> compras = new ArrayList<LineaCompra>();
        compras.addAll(comprasFacturaCompra(idEmpresa, desde, hasta, desdeDT, hastaDT, avisos));
        compras.addAll(comprasLiquidacion(idEmpresa, desde, hasta, desdeDT, hastaDT, avisos));
        compras.addAll(comprasNotaCredito(idEmpresa, desde, hasta, desdeDT, hastaDT, avisos));
        compras.addAll(comprasNotaDebito(idEmpresa, desde, hasta, desdeDT, hastaDT, avisos));

        // C37 (2026-11-19): el ATS de junio 2025 lo rechazó el SRI («codSustento contiene un valor
        // incorrecto») porque writeDetalleCompra escribía codSustento vacío. Cada compras* ya intentó
        // la regla (sustentoParaAts); lo que siga vacío detiene la generación con la lista.
        List<String> sinSustento = new ArrayList<String>();
        for (LineaCompra c : compras) {
            if (c.codSustento == null || c.codSustento.trim().isEmpty()) {
                sinSustento.add(c.origen + " " + c.idDocumento + " (" + nvl(c.establecimiento, "") + "-"
                        + nvl(c.puntoEmision, "") + "-" + nvl(c.secuencial, "") + ")");
            }
        }
        if (!sinSustento.isEmpty()) {
            String mensaje = sinSustento.size() + " documento(s) de compra de " + String.format("%02d/%04d", mes, anio)
                    + " sin codSustento (Tabla 5) y sin poder resolverlo con la regla D-126: "
                    + String.join(", ", sinSustento) + ". Corregirlos con PUT /rest/{fctc|lqcc|ntcc|ntdc}/sustento/{id}"
                    + " antes de generar el ATS: el SRI rechaza un codSustento vacío.";
            if (estricto) {
                throw new IncomeException("No se generó el ATS: " + mensaje);
            }
            avisos.add(0, "⛔ " + mensaje);
        }

        // ÍTEM 13 (docs/logica-negocio/sri/PLAN-ATS-AJUSTES-2026-09-15.md §3): las facturas de
        // intermediario ya están excluidas de `compras` (comprasFacturaCompra), pero hacen falta
        // acá -- ANTES de cargar el mapa de retenciones -- para poder avisar si alguna quedó con
        // una retención enlazada que ya no se va a declarar en ningún lado.
        List<FacturaCompra> facturasIntermediario =
                facturasIntermediarioDelPeriodo(idEmpresa, desde, hasta, desdeDT, hastaDT);

        List<LineaVenta> ventas = agruparVentas(idEmpresa, desdeDT, hastaDT, avisos);
        asignarRetencionesRecibidas(idEmpresa, desdeDT, hastaDT, ventas, avisos);

        // ÍTEM 5 del encargo 2026-09-09, extendido por el ÍTEM 11 (2026-09-15): retenciones de
        // compra (PGS.RCV2/DRC2), enlazadas por autorización + número del documento sustento
        // (antes sólo autorización -- una nota de venta preimpresa comparte autorización con el
        // resto de su talonario, ver PLAN-RETENCION-SOBRE-NOTA-DE-VENTA.md §1.5). Se calcula ANTES
        // de generarXml para que writeDetalleCompra sólo tenga que buscar en el mapa. Ver
        // DIAGNOSTICO-ATS-RECHAZADO-VALIDADOR.md §A.2/§A.3.
        //
        // Las autorizaciones de las facturas de intermediario ENTRAN acá también -- si no, una
        // retención enlazada a una de ellas ni se cargaría, y el aviso del ÍTEM 13b no tendría
        // nada que encontrar.
        java.util.Set<String> autorizacionesCompra = new java.util.HashSet<String>();
        for (LineaCompra c : compras) {
            if (c.autorizacion != null && !c.autorizacion.trim().isEmpty()) {
                autorizacionesCompra.add(c.autorizacion);
            }
        }
        for (FacturaCompra fi : facturasIntermediario) {
            if (fi.getAutorizacion() != null && !fi.getAutorizacion().trim().isEmpty()) {
                autorizacionesCompra.add(fi.getAutorizacion());
            }
        }
        Map<String, RetencionInfo> retencionesCompra = cargarRetencionesCompra(idFacturador, autorizacionesCompra, avisos);

        // Claves de `retencionesCompra` que SÍ quedaron enlazadas a algo -- una compra declarada
        // (writeDetalleCompra las agrega dentro de generarXml) o, acá mismo, una factura de
        // intermediario excluida. Lo que sobre al terminar se avisa como "no enlazada" (ÍTEM 11c).
        java.util.Set<String> clavesRetencionUsadas = new java.util.HashSet<String>();

        // ÍTEM 13b: factura de intermediario con una retención enlazada -- esa retención se queda
        // sin ningún documento donde declararse (la factura está excluida a propósito). Se marca
        // usada para que NO dispare además el aviso genérico de "no enlazada" del ÍTEM 11c.
        for (FacturaCompra fi : facturasIntermediario) {
            if (fi.getAutorizacion() == null || fi.getAutorizacion().trim().isEmpty()) {
                continue;
            }
            String clave = fi.getAutorizacion() + "|" + com.saa.ejb.cxc.util.NumeroDocumentoSri.normalizarA15(
                    fi.getNumEstablecimiento(), fi.getNumPtoEmision(), fi.getSecuencial());
            RetencionInfo ret = retencionesCompra.get(clave);
            if (ret != null) {
                clavesRetencionUsadas.add(clave);
                avisos.add("Factura de intermediario " + fi.getId() + " excluida del ATS tiene la "
                        + "retención " + nvl(ret.numeroRetencion, "") + ": no se declara. Revisar con "
                        + "el contador.");
            }
        }

        // ÍTEM 8 del encargo 2026-09-09: <anulados> declara los secuenciales que EMITIMOS
        // NOSOTROS y anulamos -- nunca los de un documento que nos emitió un proveedor. Las 4
        // entidades de compra (FacturaCompra, LiquidacionCompraCompra, NotaCreditoCompra,
        // NotaDebitoCompra) NO van acá: eso es lo que hacía que AT082026 declarara 18 anulados con
        // 8 de ellos con <autorizacion></autorizacion> vacía (inválido). Sólo las 3 de venta.
        List<LineaAnulado> anulados = new ArrayList<LineaAnulado>();
        anulados.addAll(anuladosDe("Factura", "d.facturador.empresa.codigo", idEmpresa, desdeDT, hastaDT,
                "Factura", avisos));
        anulados.addAll(anuladosDe("NotaCredito", "d.facturador.empresa.codigo", idEmpresa, desdeDT, hastaDT,
                "Nota de crédito", avisos));
        anulados.addAll(anuladosDe("NotaDebito", "d.facturador.empresa.codigo", idEmpresa, desdeDT, hastaDT,
                "Nota de débito", avisos));
        if (!anulados.isEmpty()) {
            avisos.add("<anulados> incluye " + anulados.size() + " documento(s) anulados internamente "
                    + "en el sistema durante el período. NO se puede distinguir una anulación interna "
                    + "de una baja hecha por el portal del SRI en línea (el modelo no tiene ese dato, "
                    + "ver §10) — revisar la lista antes de enviar: si alguno ya fue dado de baja "
                    + "directamente en el portal del SRI, el SRI lo rechazará por duplicado.");
        }

        double totalVentasDeclarado = 0.0;
        for (LineaVenta v : ventas) {
            totalVentasDeclarado += v.baseGravada + v.base0 + v.baseNoObjeto;
        }

        String xml = generarXml(facturador, periodo, compras, ventas, anulados, totalVentasDeclarado,
                retencionesCompra, clavesRetencionUsadas, avisos);

        return new ArmadoAts(facturador, periodo, compras, ventas, anulados, facturasIntermediario,
                retencionesCompra, clavesRetencionUsadas, totalVentasDeclarado, xml, avisos);
    }

    @Override
    public DetalleAts detalleAts(Long idFacturador, int anio, int mes) throws Throwable {
        System.out.println("=== detalleAts | facturador=" + idFacturador + " | periodo=" + mes + "/" + anio + " ===");
        ArmadoAts a = armar(idFacturador, anio, mes, false);

        DetalleAts detalle = new DetalleAts();
        detalle.setNombreArchivo(String.format("AT%02d%04d.xml", mes, anio));
        detalle.setAnio(anio);
        detalle.setMes(mes);

        List<CompraAts> compras = new ArrayList<CompraAts>();
        DetalleAts.TotalesCompras totalesCompras = new DetalleAts.TotalesCompras();
        for (LineaCompra c : a.compras) {
            CompraAts dto = mapearCompra(c, a.retencionesCompra);
            compras.add(dto);
            acumularTotalesCompras(totalesCompras, dto);
        }
        detalle.setCompras(compras);
        detalle.setTotalesCompras(totalesCompras);

        List<VentaAts> ventas = new ArrayList<VentaAts>();
        DetalleAts.TotalesVentas totalesVentas = new DetalleAts.TotalesVentas();
        for (LineaVenta v : a.ventas) {
            VentaAts dto = mapearVenta(v);
            ventas.add(dto);
            acumularTotalesVentas(totalesVentas, dto);
        }
        detalle.setVentas(ventas);
        detalle.setTotalesVentas(totalesVentas);

        List<AnuladoAts> anulados = new ArrayList<AnuladoAts>();
        for (LineaAnulado an : a.anulados) {
            anulados.add(mapearAnulado(an));
        }
        detalle.setAnulados(anulados);

        List<CompraExcluidaAts> excluidas = new ArrayList<CompraExcluidaAts>();
        for (FacturaCompra fi : a.facturasIntermediario) {
            excluidas.add(mapearExcluida(fi, a.retencionesCompra));
        }
        detalle.setExcluidas(excluidas);

        // Mismo recorrido que el aviso "no quedó enlazada" de generarXml (§4.2 del contrato).
        List<DetalleAts.RetencionNoEnlazada> noEnlazadas = new ArrayList<DetalleAts.RetencionNoEnlazada>();
        for (Map.Entry<String, RetencionInfo> entrada : a.retencionesCompra.entrySet()) {
            if (a.clavesRetencionUsadas.contains(entrada.getKey())) {
                continue;
            }
            RetencionInfo ret = entrada.getValue();
            String[] partes = entrada.getKey().split("\\|", 2);
            String autorizacion = partes.length > 0 ? partes[0] : "";
            String numDocSustento = partes.length > 1 ? partes[1] : "";
            DetalleAts.RetencionNoEnlazada rne = new DetalleAts.RetencionNoEnlazada();
            rne.setNumeroRetencion(nvl(ret.numeroRetencion, ""));
            rne.setDocumentoSustento(nvl(ret.numDocRetenOriginal, numDocSustento));
            rne.setAutorizacion(autorizacion);
            noEnlazadas.add(rne);
        }
        detalle.setRetencionesNoEnlazadas(noEnlazadas);

        detalle.setTotalVentasDeclarado(comoDeclarado(a.totalVentasDeclarado));
        detalle.setAvisos(a.avisos);
        return detalle;
    }

    // =====================================================================
    // detalleAts — mapeo de las estructuras internas a los DTO (§4 del contrato)
    // =====================================================================

    /** §3.4: todo monto del detalle se declara como lo vería el SRI (Math.abs + 2 decimales). */
    private double comoDeclarado(double valor) {
        return Double.parseDouble(formatDecimal(valor));
    }

    private CompraAts mapearCompra(LineaCompra c, Map<String, RetencionInfo> retencionesCompra) {
        String claveRetencion = claveRetencion(c);
        RetencionInfo ret = claveRetencion != null ? retencionesCompra.get(claveRetencion) : null;

        CompraAts dto = new CompraAts();
        dto.setOrigen(c.origen);
        dto.setIdDocumento(c.idDocumento);
        dto.setTipoComprobante(c.tipoComprobante);
        dto.setCodSustento(c.codSustento);
        dto.setTpIdProv(tipoIdentificacionCompra(c.titular));
        dto.setIdProv(nvl(c.titular.getIdentificacion(), ""));
        String razonSocial = c.titular.getRazonSocial();
        dto.setProveedor((razonSocial != null && !razonSocial.trim().isEmpty())
                ? razonSocial : nvl(c.titular.getNombre(), ""));
        dto.setEstablecimiento(nvl(c.establecimiento, ""));
        dto.setPuntoEmision(nvl(c.puntoEmision, ""));
        dto.setSecuencial(nvl(c.secuencial, ""));
        dto.setNumeroDocumento(nvl(c.establecimiento, "") + "-" + nvl(c.puntoEmision, "") + "-" + nvl(c.secuencial, ""));
        dto.setAutorizacion(nvl(c.autorizacion, ""));
        dto.setFechaEmision(c.fechaEmision);
        dto.setFechaRegistro(c.fechaRegistro != null ? c.fechaRegistro : c.fechaEmision);
        dto.setFechaRegistroCapturada(c.fechaRegistro != null);

        double baseNoGraIva = comoDeclarado(c.baseNoObjeto);
        double baseImponible = comoDeclarado(c.base0);
        double baseImpGrav = comoDeclarado(c.baseGravada);
        double baseImpExe = comoDeclarado(c.baseExenta);
        double montoIce = comoDeclarado(c.montoIce);
        double montoIva = comoDeclarado(c.montoIva);
        dto.setBaseNoGraIva(baseNoGraIva);
        dto.setBaseImponible(baseImponible);
        dto.setBaseImpGrav(baseImpGrav);
        dto.setBaseImpExe(baseImpExe);
        dto.setMontoIce(montoIce);
        dto.setMontoIva(montoIva);
        dto.setTotal(baseNoGraIva + baseImponible + baseImpGrav + baseImpExe + montoIce + montoIva);

        double valRetBien10 = comoDeclarado(ret != null ? ret.valRetBien10 : 0.0);
        double valRetServ20 = comoDeclarado(ret != null ? ret.valRetServ20 : 0.0);
        double valorRetBienes = comoDeclarado(ret != null ? ret.valorRetBienes : 0.0);
        double valRetServ50 = comoDeclarado(ret != null ? ret.valRetServ50 : 0.0);
        double valorRetServicios = comoDeclarado(ret != null ? ret.valorRetServicios : 0.0);
        double valRetServ100 = comoDeclarado(ret != null ? ret.valRetServ100 : 0.0);
        dto.setValRetBien10(valRetBien10);
        dto.setValRetServ20(valRetServ20);
        dto.setValorRetBienes(valorRetBienes);
        dto.setValRetServ50(valRetServ50);
        dto.setValorRetServicios(valorRetServicios);
        dto.setValRetServ100(valRetServ100);
        dto.setRetencionIva(valRetBien10 + valRetServ20 + valorRetBienes + valRetServ50
                + valorRetServicios + valRetServ100);

        // Air: DetalleAir ya guarda strings formateados (formatDecimal con Math.abs) -- se
        // convierten con Double.parseDouble, sin volver a pasar por comoDeclarado (§4.3).
        List<AirAts> airList = new ArrayList<AirAts>();
        double retencionRenta = 0.0;
        if (ret != null) {
            for (DetalleAir air : ret.airLineas) {
                double valRetAir = Double.parseDouble(air.valRetAir);
                AirAts airDto = new AirAts();
                airDto.setCodRetAir(air.codRetAir);
                airDto.setBaseImpAir(Double.parseDouble(air.baseImpAir));
                airDto.setPorcentajeAir(Double.parseDouble(air.porcentajeAir));
                airDto.setValRetAir(valRetAir);
                airList.add(airDto);
                retencionRenta += valRetAir;
            }
        }
        dto.setAir(airList);
        dto.setRetencionRenta(retencionRenta);

        if (ret != null) {
            dto.setNumeroRetencion(nvl(ret.estabRetencion1, "") + "-" + nvl(ret.ptoEmiRetencion1, "")
                    + "-" + nvl(ret.secRetencion1, ""));
            dto.setAutorizacionRetencion(ret.autRetencion1);
            dto.setFechaRetencion(ret.fechaEmiRet1);
        }

        List<String> formasPago = formasPagoDeclarables(c, ret);
        dto.setFormasPago(formasPago);
        double totalDocumento = c.base0 + c.baseNoObjeto + c.baseExenta + c.baseGravada + c.montoIva + c.montoIce;
        dto.setFormasPagoDeclaradas(totalDocumento > 500.0 && !formasPago.isEmpty()
                && !"NOTA_CREDITO".equals(c.origen));

        return dto;
    }

    private VentaAts mapearVenta(LineaVenta v) {
        VentaAts dto = new VentaAts();
        dto.setTpIdCliente(tipoIdentificacionVenta(v.titular));
        dto.setIdCliente(nvl(v.titular.getIdentificacion(), ""));
        String razonSocial = v.titular.getRazonSocial();
        dto.setCliente((razonSocial != null && !razonSocial.trim().isEmpty())
                ? razonSocial : nvl(v.titular.getNombre(), ""));
        dto.setTipoComprobante(v.tipoComprobante);
        dto.setNumeroComprobantes(v.numeroComprob);
        dto.setIdsDocumento(new ArrayList<Long>(v.idsDocumento));
        // baseNoGraIva SIEMPRE 0 -- el XML escribe "0.00" fijo (writeDetalleVenta, §4.4).
        dto.setBaseNoGraIva(0.0);
        dto.setBaseImponible(comoDeclarado(v.base0));
        dto.setBaseImpGrav(comoDeclarado(v.baseGravada));
        dto.setMontoIva(comoDeclarado(v.montoIva));
        dto.setMontoIce(comoDeclarado(v.montoIce));
        dto.setValorRetIva(comoDeclarado(v.valRetIva));
        dto.setValorRetRenta(comoDeclarado(v.valRetRenta));
        return dto;
    }

    private AnuladoAts mapearAnulado(LineaAnulado a) {
        AnuladoAts dto = new AnuladoAts();
        dto.setTipoComprobante(nvl(a.tipoComprobante, ""));
        dto.setEstablecimiento(nvl(a.establecimiento, ""));
        dto.setPuntoEmision(nvl(a.puntoEmision, ""));
        dto.setSecuencial(nvl(a.secuencial, ""));
        dto.setAutorizacion(nvl(a.autorizacion, ""));
        return dto;
    }

    /** §4.5: una por factura de intermediario; numeroRetencion sólo si quedó enlazada (ÍTEM 13b). */
    private CompraExcluidaAts mapearExcluida(FacturaCompra fi, Map<String, RetencionInfo> retencionesCompra) {
        CompraExcluidaAts dto = new CompraExcluidaAts();
        dto.setIdDocumento(fi.getId());
        dto.setTipoComprobante(fi.getTipoComprobante());
        dto.setIdProv(nvl(fi.getTitular().getIdentificacion(), ""));
        String razonSocial = fi.getTitular().getRazonSocial();
        dto.setProveedor((razonSocial != null && !razonSocial.trim().isEmpty())
                ? razonSocial : nvl(fi.getTitular().getNombre(), ""));
        dto.setNumeroDocumento(nvl(fi.getNumEstablecimiento(), "") + "-" + nvl(fi.getNumPtoEmision(), "")
                + "-" + nvl(fi.getSecuencial(), ""));
        dto.setFechaEmision(fi.getFecha() != null ? fi.getFecha().toLocalDate() : null);
        double subtotal = nvl(fi.getSubtotal(), 0.0);
        double montoIva = nvl(fi.getvIVA(), 0.0);
        dto.setSubtotal(comoDeclarado(subtotal));
        dto.setMontoIva(comoDeclarado(montoIva));
        Double total = fi.getTotal();
        dto.setTotal(comoDeclarado(total != null ? total.doubleValue() : subtotal + montoIva));
        dto.setMotivo("INTERMEDIARIO");
        if (fi.getAutorizacion() != null && !fi.getAutorizacion().trim().isEmpty()) {
            String clave = fi.getAutorizacion() + "|" + com.saa.ejb.cxc.util.NumeroDocumentoSri.normalizarA15(
                    fi.getNumEstablecimiento(), fi.getNumPtoEmision(), fi.getSecuencial());
            RetencionInfo ret = retencionesCompra.get(clave);
            if (ret != null) {
                dto.setNumeroRetencion(nvl(ret.numeroRetencion, ""));
            }
        }
        return dto;
    }

    private void acumularTotalesCompras(DetalleAts.TotalesCompras t, CompraAts c) {
        t.setCantidad(t.getCantidad() + 1);
        t.setBaseNoGraIva(t.getBaseNoGraIva() + c.getBaseNoGraIva());
        t.setBaseImponible(t.getBaseImponible() + c.getBaseImponible());
        t.setBaseImpGrav(t.getBaseImpGrav() + c.getBaseImpGrav());
        t.setBaseImpExe(t.getBaseImpExe() + c.getBaseImpExe());
        t.setMontoIce(t.getMontoIce() + c.getMontoIce());
        t.setMontoIva(t.getMontoIva() + c.getMontoIva());
        t.setTotal(t.getTotal() + c.getTotal());
        t.setRetencionIva(t.getRetencionIva() + c.getRetencionIva());
        t.setRetencionRenta(t.getRetencionRenta() + c.getRetencionRenta());
    }

    private void acumularTotalesVentas(DetalleAts.TotalesVentas t, VentaAts v) {
        t.setCantidadLineas(t.getCantidadLineas() + 1);
        t.setNumeroComprobantes(t.getNumeroComprobantes() + v.getNumeroComprobantes());
        t.setBaseImponible(t.getBaseImponible() + v.getBaseImponible());
        t.setBaseImpGrav(t.getBaseImpGrav() + v.getBaseImpGrav());
        t.setMontoIva(t.getMontoIva() + v.getMontoIva());
        t.setMontoIce(t.getMontoIce() + v.getMontoIce());
        t.setValorRetIva(t.getValorRetIva() + v.getValorRetIva());
        t.setValorRetRenta(t.getValorRetRenta() + v.getValorRetRenta());
    }

    // =====================================================================
    // <compras> — una consulta por tabla, unificadas en LineaCompra
    // =====================================================================

    /**
     * ÍTEM 34 (2026-09-11). SUBTOTAL de las cuatro entidades de compra es {@code <totalSinImpuestos>}
     * del XML del SRI -- confirmado en {@code ProcesoCargaDocumentosServiceImpl} para las cuatro
     * (líneas 1546 FacturaCompra, 2646 NotaCreditoCompra, 2770 NotaDebitoCompra, 2878
     * LiquidacionCompraCompra: las cuatro llaman a {@code setSubtotal} con el mismo valor
     * {@code totalSinImpuestos}, misma semántica -- no se asumió, se verificó antes de aplicar el
     * arreglo en bloque). Ese total YA INCLUYE la porción al 0%; SUBCERO no es un monto aparte
     * que se suma, es esa misma porción que hay que RESTAR para aislar la base gravada. El
     * defecto: se usaba SUBTOTAL entero como base gravada y SUBCERO aparte, contando el 0% dos
     * veces. Medido en las 8 facturas de Empresa Eléctrica Quito (1790053881001, agosto 2026):
     * diferencia de <b>+7,23 exacta en las ocho</b> contra su propia columna Base IVA 0% (ver
     * DIAGNOSTICO-ATS-BASES-Y-RETENCIONES.md §2). <b>Base gravada = SUBTOTAL − SUBCERO − SUBNOOBJ −
     * SUBEXENT</b> (BE-4/BE-6, 2026-09-21): cada una es una columna aparte que SUBCERO no incluye y
     * SUBTOTAL sí, y cada una tiene su propio elemento del ATS (baseImponible, baseNoGraIva, baseImpExe).
     * <b>SUBTOTAL5 y SUBTOTAL8 NO se restan</b>: el ATS no tiene elemento para el 5% ni el 8%, esas bases
     * van dentro de baseImpGrav ("tarifa IVA diferente de 0%", Catalogo_ATS.xls); si se restaran
     * desaparecerían del anexo. Con las columnas nuevas en 0 es la fórmula de siempre.
     * <p>
     * <b>ÍTEM 12 (2026-09-15, docs/logica-negocio/sri/PLAN-ATS-AJUSTES-2026-09-15.md §2): esta
     * fórmula NO vale para toda {@code LiquidacionCompraCompra} (PGS.LQCC).</b> La verificación de
     * arriba sólo cubrió la carga por XML. Pero {@code PGS.LQCC} tiene un segundo origen:
     * {@code LiquidacionCompraServiceImpl.crearDocumentoCxp} (línea 813) copia el subtotal desde
     * {@code CBR.LQCS}, donde la pantalla graba {@code subtotal = subtotalGravado}
     * ({@code liquidaciones.component.ts:661} del FE) y el XML que se emite arma
     * {@code totalSinImpuestos = SUBTOTAL + SUBCERO} ({@code LiquidacionCompraServiceImpl:1035}).
     * Para esas (una {@code LiquidacionCompra} de {@code CBR.LQCS} la referencia por
     * {@code documentoCxp}/{@code LQCSLQCC}), SUBTOTAL YA ES la base gravada: no se le resta
     * SUBCERO, y este método ni se llama (ver {@code comprasLiquidacion}).
     * <p>
     * Si SUBCERO + SUBNOOBJ + SUBEXENT &gt; SUBTOTAL (dato inconsistente), no se emite una base
     * negativa: se avisa con el documento y los cuatro valores, y la gravada queda en 0.00.
     */
    private double baseGravadaCompra(double subtotal, double subcero, double noObjeto, double exento,
            String etiquetaDocumento, Long idDocumento, List<String> avisos) {
        double base = subtotal - subcero - noObjeto - exento;
        if (base < 0.0) {
            avisos.add(etiquetaDocumento + " " + idDocumento + ": SUBCERO (" + formatDecimal(subcero)
                    + ") + SUBNOOBJ (" + formatDecimal(noObjeto) + ") + SUBEXENT (" + formatDecimal(exento)
                    + ") es mayor que SUBTOTAL ("
                    + formatDecimal(subtotal) + ") -- dato inconsistente. "
                    + "No se emite una base gravada negativa; se dejó en 0.00. Revisar el documento.");
            return 0.0;
        }
        return base;
    }

    /**
     * C37 / D-126 (2026-11-19): el codSustento que se declara. El guardado manda; si está vacío se
     * calcula con la regla (SustentoTributarioService.evaluarSustento: excepción de grupo, IVA y centro
     * de costo) SIN guardarlo -generar el ATS no cambia datos- y se avisa. Devuelve null solo si ni la
     * regla lo resuelve; entonces {@link #armar} detiene la generación con la lista.
     */
    private String sustentoParaAts(String tipoDocumento, Long idDocumento, String guardado, String etiqueta,
            String recursoRest, List<String> avisos) {
        if (guardado != null && !guardado.trim().isEmpty()) {
            return guardado;
        }
        try {
            com.saa.model.cxp.ResultadoSustento r = sustentoTributarioService.evaluarSustento(tipoDocumento, idDocumento);
            if (r != null && r.getSustento() != null) {
                avisos.add(etiqueta + " " + idDocumento + " sin codSustento guardado: se declaró " + r.getSustento()
                        + " con la regla D-126 (" + r.getRegla() + (r.getCentroCosto() != null ? ", centro "
                        + r.getCentroCosto() : "") + "), calculado al generar y no guardado. Guardarlo con PUT /rest/"
                        + recursoRest + "/sustento/" + idDocumento + " o con el SQL de C37."
                        + (r.getAviso() != null ? " " + r.getAviso() : ""));
                return r.getSustento();
            }
        } catch (Throwable e) {
            avisos.add(etiqueta + " " + idDocumento + ": falló el cálculo del codSustento con la regla D-126: "
                    + e.getMessage());
        }
        return null;
    }

    private List<LineaCompra> comprasFacturaCompra(Long idEmpresa, LocalDate desde, LocalDate hasta,
            LocalDateTime desdeDT, LocalDateTime hastaDT, List<String> avisos) {
        // ÍTEM 13 (docs/logica-negocio/sri/PLAN-ATS-AJUSTES-2026-09-15.md §3), pedido textual del
        // usuario: una factura marcada de intermediario al procesarla no se declara en el ATS.
        // FacturaCompra.esIntermediario (FCTCESIN) es NULLABLE -- nulo = no es intermediario, por
        // eso el filtro compara explícito contra 1 en vez de nvl/coalesce en JPQL (ya reventó una
        // vez, ver §36 del estado del equipo).
        TypedQuery<FacturaCompra> q = em.createQuery(
                "select f from FacturaCompra f where f.empresa.codigo = :idEmpresa "
                        + "and f.estado = :activo and f.titular is not null "
                        + "and (f.esIntermediario is null or f.esIntermediario <> 1) "
                        + "and ((f.fechaRegistroContable between :desde and :hasta) "
                        + "or (f.fechaRegistroContable is null and f.fecha between :desdeDT and :hastaDT)) "
                        + "order by f.fecha", FacturaCompra.class);
        q.setParameter("idEmpresa", idEmpresa);
        q.setParameter("activo", Long.valueOf(Estado.ACTIVO));
        q.setParameter("desde", desde);
        q.setParameter("hasta", hasta);
        q.setParameter("desdeDT", desdeDT);
        q.setParameter("hastaDT", hastaDT);
        List<LineaCompra> resultado = new ArrayList<LineaCompra>();
        for (FacturaCompra f : q.getResultList()) {
            double subtotal = nvl(f.getSubtotal(), 0.0), subcero = nvl(f.getSubcero(), 0.0);
            double noObjeto = nvl(f.getSubnoobj(), 0.0), exento = nvl(f.getSubexent(), 0.0);
            String sustento = sustentoParaAts(com.saa.ejb.cxp.service.SustentoTributarioService.FACTURA, f.getId(),
                    f.getSustentoTributario(), "Factura de compra", "fctc", avisos);
            resultado.add(new LineaCompra(f.getTipoComprobante(), f.getNumEstablecimiento(),
                    f.getNumPtoEmision(), f.getSecuencial(), f.getFecha() != null ? f.getFecha().toLocalDate() : null,
                    f.getAutorizacion(), f.getTitular(), sustento, f.getFechaRegistroContable(),
                    baseGravadaCompra(subtotal, subcero, noObjeto, exento, "Factura de compra", f.getId(), avisos), subcero,
                    noObjeto, exento,
                    nvl(f.getvIVA(), 0.0), nvl(f.getvICE(), 0.0),
                    formasPagoFacturaCompra(f.getId()), "FACTURA", f.getId()));
            if (f.getFechaRegistroContable() == null) {
                avisos.add("Factura de compra " + f.getId() + " sin fechaRegistro contable capturada: "
                        + "se usó la fecha de emisión como aproximación.");
            }
            validarSustentoContraComprobante(f.getTipoComprobante(), sustento,
                    f.getId(), "Factura de compra", avisos);
        }
        return resultado;
    }

    /**
     * ÍTEM 13b (docs/logica-negocio/sri/PLAN-ATS-AJUSTES-2026-09-15.md §3): facturas de
     * intermediario del período, mismo filtro de fecha que {@link #comprasFacturaCompra} pero
     * SIN el resto de condiciones de esa consulta -- acá no interesa si tienen sustento o cuenta
     * contable, sólo si existen, para poder avisar si alguna quedó con una retención enlazada que
     * ya no se va a declarar en ningún lado (esa factura está excluida de {@code <compras>}).
     */
    private List<FacturaCompra> facturasIntermediarioDelPeriodo(Long idEmpresa, LocalDate desde, LocalDate hasta,
            LocalDateTime desdeDT, LocalDateTime hastaDT) {
        TypedQuery<FacturaCompra> q = em.createQuery(
                "select f from FacturaCompra f where f.empresa.codigo = :idEmpresa "
                        + "and f.estado = :activo and f.titular is not null and f.esIntermediario = 1 "
                        + "and ((f.fechaRegistroContable between :desde and :hasta) "
                        + "or (f.fechaRegistroContable is null and f.fecha between :desdeDT and :hastaDT)) "
                        + "order by f.fecha", FacturaCompra.class);
        q.setParameter("idEmpresa", idEmpresa);
        q.setParameter("activo", Long.valueOf(Estado.ACTIVO));
        q.setParameter("desde", desde);
        q.setParameter("hasta", hasta);
        q.setParameter("desdeDT", desdeDT);
        q.setParameter("hastaDT", hastaDT);
        return q.getResultList();
    }

    private List<LineaCompra> comprasLiquidacion(Long idEmpresa, LocalDate desde, LocalDate hasta,
            LocalDateTime desdeDT, LocalDateTime hastaDT, List<String> avisos) {
        TypedQuery<LiquidacionCompraCompra> q = em.createQuery(
                "select l from LiquidacionCompraCompra l where l.empresa.codigo = :idEmpresa "
                        + "and l.estado = :activo and l.titular is not null "
                        + "and ((l.fechaRegistroContable between :desde and :hasta) "
                        + "or (l.fechaRegistroContable is null and l.fecha between :desdeDT and :hastaDT)) "
                        + "order by l.fecha", LiquidacionCompraCompra.class);
        q.setParameter("idEmpresa", idEmpresa);
        q.setParameter("activo", Long.valueOf(Estado.ACTIVO));
        q.setParameter("desde", desde);
        q.setParameter("hasta", hasta);
        q.setParameter("desdeDT", desdeDT);
        q.setParameter("hastaDT", hastaDT);
        List<LiquidacionCompraCompra> liquidaciones = q.getResultList();

        // ÍTEM 12 (docs/logica-negocio/sri/PLAN-ATS-AJUSTES-2026-09-15.md §2): una LQCC es
        // EMITIDA por ASOPREP si alguna LiquidacionCompra (CBR.LQCS) la referencia en
        // documentoCxp (LQCSLQCC) -- para esas, SUBTOTAL ya es la base gravada, sin restar
        // SUBCERO (ver javadoc de baseGravadaCompra). Se distingue por el dato, no por una
        // marca nueva: una sola consulta con los ids del resultado. Lista vacía → sin
        // consultar, "in :ids" con lista vacía revienta.
        Set<Long> emitidas = new java.util.HashSet<Long>();
        if (!liquidaciones.isEmpty()) {
            List<Long> ids = new ArrayList<Long>();
            for (LiquidacionCompraCompra l : liquidaciones) {
                ids.add(l.getId());
            }
            emitidas.addAll(em.createQuery(
                    "select l.documentoCxp.id from LiquidacionCompra l where l.documentoCxp.id in :ids",
                    Long.class).setParameter("ids", ids).getResultList());
        }

        List<LineaCompra> resultado = new ArrayList<LineaCompra>();
        for (LiquidacionCompraCompra l : liquidaciones) {
            double subtotal = nvl(l.getSubtotal(), 0.0), subcero = nvl(l.getSubcero(), 0.0);
            boolean emitida = emitidas.contains(l.getId());
            double gravada = emitida ? subtotal
                    : baseGravadaCompra(subtotal, subcero, nvl(l.getSubnoobj(), 0.0), nvl(l.getSubexent(), 0.0),
                            "Liquidación de compra", l.getId(), avisos);
            String sustento = sustentoParaAts(com.saa.ejb.cxp.service.SustentoTributarioService.LIQUIDACION, l.getId(),
                    l.getSustentoTributario(), "Liquidación de compra", "lqcc", avisos);
            resultado.add(new LineaCompra(l.getTipoComprobante(), l.getNumEstablecimiento(),
                    l.getNumPtoEmision(), l.getSecuencial(), l.getFecha() != null ? l.getFecha().toLocalDate() : null,
                    l.getAutorizacion(), l.getTitular(), sustento, l.getFechaRegistroContable(),
                    gravada, subcero, nvl(l.getSubnoobj(), 0.0), nvl(l.getSubexent(), 0.0),
                    nvl(l.getvIVA(), 0.0), nvl(l.getvICE(), 0.0),
                    formasPagoLiquidacionCompra(l.getId()), "LIQUIDACION", l.getId()));
            if (l.getFechaRegistroContable() == null) {
                avisos.add("Liquidación de compra " + l.getId() + " sin fechaRegistro contable capturada: "
                        + "se usó la fecha de emisión como aproximación.");
            }
            validarSustentoContraComprobante(l.getTipoComprobante(), sustento,
                    l.getId(), "Liquidación de compra", avisos);
        }
        return resultado;
    }

    private List<LineaCompra> comprasNotaCredito(Long idEmpresa, LocalDate desde, LocalDate hasta,
            LocalDateTime desdeDT, LocalDateTime hastaDT, List<String> avisos) {
        TypedQuery<NotaCreditoCompra> q = em.createQuery(
                "select n from NotaCreditoCompra n where n.empresa.codigo = :idEmpresa "
                        + "and n.estado = :activo and n.titular is not null "
                        + "and ((n.fechaRegistroContable between :desde and :hasta) "
                        + "or (n.fechaRegistroContable is null and n.fecha between :desdeDT and :hastaDT)) "
                        + "order by n.fecha", NotaCreditoCompra.class);
        q.setParameter("idEmpresa", idEmpresa);
        q.setParameter("activo", Long.valueOf(Estado.ACTIVO));
        q.setParameter("desde", desde);
        q.setParameter("hasta", hasta);
        q.setParameter("desdeDT", desdeDT);
        q.setParameter("hastaDT", hastaDT);
        List<LineaCompra> resultado = new ArrayList<LineaCompra>();
        for (NotaCreditoCompra n : q.getResultList()) {
            // ÍTEM 28 (2026-09-10): NotaCreditoCompra no tiene tabla de formas de pago propia
            // (verificado: no existe FormaPagoNotaCreditoCompra en com.saa.model.cxp) -- lista
            // vacía, cae al respaldo de DRC2 en writeDetalleCompra.
            double subtotal = nvl(n.getSubtotal(), 0.0), subcero = nvl(n.getSubcero(), 0.0);
            String sustento = sustentoParaAts(com.saa.ejb.cxp.service.SustentoTributarioService.NOTA_CREDITO, n.getId(),
                    n.getSustentoTributario(), "Nota de crédito de compra", "ntcc", avisos);
            resultado.add(new LineaCompra(n.getTipoComprobante(), n.getNumEstablecimiento(),
                    n.getNumPtoEmision(), n.getSecuencial(), n.getFecha() != null ? n.getFecha().toLocalDate() : null,
                    n.getAutorizacion(), n.getTitular(), sustento, n.getFechaRegistroContable(),
                    baseGravadaCompra(subtotal, subcero, nvl(n.getSubnoobj(), 0.0), nvl(n.getSubexent(), 0.0),
                            "Nota de crédito de compra", n.getId(), avisos), subcero,
                    nvl(n.getSubnoobj(), 0.0), nvl(n.getSubexent(), 0.0),
                    nvl(n.getvIVA(), 0.0), nvl(n.getvICE(), 0.0),
                    java.util.Collections.<String>emptyList(), "NOTA_CREDITO", n.getId()));
            resultado.get(resultado.size() - 1).modificado = documentoModificado(n.getTipoDocModificado(),
                    n.getNumDocModificado(), n.getTitular(), idEmpresa,
                    "Nota de crédito de compra " + n.getId(), avisos);
            if (n.getFechaRegistroContable() == null) {
                avisos.add("Nota de crédito de compra " + n.getId() + " sin fechaRegistro contable "
                        + "capturada: se usó la fecha de emisión como aproximación.");
            }
            validarSustentoContraComprobante(n.getTipoComprobante(), sustento,
                    n.getId(), "Nota de crédito de compra", avisos);
        }
        return resultado;
    }

    private List<LineaCompra> comprasNotaDebito(Long idEmpresa, LocalDate desde, LocalDate hasta,
            LocalDateTime desdeDT, LocalDateTime hastaDT, List<String> avisos) {
        TypedQuery<NotaDebitoCompra> q = em.createQuery(
                "select n from NotaDebitoCompra n where n.empresa.codigo = :idEmpresa "
                        + "and n.estado = :activo and n.titular is not null "
                        + "and ((n.fechaRegistroContable between :desde and :hasta) "
                        + "or (n.fechaRegistroContable is null and n.fecha between :desdeDT and :hastaDT)) "
                        + "order by n.fecha", NotaDebitoCompra.class);
        q.setParameter("idEmpresa", idEmpresa);
        q.setParameter("activo", Long.valueOf(Estado.ACTIVO));
        q.setParameter("desde", desde);
        q.setParameter("hasta", hasta);
        q.setParameter("desdeDT", desdeDT);
        q.setParameter("hastaDT", hastaDT);
        List<LineaCompra> resultado = new ArrayList<LineaCompra>();
        for (NotaDebitoCompra n : q.getResultList()) {
            // ÍTEM 28 (2026-09-10): NotaDebitoCompra tampoco tiene tabla de formas de pago propia
            // (verificado: no existe FormaPagoNotaDebitoCompra) -- lista vacía, cae al respaldo
            // de DRC2 en writeDetalleCompra.
            double subtotal = nvl(n.getSubtotal(), 0.0), subcero = nvl(n.getSubcero(), 0.0);
            String sustento = sustentoParaAts(com.saa.ejb.cxp.service.SustentoTributarioService.NOTA_DEBITO, n.getId(),
                    n.getSustentoTributario(), "Nota de débito de compra", "ntdc", avisos);
            resultado.add(new LineaCompra(n.getTipoComprobante(), n.getNumEstablecimiento(),
                    n.getNumPtoEmision(), n.getSecuencial(), n.getFecha() != null ? n.getFecha().toLocalDate() : null,
                    n.getAutorizacion(), n.getTitular(), sustento, n.getFechaRegistroContable(),
                    baseGravadaCompra(subtotal, subcero, nvl(n.getSubnoobj(), 0.0), nvl(n.getSubexent(), 0.0),
                            "Nota de débito de compra", n.getId(), avisos), subcero,
                    nvl(n.getSubnoobj(), 0.0), nvl(n.getSubexent(), 0.0),
                    nvl(n.getvIVA(), 0.0), nvl(n.getvICE(), 0.0),
                    java.util.Collections.<String>emptyList(), "NOTA_DEBITO", n.getId()));
            resultado.get(resultado.size() - 1).modificado = documentoModificado(n.getTipoDocModificado(),
                    n.getNumDocModificado(), n.getTitular(), idEmpresa,
                    "Nota de débito de compra " + n.getId(), avisos);
            if (n.getFechaRegistroContable() == null) {
                avisos.add("Nota de débito de compra " + n.getId() + " sin fechaRegistro contable "
                        + "capturada: se usó la fecha de emisión como aproximación.");
            }
            validarSustentoContraComprobante(n.getTipoComprobante(), sustento,
                    n.getId(), "Nota de débito de compra", avisos);
        }
        return resultado;
    }

    /**
     * Comprobante que modifica una NC o ND de compra: {@code docModificado} .. {@code autModificado},
     * obligatorios en la ficha técnica del ATS cuando tipoComprobante es 04 o 05. Lo que no se puede
     * determinar no se inventa: queda sin escribir y se avisa.
     */
    private DocModificado documentoModificado(String tipoDoc, String numDoc, Titular titular, Long idEmpresa,
            String etiqueta, List<String> avisos) {
        DocModificado d = new DocModificado();
        String tipo = tipoDoc != null ? tipoDoc.trim() : "";
        if (tipo.matches("\\d{2,3}")) {
            d.tipo = tipo;
        } else {
            avisos.add(etiqueta + ": el tipo del comprobante que modifica ('" + tipo + "') está vacío o no es un "
                    + "código de la Tabla 4: sale sin docModificado y el SRI lo exige. Revisar antes de declarar.");
        }
        String numero = numDoc != null ? numDoc.trim() : "";
        if (numero.matches("\\d{3}-\\d{3}-\\d{1,9}")) {
            String[] partes = numero.split("-");
            d.estab = partes[0];
            d.ptoEmi = partes[1];
            d.sec = partes[2];
        } else if (numero.matches("\\d{15}")) {
            d.estab = numero.substring(0, 3);
            d.ptoEmi = numero.substring(3, 6);
            d.sec = numero.substring(6);
        } else {
            avisos.add(etiqueta + ": el número del comprobante que modifica ('" + numero + "') está vacío o no "
                    + "tiene la forma 001-001-000000123: sale sin estabModificado, ptoEmiModificado, secModificado "
                    + "ni autModificado y el SRI los exige. Revisar antes de declarar.");
            return d;
        }
        if (!"01".equals(tipo)) {
            avisos.add(etiqueta + ": el comprobante que modifica no es una factura (tipo '" + tipo + "'), no se "
                    + "buscó su autorización: sale sin autModificado y el SRI lo exige. Revisar antes de declarar.");
            return d;
        }
        List<String> autorizaciones = em.createQuery(
                "select distinct f.autorizacion from FacturaCompra f "
                        + "where FUNCTION('replace', f.numero, '-', '') = :numero "
                        + "and f.titular.codigo = :idTitular and f.empresa.codigo = :idEmpresa "
                        + "and f.estado = :activo and (f.estadoEmision is null or f.estadoEmision <> :anulada)",
                String.class)
                .setParameter("numero", numero.replace("-", ""))
                .setParameter("idTitular", titular.getCodigo())
                .setParameter("idEmpresa", idEmpresa)
                .setParameter("activo", Long.valueOf(Estado.ACTIVO))
                .setParameter("anulada", Long.valueOf(com.saa.rubros.EstadoEmisionFacturaCompra.ANULADA))
                .getResultList();
        String autorizacion = autorizaciones.size() == 1 && autorizaciones.get(0) != null
                ? autorizaciones.get(0).trim() : null;
        if (autorizacion != null && autorizacion.matches("\\d{3,49}")) {
            d.autorizacion = autorizacion;
        } else {
            avisos.add(etiqueta + ": " + (autorizaciones.isEmpty()
                    ? "no se encontró la factura de compra " + numero + " de este proveedor"
                    : autorizaciones.size() > 1
                            ? "hay facturas de compra " + numero + " de este proveedor con autorizaciones distintas"
                            : "la factura de compra " + numero + " no tiene una autorización válida")
                    + ": sale sin autModificado y el SRI lo exige. Revisar antes de declarar.");
        }
        return d;
    }

    /**
     * ÍTEM 28 (2026-09-10), ERROR 1 del validador: "no ha reportado las FORMAS DE PAGO... aun
     * cuando la suma... excede USD 500". Hoy se sacaba de {@code DRC2.docResForPago} (la línea de
     * la RETENCIÓN), que es de origen equivocado -- la forma de pago es del documento de compra,
     * no de la retención que eventualmente le practicamos. La fuente real, medida contra el
     * código (no contra la sugerencia del encargo): {@code FacturaCompra.formaPago} (el campo
     * {@code Long} de cabecera, línea 132) <b>nunca se escribe</b> para documentos ingresados por
     * el proceso normal de carga SRI -- verificado con grep sobre {@code com.saa.ejb.cxp}: ningún
     * {@code facturaCompra.setFormaPago(...)}. Lo que SÍ se puebla, directo desde el XML del SRI
     * y ya en formato de 2 dígitos, es {@code FormaPagoFacturaCompra} (tabla {@code PGS.FPFM}) --
     * ver {@code ProcesoCargaDocumentosServiceImpl:1686-1696}, que arma una fila por cada
     * {@code <pago>} del XML ingresado. Se usa esa, no el campo Long de cabecera.
     */
    @SuppressWarnings("unchecked")
    private List<String> formasPagoFacturaCompra(Long idFacturaCompra) {
        List<String> codigos = em.createQuery(
                "select distinct fp.formaPago from FormaPagoFacturaCompra fp "
                        + "where fp.factura.id = :id and fp.formaPago is not null")
                .setParameter("id", idFacturaCompra)
                .getResultList();
        return codigos;
    }

    /**
     * Mismo criterio que {@link #formasPagoFacturaCompra}, para liquidación de compra: la tabla
     * dedicada es {@code FormaPagoLiquidacionCompraCompra} (PGS.FPLM), no un campo de cabecera --
     * verificado que {@code LiquidacionCompraCompra} tampoco tiene un campo {@code formaPago}
     * propio (grep sin resultados).
     */
    @SuppressWarnings("unchecked")
    private List<String> formasPagoLiquidacionCompra(Long idLiquidacion) {
        List<String> codigos = em.createQuery(
                "select distinct fp.formaPago from FormaPagoLiquidacionCompraCompra fp "
                        + "where fp.liquidacion.id = :id and fp.formaPago is not null")
                .setParameter("id", idLiquidacion)
                .getResultList();
        return codigos;
    }

    // =====================================================================
    // <ventas> — agrupada por (titular, tipoComprobante), §3.4
    // =====================================================================

    private List<LineaVenta> agruparVentas(Long idEmpresa, LocalDateTime desdeDT, LocalDateTime hastaDT,
            List<String> avisos) {
        Map<String, LineaVenta> agrupado = new LinkedHashMap<String, LineaVenta>();

        // ÍTEM 10 (encargo 2026-09-09, segunda tarea urgente): estas 3 son documentos de VENTA --
        // ver CriterioVentaVigente, "vigente" = autorizado y no anulado después. NO usar
        // Estado.ACTIVO acá.
        TypedQuery<Factura> qf = em.createQuery(
                "select f from Factura f where f.facturador.empresa.codigo = :idEmpresa "
                        + "and f.estado = :ventaAutorizada and f.estadoEmision <> :ventaNoAnulada "
                        + "and f.titular is not null "
                        + "and f.fecha between :desde and :hasta order by f.titular.codigo",
                Factura.class);
        qf.setParameter("idEmpresa", idEmpresa);
        qf.setParameter("ventaAutorizada", CriterioVentaVigente.ESTADO_AUTORIZADA);
        qf.setParameter("ventaNoAnulada", CriterioVentaVigente.ESTADO_EMISION_ANULADA);
        qf.setParameter("desde", desdeDT.toLocalDate());
        qf.setParameter("hasta", hastaDT.toLocalDate());
        for (Factura f : qf.getResultList()) {
            String tipoVenta = mapearTipoComprobanteVenta(f.getTipoComprobante(), f.getId(), "Factura", avisos);
            acumularVenta(agrupado, f.getTitular(), tipoVenta, f.getId(), nvl(f.getSubtotal(), 0.0),
                    nvl(f.getSubcero(), 0.0), nvl(f.getvIVA(), 0.0), nvl(f.getvICE(), 0.0));
        }

        TypedQuery<NotaCredito> qnc = em.createQuery(
                "select n from NotaCredito n where n.facturador.empresa.codigo = :idEmpresa "
                        + "and n.estado = :ventaAutorizada and n.estadoEmision <> :ventaNoAnulada "
                        + "and n.titular is not null "
                        + "and n.fecha between :desde and :hasta order by n.titular.codigo",
                NotaCredito.class);
        qnc.setParameter("idEmpresa", idEmpresa);
        qnc.setParameter("ventaAutorizada", CriterioVentaVigente.ESTADO_AUTORIZADA);
        qnc.setParameter("ventaNoAnulada", CriterioVentaVigente.ESTADO_EMISION_ANULADA);
        qnc.setParameter("desde", desdeDT);
        qnc.setParameter("hasta", hastaDT);
        for (NotaCredito n : qnc.getResultList()) {
            String tipoVenta = mapearTipoComprobanteVenta(n.getTipoComprobante(), n.getId(), "Nota de crédito", avisos);
            acumularVenta(agrupado, n.getTitular(), tipoVenta, n.getId(), nvl(n.getSubtotal(), 0.0),
                    nvl(n.getSubcero(), 0.0), nvl(n.getvIVA(), 0.0), nvl(n.getvICE(), 0.0));
        }

        TypedQuery<NotaDebito> qnd = em.createQuery(
                "select n from NotaDebito n where n.facturador.empresa.codigo = :idEmpresa "
                        + "and n.estado = :ventaAutorizada and n.estadoEmision <> :ventaNoAnulada "
                        + "and n.titular is not null "
                        + "and n.fecha between :desde and :hasta order by n.titular.codigo",
                NotaDebito.class);
        qnd.setParameter("idEmpresa", idEmpresa);
        qnd.setParameter("ventaAutorizada", CriterioVentaVigente.ESTADO_AUTORIZADA);
        qnd.setParameter("ventaNoAnulada", CriterioVentaVigente.ESTADO_EMISION_ANULADA);
        qnd.setParameter("desde", desdeDT);
        qnd.setParameter("hasta", hastaDT);
        for (NotaDebito n : qnd.getResultList()) {
            String tipoVenta = mapearTipoComprobanteVenta(n.getTipoComprobante(), n.getId(), "Nota de débito", avisos);
            acumularVenta(agrupado, n.getTitular(), tipoVenta, n.getId(), nvl(n.getSubtotal(), 0.0),
                    nvl(n.getSubcero(), 0.0), nvl(n.getvIVA(), 0.0), nvl(n.getvICE(), 0.0));
        }

        if (!agrupado.isEmpty()) {
            // valorRetIva/valorRetRenta ya se llenan desde PGS.RCV2/DRC2 (BE-3, 2026-09-21, ver
            // asignarRetencionesRecibidas); el aviso que decía que iban en 0.00 porque no existía la
            // tabla era falso y se retiró. Queda sólo lo que sigue sin cubrirse.
            avisos.add("<detalleVentas> no incluye la compensación (Tabla 21, sin verificar) — ver §10.");
        }
        return new ArrayList<LineaVenta>(agrupado.values());
    }

    private void acumularVenta(Map<String, LineaVenta> agrupado, Titular titular, String tipoComprobante,
            Long idDocumento, double baseGravada, double base0, double montoIva, double montoIce) {
        if (titular == null) {
            return;
        }
        String clave = titular.getCodigo() + "|" + tipoComprobante;
        LineaVenta linea = agrupado.get(clave);
        if (linea == null) {
            linea = new LineaVenta(titular, tipoComprobante);
            agrupado.put(clave, linea);
        }
        linea.numeroComprob++;
        linea.baseGravada += baseGravada;
        linea.base0 += base0;
        linea.montoIva += montoIva;
        linea.montoIce += montoIce;
        if (idDocumento != null) {
            linea.idsDocumento.add(idDocumento);
        }
    }

    // =====================================================================
    // <anulados> — ver limitación documentada en la clase y en §10
    // =====================================================================

    @SuppressWarnings("unchecked")
    private List<LineaAnulado> anuladosDe(String entidad, String campoEmpresa, Long idEmpresa,
            LocalDateTime desdeDT, LocalDateTime hastaDT, String etiqueta, List<String> avisos) {
        // ANULADA = 3 en todos los rubros de estadoEmision de este grupo de documentos —
        // mismo código que usa FacturaServiceImpl.anular / LiquidacionCompraServiceImpl, etc.
        // campoEmpresa difiere entre compra (empresa directa) y venta (via facturador.empresa).
        Query q = em.createQuery(
                "select d.tipoComprobante, d.numEstablecimiento, d.numPtoEmision, d.secuencial, "
                        + "d.autorizacion from " + entidad + " d where " + campoEmpresa + " = :idEmpresa "
                        + "and d.estadoEmision = 3 and d.fechaAnulacion between :desde and :hasta");
        q.setParameter("idEmpresa", idEmpresa);
        q.setParameter("desde", desdeDT);
        q.setParameter("hasta", hastaDT);
        List<LineaAnulado> resultado = new ArrayList<LineaAnulado>();
        for (Object[] fila : (List<Object[]>) q.getResultList()) {
            String autorizacion = (String) fila[4];
            // ÍTEM 8: un <detalleAnulados> con <autorizacion></autorizacion> vacía es inválido --
            // el AT082026 rechazado tenía 8 así. No se inventa el valor: se excluye y se avisa.
            if (autorizacion == null || autorizacion.trim().isEmpty()) {
                avisos.add(etiqueta + " " + fila[3] + " (secuencial) anulada en el período sin "
                        + "número de autorización -- excluida de <anulados> porque un elemento vacío "
                        + "ahí es inválido para el SRI. Revisar por qué no tiene autorización.");
                continue;
            }
            resultado.add(new LineaAnulado((String) fila[0], (String) fila[1], (String) fila[2],
                    (String) fila[3], autorizacion));
        }
        return resultado;
    }

    // =====================================================================
    // XML (StAX) — mismo patrón que LiquidacionCompraServiceImpl.writeElement
    // =====================================================================

    private String generarXml(Facturador facturador, YearMonth periodo, List<LineaCompra> compras,
            List<LineaVenta> ventas, List<LineaAnulado> anulados, double totalVentas,
            Map<String, RetencionInfo> retencionesCompra, Set<String> clavesRetencionUsadas,
            List<String> avisos)
            throws Exception {
        StringWriter sw = new StringWriter();
        XMLOutputFactory factory = XMLOutputFactory.newInstance();
        XMLStreamWriter w = factory.createXMLStreamWriter(sw);

        List<Establecimiento> establecimientos = establecimientosActivos(facturador.getId());

        w.writeStartElement("iva");
        w.writeCharacters("\n");

        writeElement(w, "TipoIDInformante", "R", 2);
        writeElement(w, "IdInformante", nvl(facturador.getNumDoc(), ""), 2);
        // ÍTEM 2 del encargo 2026-09-09: nombreComercial en vez de la razón social completa (148
        // caracteres, rechazado por el validador) -- DIAGNOSTICO-ATS-RECHAZADO-VALIDADOR.md §A.5.
        writeElement(w, "razonSocial", resolverRazonSocial(facturador, avisos), 2);
        writeElement(w, "Anio", String.valueOf(periodo.getYear()), 2);
        writeElement(w, "Mes", String.format("%02d", periodo.getMonthValue()), 2);
        writeElement(w, "numEstabRuc", String.format("%03d", establecimientos.size()), 2);
        writeElement(w, "totalVentas", formatDecimal(totalVentas), 2);
        writeElement(w, "codigoOperativo", "IVA", 2);
        // RegimenMicroempresa: SOLO RIMPE semestral (§3.2), y el modelo actual (Facturador.rimpe/
        // popularRimpe) no distingue semestral de otras variantes de RIMPE -- se omite siempre,
        // nunca "NO", tal como pide el propio campo cuando no aplica. Ver aviso en §10.

        w.writeCharacters("  ");
        w.writeStartElement("compras");
        w.writeCharacters("\n");
        // Titulares ya avisados por identificación inválida: un aviso por titular, no por documento.
        Set<Long> proveedoresAvisados = new HashSet<Long>();
        Set<Long> clientesAvisados = new HashSet<Long>();
        for (LineaCompra c : compras) {
            writeDetalleCompra(w, c, retencionesCompra, clavesRetencionUsadas, avisos, proveedoresAvisados);
        }
        w.writeCharacters("  ");
        w.writeEndElement();
        w.writeCharacters("\n");

        // ÍTEM 11c (docs/logica-negocio/sri/PLAN-ATS-AJUSTES-2026-09-15.md §1), OBLIGATORIO: toda
        // retención autorizada del período que no quedó enlazada a ninguna compra (ni, antes de
        // acá, a una factura de intermediario excluida -- ÍTEM 13b) se avisa. Antes, con la clave
        // vieja (sólo autorización), una retención con el número mal tipeado se declaraba igual
        // por compartir autorización con otra del mismo talonario; con la clave nueva desaparecería
        // EN SILENCIO si no fuera por este aviso.
        for (Map.Entry<String, RetencionInfo> entrada : retencionesCompra.entrySet()) {
            if (clavesRetencionUsadas.contains(entrada.getKey())) {
                continue;
            }
            RetencionInfo ret = entrada.getValue();
            String[] partes = entrada.getKey().split("\\|", 2);
            String autorizacion = partes.length > 0 ? partes[0] : "";
            String numDocSustento = partes.length > 1 ? partes[1] : "";
            avisos.add("Retención " + nvl(ret.numeroRetencion, "") + " (documento sustento "
                    + nvl(ret.numDocRetenOriginal, numDocSustento) + ", autorización " + autorizacion
                    + ") no quedó enlazada a ninguna compra del período: no se declara en el ATS. "
                    + "Revisar el número del documento sustento.");
        }

        w.writeCharacters("  ");
        w.writeStartElement("ventas");
        w.writeCharacters("\n");
        for (LineaVenta v : ventas) {
            writeDetalleVenta(w, v, avisos, clientesAvisados);
        }
        w.writeCharacters("  ");
        w.writeEndElement();
        w.writeCharacters("\n");

        // ÍTEM 7 del encargo 2026-09-09: sección entera que faltaba (0 ocurrencias antes de hoy).
        // Estructura exacta en DIAGNOSTICO-ATS-RECHAZADO-VALIDADOR.md §A.4. No hay venta
        // desagregada por establecimiento en el modelo -- con 1 solo establecimiento activo (caso
        // real de ASOPREP) esto es exacto; con más de uno se declara el total bajo el primero y se
        // avisa, en vez de inventar un reparto.
        w.writeCharacters("  ");
        w.writeStartElement("ventasEstablecimiento");
        w.writeCharacters("\n");
        if (establecimientos.isEmpty()) {
            avisos.add("El facturador " + facturador.getId() + " no tiene establecimientos activos: "
                    + "<ventasEstablecimiento> quedó vacío, revisar antes de enviar.");
        } else {
            if (establecimientos.size() > 1) {
                avisos.add("El facturador tiene " + establecimientos.size() + " establecimientos activos "
                        + "y no hay venta desagregada por establecimiento en el modelo -- se declaró el "
                        + "total de ventas del período bajo el primero (código "
                        + establecimientos.get(0).getCodigo() + "); revisar si corresponde repartirlo.");
            }
            for (int i = 0; i < establecimientos.size(); i++) {
                Establecimiento est = establecimientos.get(i);
                double ventasEst = (i == 0) ? totalVentas : 0.0;
                w.writeCharacters("    ");
                w.writeStartElement("ventaEst");
                w.writeCharacters("\n");
                writeElement(w, "codEstab", nvl(est.getCodigo(), ""), 6);
                writeElement(w, "ventasEstab", formatDecimal(ventasEst), 6);
                writeElement(w, "ivaComp", "0.00", 6);
                w.writeCharacters("    ");
                w.writeEndElement();
                w.writeCharacters("\n");
            }
        }
        w.writeCharacters("  ");
        w.writeEndElement();
        w.writeCharacters("\n");

        w.writeCharacters("  ");
        w.writeStartElement("anulados");
        w.writeCharacters("\n");
        for (LineaAnulado a : anulados) {
            writeDetalleAnulado(w, a);
        }
        w.writeCharacters("  ");
        w.writeEndElement();
        w.writeCharacters("\n");

        w.writeEndElement(); // iva
        w.writeEndDocument();
        w.close();
        return sw.toString();
    }

    private void writeDetalleCompra(XMLStreamWriter w, LineaCompra c, Map<String, RetencionInfo> retenciones,
            Set<String> clavesRetencionUsadas, List<String> avisos, Set<Long> proveedoresAvisados)
            throws Exception {
        w.writeCharacters("    ");
        w.writeStartElement("detalleCompras");
        w.writeCharacters("\n");
        // C37: en el archivo nunca llega vacío -armar(estricto) detiene la generación antes-. El nvl
        // queda solo para la pantalla de detalle (armar no estricto), que no entrega este XML.
        writeElement(w, "codSustento", nvl(c.codSustento, ""), 6);
        String tpIdProv = tipoIdentificacionCompra(c.titular);
        writeElement(w, "tpIdProv", tpIdProv, 6);
        writeElement(w, "idProv", nvl(c.titular.getIdentificacion(), ""), 6);
        avisarIdentificacionInvalida("Proveedor", c.titular, proveedoresAvisados, avisos);
        writeElement(w, "tipoComprobante", nvl(c.tipoComprobante, ""), 6);
        // Decisión del usuario 2026-09-09 (DIAGNOSTICO-ATS-RECHAZADO-VALIDADOR.md §A.5): NULL ->
        // "NO". Es una afirmación tributaria, no un default técnico -- el archivo autorizado de
        // julio declara "NO" en los 79 proveedores; se revierte en Titular.parteRelacionada en
        // cuanto contabilidad marque las excepciones.
        //
        // ÍTEM 14 (2026-09-15, docs/logica-negocio/sri/PLAN-ATS-AJUSTES-2026-09-15.md §5):
        // "tipoProv" y "DenoProv"/"denopr" SÍ son condicionales del esquema para tpIdProv="03"
        // (pasaporte) -- mismo patrón que "tipoCliente"/"denoCli" del lado ventas (ver
        // writeDetalleVenta), que el validador del SRI rechazó por el mismo error de origen: un
        // ejemplar aceptado (julio, 79 compras) que no tenía NINGÚN proveedor con pasaporte
        // probaba que el campo no aplicaba ese mes, no que no existiera. A diferencia de ventas,
        // acá NO se emiten todavía: el nombre exacto del elemento no está confirmado --
        // CATALOGO-ATS.md:30-31 dice "DenoProv", LEVANTAMIENTO-ATS-103-104.md:204 dice "denopr",
        // dos fuentes con dos nombres distintos y sin el XSD oficial para desempatar. Mientras
        // tanto, sólo se avisa cuando ocurre (abajo).
        if ("03".equals(tpIdProv)) {
            avisos.add("Compra de proveedor con pasaporte (" + nvl(c.titular.getNombre(), "")
                    + ", identificación " + nvl(c.titular.getIdentificacion(), "") + "): el SRI exige "
                    + "tipo de proveedor y denominación, que este generador todavía no emite. "
                    + "Revisar antes de declarar.");
        }
        writeElement(w, "parteRel", nvl(c.titular.getParteRelacionada(), "NO"), 6);
        writeElement(w, "fechaRegistro", formatFecha(c.fechaRegistro != null ? c.fechaRegistro : c.fechaEmision), 6);
        writeElement(w, "establecimiento", nvl(c.establecimiento, ""), 6);
        writeElement(w, "puntoEmision", nvl(c.puntoEmision, ""), 6);
        writeElement(w, "secuencial", nvl(c.secuencial, ""), 6);
        writeElement(w, "fechaEmision", formatFecha(c.fechaEmision), 6);
        writeElement(w, "autorizacion", nvl(c.autorizacion, ""), 6);
        // baseNoGraIva sale de SUBNOOBJ (BE-4, 2026-09-21: la contribución a bomberos es no objeto
        // de IVA, no tarifa 0%). baseImpExe sale de SUBEXENT (BE-6, e2-61). El 5% y el 8% no tienen
        // elemento propio: van dentro de baseImpGrav (ver baseGravadaCompra).
        writeElement(w, "baseNoGraIva", formatDecimal(c.baseNoObjeto), 6);
        writeElement(w, "baseImponible", formatDecimal(c.base0), 6);
        writeElement(w, "baseImpGrav", formatDecimal(c.baseGravada), 6);
        writeElement(w, "baseImpExe", formatDecimal(c.baseExenta), 6);
        writeElement(w, "montoIce", formatDecimal(c.montoIce), 6);
        writeElement(w, "montoIva", formatDecimal(c.montoIva), 6);

        // Retenciones de IVA/renta, pagoExterior y formasDePago -- DIAGNOSTICO-ATS-RECHAZADO-
        // VALIDADOR.md §A.2/§A.3. Sin match en el mapa los 8 campos numéricos van en 0.00 y NI air
        // NI el bloque estabRetencion1..fechaEmiRet1 se escriben, tal como está en el archivo
        // autorizado para un documento sin retención.
        //
        String claveRetencion = claveRetencion(c);
        RetencionInfo ret = claveRetencion != null ? retenciones.get(claveRetencion) : null;
        if (ret != null) {
            clavesRetencionUsadas.add(claveRetencion);
        }
        writeElement(w, "valRetBien10", formatDecimal(ret != null ? ret.valRetBien10 : 0.0), 6);
        writeElement(w, "valRetServ20", formatDecimal(ret != null ? ret.valRetServ20 : 0.0), 6);
        writeElement(w, "valorRetBienes", formatDecimal(ret != null ? ret.valorRetBienes : 0.0), 6);
        writeElement(w, "valRetServ50", formatDecimal(ret != null ? ret.valRetServ50 : 0.0), 6);
        writeElement(w, "valorRetServicios", formatDecimal(ret != null ? ret.valorRetServicios : 0.0), 6);
        writeElement(w, "valRetServ100", formatDecimal(ret != null ? ret.valRetServ100 : 0.0), 6);
        // valorRetencionNc, totbasesImpReemb: 0.00 -- sin fuente hoy, igual que en el autorizado.
        writeElement(w, "valorRetencionNc", "0.00", 6);
        writeElement(w, "totbasesImpReemb", "0.00", 6);

        // Constante en las 79 compras del autorizado, con o sin retención.
        w.writeCharacters("      ");
        w.writeStartElement("pagoExterior");
        w.writeCharacters("\n");
        writeElement(w, "pagoLocExt", "01", 8);
        writeElement(w, "paisEfecPago", "NA", 8);
        writeElement(w, "aplicConvDobTrib", "NA", 8);
        writeElement(w, "pagExtSujRetNorLeg", "NA", 8);
        w.writeCharacters("      ");
        w.writeEndElement();
        w.writeCharacters("\n");

        // ÍTEM 28 (2026-09-10), ERROR 1: la forma de pago es del DOCUMENTO, no de la retención.
        // Primaria: c.formasPagoPrimario (FormaPagoFacturaCompra/FormaPagoLiquidacionCompraCompra,
        // ya en 2 dígitos). Respaldo: DRC2.docResForPago (la línea de la retención), sólo si la
        // primaria vino vacía -- NotaCreditoCompra/NotaDebitoCompra no tienen tabla propia, así
        // que para esas dos el respaldo es la única fuente, igual que antes.
        List<String> formasPago = formasPagoDeclarables(c, ret);
        // ÍTEM 30 (2026-09-11): UNA sola fórmula del umbral, usada por las dos ramas -- el ítem 28
        // la tenía duplicada en potencia (sólo en el "falta"), y el SRI reveló el reverso: exige
        // <formasDePago> cuando el documento supera USD 500 (confirmado, no de este mensaje --
        // medido en el .txt de Recibidos: SETEL 035949972, 124.71+18.71=143.42, misma fórmula) Y
        // se queja si aparece en un documento que NO supera. "> 500.00" estricto (el texto del SRI
        // dice "exceden"): un documento en exactamente 500.00 no la lleva hasta que se mida lo
        // contrario -- no se adivina el borde.
        double totalDocumento = c.base0 + c.baseNoObjeto + c.baseExenta + c.baseGravada + c.montoIva + c.montoIce;
        // Una nota de crédito no es un pago: no lleva formasDePago ni se avisa que le falta.
        boolean superaUmbral = totalDocumento > 500.0 && !"NOTA_CREDITO".equals(c.origen);
        if (superaUmbral && !formasPago.isEmpty()) {
            w.writeCharacters("      ");
            w.writeStartElement("formasDePago");
            w.writeCharacters("\n");
            for (String fp : formasPago) {
                writeElement(w, "formaPago", fp, 8);
            }
            w.writeCharacters("      ");
            w.writeEndElement();
            w.writeCharacters("\n");
        } else if (superaUmbral) {
            // No hay forma de pago de ningún origen, y el documento supera USD 500: el SRI lo
            // rechaza por esto exacto (medido: 15 compras > 500 sin formasDePago) -- no se deja
            // pasar mudo. Si NO supera el umbral, no se escribe el bloque Y no hace falta avisar
            // nada: es exactamente lo que corresponde (el SRI se queja si aparece de más).
            avisos.add("Compra " + nvl(c.tipoComprobante, "") + " " + nvl(c.establecimiento, "") + "-"
                    + nvl(c.puntoEmision, "") + "-" + nvl(c.secuencial, "") + " (autorización "
                    + nvl(c.autorizacion, "") + "), total " + formatDecimal(totalDocumento) + ": sin "
                    + "forma de pago en ningún origen (documento ni retención) y supera USD 500 -- "
                    + "el SRI va a rechazar el ATS por esto. Revisar el documento antes de declarar.");
        }

        if (ret != null && !ret.airLineas.isEmpty()) {
            w.writeCharacters("      ");
            w.writeStartElement("air");
            w.writeCharacters("\n");
            for (DetalleAir a : ret.airLineas) {
                w.writeCharacters("        ");
                w.writeStartElement("detalleAir");
                w.writeCharacters("\n");
                writeElement(w, "codRetAir", a.codRetAir, 10);
                writeElement(w, "baseImpAir", a.baseImpAir, 10);
                writeElement(w, "porcentajeAir", a.porcentajeAir, 10);
                writeElement(w, "valRetAir", a.valRetAir, 10);
                w.writeCharacters("        ");
                w.writeEndElement();
                w.writeCharacters("\n");
            }
            w.writeCharacters("      ");
            w.writeEndElement();
            w.writeCharacters("\n");
        }

        if (ret != null) {
            writeElement(w, "estabRetencion1", nvl(ret.estabRetencion1, ""), 6);
            writeElement(w, "ptoEmiRetencion1", nvl(ret.ptoEmiRetencion1, ""), 6);
            writeElement(w, "secRetencion1", nvl(ret.secRetencion1, ""), 6);
            writeElement(w, "autRetencion1", nvl(ret.autRetencion1, ""), 6);
            writeElement(w, "fechaEmiRet1", formatFecha(ret.fechaEmiRet1), 6);
        }

        // NC y ND: el comprobante modificado va después del bloque de retención (orden del XSD del SRI).
        if (c.modificado != null) {
            if (c.modificado.tipo != null) {
                writeElement(w, "docModificado", c.modificado.tipo, 6);
            }
            if (c.modificado.sec != null) {
                writeElement(w, "estabModificado", c.modificado.estab, 6);
                writeElement(w, "ptoEmiModificado", c.modificado.ptoEmi, 6);
                writeElement(w, "secModificado", c.modificado.sec, 6);
            }
            if (c.modificado.autorizacion != null) {
                writeElement(w, "autModificado", c.modificado.autorizacion, 6);
            }
        }

        w.writeCharacters("    ");
        w.writeEndElement();
        w.writeCharacters("\n");
    }

    /**
     * Avisa, una vez por titular, que la identificación no cumple el XSD (3 a 13 letras o dígitos). El valor
     * se escribe igual en el archivo: qué identificación lleva el titular lo decide quien declara.
     */
    private void avisarIdentificacionInvalida(String rol, Titular titular, Set<Long> yaAvisados,
            List<String> avisos) {
        String identificacion = nvl(titular.getIdentificacion(), "").trim();
        if (TextoAts.identificacionValida(identificacion) || !yaAvisados.add(titular.getCodigo())) {
            return;
        }
        String nombre = nvl(titular.getRazonSocial(), "").trim();
        if (nombre.isEmpty()) {
            nombre = nvl(titular.getNombre(), "").trim();
        }
        avisos.add(rol + " " + titular.getCodigo() + " (" + nombre + "): la identificación '" + identificacion
                + "' tiene " + identificacion.length() + " caracteres o signos no permitidos; el SRI admite "
                + "de 3 a 13 letras o dígitos. El DIMM rechazará el archivo. Corregir el titular antes de declarar.");
    }

    private void writeDetalleVenta(XMLStreamWriter w, LineaVenta v, List<String> avisos, Set<Long> clientesAvisados)
            throws Exception {
        w.writeCharacters("    ");
        w.writeStartElement("detalleVentas");
        w.writeCharacters("\n");
        String tpIdCliente = tipoIdentificacionVenta(v.titular);
        writeElement(w, "tpIdCliente", tpIdCliente, 6);
        writeElement(w, "idCliente", nvl(v.titular.getIdentificacion(), ""), 6);
        avisarIdentificacionInvalida("Cliente", v.titular, clientesAvisados, avisos);
        // parteRelVtas (no "parteRel" -- nombre distinto del lado compras, DIAGNOSTICO-ATS-
        // RECHAZADO-VALIDADOR.md §3). Mismo default "NO" que en compras y por la misma decisión
        // del usuario (§A.5): NULL -> "NO", afirmación tributaria a revertir si contabilidad marca
        // excepciones.
        writeElement(w, "parteRelVtas", nvl(v.titular.getParteRelacionada(), "NO"), 6);
        // ÍTEM 28 (2026-09-10), ERROR 3 -- corrección de un error del ítem 3: "tipoCliente" SÍ
        // existe en el esquema, condicional: sólo cuando tpIdCliente="06" (pasaporte). Julio no
        // tenía ningún cliente con pasaporte, así que el campo nunca se emitió en el archivo
        // autorizado -- su ausencia ahí no probaba que no existiera, sólo que no aplicaba ese mes.
        // Valor: Tabla 14 ("01"=Persona natural, "02"=Sociedad) -- ver resolverTipoClienteVenta
        // para de dónde sale (ítem 31, corrigió el ítem 28: no basta con tipoProveedorAts).
        //
        // ÍTEM 14 (2026-09-15, docs/logica-negocio/sri/PLAN-ATS-AJUSTES-2026-09-15.md §5): "denoCli"
        // SÍ existe -- es condicional a tpIdCliente="06", igual que "tipoCliente" de al lado, y por
        // el mismo motivo se pasó por alto: julio no tenía ningún cliente con pasaporte. El SRI
        // rechazó el ATS de agosto por esto exacto (validador: falta la razón/denominación social
        // del cliente cuando tipoId=06). Va INMEDIATAMENTE DESPUÉS de "tipoCliente" (orden del
        // catálogo, CATALOGO-ATS.md:48) y es independiente de si "tipoCliente" se pudo resolver.
        if ("06".equals(tpIdCliente)) {
            String tipoCliente = resolverTipoClienteVenta(v.titular, avisos);
            if (tipoCliente != null) {
                writeElement(w, "tipoCliente", tipoCliente, 6);
            }
            String razonSocial = v.titular.getRazonSocial();
            String nombreTitular = v.titular.getNombre();
            String denoCli = (razonSocial != null && !razonSocial.trim().isEmpty()) ? razonSocial.trim()
                    : (nombreTitular != null && !nombreTitular.trim().isEmpty() ? nombreTitular.trim() : null);
            // El XSD (denoProvType) sólo admite letras y dígitos ASCII y espacios, así que
            // se normaliza (ver TextoAts) y, si cambió, se avisa. Máximo 500 caracteres.
            String denoNormalizada = TextoAts.normalizarDenominacion(denoCli);
            if (denoNormalizada != null) {
                writeElement(w, "denoCli", denoNormalizada, 6);
                if (!denoNormalizada.equals(denoCli)) {
                    avisos.add("Cliente " + v.titular.getCodigo() + ": el nombre se declaró como '"
                            + denoNormalizada + "' (el SRI no acepta tildes, ñ ni signos)");
                }
            } else {
                avisos.add("Cliente " + v.titular.getCodigo() + " (tpIdCliente=06, pasaporte) sin razón "
                        + "social ni nombre: el SRI exige <denoCli> para ese tipo de identificación y no "
                        + "se pudo escribir. Revisar el titular antes de declarar.");
            }
        }
        writeElement(w, "tipoComprobante", nvl(v.tipoComprobante, ""), 6);
        // tipoEmision (no "tipoEm"): las 19 ventas del archivo autorizado de julio son "F", no
        // "E" -- el comentario anterior que fijaba "E" como "confirmado para esta empresa" estaba
        // equivocado, corregido por decisión del usuario 2026-09-09 (§A.5).
        writeElement(w, "tipoEmision", "F", 6);
        writeElement(w, "numeroComprobantes", String.valueOf(v.numeroComprob), 6);
        writeElement(w, "baseNoGraIva", "0.00", 6);
        writeElement(w, "baseImponible", formatDecimal(v.base0), 6);
        writeElement(w, "baseImpGrav", formatDecimal(v.baseGravada), 6);
        writeElement(w, "montoIva", formatDecimal(v.montoIva), 6);
        writeElement(w, "montoIce", formatDecimal(v.montoIce), 6);
        // valorRetIva/valorRetRenta: retención que el CLIENTE nos practicó. La tabla es PGS.RCV2/DRC2
        // (RetencionCompraV2/DetalleRetencionCompraV2): las retenciones que nos hacen se cargan en
        // CXP, y ahí están el tipo de impuesto (CODIMPUESTO), el valor (VALORRETEN) y el documento
        // de venta que afectan (TIPODOCRETEN+NUMDOCRETEN); RCV2.PROVEEDOR es el cliente que nos
        // retuvo. Ver asignarRetencionesRecibidas (BE-3, PLAN-SRI-URGENTE-2026-09-21.md §2ter).
        // Los dos candidatos que este comentario revisaba antes no eran: CBR.RTV2 es la retención
        // que EMITIMOS nosotros (FACTURADOR+PROVEEDOR), y TSR.CRTN/CobroRetencion cuelga de
        // Cobro+Plantilla, sin FK a documento de venta ni columna de impuesto. Se dio la búsqueda
        // por cerrada sin mirar el módulo donde se cargan.
        writeElement(w, "valorRetIva", formatDecimal(v.valRetIva), 6);
        writeElement(w, "valorRetRenta", formatDecimal(v.valRetRenta), 6);

        // ÍTEM 28 (2026-09-10), ERROR 2: nunca se emitía. Fuente: FormaPagoFactura -- se prefiere
        // sobre Factura.getFormaPago() (Long, cabecera) porque FacturaServiceImpl garantiza que
        // SIEMPRE queda al menos una fila ahí tras emitir (si la lista venía vacía, sintetiza una
        // desde la cabecera y la persiste -- ver FacturaServiceImpl:463-480/1220-1245), así que es
        // la fuente que de verdad tiene dato, no la que podría estar en null igual. Sólo aplica a
        // facturas (tipoComprobante="18"): NotaCredito/NotaDebito de venta no tienen tabla de
        // formas de pago propia (verificado: no existe FormaPagoNotaCredito/FormaPagoNotaDebito).
        // Decisión documentada (no elegida en silencio): una línea de <detalleVentas> puede venir
        // de VARIAS facturas agrupadas por (titular, tipoComprobante) -- se emite la UNIÓN de los
        // códigos distintos de todas ellas, un <formaPago> por código, en vez de quedarse con uno
        // solo o repetir. Es la lectura más fiel: todas esas formas de pago se usaron de verdad en
        // el período para ese cliente.
        if ("18".equals(v.tipoComprobante) && !v.idsDocumento.isEmpty()) {
            List<String> formasPago = resolverFormasDePagoVenta(v.idsDocumento);
            if (!formasPago.isEmpty()) {
                w.writeCharacters("      ");
                w.writeStartElement("formasDePago");
                w.writeCharacters("\n");
                for (String fp : formasPago) {
                    writeElement(w, "formaPago", fp, 8);
                }
                w.writeCharacters("      ");
                w.writeEndElement();
                w.writeCharacters("\n");
            } else {
                double totalLinea = v.base0 + v.baseGravada + v.montoIva + v.montoIce;
                if (totalLinea > 500.0) {
                    avisos.add("Ventas de " + v.titular.getCodigo() + " (" + nvl(v.titular.getNombre(), "")
                            + "), tipoComprobante=" + v.tipoComprobante + ", total " + formatDecimal(totalLinea)
                            + ": sin forma de pago en ninguna de las " + v.idsDocumento.size()
                            + " factura(s) agrupadas, y supera USD 500 -- el SRI va a rechazar el ATS por "
                            + "esto. Revisar antes de declarar.");
                }
            }
        }

        w.writeCharacters("    ");
        w.writeEndElement();
        w.writeCharacters("\n");
    }

    /**
     * ÍTEM 31 (2026-09-11), corrige un diagnóstico propio del ítem 28. {@code Titular} tiene DOS
     * campos que parecen decir lo mismo ("tipo de persona") y NO son intercambiables -- medido
     * contra el caso real (titular AGHAYAR SEYIDOV, pasaporte, rechazado por el SRI):
     * <ul>
     * <li>{@code tipoProveedorAts} (TTLRTPAT, Tabla 14 ATS): la fuente que el ítem 28 leía sola.
     * Se ESCRIBE sólo si alguien la carga a mano por fuera de la pantalla -- verificado con grep
     * sobre TODO {@code saaFE}: cero apariciones, no está en ninguna pantalla. El usuario no
     * puede cargarla aunque quiera, y decirle "configure el dato" (como hacía el aviso del ítem
     * 28) era pedirle algo imposible.</li>
     * <li>{@code rubroTipoPersonaH} (TTLRRZZA, rubro 35 "Tipo de Persona"): SÍ está en la
     * pantalla de titulares y el usuario SÍ la carga -- AGHAYAR SEYIDOV la tiene en "NATURAL".
     * Pero ningún proceso de negocio la lee (ver el hallazgo aparte reportado al árbitro):
     * escrita y nunca consumida, mientras la otra se consume y nunca se escribe.</li>
     * </ul>
     * Por eso la resolución deriva del rubro 35 cuando la Tabla 14 está vacía, con el mismo
     * mecanismo por catálogo que ya usa {@code resolverTipoIdentificacionSujetoRetenido}
     * (RetencionV2ServiceImpl, ítem 13): P nulo no bloquea la lectura de H, cae a
     * {@link Rubros#TIPO_PERSONA} (35). <b>Si el catálogo devuelve un texto en vez de "01"/"02"
     * directo (ej. "NATURAL"/"JURIDICA"), NO se inventa el mapeo</b> -- es una decisión
     * tributaria, se avisa y se deja sin escribir el elemento.
     */
    private String resolverTipoClienteVenta(Titular titular, List<String> avisos) {
        String directo = titular.getTipoProveedorAts();
        if (directo != null && !directo.trim().isEmpty()) {
            return directo.trim();
        }
        if (titular.getRubroTipoPersonaH() != null) {
            // 1) Intento por catálogo (PDTRVLRV) -- gana si algún día se llena. Ver punto 2 más
            // abajo para por qué hoy nunca resuelve.
            try {
                long rubroP = titular.getRubroTipoPersonaP() != null
                        ? titular.getRubroTipoPersonaP().longValue() : Rubros.TIPO_PERSONA;
                String valorAlfa = detalleRubroService.selectValorStringByRubAltDetAlt(
                        (int) rubroP, titular.getRubroTipoPersonaH().intValue());
                if (valorAlfa != null && !valorAlfa.trim().isEmpty()) {
                    String candidato = valorAlfa.trim();
                    String normalizado = candidato.length() == 1 ? "0" + candidato : candidato;
                    if ("01".equals(normalizado) || "02".equals(normalizado)) {
                        return normalizado;
                    }
                    avisos.add("Titular " + titular.getCodigo() + " (" + nvl(titular.getNombre(), "")
                            + "): el catálogo del rubro 35 (Tipo de Persona) devolvió '" + candidato
                            + "', que no es '01' (natural) ni '02' (sociedad) directo -- no se derivó "
                            + "tipoCliente sin inventar el mapeo. Revisar el catálogo (PGS.LSRI/TSRI) "
                            + "antes de declarar.");
                    return null;
                }
            } catch (Throwable e) {
                System.err.println("⚠ No se pudo derivar tipoCliente desde el rubro 35 para el titular "
                        + titular.getCodigo() + ": " + e.getMessage());
            }

            // 2) ÍTEM 32 (2026-09-11). Medido por el usuario contra la base, no supuesto:
            //      select d.PDTRALTR, d.PDTRDSCR, d.PDTRVLRV
            //        from SCP.PDTR d join SCP.PRBR r on r.PRBRCDGO = d.PRBRCDGO
            //       where r.PRBRALTR = 35;
            //      1  NATURAL   (PDTRVLRV = NULL)
            //      2  JURIDICO  (PDTRVLRV = NULL)
            // El valor alfanumérico del rubro 35 está vacío en las DOS únicas filas que existen,
            // así que el intento por catálogo de arriba nunca va a resolver mientras siga así --
            // no es un caso raro, es el estado permanente de este rubro hoy. Se deriva del
            // ALTERNO directo. No es una correspondencia elegida a dedo: "NATURAL"/"JURIDICO" son
            // las dos únicas descripciones que tiene el rubro, y la Tabla 14 del ATS
            // (01=Persona natural, 02=Sociedad -- javadoc de Titular.tipoProveedorAts,
            // CATALOGO-ATS.md §9) es exactamente esa distinción: biunívoca contra las dos filas
            // medidas, no una elección.
            //
            // Es RESPALDO, no reemplazo: si algún día alguien llena PDTRVLRV con "01"/"02", el
            // intento por catálogo de arriba gana y este bloque no se alcanza. No se actualizó
            // SCP.PDTR hoy -- es catálogo compartido entre todos los equipos, y un UPDATE ahí no
            // se mete apurado el mismo día que el usuario tiene que declarar.
            long alterno = titular.getRubroTipoPersonaH().longValue();
            if (alterno == 1L) {
                return "01";
            }
            if (alterno == 2L) {
                return "02";
            }
            avisos.add("Titular " + titular.getCodigo() + " (" + nvl(titular.getNombre(), "")
                    + "): rubroTipoPersonaH=" + alterno + " no es 1 (NATURAL) ni 2 (JURIDICO) -- son "
                    + "las únicas dos filas que tiene el rubro 35 hoy (medido 2026-09-11). No se "
                    + "derivó tipoCliente sin inventar el mapeo para un alterno nuevo.");
            return null;
        }
        // ÍTEM 31 punto 3: el texto anterior pedía "configure el dato en el titular" -- imposible,
        // tipoProveedorAts no está en ninguna pantalla. El campo visible es el Tipo de Persona.
        avisos.add("Titular " + titular.getCodigo() + " (" + nvl(titular.getNombre(), "")
                + ") no tiene Tipo de Persona capturado (ni tipoProveedorAts ni el rubro 35) -- el "
                + "SRI exige 'tipoCliente' para tpIdCliente=06 (pasaporte) y no se pudo escribir. "
                + "Cargue el Tipo de Persona del titular (pantalla de Titulares) antes de declarar.");
        return null;
    }

    /**
     * Une las formas de pago (ya en 2 dígitos) de todas las facturas agrupadas en una línea de
     * {@code <detalleVentas>}, sin repetir código. Ver el comentario de {@link #writeDetalleVenta}
     * sobre por qué se usa {@code FormaPagoFactura} y no {@code Factura.getFormaPago()}.
     */
    @SuppressWarnings("unchecked")
    private List<String> resolverFormasDePagoVenta(List<Long> idsFactura) {
        List<String> codigos = em.createQuery(
                "select distinct fp.formaPago from FormaPagoFactura fp "
                        + "where fp.factura.id in :ids and fp.formaPago is not null")
                .setParameter("ids", idsFactura)
                .getResultList();
        return codigos;
    }

    private void writeDetalleAnulado(XMLStreamWriter w, LineaAnulado a) throws Exception {
        w.writeCharacters("    ");
        w.writeStartElement("detalleAnulados");
        w.writeCharacters("\n");
        writeElement(w, "tipoComprobante", nvl(a.tipoComprobante, ""), 6);
        writeElement(w, "establecimiento", nvl(a.establecimiento, ""), 6);
        writeElement(w, "puntoEmision", nvl(a.puntoEmision, ""), 6);
        // Un documento anulado, no un rango: inicio y fin son el mismo secuencial.
        writeElement(w, "secuencialInicio", nvl(a.secuencial, ""), 6);
        writeElement(w, "secuencialFin", nvl(a.secuencial, ""), 6);
        writeElement(w, "autorizacion", nvl(a.autorizacion, ""), 6);
        w.writeCharacters("    ");
        w.writeEndElement();
        w.writeCharacters("\n");
    }

    @SuppressWarnings("unchecked")
    private List<Establecimiento> establecimientosActivos(Long idFacturador) {
        return em.createQuery(
                "select e from Establecimiento e where e.facturador.id = :idFacturador and e.estado = :activo")
                .setParameter("idFacturador", idFacturador)
                .setParameter("activo", Long.valueOf(Estado.ACTIVO))
                .getResultList();
    }

    /**
     * ÍTEM 2 del encargo 2026-09-09. {@code nombreComercial} si no viene vacío; si viene vacío,
     * {@code razonSocial} truncada a 100 caracteres, con aviso siempre que se use este segundo
     * camino (DIAGNOSTICO-ATS-RECHAZADO-VALIDADOR.md §A.5 y §6.1.1).
     */
    private String resolverRazonSocial(Facturador facturador, List<String> avisos) {
        String comercial = facturador.getNombreComercial();
        if (comercial != null && !comercial.trim().isEmpty()) {
            return comercial.trim();
        }
        String razonSocial = nvl(facturador.getRazonSocial(), "");
        boolean seTrunca = razonSocial.length() > 100;
        String resultado = seTrunca ? razonSocial.substring(0, 100) : razonSocial;
        avisos.add("Facturador " + facturador.getId() + " sin NOMBRECOMERCIAL en la base: <razonSocial> "
                + "se llenó con la razón social" + (seTrunca ? " truncada a 100 caracteres" : "")
                + " ('" + resultado + "'). El validador del SRI rechazó la razón social completa (148 "
                + "caracteres) -- confirmar con el usuario si conviene cargar NOMBRECOMERCIAL.");
        return resultado;
    }

    /**
     * Tabla 20 del lado ventas (ÍTEM 4, DIAGNOSTICO-ATS-RECHAZADO-VALIDADOR.md §A.1.1): medido
     * contra el archivo autorizado, factura interno "01" viaja como "18"; nota de crédito "04" y
     * nota de débito "05" viajan igual. Cualquier otro valor se deja tal cual y se avisa -- no se
     * inventa un código nuevo.
     */
    private String mapearTipoComprobanteVenta(String tipoComprobante, Long idDocumento, String etiqueta,
            List<String> avisos) {
        if ("01".equals(tipoComprobante)) {
            return "18";
        }
        if ("04".equals(tipoComprobante) || "05".equals(tipoComprobante)) {
            return tipoComprobante;
        }
        avisos.add(etiqueta + " " + idDocumento + ": tipoComprobante '" + tipoComprobante + "' no está "
                + "verificado contra el archivo autorizado para <ventas> (sólo factura/nota de crédito/"
                + "nota de débito lo están) -- se dejó tal cual, revisar antes de enviar.");
        return tipoComprobante;
    }

    /**
     * ÍTEM 33 (2026-09-11), corrige el ítem 5. La fuente estaba equivocada: antes consultaba
     * {@code PGS.RCV2}/{@code DRC2} ({@code RetencionCompraV2}) -- medido el 2026-09-10 al
     * construir el cuadre 104: ese {@code ServiceImpl} son 45 líneas de CRUD genérico, sin ciclo
     * de vida ante el SRI. Las retenciones que ASOPREP REALMENTE emite (XML firmado, sometido al
     * SRI, estado 1-6) viven en {@code CBR.RTV2}/{@code DRV2} ({@code RetencionV2}) -- la misma
     * fuente que ya usa {@code calcularCuadre103}/{@code 104}. Confirmado con la contradicción
     * que lo destapó: el cuadre 104 sumaba 4.642,52 de retención IVA del período desde
     * {@code DRV2}, y este método declaraba 0,00 leyendo {@code DRC2} -- dos reportes del mismo
     * sistema sobre el mismo período no podían ser ciertos los dos.
     * <p>
     * Mismo criterio que {@code calcularCuadre103}, reusado tal cual (no reescrito): filtro por
     * {@code facturador.id} (RetencionV2 no tiene columna EMPRESA propia, sólo vía facturador) y
     * {@link CriterioVentaVigente} (estado=5 autorizada, estadoEmision&lt;&gt;3 no anulada).
     * <p>
     * Enlace documento↔retención: {@code DetalleRetencionV2.docResAutorizacion} -- confirmado en
     * la entidad (mismo nombre de campo que tenía {@code DetalleRetencionCompraV2}), contra la
     * {@code AUTORIZACION} del documento de compra. Sólo cambió la tabla de origen, no el
     * mecanismo de enlace ni el reparto por Tabla 11.
     */
    private Map<String, RetencionInfo> cargarRetencionesCompra(Long idFacturador,
            java.util.Set<String> autorizacionesCompra, List<String> avisos) {
        Map<String, RetencionInfo> resultado = new LinkedHashMap<String, RetencionInfo>();
        if (autorizacionesCompra.isEmpty()) {
            return resultado;
        }
        TypedQuery<DetalleRetencionV2> q = em.createQuery(
                "select d from DetalleRetencionV2 d where d.retencionV2.facturador.id = :idFacturador "
                        + "and d.retencionV2.estado = :ventaAutorizada "
                        + "and d.retencionV2.estadoEmision <> :ventaNoAnulada "
                        + "and d.estado = :activo and d.docResAutorizacion in :autorizaciones "
                        + "order by d.docResAutorizacion",
                DetalleRetencionV2.class);
        q.setParameter("idFacturador", idFacturador);
        q.setParameter("ventaAutorizada", CriterioVentaVigente.ESTADO_AUTORIZADA);
        q.setParameter("ventaNoAnulada", CriterioVentaVigente.ESTADO_EMISION_ANULADA);
        q.setParameter("activo", Long.valueOf(Estado.ACTIVO));
        q.setParameter("autorizaciones", autorizacionesCompra);
        for (DetalleRetencionV2 d : q.getResultList()) {
            String autorizacion = d.getDocResAutorizacion();
            // ÍTEM 11 (2026-09-15): la clave ya no es sólo la autorización -- una nota de venta
            // preimpresa comparte autorización (la del talonario) con el resto de sus notas, así
            // que agrupar sólo por autorización le pegaba la retención de una a todas. Se agrupa
            // por autorización + número de 15 dígitos del documento sustento (normalizado con la
            // misma regla que usa el propio XML de la retención).
            String numDocRetenNorm = com.saa.ejb.cxc.util.NumeroDocumentoSri.normalizarA15(d.getNumDocReten());
            String clave = autorizacion + "|" + numDocRetenNorm;
            RetencionInfo info = resultado.get(clave);
            if (info == null) {
                info = new RetencionInfo();
                info.numDocRetenOriginal = d.getNumDocReten();
                RetencionV2 cabecera = d.getRetencionV2();
                if (cabecera != null) {
                    info.numeroRetencion = cabecera.getNumero();
                    info.estabRetencion1 = cabecera.getNumEstablecimiento();
                    info.ptoEmiRetencion1 = cabecera.getNumPtoEmision();
                    info.secRetencion1 = cabecera.getSecuencial();
                    info.autRetencion1 = cabecera.getAutorizacion();
                    info.fechaEmiRet1 = cabecera.getFecha() != null ? cabecera.getFecha().toLocalDate() : null;
                }
                resultado.put(clave, info);
            }
            String codImpuesto = nvl(d.getCodImpuesto(), "");
            double valor = nvl(d.getValorReten(), 0.0);
            if ("2".equals(codImpuesto)) {
                // IVA -- Tabla 11 (§A.3): reparto por CODRETENCION, nunca a un campo elegido a dedo.
                String cod = nvl(d.getCodRetencion(), "");
                if ("9".equals(cod)) {
                    info.valRetBien10 += valor;
                } else if ("10".equals(cod)) {
                    info.valRetServ20 += valor;
                } else if ("1".equals(cod)) {
                    info.valorRetBienes += valor;
                } else if ("11".equals(cod)) {
                    info.valRetServ50 += valor;
                } else if ("2".equals(cod)) {
                    info.valorRetServicios += valor;
                } else if ("3".equals(cod)) {
                    info.valRetServ100 += valor;
                } else {
                    avisos.add("Retención de compra (autorización " + autorizacion + "): CODRETENCION '"
                            + cod + "' de IVA no está en la Tabla 11 del anexo -- no se asignó a ningún "
                            + "campo del ATS, revisar.");
                }
            } else if ("1".equals(codImpuesto)) {
                info.airLineas.add(new DetalleAir(nvl(d.getCodRetencion(), ""),
                        formatDecimal(nvl(d.getBaseImponible(), 0.0)),
                        formatDecimal(nvl(d.getPorcentajeReten(), 0.0)), formatDecimal(valor)));
            } else {
                avisos.add("Retención de compra (autorización " + autorizacion + "): CODIMPUESTO '"
                        + codImpuesto + "' no es '1' (renta) ni '2' (IVA) -- línea ignorada, revisar.");
            }
            if (info.formaPago == null) {
                String forma = d.getDocResForPago();
                if (forma != null && !forma.trim().isEmpty()) {
                    info.formaPago = forma.trim();
                }
            }
        }
        return resultado;
    }

    /**
     * BE-3 (2026-09-21, docs/logica-negocio/sri/PLAN-SRI-URGENTE-2026-09-21.md §2ter): llena
     * {@code valRetIva}/{@code valRetRenta} de cada línea de {@code <detalleVentas>} con las
     * retenciones que el CLIENTE nos practicó, cargadas en CXP (PGS.RCV2/DRC2).
     * <p>
     * Una sola consulta para todo el período (empresa, cabecera y detalle activos, RCV2.FECHA dentro
     * del mes). {@code RCV2.PROVEEDOR} es aquí el cliente que nos retuvo (desde 147d1b50, el titular
     * de la factura sustento). {@code CODIMPUESTO}: "2" IVA, "1" renta; cualquier otro (p. ej. "6"
     * ISD) no suma a ninguno y se avisa.
     * <p>
     * La línea destino es la de (titular, tipo de documento sustento): {@code TIPODOCRETEN} guarda el
     * código del SRI ("01" factura) y la línea usa el del ATS ("18"), así que se traduce con la misma
     * regla de {@code mapearTipoComprobanteVenta} -- si no, la retención de un titular con líneas de
     * factura y de nota de crédito se sumaría a las dos. Lo que no se enlaza se avisa con su número
     * y titular: sin esa red, la retención desaparece del anexo en silencio.
     */
    private void asignarRetencionesRecibidas(Long idEmpresa, LocalDateTime desdeDT, LocalDateTime hastaDT,
            List<LineaVenta> ventas, List<String> avisos) {
        System.out.println("asignarRetencionesRecibidas: empresa=" + idEmpresa + " | " + desdeDT + " a " + hastaDT);
        Map<String, LineaVenta> lineas = new LinkedHashMap<String, LineaVenta>();
        for (LineaVenta v : ventas) {
            lineas.put(v.titular.getCodigo() + "|" + v.tipoComprobante, v);
        }
        TypedQuery<com.saa.model.cxp.DetalleRetencionCompraV2> q = em.createQuery(
                "select d from DetalleRetencionCompraV2 d where d.retencionCompraV2.empresa.codigo = :idEmpresa "
                        + "and d.retencionCompraV2.estado = :activo and d.estado = :activo "
                        + "and d.retencionCompraV2.fecha between :desde and :hasta "
                        + "order by d.retencionCompraV2.id, d.id",
                com.saa.model.cxp.DetalleRetencionCompraV2.class);
        q.setParameter("idEmpresa", idEmpresa);
        q.setParameter("activo", Long.valueOf(Estado.ACTIVO));
        q.setParameter("desde", desdeDT);
        q.setParameter("hasta", hastaDT);

        Set<String> yaAvisado = new java.util.HashSet<String>();
        int enlazadas = 0;
        for (com.saa.model.cxp.DetalleRetencionCompraV2 d : q.getResultList()) {
            com.saa.model.cxp.RetencionCompraV2 r = d.getRetencionCompraV2();
            Titular t = r.getProveedor();
            String numRet = nvl(r.getNumero(), "id " + r.getId());
            String quien = t != null ? t.getCodigo() + " (" + nvl(t.getNombre(), "") + ")" : "sin titular";
            // S29: una retención sin factura de venta (renta del banco sobre rendimientos) no se enlaza a <detalleVentas>: se excluye con su propio aviso.
            if (r.esSinFactura()) {
                if (yaAvisado.add(r.getId() + "|sinfactura")) {
                    avisos.add("Retención recibida " + numRet + " de " + quien + ": retención de rendimientos financieros, "
                            + "no va en detalleVentas (no se declara en esa sección).");
                }
                continue;
            }
            String codImpuesto = nvl(d.getCodImpuesto(), "").trim();
            double valor = nvl(d.getValorReten(), 0.0);

            if (!"1".equals(codImpuesto) && !"2".equals(codImpuesto)) {
                if (yaAvisado.add(r.getId() + "|imp|" + codImpuesto)) {
                    avisos.add("Retención recibida " + numRet + " de " + quien + ": CODIMPUESTO '" + codImpuesto
                            + "' no es '1' (renta) ni '2' (IVA) -- no se suma a valorRetRenta ni valorRetIva. "
                            + "Revisar.");
                }
                continue;
            }
            String tipoDoc = nvl(d.getTipoDocReten(), "").trim();
            // Misma regla que las ventas; su aviso ("tipo no verificado") es de otro contexto y se
            // descarta -- el que importa acá es el de "no enlazada", más abajo.
            String tipoVenta = tipoDoc.isEmpty() ? ""
                    : mapearTipoComprobanteVenta(tipoDoc, d.getId(), "Retención recibida", new ArrayList<String>());
            LineaVenta linea = (t != null && !tipoVenta.isEmpty())
                    ? lineas.get(t.getCodigo() + "|" + tipoVenta) : null;
            if (linea == null) {
                if (yaAvisado.add(r.getId() + "|sinlinea")) {
                    avisos.add("Retención recibida " + numRet + " de " + quien + " (documento sustento tipo '"
                            + tipoDoc + "' número '" + nvl(d.getNumDocReten(), "") + "', valor "
                            + formatDecimal(valor) + "): no se enlazó a ninguna línea de <detalleVentas> del "
                            + "período (ese titular no tiene ventas de ese tipo este mes, o el titular de la "
                            + "retención no es el de la factura) -- NO se declara en el anexo. Revisar.");
                }
                continue;
            }
            if ("2".equals(codImpuesto)) {
                linea.valRetIva += valor;
            } else {
                linea.valRetRenta += valor;
            }
            enlazadas++;
        }
        System.out.println("asignarRetencionesRecibidas: " + enlazadas + " detalle(s) enlazado(s)");
    }

    // =====================================================================
    // Empaquetado ZIP
    // =====================================================================

    private byte[] empaquetar(String nombreXml, String contenidoXml) throws Exception {
        ByteArrayOutputStream baos = new ByteArrayOutputStream();
        try (ZipOutputStream zos = new ZipOutputStream(baos)) {
            zos.putNextEntry(new ZipEntry(nombreXml));
            zos.write(contenidoXml.getBytes("UTF-8"));
            zos.closeEntry();
        }
        return baos.toByteArray();
    }

    // =====================================================================
    // Helpers — mismo criterio que LiquidacionCompraServiceImpl.writeElement/formatDecimal
    // =====================================================================

    private void writeElement(XMLStreamWriter writer, String name, String value, int indent) throws Exception {
        writer.writeCharacters("  ".repeat(indent / 2));
        writer.writeStartElement(name);
        writer.writeCharacters(value);
        writer.writeEndElement();
        writer.writeCharacters("\n");
    }

    private String formatDecimal(double value) {
        // Locale.US explícito: con la JVM en es_EC "%.2f" imprime coma decimal y el SRI
        // rechaza el archivo -- mismo criterio que LiquidacionCompraServiceImpl.formatDecimal.
        return String.format(Locale.US, "%.2f", Math.abs(value));
    }

    private String formatFecha(LocalDate fecha) {
        if (fecha == null) {
            return "";
        }
        return String.format("%02d/%02d/%04d", fecha.getDayOfMonth(), fecha.getMonthValue(), fecha.getYear());
    }

    /**
     * Tabla 2 (CATALOGO-ATS.md §3): en compras, RUC=01, Cédula=02, Pasaporte=03 -- distinto del
     * numeral interno {@link TipoIdentificacion} (Cédula=1, RUC=2, Pasaporte=3, otro orden) y
     * distinto también del rango de venta (04-07). No es lo mismo que
     * {@code rubroTipoIdentificacionH} tal cual se emite hoy en el XML del comprobante
     * electrónico (ver {@code LiquidacionCompraServiceImpl.writeInfoTributaria}) -- ese XML es
     * otro esquema del SRI, con su propia codificación, y no se puede asumir que comparte
     * numeración con la Tabla 2 del ATS. Traduce el rubro interno; null/no reconocido -> "" (se
     * revisa en avisos, no se inventa un valor).
     */
    private String tipoIdentificacionCompra(Titular titular) {
        Long rubro = titular.getRubroTipoIdentificacionH();
        if (rubro == null) {
            return "";
        }
        if (rubro.intValue() == TipoIdentificacion.RUC) {
            return "01";
        }
        if (rubro.intValue() == TipoIdentificacion.CEDULA_IDENTIDAD) {
            return "02";
        }
        if (rubro.intValue() == TipoIdentificacion.PASAPORTE) {
            return "03";
        }
        return "";
    }

    /** Tabla 2, rango de venta: RUC=04, Cédula=05, Pasaporte=06. No hay forma de detectar
     *  "Consumidor final" (07) desde {@link TipoIdentificacion}, que no tiene ese valor. */
    private String tipoIdentificacionVenta(Titular titular) {
        Long rubro = titular.getRubroTipoIdentificacionH();
        if (rubro == null) {
            return "";
        }
        if (rubro.intValue() == TipoIdentificacion.RUC) {
            return "04";
        }
        if (rubro.intValue() == TipoIdentificacion.CEDULA_IDENTIDAD) {
            return "05";
        }
        if (rubro.intValue() == TipoIdentificacion.PASAPORTE) {
            return "06";
        }
        return "";
    }

    /**
     * Tabla 4 (CATALOGO-ATS.md §4): cada tipo de comprobante admite solo un subconjunto de
     * codSustento. Si el resuelto no encaja, no se corrige acá -- se avisa para revisión manual,
     * puede ser una excepción de grupo mal configurada o un tipoComprobante grabado distinto del
     * esperado para esa tabla (FCTC=1, LQCC=3, NTCC=4, NTDC=5).
     */
    private void validarSustentoContraComprobante(String tipoComprobante, String codSustento,
            Long idDocumento, String etiquetaDocumento, List<String> avisos) {
        if (tipoComprobante == null || codSustento == null) {
            return;
        }
        Set<String> validos = SUSTENTOS_VALIDOS_POR_COMPROBANTE.get(tipoComprobante);
        if (validos != null && !validos.contains(codSustento)) {
            avisos.add(etiquetaDocumento + " " + idDocumento + ": codSustento '" + codSustento
                    + "' no es válido para tipoComprobante '" + tipoComprobante + "' según la Tabla 4/5 "
                    + "del catálogo ATS (CATALOGO-ATS.md §4) -- revisar antes de enviar.");
        }
    }

    /**
     * Extraído de {@code writeDetalleCompra} (§3.2.4 del contrato): la clave con la que se busca
     * la retención enlazada a una compra -- autorización + número de 15 dígitos del propio
     * documento, null si no hay autorización (ÍTEM 11, 2026-09-15).
     */
    private String claveRetencion(LineaCompra c) {
        // A una nota de crédito no se le practica retención.
        return (!"NOTA_CREDITO".equals(c.origen) && c.autorizacion != null && !c.autorizacion.trim().isEmpty())
                ? c.autorizacion + "|" + com.saa.ejb.cxc.util.NumeroDocumentoSri.normalizarA15(
                        c.establecimiento, c.puntoEmision, c.secuencial)
                : null;
    }

    /**
     * Extraído de {@code writeDetalleCompra} (§3.2.4 del contrato): formas de pago declarables de
     * una compra -- primero las del documento (ÍTEM 28, 2026-09-10); si vienen vacías, la de la
     * retención como respaldo.
     */
    private List<String> formasPagoDeclarables(LineaCompra c, RetencionInfo ret) {
        return !c.formasPagoPrimario.isEmpty()
                ? c.formasPagoPrimario
                : (ret != null && ret.formaPago != null
                        ? java.util.Collections.singletonList(ret.formaPago)
                        : java.util.Collections.<String>emptyList());
    }

    private String nvl(String value, String porDefecto) {
        return (value != null && !value.trim().isEmpty()) ? value : porDefecto;
    }

    private double nvl(Double value, double porDefecto) {
        return value != null ? value.doubleValue() : porDefecto;
    }

    private double redondear(double valor) {
        return Math.round(valor * 100.0) / 100.0;
    }

    // =====================================================================
    // Estructuras internas — unifican los 4 tipos de compra / 3 de venta antes de escribir XML
    // =====================================================================

    /**
     * Resultado de {@link #armar}: todo lo que hace falta para empaquetar el ZIP ({@link #generarAts})
     * o para mapear la pantalla de detalle ({@link #detalleAts}), API-DETALLE-ATS.md §3.2.
     */
    private static class ArmadoAts {
        final Facturador facturador;
        final YearMonth periodo;
        final List<LineaCompra> compras;
        final List<LineaVenta> ventas;
        final List<LineaAnulado> anulados;
        final List<FacturaCompra> facturasIntermediario;
        final Map<String, RetencionInfo> retencionesCompra;
        final Set<String> clavesRetencionUsadas;
        final double totalVentasDeclarado;
        final String xml;
        final List<String> avisos;

        ArmadoAts(Facturador facturador, YearMonth periodo, List<LineaCompra> compras, List<LineaVenta> ventas,
                List<LineaAnulado> anulados, List<FacturaCompra> facturasIntermediario,
                Map<String, RetencionInfo> retencionesCompra, Set<String> clavesRetencionUsadas,
                double totalVentasDeclarado, String xml, List<String> avisos) {
            this.facturador = facturador;
            this.periodo = periodo;
            this.compras = compras;
            this.ventas = ventas;
            this.anulados = anulados;
            this.facturasIntermediario = facturasIntermediario;
            this.retencionesCompra = retencionesCompra;
            this.clavesRetencionUsadas = clavesRetencionUsadas;
            this.totalVentasDeclarado = totalVentasDeclarado;
            this.xml = xml;
            this.avisos = avisos;
        }
    }

    /** Comprobante modificado por una NC o ND; los campos que no se pudieron determinar quedan en null. */
    private static class DocModificado {
        String tipo, estab, ptoEmi, sec, autorizacion;
    }

    private static class LineaCompra {
        /** Solo NC y ND. */
        DocModificado modificado;
        final String tipoComprobante, establecimiento, puntoEmision, secuencial, autorizacion, codSustento;
        final LocalDate fechaEmision, fechaRegistro;
        final Titular titular;
        final double baseGravada, base0, baseNoObjeto, baseExenta, montoIva, montoIce;
        /** ÍTEM 28 (2026-09-10): formas de pago DEL DOCUMENTO (no de la retención) -- vacía si el
         *  tipo de documento no tiene tabla propia (NotaCreditoCompra/NotaDebitoCompra). */
        final List<String> formasPagoPrimario;
        /** Detalle del ATS (API-DETALLE-ATS.md §3.2.3): de qué tabla y con qué id viene esta línea,
         *  para que la pantalla pueda enlazar de vuelta al documento (no lo usa el XML). */
        final String origen;
        final Long idDocumento;

        LineaCompra(String tipoComprobante, String establecimiento, String puntoEmision, String secuencial,
                LocalDate fechaEmision, String autorizacion, Titular titular, String codSustento,
                LocalDate fechaRegistro, double baseGravada, double base0, double baseNoObjeto, double baseExenta,
                double montoIva, double montoIce, List<String> formasPagoPrimario, String origen, Long idDocumento) {
            this.tipoComprobante = tipoComprobante;
            this.establecimiento = establecimiento;
            this.puntoEmision = puntoEmision;
            this.secuencial = secuencial;
            this.fechaEmision = fechaEmision;
            this.autorizacion = autorizacion;
            this.titular = titular;
            this.codSustento = codSustento;
            this.fechaRegistro = fechaRegistro;
            this.baseGravada = baseGravada;
            this.base0 = base0;
            this.baseNoObjeto = baseNoObjeto;
            this.baseExenta = baseExenta;
            this.montoIva = montoIva;
            this.montoIce = montoIce;
            this.formasPagoPrimario = formasPagoPrimario;
            this.origen = origen;
            this.idDocumento = idDocumento;
        }
    }

    private static class LineaVenta {
        final Titular titular;
        final String tipoComprobante;
        int numeroComprob = 0;
        double baseGravada = 0.0, base0 = 0.0, baseNoObjeto = 0.0, montoIva = 0.0, montoIce = 0.0;
        /** BE-3 (2026-09-21): retenciones que el CLIENTE nos practicó (PGS.RCV2/DRC2), partidas por
         *  CODIMPUESTO -- ver asignarRetencionesRecibidas. */
        double valRetIva = 0.0, valRetRenta = 0.0;
        /** ÍTEM 28 (2026-09-10): ids de los documentos agrupados en esta línea -- sólo se usan
         *  para resolver formasDePago cuando tipoComprobante="18" (factura); ver
         *  resolverFormasDePagoVenta(). NC/ND no tienen tabla de formas de pago propia. */
        final List<Long> idsDocumento = new ArrayList<Long>();

        LineaVenta(Titular titular, String tipoComprobante) {
            this.titular = titular;
            this.tipoComprobante = tipoComprobante;
        }
    }

    private static class LineaAnulado {
        final String tipoComprobante, establecimiento, puntoEmision, secuencial, autorizacion;

        LineaAnulado(String tipoComprobante, String establecimiento, String puntoEmision, String secuencial,
                String autorizacion) {
            this.tipoComprobante = tipoComprobante;
            this.establecimiento = establecimiento;
            this.puntoEmision = puntoEmision;
            this.secuencial = secuencial;
            this.autorizacion = autorizacion;
        }
    }

    /** Una línea de {@code air/detalleAir} en {@code <detalleCompras>} (ÍTEM 5, §A.2 del anexo). */
    private static class DetalleAir {
        final String codRetAir, baseImpAir, porcentajeAir, valRetAir;

        DetalleAir(String codRetAir, String baseImpAir, String porcentajeAir, String valRetAir) {
            this.codRetAir = codRetAir;
            this.baseImpAir = baseImpAir;
            this.porcentajeAir = porcentajeAir;
            this.valRetAir = valRetAir;
        }
    }

    /**
     * Retención de compra ya resuelta para un documento (clave: autorización + número de 15
     * dígitos del documento sustento, ÍTEM 11 2026-09-15 -- antes era sólo la autorización, ver
     * PLAN-ATS-AJUSTES-2026-09-15.md §1), lista para que {@code writeDetalleCompra} la escriba
     * sin volver a tocar {@code RCV2}/{@code DRC2}. Ver {@code cargarRetencionesCompra} (ÍTEM 5
     * del encargo 2026-09-09).
     */
    private static class RetencionInfo {
        double valRetBien10 = 0.0, valRetServ20 = 0.0, valorRetBienes = 0.0, valRetServ50 = 0.0,
                valorRetServicios = 0.0, valRetServ100 = 0.0;
        List<DetalleAir> airLineas = new ArrayList<DetalleAir>();
        String formaPago;
        /** Número de la retención (RetencionV2.numero) y documento sustento tal como se tipeó,
         *  sin normalizar -- sólo para el texto del aviso de "no enlazada" (ÍTEM 11c). */
        String numeroRetencion, numDocRetenOriginal;
        String estabRetencion1, ptoEmiRetencion1, secRetencion1, autRetencion1;
        LocalDate fechaEmiRet1;
    }
}
