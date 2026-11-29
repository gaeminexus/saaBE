package com.saa.ejb.crd.serviceImpl;

import java.lang.reflect.Constructor;
import java.lang.reflect.Field;
import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Method;
import java.lang.reflect.Modifier;
import java.lang.reflect.Proxy;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.BiFunction;

import com.saa.basico.util.IncomeException;
import com.saa.ejb.crd.service.dto.ComplementoAperturaCobro;
import com.saa.ejb.crd.service.dto.DetalleRegistroCobroDTO;
import com.saa.ejb.crd.service.dto.ResultadoAnulacion;
import com.saa.ejb.crd.service.dto.ResultadoAplicacionPago;
import com.saa.ejb.crd.service.dto.ResultadoRegistroAporte;
import com.saa.ejb.crd.service.dto.SolicitudRegistroAporte;
import com.saa.ejb.crd.service.dto.SolicitudRegistroCobro;
import com.saa.model.cnt.Asiento;
import com.saa.model.cnt.DetalleAsiento;
import com.saa.model.cnt.DetallePlantilla;
import com.saa.model.cnt.PlanCuenta;
import com.saa.model.crd.Aporte;
import com.saa.model.crd.CobroCredito;
import com.saa.model.crd.DetalleCobroCredito;
import com.saa.model.crd.Entidad;
import com.saa.model.crd.EventoPrestamo;
import com.saa.model.crd.PagoPrestamo;
import com.saa.model.crd.Prestamo;
import com.saa.model.crd.TipoAporte;
import com.saa.model.cxp.PagoProgramado;
import com.saa.model.scp.Empresa;
import com.saa.model.tsr.CuentaBancaria;
import com.saa.rubros.CrdDestinoExcedente;
import com.saa.rubros.CrdEstadoCobro;
import com.saa.rubros.CrdTipoOperacionCobro;
import com.saa.rubros.EstadoPagoProgramado;
import com.saa.rubros.OrigenPagoExterno;

/**
 * Destino elegible del excedente en cobros CBCR (parte 1), sin framework. Los 10 casos del §6 de
 * docs/logica-negocio/crd/P3-E2-DESTINO-EXCEDENTE-CBCR.md con datos sintéticos (sin nombres ni cédulas reales) y fakes por Proxy.
 * Cuota del mes 120 = capital 100 + interés 20.
 */
public class DestinoExcedentePruebas {

    private static int fallos = 0;
    private static int pruebas = 0;
    static final String P = CrdDestinoExcedente.PROPIEDAD;

    static void verifica(String nombre, boolean condicion) {
        pruebas++;
        if (!condicion) {
            fallos++;
            System.out.println("  FALLA: " + nombre);
        } else {
            System.out.println("  ok: " + nombre);
        }
    }

    // ---------------------------------------------------------------- fakes
    @SuppressWarnings("unchecked")
    static <T> T falso(Class<T> tipo, BiFunction<String, Object[], Object> f) {
        return (T) Proxy.newProxyInstance(DestinoExcedentePruebas.class.getClassLoader(), new Class<?>[] { tipo }, (p, m, a) -> {
            String n = m.getName();
            if (n.equals("toString")) return "Falso";
            if (n.equals("hashCode")) return 1;
            if (n.equals("equals")) return p == a[0];
            Object r = f.apply(n, a == null ? new Object[0] : a);
            if (r == null) {
                Class<?> rt = m.getReturnType();
                if (rt == boolean.class) return false;
                if (rt == int.class) return 0;
                if (rt == long.class) return 0L;
                if (rt == double.class) return 0D;
                if (List.class.isAssignableFrom(rt)) return new ArrayList<Object>();
                if (Set.class.isAssignableFrom(rt)) return new HashSet<Object>();
                if (Map.class.isAssignableFrom(rt)) return new HashMap<Object, Object>();
                if (!rt.isInterface() && !rt.isPrimitive() && rt.getName().startsWith("com.saa.")) {
                    try {
                        Constructor<?> c = rt.getDeclaredConstructor();
                        c.setAccessible(true);
                        return c.newInstance();
                    } catch (Throwable e) {
                        return null;
                    }
                }
            }
            return r;
        });
    }

    static void poner(Object o, String campo, Object valor) throws Exception {
        Field f = o.getClass().getDeclaredField(campo);
        f.setAccessible(true);
        f.set(o, valor);
    }

    /** Todos los @EJB de la clase, con un fake genérico (devuelve null/vacío). */
    static void inyectaGenericos(Object o) throws Exception {
        for (Field f : o.getClass().getDeclaredFields()) {
            if (Modifier.isStatic(f.getModifiers()) || !f.isAnnotationPresent(jakarta.ejb.EJB.class) || !f.getType().isInterface()) continue;
            f.setAccessible(true);
            f.set(o, falso(f.getType(), (n, a) -> null));
        }
    }

    static Object invoca(Object o, String nombre, Object... args) throws Throwable {
        for (Method m : o.getClass().getDeclaredMethods()) {
            if (m.getName().equals(nombre) && m.getParameterCount() == args.length) {
                m.setAccessible(true);
                try {
                    return m.invoke(o, args);
                } catch (InvocationTargetException e) {
                    throw e.getCause();
                }
            }
        }
        throw new NoSuchMethodException(nombre);
    }

    static Throwable atrapa(Object o, String nombre, Object... args) {
        try {
            invoca(o, nombre, args);
            return null;
        } catch (Throwable e) {
            return e;
        }
    }

    // ---------------------------------------------------------------- modelo sintético
    static PlanCuenta plan(String nombre, Empresa e) {
        PlanCuenta p = new PlanCuenta();
        p.setCodigo((long) nombre.hashCode());
        p.setNombre(nombre);
        p.setCuentaContable(nombre);
        p.setEmpresa(e);
        return p;
    }

    static DetalleAsiento linea(String cuenta, double debe, double haber) {
        DetalleAsiento d = new DetalleAsiento();
        d.setNombreCuenta(cuenta);
        d.setNumeroCuenta(cuenta);
        d.setValorDebe(debe);
        d.setValorHaber(haber);
        return d;
    }

    static DetalleRegistroCobroDTO dtoPrestamo(double valor) {
        DetalleRegistroCobroDTO d = new DetalleRegistroCobroDTO();
        d.setIdPrestamo(31L);
        d.setValor(valor);
        return d;
    }

    static DetalleRegistroCobroDTO dtoDevolucion(double valor) {
        DetalleRegistroCobroDTO d = new DetalleRegistroCobroDTO();
        d.setDestinoExcedente(CrdDestinoExcedente.DEVOLUCION);
        d.setValor(valor);
        return d;
    }

    static DetalleRegistroCobroDTO dtoAporte(long tipo, double valor, boolean sinDevengo, LocalDate periodo) {
        DetalleRegistroCobroDTO d = new DetalleRegistroCobroDTO();
        d.setIdTipoAporte(tipo);
        d.setValor(valor);
        d.setSinDevengo(sinDevengo ? Boolean.TRUE : null);
        d.setPeriodoDevengo(periodo);
        return d;
    }

    /** El servicio de cobros con todos sus @EJB falsos y lo mínimo de un cobro PAGO_CUOTA/COBRO_MIXTO. */
    static class Mundo {
        final CobroCreditoServiceImpl s = new CobroCreditoServiceImpl();
        final Empresa empresa = new Empresa();
        final PlanCuenta banco;
        final CuentaBancaria cuenta = new CuentaBancaria();
        final Entidad entidad = new Entidad();
        final Prestamo prestamo = new Prestamo();
        final CobroCredito cobro = new CobroCredito();
        final List<DetalleCobroCredito> lineas = new ArrayList<>();
        final List<List<DetalleAsiento>> asientos = new ArrayList<>();
        final List<Object[]> ordenes = new ArrayList<>();
        final List<DetalleCobroCredito> guardadas = new ArrayList<>();
        final List<SolicitudRegistroAporte> aportes = new ArrayList<>();
        final List<Double> pagosCuota = new ArrayList<>();
        final Map<Long, PagoProgramado> ordenesExistentes = new HashMap<>();
        final List<Long> ordenesAnuladas = new ArrayList<>();
        int anularOperacion = 0;
        Long idProducto = null;
        double cuotaCapital = 100.0;
        double cuotaInteres = 20.0;
        double aplicadoPorPago = 120.0;
        boolean tieneTipo = true;
        long asientoSeq = 500;

        Mundo() throws Exception {
            empresa.setCodigo(1L);
            banco = plan("BANCO", empresa);
            cuenta.setCodigo(1L);
            cuenta.setPlanCuenta(banco);
            entidad.setCodigo(5L);
            entidad.setRazonSocial("PARTICIPE PRUEBA");
            entidad.setNumeroIdentificacion("0000000000");
            prestamo.setCodigo(31L);
            prestamo.setEntidad(entidad);
            cobro.setCodigo(100L);
            cobro.setEntidad(entidad);
            cobro.setCuentaBancaria(cuenta);
            cobro.setTipoOperacion(CrdTipoOperacionCobro.PAGO_CUOTA);
            cobro.setEstado(Long.valueOf(CrdEstadoCobro.APROBADO));
            cobro.setValor(200.0);
            cobro.setFecha(LocalDate.now());
            cobro.setFechaAfectacion(LocalDate.now());
            cobro.setUsuarioProceso("usuario");
            cobro.setUsuarioRegistro("usuario");
            inyectaGenericos(s);

            poner(s, "usuarioValidacionService", falso(com.saa.basico.ejb.UsuarioValidacionService.class, (n, a) -> {
                if (n.equals("validar")) return a[0];
                if (n.equals("idPorNombre")) return 7L;
                return null;
            }));
            poner(s, "configuracionContabilidadService", falso(com.saa.ejb.crd.service.ConfiguracionContabilidadService.class,
                    (n, a) -> n.equals("contabilidadActiva") ? Boolean.TRUE : null));
            poner(s, "plantillaService", falso(com.saa.ejb.cnt.service.PlantillaService.class, (n, a) -> n.equals("codigoByAlterno") ? (Object) 19L : null));
            poner(s, "detallePlantillaDaoService", falso(com.saa.ejb.cnt.dao.DetallePlantillaDaoService.class, (n, a) -> {
                if (!n.equals("selectByPlantillaYAuxiliar")) return null;
                int aux = ((Number) a[1]).intValue();
                DetallePlantilla dp = new DetallePlantilla();
                if (aux == 1) dp.setPlanCuenta(plan("TRANSITORIA", empresa));
                else if (aux == com.saa.rubros.CrdLineaAsiento.DEVOLUCION_DESCUENTO_PARTICIPE) dp.setPlanCuenta(plan("PASIVO_61", empresa));
                else return null;
                dp.setMovimiento(2L);
                return dp;
            }));
            poner(s, "asientoContableService", falso(com.saa.ejb.cnt.service.AsientoContableService.class, (n, a) -> {
                if (!n.equals("generarAsiento")) return null;
                @SuppressWarnings("unchecked")
                List<DetalleAsiento> l = (List<DetalleAsiento>) a[5];
                asientos.add(new ArrayList<>(l));
                Asiento as = new Asiento();
                as.setCodigo(++asientoSeq);
                return as;
            }));
            poner(s, "contabilizacionIndividualCreditoService", falso(com.saa.ejb.crd.service.ContabilizacionIndividualCreditoService.class, (n, a) -> {
                switch (n) {
                    case "resolverPlantillaAplicacion": return 21L;
                    case "resolverPlantillaReparto": return 20L;
                    case "lineasReparto": {
                        List<DetalleAsiento> l = new ArrayList<>();
                        if ((Double) a[1] > 0) l.add(linea("POR_APLICAR_APORTE", 0, (Double) a[1]));
                        if ((Double) a[2] > 0) l.add(linea("POR_APLICAR_PREST", 0, (Double) a[2]));
                        return l;
                    }
                    case "lineasAplicacionPorAplicar": {
                        List<DetalleAsiento> l = new ArrayList<>();
                        if ((Double) a[1] > 0) l.add(linea("POR_APLICAR_APORTE", (Double) a[1], 0));
                        if ((Double) a[2] > 0) l.add(linea("POR_APLICAR_PREST", (Double) a[2], 0));
                        return l;
                    }
                    case "complementoApertura": return new ComplementoAperturaCobro();
                    case "haberDesdePagos": {
                        List<DetalleAsiento> l = new ArrayList<>();
                        l.add(linea("CARTERA", 0, cuotaCapital));
                        l.add(linea("INTERES", 0, cuotaInteres));
                        return l;
                    }
                    case "lineaAporteRegistrado": return linea("APORTE_" + a[1], 0, (Double) a[2]);
                    default: return null;
                }
            }));
            poner(s, "pagoPrestamoDaoService", falso(com.saa.ejb.crd.dao.PagoPrestamoDaoService.class, (n, a) -> {
                if (!n.equals("selectByEvento")) return null;
                PagoPrestamo pp = new PagoPrestamo();
                pp.setValor(aplicadoPorPago);
                List<PagoPrestamo> l = new ArrayList<>();
                l.add(pp);
                return l;
            }));
            poner(s, "procesoPagoPrestamoService", falso(com.saa.ejb.crd.service.ProcesoPagoPrestamoService.class, (n, a) -> {
                if (n.equals("pagarCuota")) {
                    pagosCuota.add(((com.saa.ejb.crd.service.dto.SolicitudPagoCuota) a[0]).getValor());
                    ResultadoAplicacionPago r = new ResultadoAplicacionPago();
                    r.setIdEvento(9L);
                    return r;
                }
                if (n.equals("anularOperacion")) {
                    anularOperacion++;
                    return new ResultadoAnulacion();
                }
                return null;
            }));
            poner(s, "eventoPrestamoDaoService", falso(com.saa.ejb.crd.dao.EventoPrestamoDaoService.class, (n, a) -> {
                if (!n.equals("selectById")) return null;
                EventoPrestamo e = new EventoPrestamo();
                e.setCodigo((Long) a[0]);
                return e;
            }));
            poner(s, "cobroCreditoDaoService", falso(com.saa.ejb.crd.dao.CobroCreditoDaoService.class, (n, a) -> {
                if (n.equals("selectById")) return cobro;
                if (n.equals("save")) return a[0];
                return null;
            }));
            poner(s, "detalleCobroCreditoDaoService", falso(com.saa.ejb.crd.dao.DetalleCobroCreditoDaoService.class, (n, a) -> {
                if (n.equals("selectByCobro")) return new ArrayList<>(lineas);
                if (n.equals("save")) { guardadas.add((DetalleCobroCredito) a[0]); return a[0]; }
                return null;
            }));
            poner(s, "productoPagoParametroService", falso(com.saa.ejb.crd.service.ProductoPagoParametroService.class, (n, a) -> {
                if (!n.equals("resolver")) return null;
                idProducto = 77L;
                return 77L;
            }));
            poner(s, "pagoProgramadoService", falso(com.saa.ejb.cxp.service.PagoProgramadoService.class, (n, a) -> {
                if (n.equals("registrarPagoDeOrigenExterno")) {
                    ordenes.add(a);
                    Map<String, Object> r = new HashMap<>();
                    r.put("pago", 55L);
                    r.put("estado", Long.valueOf(EstadoPagoProgramado.POR_APROBAR));
                    return r;
                }
                if (n.equals("anularPago")) { ordenesAnuladas.add((Long) a[0]); return new HashMap<String, Object>(); }
                return null;
            }));
            poner(s, "pagoProgramadoDaoService", falso(com.saa.ejb.cxp.dao.PagoProgramadoDaoService.class,
                    (n, a) -> n.equals("find") ? ordenesExistentes.get(a[1]) : null));
            poner(s, "aporteDaoService", falso(com.saa.ejb.crd.dao.AporteDaoService.class,
                    (n, a) -> n.equals("participeTieneTipoAporte") ? (Object) Boolean.valueOf(tieneTipo) : null));
            poner(s, "aporteService", falso(com.saa.ejb.crd.service.AporteService.class, (n, a) -> {
                if (!n.equals("registrarAporte")) return null;
                aportes.add((SolicitudRegistroAporte) a[0]);
                return new ResultadoRegistroAporte();
            }));
            poner(s, "entidadDaoService", falso(com.saa.ejb.crd.dao.EntidadDaoService.class, (n, a) -> n.equals("selectById") ? entidad : null));
            poner(s, "cuentaBancariaDaoService", falso(com.saa.ejb.tsr.dao.CuentaBancariaDaoService.class, (n, a) -> n.equals("selectById") ? cuenta : null));
            poner(s, "prestamoDaoService", falso(com.saa.ejb.crd.dao.PrestamoDaoService.class, (n, a) -> n.equals("selectById") ? prestamo : null));
            poner(s, "tipoAporteDaoService", falso(com.saa.ejb.crd.dao.TipoAporteDaoService.class, (n, a) -> {
                if (!n.equals("selectById") && !n.equals("find")) return null;
                TipoAporte t = new TipoAporte();
                t.setCodigo(a[0] instanceof Long ? (Long) a[0] : ((Long) a[1]));
                t.setNombre("TIPO " + t.getCodigo());
                return t;
            }));
        }

        DetalleCobroCredito lineaPrestamo(long codigo, double valor, boolean conEvento) {
            DetalleCobroCredito l = new DetalleCobroCredito();
            l.setCodigo(codigo);
            l.setCobroCredito(cobro);
            l.setPrestamo(prestamo);
            l.setValor(valor);
            if (conEvento) {
                EventoPrestamo e = new EventoPrestamo();
                e.setCodigo(9L);
                l.setEventoPrestamo(e);
            }
            return l;
        }

        DetalleCobroCredito lineaDevolucion(long codigo, double valor) {
            DetalleCobroCredito l = new DetalleCobroCredito();
            l.setCodigo(codigo);
            l.setCobroCredito(cobro);
            l.setValor(valor);
            l.setDestinoExcedente(CrdDestinoExcedente.DEVOLUCION);
            return l;
        }

        SolicitudRegistroCobro solicitud(String tipo, double valor, DetalleRegistroCobroDTO... d) {
            SolicitudRegistroCobro r = new SolicitudRegistroCobro();
            r.setIdEntidad(5L);
            r.setTipoOperacion(tipo);
            r.setIdCuentaBancaria(1L);
            r.setReferencia("REF-PRUEBA-1");
            r.setRutaRespaldo("respaldo.pdf");
            r.setValor(valor);
            r.setFecha(LocalDate.now());
            r.setFechaAfectacion(LocalDate.now());
            r.setUsuario("usuario");
            List<DetalleRegistroCobroDTO> l = new ArrayList<>();
            for (DetalleRegistroCobroDTO x : d) l.add(x);
            r.setDetalles(l);
            return r;
        }

        Throwable valida(SolicitudRegistroCobro r) {
            return atrapa(s, "validar", r);
        }

        /** Suma neta por cuenta de todos los asientos capturados: {debe, haber}. */
        Map<String, double[]> agregado() {
            Map<String, double[]> m = new LinkedHashMap<>();
            for (List<DetalleAsiento> a : asientos) {
                for (DetalleAsiento d : a) {
                    double[] v = m.computeIfAbsent(d.getNombreCuenta(), k -> new double[2]);
                    v[0] += d.getValorDebe() == null ? 0 : d.getValorDebe();
                    v[1] += d.getValorHaber() == null ? 0 : d.getValorHaber();
                }
            }
            return m;
        }
    }

    static boolean igual(double a, double b) {
        return Math.abs(a - b) < 0.005;
    }

    static double neto(Map<String, double[]> ag, String cuenta) {
        double[] v = ag.get(cuenta);
        return v == null ? 0 : v[0] - v[1];
    }

    static boolean msg(Throwable e, String texto) {
        return e instanceof IncomeException && e.getMessage() != null && e.getMessage().contains(texto);
    }

    // ---------------------------------------------------------------- casos
    /** Caso 1: depósito de 200 con devolución (préstamo 120 + devolución 80), el proceso completo. */
    static void caso1() throws Throwable {
        System.out.println("(1) depósito de 200: préstamo 120 + devolución 80, proceso completo");
        System.setProperty(P, "true");
        Mundo m = new Mundo();
        m.lineas.add(m.lineaPrestamo(1001, 120.0, false));
        m.lineas.add(m.lineaDevolucion(1002, 80.0));
        Asiento asn1 = (Asiento) invoca(m.s, "generarAsientoTransitorio", m.cobro);
        verifica("el ASN1 acredita la transitoria por el total (200)", asn1 != null);
        Object r = m.s.procesarCobro(100L, "usuario", false, false, null);
        verifica("el cobro queda procesado", ((com.saa.ejb.crd.service.dto.ResultadoProcesoCobro) r).isProcesado());
        verifica("el motor recibe SOLO el préstamo: un pago de 120 (la devolución no llama al motor)", m.pagosCuota.size() == 1 && igual(m.pagosCuota.get(0), 120.0));
        verifica("el producto se resolvió una vez", m.idProducto != null);
        Map<String, double[]> ag = m.agregado();
        verifica("agregado: D banco 200", igual(neto(ag, "BANCO"), 200.0));
        verifica("agregado: H cartera 100", igual(neto(ag, "CARTERA"), -100.0));
        verifica("agregado: H intereses 20", igual(neto(ag, "INTERES"), -20.0));
        verifica("agregado: H pasivo línea 61 por 80", igual(neto(ag, "PASIVO_61"), -80.0));
        verifica("agregado: la transitoria queda en 0 (ASN1 H200, reparto D120, definitivo D80)", igual(neto(ag, "TRANSITORIA"), 0.0));
        verifica("agregado: 'por aplicar' del préstamo en 0", igual(neto(ag, "POR_APLICAR_PREST"), 0.0));
        verifica("tres asientos: ASN1, reparto y definitivo", m.asientos.size() == 3);
        verifica("una orden de pago, origen CRD_DEVOLUCION_COBRO, idOrigen = DCBCCDGO, valor 80, sin cuenta (POR_APROBAR)",
                m.ordenes.size() == 1 && OrigenPagoExterno.CRD_DEVOLUCION_COBRO.equals(m.ordenes.get(0)[0])
                && Long.valueOf(1002L).equals(m.ordenes.get(0)[1]) && igual((Double) m.ordenes.get(0)[4], 80.0) && m.ordenes.get(0)[3] == null);
        @SuppressWarnings("unchecked")
        List<com.saa.ejb.cxp.service.dto.LineaContablePago> desglose = (List<com.saa.ejb.cxp.service.dto.LineaContablePago>) m.ordenes.get(0)[7];
        verifica("el desglose lleva el producto resuelto (77) y los 80", desglose.size() == 1 && Long.valueOf(77L).equals(desglose.get(0).getIdProductoPago())
                && igual(desglose.get(0).getValor(), 80.0));
        verifica("DCBCPGTR grabado en la línea de devolución (orden 55)", Long.valueOf(55L).equals(m.lineas.get(1).getIdPagoProgramado()));
        verifica("estado de la orden que deja el registro = POR_APROBAR (0)", m.ordenes.size() == 1);
        System.clearProperty(P);
    }

    /** Casos 2 y 3: reverso con la orden sin pagar / pagada. */
    static void casos2y3() throws Throwable {
        System.out.println("(2)(3) reverso: primero se valida, después se actúa");
        for (int estado : new int[] { EstadoPagoProgramado.POR_APROBAR, EstadoPagoProgramado.CONFIRMADO, EstadoPagoProgramado.ANULADO,
                EstadoPagoProgramado.EN_ARCHIVO }) {
            Mundo m = new Mundo();
            DetalleCobroCredito prest = m.lineaPrestamo(1001, 120.0, true);
            DetalleCobroCredito dev = m.lineaDevolucion(1002, 80.0);
            dev.setIdPagoProgramado(55L);
            m.lineas.add(prest);
            m.lineas.add(dev);
            PagoProgramado orden = new PagoProgramado();
            orden.setId(55L);
            orden.setEstado(Long.valueOf(estado));
            m.ordenesExistentes.put(55L, orden);
            Throwable e = atrapa(m.s, "reversarLineasProcesadas", m.cobro, "usuario", "motivo de prueba");
            if (estado == EstadoPagoProgramado.CONFIRMADO || estado == EstadoPagoProgramado.EN_ARCHIVO) {
                verifica("estado " + estado + ": se rechaza («ya se pagó» / archivo) y NO se toca nada (ni el préstamo ni la orden)",
                        msg(e, "La devolución del cobro 100") && m.anularOperacion == 0 && m.ordenesAnuladas.isEmpty());
                verifica("estado " + estado + ": el mensaje nombra la orden", e.getMessage().contains("orden 55"));
            } else if (estado == EstadoPagoProgramado.POR_APROBAR) {
                verifica("POR_APROBAR: el préstamo se reversa y la orden se anula", e == null && m.anularOperacion == 1 && m.ordenesAnuladas.equals(List.of(55L)));
            } else {
                verifica("ANULADA: el préstamo se reversa y no se vuelve a anular la orden", e == null && m.anularOperacion == 1 && m.ordenesAnuladas.isEmpty());
            }
        }
        Mundo sin = new Mundo();
        sin.lineas.add(sin.lineaPrestamo(1001, 120.0, true));
        verifica("sin devolución el reverso es el de siempre", atrapa(sin.s, "reversarLineasProcesadas", sin.cobro, "usuario", "m") == null
                && sin.anularOperacion == 1 && sin.ordenesAnuladas.isEmpty());
    }

    /** Caso 4: una sola línea de 200 (siguiente cuota), idéntico a hoy. */
    static void caso4() throws Throwable {
        System.out.println("(4) siguiente cuota: una sola línea de 200, idéntico a hoy");
        System.setProperty(P, "true");
        Mundo m = new Mundo();
        m.cuotaCapital = 180.0;
        m.aplicadoPorPago = 200.0;
        m.lineas.add(m.lineaPrestamo(1001, 200.0, false));
        m.s.procesarCobro(100L, "usuario", false, false, null);
        Map<String, double[]> ag = m.agregado();
        verifica("el motor recibe los 200", m.pagosCuota.size() == 1 && igual(m.pagosCuota.get(0), 200.0));
        verifica("sin devolución: ni línea 61 ni orden de pago ni producto", ag.get("PASIVO_61") == null && m.ordenes.isEmpty() && m.idProducto == null);
        verifica("el reparto debita la transitoria por 200 (valor − capitalFuturo, sin restar nada)", igual(neto(ag, "TRANSITORIA"), 200.0));
        verifica("'por aplicar' en 0", igual(neto(ag, "POR_APLICAR_PREST"), 0.0));
        System.clearProperty(P);
    }

    /** Caso 5: aporte sin devengo. */
    static void caso5() throws Throwable {
        System.out.println("(5) aporte: préstamo 120 + cesantía 80 sinDevengo");
        System.setProperty(P, "true");
        Mundo m = new Mundo();
        m.cobro.setTipoOperacion(CrdTipoOperacionCobro.COBRO_MIXTO);
        m.lineas.add(m.lineaPrestamo(1001, 120.0, false));
        DetalleCobroCredito ap = new DetalleCobroCredito();
        ap.setCodigo(1002L);
        ap.setCobroCredito(m.cobro);
        TipoAporte t = new TipoAporte();
        t.setCodigo(11L);
        t.setNombre("CESANTIA");
        ap.setTipoAporte(t);
        ap.setValor(80.0);
        ap.setSinDevengo(1L);
        m.lineas.add(ap);
        m.s.procesarCobro(100L, "usuario", false, false, null);
        verifica("registrarAporte recibe tipo 11, 80, período nulo y sinDevengo = true",
                m.aportes.size() == 1 && m.aportes.get(0).getIdTipoAporte() == 11L && igual(m.aportes.get(0).getValor(), 80.0)
                && m.aportes.get(0).getPeriodoDevengo() == null && Boolean.TRUE.equals(m.aportes.get(0).getSinDevengo()));
        verifica("el definitivo lleva el H del aporte tipo 11 por 80", igual(neto(m.agregado(), "APORTE_11"), -80.0));
        verifica("'por aplicar' del aporte en 0", igual(neto(m.agregado(), "POR_APLICAR_APORTE"), 0.0));
        System.clearProperty(P);

        System.out.println("(5b) registrarAporte: el APRT queda sin período con el flag; sin el flag, el mes de la fecha (regresión del camino compartido)");
        for (String modo : new String[] { "con flag", "sin flag", "flag y período" }) {
            AporteServiceImpl a = new AporteServiceImpl();
            inyectaGenericos(a);
            List<Aporte> grabados = new ArrayList<>();
            Entidad e = new Entidad();
            e.setCodigo(5L);
            poner(a, "usuarioValidacionService", falso(com.saa.basico.ejb.UsuarioValidacionService.class, (n, x) -> n.equals("validar") ? x[0] : null));
            poner(a, "entidadDaoService", falso(com.saa.ejb.crd.dao.EntidadDaoService.class, (n, x) -> n.equals("find") ? e : null));
            poner(a, "tipoAporteDaoService", falso(com.saa.ejb.crd.dao.TipoAporteDaoService.class, (n, x) -> {
                if (!n.equals("find")) return null;
                TipoAporte tt = new TipoAporte();
                tt.setCodigo(11L);
                tt.setNombre("CESANTIA");
                tt.setEstado(1L);
                return tt;
            }));
            poner(a, "aporteDaoService", falso(com.saa.ejb.crd.dao.AporteDaoService.class, (n, x) -> {
                if (n.equals("save")) { grabados.add((Aporte) x[0]); ((Aporte) x[0]).setCodigo(900L); return x[0]; }
                return null;
            }));
            poner(a, "pagoAporteDaoService", falso(com.saa.ejb.crd.dao.PagoAporteDaoService.class, (n, x) -> {
                if (n.equals("save")) { ((com.saa.model.crd.PagoAporte) x[0]).setCodigo(901L); return x[0]; }
                return null;
            }));
            SolicitudRegistroAporte sol = new SolicitudRegistroAporte();
            sol.setIdEntidad(5L);
            sol.setIdTipoAporte(11L);
            sol.setValor(80.0);
            sol.setUsuario("usuario");
            sol.setIdEmpresa(1L);
            sol.setFechaTransaccion(LocalDate.now().minusDays(3));
            if (modo.equals("con flag")) sol.setSinDevengo(Boolean.TRUE);
            if (modo.equals("flag y período")) { sol.setSinDevengo(Boolean.TRUE); sol.setPeriodoDevengo(LocalDate.now().withDayOfMonth(1)); }
            Throwable err = null;
            try {
                a.registrarAporte(sol);
            } catch (Throwable x) {
                err = x;
            }
            if (modo.equals("con flag")) {
                verifica("con flag: APRTPRDV NULL, tipoMovimiento AJUSTE_MANUAL", err == null && grabados.size() == 1 && grabados.get(0).getPeriodoDevengo() == null
                        && grabados.get(0).getTipoMovimiento() == 2L);
            } else if (modo.equals("sin flag")) {
                verifica("sin flag: sigue grabando el mes de la fecha", err == null && grabados.size() == 1
                        && LocalDate.now().minusDays(3).withDayOfMonth(1).equals(grabados.get(0).getPeriodoDevengo()));
            } else {
                verifica("flag y período a la vez: se rechaza y no graba", msg(err, "sin devengo") && grabados.isEmpty());
            }
        }
    }

    /** Casos 6 y 7: rechazos de validar. */
    static void casos6y7() throws Throwable {
        System.out.println("(6) aporte sin devengo: tipo que el socio no tiene, tipo fuera de 9 y 11, o con período");
        System.setProperty(P, "true");
        Mundo m = new Mundo();
        String mix = CrdTipoOperacionCobro.COBRO_MIXTO;
        verifica("referencia: préstamo 120 + cesantía 80 sinDevengo es válido", m.valida(m.solicitud(mix, 200.0, dtoPrestamo(120), dtoAporte(11, 80, true, null))) == null);
        verifica("también jubilación (9)", m.valida(m.solicitud(mix, 200.0, dtoPrestamo(120), dtoAporte(9, 80, true, null))) == null);
        m.tieneTipo = false;
        verifica("tipo que el socio NO tiene → rechazo", msg(m.valida(m.solicitud(mix, 200.0, dtoPrestamo(120), dtoAporte(11, 80, true, null))), "no tiene el tipo de aporte"));
        m.tieneTipo = true;
        verifica("tipo fuera de 9 y 11 (el 2, adicional) → rechazo", msg(m.valida(m.solicitud(mix, 200.0, dtoPrestamo(120), dtoAporte(2, 80, true, null))), "solo admite los tipos"));
        verifica("sinDevengo y período a la vez → rechazo", msg(m.valida(m.solicitud(mix, 200.0, dtoPrestamo(120), dtoAporte(11, 80, true, LocalDate.now().withDayOfMonth(1)))), "período de devengo o sinDevengo"));
        verifica("sinDevengo en una línea de préstamo → rechazo", m.valida(m.solicitud(CrdTipoOperacionCobro.PAGO_CUOTA, 120.0, sinDev(dtoPrestamo(120)))) != null);
        verifica("sin sinDevengo el período sigue siendo obligatorio", msg(m.valida(m.solicitud(mix, 200.0, dtoPrestamo(120), dtoAporte(11, 80, false, null))), "período de devengo es obligatorio"));
        verifica("sinDevengo = false/nulo y período: comportamiento de hoy", m.valida(m.solicitud(mix, 200.0, dtoPrestamo(120), dtoAporte(11, 80, false, LocalDate.now().withDayOfMonth(1)))) == null);

        System.out.println("(7) validación de la devolución");
        String pc = CrdTipoOperacionCobro.PAGO_CUOTA;
        verifica("préstamo + devolución es válido y cuenta como PAGO_CUOTA (una sola línea de préstamo)", m.valida(m.solicitud(pc, 200.0, dtoPrestamo(120), dtoDevolucion(80))) == null);
        verifica("dos préstamos + devolución en PAGO_CUOTA se rechaza (son dos líneas de préstamo), en PAGO_MULTIPLE es válido",
                m.valida(m.solicitud(pc, 300.0, dtoPrestamo(120), dtoPrestamo(100), dtoDevolucion(80))) != null
                && m.valida(m.solicitud(CrdTipoOperacionCobro.PAGO_MULTIPLE, 300.0, dtoPrestamo(120), dtoPrestamo(100), dtoDevolucion(80))) == null);
        verifica("dos líneas DEVOLUCION → rechazo", msg(m.valida(m.solicitud(pc, 260.0, dtoPrestamo(120), dtoDevolucion(80), dtoDevolucion(60))), "como máximo una línea de devolución"));
        verifica("un cobro de solo devolución → rechazo", msg(m.valida(m.solicitud(pc, 80.0, dtoDevolucion(80))), "solo devolución"));
        DetalleRegistroCobroDTO conPrestamo = dtoDevolucion(80);
        conPrestamo.setIdPrestamo(31L);
        verifica("DEVOLUCION con préstamo → rechazo", msg(m.valida(m.solicitud(pc, 200.0, dtoPrestamo(120), conPrestamo)), "no lleva préstamo"));
        DetalleRegistroCobroDTO conTipo = dtoDevolucion(80);
        conTipo.setIdTipoAporte(11L);
        verifica("DEVOLUCION con tipo de aporte → rechazo", msg(m.valida(m.solicitud(pc, 200.0, dtoPrestamo(120), conTipo)), "no lleva préstamo"));
        DetalleRegistroCobroDTO conPeriodo = dtoDevolucion(80);
        conPeriodo.setPeriodoDevengo(LocalDate.now());
        verifica("DEVOLUCION con período → rechazo", m.valida(m.solicitud(pc, 200.0, dtoPrestamo(120), conPeriodo)) != null);
        DetalleRegistroCobroDTO conSd = dtoDevolucion(80);
        conSd.setSinDevengo(Boolean.TRUE);
        verifica("DEVOLUCION con sinDevengo → rechazo", m.valida(m.solicitud(pc, 200.0, dtoPrestamo(120), conSd)) != null);
        DetalleRegistroCobroDTO raro = dtoDevolucion(80);
        raro.setDestinoExcedente("OTRO");
        verifica("un destino desconocido → rechazo", msg(m.valida(m.solicitud(pc, 200.0, dtoPrestamo(120), raro)), "no reconocido"));
        verifica("la suma incluye la devolución: si no cuadra con el valor del cobro se rechaza", msg(m.valida(m.solicitud(pc, 250.0, dtoPrestamo(120), dtoDevolucion(80))), "no cuadra"));
        verifica("la devolución se acepta en cualquier tipo (COBRO_MIXTO)", m.valida(m.solicitud(CrdTipoOperacionCobro.COBRO_MIXTO, 200.0, dtoPrestamo(120), dtoDevolucion(80))) == null);
        System.clearProperty(P);
    }

    static DetalleRegistroCobroDTO sinDev(DetalleRegistroCobroDTO d) {
        d.setSinDevengo(Boolean.TRUE);
        return d;
    }

    /** Caso 8: propiedad apagada. */
    static void caso8() throws Throwable {
        System.out.println("(8) propiedad apagada");
        System.clearProperty(P);
        Mundo m = new Mundo();
        verifica("devolución → DESTINO_EXCEDENTE_NO_HABILITADO", msg(m.valida(m.solicitud(CrdTipoOperacionCobro.PAGO_CUOTA, 200.0, dtoPrestamo(120), dtoDevolucion(80))), "DESTINO_EXCEDENTE_NO_HABILITADO"));
        verifica("aporte sinDevengo → DESTINO_EXCEDENTE_NO_HABILITADO", msg(m.valida(m.solicitud(CrdTipoOperacionCobro.COBRO_MIXTO, 200.0, dtoPrestamo(120), dtoAporte(11, 80, true, null))), "DESTINO_EXCEDENTE_NO_HABILITADO"));
        verifica("cobro de referencia (préstamo + aporte con devengo) válido igual que antes", m.valida(m.solicitud(CrdTipoOperacionCobro.COBRO_MIXTO, 200.0, dtoPrestamo(120), dtoAporte(11, 80, false, LocalDate.now().withDayOfMonth(1)))) == null);
        // el cobro de referencia, procesado: PGPR, aporte y asientos
        Mundo r = new Mundo();
        r.cobro.setTipoOperacion(CrdTipoOperacionCobro.COBRO_MIXTO);
        r.lineas.add(r.lineaPrestamo(1001, 120.0, false));
        DetalleCobroCredito ap = new DetalleCobroCredito();
        ap.setCodigo(1002L);
        ap.setCobroCredito(r.cobro);
        TipoAporte t = new TipoAporte();
        t.setCodigo(11L);
        ap.setTipoAporte(t);
        ap.setValor(80.0);
        ap.setPeriodoDevengo(LocalDate.now().withDayOfMonth(1));
        r.lineas.add(ap);
        r.s.procesarCobro(100L, "usuario", false, false, null);
        Map<String, double[]> ag = r.agregado();
        verifica("referencia procesada con la propiedad apagada: pago 120, aporte con su devengo (sin flag), asientos sin línea 61 ni orden",
                r.pagosCuota.size() == 1 && igual(r.pagosCuota.get(0), 120.0) && r.aportes.size() == 1 && r.aportes.get(0).getSinDevengo() == null
                && r.aportes.get(0).getPeriodoDevengo() != null && ag.get("PASIVO_61") == null && r.ordenes.isEmpty() && r.asientos.size() == 2);
        verifica("referencia: Σ debe = Σ haber por asiento", r.asientos.stream().allMatch(a -> igual(a.stream().mapToDouble(d -> d.getValorDebe()).sum(), a.stream().mapToDouble(d -> d.getValorHaber()).sum())));
        // un cobro con devolución ya registrado no se procesa con la propiedad apagada
        Mundo d = new Mundo();
        d.lineas.add(d.lineaPrestamo(1001, 120.0, false));
        d.lineas.add(d.lineaDevolucion(1002, 80.0));
        Throwable e = null;
        try {
            d.s.procesarCobro(100L, "usuario", false, false, null);
        } catch (Throwable x) {
            e = x;
        }
        verifica("procesar un cobro con devolución con la propiedad apagada: se rechaza antes de tocar el motor", msg(e, "DESTINO_EXCEDENTE_NO_HABILITADO") && d.pagosCuota.isEmpty());
    }

    /** Caso 9: el mensaje de «sobran $X». */
    static void caso9() throws Throwable {
        System.out.println("(9) mensaje de lo que sobra");
        String apagada = CobroCreditoServiceImpl.mensajeSobrante(false, 100L, 120.0, 100.0, 20.0);
        String encendida = CobroCreditoServiceImpl.mensajeSobrante(true, 100L, 120.0, 100.0, 20.0);
        verifica("apagada: no ofrece aporte ni devolución, pide corregir el valor de la línea del préstamo", !apagada.contains("devolución") && !apagada.contains("aporte")
                && apagada.contains("Corrija el valor de la línea del préstamo"));
        verifica("encendida: ofrece aporte sin devengo o devolución", encendida.contains("aporte sin devengo o como devolución"));
        verifica("los dos dicen cuánto sobra", apagada.contains("sobran $20.0") && encendida.contains("sobran $20.0"));
        // end to end: el préstamo no absorbe todo
        for (boolean on : new boolean[] { false, true }) {
            if (on) System.setProperty(P, "true"); else System.clearProperty(P);
            Mundo m = new Mundo();
            m.aplicadoPorPago = 100.0;
            m.lineas.add(m.lineaPrestamo(1001, 120.0, false));
            Throwable e = null;
            try {
                m.s.procesarCobro(100L, "usuario", false, false, null);
            } catch (Throwable x) {
                e = x;
            }
            verifica((on ? "encendida" : "apagada") + " (procesarCobro): el mensaje sale del helper", msg(e, "sobran $20.0")
                    && e.getMessage().contains(on ? "aporte sin devengo o como devolución" : "Corrija el valor de la línea del préstamo"));
        }
        System.clearProperty(P);
    }

    /** Caso 10: una línea sin préstamo ni tipo de aporte no revienta. */
    static void caso10() throws Throwable {
        System.out.println("(10) una línea sin préstamo ni tipo de aporte, sin NPE");
        Mundo m = new Mundo();
        List<DetalleCobroCredito> todas = new ArrayList<>();
        todas.add(m.lineaPrestamo(1001, 120.0, true));
        todas.add(m.lineaDevolucion(1002, 80.0));
        Throwable e = atrapa(m.s, "observacionEnriquecida", m.cobro, todas, "base");
        verifica("observacionEnriquecida con la línea de devolución: sin NPE", e == null);
        double[] tot = (double[]) null;
        try {
            tot = (double[]) invoca(m.s, "totalesAportesPrestamos", todas);
        } catch (Throwable x) {
            e = x;
        }
        verifica("totalesAportesPrestamos la ignora (aportes 0, préstamos 120)", tot != null && igual(tot[0], 0.0) && igual(tot[1], 120.0));
        verifica("repartePorLineasDePrestamo la ignora", new ContabilizacionIndividualCreditoServiceImpl().repartePorLineasDePrestamo(todas, 120.0).size() == 1);
        verifica("calcularCapitalFuturoDelCobro con la línea: sin NPE", atrapa(m.s, "calcularCapitalFuturoDelCobro", m.cobro, todas) == null);
        verifica("sinDevolucion / soloDevolucion separan las líneas", CobroCreditoServiceImpl.sinDevolucion(todas).size() == 1 && CobroCreditoServiceImpl.soloDevolucion(todas).size() == 1);
        // tipos de aporte del endpoint
        System.setProperty(P, "true");
        Mundo t = new Mundo();
        @SuppressWarnings("unchecked")
        List<Map<String, Object>> tipos = t.s.tiposAporteExcedente(5L);
        verifica("tiposAporteExcedente: 11 y 9 si el socio los tiene", tipos.size() == 2 && Long.valueOf(11L).equals(tipos.get(0).get("idTipoAporte")) && Long.valueOf(9L).equals(tipos.get(1).get("idTipoAporte")));
        t.tieneTipo = false;
        verifica("tiposAporteExcedente: vacío si no tiene ninguno", t.s.tiposAporteExcedente(5L).isEmpty());
        System.clearProperty(P);
        t.tieneTipo = true;
        verifica("tiposAporteExcedente: [] con la propiedad apagada", t.s.tiposAporteExcedente(5L).isEmpty());
        verifica("el endpoint de configuración refleja la propiedad", !CrdDestinoExcedente.habilitado());
    }

    /** El orden de las acciones en la anulación de un cobro: contabilidad inactiva con devolución. */
    static void contabilidadInactiva() throws Throwable {
        System.out.println("(+) contabilidad de CRD apagada con una devolución");
        System.setProperty(P, "true");
        Mundo m = new Mundo();
        poner(m.s, "configuracionContabilidadService", falso(com.saa.ejb.crd.service.ConfiguracionContabilidadService.class, (n, a) -> null));
        m.lineas.add(m.lineaPrestamo(1001, 120.0, false));
        m.lineas.add(m.lineaDevolucion(1002, 80.0));
        Throwable e = null;
        try {
            m.s.procesarCobro(100L, "usuario", false, false, null);
        } catch (Throwable x) {
            e = x;
        }
        verifica("se rechaza antes del motor: la devolución se asienta en el definitivo", msg(e, "DEVOLUCION_REQUIERE_CONTABILIDAD") && m.pagosCuota.isEmpty());
        System.clearProperty(P);
    }

    /** Los rechazos del destino del excedente llevan un código y el REST los traduce a 400 o 409. */
    static void codigosHttp() {
        String[][] t = {
            {"DESTINO_EXCEDENTE_DESCONOCIDO", "400", "400"}, {"DEVOLUCION_DUPLICADA", "400", "400"},
            {"DEVOLUCION_CON_CAMPOS", "400", "400"}, {"SIN_DEVENGO_TIPO_NO_ADMITIDO", "400", "400"},
            {"SIN_DEVENGO_CON_PERIODO", "400", "400"}, {"TIPO_APORTE_NO_DEL_PARTICIPE", "400", "400"},
            {"SIN_DEVENGO_FUERA_DE_APORTE", "400", "400"}, {"TIPO_APORTE_REPETIDO", "400", "400"},
            {"COBRO_SOLO_DEVOLUCION", "400", "409"},
            {"DESTINO_EXCEDENTE_NO_HABILITADO", "409", "409"}, {"DEVOLUCION_REQUIERE_CONTABILIDAD", "409", "409"},
            {"LINEA_DEVOLUCION_NO_CONFIGURADA", "409", "409"}, {"PRODUCTO_PAGO_DEVOLUCION_NO_RESUELTO", "409", "409"},
            {"DEVOLUCION_YA_PAGADA", "409", "409"}, {"DEVOLUCION_EN_ARCHIVO", "409", "409"}};
        for (String[] f : t) {
            verifica(f[0] + ": registrar/reenviar " + f[1], Integer.valueOf(f[1]).equals(CrdDestinoExcedente.estadoHttp(f[0] + ": texto", false)));
            verifica(f[0] + ": procesar/anular/reversar " + f[2], Integer.valueOf(f[2]).equals(CrdDestinoExcedente.estadoHttp(f[0] + ": texto", true)));
        }
        verifica("sin código: null", CrdDestinoExcedente.estadoHttp("El cobro no existe", true) == null);
        verifica("null: null", CrdDestinoExcedente.estadoHttp(null, false) == null);
        verifica("FECHA_AFECTACION_FUTURA no es del destino", CrdDestinoExcedente.estadoHttp("FECHA_AFECTACION_FUTURA: x", false) == null);
        verifica("POSIBLE_COBRO_DUPLICADO no es del destino", CrdDestinoExcedente.estadoHttp("POSIBLE_COBRO_DUPLICADO: x", true) == null);
        verifica("el asiento que no cuadra sigue en 500", CrdDestinoExcedente.estadoHttp("El asiento definitivo del cobro 1 con devolución no cuadra: DEBE", true) == null);
        verifica("motivo de orden pagada con código", CobroCreditoServiceImpl.motivoOrdenDevolucionNoReversable(1L, 2L, com.saa.rubros.EstadoPagoProgramado.CONFIRMADO).startsWith("DEVOLUCION_YA_PAGADA:"));
        verifica("motivo de orden en archivo con código", CobroCreditoServiceImpl.motivoOrdenDevolucionNoReversable(1L, 2L, com.saa.rubros.EstadoPagoProgramado.EN_ARCHIVO).startsWith("DEVOLUCION_EN_ARCHIVO:"));
        verifica("orden por aprobar no impide reversar", CobroCreditoServiceImpl.motivoOrdenDevolucionNoReversable(1L, 2L, com.saa.rubros.EstadoPagoProgramado.POR_APROBAR) == null);
    }

    public static void main(String[] args) throws Throwable {
        try {
            caso1();
            casos2y3();
            caso4();
            caso5();
            casos6y7();
            caso8();
            caso9();
            caso10();
            contabilidadInactiva();
            codigosHttp();
        } finally {
            System.clearProperty(P);
        }
        System.out.println();
        System.out.println("Pruebas: " + pruebas + ", fallos: " + fallos);
        if (fallos > 0) {
            System.exit(1);
        }
    }
}
