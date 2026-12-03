package com.saa.ejb.cxp.util;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import com.saa.ejb.cxp.service.dto.FilaDocumentoTercero;
import com.saa.rubros.EstadoAplicacionPago;
import com.saa.rubros.EstadoAsiento;
import com.saa.rubros.EstadoPagoFactura;
import com.saa.rubros.TipoDocPagoAplicacion;

/**
 * Regla pura de los reportes de documentos por proveedor (CxP) y por cliente (CxC): parametros, saldo a una fecha de corte y armado de filas.
 * El saldo es el de la cartera ({@link CarteraCalculo}): total - aplicaciones activas con fecha hasta el corte.
 */
public final class DocumentosTerceroCalculo {

    public static final int TODOS = 0;
    public static final int CON_SALDO = 1;
    public static final int PAGADOS = 2;

    /** Rango maximo de fechas de emision, en dias (un anio, contando el bisiesto). */
    public static final int MAX_DIAS = 366;
    /** Tope de documentos de un reporte: mas que esto no se puede leer y tumba la memoria del servidor. */
    public static final int MAX_DOCUMENTOS = 5000;
    /** Oracle admite hasta 1000 valores en un IN. */
    public static final int BLOQUE_IDS = 900;

    private static final DateTimeFormatter DMA = DateTimeFormatter.ofPattern("dd/MM/yyyy");

    private DocumentosTerceroCalculo() {
    }

    /** Error con el estado HTTP que le corresponde (400 parametros, 404 sin documentos). */
    public static final class ReporteError extends Exception {
        private static final long serialVersionUID = 1L;
        public final int estadoHttp;

        public ReporteError(int estadoHttp, String mensaje) {
            super(mensaje);
            this.estadoHttp = estadoHttp;
        }
    }

    /** Parametros ya validados. {@code corte} nunca es null: sin corte pedido es hoy, igual que /cartera. */
    public static final class Filtro {
        public Long idEmpresa;
        public Long idTitular;
        public LocalDate desde;
        public LocalDate hasta;
        public LocalDate corte;
        public boolean cortePedido;
        public int estado;
        public String formato;
        public Long idUsuario;

        public boolean esExcel() {
            return "EXCEL".equals(formato);
        }

        /** Ultima fecha de emision que entra: con corte, un documento posterior al corte todavia no existia. */
        public LocalDate emisionHasta() {
            return corte.isBefore(hasta) && cortePedido ? corte : hasta;
        }
    }

    public static Filtro filtro(Long idEmpresa, String desde, String hasta, Long idTitular, String estado, String corte, String formato,
            Long idUsuario, LocalDate hoy) throws ReporteError {
        if (idEmpresa == null) {
            throw new ReporteError(400, "Debe indicar la empresa.");
        }
        Filtro f = new Filtro();
        f.idEmpresa = idEmpresa;
        f.idTitular = idTitular;
        f.idUsuario = idUsuario;
        f.desde = fecha("desde", desde, true);
        f.hasta = fecha("hasta", hasta, true);
        if (f.desde.isAfter(f.hasta)) {
            throw new ReporteError(400, "La fecha 'desde' no puede ser posterior a 'hasta'.");
        }
        if (java.time.temporal.ChronoUnit.DAYS.between(f.desde, f.hasta) >= MAX_DIAS) {
            throw new ReporteError(400, "El rango no puede pasar de un año. Divida la consulta.");
        }
        LocalDate pedido = fecha("corte", corte, false);
        f.cortePedido = pedido != null;
        f.corte = pedido != null ? pedido : hoy;
        String e = estado == null || estado.trim().isEmpty() ? "TODOS" : estado.trim().toUpperCase();
        if ("TODOS".equals(e)) {
            f.estado = TODOS;
        } else if ("CON_SALDO".equals(e)) {
            f.estado = CON_SALDO;
        } else if ("PAGADOS".equals(e)) {
            f.estado = PAGADOS;
        } else {
            throw new ReporteError(400, "El estado debe ser TODOS, CON_SALDO o PAGADOS.");
        }
        f.formato = formato == null || formato.trim().isEmpty() ? "PDF" : formato.trim().toUpperCase();
        if (!"PDF".equals(f.formato) && !"EXCEL".equals(f.formato)) {
            throw new ReporteError(400, "El formato debe ser PDF o EXCEL.");
        }
        return f;
    }

    private static LocalDate fecha(String nombre, String valor, boolean obligatoria) throws ReporteError {
        if (valor == null || valor.trim().isEmpty()) {
            if (obligatoria) {
                throw new ReporteError(400, "Debe indicar la fecha '" + nombre + "' (yyyy-MM-dd).");
            }
            return null;
        }
        try {
            return LocalDate.parse(valor.trim());
        } catch (DateTimeParseException e) {
            throw new ReporteError(400, "La fecha '" + nombre + "' no es válida: use yyyy-MM-dd.");
        }
    }

    public static final class Documento {
        public String clave;
        public String tipo;
        public String numero;
        public LocalDate fecha;
        public Long idTercero;
        public String identificacion;
        public String tercero;
        public double total;
        public double iva;
        public Long estadoGuardado;
        public String asiento;
    }

    public static final class Movimiento {
        public String claveDocumento;
        public int tipoDocPago;
        public double monto;
        public LocalDate fecha;
        public Long estado;
        public String forma;
        public String referencia;
        public String asiento;
        /** Solo retenciones: valores retenidos por impuesto segun el detalle del comprobante. */
        public double detalleRenta;
        public double detalleIva;
    }

    /** Pago programado todavia sin confirmar: se muestra, no resta. */
    public static final class Tramite {
        public String claveDocumento;
        public double valor;
        public LocalDate fecha;
        public LocalDate registrado;
        public String forma;
        public String referencia;
    }

    /** Nota de credito o de debito vigente; entra al anexo si le queda algo sin aplicar. */
    public static final class Nota {
        public String tipo;
        public String numero;
        public LocalDate fecha;
        public Long idTercero;
        public String identificacion;
        public String tercero;
        public double total;
        public double aplicado;
        public String asiento;
    }

    public static List<FilaDocumentoTercero> armar(Filtro filtro, List<Documento> documentos, List<Movimiento> movimientos,
            List<Tramite> tramites, List<Nota> notas) {
        Map<String, List<Movimiento>> porDocumento = new HashMap<>();
        for (Movimiento m : movimientos) {
            if (m.estado != null && m.estado.longValue() != EstadoAplicacionPago.ACTIVO) {
                continue;
            }
            if (m.fecha != null && m.fecha.isAfter(filtro.corte)) {
                continue;
            }
            porDocumento.computeIfAbsent(m.claveDocumento, k -> new ArrayList<>()).add(m);
        }
        Map<String, List<Tramite>> enTramite = new HashMap<>();
        for (Tramite t : tramites) {
            if (filtro.cortePedido && t.registrado != null && t.registrado.isAfter(filtro.corte)) {
                continue;
            }
            enTramite.computeIfAbsent(t.claveDocumento, k -> new ArrayList<>()).add(t);
        }

        List<FilaDocumentoTercero> filas = new ArrayList<>();
        for (Documento d : documentos) {
            List<Movimiento> propios = porDocumento.getOrDefault(d.clave, Collections.<Movimiento>emptyList());
            propios.sort(Comparator.comparing((Movimiento m) -> m.fecha, Comparator.nullsLast(Comparator.naturalOrder())));
            List<Object[]> aplicaciones = new ArrayList<>();
            double renta = 0, ivaRetenido = 0;
            for (Movimiento m : propios) {
                aplicaciones.add(new Object[] { Integer.valueOf(m.tipoDocPago), Double.valueOf(m.monto) });
                if (m.tipoDocPago == TipoDocPagoAplicacion.RETENCION) {
                    double parteIva = parteIva(m);
                    ivaRetenido += parteIva;
                    renta += CarteraCalculo.redondear(CarteraCalculo.redondear(m.monto) - parteIva);
                }
            }
            CarteraCalculo.Componentes c = CarteraCalculo.componentes(d.tipo, null, aplicaciones, new ArrayList<String>());
            double saldo = CarteraCalculo.saldo(d.total, c.aplicado);
            boolean pagadoDelTodo = Math.abs(saldo) <= CarteraCalculo.TOLERANCIA;
            if ((filtro.estado == CON_SALDO && pagadoDelTodo) || (filtro.estado == PAGADOS && !pagadoDelTodo)) {
                continue;
            }
            // El estado guardado es el de hoy: con una fecha de corte pedida no se puede comparar.
            boolean descuadre = !filtro.cortePedido && d.estadoGuardado != null
                    && d.estadoGuardado.longValue() != estadoCalculado(saldo, c.aplicado);

            List<FilaDocumentoTercero> delDocumento = new ArrayList<>();
            for (Movimiento m : propios) {
                FilaDocumentoTercero f = base(d);
                f.setMovTipo(nombreTipo(m.tipoDocPago));
                f.setMovFecha(texto(m.fecha));
                f.setMovValor(CarteraCalculo.redondear(m.tipoDocPago == TipoDocPagoAplicacion.NOTA_DEBITO ? Math.abs(m.monto) : m.monto));
                f.setMovForma(m.forma);
                f.setMovReferencia(m.referencia);
                f.setMovAsiento(m.asiento);
                delDocumento.add(f);
            }
            for (Tramite t : enTramite.getOrDefault(d.clave, Collections.<Tramite>emptyList())) {
                FilaDocumentoTercero f = base(d);
                f.setMovTipo("En trámite");
                f.setMovFecha(texto(t.fecha));
                f.setMovValor(CarteraCalculo.redondear(t.valor));
                f.setMovForma(t.forma);
                f.setMovReferencia(t.referencia);
                delDocumento.add(f);
            }
            if (delDocumento.isEmpty()) {
                delDocumento.add(base(d));
            }
            FilaDocumentoTercero primera = delDocumento.get(0);
            primera.setPrimera(Boolean.TRUE);
            primera.setTotal(CarteraCalculo.redondear(d.total));
            primera.setIva(CarteraCalculo.redondear(d.iva));
            primera.setRetRenta(CarteraCalculo.redondear(renta));
            primera.setRetIva(CarteraCalculo.redondear(ivaRetenido));
            primera.setNotaCredito(CarteraCalculo.redondear(c.notasCredito));
            primera.setNotaDebito(CarteraCalculo.redondear(c.notasDebito));
            primera.setAnticipo(CarteraCalculo.redondear(c.anticipos));
            // La caja chica es un pago: va en la misma columna. Lo de un tipo desconocido tambien, para que la fila cuadre.
            primera.setPagado(CarteraCalculo.redondear(c.aplicado - c.retenciones - c.notasCredito - c.anticipos + c.notasDebito));
            primera.setSaldo(saldo);
            primera.setDescuadre(Integer.valueOf(descuadre ? 1 : 0));
            primera.setMarca(descuadre ? "(*)" : "");
            filas.addAll(delDocumento);
        }

        if (filtro.estado != PAGADOS) {
            for (Nota n : notas) {
                double pendiente = CarteraCalculo.saldo(n.total, n.aplicado);
                if (pendiente <= CarteraCalculo.TOLERANCIA) {
                    continue;
                }
                FilaDocumentoTercero f = new FilaDocumentoTercero();
                f.setSeccion(FilaDocumentoTercero.ANEXO);
                f.setIdTercero(n.idTercero);
                f.setIdentificacion(n.identificacion);
                f.setTercero(n.tercero);
                f.setClaveDocumento(n.tipo + ":" + n.numero);
                f.setTipo(n.tipo);
                f.setNumero(n.numero);
                f.setFecha(texto(n.fecha));
                f.setAsientoEmision(n.asiento);
                f.setPrimera(Boolean.TRUE);
                f.setMarca("");
                f.setMovValor(CarteraCalculo.redondear(n.total));
                f.setSinAplicar(pendiente);
                filas.add(f);
            }
        }

        // Orden estable: tercero, seccion (documentos y despues anexo), fecha y numero. Las filas de un documento quedan juntas y en su orden.
        filas.sort(Comparator.comparing((FilaDocumentoTercero f) -> f.getTercero() == null ? "" : f.getTercero(), String.CASE_INSENSITIVE_ORDER)
                .thenComparing(f -> f.getIdTercero() == null ? 0L : f.getIdTercero())
                .thenComparing(FilaDocumentoTercero::getSeccion)
                .thenComparing(f -> orden(f.getFecha()))
                .thenComparing(f -> f.getNumero() == null ? "" : f.getNumero())
                .thenComparing(f -> f.getClaveDocumento()));
        return filas;
    }

    private static FilaDocumentoTercero base(Documento d) {
        FilaDocumentoTercero f = new FilaDocumentoTercero();
        f.setSeccion(FilaDocumentoTercero.DOCUMENTO);
        f.setIdTercero(d.idTercero);
        f.setIdentificacion(d.identificacion);
        f.setTercero(d.tercero);
        f.setClaveDocumento(d.clave);
        f.setTipo(d.tipo);
        f.setNumero(d.numero);
        f.setFecha(texto(d.fecha));
        f.setAsientoEmision(d.asiento);
        f.setPrimera(Boolean.FALSE);
        f.setMarca("");
        return f;
    }

    /** Reparte lo aplicado entre IVA y renta en la proporcion del detalle; sin detalle, todo queda como renta. */
    static double parteIva(Movimiento m) {
        double suma = m.detalleRenta + m.detalleIva;
        if (suma <= 0) {
            return 0;
        }
        return CarteraCalculo.redondear(CarteraCalculo.redondear(m.monto) * m.detalleIva / suma);
    }

    private static long estadoCalculado(double saldo, double aplicado) {
        if (saldo <= CarteraCalculo.TOLERANCIA) {
            return EstadoPagoFactura.PAGADA_TOTAL;
        }
        return aplicado > 0 ? EstadoPagoFactura.PAGADA_PARCIAL : EstadoPagoFactura.PENDIENTE;
    }

    public static String nombreTipo(int tipoDocPago) {
        switch (tipoDocPago) {
            case TipoDocPagoAplicacion.COBRO_DIRECTO: return "Pago";
            case TipoDocPagoAplicacion.NOTA_CREDITO: return "Nota de crédito";
            case TipoDocPagoAplicacion.RETENCION: return "Retención";
            case TipoDocPagoAplicacion.ANTICIPO: return "Anticipo";
            case TipoDocPagoAplicacion.NOTA_DEBITO: return "Nota de débito";
            case TipoDocPagoAplicacion.CAJA_CHICA: return "Caja chica";
            default: return "Tipo " + tipoDocPago;
        }
    }

    public static String nombreForma(Long forma) {
        if (forma == null) {
            return null;
        }
        switch (forma.intValue()) {
            case 1: return "Efectivo";
            case 2: return "Transferencia";
            case 3: return "Cheque";
            case 4: return "Débito automático";
            default: return "Forma " + forma;
        }
    }

    /** "numero (dd/MM/yyyy)" mas la marca si el asiento esta anulado o reversado; null sin asiento. */
    public static String asiento(String numeroAlterno, Long numero, LocalDate fecha, Long estado) {
        String n = numeroAlterno != null && !numeroAlterno.trim().isEmpty() ? numeroAlterno.trim() : numero != null ? String.valueOf(numero) : null;
        if (n == null) {
            return null;
        }
        StringBuilder s = new StringBuilder(n);
        if (fecha != null) {
            s.append(" (").append(texto(fecha)).append(')');
        }
        if (estado != null && estado.longValue() == EstadoAsiento.ANULADO) {
            s.append(" ANULADO");
        } else if (estado != null && estado.longValue() == EstadoAsiento.REVERSADO) {
            s.append(" REVERSADO");
        }
        return s.toString();
    }

    public static LocalDate dia(Object fecha) {
        if (fecha instanceof LocalDateTime) {
            return ((LocalDateTime) fecha).toLocalDate();
        }
        return (LocalDate) fecha;
    }

    public static String texto(LocalDate fecha) {
        return fecha == null ? null : fecha.format(DMA);
    }

    private static String orden(String ddMMyyyy) {
        return ddMMyyyy == null ? "" : ddMMyyyy.substring(6) + ddMMyyyy.substring(3, 5) + ddMMyyyy.substring(0, 2);
    }

    public static <T> List<List<T>> bloques(List<T> ids) {
        List<List<T>> r = new ArrayList<>();
        for (int i = 0; i < ids.size(); i += BLOQUE_IDS) {
            r.add(ids.subList(i, Math.min(i + BLOQUE_IDS, ids.size())));
        }
        return r;
    }
}
