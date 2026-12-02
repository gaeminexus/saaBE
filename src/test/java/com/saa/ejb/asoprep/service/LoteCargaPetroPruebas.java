package com.saa.ejb.asoprep.service;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import com.saa.model.crd.HistorialSueldo;

/** Pruebas puras del lote de la carga Petro: con clave, sin clave, rol repetido, historial ausente. Sin framework: sale con 1 si algo falla. */
public class LoteCargaPetroPruebas {

    private static int pruebas = 0;
    private static int fallos = 0;

    private static void verifica(String nombre, boolean ok) {
        pruebas++;
        if (!ok) {
            fallos++;
            System.out.println("FALLA: " + nombre);
        }
    }

    private static Long[] par(long rol, long id) {
        return new Long[] {Long.valueOf(rol), Long.valueOf(id)};
    }

    public static void main(String[] args) {
        LoteCargaPetro.cerrar();
        verifica("sin aplicacion en curso no hay lote", LoteCargaPetro.actual() == null);
        LoteCargaPetro.abrir();
        LoteCargaPetro l = LoteCargaPetro.actual();
        verifica("abierto, el lote existe y esta vacio", l != null && l.entidadDeRol(1L) == null && !l.sinAfectaciones(10L) && !l.tieneHistorial(5L));

        // entidades: solo roles con UNA entidad; ausentes y repetidos caen a la consulta de siempre
        l.cargarEntidades(Arrays.asList(par(100, 7), par(200, 8), par(200, 9), par(300, 11)));
        verifica("rol con una entidad: viene del lote", Long.valueOf(7L).equals(l.entidadDeRol(100L)) && Long.valueOf(11L).equals(l.entidadDeRol(300L)));
        verifica("rol con dos entidades: NO se guarda (la consulta de siempre decide el orden)", l.entidadDeRol(200L) == null);
        verifica("rol que el lote no trae: nulo (consulta de siempre), nunca «no encontrado»", l.entidadDeRol(999L) == null && l.entidadDeRol(null) == null);

        // historial: cargado sin fila != no cargado
        HistorialSueldo h = new HistorialSueldo();
        Map<Long, HistorialSueldo> encontrados = new HashMap<Long, HistorialSueldo>();
        encontrados.put(7L, h);
        l.cargarHistoriales(Arrays.asList(7L, 11L), encontrados);
        verifica("historial cargado con fila", l.tieneHistorial(7L) && l.historial(7L) == h);
        verifica("historial cargado SIN fila: el lote sabe que no hay (nulo)", l.tieneHistorial(11L) && l.historial(11L) == null);
        verifica("historial de una entidad que el lote no cargo: se consulta", !l.tieneHistorial(8L) && !l.tieneHistorial(null));

        // AVPC: solo el «ninguna» se resuelve por el lote
        verifica("antes de cargar las AVPC el lote no decide", !l.sinAfectaciones(10L));
        l.cargarParticipesConAfectaciones(Arrays.asList(20L, 30L));
        verifica("participe sin AVPC: el lote responde «ninguna»", l.sinAfectaciones(10L) && l.sinAfectaciones(40L));
        verifica("participe CON AVPC: el lote no decide (se consulta y se aplica como siempre)", !l.sinAfectaciones(20L) && !l.sinAfectaciones(30L));
        verifica("participe nulo: no decide", !l.sinAfectaciones(null));

        // sin AVPC cargadas (lista vacia) vale: ninguna
        LoteCargaPetro.abrir();
        LoteCargaPetro vacio = LoteCargaPetro.actual();
        vacio.cargarParticipesConAfectaciones(new ArrayList<Long>());
        verifica("carga sin ninguna AVPC: todos «ninguna»", vacio.sinAfectaciones(1L));

        // cerrar limpia; una carga nueva empieza vacia
        LoteCargaPetro.cerrar();
        verifica("cerrar quita el lote del hilo", LoteCargaPetro.actual() == null);
        LoteCargaPetro.abrir();
        verifica("una carga nueva no hereda nada", LoteCargaPetro.actual().entidadDeRol(100L) == null && !LoteCargaPetro.actual().sinAfectaciones(10L));
        LoteCargaPetro.cerrar();

        System.out.println(pruebas + " verificaciones, " + fallos + " fallos");
        if (fallos > 0) {
            System.exit(1);
        }
    }
}
