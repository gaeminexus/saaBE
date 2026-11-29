package com.saa.ejb.rpr.serviceImpl;

import java.time.LocalDate;
import java.time.LocalDateTime;

/**
 * L-5 (28-nov-2026) — una sola fuente de datos personales para la G41 y la G45. Reglas puras ({@code static}, sin base): reciben
 * los valores ya leídos. Campo por campo, la FICHA (ENTD) manda y EXTR solo completa lo que la ficha no tiene; si ninguno lo tiene,
 * el resultado es {@code null} (lo marca la validación C39). Diseño: docs/logica-negocio/rpr/L5-FUENTE-UNICA-G41-G45.md.
 */
public final class DatosPersonalesG {

    /** Fecha mínima aceptada: el SAA guarda 01/01/1800 y 01/01/1900 cuando falta el dato. */
    private static final LocalDate FECHA_MINIMA = LocalDate.of(1901, 1, 1);

    private DatosPersonalesG() {
    }

    /**
     * Tabla 8: M masculino, F femenino. EXTR guarda HOMBRE / MUJER; la ficha (ENTDSEXO, CHECK M/F) guarda una letra.
     * Antes vivía en {@code GeneracionG41ServiceImpl.codigoGenero}: misma lógica (ya aceptaba M y F de una letra).
     */
    public static String codigoGenero(String genero) {
        if (genero == null || genero.isBlank()) return null;
        String g = genero.trim().toUpperCase();
        if (g.startsWith("H") || g.equals("M") || g.startsWith("MASC")) return "M";
        if (g.startsWith("MUJ") || g.equals("F") || g.startsWith("FEM")) return "F";
        return null;
    }

    /** Género: el de la ficha si se entiende; si no, el de EXTR. */
    public static String genero(String sexoFicha, String generoExtr) {
        String g = codigoGenero(sexoFicha);
        return g != null ? g : codigoGenero(generoExtr);
    }

    /**
     * Estado civil (tabla 183/211): el de la ficha si se entiende; si no, el de EXTR. La ficha guarda la FK {@code ESCVCDGO}: se
     * pasa el NOMBRE del catálogo ({@code entidad.getEstadoCivil().getNombre()}).
     */
    public static String estadoCivil(String nombreEstadoCivilFicha, String estadoCivilExtr) {
        String e = GeneracionG41ServiceImpl.codigoEstadoCivil(nombreEstadoCivilFicha);
        return e != null ? e : GeneracionG41ServiceImpl.codigoEstadoCivil(estadoCivilExtr);
    }

    /**
     * Fecha de nacimiento: la de la ficha, parseada, si es válida (&ge; 1901-01-01 y no futura); si no, la de EXTR; si no, null.
     */
    public static LocalDate fechaNacimiento(String fechaFicha, LocalDateTime fechaExtr) {
        LocalDate f = parsearFecha(fechaFicha);
        if (f != null && !f.isBefore(FECHA_MINIMA) && !f.isAfter(LocalDate.now())) {
            return f;
        }
        return fechaExtr != null ? fechaExtr.toLocalDate() : null;
    }

    /** D-152: fecha de ingreso = PRTCFCIF; si falta, la del primer aporte; si no, null. */
    public static LocalDate fechaIngreso(LocalDateTime prtcfcif, LocalDate primerAporte) {
        return prtcfcif != null ? prtcfcif.toLocalDate() : primerAporte;
    }

    /**
     * ENTD.ENTDFCNC es un texto libre: se aceptan yyyy-MM-dd (con o sin hora) y dd/MM/yyyy; si no se entiende, null. ES LA MISMA
     * lógica de {@code ObligatoriosFichaParticipe.parsearFecha} del L-4 (copiada aquí a propósito: son ramas aparte).
     */
    private static LocalDate parsearFecha(String texto) {
        if (texto == null || texto.trim().length() < 8) {
            return null;
        }
        String t = texto.trim();
        try {
            if (t.matches("^\\d{4}-\\d{2}-\\d{2}.*")) {
                return LocalDate.parse(t.substring(0, 10));
            } else if (t.matches("^\\d{1,2}/\\d{1,2}/\\d{4}.*")) {
                String[] x = t.substring(0, t.indexOf(' ') > 0 ? t.indexOf(' ') : t.length()).split("/");
                return LocalDate.of(Integer.parseInt(x[2]), Integer.parseInt(x[1]), Integer.parseInt(x[0]));
            }
            return null;
        } catch (RuntimeException ex) {
            return null;
        }
    }
}
