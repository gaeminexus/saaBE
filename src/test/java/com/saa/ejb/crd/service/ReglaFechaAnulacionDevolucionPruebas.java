package com.saa.ejb.crd.service;

import java.time.LocalDate;
import java.time.LocalDateTime;

import com.saa.basico.util.IncomeException;

/** A16 (b) (P3-e1): fecha de los contra-movimientos al anular una devolucion de aportes. Pruebas puras, sin framework: sale con codigo 1 si falla. */
public class ReglaFechaAnulacionDevolucionPruebas {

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
        LocalDate devolucion = LocalDate.of(2026, 7, 10);
        LocalDate pedida = LocalDate.of(2026, 7, 31);

        System.out.println("(a) apagada = la fecha del sistema de siempre");
        System.clearProperty(ReglaFechaAnulacionDevolucion.PROPIEDAD);
        verifica("apagada por defecto", !ReglaFechaAnulacionDevolucion.activa());
        verifica("apagada: null (se usa ahora), con o sin fechaContable", ReglaFechaAnulacionDevolucion.fechaAplicacion(false, null, devolucion, hoy) == null
                && ReglaFechaAnulacionDevolucion.fechaAplicacion(false, pedida, devolucion, hoy) == null);

        System.out.println("(b) encendida");
        LocalDateTime conFecha = ReglaFechaAnulacionDevolucion.fechaAplicacion(true, pedida, devolucion, hoy);
        verifica("con fechaContable: esa fecha", conFecha.equals(pedida.atStartOfDay()));
        LocalDateTime sinFecha = ReglaFechaAnulacionDevolucion.fechaAplicacion(true, null, devolucion, hoy);
        verifica("sin fechaContable: la fecha de la devolucion original, nunca hoy", sinFecha.equals(devolucion.atStartOfDay()) && !sinFecha.toLocalDate().equals(hoy));
        boolean futura = false;
        try {
            ReglaFechaAnulacionDevolucion.fechaAplicacion(true, hoy.plusDays(1), devolucion, hoy);
        } catch (IncomeException e) {
            futura = e.getMessage().startsWith("FECHA_CONTABLE_FUTURA");
        }
        verifica("una fecha futura se rechaza", futura);
        boolean sinNada = false;
        try {
            ReglaFechaAnulacionDevolucion.fechaAplicacion(true, null, null, hoy);
        } catch (IncomeException e) {
            sinNada = e.getMessage().startsWith("FECHA_NEGOCIO_REQUERIDA");
        }
        verifica("sin fechaContable y sin fecha de la devolucion: se rechaza (no se inventa hoy)", sinNada);
        verifica("la fecha de hoy es valida si se pide expresamente", ReglaFechaAnulacionDevolucion.fechaAplicacion(true, hoy, devolucion, hoy).equals(hoy.atStartOfDay()));
        System.setProperty(ReglaFechaAnulacionDevolucion.PROPIEDAD, "true");
        verifica("encendida con true", ReglaFechaAnulacionDevolucion.activa());
        System.clearProperty(ReglaFechaAnulacionDevolucion.PROPIEDAD);

        System.out.println();
        System.out.println(pruebas + " verificaciones, " + fallos + " fallos");
        if (fallos > 0) {
            System.exit(1);
        }
    }
}
