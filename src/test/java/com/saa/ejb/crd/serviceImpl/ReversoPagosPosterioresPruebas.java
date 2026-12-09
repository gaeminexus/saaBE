package com.saa.ejb.crd.serviceImpl;

import java.lang.reflect.Field;
import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Method;
import java.lang.reflect.Proxy;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;

import com.saa.ejb.crd.service.ModoCorteCartera;
import com.saa.ejb.crd.service.dto.LineaAsientoCierre;
import com.saa.ejb.crd.service.dto.ProvisionCuotaCalculada;
import com.saa.ejb.crd.service.dto.ReversoPagoPosterior;
import com.saa.ejb.crd.service.dto.SubProcesoCierre;
import com.saa.model.cnt.DetallePlantilla;
import com.saa.model.cnt.PlanCuenta;
import com.saa.model.crd.DetallePrestamo;
import com.saa.model.crd.MovimientoInteresCuota;
import com.saa.model.crd.PagoPrestamo;
import com.saa.model.crd.Prestamo;
import com.saa.model.crd.Producto;
import com.saa.model.crd.TipoPrestamo;
import com.saa.rubros.CrdLineaAsiento;
import com.saa.rubros.SubProcesoCierreCartera;
import com.saa.rubros.TipoMovimientoInteresCuota;

/**
 * E-C (paso 15): el reverso de la provision de los pagos POSTERIORES al corte que ya estaban registrados cuando corre el cierre. Pruebas con ProvisionInteresServiceImpl real y el paso real
 * (armaReversoPagosPosteriores, por reflexion), con servicios falsos en memoria. Sin base ni framework; cifras inventadas.
 * Correr: {@code sh tools/pruebas/correr-pruebas-reversopagosposteriores.sh}.
 */
public class ReversoPagosPosterioresPruebas {

    private static int fallos = 0;
    private static final LocalDate CORTE = LocalDate.of(2026, 11, 30);
    private static final LocalDate PROCESO = LocalDate.of(2026, 12, 1);
    private static final List<MovimientoInteresCuota> LIBRO = new ArrayList<MovimientoInteresCuota>();
    private static List<PagoPrestamo> pagosPosteriores = new ArrayList<PagoPrestamo>();
    /** Saldo de provision que el libro ya tenia antes de esta corrida: idCuota -> {interes, mora}. */
    private static final java.util.Map<Long, double[]> SALDO_BASE = new java.util.HashMap<Long, double[]>();

    private static void verifica(String nombre, boolean condicion) {
        if (!condicion) {
            fallos++;
            System.out.println("  FALLA: " + nombre);
        } else {
            System.out.println("  ok: " + nombre);
        }
    }

    private static boolean casi(double a, double b) {
        return Math.abs(a - b) < 0.0051D;
    }

    private static void inyecta(Object destino, String campo, Object valor) throws Exception {
        Field f = destino.getClass().getDeclaredField(campo);
        f.setAccessible(true);
        f.set(destino, valor);
    }

    private static DetallePlantilla linea(String cuenta) {
        PlanCuenta pc = new PlanCuenta();
        pc.setCodigo(1L);
        pc.setCuentaContable(cuenta);
        pc.setNombre(cuenta);
        DetallePlantilla d = new DetallePlantilla();
        d.setPlanCuenta(pc);
        return d;
    }

    private static Prestamo prestamo() {
        TipoPrestamo tp = new TipoPrestamo();
        tp.setCodigo(2L);
        Producto pd = new Producto();
        pd.setTipoPrestamo(tp);
        Prestamo p = new Prestamo();
        p.setCodigo(77L);
        p.setProducto(pd);
        return p;
    }

    private static PagoPrestamo pago(long id, long idCuota, Prestamo p, double interes, double mora) {
        DetallePrestamo c = new DetallePrestamo();
        c.setCodigo(idCuota);
        PagoPrestamo g = new PagoPrestamo();
        g.setCodigo(id);
        g.setDetallePrestamo(c);
        g.setPrestamo(p);
        g.setInteresPagado(interes);
        g.setInteresVencidoPagado(0.0);
        g.setMoraPagada(mora);
        g.setFecha(LocalDateTime.of(2026, 12, 2, 10, 0));
        g.setFechaRegistro(LocalDateTime.of(2026, 12, 2, 10, 0));
        return g;
    }

    private static ProvisionInteresServiceImpl servicio() throws Exception {
        ProvisionInteresServiceImpl s = new ProvisionInteresServiceImpl();
        inyecta(s, "pagoPrestamoDaoService", Proxy.newProxyInstance(ReversoPagosPosterioresPruebas.class.getClassLoader(),
                new Class<?>[]{ com.saa.ejb.crd.dao.PagoPrestamoDaoService.class }, (p, m, a) -> {
                    if (m.getName().equals("selectPagosPosterioresAlCorte")) {
                        @SuppressWarnings("unchecked")
                        List<Long> ids = (List<Long>) a[0];
                        List<PagoPrestamo> r = new ArrayList<PagoPrestamo>();
                        for (PagoPrestamo g : pagosPosteriores) {
                            if (ids.contains(g.getDetallePrestamo().getCodigo())) {
                                r.add(g);
                            }
                        }
                        return r;
                    }
                    return null;
                }));
        inyecta(s, "movimientoInteresCuotaDaoService", Proxy.newProxyInstance(ReversoPagosPosterioresPruebas.class.getClassLoader(),
                new Class<?>[]{ com.saa.ejb.crd.dao.MovimientoInteresCuotaDaoService.class }, (p, m, a) -> {
                    if (m.getName().equals("save")) {
                        LIBRO.add((MovimientoInteresCuota) a[0]);
                        return a[0];
                    }
                    if (m.getName().equals("selectVigentesPorPagosYTipos")) {
                        @SuppressWarnings("unchecked")
                        List<Long> idsPago = (List<Long>) a[0];
                        @SuppressWarnings("unchecked")
                        List<Long> tipos = (List<Long>) a[1];
                        List<MovimientoInteresCuota> r = new ArrayList<MovimientoInteresCuota>();
                        for (MovimientoInteresCuota mv : LIBRO) {
                            if (mv.getPago() != null && idsPago.contains(mv.getPago().getCodigo()) && tipos.contains(mv.getTipoMovimiento()) && mv.getAnulado() == 0L) {
                                r.add(mv);
                            }
                        }
                        return r;
                    }
                    if (m.getName().equals("selectSaldoProvisionadoPorCuotas")) {
                        @SuppressWarnings("unchecked")
                        List<Long> ids = (List<Long>) a[0];
                        List<Object[]> filas = new ArrayList<Object[]>();
                        for (Long id : ids) {
                            double[] base = SALDO_BASE.getOrDefault(id, new double[2]);
                            double reversoI = 0D, reversoM = 0D;
                            for (MovimientoInteresCuota mv : LIBRO) {
                                if (id.equals(mv.getIdCuota()) && mv.getAnulado() == 0L && mv.getTipoMovimiento() == TipoMovimientoInteresCuota.REVERSO_POR_COBRO) {
                                    if (mv.getComponente() == 1L) reversoI += mv.getValor(); else reversoM += mv.getValor();
                                }
                            }
                            filas.add(new Object[]{ id, 1L, base[0] - reversoI });
                            filas.add(new Object[]{ id, 2L, base[1] - reversoM });
                        }
                        return filas;
                    }
                    return null;
                }));
        return s;
    }

    private static CierreCarteraServiceImpl cierre(ProvisionInteresServiceImpl s) throws Exception {
        CierreCarteraServiceImpl c = new CierreCarteraServiceImpl();
        inyecta(c, "provisionInteresService", s);
        inyecta(c, "plantillaService", Proxy.newProxyInstance(ReversoPagosPosterioresPruebas.class.getClassLoader(),
                new Class<?>[]{ com.saa.ejb.cnt.service.PlantillaService.class }, (p, m, a) -> m.getName().equals("codigoByAlterno") ? Long.valueOf(136L) : null));
        inyecta(c, "detallePlantillaDaoService", Proxy.newProxyInstance(ReversoPagosPosterioresPruebas.class.getClassLoader(),
                new Class<?>[]{ com.saa.ejb.cnt.dao.DetallePlantillaDaoService.class }, (p, m, a) -> {
                    if (m.getName().equals("selectByPlantillaYAuxiliares")) {
                        int papel = (Integer) a[1];
                        return papel == CrdLineaAsiento.PROVISION_INTERESES ? linea("PROVISION") : papel == CrdLineaAsiento.PROVISION_INTERESES_GASTO ? linea("GASTO") : null;
                    }
                    return null;
                }));
        return c;
    }

    private static SubProcesoCierre arma(CierreCarteraServiceImpl c, SubProcesoCierre siete, List<String> advertencias) throws Throwable {
        com.saa.ejb.crd.service.dto.SolicitudCierreCartera sol = new com.saa.ejb.crd.service.dto.SolicitudCierreCartera();
        sol.setIdEmpresa(1L);
        sol.setAnio(2026L);
        sol.setMes(11L);
        Method m = CierreCarteraServiceImpl.class.getDeclaredMethod("armaReversoPagosPosteriores", com.saa.ejb.crd.service.dto.SolicitudCierreCartera.class, LocalDate.class,
                LocalDate.class, SubProcesoCierre.class, List.class);
        m.setAccessible(true);
        try {
            return (SubProcesoCierre) m.invoke(c, sol, CORTE, PROCESO, siete, advertencias);
        } catch (InvocationTargetException e) {
            throw e.getCause();
        }
    }

    private static SubProcesoCierre siete(double interes, double mora) {
        SubProcesoCierre s = new SubProcesoCierre();
        s.setSubProceso(Long.valueOf(SubProcesoCierreCartera.PROVISION_INTERESES));
        List<ProvisionCuotaCalculada> l = new ArrayList<ProvisionCuotaCalculada>();
        l.add(new ProvisionCuotaCalculada(11L, 77L, 2L, interes, mora));
        s.provisionPorCuota(l);
        return s;
    }

    private static double debe(SubProcesoCierre sub, String cuenta) {
        double t = 0D;
        for (LineaAsientoCierre l : sub.getLineas()) {
            if (cuenta.equals(l.getCuenta())) t += l.getDebe() != null ? l.getDebe() : 0D;
        }
        return t;
    }

    private static double haber(SubProcesoCierre sub, String cuenta) {
        double t = 0D;
        for (LineaAsientoCierre l : sub.getLineas()) {
            if (cuenta.equals(l.getCuenta())) t += l.getHaber() != null ? l.getHaber() : 0D;
        }
        return t;
    }

    public static void main(String[] args) throws Throwable {
        System.clearProperty(ModoCorteCartera.PROPIEDAD_REVERSO_PAGOS_POSTERIORES);
        Prestamo prestamo = prestamo();
        ProvisionInteresServiceImpl s = servicio();
        CierreCarteraServiceImpl c = cierre(s);

        System.out.println("1) pago posterior PARCIAL: el reverso es lo pagado (min), no toda la provision de la cuota");
        pagosPosteriores = new ArrayList<PagoPrestamo>();
        pagosPosteriores.add(pago(501L, 11L, prestamo, 40D, 0D));
        List<String> adv = new ArrayList<String>();
        SubProcesoCierre sub = arma(c, siete(100D, 0D), adv);
        verifica("es el subproceso 15, fechado el dia 1 del mes siguiente", sub.getSubProceso() == SubProcesoCierreCartera.REVERSO_PAGOS_POSTERIORES && PROCESO.equals(sub.getFecha()));
        verifica("reversa 40 de los 100 provisionados: D provision / H gasto", casi(debe(sub, "PROVISION"), 40D) && casi(haber(sub, "GASTO"), 40D));
        verifica("la previsualizacion dice cuanto reversa (advertencia con el total)", adv.size() == 1 && adv.get(0).contains("40"));
        verifica("una fila por cuota ligada al primer pago, con interes 40 y mora 0", sub.reversoPagosPosteriores().size() == 1
                && sub.reversoPagosPosteriores().get(0).getIdPago() == 501L && casi(sub.reversoPagosPosteriores().get(0).getInteres(), 40D));

        System.out.println("2) pago mayor que la provision: tope en lo provisionado; interes y mora por separado");
        pagosPosteriores = new ArrayList<PagoPrestamo>();
        pagosPosteriores.add(pago(502L, 11L, prestamo, 150D, 30D));
        SubProcesoCierre dos = arma(c, siete(100D, 20D), new ArrayList<String>());
        verifica("reversa interes 100 (tope) y mora 20 (tope): total 120", casi(debe(dos, "PROVISION"), 120D)
                && casi(dos.reversoPagosPosteriores().get(0).getInteres(), 100D) && casi(dos.reversoPagosPosteriores().get(0).getMora(), 20D));

        System.out.println("3) incluye lo que el libro ya tenia provisionado de corridas anteriores");
        SALDO_BASE.put(11L, new double[]{ 30D, 0D });
        pagosPosteriores = new ArrayList<PagoPrestamo>();
        pagosPosteriores.add(pago(503L, 11L, prestamo, 200D, 0D));
        SubProcesoCierre tres = arma(c, siete(100D, 0D), new ArrayList<String>());
        verifica("provisionado = libro 30 + corrida 100 = 130: reversa 130, no 100", casi(debe(tres, "PROVISION"), 130D));
        SALDO_BASE.clear();

        System.out.println("4) registrar graba el MVIC 2 ligado al pago, a la corrida y al asiento");
        LIBRO.clear();
        pagosPosteriores = new ArrayList<PagoPrestamo>();
        pagosPosteriores.add(pago(504L, 11L, prestamo, 40D, 5D));
        SubProcesoCierre cuatro = arma(c, siete(100D, 20D), new ArrayList<String>());
        s.registrarReversoPagosPosteriores(389L, 9001L, cuatro.getFecha(), "usuario", cuatro.reversoPagosPosteriores());
        boolean ok = LIBRO.size() == 2;
        for (MovimientoInteresCuota mv : LIBRO) {
            ok &= mv.getTipoMovimiento() == TipoMovimientoInteresCuota.REVERSO_POR_COBRO && mv.getPago() != null && mv.getPago().getCodigo() == 504L
                    && mv.getCorrida() != null && mv.getCorrida().getCodigo() == 389L && Long.valueOf(9001L).equals(mv.getAsiento())
                    && "CIERRE_PAGO_POSTERIOR".equals(mv.getOrigen()) && PROCESO.equals(mv.getFechaContable());
        }
        verifica("dos MVIC tipo 2 (interes 40 y mora 5) con pago, corrida, asiento, origen y fecha del dia 1", ok);

        System.out.println("5) idempotencia: con el reverso ya vigente (corrida ejecutada, o pago con su reverso normal) no se reversa otra vez");
        SubProcesoCierre cinco = arma(c, siete(100D, 20D), new ArrayList<String>());
        verifica("segunda pasada sobre el mismo libro: sin reverso (el pago ya reverso lo que pago)", cinco.reversoPagosPosteriores().isEmpty() && Boolean.TRUE.equals(cinco.getOmitido()));
        LIBRO.clear(); // reversar/recierre: anularByCorrida anula los MVIC 2 de la corrida
        SubProcesoCierre seis = arma(c, siete(100D, 20D), new ArrayList<String>());
        verifica("tras anular la corrida el recierre rehace el MISMO reverso (40 + 5)", casi(debe(seis, "PROVISION"), 45D));

        System.out.println("6) un pago registrado DESPUES de la corrida no se toca: ya tuvo su reverso normal");
        LIBRO.clear();
        pagosPosteriores = new ArrayList<PagoPrestamo>();
        PagoPrestamo tarde = pago(505L, 11L, prestamo, 60D, 0D);
        pagosPosteriores.add(tarde);
        // su reverso normal (registro con provision ya existente), ligado al pago, sin corrida
        MovimientoInteresCuota normal = new MovimientoInteresCuota();
        normal.setIdCuota(11L);
        normal.setPago(tarde);
        normal.setTipoMovimiento(TipoMovimientoInteresCuota.REVERSO_POR_COBRO);
        normal.setComponente(1L);
        normal.setValor(60D);
        normal.setAnulado(0L);
        LIBRO.add(normal);
        SubProcesoCierre siete6 = arma(c, siete(100D, 0D), new ArrayList<String>());
        verifica("el pago ya reverso 60 por su camino: el paso no reversa nada", siete6.reversoPagosPosteriores().isEmpty());
        LIBRO.clear();

        System.out.println("7) cuota que esta corrida NO provisiona: no se toca; sin pagos posteriores: omitido");
        pagosPosteriores = new ArrayList<PagoPrestamo>();
        pagosPosteriores.add(pago(506L, 99L, prestamo, 40D, 0D));
        SubProcesoCierre siete7 = arma(c, siete(100D, 0D), new ArrayList<String>());
        verifica("el pago de otra cuota (99) no entra: sin reverso y subproceso omitido", siete7.reversoPagosPosteriores().isEmpty() && Boolean.TRUE.equals(siete7.getOmitido()));

        System.out.println("8) propiedad apagada por defecto");
        verifica("reversoPagosPosterioresActivo es false sin la propiedad", !ModoCorteCartera.reversoPagosPosterioresActivo());
        System.setProperty(ModoCorteCartera.PROPIEDAD_REVERSO_PAGOS_POSTERIORES, "true");
        verifica("true con la propiedad en true", ModoCorteCartera.reversoPagosPosterioresActivo());
        System.clearProperty(ModoCorteCartera.PROPIEDAD_REVERSO_PAGOS_POSTERIORES);

        System.out.println(fallos == 0 ? "TODO OK" : ("FALLARON " + fallos));
        if (fallos > 0) {
            System.exit(1);
        }
    }
}
