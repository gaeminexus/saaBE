package com.saa.ejb.cxp.service.dto;

import java.util.HashSet;
import java.util.List;
import java.util.Set;

import com.saa.ejb.cxp.util.CarteraCalculo;
import com.saa.ejb.cxp.util.DocumentosTerceroCalculo.Filtro;

/**
 * Respuesta JSON de la consulta en pantalla de documentos por proveedor / cliente: las filas del reporte y sus totales generales, sumados
 * igual que en el PDF (los montos van solo en la primera fila de cada documento). Las fechas del encabezado van como yyyy-MM-dd.
 */
public class ConsultaDocumentosTercero {

    /** Totales generales. sinAplicar sale del anexo de notas y no forma parte del saldo. */
    public static class Totales {
        private double total, iva, retRenta, retIva, notaCredito, notaDebito, anticipo, pagado, saldo, sinAplicar;

        public double getTotal() { return total; }
        public double getIva() { return iva; }
        public double getRetRenta() { return retRenta; }
        public double getRetIva() { return retIva; }
        public double getNotaCredito() { return notaCredito; }
        public double getNotaDebito() { return notaDebito; }
        public double getAnticipo() { return anticipo; }
        public double getPagado() { return pagado; }
        public double getSaldo() { return saldo; }
        public double getSinAplicar() { return sinAplicar; }
    }

    private List<FilaDocumentoTercero> filas;
    private final Totales totales = new Totales();
    private int documentos;
    private String corte;
    private String desde;
    private String hasta;

    public static ConsultaDocumentosTercero de(Filtro filtro, List<FilaDocumentoTercero> filas) {
        ConsultaDocumentosTercero c = new ConsultaDocumentosTercero();
        c.filas = filas;
        c.corte = filtro.corte.toString();
        c.desde = filtro.desde.toString();
        c.hasta = filtro.hasta.toString();
        Set<String> claves = new HashSet<>();
        Totales t = c.totales;
        for (FilaDocumentoTercero f : filas) {
            if (f.getSeccion() != null && f.getSeccion() == FilaDocumentoTercero.DOCUMENTO) {
                claves.add(f.getClaveDocumento());
            }
            t.total = sumar(t.total, f.getTotal());
            t.iva = sumar(t.iva, f.getIva());
            t.retRenta = sumar(t.retRenta, f.getRetRenta());
            t.retIva = sumar(t.retIva, f.getRetIva());
            t.notaCredito = sumar(t.notaCredito, f.getNotaCredito());
            t.notaDebito = sumar(t.notaDebito, f.getNotaDebito());
            t.anticipo = sumar(t.anticipo, f.getAnticipo());
            t.pagado = sumar(t.pagado, f.getPagado());
            t.saldo = sumar(t.saldo, f.getSaldo());
            t.sinAplicar = sumar(t.sinAplicar, f.getSinAplicar());
        }
        c.documentos = claves.size();
        return c;
    }

    private static double sumar(double acumulado, Double valor) {
        return valor == null ? acumulado : CarteraCalculo.redondear(acumulado + valor);
    }

    public List<FilaDocumentoTercero> getFilas() { return filas; }
    public Totales getTotales() { return totales; }
    public int getDocumentos() { return documentos; }
    public String getCorte() { return corte; }
    public String getDesde() { return desde; }
    public String getHasta() { return hasta; }
}
