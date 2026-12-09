package com.saa.ejb.crd.serviceImpl;

import java.lang.reflect.Field;
import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Method;
import java.lang.reflect.Proxy;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import com.saa.basico.util.IncomeException;
import com.saa.ejb.crd.service.AjusteD206;
import com.saa.ejb.crd.service.ModoCorteCartera;
import com.saa.ejb.crd.service.dto.CierreCartera;
import com.saa.ejb.crd.service.dto.LineaAsientoCierre;
import com.saa.ejb.crd.service.dto.ResultadoControlProvision;
import com.saa.ejb.crd.service.dto.SolicitudCierreCartera;
import com.saa.ejb.crd.service.dto.SubProcesoCierre;
import com.saa.model.cnt.DetallePlantilla;
import com.saa.model.cnt.PlanCuenta;
import com.saa.rubros.CrdLineaAsiento;
import com.saa.rubros.PlantillasCredito;
import com.saa.rubros.SubProcesoCierreCartera;

/**
 * D-206 automatico (paso 14 del cierre de cartera): prueba la clase pura {@link AjusteD206}, el paso real {@code CierreCarteraServiceImpl.armaAjusteD206}
 * (por reflexion, con servicios falsos) y {@code ControlProvisionInteresServiceImpl.controlContable}. Sin base ni framework; cuentas y cifras inventadas.
 * Correr: {@code sh tools/pruebas/correr-pruebas-ajused206.sh}.
 */
public class AjusteD206Pruebas {

    private static int fallos = 0;
    /** Lo que el paso le pasa al objetivo como devengo de mora de la misma corrida (la captura el servicio falso). */
    private static Map<Long, Double> devengoCapturado = null;
    /** El ⑩ de la corrida que devuelve el DAO falso: filas {idCuota, idPrestamo, idTipo, mora}. */
    private static List<Object[]> filasMora10 = new ArrayList<Object[]>();
    private static final LocalDate CORTE = LocalDate.of(2026, 11, 30);
    private static final long PLANT_17 = 117L;
    private static final long PLANT_36 = 136L;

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

    // ---- servicios falsos ----

    private static DetallePlantilla linea(String cuenta) {
        PlanCuenta pc = new PlanCuenta();
        pc.setCodigo(Long.valueOf(Math.abs(cuenta.hashCode()) % 100000));
        pc.setCuentaContable(cuenta);
        pc.setNombre("Cuenta " + cuenta);
        DetallePlantilla d = new DetallePlantilla();
        d.setPlanCuenta(pc);
        return d;
    }

    /** Cuentas de mentira: 1402 por tipo, ingreso por tipo, una sola provision y un solo gasto. {@code sinTipo3}: el tipo 3 sin lineas. */
    private static Object plantillaDao(boolean sinTipo3) {
        return Proxy.newProxyInstance(AjusteD206Pruebas.class.getClassLoader(),
                new Class<?>[]{ com.saa.ejb.cnt.dao.DetallePlantillaDaoService.class }, (p, m, a) -> {
                    if (!m.getName().equals("selectByPlantillaYAuxiliares")) {
                        return null;
                    }
                    long plantilla = (Long) a[0];
                    int papel = (Integer) a[1];
                    int tipo = (Integer) a[2];
                    if (sinTipo3 && tipo == 3) {
                        return null;
                    }
                    if (plantilla == PLANT_17 && papel == CrdLineaAsiento.INTERES_ORDINARIO_POR_COBRAR) {
                        return linea("POR-COBRAR-" + tipo);
                    }
                    if (plantilla == PLANT_17 && papel == CrdLineaAsiento.INGRESO_INTERES_ORDINARIO) {
                        return linea("INGRESO-" + tipo);
                    }
                    if (plantilla == PLANT_36 && papel == CrdLineaAsiento.PROVISION_INTERESES) {
                        return linea("PROVISION");
                    }
                    if (plantilla == PLANT_36 && papel == CrdLineaAsiento.PROVISION_INTERESES_GASTO) {
                        return linea("GASTO-PROVISION");
                    }
                    return null;
                });
    }

    private static Object plantillaServicio() {
        return Proxy.newProxyInstance(AjusteD206Pruebas.class.getClassLoader(),
                new Class<?>[]{ com.saa.ejb.cnt.service.PlantillaService.class }, (p, m, a) -> {
                    if (m.getName().equals("codigoByAlterno")) {
                        int alterno = (Integer) a[0];
                        return alterno == PlantillasCredito.DEVENGO_INTERESES ? Long.valueOf(PLANT_17)
                                : alterno == PlantillasCredito.PROVISION_INTERESES ? Long.valueOf(PLANT_36) : null;
                    }
                    return null;
                });
    }

    /** Saldo DEUDOR por cuenta (el acreedor va en negativo). */
    private static Object cierreDao(Map<String, Double> saldos) {
        return Proxy.newProxyInstance(AjusteD206Pruebas.class.getClassLoader(),
                new Class<?>[]{ com.saa.ejb.crd.dao.CierreCarteraDaoService.class }, (p, m, a) -> {
                    if (m.getName().equals("selectMoraPorDevengarAlCorte")) {
                        return filasMora10;
                    }
                    if (m.getName().equals("selectSaldoContablePorCuenta")) {
                        String cuenta = (String) a[1];
                        List<Object[]> filas = new ArrayList<Object[]>();
                        if (saldos.containsKey(cuenta)) {
                            filas.add(new Object[]{ cuenta, Long.valueOf(1L), saldos.get(cuenta) });
                        }
                        return filas;
                    }
                    return null;
                });
    }

    private static Object libroServicio(Map<Long, double[]> objetivo) {
        return Proxy.newProxyInstance(AjusteD206Pruebas.class.getClassLoader(),
                new Class<?>[]{ com.saa.ejb.crd.service.LibroInteresArranqueService.class }, (p, m, a) -> {
                    if (m.getName().equals("objetivoDevengadoNoCobradoPorTipo")) {
                        @SuppressWarnings("unchecked")
                        Map<Long, Double> adicional = (Map<Long, Double>) a[1];
                        devengoCapturado = adicional;
                        return objetivo;
                    }
                    return null;
                });
    }

    private static void inyecta(Object destino, String campo, Object valor) throws Exception {
        Field f = destino.getClass().getDeclaredField(campo);
        f.setAccessible(true);
        f.set(destino, valor);
    }

    private static Map<Long, double[]> objetivo(double t1, double t2, double t3) {
        Map<Long, double[]> m = new HashMap<Long, double[]>();
        m.put(1L, new double[]{ t1 * 0.9D, t1 * 0.1D });
        m.put(2L, new double[]{ t2, 0D });
        m.put(3L, new double[]{ t3, 0D });
        return m;
    }

    private static Map<String, Double> saldos(double c1, double c2, double c3, double provisionAcreedor) {
        Map<String, Double> s = new HashMap<String, Double>();
        s.put("POR-COBRAR-1", c1);
        s.put("POR-COBRAR-2", c2);
        s.put("POR-COBRAR-3", c3);
        s.put("PROVISION", -provisionAcreedor);
        return s;
    }

    private static CierreCarteraServiceImpl cierre(Map<Long, double[]> objetivo, Map<String, Double> saldos, boolean sinTipo3) throws Exception {
        CierreCarteraServiceImpl c = new CierreCarteraServiceImpl();
        inyecta(c, "libroInteresArranqueService", libroServicio(objetivo));
        inyecta(c, "plantillaService", plantillaServicio());
        inyecta(c, "detallePlantillaDaoService", plantillaDao(sinTipo3));
        inyecta(c, "cierreCarteraDaoService", cierreDao(saldos));
        return c;
    }

    private static SubProcesoCierre arma(CierreCarteraServiceImpl c, CierreCartera resultado) throws Throwable {
        return arma(c, resultado, false);
    }

    private static SubProcesoCierre arma(CierreCarteraServiceImpl c, CierreCartera resultado, boolean alCorte) throws Throwable {
        SolicitudCierreCartera s = new SolicitudCierreCartera();
        s.setIdEmpresa(1L);
        s.setAnio(2026L);
        s.setMes(11L);
        Method m = CierreCarteraServiceImpl.class.getDeclaredMethod("armaAjusteD206", SolicitudCierreCartera.class, LocalDate.class, CierreCartera.class,
                boolean.class);
        m.setAccessible(true);
        try {
            return (SubProcesoCierre) m.invoke(c, s, CORTE, resultado, alCorte);
        } catch (InvocationTargetException e) {
            throw e.getCause();
        }
    }

    private static double debe(SubProcesoCierre sub, String cuenta) {
        double t = 0D;
        for (LineaAsientoCierre l : sub.getLineas()) {
            if (cuenta.equals(l.getCuenta())) {
                t += l.getDebe() != null ? l.getDebe() : 0D;
            }
        }
        return t;
    }

    private static double haber(SubProcesoCierre sub, String cuenta) {
        double t = 0D;
        for (LineaAsientoCierre l : sub.getLineas()) {
            if (cuenta.equals(l.getCuenta())) {
                t += l.getHaber() != null ? l.getHaber() : 0D;
            }
        }
        return t;
    }

    public static void main(String[] args) throws Throwable {
        System.clearProperty(ModoCorteCartera.PROPIEDAD_AJUSTE_D206_AUTOMATICO);
        System.clearProperty(ModoCorteCartera.PROPIEDAD_AJUSTE_D206_TOLERANCIA);

        System.out.println("1) clase pura: diferencia positiva y negativa por tipo, provision compartida repartida, cuadra al centavo");
        {
            List<AjusteD206.Tipo> tipos = new ArrayList<AjusteD206.Tipo>();
            tipos.add(new AjusteD206.Tipo(1L, "A1", "P", 1100D));
            tipos.add(new AjusteD206.Tipo(2L, "A2", "P", 450D));
            tipos.add(new AjusteD206.Tipo(3L, "A3", "P", 300D));
            Map<String, Double> s1402 = new HashMap<String, Double>();
            s1402.put("A1", 1000D);
            s1402.put("A2", 500D);
            s1402.put("A3", 300D);
            Map<String, Double> s149905 = new HashMap<String, Double>();
            s149905.put("P", 1500D);
            AjusteD206.Resultado r = AjusteD206.calcular(tipos, s1402, s149905, 1000D);
            double a1 = 0D, a2 = 0D, a3 = 0D, p = 0D;
            for (AjusteD206.Fila f : r.getFilas()) {
                if (f.getIdTipoPrestamo() == 1L) a1 = f.getAjuste1402();
                if (f.getIdTipoPrestamo() == 2L) a2 = f.getAjuste1402();
                if (f.getIdTipoPrestamo() == 3L) a3 = f.getAjuste1402();
                p += f.getAjuste149905();
            }
            verifica("tipo 1 sube 100, tipo 2 baja 50, tipo 3 queda igual", casi(a1, 100D) && casi(a2, -50D) && a3 == 0D);
            verifica("la provision compartida sube 350 en total y el reparto por tipo suma exacto", casi(p, 350D));
            double sumaFinal1402 = 1000D + a1 + 500D + a2 + 300D + a3;
            verifica("1.4.02 final = 1.4.99.05 final = suma de objetivos (1850)", casi(sumaFinal1402, 1850D) && casi(1500D + p, 1850D));
            verifica("sin excepcion con ajustes bajo la tolerancia", r.getExcepciones().isEmpty());
            AjusteD206.Resultado toler = AjusteD206.calcular(tipos, s1402, s149905, 60D);
            verifica("tolerancia superada: una excepcion por cuenta que la pasa (tipo 1: 100, provision: 350)", toler.getExcepciones().size() == 2);
            AjusteD206.Resultado cero = AjusteD206.calcular(tipos, s1402, s149905, 0D);
            verifica("tolerancia 0 apaga la excepcion", cero.getExcepciones().isEmpty());
            // diferencia cero: saldos = objetivo
            Map<String, Double> igual1402 = new HashMap<String, Double>();
            igual1402.put("A1", 1100D);
            igual1402.put("A2", 450D);
            igual1402.put("A3", 300D);
            Map<String, Double> igual149905 = new HashMap<String, Double>();
            igual149905.put("P", 1850D);
            AjusteD206.Resultado z = AjusteD206.calcular(tipos, igual1402, igual149905, 1000D);
            verifica("diferencia 0: no hay ajuste", !z.hayAjuste() && z.getTotalAbsoluto() == 0D);
        }

        System.out.println("2) paso real armaAjusteD206 (servicios falsos): lineas por plantilla, cuadre, saldo proyectado");
        {
            Map<Long, double[]> obj = objetivo(1100D, 450D, 300D);
            CierreCarteraServiceImpl c = cierre(obj, saldos(1000D, 500D, 300D, 1500D), false);
            CierreCartera res = new CierreCartera();
            SubProcesoCierre sub = arma(c, res);
            verifica("es el subproceso 14 fechado al corte", sub.getSubProceso() == SubProcesoCierreCartera.AJUSTE_D206 && CORTE.equals(sub.getFecha()));
            verifica("no esta omitido y cuadra (debe = haber)", !Boolean.TRUE.equals(sub.getOmitido()) && casi(sub.getTotalDebe(), sub.getTotalHaber()));
            verifica("tipo 1 sube: D por cobrar 100 / H ingreso 100", casi(debe(sub, "POR-COBRAR-1"), 100D) && casi(haber(sub, "INGRESO-1"), 100D));
            verifica("tipo 2 baja: H por cobrar 50 / D ingreso 50", casi(haber(sub, "POR-COBRAR-2"), 50D) && casi(debe(sub, "INGRESO-2"), 50D));
            verifica("tipo 3 sin ajuste: sin lineas", debe(sub, "POR-COBRAR-3") == 0D && haber(sub, "POR-COBRAR-3") == 0D);
            verifica("provision sube 350: H provision / D gasto", casi(haber(sub, "PROVISION"), 350D) && casi(debe(sub, "GASTO-PROVISION"), 350D));
            verifica("el resultado lleva el desglose (ajusteD206) con las cuentas y los tipos", res.getAjusteD206() != null
                    && res.getAjusteD206().getFilas().size() == 3 && res.getAjusteD206().getCuentas().size() == 4);
            verifica("sin excepcion (ajustes menores que la tolerancia de 1000)", res.getAdvertencias().stream().noneMatch(a -> a.startsWith("EXCEPCION D-206")));

            // recierre: tras reversar, el saldo vuelve al de antes y el paso rehace el MISMO ajuste
            CierreCarteraServiceImpl c2 = cierre(obj, saldos(1000D, 500D, 300D, 1500D), false);
            SubProcesoCierre otra = arma(c2, new CierreCartera());
            verifica("reversar + recierre rehace el mismo ajuste", casi(otra.getTotalDebe(), sub.getTotalDebe()));

            // con el ajuste ya contabilizado el paso no asienta nada (no duplica)
            CierreCarteraServiceImpl c3 = cierre(obj, saldos(1100D, 450D, 300D, 1850D), false);
            SubProcesoCierre sinAjuste = arma(c3, new CierreCartera());
            verifica("diferencia 0: el subproceso queda omitido, sin asiento", Boolean.TRUE.equals(sinAjuste.getOmitido()) && sinAjuste.getLineas().isEmpty());

            // saldo proyectado: otra linea de la corrida (7) fechada al corte sube la provision 200; una del dia 1 del mes siguiente NO cuenta
            CierreCartera conOtros = new CierreCartera();
            SubProcesoCierre siete = new SubProcesoCierre();
            siete.setSubProceso(Long.valueOf(SubProcesoCierreCartera.PROVISION_INTERESES));
            siete.setFecha(CORTE);
            siete.setOmitido(Boolean.FALSE);
            LineaAsientoCierre h = new LineaAsientoCierre();
            h.setCuenta("PROVISION");
            h.setDebe(0D);
            h.setHaber(200D);
            siete.getLineas().add(h);
            SubProcesoCierre cuatro = new SubProcesoCierre();
            cuatro.setSubProceso(Long.valueOf(SubProcesoCierreCartera.DEVENGO_INTERESES));
            cuatro.setFecha(CORTE.plusDays(1));
            cuatro.setOmitido(Boolean.FALSE);
            LineaAsientoCierre d = new LineaAsientoCierre();
            d.setCuenta("POR-COBRAR-1");
            d.setDebe(999D);
            d.setHaber(0D);
            cuatro.getLineas().add(d);
            conOtros.getSubProcesos().add(siete);
            conOtros.getSubProcesos().add(cuatro);
            SubProcesoCierre proy = arma(cierre(obj, saldos(1000D, 500D, 300D, 1500D), false), conOtros);
            verifica("la provision proyectada incluye el ⑦ de la corrida: sube 150, no 350", casi(haber(proy, "PROVISION"), 150D));
            verifica("lo fechado el dia 1 del mes siguiente no entra al saldo al corte (tipo 1 sigue subiendo 100)", casi(debe(proy, "POR-COBRAR-1"), 100D));

            // tolerancia superada: se asienta igual y queda la excepcion
            System.setProperty(ModoCorteCartera.PROPIEDAD_AJUSTE_D206_TOLERANCIA, "60");
            CierreCartera conExc = new CierreCartera();
            SubProcesoCierre subExc = arma(cierre(obj, saldos(1000D, 500D, 300D, 1500D), false), conExc);
            verifica("tolerancia superada: el asiento se emite igual", !Boolean.TRUE.equals(subExc.getOmitido()) && !subExc.getLineas().isEmpty());
            verifica("y queda como EXCEPCION D-206 en las advertencias (para CRCTOBSR y el endpoint)",
                    conExc.getAdvertencias().stream().filter(a -> a.startsWith("EXCEPCION D-206")).count() == 2);
            System.clearProperty(ModoCorteCartera.PROPIEDAD_AJUSTE_D206_TOLERANCIA);

            // tipo sin lineas de plantilla: con objetivo es error con mensaje; sin objetivo se omite
            try {
                arma(cierre(obj, saldos(1000D, 500D, 300D, 1500D), true), new CierreCartera());
                verifica("tipo con objetivo y sin lineas de plantilla: debe fallar", false);
            } catch (IncomeException e) {
                verifica("tipo con objetivo y sin lineas de plantilla: falla con mensaje que dice cual", e.getMessage().contains("tipo de prestamo 3"));
            }
            Map<Long, double[]> sinTres = objetivo(1100D, 450D, 0D);
            SubProcesoCierre sub3 = arma(cierre(sinTres, saldos(1000D, 500D, 0D, 1500D), true), new CierreCartera());
            verifica("tipo sin lineas y sin objetivo: se ignora", !sub3.getLineas().isEmpty());
        }

        System.out.println("2b) el ⑩ de la misma corrida llega al objetivo (tope de mora): igual que el ⑦, y solo al corte");
        {
            Map<Long, double[]> obj = objetivo(1100D, 450D, 300D);
            filasMora10 = new ArrayList<Object[]>();
            filasMora10.add(new Object[]{ 501L, 77L, 1L, 12.344D });
            filasMora10.add(new Object[]{ 502L, 77L, 1L, 7.5D });
            filasMora10.add(new Object[]{ 503L, 88L, 2L, 3D });
            devengoCapturado = null;
            arma(cierre(obj, saldos(1000D, 500D, 300D, 1500D), false), new CierreCartera(), true);
            verifica("al corte el objetivo recibe el devengo del ⑩ de la corrida, por prestamo y sumado", devengoCapturado != null && devengoCapturado.size() == 2
                    && casi(devengoCapturado.get(77L), 19.84D) && casi(devengoCapturado.get(88L), 3D));
            devengoCapturado = null;
            arma(cierre(obj, saldos(1000D, 500D, 300D, 1500D), false), new CierreCartera(), false);
            verifica("fuera del modo al corte (y sin saa.cartera.devengoMoraCierre) no lo recibe: mapa vacio", devengoCapturado != null && devengoCapturado.isEmpty());
            System.setProperty("saa.cartera.devengoMoraCierre", "true");
            devengoCapturado = null;
            arma(cierre(obj, saldos(1000D, 500D, 300D, 1500D), false), new CierreCartera(), false);
            verifica("con saa.cartera.devengoMoraCierre = true tambien lo recibe (la misma condicion del ⑩ y del ⑦)", devengoCapturado != null && devengoCapturado.size() == 2);
            System.clearProperty("saa.cartera.devengoMoraCierre");
            filasMora10 = new ArrayList<Object[]>();
        }

        System.out.println("2c) el objetivo REAL (LibroInteresArranqueServiceImpl) con el tope de mora suma el devengo del ⑩ de la corrida a la mora contabilizada");
        {
            LibroInteresArranqueServiceImpl libro = new LibroInteresArranqueServiceImpl();
            com.saa.model.crd.TipoPrestamo tp = new com.saa.model.crd.TipoPrestamo();
            tp.setCodigo(1L);
            com.saa.model.crd.Producto pd = new com.saa.model.crd.Producto();
            pd.setTipoPrestamo(tp);
            com.saa.model.crd.Prestamo pr = new com.saa.model.crd.Prestamo();
            pr.setCodigo(77L);
            pr.setProducto(pd);
            pr.setIdEstado(2L);
            com.saa.model.crd.DetallePrestamo cuota = new com.saa.model.crd.DetallePrestamo();
            cuota.setCodigo(900L);
            cuota.setPrestamo(pr);
            cuota.setEstado(2L);
            cuota.setInteres(100D);
            cuota.setInteresVencido(0D);
            cuota.setCapital(1000D);
            cuota.setFechaVencimiento(java.time.LocalDateTime.of(2026, 10, 15, 0, 0));
            inyecta(libro, "detallePrestamoDaoService", Proxy.newProxyInstance(AjusteD206Pruebas.class.getClassLoader(),
                    new Class<?>[]{ com.saa.ejb.crd.dao.DetallePrestamoDaoService.class }, (p0, m, a) ->
                            m.getName().equals("selectCuotasProvisionablesAlCorte") ? new ArrayList<com.saa.model.crd.DetallePrestamo>(List.of(cuota)) : null));
            inyecta(libro, "pagoPrestamoDaoService", Proxy.newProxyInstance(AjusteD206Pruebas.class.getClassLoader(),
                    new Class<?>[]{ com.saa.ejb.crd.dao.PagoPrestamoDaoService.class }, (p0, m, a) ->
                            m.getName().equals("selectDatosPagosVigentesAlCorte") ? new ArrayList<Object[]>() : null));
            inyecta(libro, "declaracionPlazoVencidoDaoService", Proxy.newProxyInstance(AjusteD206Pruebas.class.getClassLoader(),
                    new Class<?>[]{ com.saa.ejb.crd.dao.DeclaracionPlazoVencidoDaoService.class }, (p0, m, a) ->
                            m.getName().equals("selectFechaCorteVivaByPrestamos") ? new HashMap<Long, LocalDate>() : null));
            inyecta(libro, "procesoMoraPrestamoService", Proxy.newProxyInstance(AjusteD206Pruebas.class.getClassLoader(),
                    new Class<?>[]{ com.saa.ejb.crd.service.ProcesoMoraPrestamoService.class }, (p0, m, a) -> {
                        if (m.getName().equals("tasaDiariaDelPrestamo")) {
                            return 0.0003D;
                        }
                        if (m.getName().equals("calcularMoraCuota")) {
                            return 50D;
                        }
                        return null;
                    }));
            // La mora contabilizada pendiente del prestamo 77 es 30; con el devengo adicional del ⑩ el DAO real le suma ese valor ANTES del piso en cero.
            inyecta(libro, "movimientoInteresCuotaDaoService", Proxy.newProxyInstance(AjusteD206Pruebas.class.getClassLoader(),
                    new Class<?>[]{ com.saa.ejb.crd.dao.MovimientoInteresCuotaDaoService.class }, (p0, m, a) -> {
                        if (m.getName().equals("selectMoraContabilizadaPendientePorPrestamo")) {
                            Map<Long, Double> r = new HashMap<Long, Double>();
                            double adicional = a.length > 1 && a[1] != null ? ((Map<Long, Double>) a[1]).getOrDefault(77L, 0D) : 0D;
                            r.put(77L, 30D + adicional);
                            return r;
                        }
                        if (m.getName().equals("selectCuotaRespaldoMoraPorPrestamo")) {
                            return new HashMap<Long, Long>();
                        }
                        return null;
                    }));
            System.setProperty(ModoCorteCartera.PROPIEDAD_TOPE_PROVISION_MORA_DESDE, "2026-01-01");
            Map<Long, double[]> sinAdicional = libro.objetivoDevengadoNoCobradoPorTipo(CORTE, null);
            Map<Long, Double> adicional = new HashMap<Long, Double>();
            adicional.put(77L, 12D);
            Map<Long, double[]> conAdicional = libro.objetivoDevengadoNoCobradoPorTipo(CORTE, adicional);
            System.clearProperty(ModoCorteCartera.PROPIEDAD_TOPE_PROVISION_MORA_DESDE);
            verifica("sin el devengo del ⑩ el tope es 30 (mora del objetivo 30, interes 100)", casi(sinAdicional.get(1L)[1], 30D) && casi(sinAdicional.get(1L)[0], 100D));
            verifica("con el devengo del ⑩ de la corrida (12) el tope es 42: el objetivo ya lo ve", casi(conAdicional.get(1L)[1], 42D));
            verifica("el interes no cambia", casi(conAdicional.get(1L)[0], 100D));
        }

        System.out.println("3) propiedad apagada por defecto");
        verifica("ajusteD206Activo es false sin la propiedad", !ModoCorteCartera.ajusteD206Activo());
        System.setProperty(ModoCorteCartera.PROPIEDAD_AJUSTE_D206_AUTOMATICO, "true");
        verifica("true con la propiedad en true", ModoCorteCartera.ajusteD206Activo());
        System.clearProperty(ModoCorteCartera.PROPIEDAD_AJUSTE_D206_AUTOMATICO);
        verifica("tolerancia por defecto 1000.00", casi(ModoCorteCartera.ajusteD206Tolerancia(), 1000D));
        System.setProperty(ModoCorteCartera.PROPIEDAD_AJUSTE_D206_TOLERANCIA, "no-es-numero");
        verifica("tolerancia mal escrita cae al defecto", casi(ModoCorteCartera.ajusteD206Tolerancia(), 1000D));
        System.clearProperty(ModoCorteCartera.PROPIEDAD_AJUSTE_D206_TOLERANCIA);

        System.out.println("4) controlContable (linea del control de cierre de periodo): OK si cuadra, ERROR si no, sin libro ni devengo completo");
        {
            ControlProvisionInteresServiceImpl cp = new ControlProvisionInteresServiceImpl();
            inyecta(cp, "plantillaService", plantillaServicio());
            inyecta(cp, "detallePlantillaDaoService", plantillaDao(false));
            inyecta(cp, "cierreCarteraDaoService", cierreDao(saldos(1000D, 500D, 300D, 1800D)));
            ResultadoControlProvision ok = cp.controlContable(1L, CORTE);
            verifica("aplica y cuadra: 1.4.02 1800 = 1.4.99.05 1800", ok.isAplica() && ok.isCuadra() && casi(ok.getDifTotal(), 0D));
            verifica("un grupo (los 3 tipos comparten la provision) y 3 tipos", ok.getPorGrupo().size() == 1 && ok.getPorTipo().size() == 3);
            inyecta(cp, "cierreCarteraDao" + "Service", cierreDao(saldos(1000D, 500D, 300D, 1500D)));
            ResultadoControlProvision mal = cp.controlContable(1L, CORTE);
            verifica("no cuadra: diferencia 300 y excepcion con el asiento que falta", !mal.isCuadra() && casi(mal.getDifTotal(), 300D)
                    && !mal.getExcepciones().isEmpty());
        }

        System.out.println(fallos == 0 ? "TODO OK" : ("FALLARON " + fallos));
        if (fallos > 0) {
            System.exit(1);
        }
    }
}
