package com.saa.ejb.crd.serviceImpl;

import java.lang.reflect.Field;
import java.lang.reflect.InvocationHandler;
import java.lang.reflect.Proxy;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;

import com.saa.ejb.crd.service.ReglaEstadoPorMora;
import com.saa.model.crd.DeclaracionPlazoVencido;
import com.saa.model.crd.DetallePlazoVencido;
import com.saa.model.crd.DetallePrestamo;
import com.saa.model.crd.PagoPrestamo;
import com.saa.model.crd.Prestamo;
import com.saa.rubros.EstadoCuotaPrestamo;
import com.saa.rubros.EstadoPrestamo;

/**
 * Estado del préstamo según cuotas en mora: la regla y el recorrido del servicio real (regularizar, anular,
 * volver a plazo vencido) con los DAO en memoria. Sin framework; sale con 1 si algo falla.
 */
public class EstadoPorMoraPruebas {

    private static int pruebas = 0;
    private static int fallos = 0;

    private static final Prestamo PRESTAMO = new Prestamo();
    private static final List<DetallePrestamo> CUOTAS = new ArrayList<>();
    private static final List<DetallePlazoVencido> DETALLE = new ArrayList<>();
    private static DeclaracionPlazoVencido declaracion;

    private static void verifica(String nombre, boolean ok) {
        pruebas++;
        if (!ok) {
            fallos++;
            System.out.println("FALLA: " + nombre);
        }
    }

    private static long estado(long actual, long enMora) {
        return ReglaEstadoPorMora.estadoTrasPago(actual, enMora);
    }

    private static void regla() {
        long v = EstadoPrestamo.VIGENTE;
        long m = EstadoPrestamo.EN_MORA;
        long pv = EstadoPrestamo.DE_PLAZO_VENCIDO;
        verifica("8 con 0 -> 2", estado(pv, 0) == v);
        verifica("8 con 1 -> 11", estado(pv, 1) == m);
        verifica("8 con 6 -> 11", estado(pv, 6) == m);
        verifica("8 con 7 se queda", estado(pv, 7) == pv);
        verifica("11 con 0 -> 2", estado(m, 0) == v);
        verifica("11 con 6 se queda", estado(m, 6) == m);
        verifica("11 con 20 no pasa solo a 8", estado(m, 20) == m);
        verifica("2 no lo toca la regla de pago", estado(v, 3) == v);
        verifica("3 cancelado no se toca", estado(EstadoPrestamo.CANCELADO, 0) == EstadoPrestamo.CANCELADO);
        verifica("declarar con 6: no", !ReglaEstadoPorMora.puedeDeclararPlazoVencido(6));
        verifica("declarar con 0: no", !ReglaEstadoPorMora.puedeDeclararPlazoVencido(0));
        verifica("declarar con 7: si", ReglaEstadoPorMora.puedeDeclararPlazoVencido(7));
        verifica("anulacion con declaracion viva vuelve a 8", ReglaEstadoPorMora.estadoTrasAnulacion(v, 0, true) == pv);
        verifica("anulacion: 2 con vencidas -> 11", ReglaEstadoPorMora.estadoTrasAnulacion(v, 2, false) == m);
        verifica("anulacion: 8 sin declaracion se queda", ReglaEstadoPorMora.estadoTrasAnulacion(pv, 0, false) == pv);
        verifica("anulacion: cancelado no se toca",
            ReglaEstadoPorMora.estadoTrasAnulacion(EstadoPrestamo.CANCELADO, 3, true) == EstadoPrestamo.CANCELADO);
        LocalDate hoy = LocalDate.of(2026, 12, 14);
        verifica("seguro: futura impaga si", ReglaEstadoPorMora.restituyeSeguro(hoy.plusDays(1), hoy,
            (long) EstadoCuotaPrestamo.PENDIENTE));
        verifica("seguro: la que vence hoy no", !ReglaEstadoPorMora.restituyeSeguro(hoy, hoy, null));
        verifica("seguro: futura pagada no", !ReglaEstadoPorMora.restituyeSeguro(hoy.plusDays(1), hoy,
            (long) EstadoCuotaPrestamo.PAGADA));
    }

    @SuppressWarnings("unchecked")
    private static <T> T dao(Class<T> tipo, InvocationHandler h) {
        return (T) Proxy.newProxyInstance(tipo.getClassLoader(), new Class<?>[] { tipo }, h);
    }

    private static void inyecta(Object destino, String campo, Object valor) throws Exception {
        Field f = destino.getClass().getDeclaredField(campo);
        f.setAccessible(true);
        f.set(destino, valor);
    }

    private static ProcesoMoraPrestamoServiceImpl servicio() throws Exception {
        ProcesoMoraPrestamoServiceImpl s = new ProcesoMoraPrestamoServiceImpl();
        inyecta(s, "prestamoDaoService", dao(com.saa.ejb.crd.dao.PrestamoDaoService.class,
            (p, m, a) -> m.getName().equals("find") || m.getName().equals("save") ? PRESTAMO : null));
        inyecta(s, "detallePrestamoDaoService", dao(com.saa.ejb.crd.dao.DetallePrestamoDaoService.class, (p, m, a) -> {
            if (m.getName().equals("contarCuotasEnMora")) {
                LocalDateTime corte = (LocalDateTime) a[1];
                return CUOTAS.stream().filter(c -> c.getFechaVencimiento().isBefore(corte))
                    .filter(c -> c.getEstado() != EstadoCuotaPrestamo.PAGADA
                        && c.getEstado() != EstadoCuotaPrestamo.ANULADA).count();
            }
            if (m.getName().equals("find")) {
                return CUOTAS.stream().filter(c -> c.getCodigo().equals(a[1])).findFirst().orElse(null);
            }
            return a != null && a.length > 0 ? a[0] : null;
        }));
        inyecta(s, "declaracionPlazoVencidoDaoService", dao(com.saa.ejb.crd.dao.DeclaracionPlazoVencidoDaoService.class,
            (p, m, a) -> {
                boolean viva = declaracion.getEstado() == 1L || declaracion.getEstado() == 2L;
                if (m.getName().equals("selectVivaByPrestamo")) {
                    return viva ? declaracion : null;
                }
                if (m.getName().equals("selectRegularizadaPor")) {
                    boolean mia = declaracion.getEstado() == 4L && a[1] != null
                        && a[1].equals(declaracion.getIdEventoRegularizacion());
                    return mia ? declaracion : null;
                }
                return declaracion;
            }));
        inyecta(s, "detallePlazoVencidoDaoService", dao(com.saa.ejb.crd.dao.DetallePlazoVencidoDaoService.class,
            (p, m, a) -> m.getName().equals("selectByDeclaracion") ? DETALLE : a[0]));
        inyecta(s, "pagoPrestamoDaoService", dao(com.saa.ejb.crd.dao.PagoPrestamoDaoService.class,
            (p, m, a) -> new ArrayList<PagoPrestamo>()));
        return s;
    }

    /** n cuotas vencidas impagas y 2 futuras sin seguro (anulado al declarar: eran 5 de desgravamen). */
    private static void escenario(int vencidas, long estadoPlvn) {
        CUOTAS.clear();
        DETALLE.clear();
        PRESTAMO.setCodigo(100L);
        PRESTAMO.setIdEstado((long) EstadoPrestamo.DE_PLAZO_VENCIDO);
        declaracion = new DeclaracionPlazoVencido();
        declaracion.setCodigo(7L);
        declaracion.setEstado(estadoPlvn);
        LocalDateTime hoy = LocalDate.now().atStartOfDay();
        for (int i = 1; i <= vencidas; i++) {
            CUOTAS.add(cuota(i, hoy.minusMonths(i), 100.0, 5.0));
        }
        for (int i = 1; i <= 2; i++) {
            DetallePrestamo futura = cuota(50 + i, hoy.plusMonths(i), 95.0, 0.0);
            CUOTAS.add(futura);
            DetallePlazoVencido d = new DetallePlazoVencido();
            d.setIdCuota(futura.getCodigo());
            d.setDesgravamenOriginal(5.0);
            d.setValorSeguroIncendioOriginal(0.0);
            DETALLE.add(d);
        }
    }

    private static DetallePrestamo cuota(long codigo, LocalDateTime vencimiento, double total, double desgravamen) {
        DetallePrestamo c = new DetallePrestamo();
        c.setCodigo(codigo);
        c.setFechaVencimiento(vencimiento);
        c.setEstado((long) EstadoCuotaPrestamo.PENDIENTE);
        c.setTotal(total);
        c.setTotalConSeguro(total);
        c.setDesgravamen(desgravamen);
        c.setValorSeguroIncendio(0.0);
        return c;
    }

    private static DetallePrestamo futura() {
        return CUOTAS.get(CUOTAS.size() - 1);
    }

    private static void recorrido() throws Throwable {
        ProcesoMoraPrestamoServiceImpl s = servicio();

        escenario(8, 1L);
        s.recalcularEstadoPorMora(100L, 900L, null, "prueba");
        verifica("8 con 8 en mora se queda en 8", PRESTAMO.getIdEstado() == EstadoPrestamo.DE_PLAZO_VENCIDO);
        verifica("y la declaracion sigue declarada", declaracion.getEstado() == 1L);

        escenario(3, 2L);
        s.recalcularEstadoPorMora(100L, 901L, null, "prueba");
        verifica("8 con 3 -> 11", PRESTAMO.getIdEstado() == EstadoPrestamo.EN_MORA);
        verifica("declaracion regularizada (4)", declaracion.getEstado() == 4L);
        verifica("guarda evento y estado anterior (liquidada)", declaracion.getIdEventoRegularizacion() == 901L
            && declaracion.getEstadoAntesRegularizacion() == 2L);
        verifica("restituye el seguro futuro", futura().getDesgravamen() == 5.0 && futura().getTotal() == 100.0);
        verifica("la cuota vencida no cambia", CUOTAS.get(0).getTotal() == 100.0);

        verifica("anular OTRO evento no reabre", s.deshacerRegularizacion(100L, 555L, null).isEmpty()
            && declaracion.getEstado() == 4L);
        int anuladas = s.deshacerRegularizacion(100L, 901L, null).size();
        verifica("anular el evento devuelve a 8", PRESTAMO.getIdEstado() == EstadoPrestamo.DE_PLAZO_VENCIDO);
        verifica("vuelve a liquidada", declaracion.getEstado() == 2L && declaracion.getFechaRegularizacion() == null);
        verifica("vuelve a anular el seguro", anuladas == 2 && futura().getDesgravamen() == 0.0
            && futura().getTotal() == 95.0 && DETALLE.get(0).getFechaRestitucion() == null);
        s.ajustarEstadoTrasAnulacion(100L);
        verifica("el ajuste posterior lo deja en 8", PRESTAMO.getIdEstado() == EstadoPrestamo.DE_PLAZO_VENCIDO);

        escenario(0, 1L);
        s.recalcularEstadoPorMora(100L, 902L, null, "prueba");
        verifica("8 al dia -> 2", PRESTAMO.getIdEstado() == EstadoPrestamo.VIGENTE && declaracion.getEstado() == 4L);

        escenario(0, 3L);
        PRESTAMO.setIdEstado((long) EstadoPrestamo.EN_MORA);
        s.recalcularEstadoPorMora(100L, 903L, null, "prueba");
        verifica("11 al dia -> 2", PRESTAMO.getIdEstado() == EstadoPrestamo.VIGENTE);
        verifica("un 11 no toca declaraciones", declaracion.getEstado() == 3L);
    }

    public static void main(String[] args) throws Throwable {
        regla();
        recorrido();
        System.out.println("EstadoPorMoraPruebas: " + pruebas + " comprobaciones, " + fallos + " fallos");
        if (fallos > 0) {
            System.exit(1);
        }
    }
}
