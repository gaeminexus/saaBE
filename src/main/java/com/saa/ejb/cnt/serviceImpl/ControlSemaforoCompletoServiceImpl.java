package com.saa.ejb.cnt.serviceImpl;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import com.saa.ejb.cnt.dao.DetallePlantillaDaoService;
import com.saa.ejb.cnt.estadofinanciero.DatosEstadoFinanciero;
import com.saa.ejb.cnt.estadofinanciero.FilaEstadoFinanciero;
import com.saa.ejb.cnt.estadofinanciero.SolicitudEstadoFinanciero;
import com.saa.ejb.cnt.estructura.DefinicionEstructura;
import com.saa.ejb.cnt.estructura.LineaEstructura;
import com.saa.ejb.cnt.estructura.ReglaCuentaRenglon;
import com.saa.ejb.cnt.estructura.RenglonEstructura;
import com.saa.ejb.cnt.estructura.SaldoCuenta;
import com.saa.ejb.cnt.estructura.ResultadoEstructura;
import com.saa.ejb.cnt.estructura.SolicitudEstructura;
import com.saa.ejb.cnt.flujo.FlujoCajaMes;
import com.saa.ejb.cnt.flujo.LineaFlujo;
import com.saa.ejb.cnt.flujo.ResultadoFlujoEfectivo;
import com.saa.ejb.cnt.flujo.SolicitudFlujoEfectivo;
import com.saa.ejb.cnt.service.ComparacionesSemaforo;
import com.saa.ejb.cnt.service.ControlSemaforoCompletoService;
import com.saa.ejb.cnt.service.EstadoFinancieroOficialService;
import com.saa.ejb.cnt.service.RenglonesDesdeEstado;
import com.saa.ejb.cnt.service.TempReportesService;
import com.saa.ejb.cnt.service.FlujoEfectivoService;
import com.saa.ejb.cnt.service.PlantillaService;
import com.saa.ejb.cnt.service.dto.ControlCierre;
import com.saa.ejb.rpr.service.ResumenFinancieroCarteraService;
import com.saa.ejb.rpr.service.dto.LineaResumenFinanciero;
import com.saa.ejb.rpr.service.dto.ResumenFinancieroCartera;
import com.saa.model.cnt.DetallePlantilla;
import com.saa.rubros.PlantillasContabilidad;

import jakarta.ejb.EJB;
import jakarta.ejb.Stateless;
import jakarta.ejb.TransactionAttribute;
import jakarta.ejb.TransactionAttributeType;
import jakarta.persistence.EntityManager;
import jakarta.persistence.PersistenceContext;
import jakarta.persistence.Query;

/** N-13: ver {@link ControlSemaforoCompletoService}. */
@Stateless
public class ControlSemaforoCompletoServiceImpl implements ControlSemaforoCompletoService {

    /** Propiedades (sin valor por defecto) con el codigo alterno del reporte de /esfo que es el estado de situacion y, opcional, el de resultados. */
    static final String PROPIEDAD_ALTERNO_SITUACION = "saa.esfo.alternoSituacion";
    static final String PROPIEDAD_ALTERNO_RESULTADOS = "saa.esfo.alternoResultados";
    /** Longitud maxima de codigo del B17 que compara (el nivel maximo por defecto de /esfo es 6 digitos). */
    static final int MAX_DIGITOS = 6;
    /** Fix esfo-b: nivel maximo del /esfo al leer por cuenta (todas las hojas del plan; 6 digitos dejaba cuentas mas profundas dentro de su padre). */
    static final int NIVEL_CUENTAS = 20;
    /** N-13b: con {@code true}, CJBM_VS_B17_G44 sale en ERROR (y lo toma el candado) cuando las tres cifras difieren; sin ella, ADVERTENCIA. */
    static final String PROPIEDAD_CJBM_NIVEL_ERROR = "saa.semaforo.cjbmNivelError";
    /** Fix 1130c: con {@code true}, ESFO_VS_B17 sale en ERROR (y lo toma el candado) cuando hay renglones distintos; sin ella (por defecto), ADVERTENCIA. */
    static final String PROPIEDAD_ESFO_NIVEL_ERROR = "saa.semaforo.esfoNivelError";
    private static final int MAXIMO_LISTADAS = 12;

    @PersistenceContext
    EntityManager em;

    @EJB private EstadoFinancieroOficialService estadoFinancieroOficialService;
    @EJB private TempReportesService tempReportesService;
    @EJB private com.saa.ejb.cnt.dao.TempReportesDaoService tempReportesDaoService;
    @EJB private FlujoEfectivoService flujoEfectivoService;
    @EJB private ResumenFinancieroCarteraService resumenFinancieroCarteraService;
    @EJB private PlantillaService plantillaService;
    @EJB private DetallePlantillaDaoService detallePlantillaDaoService;

    // ------------------------------------------------------------------------------------------------ B17 (misma fuente que L-7)

    /** Renglones del B17 de produccion (preliminar, el mismo generador de /esrp/archivo y de L-7) que van al archivo: codigo -> valor. */
    private Map<String, BigDecimal> b17(Long idEmpresa, LocalDate corte) throws Throwable {
        SolicitudEstructura s = new SolicitudEstructura();
        s.setEmpresa(idEmpresa);
        s.setCodigoEstructura("B17");
        s.setFechaCorte(corte);
        s.setPreliminar(Boolean.TRUE);
        ResultadoEstructura r = tempReportesService.calculaRenglones(s.aParametrosBalance());
        Map<String, BigDecimal> m = new LinkedHashMap<String, BigDecimal>();
        for (LineaEstructura l : r.getLineas()) {
            if (l.isVaEnArchivo() && l.getCodigo() != null && l.getValor() != null) {
                m.put(l.getCodigo().trim(), l.getValor());
            }
        }
        return m;
    }

    private static ControlCierre noSeMide(String grupo, String codigo, String descripcion, String motivo) {
        ControlCierre c = new ControlCierre(grupo, codigo, descripcion);
        c.setEstado(ControlCierre.ADVERTENCIA);
        c.setDetalle("No se pudo medir: " + motivo);
        return c;
    }

    private static String mensaje(Throwable e) {
        return e.getMessage() != null ? e.getMessage() : e.getClass().getSimpleName();
    }

    // ------------------------------------------------------------------------------------------------ 1. /esfo = B17

    @Override
    @TransactionAttribute(TransactionAttributeType.REQUIRES_NEW)
    public ControlCierre controlEstadosVsB17(Long idEmpresa, LocalDate corte) {
        String desc = "Estados financieros (/esfo) = B17 del mes, renglon por renglon";
        try {
            Long alternoSituacion = alterno(PROPIEDAD_ALTERNO_SITUACION);
            if (alternoSituacion == null) {
                return noSeMide("B17_G", "ESFO_VS_B17", desc, "defina la propiedad " + PROPIEDAD_ALTERNO_SITUACION
                        + " con el codigo alterno del reporte de /esfo que es el estado de situacion (y, si aplica, " + PROPIEDAD_ALTERNO_RESULTADOS + " para el de resultados).");
            }
            Map<String, BigDecimal> b17 = b17(idEmpresa, corte);
            // Fix esfo-b: el estado se arma POR CUENTA (nivel maximo = hojas del plan) y se reagrupa con la MISMA asignacion cuenta -> renglon que usa el B17
            // (reglas de CNT.CRRP + mapeo automatico, CalculadorEstructura); antes se agrupaba por el codigo del plan del SAA y 2.5.08/2.5.09, que el B17 manda al 2502, no sumaban.
            Map<String, BigDecimal> estadoPorCuenta = new LinkedHashMap<String, BigDecimal>();
            List<String> prefijos = new ArrayList<String>(Arrays.asList("1", "2", "3"));
            estadoPorCuenta(idEmpresa, corte, alternoSituacion, estadoPorCuenta);
            StringBuilder resumen = new StringBuilder("Situacion");
            Long alternoResultados = alterno(PROPIEDAD_ALTERNO_RESULTADOS);
            if (alternoResultados != null) {
                estadoPorCuenta(idEmpresa, corte, alternoResultados, estadoPorCuenta);
                prefijos.add("4");
                prefijos.add("5");
                resumen.append(" y resultados");
            }
            ComparacionesSemaforo.ResultadoEstado total = comparaPorRenglon(idEmpresa, corte, estadoPorCuenta, b17, prefijos);
            resumen.append(": ").append(estadoPorCuenta.size()).append(" cuentas reagrupadas por el mapeo del B17, ").append(total.comparados).append(" renglones comparados");
            ControlCierre c = new ControlCierre("B17_G", "ESFO_VS_B17", desc);
            c.setValor(Double.valueOf(total.diferencias.size()));
            c.setEsperado(Double.valueOf(0));
            c.setDiferencia(Double.valueOf(total.diferencias.size()));
            if (total.comparados == 0) {
                c.setEstado(ControlCierre.ADVERTENCIA);
                c.setDetalle("No se pudo medir: el estado de /esfo no trajo ningun renglon comparable con el B17 (revise el alterno configurado).");
            } else if (total.diferencias.isEmpty()) {
                c.setEstado(ControlCierre.OK);
                c.setDetalle(resumen + " al " + corte + ", todos iguales al B17.");
            } else {
                boolean nivelError = Boolean.getBoolean(PROPIEDAD_ESFO_NIVEL_ERROR);
                c.setEstado(ComparacionesSemaforo.estadoEsfoConDiferencias(nivelError).equals("ERROR") ? ControlCierre.ERROR : ControlCierre.ADVERTENCIA);
                c.setDetalle(total.diferencias.size() + " renglon(es) del estado distinto(s) del B17 al " + corte + " (" + resumen + "): "
                        + ComparacionesSemaforo.textoDiferencias(total.diferencias, MAXIMO_LISTADAS) + "."
                        + (nivelError ? "" : " (ADVERTENCIA, no bloquea el cierre: el /esfo acumulado toma el saldo anterior de la ultima mayorizacion y el B17 suma los asientos; si la mayorizacion esta desactualizada difieren."
                                + " Con " + PROPIEDAD_ESFO_NIVEL_ERROR + "=true sale en ERROR. Diagnostico: docs/logica-negocio/cnt/esfo-diagnostico-mayorizacion.sql.)"));
            }
            return c;
        } catch (Throwable e) {
            return noSeMide("B17_G", "ESFO_VS_B17", desc, mensaje(e));
        }
    }

    /** Fix esfo-b: el estado de /esfo por CUENTA (hojas del plan: nivel maximo alto) acumulado al corte, columna C. Agrega a {@code destino}. */
    private void estadoPorCuenta(Long idEmpresa, LocalDate corte, Long alterno, Map<String, BigDecimal> destino) throws Throwable {
        SolicitudEstadoFinanciero s = new SolicitudEstadoFinanciero();
        s.setEmpresa(idEmpresa);
        s.setCodigoAlterno(alterno);
        s.setFechaInicio(LocalDate.of(corte.getYear(), 1, 1));
        s.setFechaFin(corte);
        s.setNivelMaximo(Integer.valueOf(NIVEL_CUENTAS));
        s.setEliminarSaldosCero(Boolean.FALSE);
        s.setComparativo(SolicitudEstadoFinanciero.COMPARATIVO_NINGUNO);
        DatosEstadoFinanciero d = estadoFinancieroOficialService.datos(s);
        for (FilaEstadoFinanciero f : d.getFilas()) {
            if (FilaEstadoFinanciero.CUENTA.equals(f.getTipoFila()) && f.getCuenta() != null && f.getValorC() != null) {
                destino.put(f.getCuenta(), f.getValorC());
            }
        }
    }

    /** Fix esfo-b: reagrupa el estado por cuenta con el mapeo del B17 ({@link RenglonesDesdeEstado}) y lo compara renglon por renglon con el B17 generado. */
    private ComparacionesSemaforo.ResultadoEstado comparaPorRenglon(Long idEmpresa, LocalDate corte, Map<String, BigDecimal> estadoPorCuenta,
            Map<String, BigDecimal> b17, List<String> prefijos) throws Throwable {
        DefinicionEstructura def = tempReportesService.definicionRenglones(idEmpresa, "B17");
        List<RenglonEstructura> renglones = tempReportesService.renglonesVigentes(def.getCodigoReporte(), corte);
        List<ReglaCuentaRenglon> reglas = tempReportesService.reglasVigentes(def.getCodigoReporte(), corte);
        Map<String, Integer> naturaleza = new LinkedHashMap<String, Integer>();
        for (SaldoCuenta sc : tempReportesDaoService.selectSaldosPorCuenta(idEmpresa, null, corte)) {
            naturaleza.put(sc.getCuenta(), Integer.valueOf(sc.getNaturaleza()));
        }
        Map<String, BigDecimal> delEstado = RenglonesDesdeEstado.calcular(def, renglones, reglas, estadoPorCuenta, naturaleza, corte);
        Map<String, BigDecimal> b17Comparable = new LinkedHashMap<String, BigDecimal>();
        for (String codigo : RenglonesDesdeEstado.codigosComparables(renglones)) {
            if (b17.containsKey(codigo)) {
                b17Comparable.put(codigo, b17.get(codigo));
            }
        }
        return ComparacionesSemaforo.compararEstado(delEstado, b17Comparable, NIVEL_CUENTAS, prefijos);
    }

    private static Long alterno(String propiedad) {
        String v = System.getProperty(propiedad);
        if (v == null || v.trim().isEmpty()) {
            return null;
        }
        try {
            return Long.valueOf(v.trim());
        } catch (NumberFormatException e) {
            return null;
        }
    }

    // ------------------------------------------------------------------------------------------------ 2. flujo

    @Override
    @TransactionAttribute(TransactionAttributeType.REQUIRES_NEW)
    public ControlCierre controlFlujoVsB17(Long idEmpresa, LocalDate corte) {
        String desc = "Flujo de efectivo: caja final del indirecto = caja final del directo = grupo 11 del B17";
        try {
            // El MISMO generador de C38 (FlujoEfectivoService), preliminar: no se recalcula nada aqui.
            SolicitudFlujoEfectivo s = new SolicitudFlujoEfectivo();
            s.setEmpresa(idEmpresa);
            s.setAnio(Integer.valueOf(corte.getYear()));
            s.setMes(Integer.valueOf(corte.getMonthValue()));
            s.setPeriodo(SolicitudFlujoEfectivo.PERIODO_MES);
            s.setPreliminar(Boolean.TRUE);
            s.setIncluirDirecto(Boolean.TRUE);
            ResultadoFlujoEfectivo r = flujoEfectivoService.generar(s);
            LineaFlujo cajaFinal = r.linea("FE51");
            BigDecimal indirecto = cajaFinal != null ? cajaFinal.getValor() : null;
            BigDecimal directo = null;
            if (!r.getFlujoCaja().isEmpty()) {
                FlujoCajaMes ultimo = r.getFlujoCaja().get(r.getFlujoCaja().size() - 1);
                directo = ultimo.getSaldoFinal();
            }
            BigDecimal grupo11 = b17(idEmpresa, corte).get("11");
            if (indirecto == null || directo == null || grupo11 == null) {
                return noSeMide("B17_G", "FLUJO_VS_B17", desc, "falta una de las tres cifras (indirecto " + indirecto + ", directo " + directo + ", grupo 11 del B17 " + grupo11 + ").");
            }
            ControlCierre c = new ControlCierre("B17_G", "FLUJO_VS_B17", desc);
            c.setValor(indirecto.doubleValue());
            c.setEsperado(grupo11.doubleValue());
            c.setDiferencia(ComparacionesSemaforo.mayorDiferencia(indirecto, directo, grupo11).doubleValue());
            int erroresGenerador = r.contarErrores();
            String cifras = "Indirecto (FE51) " + indirecto.setScale(2, java.math.RoundingMode.HALF_UP) + "; directo (saldo final del mes) " + directo.setScale(2, java.math.RoundingMode.HALF_UP)
                    + "; grupo 11 del B17 " + grupo11.setScale(2, java.math.RoundingMode.HALF_UP) + " al " + corte + ".";
            if (ComparacionesSemaforo.tresIguales(indirecto, directo, grupo11) && erroresGenerador == 0) {
                c.setEstado(ControlCierre.OK);
                c.setDetalle(cifras);
            } else {
                c.setEstado(ControlCierre.ERROR);
                c.setDetalle(cifras + (ComparacionesSemaforo.tresIguales(indirecto, directo, grupo11) ? "" : " Las tres cifras deben ser iguales.")
                        + (erroresGenerador > 0 ? " El generador del flujo (C38) reporta " + erroresGenerador + " control(es) en ERROR: revise /flef/generar." : ""));
            }
            return c;
        } catch (Throwable e) {
            return noSeMide("B17_G", "FLUJO_VS_B17", desc, mensaje(e));
        }
    }

    // ------------------------------------------------------------------------------------------------ 3. CPRM / CCPM

    @Override
    @TransactionAttribute(TransactionAttributeType.REQUIRES_NEW)
    public List<ControlCierre> controlesInformesVsB17YG(Long idEmpresa, LocalDate corte) {
        List<ControlCierre> out = new ArrayList<ControlCierre>();
        String descCprm = "CPRM (aportes) = 2.1 del B17 = G42";
        String descCcpm = "CCPM (cartera bruta) = 13 - 1399 del B17 = G48";
        try {
            Long ejcc = ultimo("SELECT MAX(EJCCCDGO) FROM RPR.EJCC WHERE EJCCANOO = :a AND EJCCMESS = :m", corte);
            if (ejcc == null) {
                out.add(noSeMide("B17_G", "CPRM_VS_B17_G42", descCprm, "no hay una ejecucion de los informes mensuales de cartera (CPRM/CJBM/CCPM, RPR.EJCC) de " + corte.getYear() + "-" + corte.getMonthValue() + "."));
                out.add(noSeMide("B17_G", "CCPM_VS_B17_G48", descCcpm, "no hay una ejecucion de los informes mensuales de cartera (CPRM/CJBM/CCPM, RPR.EJCC) de " + corte.getYear() + "-" + corte.getMonthValue() + "."));
                return out;
            }
            ResumenFinancieroCartera resumen = resumenFinancieroCarteraService.armar(ejcc, idEmpresa);
            Map<String, BigDecimal> b17 = b17(idEmpresa, corte);
            BigDecimal cprm = valorTotal(resumen, "9.", "Total aportes");
            BigDecimal ccpm = valorTotal(resumen, "4.", "Total cartera bruta");
            Long ejrdG42 = ultimo("SELECT MAX(d.EJRDCDGO) FROM RPR.EJRD d JOIN RPR.EJRC c ON c.EJRCCDGO = d.EJRCCDGO WHERE c.EJRCANOO = :a AND c.EJRCMESS = :m AND d.EJRDTPRP = 'G42' AND d.EJRDESTD = 1", corte);
            Long ejrdG48 = ultimo("SELECT MAX(d.EJRDCDGO) FROM RPR.EJRD d JOIN RPR.EJRC c ON c.EJRCCDGO = d.EJRCCDGO WHERE c.EJRCANOO = :a AND c.EJRCMESS = :m AND d.EJRDTPRP = 'G48' AND d.EJRDESTD = 1", corte);
            BigDecimal g42 = ejrdG42 == null ? null : suma("SELECT SUM(NVL(CG42SAPP,0) + NVL(CG42SAPE,0) + NVL(CG42SAVL,0) + NVL(CG42RNDM,0)) FROM RPR.CG42 WHERE CG42EJRD = :e", ejrdG42);
            BigDecimal g48 = ejrdG48 == null ? null : suma("SELECT SUM(NVL(CG48VPVN,0) + NVL(CG48VLVN,0)) FROM RPR.CG48 WHERE CG48EJRD = :e", ejrdG48);
            String avisoDesactualizada = resumen.isDesactualizada() ? " (la ejecucion " + ejcc + " de los informes esta desactualizada: " + resumen.getAviso() + ")" : "";
            out.add(tresCifras("CPRM_VS_B17_G42", descCprm, "CPRM (ejecucion " + ejcc + ")", cprm, "B17 renglon 21", b17.get("21"), "G42", g42, corte, avisoDesactualizada));
            BigDecimal b17Bruta = b17.get("13") == null ? null : ComparacionesSemaforo.carteraBrutaB17(b17.get("13"), b17.get("1399"));
            out.add(tresCifras("CCPM_VS_B17_G48", descCcpm, "CCPM (ejecucion " + ejcc + ")", ccpm, "B17 13 - 1399", b17Bruta, "G48", g48, corte, avisoDesactualizada));
        } catch (Throwable e) {
            out.clear();
            out.add(noSeMide("B17_G", "CPRM_VS_B17_G42", descCprm, mensaje(e)));
            out.add(noSeMide("B17_G", "CCPM_VS_B17_G48", descCcpm, mensaje(e)));
        }
        return out;
    }

    // ------------------------------------------------------------------------------------------------ 4. CJBM = cuenta de jubilados = G44

    @Override
    @TransactionAttribute(TransactionAttributeType.REQUIRES_NEW)
    public ControlCierre controlJubiladosVsG44(Long idEmpresa, LocalDate corte) {
        System.out.println("Ingresa al metodo controlJubiladosVsG44 de ControlSemaforoCompletoService - empresa: " + idEmpresa + " - corte: " + corte);
        final String codigo = "CJBM_VS_B17_G44";
        final String desc = "Cuenta de jubilados (plantilla " + PlantillasContabilidad.CUENTAS_CONTROL_SEMAFORO + ") = CJBM = G44";
        try {
            // 1. La cuenta, por plantilla (papel 1). Nunca un numero en el codigo.
            Long idPlantilla = plantillaService.codigoByAlterno(PlantillasContabilidad.CUENTAS_CONTROL_SEMAFORO, idEmpresa);
            if (idPlantilla == null || idPlantilla.longValue() == 0L) {
                return noSeMide("B17_G", codigo, desc, "no existe la plantilla contable con codigo alterno " + PlantillasContabilidad.CUENTAS_CONTROL_SEMAFORO
                        + " (cuentas de control del semaforo) para la empresa " + idEmpresa + ". Correr docs/logica-negocio/cnt/sql/417_PLANTILLA_CUENTAS_CONTROL_SEMAFORO.sql.");
            }
            DetallePlantilla linea = detallePlantillaDaoService.selectByPlantillaYAuxiliares(idPlantilla, PlantillasContabilidad.CONTROL_CUENTA_JUBILADOS, 0);
            if (linea == null || linea.getPlanCuenta() == null || linea.getPlanCuenta().getCuentaContable() == null) {
                return noSeMide("B17_G", codigo, desc, "la plantilla " + PlantillasContabilidad.CUENTAS_CONTROL_SEMAFORO + " no define la cuenta del papel "
                        + PlantillasContabilidad.CONTROL_CUENTA_JUBILADOS + " (cuenta de jubilados).");
            }
            String cuenta = linea.getPlanCuenta().getCuentaContable().trim();

            // 2. Las tres cifras: saldo acreedor al corte de la cuenta y sus hijas (asientos 1 y 3), total CJBM y total G44.
            Query qc = em.createNativeQuery(" SELECT SUM(NVL(d.DTASDBEE, 0)) - SUM(NVL(d.DTASHBRR, 0)) FROM CNT.DTAS d JOIN CNT.ASNT a ON a.ASNTCDGO = d.ASNTCDGO "
                    + " WHERE a.PJRQCDGO = :empresa AND a.ASNTESTD IN (1, 3) AND a.ASNTFCHA < :corteSig AND d.DTASCNTA LIKE :cuenta");
            qc.setParameter("empresa", idEmpresa);
            qc.setParameter("corteSig", java.sql.Date.valueOf(corte.plusDays(1)));
            qc.setParameter("cuenta", cuenta + "%");
            Object o = qc.getSingleResult();
            BigDecimal contable = ComparacionesSemaforo.saldoAcreedor(o == null ? null : new BigDecimal(o.toString())).setScale(2, java.math.RoundingMode.HALF_UP);

            Long ejcc = ultimo("SELECT MAX(EJCCCDGO) FROM RPR.EJCC WHERE EJCCANOO = :a AND EJCCMESS = :m", corte);
            if (ejcc == null) {
                return noSeMide("B17_G", codigo, desc, "no hay una ejecucion de los informes mensuales de cartera (CPRM/CJBM/CCPM, RPR.EJCC) de " + corte.getYear() + "-" + corte.getMonthValue() + ".");
            }
            Long ejrdG44 = ultimo("SELECT MAX(d.EJRDCDGO) FROM RPR.EJRD d JOIN RPR.EJRC c ON c.EJRCCDGO = d.EJRCCDGO WHERE c.EJRCANOO = :a AND c.EJRCMESS = :m AND d.EJRDTPRP = 'G44' AND d.EJRDESTD = 1", corte);
            if (ejrdG44 == null) {
                return noSeMide("B17_G", codigo, desc, "no hay una ejecucion de la G44 (RPR.EJRD) de " + corte.getYear() + "-" + corte.getMonthValue() + ".");
            }
            BigDecimal cjbm = suma("SELECT SUM(NVL(CJBMSCJB,0)) FROM RPR.CJBM WHERE CJBMEJCC = :e", ejcc);
            BigDecimal g44 = suma("SELECT SUM(NVL(CG44SCJB,0)) FROM RPR.CG44 WHERE CG44EJRD = :e", ejrdG44);

            boolean nivelError = Boolean.getBoolean(PROPIEDAD_CJBM_NIVEL_ERROR);
            ControlCierre c = new ControlCierre("B17_G", codigo, desc);
            c.setValor(contable.doubleValue());
            c.setEsperado(cjbm.doubleValue());
            c.setDiferencia(ComparacionesSemaforo.mayorDiferencia(contable, cjbm, g44).doubleValue());
            String cifras = "Cuenta " + cuenta + " (saldo acreedor) " + contable.setScale(2, java.math.RoundingMode.HALF_UP) + "; CJBM (ejecucion " + ejcc + ") "
                    + cjbm.setScale(2, java.math.RoundingMode.HALF_UP) + "; G44 (ejecucion de G " + ejrdG44 + ") " + g44.setScale(2, java.math.RoundingMode.HALF_UP) + " al " + corte + ".";
            String estado = ComparacionesSemaforo.estadoTresCifras(contable, cjbm, g44, nivelError);
            if (ComparacionesSemaforo.ESTADO_OK.equals(estado)) {
                c.setEstado(ControlCierre.OK);
                c.setDetalle(cifras);
            } else {
                c.setEstado(ComparacionesSemaforo.ESTADO_ERROR.equals(estado) ? ControlCierre.ERROR : ControlCierre.ADVERTENCIA);
                c.setDetalle(cifras + " Las tres cifras deben ser iguales." + fueraDeG44(corte)
                        + (nivelError ? "" : " (ADVERTENCIA: el cuadre aun confirma que la cuenta de la plantilla " + PlantillasContabilidad.CUENTAS_CONTROL_SEMAFORO + " iguala a la G44; con "
                                + PROPIEDAD_CJBM_NIVEL_ERROR + "=true sale en ERROR.)"));
            }
            return c;
        } catch (Throwable e) {
            return noSeMide("B17_G", codigo, desc, mensaje(e));
        }
    }

    /** Lote 54: entidades con saldo tipo 23 vigente en un estado distinto de jubilado complementario (3), por estado: lo que la G44 y el CJBM no toman. */
    @SuppressWarnings("unchecked")
    private String fueraDeG44(LocalDate corte) {
        try {
            Query q = em.createNativeQuery(" SELECT e.ENTDIDST, COUNT(*), SUM(x.s) FROM (SELECT a.ENTDCDGO, SUM(NVL(a.APRTVLRR, 0)) s FROM CRD.APRT a WHERE a.TPAPCDGO = 23 AND "
                    + com.saa.ejb.crd.daoImpl.AporteVigenteSql.VIGENTE_SQL + " AND a.APRTFCTR < :corteSig GROUP BY a.ENTDCDGO HAVING ABS(SUM(NVL(a.APRTVLRR, 0))) > 0.004) x "
                    + " JOIN CRD.ENTD e ON e.ENTDCDGO = x.ENTDCDGO WHERE NVL(e.ENTDIDST, 0) <> 3 GROUP BY e.ENTDIDST ORDER BY e.ENTDIDST");
            q.setParameter("corteSig", java.sql.Date.valueOf(corte.plusDays(1)));
            return ComparacionesSemaforo.textoFueraDeG44(q.getResultList());
        } catch (Throwable e) {
            return " (No se pudo medir lo que queda fuera de la G44: " + mensaje(e) + ")";
        }
    }

    @Override
    @TransactionAttribute(TransactionAttributeType.REQUIRES_NEW)
    public ControlCierre controlJubiladosCuentaVsModulo(Long idEmpresa, LocalDate corte) {
        System.out.println("Ingresa al metodo controlJubiladosCuentaVsModulo de ControlSemaforoCompletoService - empresa: " + idEmpresa + " - corte: " + corte);
        final String codigo = "JUBILADOS_CUENTA_VS_MODULO";
        final String desc = "Cuenta de jubilados (plantilla " + PlantillasContabilidad.CUENTAS_CONTROL_SEMAFORO + ") = aportes tipo 23 vigentes del modulo";
        try {
            Long idPlantilla = plantillaService.codigoByAlterno(PlantillasContabilidad.CUENTAS_CONTROL_SEMAFORO, idEmpresa);
            if (idPlantilla == null || idPlantilla.longValue() == 0L) {
                return noSeMide("B17_G", codigo, desc, "no existe la plantilla contable con codigo alterno " + PlantillasContabilidad.CUENTAS_CONTROL_SEMAFORO
                        + " (cuentas de control del semaforo) para la empresa " + idEmpresa + ". Correr docs/logica-negocio/cnt/sql/417_PLANTILLA_CUENTAS_CONTROL_SEMAFORO.sql.");
            }
            DetallePlantilla linea = detallePlantillaDaoService.selectByPlantillaYAuxiliares(idPlantilla, PlantillasContabilidad.CONTROL_CUENTA_JUBILADOS, 0);
            if (linea == null || linea.getPlanCuenta() == null || linea.getPlanCuenta().getCuentaContable() == null) {
                return noSeMide("B17_G", codigo, desc, "la plantilla " + PlantillasContabilidad.CUENTAS_CONTROL_SEMAFORO + " no define la cuenta del papel "
                        + PlantillasContabilidad.CONTROL_CUENTA_JUBILADOS + " (cuenta de jubilados).");
            }
            String cuenta = linea.getPlanCuenta().getCuentaContable().trim();
            Query qc = em.createNativeQuery(" SELECT SUM(NVL(d.DTASDBEE, 0)) - SUM(NVL(d.DTASHBRR, 0)) FROM CNT.DTAS d JOIN CNT.ASNT a ON a.ASNTCDGO = d.ASNTCDGO "
                    + " WHERE a.PJRQCDGO = :empresa AND a.ASNTESTD IN (1, 3) AND a.ASNTFCHA < :corteSig AND d.DTASCNTA LIKE :cuenta");
            qc.setParameter("empresa", idEmpresa);
            qc.setParameter("corteSig", java.sql.Date.valueOf(corte.plusDays(1)));
            qc.setParameter("cuenta", cuenta + "%");
            Object o = qc.getSingleResult();
            BigDecimal contable = ComparacionesSemaforo.saldoAcreedor(o == null ? null : new BigDecimal(o.toString())).setScale(2, java.math.RoundingMode.HALF_UP);
            // El modulo: la misma lectura de la G44 y del CJBM (APRT tipo 23 vigentes al corte), SIN filtrar por el estado de la entidad.
            Query qm = em.createNativeQuery(" SELECT SUM(NVL(a.APRTVLRR, 0)) FROM CRD.APRT a WHERE a.TPAPCDGO = 23 AND " + com.saa.ejb.crd.daoImpl.AporteVigenteSql.VIGENTE_SQL
                    + " AND a.APRTFCTR < :corteSig");
            qm.setParameter("corteSig", java.sql.Date.valueOf(corte.plusDays(1)));
            Object om = qm.getSingleResult();
            BigDecimal modulo = (om == null ? BigDecimal.ZERO : new BigDecimal(om.toString())).setScale(2, java.math.RoundingMode.HALF_UP);

            ControlCierre c = new ControlCierre("B17_G", codigo, desc);
            c.setValor(contable.doubleValue());
            c.setEsperado(modulo.doubleValue());
            c.setDiferencia(contable.subtract(modulo).doubleValue());
            String cifras = "Cuenta " + cuenta + " (saldo acreedor) " + contable + "; aportes tipo 23 vigentes del modulo (todos los estados de la entidad) " + modulo + " al " + corte + ".";
            if (ComparacionesSemaforo.ESTADO_OK.equals(ComparacionesSemaforo.estadoDosCifras(contable, modulo))) {
                c.setEstado(ControlCierre.OK);
                c.setDetalle(cifras);
            } else {
                c.setEstado(ControlCierre.ERROR);
                c.setDetalle(cifras + " Deben ser iguales: diferencia " + contable.subtract(modulo) + ".");
            }
            return c;
        } catch (Throwable e) {
            return noSeMide("B17_G", codigo, desc, mensaje(e));
        }
    }

    // ------------------------------------------------------------------------------------------------ 5. facturas del TXT sin registrar (lote #21)

    private static final int PRIMERAS_FACTURAS_TXT = 10;

    @Override
    @TransactionAttribute(TransactionAttributeType.REQUIRES_NEW)
    @SuppressWarnings("unchecked")
    public ControlCierre controlFacturasTxtNoRegistradas(Long idEmpresa, LocalDate corte) {
        System.out.println("Ingresa al metodo controlFacturasTxtNoRegistradas - empresa: " + idEmpresa + " - corte: " + corte);
        final String desc = "Facturas del TXT del periodo no registradas (informativo; las «No aceptada» no entran)";
        try {
            // Las facturas del TXT cuyo periodo contable (PRDOCDGO) es el del corte; no registradas = estado distinto de 3, 7 y 8 (ver ReglaDocumentoNoAceptado.esNoRegistradoParaControl).
            String desde = " FROM PGS.DCXP d JOIN CNT.PRDO p ON p.PRDOCDGO = d.PRDOCDGO"
                    + " WHERE d.DCXPPJRQ = :empresa AND p.PRDOANNN = :anio AND p.PRDOMSSS = :mes AND UPPER(d.DCXPTPCM) LIKE 'FACTURA%'"
                    + " AND NVL(d.DCXPESTD, 0) NOT IN (3, 7, 8)";
            Query qt = em.createNativeQuery("SELECT COUNT(*), NVL(SUM(NVL(d.DCXPIMTT, 0)), 0)" + desde);
            qt.setParameter("empresa", idEmpresa);
            qt.setParameter("anio", Long.valueOf(corte.getYear()));
            qt.setParameter("mes", Long.valueOf(corte.getMonthValue()));
            Object[] tot = (Object[]) qt.getSingleResult();
            long cantidad = ((Number) tot[0]).longValue();
            BigDecimal total = new BigDecimal(tot[1].toString());
            ControlCierre c = new ControlCierre("CXP", "FACTURAS_TXT_NO_REGISTRADAS", desc);
            c.setValor(Double.valueOf(cantidad));
            c.setEsperado(Double.valueOf(0));
            c.setDiferencia(total.doubleValue());
            if (cantidad == 0) {
                c.setEstado(ControlCierre.OK);
                c.setDetalle("Todas las facturas del TXT de " + corte.getYear() + "-" + corte.getMonthValue() + " estan registradas, anuladas o marcadas como no aceptadas.");
                return c;
            }
            Query qp = em.createNativeQuery("SELECT d.DCXPSRCM, d.DCXPRCEM" + desde + " ORDER BY d.DCXPFEMS, d.DCXPCDGO");
            qp.setParameter("empresa", idEmpresa);
            qp.setParameter("anio", Long.valueOf(corte.getYear()));
            qp.setParameter("mes", Long.valueOf(corte.getMonthValue()));
            qp.setMaxResults(PRIMERAS_FACTURAS_TXT);
            List<String[]> primeras = new ArrayList<String[]>();
            for (Object[] f : (List<Object[]>) qp.getResultList()) {
                primeras.add(new String[] { f[0] == null ? "s/n" : f[0].toString().trim(), f[1] == null ? null : f[1].toString().trim() });
            }
            // SIEMPRE advertencia: informativo, nunca ERROR (no entra al candado C51).
            c.setEstado(ControlCierre.ADVERTENCIA);
            c.setDetalle(com.saa.ejb.cxp.service.ReglaDocumentoNoAceptado.textoFacturasNoRegistradas(cantidad, total, primeras, PRIMERAS_FACTURAS_TXT));
            return c;
        } catch (Throwable e) {
            return noSeMide("CXP", "FACTURAS_TXT_NO_REGISTRADAS", desc, mensaje(e));
        }
    }

    private static ControlCierre tresCifras(String codigo, String desc, String n1, BigDecimal v1, String n2, BigDecimal v2, String n3, BigDecimal v3, LocalDate corte, String aviso) {
        if (v1 == null || v2 == null || v3 == null) {
            return noSeMide("B17_G", codigo, desc, "falta una cifra (" + n1 + " " + v1 + "; " + n2 + " " + v2 + "; " + n3 + " " + v3 + ")" + aviso + ".");
        }
        ControlCierre c = new ControlCierre("B17_G", codigo, desc);
        c.setValor(v1.doubleValue());
        c.setEsperado(v2.doubleValue());
        c.setDiferencia(ComparacionesSemaforo.mayorDiferencia(v1, v2, v3).doubleValue());
        String cifras = n1 + " " + v1.setScale(2, java.math.RoundingMode.HALF_UP) + "; " + n2 + " " + v2.setScale(2, java.math.RoundingMode.HALF_UP) + "; "
                + n3 + " " + v3.setScale(2, java.math.RoundingMode.HALF_UP) + " al " + corte + aviso + ".";
        if (ComparacionesSemaforo.tresIguales(v1, v2, v3)) {
            c.setEstado(ControlCierre.OK);
            c.setDetalle(cifras);
        } else {
            c.setEstado(ControlCierre.ERROR);
            c.setDetalle(cifras + " Las tres cifras deben ser iguales.");
        }
        return c;
    }

    /** Valor del informe de la linea de total del grupo (que empieza con {@code prefijoGrupo}) cuyo concepto empieza con {@code prefijoConcepto}. */
    private static BigDecimal valorTotal(ResumenFinancieroCartera r, String prefijoGrupo, String prefijoConcepto) {
        for (LineaResumenFinanciero l : r.getLineas()) {
            if (l.isTotal() && l.getGrupo() != null && l.getGrupo().startsWith(prefijoGrupo) && l.getConcepto() != null && l.getConcepto().startsWith(prefijoConcepto)
                    && l.getValorInforme() != null) {
                return BigDecimal.valueOf(l.getValorInforme()).setScale(2, java.math.RoundingMode.HALF_UP);
            }
        }
        return null;
    }

    private Long ultimo(String sql, LocalDate corte) {
        Query q = em.createNativeQuery(sql);
        q.setParameter("a", Long.valueOf(corte.getYear()));
        q.setParameter("m", Long.valueOf(corte.getMonthValue()));
        Object o = q.getSingleResult();
        return o == null ? null : Long.valueOf(((Number) o).longValue());
    }

    private BigDecimal suma(String sql, Long id) {
        Query q = em.createNativeQuery(sql);
        q.setParameter("e", id);
        Object o = q.getSingleResult();
        return (o == null ? BigDecimal.ZERO : new BigDecimal(o.toString())).setScale(2, java.math.RoundingMode.HALF_UP);
    }
}
