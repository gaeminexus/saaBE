package com.saa.ejb.cxp.service;

import java.util.Arrays;
import java.util.HashSet;
import java.util.Set;

import com.saa.ejb.cnt.util.ContextoCentroCosto;

/** Pruebas de SustentoCentroCosto (pura) y del contexto con sustento escogido. Sin framework: sale con 1 si algo falla. */
public class SustentoCentroCostoPruebas {

    private static int pruebas = 0;
    private static int fallos = 0;

    private static void verifica(String nombre, boolean ok) {
        pruebas++;
        if (!ok) {
            fallos++;
            System.out.println("FALLA: " + nombre);
        }
    }

    private static Set<String> set(String... s) {
        return new HashSet<String>(Arrays.asList(s));
    }

    public static void main(String[] args) {
        verifica("las dos propiedades estan apagadas por defecto", !SustentoCentroCosto.sustentoActivo() && !SustentoCentroCosto.ivaActivo());
        verifica("sin propiedad no se usa la cuenta del centro", !SustentoCentroCosto.usaCuentaDelCentro(5L));
        System.setProperty(SustentoCentroCosto.PROPIEDAD_IVA, "true");
        verifica("con la propiedad y centro se usa la cuenta del centro", SustentoCentroCosto.usaCuentaDelCentro(5L));
        verifica("sin centro no", !SustentoCentroCosto.usaCuentaDelCentro(null));
        System.clearProperty(SustentoCentroCosto.PROPIEDAD_IVA);

        verifica("el centro de la cabecera manda", SustentoCentroCosto.centroEfectivo(3L, 9L) == 3L);
        verifica("sin cabecera, el del contexto", SustentoCentroCosto.centroEfectivo(null, 9L) == 9L);
        verifica("ninguno: null", SustentoCentroCosto.centroEfectivo(null, null) == null);

        // decidir
        SustentoCentroCosto.Decision d = SustentoCentroCosto.decidir(set(), null, "01");
        verifica("centro sin codigos: el automatico", "01".equals(d.sustento) && d.error == null && !d.pendiente);
        d = SustentoCentroCosto.decidir(null, null, null);
        verifica("sin nada: pendiente", d.sustento == null && d.pendiente && d.error == null);
        d = SustentoCentroCosto.decidir(set(), "03", "01");
        verifica("centro sin codigos y escogido: el escogido", "03".equals(d.sustento));
        d = SustentoCentroCosto.decidir(set("02", "06"), "06", "01");
        verifica("con codigos y escogido dentro: el escogido", "06".equals(d.sustento) && d.error == null);
        d = SustentoCentroCosto.decidir(set("02", "06"), "01", "01");
        verifica("con codigos y escogido fuera: error", d.sustento == null && d.error != null);
        d = SustentoCentroCosto.decidir(set("01", "06"), null, "01");
        verifica("con codigos, sin escoger y el automatico esta dentro: el automatico", "01".equals(d.sustento) && !d.pendiente);
        d = SustentoCentroCosto.decidir(set("02", "06"), null, "01");
        verifica("con codigos, sin escoger y el automatico fuera: pendiente", d.sustento == null && d.pendiente && d.error == null);
        d = SustentoCentroCosto.decidir(set("02"), "  ", "02");
        verifica("escogido en blanco = no escogio", "02".equals(d.sustento));

        // validacion previa
        verifica("sin centro no valida", SustentoCentroCosto.errorDeEleccion(null, set("01"), null) == null);
        verifica("centro sin codigos no valida", SustentoCentroCosto.errorDeEleccion(4L, set(), null) == null);
        verifica("con codigos y sin escoger: error", SustentoCentroCosto.errorDeEleccion(4L, set("01"), null) != null);
        verifica("con codigos y fuera de la lista: error", SustentoCentroCosto.errorDeEleccion(4L, set("01"), "02") != null);
        verifica("con codigos y dentro: ok", SustentoCentroCosto.errorDeEleccion(4L, set("01", "02"), " 02 ") == null);

        // sugerido
        verifica("sugerido sin lista = automatico", "01".equals(SustentoCentroCosto.sugerido(set(), "01")));
        verifica("sugerido con lista y automatico dentro", "01".equals(SustentoCentroCosto.sugerido(set("01", "02"), "01")));
        verifica("sugerido con lista y automatico fuera = nada", SustentoCentroCosto.sugerido(set("02"), "01") == null);

        // contexto
        verifica("sin contexto no hay sustento escogido", ContextoCentroCosto.sustentoEscogido() == null);
        ContextoCentroCosto.fijar(7L, "06");
        try {
            verifica("el contexto trae centro y sustento", ContextoCentroCosto.actual() == 7L && "06".equals(ContextoCentroCosto.sustentoEscogido()));
            ContextoCentroCosto.fijar(8L);
            verifica("un contexto anidado sin sustento no hereda el escogido", ContextoCentroCosto.actual() == 8L && ContextoCentroCosto.sustentoEscogido() == null);
            ContextoCentroCosto.limpiar();
            verifica("al limpiar vuelve el anterior", ContextoCentroCosto.actual() == 7L && "06".equals(ContextoCentroCosto.sustentoEscogido()));
        } finally {
            ContextoCentroCosto.limpiar();
        }
        verifica("limpio del todo", !ContextoCentroCosto.activo() && ContextoCentroCosto.sustentoEscogido() == null);

        System.out.println(pruebas + " verificaciones, " + fallos + " fallos");
        if (fallos > 0) {
            System.exit(1);
        }
    }
}
