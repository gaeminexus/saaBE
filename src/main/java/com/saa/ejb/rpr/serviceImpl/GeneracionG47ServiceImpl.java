package com.saa.ejb.rpr.serviceImpl;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.time.YearMonth;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

import com.saa.ejb.crd.service.PrestamoService;
import com.saa.ejb.rpr.dao.NovacionG47DaoService;
import com.saa.ejb.rpr.service.GeneracionG47Service;
import com.saa.ejb.rpr.util.NovacionEjecutada;
import com.saa.model.crd.Prestamo;
import com.saa.model.rpr.DetalleEjecucionReporte;
import com.saa.model.rpr.NovacionG47;

import jakarta.ejb.EJB;
import jakarta.ejb.Stateless;

/**
 * G47 — novaciones del mes. Un registro por préstamo que es novación ejecutada ({@link NovacionEjecutada}) y cuya fecha cae
 * en el mes de la ejecución (la misma consulta y el mismo rango que la G46): numeroOperacion = idAsoprep del nuevo,
 * numeroOperacionAnterior = idAsoprep del préstamo que sustituye (PRSTPROR), fechaNovacion = fecha del nuevo.
 * Si el anterior no tiene idAsoprep no se inserta el registro: queda en el log y en {@link #ultimasAdvertencias}.
 */
@Stateless
public class GeneracionG47ServiceImpl implements GeneracionG47Service {

    @EJB private PrestamoService       prestamoService;
    @EJB private NovacionG47DaoService cg47DaoService;

    /** Operaciones que no se pudieron reportar en la última ejecución (el anterior sin idAsoprep). Solo informativo. */
    private int ultimasAdvertencias;

    @Override
    public long generar(DetalleEjecucionReporte detalle) throws Throwable {
        System.out.println("Ingresa al metodo generar G47");

        // Mismo rango que la G46: primer día del mes a fin de día real (límite inclusivo).
        long mes  = detalle.getEjecucionReporte().getMes();
        long anio = detalle.getEjecucionReporte().getAnio();
        int ultimoDia = YearMonth.of((int) anio, (int) mes).lengthOfMonth();
        LocalDateTime fechaInicio = LocalDateTime.of((int) anio, (int) mes, 1, 0, 0, 0);
        LocalDateTime fechaFin    = LocalDate.of((int) anio, (int) mes, ultimoDia).atTime(LocalTime.MAX);
        System.out.println("G47 - rango: " + fechaInicio + " a " + fechaFin);

        List<Prestamo> delMes = prestamoService.selectByRangoFechas(fechaInicio, fechaFin);
        List<Prestamo> novaciones = new ArrayList<>();
        for (Prestamo p : delMes) {
            if (NovacionEjecutada.esEjecutada(p)) novaciones.add(p);
        }
        System.out.println("G47 - Prestamos del mes: " + delMes.size() + ", novaciones ejecutadas: " + novaciones.size());

        if (novaciones.isEmpty()) {
            System.out.println("G47 - Sin novaciones. G47 solo con cabecera, OK.");
            return 0L;
        }
        return insertar(novaciones, detalle);
    }

    /** Un registro por novación ejecutada; sin repetir el par (operación, anterior). Devuelve cuántos insertó. */
    long insertar(List<Prestamo> novaciones, DetalleEjecucionReporte detalle) {
        long contador = 0L;
        ultimasAdvertencias = 0;
        Set<String> pares = new HashSet<>();

        for (Prestamo prestamo : novaciones) {
            try {
                if (prestamo.getIdAsoprep() == null) {
                    System.out.println("G47 ADVERTENCIA prestamo codigo " + prestamo.getCodigo() + ": sin idAsoprep, no se reporta");
                    ultimasAdvertencias++;
                    continue;
                }
                Prestamo anterior = buscarAnterior(prestamo.getIdPrestamoOriginal());
                if (anterior == null || anterior.getIdAsoprep() == null) {
                    System.out.println("G47 ADVERTENCIA prestamo codigo " + prestamo.getCodigo()
                        + ": el anterior (codigo " + prestamo.getIdPrestamoOriginal() + ") no existe o no tiene idAsoprep, no se reporta");
                    ultimasAdvertencias++;
                    continue;
                }
                String operacion = String.valueOf(prestamo.getIdAsoprep());
                String anteriorOp = String.valueOf(anterior.getIdAsoprep());
                if (!pares.add(operacion + "|" + anteriorOp)) {
                    System.out.println("G47 - par repetido (" + operacion + ", " + anteriorOp + "), se omite");
                    continue;
                }

                NovacionG47 g47 = new NovacionG47();
                g47.setTipoIdentificacion("C");
                if (prestamo.getEntidad() != null) {
                    g47.setIdentificacion(prestamo.getEntidad().getNumeroIdentificacion());
                }
                g47.setNumeroOperacion(operacion);
                g47.setNumeroOperacionAnterior(anteriorOp);
                if (prestamo.getFecha() != null) {
                    g47.setFechaNovacion(prestamo.getFecha().toLocalDate());
                }
                g47.setDetalleEjecucion(detalle);

                cg47DaoService.save(g47, null);
                System.out.println("G47 INSERT operacion: " + operacion + " anterior: " + anteriorOp);
                contador++;
            } catch (Throwable e) {
                System.out.println("G47 ERROR al insertar prestamo codigo " + prestamo.getCodigo() + ": " + e.getMessage());
                e.printStackTrace();
            }
        }

        System.out.println("G47 generado con " + contador + " registros, " + ultimasAdvertencias + " advertencia(s)");
        return contador;
    }

    private Prestamo buscarAnterior(Long idOriginal) {
        if (idOriginal == null) return null;
        try {
            return prestamoService.selectById(idOriginal);
        } catch (Throwable e) {
            return null;
        }
    }

    int getUltimasAdvertencias() {
        return ultimasAdvertencias;
    }
}
