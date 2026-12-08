package com.saa.ejb.crd.service;

import java.sql.Timestamp;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

/**
 * La particion de las fechas derivadas (una consulta) tiene que dar EXACTAMENTE lo que daban las dos consultas de antes: los candidatos con fecha dentro del rango (inclusivo)
 * y la cuenta de los de fecha nula. Compara la particion nueva con la regla de antes aplicada fila por fila. Sin framework: sale con 1 si algo falla.
 */
public class ParticionCanceladosPruebas {

    private static int pruebas = 0;
    private static int fallos = 0;

    private static void verifica(String nombre, boolean ok) {
        pruebas++;
        if (!ok) {
            fallos++;
            System.out.println("FALLA: " + nombre);
        }
    }

    private static Object[] fila(long prst, long est, Object fecha, String origen) {
        return new Object[] {Long.valueOf(prst), Long.valueOf(est), fecha, origen};
    }

    private static Timestamp ts(int a, int m, int d) {
        return Timestamp.valueOf(LocalDateTime.of(a, m, d, 0, 0));
    }

    /** La regla de ANTES, fila por fila: BETWEEN :desde AND :hasta en la consulta de candidatos, y fecha IS NULL en la de «sin fecha». */
    private static boolean eraCandidato(Object fecha, LocalDate desde, LocalDate hasta) {
        if (fecha == null) {
            return false;
        }
        LocalDate f = fecha instanceof Timestamp ? ((Timestamp) fecha).toLocalDateTime().toLocalDate() : ((java.sql.Date) fecha).toLocalDate();
        return !f.isBefore(desde) && !f.isAfter(hasta);
    }

    public static void main(String[] args) {
        LocalDate desde = LocalDate.of(2026, 10, 1);
        LocalDate hasta = LocalDate.of(2026, 10, 31);
        List<Object[]> filas = new ArrayList<Object[]>(Arrays.asList(
            fila(1, 3, ts(2026, 10, 1), "EVENTO"),            // borde inferior: entra
            fila(2, 3, ts(2026, 10, 31), "PAGO"),             // borde superior: entra
            fila(3, 4, ts(2026, 9, 30), "EVENTO"),            // un dia antes: no
            fila(4, 4, ts(2026, 11, 1), "EVENTO"),            // un dia despues: no
            fila(5, 5, ts(2026, 10, 15), "SUSTITUCION"),
            fila(6, 13, null, null),                          // sin fecha
            fila(7, 3, java.sql.Date.valueOf("2026-10-20"), "CUOTA"),
            fila(8, 3, null, null),
            fila(9, 5, ts(2026, 10, 10), "CUOTA")));
        ParticionCancelados p = ParticionCancelados.partir(filas, desde, hasta);

        List<Long> nuevos = new ArrayList<Long>();
        for (Object[] f : p.candidatos) {
            nuevos.add((Long) f[0]);
        }
        List<Long> antes = new ArrayList<Long>();
        long sinFechaAntes = 0;
        for (Object[] f : filas) {
            if (eraCandidato(f[2], desde, hasta)) {
                antes.add((Long) f[0]);
            }
            if (f[2] == null) {
                sinFechaAntes++;
            }
        }
        verifica("los candidatos son los mismos que daba la consulta de antes, en el mismo orden", nuevos.equals(antes) && nuevos.equals(Arrays.asList(1L, 2L, 5L, 7L, 9L)));
        verifica("los «sin fecha» son los mismos que contaba la consulta de antes", p.sinFecha == sinFechaAntes && p.sinFecha == 2);
        verifica("una fila de fecha nula no es candidata aunque el rango sea enorme", ParticionCancelados.partir(filas, LocalDate.of(1900, 1, 1), LocalDate.of(2999, 1, 1)).candidatos.size() == 7);
        verifica("las filas siguen siendo las mismas (se conservan el estado y el origen)", p.candidatos.get(0)[3].equals("EVENTO") && ((Long) p.candidatos.get(2)[1]) == 5L);
        verifica("lista vacia: nada", ParticionCancelados.partir(new ArrayList<Object[]>(), desde, hasta).candidatos.isEmpty() && ParticionCancelados.partir(new ArrayList<Object[]>(), desde, hasta).sinFecha == 0);
        verifica("rango de un solo dia", ParticionCancelados.partir(filas, LocalDate.of(2026, 10, 15), LocalDate.of(2026, 10, 15)).candidatos.size() == 1);

        System.out.println(pruebas + " verificaciones, " + fallos + " fallos");
        if (fallos > 0) {
            System.exit(1);
        }
    }
}
