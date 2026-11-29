package com.saa.ejb.crd.serviceImpl;

import java.time.LocalDate;
import java.time.YearMonth;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

import com.saa.ejb.cnt.dao.DetallePlantillaDaoService;
import com.saa.ejb.cnt.service.PlantillaService;
import com.saa.ejb.cnt.service.dto.ControlCierre;
import com.saa.ejb.crd.service.ControlProvisionCarteraService;
import com.saa.model.cnt.DetallePlantilla;
import com.saa.rubros.CrdLineaAsiento;
import com.saa.rubros.PlantillasCredito;

import jakarta.ejb.EJB;
import jakarta.ejb.Stateless;
import jakarta.ejb.TransactionAttribute;
import jakarta.ejb.TransactionAttributeType;
import jakarta.persistence.EntityManager;
import jakarta.persistence.PersistenceContext;

/** L-8: ver {@link ControlProvisionCarteraService}. */
@Stateless
@SuppressWarnings("unchecked")
public class ControlProvisionCarteraServiceImpl implements ControlProvisionCarteraService {

    static final double TOLERANCIA = 0.005;

    @PersistenceContext
    EntityManager em;

    @EJB private PlantillaService plantillaService;
    @EJB private DetallePlantillaDaoService detallePlantillaDaoService;

    @Override
    @TransactionAttribute(TransactionAttributeType.REQUIRES_NEW)
    public List<ControlCierre> controlesCierre(Long idEmpresa, Long anio, Long mes, Long ejrdG48) {
        ControlCierre c = new ControlCierre("B17_G", "B17_1399_VS_G48_TIPO", "Provisión por tipo (cuentas de la plantilla 37) = provisión constituida de la G48 por Q/P/H");
        try {
            LocalDate corteSig = YearMonth.of(anio.intValue(), mes.intValue()).atEndOfMonth().plusDays(1);
            Long plantilla = plantillaService.codigoByAlterno(PlantillasCredito.PROVISION_CARTERA, idEmpresa);
            if (plantilla == null || plantilla.longValue() == 0L) {
                c.setEstado(ControlCierre.ADVERTENCIA);
                c.setDetalle("No se pudo medir: no existe la plantilla alterno " + PlantillasCredito.PROVISION_CARTERA + " (provisión de cartera) de la empresa " + idEmpresa + ".");
                return lista(c);
            }
            // Letra de la G48 (CG48TPCR) de cada tipo: la última letra del código SB del tipo (PQ -> Q, PH -> H, PP -> P).
            Map<Long, String> letraPorTipo = new HashMap<Long, String>();
            for (Object[] f : (List<Object[]>) em.createNativeQuery("SELECT TPPRCDGO, TPPRCSPB FROM CRD.TPPR").getResultList()) {
                if (f[0] != null && f[1] != null && f[1].toString().trim().length() > 0) {
                    String sb = f[1].toString().trim();
                    letraPorTipo.put(((Number) f[0]).longValue(), sb.substring(sb.length() - 1).toUpperCase(Locale.ROOT));
                }
            }
            Map<String, Double> g48PorLetra = new HashMap<String, Double>();
            for (Object[] f : (List<Object[]>) em.createNativeQuery(
                    "SELECT UPPER(TRIM(CG48TPCR)), SUM(NVL(CG48PRCN, 0)) FROM RPR.CG48 WHERE CG48EJRD = :ejrd GROUP BY UPPER(TRIM(CG48TPCR))")
                    .setParameter("ejrd", ejrdG48).getResultList()) {
                g48PorLetra.put(f[0] != null ? f[0].toString() : "", f[1] != null ? ((Number) f[1]).doubleValue() : 0.0);
            }
            // Tipos por cuenta de provisión (dos tipos pueden compartir cuenta).
            Map<String, List<String>> letrasPorCuenta = new LinkedHashMap<String, List<String>>();
            for (long tipo = 1L; tipo <= 3L; tipo++) {
                DetallePlantilla linea = detallePlantillaDaoService.selectByPlantillaYAuxiliares(plantilla, CrdLineaAsiento.PROVISION_CARTERA, (int) tipo);
                String letra = letraPorTipo.get(Long.valueOf(tipo));
                if (linea == null || linea.getPlanCuenta() == null || linea.getPlanCuenta().getCuentaContable() == null || letra == null) {
                    continue;
                }
                letrasPorCuenta.computeIfAbsent(linea.getPlanCuenta().getCuentaContable().trim(), k -> new ArrayList<String>()).add(letra);
            }
            if (letrasPorCuenta.isEmpty()) {
                c.setEstado(ControlCierre.ADVERTENCIA);
                c.setDetalle("No se pudo medir: la plantilla " + PlantillasCredito.PROVISION_CARTERA + " no tiene cuentas de provisión por tipo (línea " + CrdLineaAsiento.PROVISION_CARTERA + ").");
                return lista(c);
            }
            StringBuilder detalle = new StringBuilder();
            double sumaDif = 0.0;
            int diferencias = 0;
            for (Map.Entry<String, List<String>> e : letrasPorCuenta.entrySet()) {
                double contable = -saldoDeudor(idEmpresa, corteSig, e.getKey());
                double g48 = 0.0;
                for (String letra : e.getValue()) {
                    g48 += g48PorLetra.getOrDefault(letra, 0.0);
                }
                double dif = Math.round((contable - g48) * 100.0) / 100.0;
                detalle.append(detalle.length() > 0 ? "; " : "").append(e.getKey()).append(" (G48 ").append(e.getValue()).append("): contable ")
                        .append(String.format(Locale.US, "%.2f", contable)).append(" G48 ").append(String.format(Locale.US, "%.2f", g48))
                        .append(" dif ").append(String.format(Locale.US, "%.2f", dif));
                if (Math.abs(contable - g48) > TOLERANCIA) {
                    diferencias++;
                    sumaDif += dif;
                }
            }
            c.setValor(Double.valueOf(diferencias));
            c.setEsperado(Double.valueOf(0));
            c.setDiferencia(Double.valueOf(Math.round(sumaDif * 100.0) / 100.0));
            c.setEstado(diferencias == 0 ? ControlCierre.OK : ControlCierre.ERROR);
            c.setDetalle((diferencias == 0 ? "Cada cuenta de provisión coincide con la G48 de su tipo. " : diferencias + " cuenta(s) de provisión difieren de la G48 de su tipo (ejecución detalle " + ejrdG48 + "). Con el ⑧ redondeado por operación (saa.cartera.provisionRedondeadaPorOperacion) deben coincidir al centavo. ")
                    + detalle);
        } catch (Throwable e) {
            c.setEstado(ControlCierre.ADVERTENCIA);
            c.setDetalle("No se pudo medir: " + (e.getMessage() != null ? e.getMessage() : e.getClass().getSimpleName()));
        }
        return lista(c);
    }

    private static List<ControlCierre> lista(ControlCierre c) {
        List<ControlCierre> l = new ArrayList<ControlCierre>();
        l.add(c);
        return l;
    }

    /** Saldo deudor (debe - haber) de la cuenta y sus hijas al corte, asientos vigentes (1 y 3) de la empresa. */
    private double saldoDeudor(Long idEmpresa, LocalDate corteSig, String cuenta) {
        Object r = em.createNativeQuery(
                " SELECT NVL(SUM(NVL(d.DTASDBEE,0)) - SUM(NVL(d.DTASHBRR,0)), 0) FROM CNT.DTAS d JOIN CNT.ASNT a ON a.ASNTCDGO = d.ASNTCDGO"
                + " WHERE a.PJRQCDGO = :empresa AND a.ASNTESTD IN (1, 3) AND a.ASNTFCHA < :corteSig AND (d.DTASCNTA = :cuenta OR d.DTASCNTA LIKE :hijas)")
                .setParameter("empresa", idEmpresa).setParameter("corteSig", java.sql.Date.valueOf(corteSig))
                .setParameter("cuenta", cuenta).setParameter("hijas", cuenta + ".%").getSingleResult();
        return r instanceof Number ? ((Number) r).doubleValue() : 0.0;
    }
}
