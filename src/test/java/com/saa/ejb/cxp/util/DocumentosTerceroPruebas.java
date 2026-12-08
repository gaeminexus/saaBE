package com.saa.ejb.cxp.util;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

import com.saa.ejb.cxp.service.dto.ConsultaDocumentosTercero;
import com.saa.ejb.cxp.service.dto.FilaDocumentoTercero;
import com.saa.ejb.cxp.util.DocumentosTerceroCalculo.Documento;
import com.saa.ejb.cxp.util.DocumentosTerceroCalculo.Filtro;
import com.saa.ejb.cxp.util.DocumentosTerceroCalculo.Movimiento;
import com.saa.ejb.cxp.util.DocumentosTerceroCalculo.Nota;
import com.saa.ejb.cxp.util.DocumentosTerceroCalculo.Tramite;

/** Pruebas puras del reporte de documentos por tercero. Sin framework: sale con 1 si algo falla. */
public class DocumentosTerceroPruebas {

    private static int pruebas = 0;
    private static int fallos = 0;
    private static final LocalDate HOY = LocalDate.of(2026, 6, 30);

    private static void verifica(String nombre, boolean ok) {
        pruebas++;
        if (!ok) {
            fallos++;
            System.out.println("FALLA: " + nombre);
        }
    }

    private static Documento doc(String clave, double total, Long estadoGuardado) {
        Documento d = new Documento();
        d.clave = clave;
        d.tipo = "Factura";
        d.numero = clave;
        d.fecha = LocalDate.of(2026, 1, 10);
        d.idTercero = 1L;
        d.tercero = "TERCERO UNO";
        d.total = total;
        d.estadoGuardado = estadoGuardado;
        return d;
    }

    private static Movimiento mov(String clave, int tipo, double monto, int mes, long estado) {
        Movimiento m = new Movimiento();
        m.claveDocumento = clave;
        m.tipoDocPago = tipo;
        m.monto = monto;
        m.fecha = LocalDate.of(2026, mes, 15);
        m.estado = estado;
        return m;
    }

    private static Filtro filtro(String estado, String corte) throws Exception {
        return DocumentosTerceroCalculo.filtro(1L, "2026-01-01", "2026-06-30", null, estado, corte, null, null, HOY);
    }

    private static List<FilaDocumentoTercero> armar(Filtro f, Documento d, Movimiento... m) {
        return DocumentosTerceroCalculo.armar(f, Arrays.asList(d), Arrays.asList(m), new ArrayList<Tramite>(), new ArrayList<Nota>());
    }

    private static int error(Long empresa, String desde, String hasta, String estado, String formato) {
        try {
            DocumentosTerceroCalculo.filtro(empresa, desde, hasta, null, estado, null, formato, null, HOY);
            return 0;
        } catch (DocumentosTerceroCalculo.ReporteError e) {
            return e.estadoHttp;
        }
    }

    public static void main(String[] args) throws Exception {
        // Saldo: total - activas hasta el corte.
        Movimiento ret = mov("A", 3, 17, 1, 1);
        ret.detalleRenta = 2;
        ret.detalleIva = 15;
        Movimiento[] todos = { ret, mov("A", 2, 10, 2, 1), mov("A", 5, -5, 3, 1), mov("A", 1, 40, 5, 1), mov("A", 1, 99, 2, 2), mov("A", 6, 3, 2, 1),
                mov("A", 4, 4, 2, 1) };
        List<FilaDocumentoTercero> r = armar(filtro(null, null), doc("A", 100, 2L), todos);
        FilaDocumentoTercero p = r.get(0);
        verifica("la reversada (ESTD=2) no cuenta ni se lista", r.size() == 6 && p.getPagado() == 43.0);
        verifica("saldo = total - aplicado, con la ND sumando", p.getSaldo() == 31.0);
        verifica("ND positiva en su columna", p.getNotaDebito() == 5.0 && r.stream().anyMatch(x -> "Nota de débito".equals(x.getMovTipo()) && x.getMovValor() == 5.0));
        verifica("NC y anticipo", p.getNotaCredito() == 10.0 && p.getAnticipo() == 4.0);
        verifica("retencion repartida en renta e IVA", p.getRetRenta() == 2.0 && p.getRetIva() == 15.0);
        verifica("la fila cuadra", Math.abs(p.getTotal() - p.getRetRenta() - p.getRetIva() - p.getNotaCredito() - p.getAnticipo() - p.getPagado()
                + p.getNotaDebito() - p.getSaldo()) < 0.001);
        verifica("totales solo en la primera fila", r.stream().skip(1).allMatch(x -> x.getTotal() == null && x.getSaldo() == null && x.getPagado() == null));
        verifica("estado parcial coherente, sin marca", p.getDescuadre() == 0);
        List<Object[]> filasCartera = new ArrayList<>();
        for (Movimiento m : todos) {
            if (m.estado == 1) {
                filasCartera.add(new Object[] { m.tipoDocPago, m.monto });
            }
        }
        verifica("mismo saldo que la cartera", CarteraCalculo.calcularDocumento("FACTURA", 1L, "1", "1", "1", HOY, 100, null, true, 1L, "", "", "",
                filasCartera, new ArrayList<Object[]>(), HOY, new java.util.HashSet<String>(), new ArrayList<String>()).getSaldo() == p.getSaldo());

        // Corte
        r = armar(filtro(null, "2026-02-28"), doc("A", 100, 3L), todos);
        verifica("con corte solo cuenta lo anterior", r.get(0).getSaldo() == 100 - 17 - 10 - 3 - 4);
        verifica("con corte no hay marca de descuadre", r.get(0).getDescuadre() == 0);
        verifica("con corte la emision llega hasta el corte", filtro(null, "2026-02-28").emisionHasta().equals(LocalDate.of(2026, 2, 28)));
        verifica("sin corte la emision llega a 'hasta' y el corte es hoy", filtro(null, null).emisionHasta().equals(HOY) && filtro(null, null).corte.equals(HOY));

        // Estado guardado y filtro por estado
        verifica("marca cuando el guardado no cuadra", armar(filtro(null, null), doc("A", 100, 1L), todos).get(0).getDescuadre() == 1);
        verifica("pagado total cuadra", armar(filtro(null, null), doc("B", 40, 3L), mov("B", 1, 40, 2, 1)).get(0).getDescuadre() == 0);
        verifica("CON_SALDO deja fuera al pagado", armar(filtro("CON_SALDO", null), doc("B", 40, 3L), mov("B", 1, 40, 2, 1)).isEmpty());
        verifica("PAGADOS deja fuera al pendiente", armar(filtro("PAGADOS", null), doc("B", 40, 1L)).isEmpty());
        verifica("documento sin movimientos sale con una fila", armar(filtro(null, null), doc("B", 40, 1L)).size() == 1);

        // En tramite y anexo
        Tramite t = new Tramite();
        t.claveDocumento = "B";
        t.valor = 40;
        t.fecha = HOY;
        Nota n = new Nota();
        n.tipo = "Nota de crédito";
        n.numero = "N1";
        n.fecha = HOY;
        n.idTercero = 1L;
        n.tercero = "TERCERO UNO";
        n.total = 25;
        n.aplicado = 10;
        Nota usada = new Nota();
        usada.total = 5;
        usada.aplicado = 5;
        r = DocumentosTerceroCalculo.armar(filtro(null, null), Arrays.asList(doc("B", 40, 1L)), new ArrayList<Movimiento>(), Arrays.asList(t),
                Arrays.asList(n, usada));
        verifica("en tramite se lista y no resta", "En trámite".equals(r.get(0).getMovTipo()) && r.get(0).getSaldo() == 40.0 && r.get(0).getMovAsiento() == null);
        verifica("anexo al final, solo lo pendiente, sin sumar", r.size() == 2 && r.get(1).getSeccion() == 2 && r.get(1).getSinAplicar() == 15.0
                && r.get(1).getTotal() == null && r.get(1).getSaldo() == null);

        // Consulta en pantalla: totales iguales a los del PDF (suma de la columna; el anexo solo aporta sinAplicar)
        ConsultaDocumentosTercero c = ConsultaDocumentosTercero.de(filtro(null, null), r);
        verifica("consulta: documentos sin contar el anexo", c.getDocumentos() == 1 && c.getFilas() == r);
        verifica("consulta: totales", c.getTotales().getTotal() == 40.0 && c.getTotales().getSaldo() == 40.0 && c.getTotales().getPagado() == 0.0
                && c.getTotales().getSinAplicar() == 15.0);
        Filtro fc = filtro(null, null);
        ConsultaDocumentosTercero cf = ConsultaDocumentosTercero.de(fc, r);
        verifica("consulta: fechas yyyy-MM-dd", cf.getDesde().equals(fc.desde.toString()) && cf.getHasta().equals(fc.hasta.toString()) && cf.getCorte().equals(fc.corte.toString()) && cf.getCorte().matches("[0-9]{4}-[0-9]{2}-[0-9]{2}"));

        // Parametros
        verifica("empresa obligatoria", error(null, "2026-01-01", "2026-02-01", null, null) == 400);
        verifica("fechas obligatorias y validas", error(1L, null, "2026-02-01", null, null) == 400 && error(1L, "01/01/2026", "2026-02-01", null, null) == 400);
        verifica("desde <= hasta", error(1L, "2026-03-01", "2026-02-01", null, null) == 400);
        verifica("un anio si, mas no", error(1L, "2024-01-01", "2024-12-31", null, null) == 0 && error(1L, "2025-01-01", "2026-01-02", null, null) == 400);
        verifica("estado y formato", error(1L, "2026-01-01", "2026-02-01", "X", null) == 400 && error(1L, "2026-01-01", "2026-02-01", null, "CSV") == 400);
        verifica("bloques de 900", DocumentosTerceroCalculo.bloques(java.util.Collections.nCopies(1801, 1L)).size() == 3);

        System.out.println(pruebas + " verificaciones, " + fallos + " fallos");
        if (fallos > 0) {
            System.exit(1);
        }
    }
}
