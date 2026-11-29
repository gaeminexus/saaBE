package com.saa.ejb.cxp.service;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;

import com.saa.rubros.EstadoDocumentoCxp;

/** Lote #21: reglas de «No aceptada» (estado 8). Pruebas puras, sin framework: sale con codigo 1 si falla. */
public class ReglaDocumentoNoAceptadoPruebas {

    private static int pruebas = 0;
    private static int fallos = 0;

    private static void verifica(String nombre, boolean ok) {
        pruebas++;
        if (!ok) {
            fallos++;
        }
        System.out.println((ok ? "  ok: " : "  FALLA: ") + nombre);
    }

    public static void main(String[] args) {
        System.out.println("(a) el estado nuevo");
        verifica("NO_ACEPTADO = 8 y no choca con los demas (1..7)", EstadoDocumentoCxp.NO_ACEPTADO == 8L
                && EstadoDocumentoCxp.NO_ACEPTADO != EstadoDocumentoCxp.ANULADO && EstadoDocumentoCxp.NO_ACEPTADO != EstadoDocumentoCxp.REVERTIDO);

        System.out.println("(b) desde que estados se puede marcar");
        verifica("1 LEIDO si", ReglaDocumentoNoAceptado.puedeNoAceptarse(1L));
        verifica("2 XML_CARGADO si", ReglaDocumentoNoAceptado.puedeNoAceptarse(2L));
        verifica("4 ERROR si", ReglaDocumentoNoAceptado.puedeNoAceptarse(4L));
        verifica("5 NOVEDAD si", ReglaDocumentoNoAceptado.puedeNoAceptarse(5L));
        verifica("6 REVERTIDO si (los registros ya se borraron)", ReglaDocumentoNoAceptado.puedeNoAceptarse(6L));
        verifica("3 REGISTRADO_BD NUNCA", !ReglaDocumentoNoAceptado.puedeNoAceptarse(3L));
        verifica("7 ANULADO nunca (terminal)", !ReglaDocumentoNoAceptado.puedeNoAceptarse(7L));
        verifica("8 ya marcado: no se vuelve a marcar", !ReglaDocumentoNoAceptado.puedeNoAceptarse(8L));
        verifica("sin estado: no", !ReglaDocumentoNoAceptado.puedeNoAceptarse(null));

        System.out.println("(c) el motivo");
        boolean fallo = false;
        try {
            ReglaDocumentoNoAceptado.motivoValido("   ");
        } catch (IllegalArgumentException e) {
            fallo = true;
        }
        verifica("motivo vacio: se rechaza", fallo);
        fallo = false;
        try {
            ReglaDocumentoNoAceptado.motivoValido(null);
        } catch (IllegalArgumentException e) {
            fallo = true;
        }
        verifica("motivo nulo: se rechaza", fallo);
        verifica("motivo se recorta de espacios", "servicio no recibido".equals(ReglaDocumentoNoAceptado.motivoValido("  servicio no recibido ")));
        StringBuilder largo = new StringBuilder();
        for (int i = 0; i < 501; i++) {
            largo.append('a');
        }
        fallo = false;
        try {
            ReglaDocumentoNoAceptado.motivoValido(largo.toString());
        } catch (IllegalArgumentException e) {
            fallo = true;
        }
        verifica("motivo de 501: se rechaza", fallo);
        verifica("motivo de 500: pasa", ReglaDocumentoNoAceptado.motivoValido(largo.substring(0, 500)).length() == 500);

        System.out.println("(d) la reversion");
        verifica("vuelve al estado guardado (5)", ReglaDocumentoNoAceptado.estadoAlRevertir(5L) == 5L);
        verifica("vuelve al 2 si estaba en XML_CARGADO", ReglaDocumentoNoAceptado.estadoAlRevertir(2L) == 2L);
        verifica("sin estado guardado: LEIDO", ReglaDocumentoNoAceptado.estadoAlRevertir(null) == EstadoDocumentoCxp.LEIDO);
        verifica("nunca vuelve a 3 ni a 8 (dato dañado): LEIDO", ReglaDocumentoNoAceptado.estadoAlRevertir(3L) == EstadoDocumentoCxp.LEIDO
                && ReglaDocumentoNoAceptado.estadoAlRevertir(8L) == EstadoDocumentoCxp.LEIDO);

        System.out.println("(e) el control del semaforo");
        verifica("pendientes cuentan: 1, 2, 4, 5, 6 y sin estado", ReglaDocumentoNoAceptado.esNoRegistradoParaControl(1L) && ReglaDocumentoNoAceptado.esNoRegistradoParaControl(2L)
                && ReglaDocumentoNoAceptado.esNoRegistradoParaControl(4L) && ReglaDocumentoNoAceptado.esNoRegistradoParaControl(5L)
                && ReglaDocumentoNoAceptado.esNoRegistradoParaControl(6L) && ReglaDocumentoNoAceptado.esNoRegistradoParaControl(null));
        verifica("registrados (3), anulados (7) y NO ACEPTADOS (8) no entran", !ReglaDocumentoNoAceptado.esNoRegistradoParaControl(3L)
                && !ReglaDocumentoNoAceptado.esNoRegistradoParaControl(7L) && !ReglaDocumentoNoAceptado.esNoRegistradoParaControl(8L));
        List<String[]> primeras = new ArrayList<String[]>();
        primeras.add(new String[] { "001-001-000000123", "1790000000001" });
        primeras.add(new String[] { "002-003-000000456", null });
        String t = ReglaDocumentoNoAceptado.textoFacturasNoRegistradas(3L, new BigDecimal("1234.5"), primeras, 10);
        verifica("el texto trae cantidad, total, comprobante y RUC", t.contains("3 facturas") && t.contains("1234.50") && t.contains("001-001-000000123 (1790000000001)")
                && t.contains("002-003-000000456 (sin RUC)") && t.contains("y 1 mas"));
        verifica("una sola factura va en singular", ReglaDocumentoNoAceptado.textoFacturasNoRegistradas(1L, BigDecimal.TEN, primeras.subList(0, 1), 10).contains("1 factura del TXT"));

        System.out.println();
        System.out.println(pruebas + " verificaciones, " + fallos + " fallos");
        if (fallos > 0) {
            System.exit(1);
        }
    }
}
