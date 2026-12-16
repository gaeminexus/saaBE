package com.saa.ejb.crd.serviceImpl;

import java.lang.reflect.Field;
import java.lang.reflect.InvocationHandler;
import java.lang.reflect.Proxy;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;

import com.saa.ejb.crd.service.PrelacionCuotas;
import com.saa.ejb.crd.service.ReglaFechaContableCobro;
import com.saa.ejb.crd.service.dto.ContextoPago;
import com.saa.ejb.crd.service.dto.ResultadoAplicacionPago;
import com.saa.model.crd.DetallePrestamo;
import com.saa.model.crd.PagoPrestamo;
import com.saa.model.crd.Prestamo;
import com.saa.rubros.EstadoCuotaPrestamo;
import com.saa.rubros.EstadoPrestamo;

/**
 * Cobro tardío que cancela el préstamo, contra el motor real con los DAO en memoria: la baja de garantía se asienta
 * con la fecha de afectación, y los pagos y el control de C31c siguen con la fecha de pago. Datos inventados. Sin
 * framework: sale con 1 si algo falla.
 */
public class FechaContableCobroPruebas {

    private static int pruebas;
    private static int fallos;

    private static final LocalDateTime PAGO = LocalDateTime.of(2026, 3, 27, 0, 0);
    private static final LocalDate AFECTACION = LocalDate.of(2026, 12, 10);

    private static void verifica(String nombre, boolean ok) {
        pruebas++;
        if (!ok) {
            fallos++;
            System.out.println("FALLA: " + nombre);
        }
    }

    private static final class Mundo {
        final Prestamo prestamo = new Prestamo();
        final List<DetallePrestamo> cuotas = new ArrayList<>();
        final List<PagoPrestamo> pagos = new ArrayList<>();
        final MotorPagoPrestamoServiceImpl motor = new MotorPagoPrestamoServiceImpl();
        /** Argumentos de cada llamada a GarantiaOrdenPrestamoService.sincronizar. */
        final List<Object[]> sincronizaciones = new ArrayList<>();
        long secuencia;

        Mundo() throws Exception {
            prestamo.setCodigo(1L);
            prestamo.setIdEstado(Long.valueOf(EstadoPrestamo.VIGENTE));
            for (int i = 1; i <= 3; i++) {
                DetallePrestamo c = new DetallePrestamo();
                c.setCodigo((long) i);
                c.setPrestamo(prestamo);
                c.setNumeroCuota((double) i);
                c.setCapital(300.0);
                c.setInteres(100.0);
                c.setTotal(400.0);
                c.setSaldoInicialCapital(900.0 - 300.0 * (i - 1));
                c.setFechaVencimiento(LocalDateTime.of(2026, 1, 31, 0, 0).plusMonths(i - 1));
                c.setEstado(Long.valueOf(EstadoCuotaPrestamo.PENDIENTE));
                cuotas.add(c);
            }
            for (Field f : motor.getClass().getDeclaredFields()) {
                if (java.lang.reflect.Modifier.isStatic(f.getModifiers()) || !f.getType().isInterface()
                        || f.getType().getName().startsWith("java.")) {
                    continue;
                }
                f.setAccessible(true);
                f.set(motor, Proxy.newProxyInstance(getClass().getClassLoader(), new Class<?>[] { f.getType() }, dobles()));
            }
        }

        private InvocationHandler dobles() {
            return (proxy, m, args) -> {
                switch (m.getName()) {
                    case "sincronizar":
                        sincronizaciones.add(args.clone());
                        return null;
                    case "find":
                        if (args[0] instanceof Prestamo) {
                            return prestamo;
                        }
                        return args[0] instanceof DetallePrestamo ? cuotas.get(((Long) args[1]).intValue() - 1) : null;
                    case "selectVigentesByIdDetallePrestamo":
                        return vigentes((Long) args[0]);
                    case "selectVigentesByPrestamo":
                        return vigentes(null);
                    case "selectByPrestamo":
                        return new ArrayList<>(cuotas);
                    case "selectCuotasConSaldoPosibleOrdenadas":
                        return conSaldo((LocalDate) args[1], (LocalDateTime) args[2]);
                    case "selectCuotasPendientesByPrestamoOrdenadas":
                        return conSaldo(PrelacionCuotas.desde(), null);
                    case "contarCuotasByPrestamo":
                        return Long.valueOf(cuotas.size());
                    case "contarCuotasPendientesByPrestamo":
                        return Long.valueOf(conSaldo(PrelacionCuotas.desde(), null).size());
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
                if (idCuota == null || p.getDetallePrestamo().getCodigo().equals(idCuota)) {
                    r.add(p);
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

        ResultadoAplicacionPago pagar(double valor, LocalDate afectacion) throws Throwable {
            ContextoPago ctx = new ContextoPago();
            ctx.setFechaPago(PAGO);
            ctx.setFechaAfectacion(afectacion);
            ctx.setTipoPago("PAGO_MANUAL");
            ctx.setUsuario("PRUEBA");
            ctx.setIdEmpresa(1L);
            return motor.aplicarPago(1L, valor, ctx);
        }
    }

    public static void main(String[] args) throws Throwable {
        java.io.PrintStream salida = System.out;
        LocalDate pago = PAGO.toLocalDate();

        // ---- la regla
        verifica("el asiento va con la fecha de afectacion", AFECTACION.equals(ReglaFechaContableCobro.delAsiento(AFECTACION, PAGO)));
        verifica("sin afectacion, el asiento va con la de pago", pago.equals(ReglaFechaContableCobro.delAsiento(null, PAGO)));
        verifica("sin ninguna de las dos, null", ReglaFechaContableCobro.delAsiento(null, (LocalDateTime) null) == null);
        verifica("el control de terminacion va con la de pago", pago.equals(ReglaFechaContableCobro.diaDeControlDeTerminacion(AFECTACION, PAGO)));
        verifica("control sin fecha de pago: la de afectacion", AFECTACION.equals(ReglaFechaContableCobro.diaDeControlDeTerminacion(AFECTACION, null)));

        // ---- cobro tardio que cancela el prestamo
        Mundo m = new Mundo();
        ResultadoAplicacionPago r = m.pagar(1200, AFECTACION);
        verifica("el pago cancela el prestamo", r.isPrestamoCancelado());
        verifica("se pide una sola baja de garantia", m.sincronizaciones.size() == 1);
        if (m.sincronizaciones.size() == 1) {
            Object[] s = m.sincronizaciones.get(0);
            verifica("la baja se asienta el 10-dic (afectacion)", AFECTACION.equals(s[3]));
            verifica("el control cronologico mira desde el 27-mar (pago)", pago.equals(s[4]));
            verifica("el control recibe la fecha de los PGPR", PAGO.equals(s[5]));
        }
        boolean todosConFechaDePago = !m.pagos.isEmpty();
        for (PagoPrestamo p : m.pagos) {
            todosConFechaDePago &= PAGO.equals(p.getFecha());
        }
        verifica("los PGPR quedan con la fecha de pago", todosConFechaDePago);

        // ---- sin fecha de afectacion (no nace de un cobro): igual que siempre
        Mundo n = new Mundo();
        n.pagar(1200, null);
        verifica("sin afectacion: baja y control con la fecha de pago", n.sincronizaciones.size() == 1
            && pago.equals(n.sincronizaciones.get(0)[3]) && pago.equals(n.sincronizaciones.get(0)[4]));

        // ---- cobro tardio que no cancela: no hay baja
        Mundo p = new Mundo();
        ResultadoAplicacionPago parcial = p.pagar(400, AFECTACION);
        verifica("un pago que no cancela no pide baja", !parcial.isPrestamoCancelado() && p.sincronizaciones.isEmpty());

        salida.println("FechaContableCobroPruebas: " + pruebas + " verificaciones, " + fallos + " fallos");
        if (fallos > 0) {
            System.exit(1);
        }
    }
}
