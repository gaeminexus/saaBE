package com.saa.ejb.crd.serviceImpl;

import java.lang.reflect.Field;
import java.lang.reflect.InvocationHandler;
import java.lang.reflect.Modifier;
import java.lang.reflect.Proxy;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import com.saa.basico.util.IncomeException;
import com.saa.ejb.crd.service.AbonoSobranteNovacionService.Abono;
import com.saa.ejb.crd.service.dto.AbonoSobranteFila;
import com.saa.ejb.crd.service.dto.ResultadoAbonoCapital;
import com.saa.ejb.crd.service.dto.SimulacionAbonoCapital;
import com.saa.ejb.crd.service.dto.SolicitudAbonoCapital;
import com.saa.model.cnt.Asiento;
import com.saa.model.cnt.DetalleAsiento;
import com.saa.model.cnt.DetallePlantilla;
import com.saa.model.cnt.PlanCuenta;
import com.saa.model.crd.PagoPrestamo;
import com.saa.model.crd.Prestamo;
import com.saa.model.crd.Producto;
import com.saa.model.crd.TipoPrestamo;
import com.saa.model.scp.Empresa;
import com.saa.rubros.PlantillasCredito;

/**
 * «Abonar el sobrante de la novación»: servicio real con dependencias en memoria, sin JUnit ni base. Datos inventados.
 * Sale con 1 si algo falla.
 */
public class AbonoSobranteNovacionPruebas {

    private static int pruebas;
    private static int fallos;

    private static void verifica(String nombre, boolean ok) {
        pruebas++;
        if (!ok) {
            fallos++;
            System.out.println("FALLA: " + nombre);
        }
    }

    private static final LocalDate FECHA = LocalDate.of(2020, 3, 31);
    private static final String OBS = "Novación ejecutada por regularización el 2020-04-02 con fecha 2020-03-31;"
        + " sobrante en partícipes por pagar $40.00";

    private static final class Mundo {
        final Map<Long, Prestamo> prestamos = new HashMap<>();
        final List<PagoPrestamo> pagos = new ArrayList<>();
        final List<String> escrituras = new ArrayList<>();
        final List<SolicitudAbonoCapital> solicitudes = new ArrayList<>();
        String cierre;
        String inviable;
        Long fallaPara;
    }

    private static Prestamo nuevo(long codigo) {
        Prestamo p = new Prestamo();
        p.setCodigo(codigo);
        p.setIdEstado(2L);
        p.setEsNovacion(1L);
        p.setObservacion(OBS);
        p.setIdAsientoEntrega(900L);
        return p;
    }

    private static Mundo base() {
        Mundo w = new Mundo();
        w.prestamos.put(1L, nuevo(1));
        w.prestamos.put(2L, nuevo(2));
        return w;
    }

    private static Object doble(Class<?> tipo, InvocationHandler h) {
        return Proxy.newProxyInstance(AbonoSobranteNovacionPruebas.class.getClassLoader(), new Class<?>[] { tipo }, h);
    }

    private static Object vacio(Class<?> r) {
        if (r == boolean.class) {
            return false;
        }
        if (r == int.class) {
            return Integer.valueOf(0);
        }
        if (r == long.class) {
            return Long.valueOf(0L);
        }
        if (r == double.class) {
            return Double.valueOf(0);
        }
        return null;
    }

    private static void inyecta(Object destino, Class<?> clase, InvocationHandler h, Object propio) throws Exception {
        for (Field f : clase.getDeclaredFields()) {
            if (Modifier.isStatic(f.getModifiers()) || !f.getType().isInterface() || f.getType().getName().startsWith("java.")) {
                continue;
            }
            f.setAccessible(true);
            f.set(destino, f.getType() == propio.getClass().getInterfaces()[0] ? propio : doble(f.getType(), h));
        }
    }

    private static AbonoSobranteNovacionServiceImpl servicio(Mundo w) throws Exception {
        InvocationHandler h = (p, m, args) -> {
            switch (m.getName()) {
                case "find":
                    return w.prestamos.get(args[1]);
                case "selectVigentesByPrestamo":
                    return w.pagos;
                case "selectById":
                    Asiento a = new Asiento();
                    Empresa e = new Empresa();
                    e.setCodigo(5L);
                    a.setEmpresa(e);
                    return a;
                case "validarMovimientoCartera":
                    if (w.cierre != null) {
                        throw new IncomeException(w.cierre);
                    }
                    return null;
                case "motivoAbonoInviable":
                    return w.inviable;
                case "simular":
                    SimulacionAbonoCapital s = new SimulacionAbonoCapital();
                    s.setPlazoActual(12L);
                    s.setPlazoNuevo(10L);
                    s.setCuotaActual(100.0);
                    s.setCuotaNueva(100.0);
                    return s;
                case "simularAbonoContraSociosPorPagar":
                    List<DetalleAsiento> lineas = new ArrayList<>();
                    DetalleAsiento l = new DetalleAsiento();
                    l.setDescripcion("socios por pagar");
                    l.setNumeroCuenta("9.9.9");
                    l.setValorDebe((Double) args[1]);
                    lineas.add(l);
                    return lineas;
                case "aplicar":
                    SolicitudAbonoCapital sol = (SolicitudAbonoCapital) args[0];
                    if (w.fallaPara != null && w.fallaPara.equals(sol.getIdPrestamo())) {
                        throw new IncomeException("falla simulada");
                    }
                    w.escrituras.add("aplicar:" + sol.getIdPrestamo());
                    w.solicitudes.add(sol);
                    ResultadoAbonoCapital r = new ResultadoAbonoCapital();
                    r.setIdEvento(11L);
                    r.setIdPagoPrestamo(22L);
                    r.setPlazoNuevo(10L);
                    r.setCuotaNueva(100.0);
                    return r;
                default:
                    return vacio(m.getReturnType());
            }
        };
        AbonoSobranteNovacionServiceImpl s = new AbonoSobranteNovacionServiceImpl();
        inyecta(s, AbonoSobranteNovacionServiceImpl.class, h, s);
        return s;
    }

    private static AbonoSobranteFila una(Mundo w, double valor, boolean simular) throws Throwable {
        return servicio(w).procesarUno(1L, valor, FECHA, 1, "usuario.prueba", simular);
    }

    /** La contabilidad real, con plantilla y cuentas inventadas: la línea D sale de la plantilla de novación. */
    private static void contrapartidaPorPlantilla() throws Exception {
        List<Object[]> pedidos = new ArrayList<>();
        InvocationHandler h = (p, m, args) -> {
            switch (m.getName()) {
                case "contabilidadActiva":
                    return true;
                case "find":
                    Prestamo original = new Prestamo();
                    original.setCodigo(7L);
                    Producto producto = new Producto();
                    TipoPrestamo tipo = new TipoPrestamo();
                    tipo.setNombre("Quirografario");
                    producto.setTipoPrestamo(tipo);
                    original.setProducto(producto);
                    return original;
                case "codigoByAlterno":
                    pedidos.add(new Object[] { "alterno", args[0] });
                    return 77L;
                case "selectByPlantillaYAuxiliar":
                    pedidos.add(new Object[] { "aux", args[1] });
                    PlanCuenta cuenta = new PlanCuenta();
                    cuenta.setCuentaContable("9.9.9");
                    cuenta.setNombre("SOCIOS POR PAGAR (prueba)");
                    DetallePlantilla d = new DetallePlantilla();
                    d.setPlanCuenta(cuenta);
                    return d;
                default:
                    return vacio(m.getReturnType());
            }
        };
        ContabilidadPrestamoServiceImpl c = new ContabilidadPrestamoServiceImpl();
        for (Field f : ContabilidadPrestamoServiceImpl.class.getDeclaredFields()) {
            if (Modifier.isStatic(f.getModifiers()) || !f.getType().isInterface() || f.getType().getName().startsWith("java.")) {
                continue;
            }
            f.setAccessible(true);
            f.set(c, doble(f.getType(), h));
        }
        try {
            Prestamo nuevo = nuevo(1);
            nuevo.setIdPrestamoOriginal(7L);
            List<DetalleAsiento> lineas = c.simularAbonoContraSociosPorPagar(nuevo, 25.5, 5L);
            verifica("contrapartida: una linea al DEBE de socios por pagar de la plantilla",
                lineas.size() == 1 && "9.9.9".equals(lineas.get(0).getNumeroCuenta())
                && lineas.get(0).getValorDebe() == 25.5 && lineas.get(0).getValorHaber() == 0.0);
            verifica("contrapartida: plantilla de novacion de quirografario, linea aux 15 " + java.util.Arrays.deepToString(pedidos.toArray()),
                pedidos.size() == 2 && ((Integer) pedidos.get(0)[1]) == PlantillasCredito.NOVACION_QUIROGRAFARIO
                && ((Integer) pedidos.get(1)[1]) == 15);
        } catch (Throwable e) {
            verifica("contrapartida: no debe lanzar " + e, false);
        }
    }

    public static void main(String[] args) throws Throwable {
        // simular: valida, calcula la tabla y no escribe
        Mundo w = base();
        AbonoSobranteFila f = una(w, 25.0, true);
        verifica("simular: ejecutable " + f.getMotivo(), f.isEjecutable() && !f.isEjecutado());
        verifica("simular: tabla antes y despues", f.getPlazoAntes() == 12L && f.getPlazoDespues() == 10L
            && f.getCuotaAntes() == 100.0);
        verifica("simular: la linea de socios por pagar", f.getLineas().size() == 1 && f.getLineas().get(0).getDebe() == 25.0);
        verifica("simular: sobrante leido de la observacion", f.getSobranteRegistrado() == 40.0);
        verifica("simular: no escribe nada " + w.escrituras, w.escrituras.isEmpty());

        // ejecutar: el abono de siempre con la fecha contable, la marca y la contrapartida de socios por pagar
        w = base();
        f = una(w, 25.0, false);
        verifica("ejecutar: ejecutado " + f.getMotivo(), f.isEjecutado() && f.getIdEvento() == 11L);
        SolicitudAbonoCapital sol = w.solicitudes.isEmpty() ? null : w.solicitudes.get(0);
        verifica("ejecutar: solicitud con fecha contable, modalidad, empresa y contrapartida", sol != null
            && FECHA.equals(sol.getFecha()) && sol.getModalidad() == 1 && sol.getIdEmpresa() == 5L
            && sol.esContrapartidaSociosPorPagar() && sol.esReproceso() && sol.getValor() == 25.0);
        verifica("ejecutar: la observacion lleva la marca", sol != null && sol.getObservacion().contains("Sobrante de novación regularizada"));

        // ya abonado: se salta
        w = base();
        PagoPrestamo pago = new PagoPrestamo();
        pago.setTipo("ABONO_CAPITAL");
        pago.setObservacion("Sobrante de novación regularizada (abono $25.00 de $40.00) [Evento: 11]");
        w.pagos.add(pago);
        f = una(w, 10.0, false);
        verifica("ya abonado: saltado sin escribir", f.isSaltado() && !f.isEjecutado() && w.escrituras.isEmpty());

        // valor mayor que el sobrante, cero, o ilegible
        w = base();
        f = una(w, 40.01, false);
        verifica("valor mayor que el sobrante: no ejecutable", !f.isEjecutable() && f.getMotivo().contains("supera") && w.escrituras.isEmpty());
        verifica("valor igual al sobrante: ejecutable", una(base(), 40.0, true).isEjecutable());
        verifica("valor cero: no ejecutable", !una(base(), 0.0, false).isEjecutable());
        w = base();
        w.prestamos.get(1L).setObservacion(OBS.replace("$40.00", "$ cuarenta"));
        verifica("sobrante ilegible: no ejecutable", !una(w, 10.0, false).isEjecutable() && w.escrituras.isEmpty());

        // nuevo sin regularizar
        w = base();
        w.prestamos.get(1L).setEsNovacion(0L);
        verifica("PRSTESNV = 0: no ejecutable", !una(w, 10.0, false).isEjecutable() && w.escrituras.isEmpty());
        w = base();
        w.prestamos.get(1L).setObservacion("otra nota");
        verifica("sin la nota de regularizacion: no ejecutable", !una(w, 10.0, false).isEjecutable());
        w = base();
        w.prestamos.get(1L).setIdEstado(3L);
        verifica("no vigente: no ejecutable", !una(w, 10.0, false).isEjecutable());

        // mes cerrado y abono inviable por las reglas de siempre
        w = base();
        w.cierre = "El mes está cerrado";
        f = una(w, 10.0, false);
        verifica("mes cerrado: no ejecutable", !f.isEjecutable() && "El mes está cerrado".equals(f.getMotivo()) && w.escrituras.isEmpty());
        w = base();
        w.inviable = "PRESTAMO_NO_AL_DIA: cuota vencida";
        f = una(w, 10.0, false);
        verifica("abono inviable: el motivo viaja", !f.isEjecutable() && f.getMotivo().startsWith("PRESTAMO_NO_AL_DIA") && w.escrituras.isEmpty());

        // modalidad invalida
        w = base();
        verifica("modalidad invalida: no ejecutable", !servicio(w).procesarUno(1L, 10.0, FECHA, 3, "u", false).isEjecutable());

        // un fallo no frena al siguiente (y los repetidos no se procesan dos veces)
        w = base();
        w.fallaPara = 1L;
        Abono a1 = new Abono();
        a1.setIdPrestamo(1L);
        a1.setValor(10.0);
        Abono a2 = new Abono();
        a2.setIdPrestamo(2L);
        a2.setValor(10.0);
        Abono a3 = new Abono();
        a3.setIdPrestamo(1L);
        a3.setValor(10.0);
        List<AbonoSobranteFila> filas = servicio(w).ejecutar(List.of(a1, a2, a3), FECHA, 1, "usuario.prueba", false);
        verifica("lote: una fila por prestamo sin repetidos", filas.size() == 2);
        verifica("lote: el que falla trae el error", !filas.get(0).isEjecutado() && filas.get(0).getMotivo().contains("falla simulada"));
        verifica("lote: el siguiente se ejecuta", filas.get(1).isEjecutado());

        contrapartidaPorPlantilla();

        System.out.println("AbonoSobranteNovacion: " + pruebas + " verificaciones, " + fallos + " fallos");
        if (fallos > 0) {
            System.exit(1);
        }
    }
}
