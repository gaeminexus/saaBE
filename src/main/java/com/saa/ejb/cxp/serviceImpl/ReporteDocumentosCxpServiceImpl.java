package com.saa.ejb.cxp.serviceImpl;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import com.saa.ejb.cxp.service.dto.FilaDocumentoTercero;
import com.saa.ejb.cxp.util.CarteraCalculo;
import com.saa.ejb.cxp.util.DocumentosTerceroCalculo;
import com.saa.ejb.cxp.util.DocumentosTerceroCalculo.AnticipoDisponible;
import com.saa.ejb.cxp.util.DocumentosTerceroCalculo.Documento;
import com.saa.ejb.cxp.util.DocumentosTerceroCalculo.Filtro;
import com.saa.ejb.cxp.util.DocumentosTerceroCalculo.Movimiento;
import com.saa.ejb.cxp.util.DocumentosTerceroCalculo.Nota;
import com.saa.ejb.cxp.util.DocumentosTerceroCalculo.ReporteError;
import com.saa.ejb.cxp.util.DocumentosTerceroCalculo.Tramite;
import com.saa.ejb.cxp.service.ReporteDocumentosCxpService;
import com.saa.ejb.reporte.service.ReporteService;
import com.saa.model.scp.Empresa;
import com.saa.model.scp.Usuario;
import com.saa.rubros.Estado;
import com.saa.rubros.EstadoAnticipoProveedor;
import com.saa.rubros.EstadoAplicacionPago;
import com.saa.rubros.EstadoPagoProgramado;

import jakarta.ejb.EJB;
import jakarta.ejb.Stateless;
import jakarta.persistence.EntityManager;
import jakarta.persistence.PersistenceContext;
import jakarta.persistence.TypedQuery;

/**
 * Documentos de compra (facturas, notas de venta y liquidaciones) por proveedor, con sus retenciones, cruces, pagos y asientos. Solo lee:
 * CRD no interviene y no se escribe nada. Las fuentes vivas son PGS.APLP (aplicado) y PGS.PGTR (pagos en tramite).
 */
@Stateless
public class ReporteDocumentosCxpServiceImpl implements ReporteDocumentosCxpService {

    private static final String MODULO = "cxp";
    private static final Long ANULADA = Long.valueOf(com.saa.rubros.EstadoEmisionFacturaCompra.ANULADA);

    @PersistenceContext
    private EntityManager em;

    @EJB
    private ReporteService reporteService;

    @Override
    public byte[] generar(Filtro filtro) throws Exception {
        List<FilaDocumentoTercero> filas = filas(filtro);
        // Saldo a favor: solo en el archivo, con titular y sin corte (el saldo del anticipo es el de hoy y no se reconstruye a otra fecha).
        if (filtro.idTitular != null && !filtro.cortePedido) {
            filas = DocumentosTerceroCalculo.conSaldoAFavor(filas, saldoAFavor(filtro));
        }
        return exportar(filtro, filas);
    }

    /** Anticipos entregados al proveedor que todavia tienen saldo: una sola consulta por titular. */
    private List<AnticipoDisponible> saldoAFavor(Filtro filtro) {
        List<AnticipoDisponible> r = new ArrayList<>();
        for (Object[] f : filas("select x.numeroDoc, x.fechaAnticipo, x.valor, x.saldo, t.codigo, t.identificacion, t.razonSocial, t.nombre "
                + "from AnticipoProveedor x join x.titular t where x.empresa.codigo = :empresa and t.codigo = :titular "
                + "and x.estado in :estados and x.saldo > :tolerancia",
                con("empresa", filtro.idEmpresa, "titular", filtro.idTitular,
                        "estados", List.of(Long.valueOf(EstadoAnticipoProveedor.INGRESADO), Long.valueOf(EstadoAnticipoProveedor.CONFIRMADO)),
                        "tolerancia", Double.valueOf(CarteraCalculo.TOLERANCIA)))) {
            AnticipoDisponible a = new AnticipoDisponible();
            a.numero = (String) f[0];
            a.fecha = DocumentosTerceroCalculo.dia(f[1]);
            a.valor = valor(f[2]);
            a.saldo = valor(f[3]);
            a.idTercero = (Long) f[4];
            a.identificacion = (String) f[5];
            a.tercero = nombre(f[6], f[7]);
            r.add(a);
        }
        return r;
    }

    @Override
    public List<FilaDocumentoTercero> filas(Filtro filtro) throws Exception {
        System.out.println("ReporteDocumentosCxp: empresa " + filtro.idEmpresa + " | " + filtro.desde + " a " + filtro.hasta);
        List<Documento> documentos = new ArrayList<>();
        List<Long> facturas = new ArrayList<>();
        List<Long> liquidaciones = new ArrayList<>();
        for (Object[] f : facturas(filtro)) {
            facturas.add((Long) f[0]);
            documentos.add(documento("FC:", "02".equals(texto(f[1])) ? "Nota de venta" : "Factura", f));
        }
        for (Object[] f : liquidaciones(filtro)) {
            liquidaciones.add((Long) f[0]);
            documentos.add(documento("LQ:", "Liquidación", f));
        }
        if (documentos.size() > DocumentosTerceroCalculo.MAX_DOCUMENTOS) {
            throw demasiados();
        }

        String[] prefijos = { "FC:", "LQ:" };
        String base = "select f.id, l.id, a.id, a.tipoDocPago, a.montoAplicado, a.fechaAplicacion, a.estado, a.formaPago, a.referencia, a.banco, "
                + "s.numeroAlterno, s.numero, s.fechaAsiento, s.estado, nc.numero, sn.numeroAlterno, sn.numero, sn.fechaAsiento, sn.estado, nd.numero, r1.id, r1.numero, r2.id, r2.numero, an.numeroDoc, "
                // Columnas agregadas al final (k+23..k+26) para no correr los indices anteriores.
                + "an.fechaAnticipo, ao.numeroDoc, ao.fechaAnticipo, a.observacion "
                + "from AplicacionPagoCxp a left join a.facturaCompra f left join a.liquidacionCompra l left join a.asiento s left join a.notaCredito nc left join nc.asiento sn "
                + "left join a.notaDebito nd left join a.retencion r1 left join a.retencionV2 r2 left join a.anticipo an left join a.anticipoOrigen ao "
                + "where a.estado = :activo and a.fechaAplicacion <= :corte and ";
        Map<String, Object> pa = con("activo", Long.valueOf(EstadoAplicacionPago.ACTIVO), "corte", filtro.corte);
        List<Object[]> aplicaciones = porIds(base + "f.id in :ids", facturas, pa);
        aplicaciones.addAll(porIds(base + "l.id in :ids", liquidaciones, pa));

        // Lote y cheque de los pagos ya confirmados, por id de aplicacion.
        List<Long> idsAplicacion = new ArrayList<>();
        for (Object[] f : aplicaciones) {
            idsAplicacion.add((Long) f[2]);
        }
        Map<Long, String> loteCheque = new HashMap<>();
        for (Object[] f : porIds("select a.id, lt.id, ch.numero from PagoProgramado p join p.aplicacion a left join p.lote lt "
                + "left join p.cheque ch where a.id in :ids", idsAplicacion, con())) {
            loteCheque.put((Long) f[0], unir(f[1] != null ? "Lote " + f[1] : null, f[2] != null ? "Cheque " + f[2] : null));
        }

        List<Tramite> tramites = new ArrayList<>();
        String enTramite = "select f.id, l.id, p.valor, p.fechaProgramada, p.fechaRegistro, p.formaPago, p.referenciaBanco, lt.id, ch.numero "
                + "from PagoProgramado p left join p.facturaCompra f left join p.liquidacionCompra l left join p.lote lt left join p.cheque ch "
                + "where p.estado in :estados and ";
        Map<String, Object> pt = con("estados", List.of(Long.valueOf(EstadoPagoProgramado.POR_APROBAR),
                Long.valueOf(EstadoPagoProgramado.REGISTRADO), Long.valueOf(EstadoPagoProgramado.EN_ARCHIVO)));
        List<Object[]> programados = porIds(enTramite + "f.id in :ids", facturas, pt);
        programados.addAll(porIds(enTramite + "l.id in :ids", liquidaciones, pt));
        for (Object[] f : programados) {
            Tramite t = new Tramite();
            t.claveDocumento = f[0] != null ? "FC:" + f[0] : "LQ:" + f[1];
            t.valor = valor(f[2]);
            t.fecha = DocumentosTerceroCalculo.dia(f[3]);
            t.registrado = DocumentosTerceroCalculo.dia(f[4]);
            t.forma = DocumentosTerceroCalculo.nombreForma((Long) f[5]);
            t.referencia = unir((String) f[6], f[7] != null ? "Lote " + f[7] : null, f[8] != null ? "Cheque " + f[8] : null);
            tramites.add(t);
        }

        List<Nota> notas = notas(filtro, "NotaCreditoCompra", "notaCredito", "Nota de crédito");
        notas.addAll(notas(filtro, "NotaDebitoCompra", "notaDebito", "Nota de débito"));

        List<FilaDocumentoTercero> filas = DocumentosTerceroCalculo.armar(filtro, documentos,
                movimientos(aplicaciones, 2, prefijos, loteCheque), tramites, notas);
        if (filas.isEmpty()) {
            throw new ReporteError(404, "No hay documentos en el rango");
        }
        return filas;
    }

    private Map<String, Object> parametros(Filtro filtro) {
        Map<String, Object> p = con("empresa", filtro.idEmpresa, "activo", Long.valueOf(Estado.ACTIVO), "anulada", ANULADA,
                "desde", filtro.desde.atStartOfDay(), "hasta", filtro.emisionHasta().plusDays(1).atStartOfDay());
        if (filtro.idTitular != null) {
            p.put("titular", filtro.idTitular);
        }
        return p;
    }

    private List<Object[]> facturas(Filtro filtro) {
        return filas("select x.id, x.tipoComprobante, x.numEstablecimiento, x.numPtoEmision, x.secuencial, x.fecha, x.total, x.vIVA, x.estadoPago, "
                + "t.codigo, t.identificacion, t.razonSocial, t.nombre, s.numeroAlterno, s.numero, s.fechaAsiento, s.estado "
                + "from FacturaCompra x join x.titular t left join x.asiento s "
                + "where x.empresa.codigo = :empresa and x.estado = :activo and (x.estadoEmision is null or x.estadoEmision <> :anulada) "
                + "and x.fecha >= :desde and x.fecha < :hasta" + (filtro.idTitular != null ? " and t.codigo = :titular" : ""), parametros(filtro));
    }

    private List<Object[]> liquidaciones(Filtro filtro) {
        return filas("select x.id, x.tipoComprobante, x.numEstablecimiento, x.numPtoEmision, x.secuencial, x.fecha, x.total, x.vIVA, x.estadoPago, "
                + "t.codigo, t.identificacion, t.razonSocial, t.nombre, s.numeroAlterno, s.numero, s.fechaAsiento, s.estado "
                + "from LiquidacionCompraCompra x join x.titular t left join x.asiento s "
                + "where x.empresa.codigo = :empresa and x.estado = :activo and (x.estadoEmision is null or x.estadoEmision <> :anulada) "
                + "and x.fecha >= :desde and x.fecha < :hasta" + (filtro.idTitular != null ? " and t.codigo = :titular" : ""), parametros(filtro));
    }

    private static Documento documento(String prefijo, String tipo, Object[] f) {
        Documento d = new Documento();
        d.clave = prefijo + f[0];
        d.tipo = tipo;
        d.numero = numero(f[2], f[3], f[4]);
        d.fecha = DocumentosTerceroCalculo.dia(f[5]);
        d.total = valor(f[6]);
        d.iva = valor(f[7]);
        d.estadoGuardado = (Long) f[8];
        d.idTercero = (Long) f[9];
        d.identificacion = (String) f[10];
        d.tercero = nombre(f[11], f[12]);
        d.asiento = asiento(f, 13);
        return d;
    }

    private List<Nota> notas(Filtro filtro, String entidad, String relacion, String tipo) throws ReporteError {
        List<Object[]> filas = filas("select x.id, x.numEstablecimiento, x.numPtoEmision, x.secuencial, x.fecha, x.total, "
                + "t.codigo, t.identificacion, t.razonSocial, t.nombre, s.numeroAlterno, s.numero, s.fechaAsiento, s.estado "
                + "from " + entidad + " x join x.titular t left join x.asiento s "
                + "where x.empresa.codigo = :empresa and x.estado = :activo and (x.estadoEmision is null or x.estadoEmision <> :anulada) "
                + "and x.fecha >= :desde and x.fecha < :hasta" + (filtro.idTitular != null ? " and t.codigo = :titular" : ""), parametros(filtro));
        if (filas.size() > DocumentosTerceroCalculo.MAX_DOCUMENTOS) {
            throw demasiados();
        }
        List<Long> ids = new ArrayList<>();
        for (Object[] f : filas) {
            ids.add((Long) f[0]);
        }
        Map<Long, Double> aplicado = new HashMap<>();
        for (Object[] f : porIds("select a." + relacion + ".id, sum(a.montoAplicado) from AplicacionPagoCxp a where a." + relacion
                + ".id in :ids and a.estado = :activo and a.fechaAplicacion <= :corte group by a." + relacion + ".id", ids,
                con("activo", Long.valueOf(EstadoAplicacionPago.ACTIVO), "corte", filtro.corte))) {
            aplicado.put((Long) f[0], Math.abs(valor(f[1])));
        }
        List<Nota> r = new ArrayList<>();
        for (Object[] f : filas) {
            Nota n = new Nota();
            n.tipo = tipo;
            n.numero = numero(f[1], f[2], f[3]);
            n.fecha = DocumentosTerceroCalculo.dia(f[4]);
            n.total = valor(f[5]);
            n.aplicado = aplicado.getOrDefault(f[0], 0.0);
            n.idTercero = (Long) f[6];
            n.identificacion = (String) f[7];
            n.tercero = nombre(f[8], f[9]);
            n.asiento = asiento(f, 10);
            r.add(n);
        }
        return r;
    }

    /** Convierte las filas de la consulta de aplicaciones; k = columnas de id de documento al comienzo. */
    private List<Movimiento> movimientos(List<Object[]> aplicaciones, int k, String[] prefijos, Map<Long, String> loteCheque) {
        List<Long> r1 = new ArrayList<>();
        List<Long> r2 = new ArrayList<>();
        for (Object[] f : aplicaciones) {
            if (f[k + 18] != null) {
                r1.add((Long) f[k + 18]);
            }
            if (f[k + 20] != null) {
                r2.add((Long) f[k + 20]);
            }
        }
        Map<Long, double[]> d1 = detalleRetencion("DetalleRetencion", "retencion", r1);
        Map<Long, double[]> d2 = detalleRetencion("DetalleRetencionV2", "retencionV2", r2);
        List<Movimiento> r = new ArrayList<>();
        for (Object[] f : aplicaciones) {
            Movimiento m = new Movimiento();
            for (int i = 0; i < k; i++) {
                if (f[i] != null) {
                    m.claveDocumento = prefijos[i] + f[i];
                }
            }
            m.tipoDocPago = ((Number) f[k + 1]).intValue();
            m.monto = valor(f[k + 2]);
            m.fecha = DocumentosTerceroCalculo.dia(f[k + 3]);
            m.estado = (Long) f[k + 4];
            m.forma = DocumentosTerceroCalculo.formaMovimiento(m.tipoDocPago, (Long) f[k + 5]);
            m.asiento = asiento(f, k + 8);
            m.observacion = (String) f[k + 26];
            String documentoCruzado = null;
            if (f[k + 12] != null) {
                documentoCruzado = "NC " + f[k + 12];
                // El cruce de saldo de una NC no genera asiento: se muestra el de la NC, marcado.
                if (m.asiento == null && asiento(f, k + 13) != null) {
                    m.asiento = asiento(f, k + 13) + " (asiento de la NC)";
                }
            } else if (f[k + 17] != null) {
                documentoCruzado = "ND " + f[k + 17];
            } else if (f[k + 21] != null) {
                documentoCruzado = "Retención " + f[k + 21];
            } else if (f[k + 19] != null) {
                documentoCruzado = "Retención " + f[k + 19];
            } else if (f[k + 22] != null || f[k + 24] != null) {
                // an (anticipo de la aplicacion) primero; si no trae numero, ao (anticipo de origen, el que llena el cruce estandar).
                documentoCruzado = DocumentosTerceroCalculo.textoAnticipo((String) f[k + 22], DocumentosTerceroCalculo.dia(f[k + 23]),
                        (String) f[k + 24], DocumentosTerceroCalculo.dia(f[k + 25]));
            }
            double[] detalle = f[k + 20] != null ? d2.get(f[k + 20]) : f[k + 18] != null ? d1.get(f[k + 18]) : null;
            if (detalle != null) {
                m.detalleRenta = detalle[0];
                m.detalleIva = detalle[1];
            }
            m.referencia = unir(documentoCruzado, (String) f[k + 6], (String) f[k + 7], loteCheque.get(f[k]));
            r.add(m);
        }
        return r;
    }

    private byte[] exportar(Filtro filtro, List<FilaDocumentoTercero> filas) throws Exception {
        Empresa empresa = em.find(Empresa.class, filtro.idEmpresa);
        Usuario usuario = filtro.idUsuario != null ? em.find(Usuario.class, filtro.idUsuario) : null;
        Map<String, Object> p = new HashMap<>();
        p.put("P_EMPRESA", empresa != null ? empresa.getNombre() : "");
        p.put("P_RANGO", DocumentosTerceroCalculo.rango(filtro));
        p.put("P_SALDOS_AL", "Saldos al " + DocumentosTerceroCalculo.texto(filtro.corte));
        // Cabecera de titular: solo cuando el reporte es de un titular; sin ella el reporte sale como antes.
        if (filtro.idTitular != null && !filas.isEmpty()) {
            p.put("P_TITULAR", filas.get(0).getTercero());
            p.put("P_IDENTIFICACION", filas.get(0).getIdentificacion());
            p.put("P_ROL", "Proveedor");
            p.put("P_SALDO", DocumentosTerceroCalculo.textoSaldo("Saldo por pagar", filas));
        }
        p.put("P_USUARIO", usuario != null ? usuario.getNombre() : "");
        p.put("P_FECHA_GENERACION", LocalDateTime.now().format(DateTimeFormatter.ofPattern("dd/MM/yyyy HH:mm")));
        return reporteService.generarReporteDesdeColeccion(MODULO, filtro.esExcel() ? "RPRT_DCMN_TRCR_XLS" : "RPRT_DCMN_TRCR", p, filas,
                filtro.esExcel() ? "EXCEL" : "PDF");
    }

    private static ReporteError demasiados() {
        return new ReporteError(400, "Hay más de " + DocumentosTerceroCalculo.MAX_DOCUMENTOS
                + " documentos en la consulta. Acorte el rango o elija un tercero.");
    }

    private List<Object[]> filas(String jpql, Map<String, Object> parametros) {
        TypedQuery<Object[]> q = em.createQuery(jpql, Object[].class);
        parametros.forEach(q::setParameter);
        q.setMaxResults(DocumentosTerceroCalculo.MAX_DOCUMENTOS + 1);
        return q.getResultList();
    }

    /** Consulta por bloques de ids (nunca una por documento). */
    private List<Object[]> porIds(String jpql, List<Long> ids, Map<String, Object> parametros) {
        List<Object[]> r = new ArrayList<>();
        for (List<Long> bloque : DocumentosTerceroCalculo.bloques(ids)) {
            TypedQuery<Object[]> q = em.createQuery(jpql, Object[].class);
            q.setParameter("ids", bloque);
            parametros.forEach(q::setParameter);
            r.addAll(q.getResultList());
        }
        return r;
    }

    private static Map<String, Object> con(Object... pares) {
        Map<String, Object> m = new HashMap<>();
        for (int i = 0; i < pares.length; i += 2) {
            m.put((String) pares[i], pares[i + 1]);
        }
        return m;
    }

    private static String numero(Object establecimiento, Object punto, Object secuencial) {
        return texto(establecimiento) + "-" + texto(punto) + "-" + texto(secuencial);
    }

    private static String texto(Object o) {
        return o == null ? "" : o.toString();
    }

    private static double valor(Object o) {
        return o == null ? 0 : ((Number) o).doubleValue();
    }

    private static String nombre(Object razonSocial, Object nombre) {
        return !texto(razonSocial).trim().isEmpty() ? texto(razonSocial).trim() : texto(nombre).trim();
    }

    /** Cuatro columnas seguidas de un asiento: numero alterno, numero, fecha y estado. */
    private static String asiento(Object[] f, int i) {
        return DocumentosTerceroCalculo.asiento((String) f[i], (Long) f[i + 1], DocumentosTerceroCalculo.dia(f[i + 2]), (Long) f[i + 3]);
    }

    private static String unir(String... partes) {
        StringBuilder s = new StringBuilder();
        for (String p : partes) {
            if (p != null && !p.trim().isEmpty()) {
                s.append(s.length() > 0 ? " · " : "").append(p.trim());
            }
        }
        return s.toString();
    }

    /** Renta e IVA retenidos por comprobante, segun CODIMPUESTO del detalle ('2' = IVA; el resto, renta). */
    private Map<Long, double[]> detalleRetencion(String entidad, String relacion, List<Long> ids) {
        Map<Long, double[]> r = new HashMap<>();
        String jpql = "select d." + relacion + ".id, d.codImpuesto, sum(d.valorReten) from " + entidad + " d where d." + relacion
                + ".id in :ids and (d.estado is null or d.estado = :activo) group by d." + relacion + ".id, d.codImpuesto";
        for (Object[] f : porIds(jpql, ids, con("activo", Long.valueOf(Estado.ACTIVO)))) {
            double[] v = r.computeIfAbsent((Long) f[0], k -> new double[2]);
            v["2".equals(texto(f[1]).trim()) ? 1 : 0] += valor(f[2]);
        }
        return r;
    }
}
