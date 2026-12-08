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
import com.saa.ejb.crd.service.dto.ResultadoAplicacionPago;
import com.saa.ejb.crd.service.dto.ResultadoReimputacion;
import com.saa.ejb.crd.service.dto.DetalleAplicacionCuota;
import com.saa.model.crd.DetallePrestamo;
import com.saa.model.crd.PagoPrestamo;
import com.saa.model.crd.Prestamo;
import com.saa.rubros.EstadoCuotaPrestamo;
import com.saa.rubros.EstadoPrestamo;

/**
 * Pago retroactivo contra el motor real (MotorPagoPrestamoServiceImpl) con los DAO en memoria: tres cobros, el tercero con
 * fecha anterior al segundo. Datos inventados. Sin framework: sale con 1 si algo falla.
 */
public class PagoRetroactivoPruebas {

    private static int pruebas;
    private static int fallos;

    private static final LocalDateTime D9 = LocalDateTime.of(2026, 1, 9, 10, 0);
    private static final LocalDateTime D10 = LocalDateTime.of(2026, 1, 10, 10, 0);

    private static void verifica(String nombre, boolean ok) {
        pruebas++;
        if (!ok) {
            fallos++;
            System.out.println("FALLA: " + nombre);
        }
    }

    // ------------------------------------------------------------------ prestamo en memoria

    private static final class Mundo {
        final Prestamo prestamo = new Prestamo();
        final List<DetallePrestamo> cuotas = new ArrayList<>();
        final List<PagoPrestamo> pagos = new ArrayList<>();
        final MotorPagoPrestamoServiceImpl motor = new MotorPagoPrestamoServiceImpl();
        final PrelacionCuotasServiceImpl reimputacion = new PrelacionCuotasServiceImpl();
        long secuencia;

        Mundo() throws Exception {
            prestamo.setCodigo(1L);
            prestamo.setIdEstado(Long.valueOf(EstadoPrestamo.VIGENTE));
            for (int i = 1; i <= 40; i++) {
                DetallePrestamo c = new DetallePrestamo();
                c.setCodigo((long) i);
                c.setPrestamo(prestamo);
                c.setNumeroCuota((double) i);
                c.setCapital(300.0);
                c.setInteres(100.0);
                c.setTotal(400.0);
                c.setSaldoInicialCapital(20000.0 - 300.0 * (i - 1));
                c.setFechaVencimiento(LocalDateTime.of(2026, 1, 31, 0, 0).plusMonths(i - 1));
                c.setEstado(Long.valueOf(EstadoCuotaPrestamo.PENDIENTE));
                cuotas.add(c);
            }
            inyectar(motor);
            inyectar(reimputacion);
        }

        /** Cada dependencia es un doble generico: responde lo del prestamo en memoria y el valor vacio en lo demas. */
        private void inyectar(Object bean) throws Exception {
            for (Field f : bean.getClass().getDeclaredFields()) {
                if (java.lang.reflect.Modifier.isStatic(f.getModifiers()) || !f.getType().isInterface()
                        || f.getType().getName().startsWith("java.")) {
                    continue;
                }
                f.setAccessible(true);
                if (f.getType().getSimpleName().equals("MotorPagoPrestamoService")) {
                    f.set(bean, motor);
                } else {
                    f.set(bean, Proxy.newProxyInstance(getClass().getClassLoader(), new Class<?>[] { f.getType() }, dobles()));
                }
            }
        }

        private InvocationHandler dobles() {
            return (proxy, m, args) -> {
                switch (m.getName()) {
                    case "find":
                        if (args[0] instanceof Prestamo) {
                            return prestamo;
                        }
                        return args[0] instanceof DetallePrestamo ? cuota((Long) args[1]) : null;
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
                    case "selectControlPrelacionAlCorte":
                        return new ArrayList<Object[]>();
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

        DetallePrestamo cuota(Long id) {
            return cuotas.get(id.intValue() - 1);
        }

        List<PagoPrestamo> vigentes(Long idCuota) {
            List<PagoPrestamo> r = new ArrayList<>();
            for (PagoPrestamo p : pagos) {
                if ((p.getAnulado() == null || p.getAnulado() == 0L) && (idCuota == null || p.getDetallePrestamo().getCodigo().equals(idCuota))) {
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

        ResultadoAplicacionPago pagar(double valor, LocalDateTime fecha, String tipo) throws Throwable {
            ContextoPago ctx = new ContextoPago();
            ctx.setFechaPago(fecha);
            ctx.setTipoPago(tipo);
            ctx.setUsuario("PRUEBA");
            return motor.aplicarPago(1L, valor, ctx);
        }

        double pagadoEnCuota(int numero) {
            double t = 0;
            for (PagoPrestamo p : vigentes((long) numero)) {
                t += p.getValor();
            }
            return PrelacionCuotas.redondear(t);
        }

        boolean ningunaPagadaDeMas() {
            for (DetallePrestamo c : cuotas) {
                if (pagadoEnCuota(c.getNumeroCuota().intValue()) > 400.01) {
                    return false;
                }
            }
            return true;
        }
    }

    private static String cuotasDe(ResultadoAplicacionPago r) {
        StringBuilder s = new StringBuilder();
        for (DetalleAplicacionCuota d : r.getCuotasAfectadas()) {
            s.append(s.length() > 0 ? " " : "").append(d.getNumeroCuota().intValue()).append(':').append((long) d.getTotalAplicado());
        }
        return s.toString();
    }

    private static Mundo conAyB() throws Throwable {
        Mundo m = new Mundo();
        m.pagar(2200, D9, "PAGO_MANUAL");     // cuotas 1 a 5 y media 6
        m.pagar(4400, D10, "PAGO_MANUAL");    // resto de la 6, 7 a 16 y media 17
        return m;
    }

    public static void main(String[] args) throws Throwable {
        System.clearProperty(PrelacionCuotas.PROPIEDAD_SALDO_SOLO_AL_CORTE);
        java.io.PrintStream salida = System.out;

        // ---- el caso
        Mundo m = conAyB();
        ResultadoAplicacionPago c = m.pagar(2000, D9, "PAGO_MANUAL");
        salida.println("C aplicado en: " + cuotasDe(c));
        verifica("C va al resto de la 17 y a las siguientes", "17:200 18:400 19:400 20:400 21:400 22:200".equals(cuotasDe(c)));
        verifica("ninguna cuota pagada de mas", m.ningunaPagadaDeMas());
        verifica("todo lo recibido queda aplicado", c.getValorAplicado() == 2000.0 && c.getExcedenteNoAplicado() == 0.0);
        double componentes = 0;
        for (DetalleAplicacionCuota d : c.getCuotasAfectadas()) {
            componentes += d.getAplicadoCapital() + d.getAplicadoInteres() + d.getAplicadoMora() + d.getAplicadoDesgravamen()
                + d.getAplicadoSeguro() + d.getAplicadoInteresVencido();
        }
        verifica("los componentes que van al asiento suman lo aplicado", Math.abs(componentes - c.getValorAplicado()) < 0.005);
        verifica("la 17 queda PAGADA y la 22 PARCIAL", m.cuota(17L).getEstado() == EstadoCuotaPrestamo.PAGADA
            && m.cuota(22L).getEstado() == EstadoCuotaPrestamo.PARCIAL);
        verifica("avisa el pago retroactivo", c.getAvisoPagoRetroactivo() != null
            && c.getAvisoPagoRetroactivo().startsWith("Pago con fecha 09-01-2026 anterior al último pago registrado (10-01-2026)"));

        // ---- vuelta atras: con la propiedad vuelve lo de antes (C repite cuotas saldadas)
        System.setProperty(PrelacionCuotas.PROPIEDAD_SALDO_SOLO_AL_CORTE, "si");
        Mundo v = conAyB();
        ResultadoAplicacionPago cv = v.pagar(2000, D9, "PAGO_MANUAL");
        salida.println("C con saldoSoloAlCorte=si: " + cuotasDe(cv));
        verifica("con la propiedad C vuelve a pagar cuotas saldadas", "6:200 7:400 8:400 9:400 10:400 11:200".equals(cuotasDe(cv))
            && !v.ningunaPagadaDeMas() && cv.getAvisoPagoRetroactivo() == null);
        System.clearProperty(PrelacionCuotas.PROPIEDAD_SALDO_SOLO_AL_CORTE);

        // ---- re-imputacion por orden de fecha
        ResultadoReimputacion r = m.reimputacion.reimputarPorOrdenDeFecha(1L, D9.toLocalDate(), "PRUEBA", null);
        salida.println("re-imputacion: " + r.getMensaje());
        verifica("re-imputa", r.isAplicado() && r.getRoturaResidual() == null);
        verifica("ninguna cuota pagada de mas tras re-imputar", m.ningunaPagadaDeMas());
        double ultimaDe9 = 0;
        double primeraDe10 = 99;
        double total = 0;
        for (PagoPrestamo p : m.vigentes(null)) {
            total += p.getValor();
            if (p.getFecha().equals(D9)) {
                ultimaDe9 = Math.max(ultimaDe9, p.getNumeroCuota());
            } else {
                primeraDe10 = Math.min(primeraDe10, p.getNumeroCuota());
            }
        }
        verifica("quedan en orden de fecha", ultimaDe9 <= primeraDe10);
        verifica("el dinero no cambia", Math.abs(total - 8600) < 0.005);

        // ---- regresiones
        Mundo n = conAyB();
        ResultadoAplicacionPago despues = n.pagar(2000, D10.plusDays(1), "PAGO_MANUAL");
        verifica("pago posterior al ultimo: igual que siempre y sin aviso",
            "17:200 18:400 19:400 20:400 21:400 22:200".equals(cuotasDe(despues)) && despues.getAvisoPagoRetroactivo() == null);

        Mundo e = new Mundo();
        e.pagar(400, D9, "PAGO_MANUAL");
        e.pagar(400, D10, "ABONO_CAPITAL");
        verifica("un pago exento posterior no hace retroactivo al siguiente", e.pagar(400, D9, "PAGO_MANUAL").getAvisoPagoRetroactivo() == null);
        for (String exento : new String[] { "ABONO_CAPITAL", "PRECANCELACION", "ACUERDO_CONDONACION" }) {
            Mundo x = conAyB();
            verifica(exento + " no genera aviso", x.pagar(400, D9, exento).getAvisoPagoRetroactivo() == null);
        }

        Mundo petro = new Mundo();
        LocalDateTime finDeMes = LocalDateTime.of(2026, 1, 31, 23, 59, 59);
        petro.pagar(600, finDeMes, "PAGO_NORMAL");
        ResultadoAplicacionPago p2 = petro.pagar(600, finDeMes, "PAGO_NORMAL");
        ResultadoAplicacionPago p3 = petro.pagar(100, finDeMes, "AFECTACION_MANUAL");
        verifica("Petro/Arch varios pagos el mismo dia: igual que siempre", "2:200 3:400".equals(cuotasDe(p2)) && "4:100".equals(cuotasDe(p3))
            && p2.getAvisoPagoRetroactivo() == null && p3.getAvisoPagoRetroactivo() == null);

        salida.println("PagoRetroactivoPruebas: " + pruebas + " verificaciones, " + fallos + " fallos");
        if (fallos > 0) {
            System.exit(1);
        }
    }
}
