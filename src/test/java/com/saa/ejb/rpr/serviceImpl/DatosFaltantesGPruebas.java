package com.saa.ejb.rpr.serviceImpl;

import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;

import com.saa.ejb.rpr.service.dto.FaltanteG;
import com.saa.ejb.rpr.service.dto.ResultadoFaltantesG;

/**
 * L-6: pruebas sin framework de la agrupación de faltantes, del texto de las observaciones y del parser de la fecha de jubilación de la
 * G44 (extraído de {@code GeneracionG44ServiceImpl}). Correr: {@code sh tools/pruebas/correr-pruebas-l6.sh}.
 */
public class DatosFaltantesGPruebas {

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

    private static DatosFaltantesG.Hallazgo h(String clave, Long cod, String razon, String g, String campo) {
        return new DatosFaltantesG.Hallazgo(clave, cod, razon, g, campo);
    }

    // ---- Copia LITERAL del código que tenía GeneracionG44ServiceImpl antes de extraerlo (referencia para comparar) ----
    private static LocalDate antesJubilados(String raw) {
        if (raw == null) return null;
        String rawFecha = raw.trim();
        LocalDate fechaJubilacion = null;
        DateTimeFormatter[] formatos = {
            DateTimeFormatter.ofPattern("yyyy-MM-dd"),
            DateTimeFormatter.ofPattern("dd/MM/yyyy"),
            DateTimeFormatter.ofPattern("dd-MM-yyyy"),
            DateTimeFormatter.ofPattern("yyyy/MM/dd"),
            DateTimeFormatter.ofPattern("MM/dd/yyyy"),
            DateTimeFormatter.ofPattern("d/M/yyyy"),
            DateTimeFormatter.ofPattern("d-M-yyyy")
        };
        for (DateTimeFormatter fmt : formatos) {
            try { fechaJubilacion = LocalDate.parse(rawFecha, fmt); break; }
            catch (Exception ex) { /* siguiente formato */ }
        }
        return fechaJubilacion;
    }

    private static LocalDate antesExJubilados(String raw) {
        if (raw == null) return null;
        String rawFecha = raw.trim();
        LocalDate fechaJubilacion = null;
        DateTimeFormatter[] formatos = {
            DateTimeFormatter.ofPattern("yyyy-MM-dd"),
            DateTimeFormatter.ofPattern("dd/MM/yyyy"),
            DateTimeFormatter.ofPattern("dd-MM-yyyy"),
            DateTimeFormatter.ofPattern("yyyy/MM/dd"),
            DateTimeFormatter.ofPattern("d/M/yyyy"),
            DateTimeFormatter.ofPattern("d-M-yyyy")
        };
        for (DateTimeFormatter fmt : formatos) {
            try { fechaJubilacion = LocalDate.parse(rawFecha, fmt); break; }
            catch (Exception ex) { /* siguiente formato */ }
        }
        return fechaJubilacion;
    }

    private static boolean igual(Object a, Object b) {
        return a == null ? b == null : a.equals(b);
    }

    public static void main(String[] args) {
        System.out.println("(a) agrupación: un partícipe y campo salen una vez, con todas sus estructuras");
        List<DatosFaltantesG.Hallazgo> hs = new ArrayList<>();
        hs.add(h("E1", 1L, "PEREZ ANA", "G41", "FECHA_NACIMIENTO"));
        hs.add(h("E1", 1L, "PEREZ ANA", "G45", "FECHA_NACIMIENTO"));
        hs.add(h("E1", 1L, "PEREZ ANA", "G41", "FECHA_INGRESO_FONDO"));
        hs.add(h("E2", 2L, "ALVAREZ LUIS", "G43", "FECHA_SALIDA"));
        hs.add(h("I999", null, null, "G44", "FECHA_JUBILACION"));
        ResultadoFaltantesG r = DatosFaltantesG.armar(867L, 7L, 2026L, hs);
        verifica("3 partícipes distintos", r.getTotalParticipes() == 3);
        verifica("4 campos (no 5 hallazgos)", r.getTotalCampos() == 4 && r.getFaltantes().size() == 4);
        FaltanteG nac = r.getFaltantes().stream().filter(f -> "FECHA_NACIMIENTO".equals(f.getCampo())).findFirst().get();
        verifica("fecha de nacimiento de Pérez sale con G41 y G45", nac.getEstructuras().equals(List.of("G41", "G45")));
        verifica("lleva código de entidad y descripción", nac.getCodigoEntidad() == 1L && nac.getDescripcion().startsWith("Fecha de nacimiento"));
        verifica("cabecera: ejecución, mes y año", r.getCodigoEjecucion() == 867L && r.getMes() == 7L && r.getAnio() == 2026L);

        System.out.println("(b) orden: razón social y después campo; sin razón social al final");
        List<String> orden = new ArrayList<>();
        for (FaltanteG f : r.getFaltantes()) orden.add((f.getRazonSocial() == null ? "-" : f.getRazonSocial()) + "/" + f.getCampo());
        verifica("orden: " + orden, orden.equals(List.of("ALVAREZ LUIS/FECHA_SALIDA", "PEREZ ANA/FECHA_INGRESO_FONDO",
                "PEREZ ANA/FECHA_NACIMIENTO", "-/FECHA_JUBILACION")));
        List<DatosFaltantesG.Hallazgo> mixto = new ArrayList<>();
        mixto.add(h("E5", 5L, "zapata", "G41", "GENERO"));
        mixto.add(h("E6", 6L, "Alba", "G41", "GENERO"));
        verifica("el orden no distingue mayúsculas (Alba antes que zapata)",
                DatosFaltantesG.armar(1L, 7L, 2026L, mixto).getFaltantes().get(0).getRazonSocial().equals("Alba"));

        System.out.println("(c) un partícipe sin ENTD con la misma identificación en dos G es uno solo");
        List<DatosFaltantesG.Hallazgo> sinEntd = new ArrayList<>();
        sinEntd.add(h("I77", null, null, "G44", "FECHA_JUBILACION"));
        sinEntd.add(h("I77", null, null, "G44", "FECHA_JUBILACION"));
        ResultadoFaltantesG r2 = DatosFaltantesG.armar(1L, 7L, 2026L, sinEntd);
        verifica("un campo y un partícipe", r2.getTotalCampos() == 1 && r2.getTotalParticipes() == 1);
        verifica("sin hallazgos: lista vacía y totales en cero", DatosFaltantesG.armar(1L, 7L, 2026L, new ArrayList<>()).getTotalCampos() == 0);

        System.out.println("(d) texto de las observaciones");
        verifica("con faltantes: " + DatosFaltantesG.textoObservaciones(r),
                "DATOS FALTANTES: 4 dato(s) en 3 participe(s); ver GET /ejrc/faltantes/867. ".equals(DatosFaltantesG.textoObservaciones(r)));
        verifica("no verificado con mensaje", "no se pudo verificar los datos faltantes: boom. ".equals(DatosFaltantesG.textoNoVerificado(new RuntimeException("boom"))));
        verifica("no verificado sin mensaje usa la clase", DatosFaltantesG.textoNoVerificado(new IllegalStateException()).contains("IllegalStateException"));

        System.out.println("(e) parser de la G44: igual que antes, para cada formato de cada lista");
        String[] entradas = { "2020-05-17", "17/05/2020", "17-05-2020", "2020/05/17", "05/17/2020", "7/5/2020", "7-5-2020",
            " 2020-05-17 ", "31/12/2019", "12/31/2019", "", "   ", "basura", "2020-13-45", "17.05.2020", null };
        for (String e : entradas) {
            LocalDate nuevoJ = GeneracionG44ServiceImpl.parsearFechaJubilacion(e, GeneracionG44ServiceImpl.FORMATOS_JUBILADOS);
            LocalDate nuevoE = GeneracionG44ServiceImpl.parsearFechaJubilacion(e, GeneracionG44ServiceImpl.FORMATOS_EXJUBILADOS);
            verifica("jubilados [" + e + "] -> " + nuevoJ, igual(antesJubilados(e), nuevoJ));
            verifica("ex-jubilados [" + e + "] -> " + nuevoE, igual(antesExJubilados(e), nuevoE));
        }
        verifica("MM/dd/yyyy solo lo entiende la lista de jubilados",
                GeneracionG44ServiceImpl.parsearFechaJubilacion("05/17/2020", GeneracionG44ServiceImpl.FORMATOS_JUBILADOS) != null
                && GeneracionG44ServiceImpl.parsearFechaJubilacion("05/17/2020", GeneracionG44ServiceImpl.FORMATOS_EXJUBILADOS) == null);
        verifica("las listas tienen 7 y 6 formatos", GeneracionG44ServiceImpl.FORMATOS_JUBILADOS.length == 7
                && GeneracionG44ServiceImpl.FORMATOS_EXJUBILADOS.length == 6);

        System.out.println();
        System.out.println("Pruebas: " + pruebas + ", fallos: " + fallos);
        if (fallos > 0) {
            System.exit(1);
        }
    }
}
