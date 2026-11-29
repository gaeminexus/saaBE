package com.saa.ejb.cnt.service;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

import com.saa.ejb.cnt.estructura.CalculadorEstructura;
import com.saa.ejb.cnt.estructura.DefinicionEstructura;
import com.saa.ejb.cnt.estructura.LineaEstructura;
import com.saa.ejb.cnt.estructura.ReglaCuentaRenglon;
import com.saa.ejb.cnt.estructura.RenglonEstructura;
import com.saa.ejb.cnt.estructura.ResultadoEstructura;
import com.saa.ejb.cnt.estructura.SaldoCuenta;

/**
 * Fix esfo-b: reagrupa un estado financiero leido POR CUENTA con la MISMA asignacion cuenta -> renglon que usa el B17 ({@link CalculadorEstructura}: reglas de CNT.CRRP, mapeo
 * automatico por prefijo, signo de la regla y acumulacion por prefijo). Asi ESFO_VS_B17 compara renglon con renglon sin reimplementar el mapeo: el B17 asigna varias cuentas del plan
 * del SAA a un renglon del catalogo de la Superintendencia (p. ej. 2.5.08 y 2.5.09 al 2502) aunque no cuelguen de 2.5.02, y agrupar el estado por el codigo del plan no lo ve.
 * Pura (sin EJB ni BD).
 */
public final class RenglonesDesdeEstado {

    private RenglonesDesdeEstado() {
    }

    /** Cuentas hoja del estado: las que no tienen otra fila del estado por debajo ({@code cuenta + "."}). Un padre ya trae la suma de sus hijas: sumarlo duplica. */
    public static List<String> hojas(Map<String, BigDecimal> estadoPorCuenta) {
        List<String> hojas = new ArrayList<String>();
        for (String c : estadoPorCuenta.keySet()) {
            boolean tieneHijas = false;
            for (String o : estadoPorCuenta.keySet()) {
                if (o.length() > c.length() && o.startsWith(c + ".")) {
                    tieneHijas = true;
                    break;
                }
            }
            if (!tieneHijas) {
                hojas.add(c);
            }
        }
        return hojas;
    }

    /** Codigos de los renglones que se pueden comparar contra el estado: los que no son formula (una formula depende de renglones que el estado puede no cubrir). */
    public static Set<String> codigosComparables(List<RenglonEstructura> renglones) {
        Set<String> s = new LinkedHashSet<String>();
        for (RenglonEstructura r : renglones) {
            if (r.getTipoCalculo() != RenglonEstructura.CALCULO_FORMULA) {
                s.add(r.getCodigo());
            }
        }
        return s;
    }

    /**
     * @param estadoPorCuenta valor del estado por cuenta (con puntos), acumulado al corte y en el signo de la naturaleza de la cuenta
     * @param naturaleza      cuenta -> {@link SaldoCuenta#NATURALEZA_DEUDORA} / {@code NATURALEZA_ACREEDORA}; la que falta se toma deudora
     * @return codigo del renglon -> valor, para los renglones que no son formula
     */
    public static Map<String, BigDecimal> calcular(DefinicionEstructura def, List<RenglonEstructura> renglones, List<ReglaCuentaRenglon> reglas,
            Map<String, BigDecimal> estadoPorCuenta, Map<String, Integer> naturaleza, LocalDate corte) {
        List<SaldoCuenta> saldos = new ArrayList<SaldoCuenta>();
        for (String c : hojas(estadoPorCuenta)) {
            BigDecimal v = estadoPorCuenta.get(c);
            if (v == null) {
                continue;
            }
            Integer nat = naturaleza.get(c);
            int n = nat != null ? nat.intValue() : SaldoCuenta.NATURALEZA_DEUDORA;
            BigDecimal deudor = n == SaldoCuenta.NATURALEZA_ACREEDORA ? v.negate() : v;
            saldos.add(new SaldoCuenta(c, n, deudor.signum() > 0 ? deudor : BigDecimal.ZERO, deudor.signum() < 0 ? deudor.negate() : BigDecimal.ZERO));
        }
        Map<Integer, List<SaldoCuenta>> porBase = new LinkedHashMap<Integer, List<SaldoCuenta>>();
        for (Integer base : CalculadorEstructura.basesNecesarias(def, renglones)) {
            porBase.put(base, saldos);
        }
        ResultadoEstructura r = CalculadorEstructura.calcular(def, renglones, reglas, porBase, null, corte.withDayOfMonth(1), corte, null);
        Set<String> comparables = codigosComparables(renglones);
        Map<String, BigDecimal> out = new LinkedHashMap<String, BigDecimal>();
        for (LineaEstructura l : r.getLineas()) {
            if (l.getCodigo() != null && comparables.contains(l.getCodigo()) && l.getValor() != null) {
                out.put(l.getCodigo().trim(), l.getValor());
            }
        }
        return out;
    }
}
