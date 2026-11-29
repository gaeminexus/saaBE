package com.saa.ejb.cnt.util;

import java.util.ArrayList;
import java.util.List;

import com.saa.model.cnt.CentroCosto;
import com.saa.model.cnt.DetalleAsiento;
import com.saa.model.cnt.NaturalezaCuenta;
import com.saa.model.cnt.PlanCuenta;

/**
 * N-8 (b): pruebas sin framework de la regla de lineas del centro de costo (a cuales se aplica, cuales quedan sin centro, el propio se respeta),
 * del contexto por hilo (fijar, limpiar, anidado, activo con centro nulo) y de los mensajes. Correr: {@code sh tools/pruebas/correr-pruebas-n8.sh}.
 */
public class CentroCostoN8Pruebas {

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

    private static DetalleAsiento linea(Long manejaCentro, CentroCosto propio) {
        NaturalezaCuenta n = new NaturalezaCuenta();
        n.setManejaCentroCosto(manejaCentro);
        PlanCuenta c = new PlanCuenta();
        c.setNaturalezaCuenta(n);
        DetalleAsiento d = new DetalleAsiento();
        d.setPlanCuenta(c);
        d.setCentroCosto(propio);
        return d;
    }

    private static CentroCosto centro(Long codigo, Long tipo, Long estado) {
        CentroCosto c = new CentroCosto();
        c.setCodigo(codigo);
        c.setTipo(tipo);
        c.setEstado(estado);
        return c;
    }

    public static void main(String[] args) {
        System.out.println("(a) la regla de lineas: solo las cuentas con manejaCentroCosto = 1");
        CentroCosto elegido = centro(7L, 2L, 1L);
        List<DetalleAsiento> lineas = new ArrayList<>();
        DetalleAsiento gasto = linea(1L, null);     // cuenta de gasto: maneja centro
        DetalleAsiento iva = linea(0L, null);       // IVA: no maneja
        DetalleAsiento proveedor = linea(null, null); // CxP: sin dato
        lineas.add(gasto); lineas.add(iva); lineas.add(proveedor);
        int sin = ContextoCentroCosto.aplicar(lineas, elegido);
        verifica("con centro: se aplica a la linea que maneja y a ninguna otra", gasto.getCentroCosto() == elegido
                && iva.getCentroCosto() == null && proveedor.getCentroCosto() == null);
        verifica("con centro: ninguna linea que maneja queda sin centro", sin == 0);

        List<DetalleAsiento> dos = new ArrayList<>();
        dos.add(linea(1L, null)); dos.add(linea(1L, null)); dos.add(linea(0L, null));
        verifica("sin centro: cuenta las dos lineas que manejan (y no la otra)", ContextoCentroCosto.aplicar(dos, null) == 2);
        verifica("contarSinCentro no toca nada: sigue siendo 2", ContextoCentroCosto.contarSinCentro(dos) == 2
                && dos.get(0).getCentroCosto() == null);

        CentroCosto propio = centro(9L, 2L, 1L);
        DetalleAsiento conPropio = linea(1L, propio);
        List<DetalleAsiento> unaConPropio = new ArrayList<>();
        unaConPropio.add(conPropio);
        unaConPropio.add(linea(1L, null));
        int sin2 = ContextoCentroCosto.aplicar(unaConPropio, elegido);
        verifica("una linea que ya trae su centro lo conserva (no se pisa)", conPropio.getCentroCosto() == propio);
        verifica("la otra recibe el elegido y no quedan sin centro", unaConPropio.get(1).getCentroCosto() == elegido && sin2 == 0);
        verifica("lineas nulas: 0", ContextoCentroCosto.aplicar(null, elegido) == 0);
        verifica("una linea sin cuenta no maneja centro", !ContextoCentroCosto.manejaCentro(new DetalleAsiento()));
        verifica("la cuenta nula no maneja centro", !ContextoCentroCosto.manejaCentro((PlanCuenta) null));

        System.out.println("(b) el centro elegido: activo y de movimiento");
        verifica("sin id no hay nada que validar", ContextoCentroCosto.errorCentro(null, null) == null);
        verifica("activo y de movimiento: sirve", ContextoCentroCosto.errorCentro(7L, centro(7L, 2L, 1L)) == null);
        verifica("de acumulacion (tipo 1): invalido", "CENTRO_COSTO_INVALIDO: 7".equals(ContextoCentroCosto.errorCentro(7L, centro(7L, 1L, 1L))));
        verifica("inactivo (estado 2): invalido", "CENTRO_COSTO_INVALIDO: 7".equals(ContextoCentroCosto.errorCentro(7L, centro(7L, 2L, 2L))));
        verifica("que no existe: invalido", "CENTRO_COSTO_INVALIDO: 7".equals(ContextoCentroCosto.errorCentro(7L, null)));

        System.out.println("(c) el contexto por hilo");
        verifica("al empezar no hay contexto", !ContextoCentroCosto.activo() && ContextoCentroCosto.actual() == null);
        ContextoCentroCosto.fijar(null);
        verifica("fijado con centro nulo: ACTIVO, sin centro", ContextoCentroCosto.activo() && ContextoCentroCosto.actual() == null);
        ContextoCentroCosto.limpiar();
        verifica("limpiado: ya no esta activo", !ContextoCentroCosto.activo());
        ContextoCentroCosto.fijar(5L);
        verifica("fijado con 5", ContextoCentroCosto.activo() && ContextoCentroCosto.actual() == 5L);
        ContextoCentroCosto.fijar(8L); // un punto de entrada que llama a otro
        verifica("anidado: manda el ultimo (8)", ContextoCentroCosto.actual() == 8L);
        ContextoCentroCosto.limpiar();
        verifica("al limpiar el interno vuelve el externo (5)", ContextoCentroCosto.activo() && ContextoCentroCosto.actual() == 5L);
        ContextoCentroCosto.limpiar();
        verifica("al limpiar el externo ya no hay contexto", !ContextoCentroCosto.activo());
        ContextoCentroCosto.limpiar();
        verifica("limpiar sin contexto no falla", !ContextoCentroCosto.activo());
        try {
            ContextoCentroCosto.fijar(3L);
            throw new IllegalStateException("falla del proceso");
        } catch (IllegalStateException e) {
            // el finally de los puntos de entrada limpia aunque el proceso falle
        } finally {
            ContextoCentroCosto.limpiar();
        }
        verifica("limpiar en un finally deja el hilo limpio aunque el proceso falle", !ContextoCentroCosto.activo());
        Thread otro = new Thread(() -> verifica("otro hilo no ve el contexto de este", !ContextoCentroCosto.activo()));
        ContextoCentroCosto.fijar(1L);
        try {
            otro.start();
            otro.join();
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        } finally {
            ContextoCentroCosto.limpiar();
        }

        System.out.println("(d) mensajes y deteccion del error");
        verifica("obligatorio", "CENTRO_COSTO_OBLIGATORIO: Factura compra: 001-001-123: 2 linea(s) sin centro de costo".equals(
                CentroCostoException.mensajeObligatorio("Factura compra: 001-001-123", 2)));
        verifica("esDe: la propia excepcion", CentroCostoException.esDe(new CentroCostoException("x")));
        verifica("esDe: envuelta por una Exception con la causa", CentroCostoException.esDe(new Exception("otra cosa", new CentroCostoException("x"))));
        verifica("esDe: envuelta solo por el mensaje (se pierde el tipo)", CentroCostoException.esDe(new Exception("CENTRO_COSTO_OBLIGATORIO: doc: 1 linea(s) sin centro de costo")));
        verifica("esDe: el invalido tambien", CentroCostoException.esDe(new Exception("CENTRO_COSTO_INVALIDO: 7")));
        verifica("esDe: cualquier otro error no", !CentroCostoException.esDe(new Exception("El proveedor no tiene cuenta")) && !CentroCostoException.esDe(null));

        System.out.println();
        System.out.println("Pruebas: " + pruebas + ", fallos: " + fallos);
        if (fallos > 0) {
            System.exit(1);
        }
    }
}
