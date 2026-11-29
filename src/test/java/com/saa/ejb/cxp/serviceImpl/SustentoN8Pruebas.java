package com.saa.ejb.cxp.serviceImpl;

import java.util.HashSet;
import java.util.Set;

import com.saa.ejb.cnt.util.CentroCostoObligatorio;
import com.saa.ejb.cxc.util.SustentoRetencion;
import com.saa.model.cxp.ResultadoSustento;

/**
 * N-8: pruebas sin framework de lo puro: la decision del sustento con y sin centro de costo (con IVA), las tres propiedades (apagadas por
 * defecto) y el codSustento de la retencion. Correr: {@code sh tools/pruebas/correr-pruebas-n8.sh}.
 */
public class SustentoN8Pruebas {

    private static int fallos = 0;
    private static int pruebas = 0;

    private static void verifica(String nombre, boolean condicion) {
        pruebas++;
        if (!condicion) {
            fallos++;
            System.out.println("  FALLA: " + nombre);
        } else {
            System.out.println("  ok: " + nombre);
        }
    }

    private static boolean es(String sustento, String regla, String[] d) {
        return sustento.equals(d[0]) && regla.equals(d[1]);
    }

    public static void main(String[] args) {
        Set<Long> conCredito = new HashSet<>();
        conCredito.add(7L); // un centro de arriendos, con credito

        System.out.println("(a) decision del sustento de una compra CON IVA");
        verifica("sin centro, propiedad apagada: 01 (la regla del IVA de siempre)",
                es("01", ResultadoSustento.REGLA_IVA_SIN_CENTRO, SustentoTributarioServiceImpl.decidirConIva(conCredito, null, false)));
        verifica("sin centro, propiedad encendida: 02 con la regla nueva",
                es("02", ResultadoSustento.REGLA_IVA_SIN_CENTRO_02, SustentoTributarioServiceImpl.decidirConIva(conCredito, null, true)));
        verifica("con centro con credito: 01, con o sin propiedad",
                es("01", ResultadoSustento.REGLA_CENTRO_CON_CREDITO, SustentoTributarioServiceImpl.decidirConIva(conCredito, 7L, false))
                && es("01", ResultadoSustento.REGLA_CENTRO_CON_CREDITO, SustentoTributarioServiceImpl.decidirConIva(conCredito, 7L, true)));
        verifica("con centro sin credito: 02, con o sin propiedad",
                es("02", ResultadoSustento.REGLA_CENTRO_SIN_CREDITO, SustentoTributarioServiceImpl.decidirConIva(conCredito, 9L, false))
                && es("02", ResultadoSustento.REGLA_CENTRO_SIN_CREDITO, SustentoTributarioServiceImpl.decidirConIva(conCredito, 9L, true)));
        verifica("el rubro vacio (sin centros con credito) y un centro: 02", es("02", ResultadoSustento.REGLA_CENTRO_SIN_CREDITO,
                SustentoTributarioServiceImpl.decidirConIva(new HashSet<>(), 7L, false)));

        System.out.println("(b) propiedades: apagadas por defecto");
        String[] props = { SustentoTributarioServiceImpl.PROPIEDAD_SUSTENTO_SIN_CENTRO_02, SustentoRetencion.PROPIEDAD_RETENCION_SUSTENTO_DE_LA_FACTURA,
            CentroCostoObligatorio.PROPIEDAD };
        String[] antes = new String[props.length];
        for (int i = 0; i < props.length; i++) antes[i] = System.getProperty(props[i]);
        try {
            verifica("nombres", "saa.sri.sustentoSinCentroCosto02".equals(props[0]) && "saa.sri.retencionSustentoDeLaFactura".equals(props[1])
                    && "saa.cxp.centroCostoObligatorio".equals(props[2]));
            for (String p : props) System.clearProperty(p);
            verifica("sin propiedades: las tres apagadas", !SustentoTributarioServiceImpl.sustentoSinCentroCosto02()
                    && !SustentoRetencion.activa() && !CentroCostoObligatorio.activo());
            for (String p : props) System.setProperty(p, "true");
            verifica("con true: las tres encendidas", SustentoTributarioServiceImpl.sustentoSinCentroCosto02()
                    && SustentoRetencion.activa() && CentroCostoObligatorio.activo());
            for (String p : props) System.setProperty(p, "si");
            verifica("un valor que no es booleano: apagadas", !SustentoTributarioServiceImpl.sustentoSinCentroCosto02()
                    && !SustentoRetencion.activa() && !CentroCostoObligatorio.activo());
        } finally {
            for (int i = 0; i < props.length; i++) {
                if (antes[i] != null) System.setProperty(props[i], antes[i]); else System.clearProperty(props[i]);
            }
        }

        System.out.println("(c) codSustento de la retencion");
        verifica("propiedad apagada: siempre 02, aunque la compra sea 01", "02".equals(SustentoRetencion.codigoSustento(false, "01")));
        verifica("encendida y la compra es 01: 01", "01".equals(SustentoRetencion.codigoSustento(true, "01")));
        verifica("encendida y la compra es 02: 02", "02".equals(SustentoRetencion.codigoSustento(true, "02")));
        verifica("encendida y la compra es 07: 07", "07".equals(SustentoRetencion.codigoSustento(true, "07")));
        verifica("encendida y se recorta ' 01 ': 01", "01".equals(SustentoRetencion.codigoSustento(true, " 01 ")));
        verifica("encendida y el sustento es nulo: 02", "02".equals(SustentoRetencion.codigoSustento(true, null)));
        verifica("encendida y el sustento es vacio: 02", "02".equals(SustentoRetencion.codigoSustento(true, "  ")));
        verifica("encendida y el sustento no son dos digitos ('1'): 02", "02".equals(SustentoRetencion.codigoSustento(true, "1")));
        verifica("encendida y el sustento es raro ('AB'): 02", "02".equals(SustentoRetencion.codigoSustento(true, "AB")));

        System.out.println();
        System.out.println("Pruebas: " + pruebas + ", fallos: " + fallos);
        if (fallos > 0) {
            System.exit(1);
        }
    }
}
