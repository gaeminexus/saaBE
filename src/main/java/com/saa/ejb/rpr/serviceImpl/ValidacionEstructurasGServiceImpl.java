package com.saa.ejb.rpr.serviceImpl;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

import com.saa.ejb.rpr.service.ValidacionEstructurasGService;
import com.saa.ejb.rpr.service.dto.ObservacionValidacionG;

import jakarta.ejb.Stateless;
import jakarta.ejb.TransactionAttribute;
import jakarta.ejb.TransactionAttributeType;
import jakarta.persistence.EntityManager;
import jakarta.persistence.PersistenceContext;
import jakarta.persistence.Query;

/**
 * C39 (23-nov-2026) — ver {@link ValidacionEstructurasGService}. Cada regla es una condición SQL sobre la tabla CGxx del
 * detalle (EJRD) de la ejecución: cuenta los registros que no la cumplen y toma hasta 10 ejemplos (número de operación o
 * código de entidad, nunca la cédula).
 *
 * <p>Origen de cada regla: G41 (rechazos del 23-nov: género, estado civil, fecha de nacimiento y de ingreso nulos; manual
 * de catastros §4.2: la fecha de actualización solo puede ir en blanco en las altas «I»); G45 (manual de crédito §5.1:
 * campos obligatorios, patrimonio &gt; 0); G46 (§5.2: «Control de G45», valores positivos, vencimiento posterior a la
 * concesión, ubicación con códigos de las tablas 6, 7 y 50); G47 (§5.3: la operación anterior debe estar en la G49);
 * G48 (las operaciones deben venir de la G46 o de la G48 anterior); G49 (cancela operaciones que estaban en la G48
 * anterior); G51 (cada alta de la G46 lleva su garantía). Fechas «de relleno»: anteriores a 1901 (el SAA guarda
 * 01/01/1800 y 01/01/1900 cuando falta el dato).</p>
 */
@Stateless
public class ValidacionEstructurasGServiceImpl implements ValidacionEstructurasGService {

    @PersistenceContext
    EntityManager em;

    private static final String RELLENO = " DATE '1901-01-01' ";

    // L-3: REQUIRES_NEW porque una consulta nativa que falle marca la transaccion del llamador como rollback-only ANTES de que su
    // catch la atrape, y el saveSingle posterior de la ejecucion reventaria. Es solo lectura de datos ya confirmados.
    @Override
    @TransactionAttribute(TransactionAttributeType.REQUIRES_NEW)
    @SuppressWarnings("unchecked")
    public List<ObservacionValidacionG> validar(Long codigoEjrc) throws Throwable {
        Object[] cab = (Object[]) em.createNativeQuery(
                "select EJRCANOO, EJRCMESS from RPR.EJRC where EJRCCDGO = :e").setParameter("e", codigoEjrc).getSingleResult();
        long anio = ((Number) cab[0]).longValue(), mes = ((Number) cab[1]).longValue();
        long periodo = anio * 100 + mes;
        long periodoAnt = mes == 1 ? (anio - 1) * 100 + 12 : periodo - 1;

        Map<String, Long> d = detalles(codigoEjrc);
        Long ejrcAnt = ultimaEjecucion(periodoAnt);
        Map<String, Long> dAnt = ejrcAnt != null ? detalles(ejrcAnt) : new HashMap<>();
        return evaluarReglas(anio, mes, d, dAnt);
    }

    /**
     * Las reglas sobre los detalles {@code d} de la ejecucion (y {@code dAnt} del mes anterior). Separado de {@link #validar} para probarlo sin
     * base: todas las consultas pasan por {@link #filas} y cada regla corre aislada (ver {@link #ejecutaRegla}).
     */
    List<ObservacionValidacionG> evaluarReglas(long anio, long mes, Map<String, Long> d, Map<String, Long> dAnt) {
        List<ObservacionValidacionG> obs = new ArrayList<>();
        long periodo = anio * 100 + mes;

        // ---- G41 ----
        regla(obs, d, "G41", "CG41", ObservacionValidacionG.ERROR,
                "Género, estado civil, fecha de nacimiento o fecha de ingreso vacíos (datos del partícipe en CRD.EXTR / CRD.PRTC)",
                "(x.CG41GNPR is null or x.CG41ECDP is null or x.CG41FNDP is null or x.CG41FIDP is null)", ENTIDAD_41);
        regla(obs, d, "G41", "CG41", ObservacionValidacionG.ERROR,
                "Fecha de nacimiento o de ingreso de relleno (antes de 1901) o futura",
                "(x.CG41FNDP < " + RELLENO + " or x.CG41FIDP < " + RELLENO + " or x.CG41FNDP > sysdate or x.CG41FIDP > sysdate)", ENTIDAD_41);
        regla(obs, d, "G41", "CG41", ObservacionValidacionG.ERROR,
                "Fecha de actualización del estado vacía en un registro que no es alta (I)",
                "(nvl(x.CG41ESRG, 'I') <> 'I' and x.CG41FADE is null)", ENTIDAD_41);
        // ---- G42, G43, G44 ----
        regla(obs, d, "G42", "CG42", ObservacionValidacionG.ERROR, "Tipo de prestación vacío",
                "x.CG42TPPR is null", "(select min(e.ENTDCDGO) from CRD.ENTD e where e.ENTDNMID = x.CG42IDPR)");
        regla(obs, d, "G43", "CG43", ObservacionValidacionG.ERROR, "Fecha de término de la relación laboral o de liquidación vacía",
                "(x.CG43FTRL is null or x.CG43FCLQ is null)", "(select min(e.ENTDCDGO) from CRD.ENTD e where e.ENTDNMID = x.CG43IDPR)");
        regla(obs, d, "G44", "CG44", ObservacionValidacionG.ERROR, "Tipo o fecha de jubilación vacíos",
                "(x.CG44TPJB is null or x.CG44FCJB is null)", "(select min(e.ENTDCDGO) from CRD.ENTD e where e.ENTDNMID = x.CG44IDJB)");
        // ---- G45 ----
        regla(obs, d, "G45", "CG45", ObservacionValidacionG.ERROR,
                "Género, estado civil, fecha de nacimiento, provincia, cantón o parroquia del sujeto vacíos",
                "(x.CG45GNRO is null or x.CG45ESCV is null or x.CG45FDNC is null or x.CG45PRVN is null or x.CG45CNTN is null or x.CG45PRRQ is null)",
                ENTIDAD_45);
        regla(obs, d, "G45", "CG45", ObservacionValidacionG.ERROR, "Fecha de nacimiento de relleno (antes de 1901)",
                "x.CG45FDNC < " + RELLENO, ENTIDAD_45);
        regla(obs, d, "G45", "CG45", ObservacionValidacionG.ERROR, "Patrimonio del sujeto igual o menor a cero",
                "nvl(x.CG45PTSJ, 0) <= 0", ENTIDAD_45);
        // ---- G46 ----
        regla(obs, d, "G46", "CG46", ObservacionValidacionG.ERROR, "Provincia, cantón o parroquia de destino vacíos",
                "(x.CG46DGPR is null or x.CG46DGCN is null or x.CG46DGPS is null)", "x.CG46NMOP");
        regla(obs, d, "G46", "CG46", ObservacionValidacionG.ERROR, "Valor de la operación o tasa iguales o menores a cero",
                "(nvl(x.CG46VDLO, 0) <= 0 or nvl(x.CG46TDIN, 0) <= 0)", "x.CG46NMOP");
        regla(obs, d, "G46", "CG46", ObservacionValidacionG.ERROR, "Fecha de vencimiento vacía o no posterior a la concesión",
                "(x.CG46FCVN is null or x.CG46FCCN is null or x.CG46FCVN <= x.CG46FCCN)", "x.CG46NMOP");
        if (d.containsKey("G46")) {
            String enG45 = d.containsKey("G45")
                    ? " exists (select 1 from RPR.CG45 g where g.CG45EJRD = " + d.get("G45") + " and g.CG45IDSJ = x.CG46IDSJ) or " : "";
            regla(obs, d, "G46", "CG46", ObservacionValidacionG.ERROR,
                    "Sujeto que no consta en la G45 (ni en esta ni en una G45 presentada antes): la Super la rechaza con «Identificación no reportada en G45»",
                    "not (" + enG45 + " exists (select 1 from RPR.SG45 s where s.SG45IDSJ = x.CG46IDSJ and (s.SG45ORGN in ('HM45', 'CONFIRMADO')"
                            // N-11 (d): con saa.rpr.g45PendienteRequiereAcuse solo cuentan HM45 y CONFIRMADO (igual que SujetoReportadoG45).
                            + (com.saa.model.rpr.SujetoReportadoG45.pendienteRequiereAcuse() ? ""
                                    : " or (s.SG45ORGN in ('EJECUCION', 'PENDIENTE') and s.SG45PRDO < " + periodo + ")")
                            // Tres cierres: el de "and (", el de "exists (" y el de "not (". Con la propiedad en false, el "or (...)" ya
                            // trae el suyo. (N-11 d lo dejo en dos: ORA-00907 en la regresion de prod-1130.)
                            + ")))",
                    "x.CG46NMOP");
        }
        // ---- Novaciones: G46 (estado V), G47 y G49 (NovacionEjecutada es el criterio único) ----
        // Estado V = novación ejecutada; si el producto es RESTRUCTURADO la operación se reporta E (D-155) y no se marca. Sin G47 en la
        // ejecución, las V no se pueden cruzar y la regla no se evalúa.
        String novacionDe46 = "exists (select 1 from CRD.PRST p where to_char(p.PRSTIDAS) = x.CG46NMOP and "
                + com.saa.ejb.rpr.util.NovacionEjecutada.sql("p") + ")";
        regla(obs, d, "G46", "CG46", ObservacionValidacionG.ERROR,
                "Estado V (novación) en la G46 sin una novación ejecutada en el SAA (PRSTESNV = 1, anterior PRSTPROR y concedida)",
                "trim(x.CG46EDLO) = 'V' and not " + novacionDe46, "x.CG46NMOP");
        regla(obs, d, "G46", "CG46", ObservacionValidacionG.ERROR,
                "Novación ejecutada en el SAA reportada en la G46 con un estado distinto de V (o E, si el producto es reestructurado)",
                "nvl(trim(x.CG46EDLO), '?') not in ('V', 'E') and " + novacionDe46, "x.CG46NMOP");
        regla(obs, d, "G46", "CG46", ObservacionValidacionG.ADVERTENCIA,
                "Novación (V) cuyo préstamo anterior no tiene número de operación (idAsoprep): no se puede reportar en la G47",
                "trim(x.CG46EDLO) = 'V' and exists (select 1 from CRD.PRST p join CRD.PRST a on a.PRSTCDGO = p.PRSTPROR"
                        + " where to_char(p.PRSTIDAS) = x.CG46NMOP and a.PRSTIDAS is null)", "x.CG46NMOP");
        String enG47 = d.containsKey("G47")
                ? "exists (select 1 from RPR.CG47 c where c.CG47EJRD = " + d.get("G47") + " and c.CG47NMOP = x.CG46NMOP)" : "1 = 0";
        regla(obs, d, "G46", "CG46", ObservacionValidacionG.ERROR, "Novación (V) en la G46 sin ningún registro en la G47 de esta ejecución",
                "trim(x.CG46EDLO) = 'V' and not " + enG47, "x.CG46NMOP");
        // ---- G47 ----
        if (d.containsKey("G47")) {
            String enG49 = d.containsKey("G49") ? "exists (select 1 from RPR.CG49 c where c.CG49EJRD = " + d.get("G49") + " and c.CG49NMOP = x.CG47NDOA)" : "1 = 0";
            regla(obs, d, "G47", "CG47", ObservacionValidacionG.ERROR,
                    "Operación anterior de la novación que no está en la G49 de esta ejecución (debe constar en la base de la G49)",
                    "not " + enG49, "x.CG47NMOP");
            if (d.containsKey("G46")) {
                regla(obs, d, "G47", "CG47", ObservacionValidacionG.ERROR, "Operación de la novación que no está en la G46 de esta ejecución",
                        "not exists (select 1 from RPR.CG46 n where n.CG46EJRD = " + d.get("G46") + " and n.CG46NMOP = x.CG47NMOP)",
                        "x.CG47NMOP");
            }
        }
        // ---- G48 ----
        if (d.containsKey("G48")) {
            String enG46 = d.containsKey("G46") ? "exists (select 1 from RPR.CG46 n where n.CG46EJRD = " + d.get("G46") + " and n.CG46NMOP = x.CG48NMOP)" : "1 = 0";
            String enAnt = dAnt.containsKey("G48") ? "exists (select 1 from RPR.CG48 a where a.CG48EJRD = " + dAnt.get("G48") + " and a.CG48NMOP = x.CG48NMOP)" : null;
            if (enAnt != null) {
                regla(obs, d, "G48", "CG48", ObservacionValidacionG.ERROR,
                        "Operación que no viene de la G48 del mes anterior ni de la G46 de este mes",
                        "not (" + enG46 + " or " + enAnt + ")", "x.CG48NMOP");
                try {
                    long actual = contar("select count(*) from RPR.CG48 x where x.CG48EJRD = " + d.get("G48"));
                    long anterior = contar("select count(*) from RPR.CG48 x where x.CG48EJRD = " + dAnt.get("G48"));
                    long altas = d.containsKey("G46") ? contar("select count(*) from RPR.CG46 x where x.CG46EJRD = " + d.get("G46")) : 0;
                    long bajas = d.containsKey("G49") ? contar("select count(*) from RPR.CG49 x where x.CG49EJRD = " + d.get("G49")) : 0;
                    if (actual != anterior + altas - bajas) {
                        obs.add(new ObservacionValidacionG("G48", ObservacionValidacionG.ADVERTENCIA,
                                "Operaciones de la G48 (" + actual + ") distintas de las del mes anterior (" + anterior + ") + altas G46 ("
                                        + altas + ") − cancelaciones G49 (" + bajas + ")", Math.abs(actual - (anterior + altas - bajas)), null));
                    }
                } catch (Throwable e) {
                    obs.add(noSePudoEvaluar("G48", ObservacionValidacionG.ADVERTENCIA, "conteo de la G48 contra el mes anterior, las altas y las bajas", e));
                }
            }
        }
        // ---- G48: reglas de los acuses de junio y julio 2025 (C41, 24-nov-2026) ----
        if (d.containsKey("G48")) {
            regla(obs, d, "G48", "CG48", ObservacionValidacionG.ERROR,
                    "Cuenta individual mayor a cero de un sujeto que la Super tiene como jubilado («J») en su base G45 (error 12092)",
                    "x.CG48VTCI > 0 and exists (select 1 from RPR.SG45 s where s.SG45IDSJ = x.CG48IDSJ and s.SG45TPPR = 'J')",
                    "x.CG48NMOP");
            regla(obs, d, "G48", "CG48", ObservacionValidacionG.ERROR,
                    "Valor por vencer en cero con saldo vencido y mora de hasta 30 días (60 en hipotecario) (error 12093)",
                    "nvl(x.CG48VPVN, 0) = 0 and nvl(x.CG48VLVN, 0) > 0 and nvl(x.CG48DDMR, 0) <= case when x.CG48TPCR = 'H' then 60 else 30 end",
                    "x.CG48NMOP");
            // La Super reparte el por vencer en original (1301/1305/1309) o reestructurado (1303/1307/1311) por el estado con
            // que se reportó la operación en la G46. Si el producto del SAA no coincide, el B17 descuadra (70632, D-155).
            regla(obs, d, "G48", "CG48", ObservacionValidacionG.ERROR,
                    "Estado reportado en la G46 (original / reestructurada) distinto del producto del SAA: descuadra la 1301-1311 del B17",
                    "exists (select 1 from (select CG46NMOP op, CG46EDLO e from RPR.CG46 union all select HM46NMOP, HM46EDLO from RPR.HM46) h"
                    + " where h.op = x.CG48NMOP and ((h.e = 'E' and not " + PRODUCTO_REESTR + ") or (h.e = 'N' and " + PRODUCTO_REESTR + ")))",
                    "x.CG48NMOP");
            // C44 (D-156 d, 24-nov-2026): el «cuadre contable» de la Super (error 12087), cuenta por cuenta.
            regla(obs, d, "G48", "CG48", ObservacionValidacionG.ERROR,
                    "Operación sin estado en la G46 (ni en el histórico HM46) ni préstamo en el SAA: no se sabe en qué cuenta 13xx va su saldo",
                    "not exists (select 1 from RPR.CG46 n where n.CG46NMOP = x.CG48NMOP)"
                    + " and not exists (select 1 from RPR.HM46 h where h.HM46NMOP = x.CG48NMOP)"
                    + " and not exists (select 1 from CRD.PRST p where to_char(p.PRSTIDAS) = x.CG48NMOP)",
                    "x.CG48NMOP");
            regla(obs, d, "G48", "CG48", ObservacionValidacionG.ERROR,
                    "Tipo de crédito distinto de Q, P o H: su saldo no entra en el cuadre de la 1301-1312",
                    "nvl(x.CG48TPCR, '?') not in ('Q', 'P', 'H')", "x.CG48NMOP");
            cuadreContableG48(obs, d.get("G48"), anio, mes);
            // D-156 (4), umbral de 20 USD desde el 24-nov: un préstamo al que le quedan menos de 20 USD seguramente se dio por pagado (cobrando de la cuenta
            // individual o condonando): se avisa para que lo decida el responsable.
            regla(obs, d, "G48", "CG48", ObservacionValidacionG.ADVERTENCIA,
                    "Préstamo con saldo menor a 20 USD: confirmar si se dio por pagado (cuenta individual o condonación)",
                    com.saa.ejb.rpr.util.CondicionesG48.SALDO_MENOR_20, // la misma condicion del control G48_SALDO_MENOR_20 del semaforo (I15)
                    "x.CG48NMOP");
        }
        // ---- G49 ----
        if (d.containsKey("G49") && dAnt.containsKey("G48")) {
            // D-207: la G49 puede traer una operación concedida y cancelada en el mismo mes (GeneracionG49ServiceImpl.yaNoEstabaEnLaG48):
            // si está en la G46 de este mes, no es error.
            String exentaPorG46 = d.containsKey("G46")
                    ? " and not exists (select 1 from RPR.CG46 n where n.CG46EJRD = " + d.get("G46") + " and n.CG46NMOP = x.CG49NMOP)" : "";
            regla(obs, d, "G49", "CG49", ObservacionValidacionG.ERROR, "Cancelación de una operación que no estaba en la G48 del mes anterior",
                    "not exists (select 1 from RPR.CG48 a where a.CG48EJRD = " + dAnt.get("G48") + " and a.CG48NMOP = x.CG49NMOP)"
                            + exentaPorG46,
                    "x.CG49NMOP");
        }
        // ---- L-3 (28-nov-2026): reglas (a)–(e), todas en ERROR: la validación bloquea la presentación ----
        reglasL3(obs, d, dAnt);
        // ---- N-11 (28-nov-2026): reglas (b), (c) y (e), todas en ERROR ----
        reglasN11(obs, d, dAnt, periodo);
        // ---- G51 ----
        if (d.containsKey("G46")) {
            String enG51 = d.containsKey("G51") ? "exists (select 1 from RPR.CG51 w where w.CG51EJRD = " + d.get("G51") + " and w.CG51NMOP = x.CG46NMOP)" : "1 = 0";
            regla(obs, d, "G46", "CG46", ObservacionValidacionG.ERROR, "Alta de la G46 sin su garantía en la G51",
                    "not " + enG51, "x.CG46NMOP");
        }
        // ---- conteo de cada detalle frente a sus filas (la cabecera del archivo sale de EJRDCNRG) ----
        for (Map.Entry<String, Long> e : d.entrySet()) {
            String tabla = "C" + e.getKey();
            try {
                Long declarado = ((Number) filas("select nvl(EJRDCNRG, 0) from RPR.EJRD where EJRDCDGO = ?", e.getValue()).get(0)[0]).longValue();
                long nFilas = contar("select count(*) from RPR." + tabla + " x where x." + tabla + "EJRD = " + e.getValue());
                if (declarado != nFilas) {
                    obs.add(new ObservacionValidacionG(e.getKey(), ObservacionValidacionG.ERROR,
                            "Registros declarados en la ejecución (" + declarado + ") distintos de las filas generadas (" + nFilas + ")",
                            Math.abs(declarado - nFilas), null));
                }
            } catch (Throwable ex) {
                obs.add(noSePudoEvaluar(e.getKey(), ObservacionValidacionG.ERROR, "conteo de registros declarados contra las filas generadas", ex));
            }
        }
        return obs;
    }

    @Override
    public String resumen(List<ObservacionValidacionG> observaciones) {
        List<ObservacionValidacionG> errores = observaciones.stream()
                .filter(o -> ObservacionValidacionG.ERROR.equals(o.getNivel())).collect(Collectors.toList());
        if (errores.isEmpty()) {
            long adv = observaciones.size();
            return adv == 0 ? "validación previa sin errores" : "validación previa sin errores, " + adv + " advertencia(s)";
        }
        Map<String, Long> porG = new LinkedHashMap<>();
        for (ObservacionValidacionG o : errores) porG.merge(o.getEstructura(), o.getCantidad() != null ? o.getCantidad() : 1L, Long::sum);
        return "VALIDACIÓN PREVIA: errores que la Super rechazaría en " + porG.entrySet().stream()
                .map(e -> e.getKey() + " (" + e.getValue() + ")").collect(Collectors.joining(", "))
                + "; detalle en GET /ejrc/validar/{codigo}";
    }

    // ------------------------------------------------------------------------------------------------------------

    private static final String ENTIDAD_41 = "(select min(e.ENTDCDGO) from CRD.ENTD e where e.ENTDNMID = x.CG41IDPR)";
    private static final String ENTIDAD_45 = "(select min(e.ENTDCDGO) from CRD.ENTD e where e.ENTDNMID = x.CG45IDSJ)";
    /** C41: la operación de la fila x de la G48 es de un producto reestructurado del SAA. */
    private static final String PRODUCTO_REESTR = "exists (select 1 from CRD.PRST p join CRD.PRDC r on r.PRDCCDGO = p.PRDCCDGO"
            + " where to_char(p.PRSTIDAS) = x.CG48NMOP and upper(r.PRDCNMBR) like '%RESTRUCTURADO%')";

    @SuppressWarnings("unchecked")
    private Map<String, Long> detalles(Long codigoEjrc) {
        Map<String, Long> m = new HashMap<>();
        List<Object[]> filas = em.createNativeQuery("select EJRDTPRP, EJRDCDGO from RPR.EJRD where EJRCCDGO = :e")
                .setParameter("e", codigoEjrc).getResultList();
        for (Object[] f : filas) m.put(String.valueOf(f[0]).trim(), ((Number) f[1]).longValue());
        return m;
    }

    private Long ultimaEjecucion(long periodo) {
        Object r = em.createNativeQuery("select max(EJRCCDGO) from RPR.EJRC where EJRCANOO * 100 + EJRCMESS = :p and EJRCESTD in (3, 4)")
                .setParameter("p", periodo).getSingleResult();
        return r != null ? ((Number) r).longValue() : null;
    }

    private long contar(String sql) throws java.sql.SQLException {
        return ((Number) filas(sql).get(0)[0]).longValue();
    }

    /**
     * Una consulta de una regla, por JDBC sobre la conexion de la transaccion (Session.doWork), NO por JPA: una consulta nativa que falla por
     * JPA marca la transaccion para rollback y se lleva las demas reglas (y el 500 del candado). Por JDBC un error solo lanza SQLException y la
     * transaccion sigue sirviendo. Los parametros van posicionales (?). Package-private para que las pruebas la reemplacen.
     */
    List<Object[]> filas(String sql, Object... parametros) throws java.sql.SQLException {
        final List<Object[]> salida = new ArrayList<>();
        final java.sql.SQLException[] error = new java.sql.SQLException[1];
        em.unwrap(org.hibernate.Session.class).doWork(conexion -> {
            try (java.sql.PreparedStatement ps = conexion.prepareStatement(sql)) {
                for (int i = 0; i < parametros.length; i++) {
                    ps.setObject(i + 1, parametros[i]);
                }
                try (java.sql.ResultSet rs = ps.executeQuery()) {
                    int columnas = rs.getMetaData().getColumnCount();
                    while (rs.next()) {
                        Object[] fila = new Object[columnas];
                        for (int c = 0; c < columnas; c++) {
                            fila[c] = rs.getObject(c + 1);
                        }
                        salida.add(fila);
                    }
                }
            } catch (java.sql.SQLException e) {
                error[0] = e;
            }
        });
        if (error[0] != null) {
            throw error[0];
        }
        return salida;
    }

    /**
     * {@code true} si los parentesis del SQL estan balanceados, IGNORANDO lo que va entre comillas simples (un «(» dentro de un literal no cuenta;
     * una comilla doble '' dentro de un literal se lee como cerrar y abrir). Es la defensa contra el ORA-00907 de la regresion de prod-1130: una
     * regla con el SQL mal armado no se ejecuta, se informa.
     */
    static boolean parentesisBalanceados(String sql) {
        if (sql == null) {
            return false;
        }
        int profundidad = 0;
        boolean enLiteral = false;
        for (int i = 0; i < sql.length(); i++) {
            char c = sql.charAt(i);
            if (c == '\'') {
                enLiteral = !enLiteral;
            } else if (!enLiteral) {
                if (c == '(') {
                    profundidad++;
                } else if (c == ')') {
                    profundidad--;
                    if (profundidad < 0) {
                        return false;
                    }
                }
            }
        }
        return profundidad == 0 && !enLiteral;
    }

    /**
     * La observacion de una regla que no se pudo evaluar, con el NIVEL de esa regla: una regla ERROR que no se evalua da ERROR (la ejecucion queda
     * en 4 y el candado responde con la falla); una regla ADVERTENCIA da ADVERTENCIA y no bloquea.
     */
    static ObservacionValidacionG noSePudoEvaluar(String estructura, String nivel, String regla, String motivo) {
        String m = motivo == null ? "sin detalle" : motivo.replace('\n', ' ').replace('\r', ' ').trim();
        return new ObservacionValidacionG(estructura, nivel,
                "la regla " + regla + " no se pudo evaluar: " + (m.length() > 200 ? m.substring(0, 200) : m), 1L, null);
    }

    static ObservacionValidacionG noSePudoEvaluar(String estructura, String nivel, String regla, Throwable e) {
        return noSePudoEvaluar(estructura, nivel, regla, e.getMessage() != null ? e.getMessage() : e.getClass().getSimpleName());
    }

    /** C44: nombres de los códigos B17 de cartera bruta. */
    private static final String[][] CODIGOS_13 = {
        {"1301", "quirografarios por vencer"}, {"1302", "quirografarios refinanciados por vencer"},
        {"1303", "quirografarios reestructurados por vencer"}, {"1304", "quirografarios vencidos"},
        {"1305", "prendarios por vencer"}, {"1306", "prendarios refinanciados por vencer"},
        {"1307", "prendarios reestructurados por vencer"}, {"1308", "prendarios vencidos"},
        {"1309", "hipotecarios por vencer"}, {"1310", "hipotecarios refinanciados por vencer"},
        {"1311", "hipotecarios reestructurados por vencer"}, {"1312", "hipotecarios vencidos"}};

    /**
     * C44 (D-156 d, 24-nov-2026): réplica del «cuadre contable» de la Super (error 12087) sobre la G48 de la ejecución.
     * El por vencer de cada operación va a la cuenta de su tipo de crédito (Q 1301, P 1305, H 1309) según el estado con
     * que se reportó en la G46 (N original +0, V/F refinanciado +1, E reestructurado +2); el vencido va a 1304 / 1308 /
     * 1312 sin importar el estado. Cada cuenta tiene que ser igual, al centavo, al saldo contable al corte (lo que sale
     * en el B17). Rechazos que la motivaron: G48 de junio 2025 (1309 contra 1311, la 70632) y de julio 2025 (1301 contra
     * 1304, 58,97 de cuotas que vencían el 31/07). SQL directo sobre CNT.DTAS (como el generador del B17): llamar al
     * generador desde aquí marcaría la transacción para rollback si fallara.
     */
    @SuppressWarnings("unchecked")
    private void cuadreContableG48(List<ObservacionValidacionG> obs, Long g48, long anio, long mes) {
        try {
            Map<String, java.math.BigDecimal> g = new HashMap<>();
            List<Object[]> filasG = filas(
                    "with est as ("
                    + " select n.CG46NMOP op, max(trim(n.CG46EDLO)) keep (dense_rank last order by n.CG46EJRD) e"
                    + "   from RPR.CG46 n join RPR.EJRD j on j.EJRDCDGO = n.CG46EJRD and j.EJRDESTD = 1 group by n.CG46NMOP"
                    + " union all"
                    + " select h.HM46NMOP, trim(h.HM46EDLO) from RPR.HM46 h"
                    + "  where not exists (select 1 from RPR.CG46 n join RPR.EJRD j on j.EJRDCDGO = n.CG46EJRD and j.EJRDESTD = 1"
                    + "                     where n.CG46NMOP = h.HM46NMOP)"
                    + "), gg as ("
                    + " select case x.CG48TPCR when 'Q' then 1300 when 'P' then 1304 when 'H' then 1308 end base,"
                    // Sin G46 propia (la base G46 de la Super viene de años atrás): el estado sale del producto del SAA, que
                    // desde D-155 coincide con la Super (RESTRUCTURADO = E; el resto, incluida la novación, N).
                    + "        coalesce(est.e, (select case when upper(r.PRDCNMBR) like '%RESTRUCTURADO%' then 'E' else 'N' end"
                    + "          from CRD.PRST p join CRD.PRDC r on r.PRDCCDGO = p.PRDCCDGO where to_char(p.PRSTIDAS) = x.CG48NMOP"
                    + "          fetch first 1 rows only)) e,"
                    + "        nvl(x.CG48VPVN, 0) vpvn, nvl(x.CG48VLVN, 0) vlvn"
                    + "   from RPR.CG48 x left join est on est.op = x.CG48NMOP where x.CG48EJRD = ?)"
                    + " select to_char(base + case e when 'N' then 1 when 'V' then 2 when 'F' then 2 when 'E' then 3 end), sum(vpvn)"
                    + "   from gg where base is not null and e in ('N', 'V', 'F', 'E') group by base, e"
                    + " union all"
                    + " select to_char(base + 4), sum(vlvn) from gg where base is not null group by base", g48);
            for (Object[] f : filasG) {
                g.merge(String.valueOf(f[0]), redondea2(f[1]), java.math.BigDecimal::add);
            }
            Object emp = filas("select min(PJRQCDGO) from CNT.RPRT where RPRTCDES = 'B17'").get(0)[0];
            if (emp == null) {
                obs.add(new ObservacionValidacionG("G48", ObservacionValidacionG.ADVERTENCIA,
                        "No se pudo medir el cuadre contable: no está definido el reporte B17 (CNT.RPRT)", 1L, null));
                return;
            }
            java.time.LocalDate corteSig = java.time.LocalDate.of((int) anio, (int) mes, 1).plusMonths(1);
            Map<String, java.math.BigDecimal> c = new HashMap<>();
            List<Object[]> filasC = filas(
                    "select substr(regexp_replace(p.PLNNCNTA, '[^0-9A-Za-z]', ''), 1, 4) cod,"
                    + "       sum(nvl(d.DTASDBEE, 0)) - sum(nvl(d.DTASHBRR, 0))"
                    + "  from CNT.DTAS d join CNT.ASNT a on a.ASNTCDGO = d.ASNTCDGO join CNT.PLNN p on p.PLNNCDGO = d.PLNNCDGO"
                    + " where a.PJRQCDGO = ? and a.ASNTESTD in (1, 3) and a.ASNTFCHA < ?"
                    + "   and substr(regexp_replace(p.PLNNCNTA, '[^0-9A-Za-z]', ''), 1, 4) between '1301' and '1312'"
                    + " group by substr(regexp_replace(p.PLNNCNTA, '[^0-9A-Za-z]', ''), 1, 4)",
                    ((Number) emp).longValue(), java.sql.Date.valueOf(corteSig));
            for (Object[] f : filasC) {
                c.put(String.valueOf(f[0]), redondea2(f[1]));
            }
            for (String[] cod : CODIGOS_13) {
                java.math.BigDecimal vg = g.getOrDefault(cod[0], java.math.BigDecimal.ZERO.setScale(2));
                java.math.BigDecimal vc = c.getOrDefault(cod[0], java.math.BigDecimal.ZERO.setScale(2));
                if (vg.compareTo(vc) != 0) {
                    obs.add(new ObservacionValidacionG("G48", ObservacionValidacionG.ERROR,
                            "Cuadre contable de la Super (12087): " + cod[0] + " " + cod[1] + " — G48 " + vg.toPlainString()
                            + " ≠ contabilidad (B17) " + vc.toPlainString() + " (diferencia " + vg.subtract(vc).toPlainString()
                            + ")", 1L, null));
                }
            }
        } catch (Throwable e) {
            obs.add(new ObservacionValidacionG("G48", ObservacionValidacionG.ADVERTENCIA,
                    "No se pudo medir el cuadre contable de la G48 contra la 1301-1312: " + e.getMessage(), 1L, null));
        }
    }

    private static java.math.BigDecimal redondea2(Object valor) {
        if (valor == null) {
            return java.math.BigDecimal.ZERO.setScale(2);
        }
        return new java.math.BigDecimal(valor.toString()).setScale(2, java.math.RoundingMode.HALF_UP);
    }

    /** Estructuras con detalle numérico que revisa la regla (a). */
    private static final String[] ESTRUCTURAS_NUMERICAS = {"G40", "G41", "G42", "G43", "G44", "G45", "G46", "G47", "G48", "G49", "G50", "G51"};

    /**
     * L-3: reglas (a)–(e) de {@code docs/logica-negocio/rpr/L3-VALIDACION-G-BLOQUEA.md} §2. Todas en ERROR.
     */
    @SuppressWarnings("unchecked")
    private void reglasL3(List<ObservacionValidacionG> obs, Map<String, Long> d, Map<String, Long> dAnt) {
        System.out.println("Ingresa al metodo reglasL3 con estructuras: " + d.keySet());
        // (a) valor negativo en cualquier columna NUMBER de cada detalle G40-G51 (salvo las que terminan en CDGO o EJRD).
        for (String g : ESTRUCTURAS_NUMERICAS) {
            if (!d.containsKey(g)) continue;
            String tabla = "C" + g;
            List<Object[]> cols;
            try {
                cols = filas("select COLUMN_NAME, DATA_TYPE from ALL_TAB_COLUMNS"
                        + " where OWNER = 'RPR' and TABLE_NAME = ? order by COLUMN_ID", tabla);
            } catch (Throwable e) {
                obs.add(noSePudoEvaluar(g, ObservacionValidacionG.ERROR, "de las columnas de la " + tabla, e));
                continue;
            }
            boolean tieneNmop = false;
            for (Object[] c : cols) if ((tabla + "NMOP").equals(String.valueOf(c[0]))) tieneNmop = true;
            String ejemplo = null;
            if (tieneNmop) {
                ejemplo = "x." + tabla + "NMOP";
            } else if ("G41".equals(g)) {
                ejemplo = ENTIDAD_41;
            } else if ("G45".equals(g)) {
                ejemplo = ENTIDAD_45;
            } else if ("G42".equals(g)) {
                ejemplo = "(select min(e.ENTDCDGO) from CRD.ENTD e where e.ENTDNMID = x.CG42IDPR)";
            } else if ("G43".equals(g)) {
                ejemplo = "(select min(e.ENTDCDGO) from CRD.ENTD e where e.ENTDNMID = x.CG43IDPR)";
            } else if ("G44".equals(g)) {
                ejemplo = "(select min(e.ENTDCDGO) from CRD.ENTD e where e.ENTDNMID = x.CG44IDJB)";
            }
            for (Object[] c : cols) {
                String col = String.valueOf(c[0]);
                if (!"NUMBER".equals(String.valueOf(c[1])) || col.endsWith("CDGO") || col.endsWith("EJRD")) continue;
                if (!col.matches("[A-Z0-9_]+")) continue;
                String condicion = "x." + col + " < 0";
                if (ejemplo != null) {
                    regla(obs, d, g, tabla, ObservacionValidacionG.ERROR, "Valor negativo en " + col, condicion, ejemplo);
                } else {
                    reglaSinEjemplos(obs, g, ObservacionValidacionG.ERROR, "Valor negativo en " + col,
                            " from RPR." + tabla + " x where x." + tabla + "EJRD = " + d.get(g) + " and " + condicion);
                }
            }
        }
        // (b) operación en la G48 y en la G49 del mismo mes.
        if (d.containsKey("G48") && d.containsKey("G49")) {
            regla(obs, d, "G49", "CG49", ObservacionValidacionG.ERROR, "Operación que está en la G48 y en la G49 del mismo mes",
                    "exists (select 1 from RPR.CG48 a where a.CG48EJRD = " + d.get("G48") + " and a.CG48NMOP = x.CG49NMOP)", "x.CG49NMOP");
        }
        // (c) operación de la G48 del mes anterior que no sigue ni en la G48 ni en la G49 de este mes.
        if (d.containsKey("G48") && dAnt.containsKey("G48")) {
            String enG49 = d.containsKey("G49")
                    ? " and not exists (select 1 from RPR.CG49 c where c.CG49EJRD = " + d.get("G49") + " and c.CG49NMOP = a.CG48NMOP)" : "";
            reglaDesde(obs, "G48", ObservacionValidacionG.ERROR,
                    "Operación de la G48 del mes anterior que no está en la G48 ni en la G49 de este mes",
                    " from RPR.CG48 a where a.CG48EJRD = " + dAnt.get("G48")
                            + " and not exists (select 1 from RPR.CG48 b where b.CG48EJRD = " + d.get("G48") + " and b.CG48NMOP = a.CG48NMOP)"
                            + enG49,
                    "a.CG48NMOP");
        }
        // (d) operación repetida en la G48 (la cantidad es el número de operaciones repetidas, no de filas).
        if (d.containsKey("G48")) {
            reglaDesde(obs, "G48", ObservacionValidacionG.ERROR, "Operación repetida en la G48",
                    " from (select CG48NMOP op from RPR.CG48 where CG48EJRD = " + d.get("G48")
                            + " group by CG48NMOP having count(*) > 1) x",
                    "x.op");
        }
        // (e) alta de la G46 que no está en la G48 (ni en la G49: concedida y cancelada en el mes) de este mes.
        if (d.containsKey("G46") && d.containsKey("G48")) {
            String enG49 = d.containsKey("G49")
                    ? " and not exists (select 1 from RPR.CG49 c where c.CG49EJRD = " + d.get("G49") + " and c.CG49NMOP = x.CG46NMOP)" : "";
            regla(obs, d, "G46", "CG46", ObservacionValidacionG.ERROR, "Alta de la G46 que no está en la G48 de este mes",
                    "not exists (select 1 from RPR.CG48 g where g.CG48EJRD = " + d.get("G48") + " and g.CG48NMOP = x.CG46NMOP)" + enG49,
                    "x.CG46NMOP");
        }
    }

    /**
     * N-11: (b) sujeto que salió de la G42 sin pasar a la G43 ni a la G44; (c) G49 contra las G49 ya presentadas; (e) caracteres fuera de
     * ASCII en las columnas de texto. Controles, no cambian lo que se genera: van en ERROR y sin propiedad.
     */
    @SuppressWarnings("unchecked")
    private void reglasN11(List<ObservacionValidacionG> obs, Map<String, Long> d, Map<String, Long> dAnt, long periodo) {
        System.out.println("Ingresa al metodo reglasN11 con estructuras: " + d.keySet());
        // (b) G44 <-> G42: estaba en la G42 del mes anterior y ya no esta en la G42, la G43 ni la G44 de este mes.
        if (d.containsKey("G42") && dAnt.containsKey("G42")) {
            String enG43 = d.containsKey("G43")
                    ? " and not exists (select 1 from RPR.CG43 c where c.CG43EJRD = " + d.get("G43") + " and c.CG43IDPR = a.CG42IDPR)" : "";
            String enG44 = d.containsKey("G44")
                    ? " and not exists (select 1 from RPR.CG44 j where j.CG44EJRD = " + d.get("G44") + " and j.CG44IDJB = a.CG42IDPR)" : "";
            reglaDesde(obs, "G42", ObservacionValidacionG.ERROR,
                    "Sujeto que salió de la G42 (estaba en la del mes anterior) y no está en la G43 ni en la G44 de este mes",
                    " from RPR.CG42 a where a.CG42EJRD = " + dAnt.get("G42")
                            + " and not exists (select 1 from RPR.CG42 b where b.CG42EJRD = " + d.get("G42") + " and b.CG42IDPR = a.CG42IDPR)"
                            + enG43 + enG44,
                    "(select min(e.ENTDCDGO) from CRD.ENTD e where e.ENTDNMID = a.CG42IDPR)");
        }
        // (c) la G49 de esta ejecucion no repite una cancelacion ya presentada: en el historico HM49 (G49 presentadas) o en la
        // CG49 de una ejecucion COMPLETA (estado 3) de un periodo anterior (siempre < periodo: nunca el mismo mes). Detras de la
        // propiedad saa.rpr.g49ContraPresentadas (apagada): HM49 no tiene periodo usable y podria marcar toda la G49 del mes.
        if (g49ContraPresentadasActiva() && d.containsKey("G49")) {
            regla(obs, d, "G49", "CG49", ObservacionValidacionG.ERROR,
                    "Operación cancelada que ya se canceló en una G49 presentada antes",
                    "(exists (select 1 from RPR.HM49 h where trim(h.HM49NMOP) = trim(x.CG49NMOP))"
                            + " or exists (select 1 from RPR.CG49 p join RPR.EJRD pj on pj.EJRDCDGO = p.CG49EJRD"
                            + " join RPR.EJRC pc on pc.EJRCCDGO = pj.EJRCCDGO"
                            + " where trim(p.CG49NMOP) = trim(x.CG49NMOP) and pc.EJRCESTD = 3"
                            + " and pc.EJRCANOO * 100 + pc.EJRCMESS < " + periodo + "))",
                    "x.CG49NMOP");
        }
        // (e) formato: cualquier caracter fuera del ASCII imprimible (incluido el tabulador) rompe el TXT. Una observacion por estructura y columna.
        // Nivel: ADVERTENCIA por defecto; ERROR con saa.rpr.gSoloAscii=true (la Super acepta tildes? sin el manual no se sabe).
        final String nivelAscii = soloAscii() ? ObservacionValidacionG.ERROR : ObservacionValidacionG.ADVERTENCIA;
        for (String g : ESTRUCTURAS_NUMERICAS) {
            if (!d.containsKey(g)) continue;
            String tabla = "C" + g;
            List<Object[]> cols;
            try {
                cols = filas("select COLUMN_NAME, DATA_TYPE from ALL_TAB_COLUMNS"
                        + " where OWNER = 'RPR' and TABLE_NAME = ? order by COLUMN_ID", tabla);
            } catch (Throwable e) {
                obs.add(noSePudoEvaluar(g, nivelAscii, "de las columnas de la " + tabla, e));
                continue;
            }
            boolean tieneNmop = false;
            for (Object[] c : cols) if ((tabla + "NMOP").equals(String.valueOf(c[0]))) tieneNmop = true;
            String ejemplo = ejemploDe(g, tabla, tieneNmop);
            for (Object[] c : cols) {
                String col = String.valueOf(c[0]);
                String tipo = String.valueOf(c[1]);
                if (!("VARCHAR2".equals(tipo) || "CHAR".equals(tipo)) || !col.matches("[A-Z0-9_]+")) continue;
                String condicion = com.saa.ejb.rpr.util.CondicionAscii.fueraDeAscii("x." + col);
                if (ejemplo != null) {
                    regla(obs, d, g, tabla, nivelAscii, "Carácter fuera de ASCII en " + col, condicion, ejemplo);
                } else {
                    reglaSinEjemplos(obs, g, nivelAscii, "Carácter fuera de ASCII en " + col,
                            " from RPR." + tabla + " x where x." + tabla + "EJRD = " + d.get(g) + " and " + condicion);
                }
            }
        }
    }

    /** N-11 (c): propiedad de sistema; apagada por defecto. Encendida, corre la regla «G49 contra las G49 presentadas». */
    public static final String PROPIEDAD_G49_CONTRA_PRESENTADAS = "saa.rpr.g49ContraPresentadas";

    /** N-11 (e): propiedad de sistema; apagada por defecto. Apagada, los caracteres fuera de ASCII son ADVERTENCIA; encendida, ERROR. */
    public static final String PROPIEDAD_SOLO_ASCII = "saa.rpr.gSoloAscii";

    /** {@code true} si {@link #PROPIEDAD_G49_CONTRA_PRESENTADAS} esta encendida. */
    public static boolean g49ContraPresentadasActiva() {
        return Boolean.parseBoolean(System.getProperty(PROPIEDAD_G49_CONTRA_PRESENTADAS, "false").trim());
    }

    /** {@code true} si {@link #PROPIEDAD_SOLO_ASCII} esta encendida. */
    public static boolean soloAscii() {
        return Boolean.parseBoolean(System.getProperty(PROPIEDAD_SOLO_ASCII, "false").trim());
    }

    /** Ejemplo (operacion o codigo de entidad) de las filas de una estructura, o null si no hay una columna de identificacion. */
    private static String ejemploDe(String g, String tabla, boolean tieneNmop) {
        if (tieneNmop) return "x." + tabla + "NMOP";
        switch (g) {
            case "G41": return ENTIDAD_41;
            case "G45": return ENTIDAD_45;
            case "G42": return "(select min(e.ENTDCDGO) from CRD.ENTD e where e.ENTDNMID = x.CG42IDPR)";
            case "G43": return "(select min(e.ENTDCDGO) from CRD.ENTD e where e.ENTDNMID = x.CG43IDPR)";
            case "G44": return "(select min(e.ENTDCDGO) from CRD.ENTD e where e.ENTDNMID = x.CG44IDJB)";
            default: return null;
        }
    }

    /**
     * Ejecuta UNA regla, aislada: arma el conteo y los ejemplos, verifica que los parentesis esten balanceados ANTES de ejecutar (si no, no
     * ejecuta y agrega una observacion del nivel de la regla «la regla ... no se pudo evaluar: SQL mal armado») y corre por JDBC con su propio try (si la consulta falla,
     * agrega una observacion del nivel de la regla con el mensaje y las demas reglas siguen). Un ejemplo nulo no pide ejemplos.
     */
    void ejecutaRegla(List<ObservacionValidacionG> obs, String estructura, String nivel, String regla, String desde, String ejemplo) {
        String sqlCuenta = "select count(*)" + desde;
        String sqlEjemplos = ejemplo == null ? null : "select distinct to_char(" + ejemplo + ")" + desde + " fetch first 10 rows only";
        if (!parentesisBalanceados(sqlCuenta) || (sqlEjemplos != null && !parentesisBalanceados(sqlEjemplos))) {
            System.out.println("ValidacionEstructurasG: SQL mal armado en la regla " + regla);
            obs.add(noSePudoEvaluar(estructura, nivel, regla, "SQL mal armado"));
            return;
        }
        try {
            long n = ((Number) filas(sqlCuenta).get(0)[0]).longValue();
            if (n == 0) return;
            String ejemplos = null;
            if (sqlEjemplos != null) {
                List<Object[]> ej = filas(sqlEjemplos);
                ejemplos = ej.stream().map(o -> o[0] == null ? "?" : o[0].toString()).collect(Collectors.joining(", "));
            }
            obs.add(new ObservacionValidacionG(estructura, nivel, regla, n, ejemplos));
        } catch (Throwable e) {
            System.out.println("ValidacionEstructurasG: la regla " + regla + " fallo: " + e.getMessage());
            obs.add(noSePudoEvaluar(estructura, nivel, regla, e));
        }
    }

    /**
     * L-3: como {@link #regla} pero con el {@code from ... where} ya armado (otra tabla, otro mes, un group by): cuenta las
     * filas y toma hasta 10 ejemplos distintos de la expresión {@code ejemplo}.
     */
    private void reglaDesde(List<ObservacionValidacionG> obs, String estructura, String nivel, String regla, String desde, String ejemplo) {
        ejecutaRegla(obs, estructura, nivel, regla, desde, ejemplo);
    }

    /** L-3: igual que {@link #reglaDesde} pero sin ejemplos (tabla sin columna de identificación). */
    private void reglaSinEjemplos(List<ObservacionValidacionG> obs, String estructura, String nivel, String regla, String desde) {
        ejecutaRegla(obs, estructura, nivel, regla, desde, null);
    }

    private void regla(List<ObservacionValidacionG> obs, Map<String, Long> d, String estructura, String tabla, String nivel,
            String regla, String condicion, String ejemplo) {
        Long det = d.get(estructura);
        if (det == null) return;
        String desde = " from RPR." + tabla + " x where x." + tabla + "EJRD = " + det + " and " + condicion;
        ejecutaRegla(obs, estructura, nivel, regla, desde, ejemplo);
    }
}
