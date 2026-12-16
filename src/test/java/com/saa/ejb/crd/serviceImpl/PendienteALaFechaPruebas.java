package com.saa.ejb.crd.serviceImpl;

import java.lang.reflect.Field;
import java.lang.reflect.InvocationHandler;
import java.lang.reflect.Proxy;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;

import com.saa.ejb.crd.service.PrelacionCuotas;
import com.saa.ejb.crd.service.dto.ContextoPago;
import com.saa.ejb.crd.service.dto.DetalleAplicacionCuota;
import com.saa.ejb.crd.service.dto.PendienteCuotaALaFecha;
import com.saa.ejb.crd.service.dto.PendientePrestamoALaFecha;
import com.saa.model.crd.DetallePrestamo;
import com.saa.model.crd.PagoPrestamo;
import com.saa.model.crd.Prestamo;
import com.saa.rubros.EstadoCuotaPrestamo;
import com.saa.rubros.EstadoPrestamo;

/**
 * Pendiente del prestamo a una fecha de pago. Criterio: lo que devuelve el servicio a la fecha F es, centavo a centavo y
 * por componente, lo que aplican el recalculo de mora del cobro y el motor de pagos REALES con fecha de pago F (sobre un
 * mundo identico), y la consulta no escribe nada. DAO en memoria, datos inventados. Sale con 1 si algo falla.
 */
public class PendienteALaFechaPruebas {

    private static int pruebas;
    private static int fallos;

    private static void verifica(String nombre, boolean ok) {
        pruebas++;
        if (!ok) {
            fallos++;
            System.out.println("FALLA: " + nombre);
        }
    }

    private static boolean igual(double a, double b) {
        return Math.abs(a - b) < 0.0005;
    }

    private static final class Mundo {
        final Prestamo prestamo = new Prestamo();
        final List<DetallePrestamo> cuotas = new ArrayList<>();
        final List<PagoPrestamo> pagos = new ArrayList<>();
        final List<String> escrituras = new ArrayList<>();
        final ProcesoMoraPrestamoServiceImpl mora = new ProcesoMoraPrestamoServiceImpl();
        final MotorPagoPrestamoServiceImpl motor = new MotorPagoPrestamoServiceImpl();
        final PendientePrestamoServiceImpl servicio = new PendientePrestamoServiceImpl();
        long secuencia = 1000;

        Mundo() throws Exception {
            prestamo.setCodigo(2837L);
            prestamo.setIdAsoprep(70887L);
            prestamo.setInteresNominal(9.8);
            prestamo.setIdEstado(Long.valueOf(EstadoPrestamo.VIGENTE));
            inyectar(mora);
            inyectar(motor);
            inyectar(servicio);
        }

        void inyectar(Object destino) throws Exception {
            for (Field f : destino.getClass().getDeclaredFields()) {
                if (java.lang.reflect.Modifier.isStatic(f.getModifiers()) || !f.getType().isInterface()
                        || !f.getType().getName().startsWith("com.saa.")) {
                    continue;
                }
                f.setAccessible(true);
                String tipo = f.getType().getSimpleName();
                if (tipo.equals("ProcesoMoraPrestamoService")) {
                    f.set(destino, mora);
                } else if (tipo.equals("MotorPagoPrestamoService")) {
                    f.set(destino, motor);
                } else {
                    f.set(destino, Proxy.newProxyInstance(getClass().getClassLoader(), new Class<?>[] { f.getType() }, dobles()));
                }
            }
        }

        DetallePrestamo cuota(int numero, LocalDate vence, double capital, double interes, double moraGuardada, int estado) {
            DetallePrestamo c = new DetallePrestamo();
            c.setCodigo((long) numero);
            c.setPrestamo(prestamo);
            c.setNumeroCuota((double) numero);
            c.setCapital(capital);
            c.setInteres(interes);
            c.setDesgravamen(1.25);
            c.setMora(moraGuardada);
            c.setTotal(Math.round((capital + interes + 1.25 + moraGuardada) * 100) / 100.0);
            c.setSaldoInicialCapital(5000.0);
            c.setFechaVencimiento(vence.atStartOfDay());
            c.setEstado(Long.valueOf(estado));
            c.setIdEstado(Long.valueOf(estado));
            cuotas.add(c);
            return c;
        }

        void pago(DetallePrestamo c, LocalDate fecha, double capital, double interes, double desgravamen, double moraPagada) {
            PagoPrestamo p = new PagoPrestamo();
            p.setCodigo(++secuencia);
            p.setDetallePrestamo(c);
            p.setFecha(fecha.atStartOfDay());
            p.setCapitalPagado(capital);
            p.setInteresPagado(interes);
            p.setDesgravamen(desgravamen);
            p.setMoraPagada(moraPagada);
            pagos.add(p);
            c.setMoraPagado(moraPagada);
        }

        private InvocationHandler dobles() {
            return (proxy, m, args) -> {
                String n = m.getName();
                if (n.startsWith("save") || n.startsWith("remove") || n.startsWith("merge") || n.startsWith("flush")) {
                    escrituras.add(n);
                }
                switch (n) {
                    case "find":
                        if (args[0] instanceof Prestamo) {
                            return prestamo.getCodigo().equals(args[1]) ? prestamo : null;
                        }
                        return null;
                    case "selectVigentesByIdDetallePrestamo":
                        return vigentes((Long) args[0]);
                    case "selectVigentesByPrestamo":
                        return new ArrayList<>(pagos);
                    case "selectNoPagadasByPrestamo":
                        return noPagadas();
                    case "selectByPrestamo":
                        return new ArrayList<>(cuotas);
                    case "selectCuotasConSaldoPosibleOrdenadas":
                        return conSaldo((LocalDate) args[1], (LocalDateTime) args[2]);
                    case "selectCuotasPendientesByPrestamoOrdenadas":
                        return conSaldo(PrelacionCuotas.desde(), null);
                    case "contarCuotasByPrestamo":
                        return Long.valueOf(cuotas.size());
                    case "contarCuotasPendientesByPrestamo":
                        return Long.valueOf(noPagadas().size());
                    case "save":
                    case "saveSingle":
                        if (args[0] instanceof PagoPrestamo) {
                            PagoPrestamo p = (PagoPrestamo) args[0];
                            if (p.getCodigo() == null) {
                                p.setCodigo(++secuencia);
                                pagos.add(p);
                            }
                        }
                        return args[0];
                    default:
                        Class<?> r = m.getReturnType();
                        if (r == boolean.class) {
                            return false;
                        }
                        if (r == double.class) {
                            return 0.0;
                        }
                        if (r == int.class) {
                            return 0;
                        }
                        if (r == long.class) {
                            return 0L;
                        }
                        return List.class.isAssignableFrom(r) ? new ArrayList<>() : null;
                }
            };
        }

        List<PagoPrestamo> vigentes(Long idCuota) {
            List<PagoPrestamo> r = new ArrayList<>();
            for (PagoPrestamo p : pagos) {
                if (p.getDetallePrestamo().getCodigo().equals(idCuota)) {
                    r.add(p);
                }
            }
            return r;
        }

        List<DetallePrestamo> noPagadas() {
            List<DetallePrestamo> r = new ArrayList<>();
            for (DetallePrestamo c : cuotas) {
                if (c.getEstado() != EstadoCuotaPrestamo.PAGADA && c.getEstado() != EstadoCuotaPrestamo.CANCELADA_ANTICIPADA) {
                    r.add(c);
                }
            }
            return r;
        }

        private List<DetallePrestamo> conSaldo(LocalDate desde, LocalDateTime corte) {
            List<DetallePrestamo> r = new ArrayList<>();
            for (DetallePrestamo c : cuotas) {
                if (PrelacionCuotas.tieneSaldoPosible(c, PrelacionCuotas.alCorte(vigentes(c.getCodigo()), corte), desde)) {
                    r.add(c);
                }
            }
            return r;
        }

        /** Lo que hace procesarCobro: recalcula la mora a la fecha de pago y aplica con el motor. */
        List<DetalleAplicacionCuota> cobrar(double valor, LocalDate fecha) throws Throwable {
            mora.recalcularMoraALaFechaDePagoDetalle(2837L, fecha);
            ContextoPago ctx = new ContextoPago();
            ctx.setFechaPago(fecha.atStartOfDay());
            ctx.setTipoPago("PAGO_MANUAL");
            ctx.setUsuario("PRUEBA");
            ctx.setIdEmpresa(1L);
            return motor.aplicarPago(2837L, valor, ctx).getCuotasAfectadas();
        }

        String foto() {
            StringBuilder s = new StringBuilder();
            for (DetallePrestamo c : cuotas) {
                s.append(c.getCodigo()).append('|').append(c.getMora()).append('|').append(c.getMoraCalculada()).append('|')
                 .append(c.getDiasMora()).append('|').append(c.getTotal()).append('|').append(c.getTotalConSeguro()).append('|')
                 .append(c.getSaldoMora()).append('|').append(c.getEstado()).append('|').append(c.getIdEstado()).append('\n');
            }
            return s.toString();
        }
    }

    /** Caso 70887: cuota 22 vence el 30/11, le faltan 4,97 de capital y tiene guardada una mora de 0,01. */
    private static Mundo caso70887(LocalDate vence) throws Exception {
        Mundo m = new Mundo();
        DetallePrestamo c = m.cuota(22, vence, 110.0, 20.0, 0.01, EstadoCuotaPrestamo.PARCIAL);
        m.pago(c, vence.minusDays(2), 105.03, 20.0, 1.25, 0.0);
        return m;
    }

    /** Varias situaciones en un prestamo: vencida sin pagos, parcial, parcial con mora pagada y futuras. */
    private static Mundo variado() throws Exception {
        Mundo m = new Mundo();
        m.cuota(1, LocalDate.of(2026, 9, 30), 140.0, 31.0, 0.40, EstadoCuotaPrestamo.EN_MORA);
        DetallePrestamo c2 = m.cuota(2, LocalDate.of(2026, 10, 31), 142.0, 29.0, 2.10, EstadoCuotaPrestamo.PARCIAL);
        m.pago(c2, LocalDate.of(2026, 11, 10), 60.0, 29.0, 1.25, 0.30);
        DetallePrestamo c3 = m.cuota(3, LocalDate.of(2026, 11, 30), 144.0, 27.0, 0.0, EstadoCuotaPrestamo.PARCIAL);
        m.pago(c3, LocalDate.of(2026, 11, 25), 10.0, 27.0, 1.25, 0.0);
        m.cuota(4, LocalDate.of(2026, 12, 31), 146.0, 25.0, 0.0, EstadoCuotaPrestamo.PENDIENTE);
        m.cuota(5, LocalDate.of(2027, 1, 31), 148.0, 23.0, 0.0, EstadoCuotaPrestamo.PENDIENTE);
        return m;
    }

    private static void comparaConElCobro(String caso, Mundo consulta, Mundo cobro, LocalDate fecha) throws Throwable {
        String antes = consulta.foto();
        PendientePrestamoALaFecha p = consulta.servicio.pendienteALaFecha(2837L, fecha);
        verifica(caso + ": la consulta no escribe", consulta.escrituras.isEmpty());
        verifica(caso + ": la consulta no modifica las cuotas leidas", antes.equals(consulta.foto()));

        List<DetalleAplicacionCuota> aplicado = cobro.cobrar(1000000.0, fecha);
        int conSaldo = 0;
        double suma = 0.0;
        for (PendienteCuotaALaFecha c : p.getCuotas()) {
            DetalleAplicacionCuota a = null;
            for (DetalleAplicacionCuota d : aplicado) {
                if (d.getIdCuota().equals(c.getIdDetalle())) {
                    a = d;
                }
            }
            String et = caso + " al " + fecha + ", cuota " + c.getNumeroCuota();
            if (c.getTotal() > 0.0) {
                conSaldo++;
            }
            verifica(et + ": el motor la trata", a != null || c.getTotal() == 0.0);
            if (a != null) {
                verifica(et + ": total " + c.getTotal() + " vs " + a.getTotalAplicado(), igual(c.getTotal(), a.getTotalAplicado()));
                verifica(et + ": mora " + c.getMora() + " vs " + a.getAplicadoMora(), igual(c.getMora(), a.getAplicadoMora()));
                verifica(et + ": capital", igual(c.getCapital(), a.getAplicadoCapital()));
                verifica(et + ": interes", igual(c.getInteres(), a.getAplicadoInteres()));
                verifica(et + ": desgravamen", igual(c.getDesgravamen(), a.getAplicadoDesgravamen()));
            }
            suma += c.getTotal();
        }
        verifica(caso + " al " + fecha + ": hay cuotas que comparar", conSaldo > 0);
        verifica(caso + " al " + fecha + ": totalPendiente es la suma", igual(Math.round(suma * 100) / 100.0, p.getTotalPendiente()));
    }

    public static void main(String[] args) throws Throwable {
        java.io.PrintStream salida = System.out;
        LocalDate venceCaso = LocalDate.of(2026, 11, 30);
        LocalDate dos = LocalDate.of(2026, 12, 2);

        // ---- el caso real
        Mundo m = caso70887(venceCaso);
        PendientePrestamoALaFecha p = m.servicio.pendienteALaFecha(2837L, dos);
        verifica("70887: una cuota", p.getCuotas().size() == 1);
        PendienteCuotaALaFecha c22 = p.getCuotas().get(0);
        verifica("70887: mora recalculada a 2 dias = 0,06 y no la guardada 0,01", igual(c22.getMora(), 0.06));
        verifica("70887: capital pendiente 4,97", igual(c22.getCapital(), 4.97));
        verifica("70887: total 5,03", igual(c22.getTotal(), 5.03));
        verifica("70887: en diciembre es vencido de antes del mes", igual(p.getVencidoAntesDelMes(), 5.03));
        verifica("70887: idAsoprep", Long.valueOf(70887L).equals(p.getIdAsoprep()));
        verifica("70887: fechas en yyyy-MM-dd", "2026-12-02".equals(p.getFecha()) && "2026-11-30".equals(c22.getFechaVencimiento()));
        verifica("70887: pagar los 4,98 que mostraba la pantalla deja 0,05", igual(c22.getTotal() - 4.98, 0.05));
        comparaConElCobro("70887", caso70887(venceCaso), caso70887(venceCaso), dos);

        // ---- con fecha = hoy (y sin fecha) la mora sale recalculada, no la guardada
        LocalDate hoy = LocalDate.now();
        for (LocalDate f : new LocalDate[] { hoy, null }) {
            PendientePrestamoALaFecha h = caso70887(hoy.minusDays(2)).servicio.pendienteALaFecha(2837L, f);
            verifica("fecha " + f + ": mora recalculada", igual(h.getCuotas().get(0).getMora(), 0.06));
            verifica("fecha " + f + ": devuelve hoy", hoy.toString().equals(h.getFecha()) && h.isMoraRecalculada());
        }
        comparaConElCobro("hoy", caso70887(hoy.minusDays(2)), caso70887(hoy.minusDays(2)), hoy);
        comparaConElCobro("futura", caso70887(hoy.minusDays(2)), caso70887(hoy.minusDays(2)), hoy.plusDays(5));

        // ---- varias cuotas, varias fechas (incluye una anterior a pagos ya registrados)
        for (LocalDate f : new LocalDate[] { LocalDate.of(2026, 10, 15), LocalDate.of(2026, 11, 5), dos, LocalDate.of(2026, 12, 10) }) {
            comparaConElCobro("variado", variado(), variado(), f);
        }
        PendientePrestamoALaFecha v = variado().servicio.pendienteALaFecha(2837L, dos);
        double antesDelMes = 0.0;
        double hastaFinDeMes = 0.0;
        for (PendienteCuotaALaFecha c : v.getCuotas()) {
            antesDelMes += c.getNumeroCuota() <= 3 ? c.getTotal() : 0.0;
            hastaFinDeMes += c.getNumeroCuota() <= 4 ? c.getTotal() : 0.0;
        }
        verifica("variado: vencidoAntesDelMes = cuotas 1 a 3", igual(v.getVencidoAntesDelMes(), Math.round(antesDelMes * 100) / 100.0));
        verifica("variado: alDiaHastaFinDeMes = cuotas 1 a 4", igual(v.getAlDiaHastaFinDeMes(), Math.round(hastaFinDeMes * 100) / 100.0));

        // ---- anuladas fuera; prestamo inexistente
        Mundo an = caso70887(venceCaso);
        an.cuota(23, LocalDate.of(2026, 12, 31), 110.0, 20.0, 0.0, EstadoCuotaPrestamo.ANULADA);
        verifica("la anulada no sale", an.servicio.pendienteALaFecha(2837L, dos).getCuotas().size() == 1);
        verifica("prestamo inexistente: null", an.servicio.pendienteALaFecha(999999L, dos) == null);

        // ---- con cada propiedad encendida sigue igual al cobro
        String[][] propiedades = { { "saa.cartera.moraSobreCapitalPendiente", "true" }, { "saa.mora.respetarMoraPagada", "si" },
            { "saa.cartera.moraNoCobradaHasta", "2027-01-01" } };
        for (String[] prop : propiedades) {
            System.setProperty(prop[0], prop[1]);
            try {
                comparaConElCobro(prop[0], caso70887(venceCaso), caso70887(venceCaso), dos);
                comparaConElCobro(prop[0], variado(), variado(), dos);
                if (prop[0].endsWith("moraNoCobradaHasta")) {
                    verifica("C43: la mora no cobrable sale en 0",
                        igual(caso70887(venceCaso).servicio.pendienteALaFecha(2837L, dos).getCuotas().get(0).getMora(), 0.0));
                }
            } finally {
                System.clearProperty(prop[0]);
            }
        }

        salida.println("PendienteALaFechaPruebas: " + pruebas + " verificaciones, " + fallos + " fallos");
        if (fallos > 0) {
            System.exit(1);
        }
    }
}
