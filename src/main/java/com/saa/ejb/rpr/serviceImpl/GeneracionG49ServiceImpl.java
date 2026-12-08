package com.saa.ejb.rpr.serviceImpl;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.time.YearMonth;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

import com.saa.ejb.crd.service.CarteraAlCorteService;
import com.saa.ejb.crd.service.DetallePrestamoService;
import com.saa.ejb.crd.service.ModoCorteCartera;
import com.saa.ejb.rpr.dao.CancelacionG49DaoService;
import com.saa.ejb.rpr.dao.SaldoOperacionG48DaoService;
import com.saa.ejb.rpr.service.DetalleEjecucionReporteService;
import com.saa.ejb.rpr.service.EjecucionReporteService;
import com.saa.ejb.rpr.service.GeneracionG49Service;
import com.saa.ejb.rpr.service.HistoricoG48Service;
import com.saa.ejb.rpr.service.SaldoOperacionG48Service;
import com.saa.model.crd.DetallePrestamo;
import com.saa.model.crd.Prestamo;
import com.saa.model.rpr.CancelacionG49;
import com.saa.model.rpr.DetalleEjecucionReporte;
import com.saa.model.rpr.EjecucionReporte;
import com.saa.model.rpr.HistoricoG48;
import com.saa.model.rpr.SaldoOperacionG48;

import jakarta.ejb.EJB;
import jakarta.ejb.Stateless;

@Stateless
public class GeneracionG49ServiceImpl implements GeneracionG49Service {

    @EJB private DetallePrestamoService         detallePrestamoService;
    @EJB private CancelacionG49DaoService       cg49DaoService;
    @EJB private SaldoOperacionG48Service       saldoG48Service;
    @EJB private SaldoOperacionG48DaoService    cg48DaoService;
    @EJB private DetalleEjecucionReporteService ejrdService;
    @EJB private EjecucionReporteService        ejrcService;
    @EJB private HistoricoG48Service            historicoG48Service;
    @EJB private CarteraAlCorteService          carteraAlCorteService;

    @Override
    public long generar(DetalleEjecucionReporte detalle) throws Throwable {
        System.out.println("Ingresa al metodo generar G49");

        long mes  = detalle.getEjecucionReporte().getMes();
        long anio = detalle.getEjecucionReporte().getAnio();
        int ultimoDia = YearMonth.of((int) anio, (int) mes).lengthOfMonth();

        LocalDateTime fechaInicio  = LocalDateTime.of((int) anio, (int) mes, 1, 0, 0, 0);
        // H54 (2026-09-08): fin de día REAL, no 23:59:59. fechaFin llega a
        // DetallePrestamoDaoServiceImpl.selectMaxCuotaPagadaDelMesGlobal y a
        // selectMaxCuotaPagadaCanceladoAnticipadoDelMesGlobal, ambas con
        // "d.fechaVencimiento <= :fechaFin" (límite inclusivo).
        LocalDateTime fechaFin     = LocalDate.of((int) anio, (int) mes, ultimoDia).atTime(LocalTime.MAX);
        LocalDate     fechaCancelacion = LocalDate.of((int) anio, (int) mes, ultimoDia);

        System.out.println("G49 - Rango: " + fechaInicio + " a " + fechaFin);

        long contador = 0L;

        // Set de numeroOperacion ya insertados para evitar duplicados entre grupos
        Set<String> operacionesInsertadas = new HashSet<>();

        // D-034 (29-oct-2026): un mes pasado se genera AL CORTE (C15, ModoCorteCartera). Los
        // grupos 1 y 2 leen el estado de HOY (DTPRESTD / PRSTIDST) y tomaban como "cancelada en el
        // mes" una operación que al corte todavía tenía saldo — y la borraban de la G48 (préstamo
        // 8179, operación 69105, en junio 2025: 1.286,48). Con la misma lectura al corte que usa la
        // G48 (CarteraAlCorteService), una operación con saldo al corte no se canceló en el mes: no
        // entra a la G49 por los grupos 1/2 y, por tanto, no se borra de la G48.
        Set<Long> prestamosConSaldoAlCorte = prestamosConSaldoAlCorte(fechaCancelacion);
        // Cuadre D-207 (25-nov-2026): una operación solo se cancela si estaba en la G48 del mes anterior o se concedió en el mes (la
        // regla que valida la Super). Los grupos 1 y 2 miran el vencimiento de la última cuota, no cuándo se pagó: un préstamo que pagó su
        // última cuota por adelantado (67057: cuota 84 del 31-dic pagada el 30-nov) se cancelaba otra vez en el mes de ese vencimiento.
        // Sin G48 anterior (o en junio 2025, que la toma del histórico) no se filtra.
        Set<String> g48MesAnterior = operacionesG48MesAnterior(mes, anio);

        // D-038: fecha real de cancelación (y forma O si hubo novación) de cada operación con eventos en el mes.
        cancelacionesReales.clear();
        for (Object[] f : cg49DaoService.selectCancelacionReal(fechaCancelacion.withDayOfMonth(1), fechaCancelacion)) {
            if (f[0] != null && f[1] != null) cancelacionesReales.put(f[0].toString().trim(), f);
        }
        System.out.println("G49 - operaciones con evento de cancelacion en el mes: " + cancelacionesReales.size());

        // -------------------------------------------------------
        // GRUPO 1: Cuota con mayor numeroCuota del préstamo
        //          dentro del mes y en estado pagada (4).
        //          Indica que la última cuota fue pagada → cancelación normal.
        // -------------------------------------------------------
        List<DetallePrestamo> grupo1 = detallePrestamoService.selectMaxCuotaPagadaDelMesGlobal(fechaInicio, fechaFin);
        System.out.println("G49 - Grupo 1 (última cuota pagada del mes): " + grupo1.size());

        for (DetallePrestamo cuota : grupo1) {
            try {
                Prestamo prestamo = cuota.getPrestamo();
                if (prestamo == null) continue;
                String numOp = prestamo.getIdAsoprep() != null ? String.valueOf(prestamo.getIdAsoprep()) : null;
                if (numOp == null || operacionesInsertadas.contains(numOp)) continue;
                if (conSaldoAlCorte(prestamo, prestamosConSaldoAlCorte, "grupo 1")) continue;
                if (yaNoEstabaEnLaG48(prestamo, numOp, g48MesAnterior, fechaInicio, fechaFin, "grupo 1")) continue;

                insertarG49(prestamo, numOp, fechaCancelacion, detalle);
                operacionesInsertadas.add(numOp);
                contador++;
            } catch (Throwable e) {
                System.out.println("G49 ERROR grupo1 cuota " + cuota.getCodigo() + ": " + e.getMessage());
            }
        }

        // -------------------------------------------------------
        // GRUPO 2: Préstamos en estadoPrestamo=4 (cancelado anticipado)
        //          cuya máxima cuota pagada esté dentro del mes.
        //          Excluye los que ya están en grupo 1.
        // -------------------------------------------------------
        List<DetallePrestamo> grupo2 = detallePrestamoService
                .selectMaxCuotaPagadaCanceladoAnticipadoDelMesGlobal(fechaInicio, fechaFin);
        System.out.println("G49 - Grupo 2 (cancelado anticipado del mes): " + grupo2.size());

        for (DetallePrestamo cuota : grupo2) {
            try {
                Prestamo prestamo = cuota.getPrestamo();
                if (prestamo == null) continue;
                String numOp = prestamo.getIdAsoprep() != null ? String.valueOf(prestamo.getIdAsoprep()) : null;
                if (numOp == null || operacionesInsertadas.contains(numOp)) continue;
                if (conSaldoAlCorte(prestamo, prestamosConSaldoAlCorte, "grupo 2")) continue;
                if (yaNoEstabaEnLaG48(prestamo, numOp, g48MesAnterior, fechaInicio, fechaFin, "grupo 2")) continue;

                insertarG49(prestamo, numOp, fechaCancelacion, detalle);
                operacionesInsertadas.add(numOp);
                contador++;
            } catch (Throwable e) {
                System.out.println("G49 ERROR grupo2 cuota " + cuota.getCodigo() + ": " + e.getMessage());
            }
        }

        // -------------------------------------------------------
        // GRUPO 3: Operaciones que estaban en G48 del período anterior
        //          pero ya NO están en G48 del período actual.
        // -------------------------------------------------------
        contador += procesarGrupo3(detalle, mes, anio, fechaCancelacion, operacionesInsertadas);

        // -------------------------------------------------------
        // GRUPO 4: el anterior de cada novación de la G47 de esta ejecución se cancela con otra operación (forma O)
        //          en el mismo mes, esté o no en la G48. Los que ya entraron por los grupos 1-3 no se repiten.
        // -------------------------------------------------------
        contador += procesarGrupo4Novaciones(detalle, fechaCancelacion, operacionesInsertadas);

        // -------------------------------------------------------
        // ELIMINAR del G48 actual TODAS las operaciones insertadas en G49
        // (grupos 1, 2 y 3) para que no aparezcan en ambos reportes.
        // -------------------------------------------------------
        DetalleEjecucionReporte ejrdG48Actual = ejrdService.selectByEjecucionYTipo(
            detalle.getEjecucionReporte().getCodigo(), "G48"
        );
        if (ejrdG48Actual != null) {
            int totalBorrados = 0;
            for (String numOp : operacionesInsertadas) {
                try {
                    int borrados = cg48DaoService.deleteByDetalleYOperacion(ejrdG48Actual.getCodigo(), numOp);
                    if (borrados > 0) {
                        totalBorrados += borrados;
                        System.out.println("G49 - Eliminado del G48 operación: " + numOp);
                    }
                } catch (Throwable e) {
                    System.out.println("G49 ERROR al eliminar del G48 operación " + numOp + ": " + e.getMessage());
                }
            }
            System.out.println("G49 - Total operaciones eliminadas del G48: " + totalBorrados);

            // Actualizar cantidadRegistros del EJRD del G48 con COUNT real
            try {
                long countReal = cg48DaoService.countByDetalle(ejrdG48Actual.getCodigo());
                ejrdG48Actual.setCantidadRegistros(countReal);
                ejrdService.saveSingle(ejrdG48Actual);
                System.out.println("G49 - cantidadRegistros G48 actualizado a: " + countReal);
            } catch (Throwable e) {
                System.out.println("G49 ERROR al actualizar cantidadRegistros G48: " + e.getMessage());
            }
        }

        System.out.println("G49 generado con " + contador + " registros");
        return contador;
    }

    /**
     * Grupo 3: operaciones presentes en G48 del período anterior que
     * desaparecieron del G48 del período actual.
     * EXCEPCIÓN: para la ejecución de junio 2025 (mes=6, anio=2025),
     * el período anterior se obtiene desde la tabla HM48 usando NOT EXISTS
     * contra el CG48 de junio 2025.
     */
    private long procesarGrupo3(DetalleEjecucionReporte detalle, long mes, long anio,
            LocalDate fechaCancelacion, Set<String> operacionesInsertadas) {
        long contador = 0L;
        try {
            // --- G48 del período actual ---
            DetalleEjecucionReporte ejrdG48Actual = ejrdService.selectByEjecucionYTipo(
                detalle.getEjecucionReporte().getCodigo(), "G48"
            );
            Set<String> operacionesActuales = new HashSet<>();
            if (ejrdG48Actual != null) {
                List<SaldoOperacionG48> g48Actual = saldoG48Service.selectByDetalle(ejrdG48Actual.getCodigo());
                for (SaldoOperacionG48 r : g48Actual) {
                    if (r.getNumeroOperacion() != null) operacionesActuales.add(r.getNumeroOperacion());
                }
            }
            System.out.println("G49 Grupo 3 - Operaciones en G48 actual: " + operacionesActuales.size());

            // -------------------------------------------------------
            // Caso especial: ejecución de JUNIO 2025
            // Obtener operaciones del período anterior desde HM48
            // usando NOT EXISTS contra CG48 de junio 2025
            // -------------------------------------------------------
            if (mes == 6L && anio == 2025L) {
                System.out.println("G49 Grupo 3 - Caso especial Junio 2025: leyendo desde HM48 con NOT EXISTS en CG48");
                // D-044: solo contra la G48 de ESTA ejecución (antes, cualquier ejecución de junio 2025).
                if (ejrdG48Actual == null) {
                    System.out.println("G49 Grupo 3 - La ejecución no tiene G48; no hay contra qué comparar la HM48.");
                    return 0L;
                }
                List<HistoricoG48> hm48NoEnCg48 = historicoG48Service.selectEnHm48NoEnCg48(ejrdG48Actual.getCodigo());
                System.out.println("G49 Grupo 3 - Registros en HM48 no presentes en CG48 junio 2025: " + hm48NoEnCg48.size());

                for (HistoricoG48 anterior : hm48NoEnCg48) {
                    String numOp = anterior.getNumeroOperacion();
                    if (numOp == null) continue;
                    if (operacionesInsertadas.contains(numOp)) continue; // ya insertado en grupo 1 o 2

                    CancelacionG49 g49 = new CancelacionG49();
                    g49.setTipoIdentificacion(anterior.getTipoIdentificacion() != null
                            ? anterior.getTipoIdentificacion() : "C");
                    g49.setIdentificacion(anterior.getIdentificacion());
                    g49.setNumeroOperacion(numOp);
                    g49.setFechaCancelacion(fechaReal(numOp, fechaCancelacion));
                    g49.setFormaCancelacion(formaReal(numOp));
                    g49.setDetalleEjecucion(detalle);

                    cg49DaoService.save(g49, null);
                    operacionesInsertadas.add(numOp);
                    contador++;
                    System.out.println("G49 Grupo 3 (HM48) INSERT op: " + numOp);
                }

            } else {
                // -------------------------------------------------------
                // Caso normal: leer G48 del período anterior (mes - 1)
                // -------------------------------------------------------
                long mesPrevio  = mes == 1 ? 12 : mes - 1;
                long anioPrevio = mes == 1 ? anio - 1 : anio;

                List<EjecucionReporte> listaPrev = ejrcService.selectByMesAnio(mesPrevio, anioPrevio);
                if (listaPrev == null || listaPrev.isEmpty()) {
                    System.out.println("G49 Grupo 3 - No hay EJRC anterior, sin cancelaciones por salida de G48.");
                    return 0L;
                }

                EjecucionReporte ejrcPrev = listaPrev.get(0);
                DetalleEjecucionReporte ejrdG48Prev = ejrdService.selectByEjecucionYTipo(ejrcPrev.getCodigo(), "G48");
                if (ejrdG48Prev == null) {
                    System.out.println("G49 Grupo 3 - No hay G48 del período anterior.");
                    return 0L;
                }

                List<SaldoOperacionG48> g48Anterior = saldoG48Service.selectByDetalle(ejrdG48Prev.getCodigo());
                System.out.println("G49 Grupo 3 - Operaciones en G48 anterior: " + g48Anterior.size());

                for (SaldoOperacionG48 anterior : g48Anterior) {
                    String numOp = anterior.getNumeroOperacion();
                    if (numOp == null) continue;
                    if (operacionesActuales.contains(numOp)) continue;   // sigue en G48 actual → no cancelado
                    if (operacionesInsertadas.contains(numOp)) continue; // ya insertado en grupo 1 o 2

                    CancelacionG49 g49 = new CancelacionG49();
                    g49.setTipoIdentificacion(anterior.getTipoIdentificacion() != null
                            ? anterior.getTipoIdentificacion() : "C");
                    g49.setIdentificacion(anterior.getIdentificacion());
                    g49.setNumeroOperacion(numOp);
                    g49.setFechaCancelacion(fechaReal(numOp, fechaCancelacion));
                    g49.setFormaCancelacion(formaReal(numOp));
                    g49.setDetalleEjecucion(detalle);

                    cg49DaoService.save(g49, null);
                    operacionesInsertadas.add(numOp);
                    contador++;
                    System.out.println("G49 Grupo 3 INSERT op: " + numOp);
                }
            }

        } catch (Throwable e) {
            System.out.println("G49 ERROR grupo3: " + e.getMessage());
            e.printStackTrace();
        }
        System.out.println("G49 Grupo 3 insertados: " + contador);
        return contador;
    }

    /**
     * Grupo 4: cada operación anterior de la G47 de la misma ejecución tiene que salir en la G49 del mes con forma O y la
     * fecha del nuevo préstamo (la lleva {@code cancelacionesReales}). Sin G47 en la ejecución no hace nada.
     */
    private long procesarGrupo4Novaciones(DetalleEjecucionReporte detalle, LocalDate fechaCancelacion, Set<String> operacionesInsertadas) {
        long contador = 0L;
        try {
            DetalleEjecucionReporte ejrdG47 = ejrdService.selectByEjecucionYTipo(detalle.getEjecucionReporte().getCodigo(), "G47");
            if (ejrdG47 == null) return 0L;
            for (Object[] f : cg49DaoService.selectAnterioresDeNovacion(ejrdG47.getCodigo())) {
                String numOp = f[0] != null ? f[0].toString().trim() : null;
                if (numOp == null || numOp.isEmpty() || operacionesInsertadas.contains(numOp)) continue;
                CancelacionG49 g49 = new CancelacionG49();
                g49.setTipoIdentificacion(f[1] != null ? f[1].toString() : "C");
                g49.setIdentificacion(f[2] != null ? f[2].toString() : null);
                g49.setNumeroOperacion(numOp);
                g49.setFechaCancelacion(fechaReal(numOp, fechaCancelacion));
                g49.setFormaCancelacion("O");
                g49.setDetalleEjecucion(detalle);
                cg49DaoService.save(g49, null);
                operacionesInsertadas.add(numOp);
                contador++;
                System.out.println("G49 Grupo 4 (anterior de novacion G47) INSERT op: " + numOp);
            }
        } catch (Throwable e) {
            System.out.println("G49 ERROR grupo4: " + e.getMessage());
            e.printStackTrace();
        }
        System.out.println("G49 Grupo 4 insertados: " + contador);
        return contador;
    }

    /** Cuadre D-207: operaciones de la G48 del mes anterior (la última ejecución de ese mes); null si no hay o en junio 2025. */
    private Set<String> operacionesG48MesAnterior(long mes, long anio) {
        if (mes == 6L && anio == 2025L) return null;
        try {
            long mesPrevio  = mes == 1 ? 12 : mes - 1;
            long anioPrevio = mes == 1 ? anio - 1 : anio;
            List<EjecucionReporte> listaPrev = ejrcService.selectByMesAnio(mesPrevio, anioPrevio);
            if (listaPrev == null || listaPrev.isEmpty()) return null;
            DetalleEjecucionReporte ejrdG48Prev = ejrdService.selectByEjecucionYTipo(listaPrev.get(0).getCodigo(), "G48");
            if (ejrdG48Prev == null) return null;
            Set<String> ops = new HashSet<>();
            for (SaldoOperacionG48 r : saldoG48Service.selectByDetalle(ejrdG48Prev.getCodigo())) {
                if (r.getNumeroOperacion() != null) ops.add(r.getNumeroOperacion().trim());
            }
            return ops.isEmpty() ? null : ops;
        } catch (Throwable e) {
            e.printStackTrace();
            return null;
        }
    }

    /** Cuadre D-207: true si la operación no estaba en la G48 del mes anterior y no se concedió en el mes (no se cancela otra vez). */
    private boolean yaNoEstabaEnLaG48(Prestamo prestamo, String numOp, Set<String> g48MesAnterior, LocalDateTime inicio, LocalDateTime fin,
            String grupo) {
        if (g48MesAnterior == null || g48MesAnterior.contains(numOp.trim())) return false;
        LocalDateTime concedido = prestamo.getFechaInicio() != null ? prestamo.getFechaInicio() : prestamo.getFecha();
        if (concedido != null && !concedido.isBefore(inicio) && !concedido.isAfter(fin)) return false;
        System.out.println("G49 " + grupo + ": operación " + numOp + " omitida: no estaba en la G48 del mes anterior (ya cancelada)");
        return true;
    }

    /**
     * D-034 — préstamos con saldo al corte, con la misma lectura de la G48 al corte
     * ({@link CarteraAlCorteService#calcularPorPrestamo}). Fuera del modo al corte (el mes que se
     * cierra normalmente) devuelve un conjunto vacío: los grupos 1 y 2 quedan como siempre.
     */
    private Set<Long> prestamosConSaldoAlCorte(LocalDate corte) throws Throwable {
        if (!ModoCorteCartera.esAlCorte(corte, null)) {
            return new HashSet<>();
        }
        boolean inclusivo = ModoCorteCartera.corteInclusivo(null, corte);
        Set<Long> ids = new HashSet<>(carteraAlCorteService.calcularPorPrestamo(corte, inclusivo).keySet());
        System.out.println("G49 - modo AL CORTE " + corte + ": " + ids.size()
            + " prestamos con saldo al corte (no se marcan cancelados ni se borran de la G48)");
        return ids;
    }

    private boolean conSaldoAlCorte(Prestamo prestamo, Set<Long> prestamosConSaldoAlCorte, String grupo) {
        if (prestamo.getCodigo() != null && prestamosConSaldoAlCorte.contains(prestamo.getCodigo())) {
            System.out.println("G49 - " + grupo + ": prestamo " + prestamo.getCodigo()
                + " (op " + prestamo.getIdAsoprep() + ") tiene saldo al corte; no se cancela en el mes");
            return true;
        }
        return false;
    }

    /**
     * D-038: operaciones con evento en el mes → {op, fecha, forma}. Se llena al inicio de cada generar(); el bean
     * es @Stateless y cada llamada lo usa de forma exclusiva.
     */
    private final java.util.Map<String, Object[]> cancelacionesReales = new java.util.HashMap<>();

    /** Fecha real de cancelación (manual §3.5 campo 4); sin evento en el mes, el fin de mes (cumple §5.5). */
    private LocalDate fechaReal(String numOp, LocalDate finDeMes) {
        Object[] f = numOp != null ? cancelacionesReales.get(numOp.trim()) : null;
        if (f == null || f[1] == null) return finDeMes;
        Object o = f[1];
        LocalDate d = o instanceof java.sql.Timestamp ? ((java.sql.Timestamp) o).toLocalDateTime().toLocalDate()
                    : o instanceof java.sql.Date ? ((java.sql.Date) o).toLocalDate()
                    : o instanceof java.time.LocalDateTime ? ((java.time.LocalDateTime) o).toLocalDate()
                    : o instanceof LocalDate ? (LocalDate) o
                    : new java.sql.Date(((java.util.Date) o).getTime()).toLocalDate();
        return d.isAfter(finDeMes) || d.isBefore(finDeMes.withDayOfMonth(1)) ? finDeMes : d;
    }

    /** Forma de cancelación (tabla 39): O = con otra operación (novación en el mes); N = en efectivo. */
    private String formaReal(String numOp) {
        Object[] f = numOp != null ? cancelacionesReales.get(numOp.trim()) : null;
        return f != null && "O".equals(f[2]) ? "O" : "N";
    }

    /** Crea y persiste un registro en CG49. */    private void insertarG49(Prestamo prestamo, String numOp,
            LocalDate fechaCancelacion, DetalleEjecucionReporte detalle) throws Throwable {
        CancelacionG49 g49 = new CancelacionG49();
        g49.setTipoIdentificacion("C");
        if (prestamo.getEntidad() != null) {
            g49.setIdentificacion(prestamo.getEntidad().getNumeroIdentificacion());
        }
        g49.setNumeroOperacion(numOp);
        g49.setFechaCancelacion(fechaReal(numOp, fechaCancelacion));
        g49.setFormaCancelacion(formaReal(numOp));
        g49.setDetalleEjecucion(detalle);
        cg49DaoService.save(g49, null);
        System.out.println("G49 INSERT op: " + numOp
            + " entidad: " + (prestamo.getEntidad() != null ? prestamo.getEntidad().getNumeroIdentificacion() : "?"));
    }
}
