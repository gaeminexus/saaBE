package com.saa.ejb.crd.serviceImpl;

import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.lang.reflect.Proxy;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;

import com.saa.model.crd.DetallePrestamo;
import com.saa.model.crd.PagoPrestamo;

/**
 * D-325: mora sobre el capital pendiente desde la fecha de la propiedad saa.cartera.moraSobreCapitalPendienteDesde.
 * Capital 1.000,00, tasa 9 % anual, base 360 (0,00025 diario), vence 2026-11-30, propiedad 2027-01-01.
 * ProcesoMoraPrestamoServiceImpl real con el DAO de pagos en memoria; datos inventados. Sale con 1 si algo falla.
 */
public class MoraSobreCapitalDesdePruebas {

    private static int pruebas;
    private static int fallos;

    private static final double TASA = 0.09 / 360.0;
    private static final LocalDate VENCE = LocalDate.of(2026, 11, 30);
    private static final String PROP = "saa.cartera.moraSobreCapitalPendienteDesde";
    private static final String PROP_BOOL = "saa.cartera.moraSobreCapitalPendiente";

    private static void igual(String nombre, double esperado, double real) {
        pruebas++;
        if (Math.abs(esperado - real) > 0.0051) {
            fallos++;
            System.out.println("FALLA: " + nombre + " esperado " + esperado + " real " + real);
        }
    }

    private static void verdad(String nombre, boolean ok) {
        pruebas++;
        if (!ok) {
            fallos++;
            System.out.println("FALLA: " + nombre);
        }
    }

    private static final class Mundo {
        final List<PagoPrestamo> pagos = new ArrayList<>();
        final ProcesoMoraPrestamoServiceImpl mora = new ProcesoMoraPrestamoServiceImpl();

        Mundo() throws Exception {
            for (Field f : mora.getClass().getDeclaredFields()) {
                if (java.lang.reflect.Modifier.isStatic(f.getModifiers()) || !f.getType().isInterface()
                        || !f.getType().getName().startsWith("com.saa.")) {
                    continue;
                }
                f.setAccessible(true);
                f.set(mora, Proxy.newProxyInstance(getClass().getClassLoader(), new Class<?>[] { f.getType() },
                    (proxy, m, args) -> m.getName().equals("selectVigentesByIdDetallePrestamo") ? vigentes() : null));
            }
        }

        List<PagoPrestamo> vigentes() {
            List<PagoPrestamo> r = new ArrayList<>();
            for (PagoPrestamo p : pagos) {
                if (p.getAnulado() == null || p.getAnulado() == 0L) {
                    r.add(p);
                }
            }
            return r;
        }

        DetallePrestamo cuota(LocalDate vence, double capital) {
            DetallePrestamo c = new DetallePrestamo();
            c.setCodigo(1L);
            c.setNumeroCuota(1.0);
            c.setCapital(capital);
            c.setFechaVencimiento(vence.atStartOfDay());
            c.setMoraPagado(0.0);
            return c;
        }

        void pago(DetallePrestamo c, LocalDate fecha, double capital, double mora) {
            PagoPrestamo p = new PagoPrestamo();
            p.setCodigo((long) (pagos.size() + 1));
            p.setDetallePrestamo(c);
            p.setFecha(fecha.atStartOfDay());
            p.setCapitalPagado(capital);
            p.setMoraPagada(mora);
            pagos.add(p);
            c.setMoraPagado(nvl(c.getMoraPagado()) + mora);
        }

        double nvl(Double d) {
            return d != null ? d : 0.0;
        }

        /** Mora del proceso diario (moraDeCuota, privado). */
        double procesoDiario(DetallePrestamo c, LocalDate fecha) throws Exception {
            Method m = ProcesoMoraPrestamoServiceImpl.class.getDeclaredMethod("moraDeCuota", DetallePrestamo.class,
                double.class, LocalDate.class, LocalDate.class);
            m.setAccessible(true);
            return (Double) m.invoke(mora, c, TASA, fecha, null);
        }
    }

    public static void main(String[] args) throws Exception {
        LocalDate ene1 = LocalDate.of(2027, 1, 1);
        LocalDate dic10 = LocalDate.of(2026, 12, 10);
        LocalDate dic31 = LocalDate.of(2026, 12, 31);
        LocalDate ene31 = LocalDate.of(2027, 1, 31);
        try {
            System.setProperty(PROP, ene1.toString());

            // a) sin pagos: igual que hoy antes y después del 1-ene (la fórmula por tramos sin pagos es la de capital completo)
            Mundo m = new Mundo();
            DetallePrestamo c = m.cuota(VENCE, 1000.0);
            igual("a) sin pagos al 31-dic", 7.75, m.mora.calcularMoraCuota(c, TASA, dic31));
            igual("a) sin pagos al 31-ene", 15.50, m.mora.calcularMoraCuota(c, TASA, ene31));
            System.clearProperty(PROP);
            igual("a) sin propiedad, igual al 31-ene", 15.50, m.mora.calcularMoraCuota(c, TASA, ene31));
            System.setProperty(PROP, ene1.toString());

            // b) pago de 800 de capital el 10-dic: al 31-dic capital completo (7,75); al 31-ene por tramos (5,10)
            m = new Mundo();
            c = m.cuota(VENCE, 1000.0);
            m.pago(c, dic10, 800.0, 0.0);
            igual("b) 31-dic (antes de la fecha): capital completo", 7.75, m.mora.calcularMoraCuota(c, TASA, dic31));
            igual("b) 31-ene: tramos", 5.10, m.mora.calcularMoraCuota(c, TASA, ene31));

            // c) pago con fecha <= vencimiento: solo cuenta lo pendiente
            m = new Mundo();
            c = m.cuota(VENCE, 1000.0);
            m.pago(c, LocalDate.of(2026, 11, 20), 300.0, 0.0);
            igual("c) pago antes del vencimiento: 700 pendiente", 700 * TASA * 62, m.mora.calcularMoraCuota(c, TASA, ene31));

            // d) capital pagado completo: la mora no crece
            m = new Mundo();
            c = m.cuota(VENCE, 1000.0);
            m.pago(c, dic10, 1000.0, 0.0);
            double enMitad = m.mora.calcularMoraCuota(c, TASA, LocalDate.of(2027, 1, 15));
            igual("d) capital completo: se detiene en lo corrido al pago", 2.50, enMitad);
            igual("d) no crece", enMitad, m.mora.calcularMoraCuota(c, TASA, ene31));

            // e) mora cobrada se conserva y solo se suma lo nuevo sobre lo pendiente
            m = new Mundo();
            c = m.cuota(VENCE, 1000.0);
            m.pago(c, dic10, 800.0, 2.50);
            igual("e) cobrada 2,50 + nuevo 2,60", 5.10, m.procesoDiario(c, ene31));

            // f) mora cobrada + segundo pago: no se vuelve a cobrar
            m = new Mundo();
            c = m.cuota(VENCE, 1000.0);
            m.pago(c, dic10, 800.0, 2.50);
            m.pago(c, LocalDate.of(2026, 12, 20), 100.0, 0.0);
            igual("f) cobrada una sola vez: 2,50 + 0,50 + 1,05", 4.05, m.procesoDiario(c, ene31));

            // g) pago antes del vencimiento por todo el capital: mora 0,00
            m = new Mundo();
            c = m.cuota(VENCE, 1000.0);
            m.pago(c, LocalDate.of(2026, 11, 20), 1000.0, 0.0);
            igual("g) pagada antes de vencer: 0,00", 0.0, m.mora.calcularMoraCuota(c, TASA, ene31));

            // i) MEZCLA DE REGÍMENES: vence 30-sep; pago 1-oct de 400 de capital; mora cobrada el 15-oct (tramos: 2,35);
            // cálculo al 15-ene-2027 = cobrada + tramos(15-ene) - tramos(15-oct). Con la mezcla (f(inicio) a capital completo,
            // 3,75) daría 14,75.
            m = new Mundo();
            c = m.cuota(LocalDate.of(2026, 9, 30), 1000.0);
            m.pago(c, LocalDate.of(2026, 10, 1), 400.0, 0.0);
            m.pago(c, LocalDate.of(2026, 10, 15), 0.0, 2.35);
            double mezcla = m.procesoDiario(c, LocalDate.of(2027, 1, 15));
            igual("i) sin mezcla de regímenes: 2,35 + 16,15 - 2,35", 16.15, mezcla);
            verdad("i) no es el valor de la mezcla (14,75)", Math.abs(mezcla - 14.75) > 0.01);

            // Precedencia: con la propiedad con fecha, la booleana vieja no aplica tramos a cortes anteriores
            System.setProperty(PROP_BOOL, "true");
            m = new Mundo();
            c = m.cuota(VENCE, 1000.0);
            m.pago(c, dic10, 800.0, 0.0);
            igual("p) booleana encendida + fecha: corte anterior = capital completo", 7.75, m.mora.calcularMoraCuota(c, TASA, dic31));
            igual("p) booleana encendida + fecha: corte posterior = tramos", 5.10, m.mora.calcularMoraCuota(c, TASA, ene31));
            System.clearProperty(PROP);
            igual("p) booleana sola (sin fecha): como antes, tramos siempre", 3.55, m.mora.calcularMoraCuota(c, TASA, dic31));
            System.clearProperty(PROP_BOOL);
            igual("p) sin ninguna propiedad: capital completo", 7.75, m.mora.calcularMoraCuota(c, TASA, dic31));
        } finally {
            System.clearProperty(PROP);
            System.clearProperty(PROP_BOOL);
        }
        System.out.println("MoraSobreCapitalDesdePruebas: " + pruebas + " comprobaciones, " + fallos + " fallos");
        if (fallos > 0) {
            System.exit(1);
        }
    }
}
