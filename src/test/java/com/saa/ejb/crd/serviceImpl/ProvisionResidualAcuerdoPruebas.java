package com.saa.ejb.crd.serviceImpl;

import java.lang.reflect.Field;
import java.lang.reflect.Proxy;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;

import com.saa.ejb.crd.service.ModoCorteCartera;
import com.saa.ejb.crd.service.dto.ResultadoReversoProvision;
import com.saa.model.cnt.Asiento;
import com.saa.model.cnt.DetalleAsiento;
import com.saa.model.cnt.DetallePlantilla;
import com.saa.model.cnt.PlanCuenta;
import com.saa.model.crd.DetallePrestamo;
import com.saa.model.crd.MovimientoInteresCuota;
import com.saa.model.crd.Prestamo;
import com.saa.model.crd.Producto;
import com.saa.model.crd.TipoPrestamo;
import com.saa.rubros.CrdLineaAsiento;
import com.saa.rubros.TipoMovimientoInteresCuota;

/**
 * E-A (acuerdo de condonacion): ProvisionInteresServiceImpl.reversarProvisionResidualEnCuotas reversa TODO lo que queda provisionado en las cuotas que el acuerdo cierra
 * (despues de lo cobrado y lo condonado), con el origen y el id del acuerdo. Servicios falsos en memoria, sin base ni framework; cifras inventadas.
 * Correr: {@code sh tools/pruebas/correr-pruebas-provisionresidualacuerdo.sh}.
 */
public class ProvisionResidualAcuerdoPruebas {

    private static int fallos = 0;
    private static final LocalDate FECHA = LocalDate.of(2026, 12, 10);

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

    private static DetallePrestamo cuota(long id, Prestamo p) {
        DetallePrestamo c = new DetallePrestamo();
        c.setCodigo(id);
        c.setPrestamo(p);
        return c;
    }

    public static void main(String[] args) throws Throwable {
        System.clearProperty(ModoCorteCartera.PROPIEDAD_ACUERDO_REVERSA_PROVISION_RESIDUAL);
        TipoPrestamo tp = new TipoPrestamo();
        tp.setCodigo(2L);
        Producto pd = new Producto();
        pd.setTipoPrestamo(tp);
        Prestamo prestamo = new Prestamo();
        prestamo.setCodigo(77L);
        prestamo.setProducto(pd);
        List<DetallePrestamo> cuotas = new ArrayList<DetallePrestamo>();
        cuotas.add(cuota(11L, prestamo));
        cuotas.add(cuota(12L, prestamo));

        // Libro: cuota 11 con interes 10 y mora 3 provisionados; cuota 12 con interes 5. (filas {idCuota, componente, saldo})
        final List<Object[]> saldos = new ArrayList<Object[]>();
        final List<MovimientoInteresCuota> grabados = new ArrayList<MovimientoInteresCuota>();
        final List<List<DetalleAsiento>> asientos = new ArrayList<List<DetalleAsiento>>();

        ProvisionInteresServiceImpl s = new ProvisionInteresServiceImpl();
        inyecta(s, "movimientoInteresCuotaDaoService", Proxy.newProxyInstance(ProvisionResidualAcuerdoPruebas.class.getClassLoader(),
                new Class<?>[]{ com.saa.ejb.crd.dao.MovimientoInteresCuotaDaoService.class }, (p, m, a) -> {
                    if (m.getName().equals("selectSaldoProvisionadoPorCuotas")) {
                        return saldos;
                    }
                    if (m.getName().equals("save")) {
                        grabados.add((MovimientoInteresCuota) a[0]);
                        return a[0];
                    }
                    return null;
                }));
        inyecta(s, "plantillaService", Proxy.newProxyInstance(ProvisionResidualAcuerdoPruebas.class.getClassLoader(),
                new Class<?>[]{ com.saa.ejb.cnt.service.PlantillaService.class }, (p, m, a) -> m.getName().equals("codigoByAlterno") ? Long.valueOf(136L) : null));
        inyecta(s, "detallePlantillaDaoService", Proxy.newProxyInstance(ProvisionResidualAcuerdoPruebas.class.getClassLoader(),
                new Class<?>[]{ com.saa.ejb.cnt.dao.DetallePlantillaDaoService.class }, (p, m, a) -> {
                    if (m.getName().equals("selectByPlantillaYAuxiliares")) {
                        int papel = (Integer) a[1];
                        return papel == CrdLineaAsiento.PROVISION_INTERESES ? linea("PROVISION") : papel == CrdLineaAsiento.PROVISION_INTERESES_GASTO ? linea("GASTO") : null;
                    }
                    return null;
                }));
        inyecta(s, "asientoContableService", Proxy.newProxyInstance(ProvisionResidualAcuerdoPruebas.class.getClassLoader(),
                new Class<?>[]{ com.saa.ejb.cnt.service.AsientoContableService.class }, (p, m, a) -> {
                    if (m.getName().equals("generarAsiento")) {
                        @SuppressWarnings("unchecked")
                        List<DetalleAsiento> lineas = (List<DetalleAsiento>) a[5];
                        asientos.add(lineas);
                        Asiento as = new Asiento();
                        as.setCodigo(999L);
                        return as;
                    }
                    return null;
                }));

        System.out.println("1) el saldo que queda en las cuotas cerradas se reversa completo, con el origen y el id del acuerdo");
        saldos.add(new Object[]{ 11L, 1L, 10.0D });
        saldos.add(new Object[]{ 11L, 2L, 3.0D });
        saldos.add(new Object[]{ 12L, 1L, 5.0D });
        ResultadoReversoProvision r = s.reversarProvisionResidualEnCuotas(cuotas, 1L, FECHA, "CONDONACION", 55L, "usuario");
        verifica("hay asiento y el total reversado es 18 (10 + 3 + 5)", r.getIdAsiento() != null && casi(r.getTotalReversado(), 18D));
        double debeProv = 0D, haberGasto = 0D;
        for (DetalleAsiento d : asientos.get(0)) {
            if ("PROVISION".equals(d.getNumeroCuenta())) debeProv += d.getValorDebe();
            if ("GASTO".equals(d.getNumeroCuenta())) haberGasto += d.getValorHaber();
        }
        verifica("el asiento es D 1.4.99.05 (plantilla) / H gasto de provision (plantilla) por 18", casi(debeProv, 18D) && casi(haberGasto, 18D));
        double interes = 0D, mora = 0D;
        boolean origenOk = !grabados.isEmpty();
        for (MovimientoInteresCuota mov : grabados) {
            origenOk &= mov.getTipoMovimiento() == TipoMovimientoInteresCuota.REVERSO_POR_CONDONACION && "CONDONACION".equals(mov.getOrigen()) && Long.valueOf(55L).equals(mov.getIdOrigen());
            if (mov.getComponente() == 1L) interes += mov.getValor(); else mora += mov.getValor();
        }
        verifica("el libro graba MVIC tipo 9 (reverso por condonacion), origen CONDONACION e id del acuerdo: anular el acuerdo lo restituye", origenOk);
        verifica("por componente: interes 15 y mora 3", casi(interes, 15D) && casi(mora, 3D));

        System.out.println("2) sin saldo no hay asiento ni libro");
        saldos.clear();
        grabados.clear();
        asientos.clear();
        ResultadoReversoProvision vacio = s.reversarProvisionResidualEnCuotas(cuotas, 1L, FECHA, "CONDONACION", 55L, "usuario");
        verifica("sin provision residual: sin asiento y sin MVIC", vacio.getIdAsiento() == null && asientos.isEmpty() && grabados.isEmpty());

        System.out.println("3) saldo negativo o cuota sin libro: solo se reversa lo positivo");
        saldos.add(new Object[]{ 11L, 1L, -2.0D });
        saldos.add(new Object[]{ 12L, 1L, 4.0D });
        ResultadoReversoProvision solo = s.reversarProvisionResidualEnCuotas(cuotas, 1L, FECHA, "CONDONACION", 56L, "usuario");
        verifica("reversa 4 y no toca el saldo negativo", casi(solo.getTotalReversado(), 4D));

        System.out.println("4) la propiedad que enciende el paso en el acuerdo esta apagada por defecto");
        verifica("acuerdoReversaProvisionResidualActivo es false sin la propiedad", !ModoCorteCartera.acuerdoReversaProvisionResidualActivo());
        System.setProperty(ModoCorteCartera.PROPIEDAD_ACUERDO_REVERSA_PROVISION_RESIDUAL, "true");
        verifica("true con la propiedad en true", ModoCorteCartera.acuerdoReversaProvisionResidualActivo());
        System.clearProperty(ModoCorteCartera.PROPIEDAD_ACUERDO_REVERSA_PROVISION_RESIDUAL);

        System.out.println(fallos == 0 ? "TODO OK" : ("FALLARON " + fallos));
        if (fallos > 0) {
            System.exit(1);
        }
    }
}
