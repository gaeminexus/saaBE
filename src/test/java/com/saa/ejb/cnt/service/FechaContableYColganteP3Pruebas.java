package com.saa.ejb.cnt.service;

import java.time.LocalDate;

import com.saa.basico.util.IncomeException;

/** P3-e1 (A16 y A21): fecha contable de negocio y mayorizacion colgante. Pruebas puras, sin framework: sale con codigo 1 si falla. */
public class FechaContableYColganteP3Pruebas {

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
        LocalDate hoy = LocalDate.of(2026, 11, 29);
        LocalDate julio = LocalDate.of(2026, 7, 15);

        System.out.println("(a) A16: con la fecha de negocio, siempre esa");
        verifica("apagada: la fecha de negocio", FechaContableNegocio.resolver(julio, false, hoy, "x").equals(julio));
        verifica("encendida: la fecha de negocio", FechaContableNegocio.resolver(julio, true, hoy, "x").equals(julio));

        System.out.println("(b) A16: sin fecha de negocio");
        verifica("apagada: hoy, como siempre", FechaContableNegocio.resolver(null, false, hoy, "x").equals(hoy));
        boolean rechazo = false;
        String mensaje = null;
        try {
            FechaContableNegocio.resolver(null, true, hoy, "el reverso del desembolso");
        } catch (IncomeException e) {
            rechazo = true;
            mensaje = e.getMessage();
        }
        verifica("encendida: se rechaza con FECHA_NEGOCIO_REQUERIDA y dice donde", rechazo && mensaje.startsWith("FECHA_NEGOCIO_REQUERIDA:") && mensaje.contains("el reverso del desembolso"));
        System.clearProperty(FechaContableNegocio.PROPIEDAD);
        verifica("la propiedad esta apagada por defecto", !FechaContableNegocio.rechazaSinFecha());
        verifica("apagada por defecto: deNegocioOHoy(null) = hoy del sistema", FechaContableNegocio.deNegocioOHoy(null, "x").equals(LocalDate.now()));
        System.setProperty(FechaContableNegocio.PROPIEDAD, "true");
        verifica("encendida con true", FechaContableNegocio.rechazaSinFecha());
        System.clearProperty(FechaContableNegocio.PROPIEDAD);

        System.out.println("(c) A21: mayorizacion colgante");
        System.clearProperty(ReglaMayorizacionColgante.PROPIEDAD);
        verifica("apagada por defecto", !ReglaMayorizacionColgante.activa());
        verifica("referencia con mayorizacion que existe: no es colgante", !ReglaMayorizacionColgante.esColgante(55L, true));
        verifica("referencia a una mayorizacion que ya no existe: colgante", ReglaMayorizacionColgante.esColgante(55L, false));
        verifica("sin referencia: no es colgante", !ReglaMayorizacionColgante.esColgante(null, false));
        verifica("la nota dice la referencia limpiada", ReglaMayorizacionColgante.nota(55L).contains("55") && ReglaMayorizacionColgante.nota(55L).contains("colgante"));
        System.setProperty(ReglaMayorizacionColgante.PROPIEDAD, "true");
        verifica("encendida con true", ReglaMayorizacionColgante.activa());
        System.clearProperty(ReglaMayorizacionColgante.PROPIEDAD);

        System.out.println();
        System.out.println(pruebas + " verificaciones, " + fallos + " fallos");
        if (fallos > 0) {
            System.exit(1);
        }
    }
}
