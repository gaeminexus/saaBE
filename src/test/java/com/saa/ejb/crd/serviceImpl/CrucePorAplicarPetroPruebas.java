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

import com.saa.ejb.crd.service.ReglaCrucePorAplicar;
import com.saa.model.cnt.Asiento;
import com.saa.model.cnt.DetalleAsiento;
import com.saa.model.cnt.DetallePlantilla;
import com.saa.model.cnt.PlanCuenta;
import com.saa.model.crd.AsientoCargaPetro;
import com.saa.model.crd.CargaArchivo;
import com.saa.model.crd.DetalleCargaArchivo;
import com.saa.model.crd.PagoPrestamo;
import com.saa.model.crd.Prestamo;
import com.saa.model.crd.Producto;
import com.saa.model.crd.TipoPrestamo;
import com.saa.rubros.CrdLineaAsiento;

/**
 * Cruce por aplicar de la carga Petro: la regla pura y el asiento de aplicacion real (CobroPetroContableServiceImpl) con
 * dependencias en memoria, sin JUnit ni base. Importes inventados. Sale con 1 si algo falla.
 */
public class CrucePorAplicarPetroPruebas {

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
        return Math.abs(a - b) < 0.005;
    }

    public static void main(String[] args) throws Throwable {
        reglaPura();
        asiento("caso con desvio aportes -> prestamos", 731.39, 135.08, 387.41, 479.06);
        asiento("carga sin desvio", 387.41, 479.06, 387.41, 479.06);
        asiento("desvio al reves prestamos -> aportes", 387.41, 479.06, 731.39, 135.08);
        asiento("diferencia no atribuible", 500.00, 100.00, 387.41, 479.06);
        System.out.println("CrucePorAplicarPetro: " + pruebas + " verificaciones, " + fallos + " fallos");
        if (fallos > 0) {
            System.exit(1);
        }
    }

    private static void reglaPura() {
        ReglaCrucePorAplicar.Resultado r = ReglaCrucePorAplicar.calcular(731.39, 135.08, 387.41, 479.06);
        verifica("regla: cruce 343,98 debitando aportes", r.hayCruce() && igual(r.getValor(), 343.98) && r.isDebitaAportes() && r.getAdvertencia() == null);
        r = ReglaCrucePorAplicar.calcular(387.41, 479.06, 731.39, 135.08);
        verifica("regla: al reves debita prestamos", r.hayCruce() && igual(r.getValor(), 343.98) && !r.isDebitaAportes());
        r = ReglaCrucePorAplicar.calcular(100, 50, 100, 50);
        verifica("regla: sin desvio no hay cruce ni advertencia", !r.hayCruce() && r.getAdvertencia() == null);
        r = ReglaCrucePorAplicar.calcular(100, 50.004, 100.003, 50);
        verifica("regla: menos de medio centavo no cruza", !r.hayCruce() && r.getAdvertencia() == null);
        r = ReglaCrucePorAplicar.calcular(500, 100, 387.41, 479.06);
        verifica("regla: no atribuible advierte y no cruza", !r.hayCruce() && r.getAdvertencia() != null);
        r = ReglaCrucePorAplicar.calcular(0, 100, 0, 60);
        verifica("regla: un lado sin contraparte advierte", !r.hayCruce() && r.getAdvertencia() != null);
    }

    private static Object vacio(Class<?> r) {
        if (r == boolean.class) return false;
        if (r == int.class) return Integer.valueOf(0);
        if (r == long.class) return Long.valueOf(0L);
        if (r == double.class) return Double.valueOf(0);
        if (r == List.class) return new ArrayList<Object>();
        if (r == Map.class) return new HashMap<Object, Object>();
        return null;
    }

    private static DetalleCargaArchivo detalle(String producto, double total) {
        DetalleCargaArchivo d = new DetalleCargaArchivo();
        d.setCodigoPetroProducto(producto);
        d.setTotalDescontado(total);
        return d;
    }

    private static DetallePlantilla linea(long aux) {
        DetallePlantilla l = new DetallePlantilla();
        PlanCuenta c = new PlanCuenta();
        c.setCuentaContable("C" + aux);
        c.setNombre("cuenta " + aux);
        l.setPlanCuenta(c);
        // por aplicar (aux 3 y 4) debitan en la plantilla; las demas acreditan
        l.setMovimiento(aux == CrdLineaAsiento.APORTES_POR_APLICAR || aux == CrdLineaAsiento.PRESTAMOS_POR_APLICAR ? 1L : 2L);
        return l;
    }

    private static void asiento(String nombre, double repA, double repP, double aplA, double aplP) throws Throwable {
        List<DetalleAsiento> lineasAsiento = new ArrayList<>();
        List<AsientoCargaPetro> registros = new ArrayList<>();
        List<DetalleCargaArchivo> detalles = new ArrayList<>();
        detalles.add(detalle("AH", repA));
        detalles.add(detalle("PE", repP));

        CargaArchivo carga = new CargaArchivo();
        carga.setCodigo(1L);
        carga.setMesAfectacion(11L);
        carga.setAnioAfectacion(2026L);

        // La aplicacion a aportes sale de CRD.APRT (tipo 9 jubilacion); a prestamos, de un pago con solo interes ordinario.
        List<Object[]> aportes = new ArrayList<>();
        aportes.add(new Object[] { 9L, aplA });
        TipoPrestamo tipo = new TipoPrestamo();
        tipo.setCodigo(1L);
        Producto producto = new Producto();
        producto.setCodigo(1L);
        producto.setNombre("producto de prueba");
        producto.setTipoPrestamo(tipo);
        Prestamo prestamo = new Prestamo();
        prestamo.setCodigo(1L);
        prestamo.setProducto(producto);
        PagoPrestamo pago = new PagoPrestamo();
        pago.setCodigo(1L);
        pago.setPrestamo(prestamo);
        pago.setInteresPagado(aplP);
        List<PagoPrestamo> pagos = new ArrayList<>();
        pagos.add(pago);

        InvocationHandler h = (p, m, a) -> {
            switch (m.getName()) {
                case "validar": return a[0];
                case "selectById": return carga;
                case "contabilidadActiva": return true;
                case "selectVigentesByCargaArchivo": return pagos;
                case "selectVigentesByCarga": return new ArrayList<Object>(List.of(new Object()));
                case "resolverEmpresa": return 5L;
                case "sumValorPorTipoAporteByCarga": return aportes;
                case "selectByCargaArchivo": return detalles;
                case "codigoByAlterno": return 1L;
                case "selectByPlantillaYAuxiliar": return linea(((Number) a[1]).longValue());
                case "selectByPlantillaYAuxiliares": return linea(((Number) a[1]).longValue());
                case "ultimoDiaMesAnioLocal": return LocalDate.of(2026, 11, 30);
                case "generarAsiento":
                    @SuppressWarnings("unchecked") List<DetalleAsiento> ls = (List<DetalleAsiento>) a[5];
                    lineasAsiento.addAll(ls);
                    Asiento as = new Asiento();
                    as.setCodigo(77L);
                    return as;
                case "save":
                    if (a[0] instanceof AsientoCargaPetro) registros.add((AsientoCargaPetro) a[0]);
                    return a[0];
                default: return vacio(m.getReturnType());
            }
        };
        CobroPetroContableServiceImpl s = new CobroPetroContableServiceImpl();
        for (Field f : CobroPetroContableServiceImpl.class.getDeclaredFields()) {
            if (Modifier.isStatic(f.getModifiers()) || !f.getType().isInterface() || f.getType().getName().startsWith("java.")) {
                continue;
            }
            f.setAccessible(true);
            f.set(s, Proxy.newProxyInstance(CrucePorAplicarPetroPruebas.class.getClassLoader(), new Class<?>[] { f.getType() }, h));
        }
        s.contabilizarAplicacion(1L, "usuario1");

        double debe = 0, haber = 0, debeAportesPorAplicar = 0, debePrestamosPorAplicar = 0, haberAportesPorAplicar = 0, haberPrestamosPorAplicar = 0;
        int cruces = 0;
        for (DetalleAsiento l : lineasAsiento) {
            debe += l.getValorDebe();
            haber += l.getValorHaber();
            if ("C3".equals(l.getNumeroCuenta())) { debeAportesPorAplicar += l.getValorDebe(); haberAportesPorAplicar += l.getValorHaber(); }
            if ("C4".equals(l.getNumeroCuenta())) { debePrestamosPorAplicar += l.getValorDebe(); haberPrestamosPorAplicar += l.getValorHaber(); }
            if (l.getDescripcion() != null && l.getDescripcion().contains("cruce por aplicar")) cruces++;
        }
        verifica(nombre + ": el asiento cuadra D=H", igual(debe, haber));
        verifica(nombre + ": el total del asiento no cambia (" + (aplA + aplP) + ")", registros.size() == 1 && igual(registros.get(0).getValor(), aplA + aplP));
        double netoAportes = debeAportesPorAplicar - haberAportesPorAplicar;
        double netoPrestamos = debePrestamosPorAplicar - haberPrestamosPorAplicar;
        boolean atribuible = igual((repA - aplA) + (repP - aplP), 0);
        if (atribuible) {
            verifica(nombre + ": aportes por aplicar debitada por lo repartido", igual(netoAportes, repA));
            verifica(nombre + ": prestamos por aplicar debitada por lo repartido", igual(netoPrestamos, repP));
        } else {
            verifica(nombre + ": sin atribucion queda como hoy", igual(netoAportes, aplA) && igual(netoPrestamos, aplP) && cruces == 0);
            verifica(nombre + ": advertencia en la carga", registros.get(0).getObservacion() != null
                && registros.get(0).getObservacion().contains("no atribuible"));
        }
        if (igual(repA, aplA) && igual(repP, aplP)) {
            verifica(nombre + ": sin linea de cruce", cruces == 0 && registros.get(0).getObservacion() == null);
        } else if (atribuible) {
            verifica(nombre + ": dos lineas de cruce", cruces == 2);
        }
    }
}
