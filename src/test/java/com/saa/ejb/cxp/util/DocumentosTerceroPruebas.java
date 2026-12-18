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

    private static Filtro filtroTitular(String desde, String hasta) throws Exception {
        return DocumentosTerceroCalculo.filtro(1L, desde, hasta, 77L, null, null, null, null, HOY);
    }

    private static int errorTitular(String desde, String hasta) {
        try {
            filtroTitular(desde, hasta);
            return 0;
        } catch (DocumentosTerceroCalculo.ReporteError e) {
            return e.estadoHttp;
        } catch (Exception e) {
            return -1;
        }
    }

    private static DocumentosTerceroCalculo.AnticipoDisponible anticipo(String numero, double valor, double saldo) {
        DocumentosTerceroCalculo.AnticipoDisponible a = new DocumentosTerceroCalculo.AnticipoDisponible();
        a.numero = numero;
        a.fecha = LocalDate.of(2026, 6, 1);
        a.valor = valor;
        a.saldo = saldo;
        a.idTercero = 1L;
        a.tercero = "TERCERO UNO";
        return a;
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

        // Rango sin tope con titular (B1)
        verifica("500 dias con titular se acepta", filtroTitular("2025-01-01", "2026-05-15").desde.equals(LocalDate.of(2025, 1, 1)));
        verifica("los mismos 500 dias sin titular dan 400", error(1L, "2025-01-01", "2026-05-15", null, null) == 400);
        Filtro sinDesde = filtroTitular(null, null);
        verifica("con titular y sin desde arranca en 1900-01-01 y no es pedido", sinDesde.desde.equals(LocalDate.of(1900, 1, 1)) && !sinDesde.desdePedido);
        verifica("con titular y sin hasta es hoy", sinDesde.hasta.equals(HOY) && sinDesde.emisionHasta().equals(HOY));
        verifica("con desde pedido, desdePedido es true", filtroTitular("2026-01-01", null).desdePedido);
        verifica("con titular sigue exigiendo desde <= hasta", errorTitular("2026-03-01", "2026-02-01") == 400);
        verifica("con titular una fecha mal escrita da 400", errorTitular("01/01/2026", null) == 400);
        verifica("P_RANGO sin desde", "Todos los documentos emitidos hasta el 30/06/2026".equals(DocumentosTerceroCalculo.rango(sinDesde)));
        verifica("P_RANGO con fechas", "Emisión del 01/01/2026 al 30/06/2026".equals(DocumentosTerceroCalculo.rango(filtro(null, null))));
        verifica("nombre de archivo: inicio o la fecha", "inicio".equals(sinDesde.desdeArchivo()) && "2026-01-01".equals(filtro(null, null).desdeArchivo()));

        // Forma «Sin registrar» (B3): solo el pago directo sin forma
        verifica("pago directo sin forma: Sin registrar", "Sin registrar".equals(DocumentosTerceroCalculo.formaMovimiento(1, null)));
        verifica("retencion sin forma: vacia", DocumentosTerceroCalculo.formaMovimiento(3, null) == null
                && DocumentosTerceroCalculo.formaMovimiento(2, null) == null && DocumentosTerceroCalculo.formaMovimiento(4, null) == null
                && DocumentosTerceroCalculo.formaMovimiento(6, null) == null);
        verifica("pago directo con forma conserva su nombre", "Transferencia".equals(DocumentosTerceroCalculo.formaMovimiento(1, 2L))
                && "Débito automático".equals(DocumentosTerceroCalculo.formaMovimiento(1, 4L)));
        verifica("nombreForma(null) sigue vacio", DocumentosTerceroCalculo.nombreForma(null) == null);

        // Una factura con dos pagos y una retencion: tres movimientos en orden de fecha y saldo correcto (B9)
        Movimiento retencion = mov("C", 3, 20, 3, 1);
        retencion.detalleRenta = 20;
        Movimiento pagoTarde = mov("C", 1, 300, 5, 1);
        pagoTarde.observacion = "fecha real 14/05";
        r = armar(filtro(null, null), doc("C", 1000, 2L), pagoTarde, retencion, mov("C", 1, 400, 4, 1));
        verifica("tres movimientos en orden de fecha", r.size() == 3 && "Retención".equals(r.get(0).getMovTipo())
                && "04/".equals(r.get(1).getMovFecha().substring(3, 6)) && "05/".equals(r.get(2).getMovFecha().substring(3, 6)));
        verifica("saldo de la factura con dos pagos y una retencion", r.get(0).getSaldo() == 280.0 && r.get(0).getPagado() == 700.0 && r.get(0).getRetRenta() == 20.0);
        verifica("la observacion viaja con su movimiento", "fecha real 14/05".equals(r.get(2).getMovObservacion() ) && r.get(1).getMovObservacion() == null);

        // Texto del anticipo (B2)
        verifica("anticipo por an", "Anticipo A-1 (05/02/2026)".equals(DocumentosTerceroCalculo.textoAnticipo("A-1", LocalDate.of(2026, 2, 5), null, null)));
        verifica("anticipo por ao cuando an no trae numero", "Anticipo O-9 (07/03/2026)".equals(DocumentosTerceroCalculo.textoAnticipo(null, null, "O-9", LocalDate.of(2026, 3, 7))));
        verifica("an gana sobre ao", "Anticipo A-1".equals(DocumentosTerceroCalculo.textoAnticipo("A-1", null, "O-9", LocalDate.of(2026, 3, 7))));
        verifica("sin fecha no hay parentesis ni espacio de mas", "Anticipo O-9".equals(DocumentosTerceroCalculo.textoAnticipo(null, null, "O-9", null)));
        verifica("sin ningun numero no hay texto", DocumentosTerceroCalculo.textoAnticipo(null, LocalDate.of(2026, 3, 7), null, LocalDate.of(2026, 3, 7)) == null);

        // Saldo a favor (B6)
        List<FilaDocumentoTercero> conAnexo = DocumentosTerceroCalculo.armar(filtroTitular(null, null), Arrays.asList(doc("B", 40, 1L)),
                new ArrayList<Movimiento>(), new ArrayList<Tramite>(), Arrays.asList(n));
        List<DocumentosTerceroCalculo.AnticipoDisponible> anticipos = new ArrayList<>();
        anticipos.add(anticipo("ANT-2", 200, 150.5));
        anticipos.add(anticipo("ANT-0", 50, 0.01));
        List<FilaDocumentoTercero> conFavor = DocumentosTerceroCalculo.conSaldoAFavor(conAnexo, anticipos);
        FilaDocumentoTercero fav = conFavor.get(conFavor.size() - 1);
        verifica("el saldo a favor sale despues del anexo y solo con saldo sobre la tolerancia", conFavor.size() == conAnexo.size() + 1
                && fav.getSeccion() == FilaDocumentoTercero.SALDO_A_FAVOR && "ANT-2".equals(fav.getNumero()) && conFavor.get(conFavor.size() - 2).getSeccion() == 2);
        verifica("la fila de saldo a favor no aporta a ningun total", fav.getTotal() == null && fav.getSaldo() == null && fav.getPagado() == null
                && fav.getIva() == null && fav.getAnticipo() == null && fav.getMovValor() == 200.0 && fav.getSinAplicar() == 150.5);
        verifica("el saldo del encabezado no cuenta el anticipo", DocumentosTerceroCalculo.saldoDocumentos(conFavor) == 40.0);
        verifica("sin anticipos la lista queda igual", DocumentosTerceroCalculo.conSaldoAFavor(conAnexo, new ArrayList<DocumentosTerceroCalculo.AnticipoDisponible>()).size() == conAnexo.size());
        verifica("texto del saldo del encabezado", "Saldo por cobrar: 40,00".equals(DocumentosTerceroCalculo.textoSaldo("Saldo por cobrar", conFavor))
                && "Saldo por pagar: 1.234,56".equals(DocumentosTerceroCalculo.textoSaldo("Saldo por pagar", armar(filtro(null, null), doc("D", 1234.56, 1L)))));

        System.out.println(pruebas + " verificaciones, " + fallos + " fallos");
        if (fallos > 0) {
            System.exit(1);
        }
    }
}
