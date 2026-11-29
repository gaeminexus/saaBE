package com.saa.ejb.cnt.serviceImpl;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

import com.saa.basico.ejb.UsuarioValidacionService;
import com.saa.basico.util.IncomeException;
import com.saa.ejb.cnt.dao.DetallePlantillaDaoService;
import com.saa.ejb.cnt.service.AsientoContableService;
import com.saa.ejb.cnt.service.CierreEjercicioService;
import com.saa.ejb.cnt.service.EstadoCierreService;
import com.saa.ejb.cnt.service.PlantillaService;
import com.saa.ejb.cnt.service.ReglaCierreEjercicio;
import com.saa.ejb.cnt.service.ReglaSaldoContrario;
import com.saa.ejb.cnt.service.dto.ResultadoCierreEjercicio;
import com.saa.model.cnt.DetalleAsiento;
import com.saa.model.cnt.DetallePlantilla;
import com.saa.model.cnt.PlanCuenta;
import com.saa.model.cnt.TipoAsiento;
import com.saa.rubros.Estado;
import com.saa.rubros.PlantillasContabilidad;

import jakarta.ejb.EJB;
import jakarta.ejb.Stateless;
import jakarta.persistence.EntityManager;
import jakarta.persistence.PersistenceContext;
import jakarta.persistence.Query;

/** N-1: ver {@link CierreEjercicioService}. */
@Stateless
@SuppressWarnings("unchecked")
public class CierreEjercicioServiceImpl implements CierreEjercicioService {

    private static final String TIPO_ASIENTO = "DIARIO";

    @PersistenceContext
    EntityManager em;

    @EJB private PlantillaService plantillaService;
    @EJB private DetallePlantillaDaoService detallePlantillaDaoService;
    @EJB private AsientoContableService asientoContableService;
    @EJB private EstadoCierreService estadoCierreService;
    @EJB private UsuarioValidacionService usuarioValidacionService;

    @Override
    public ResultadoCierreEjercicio cerrarEjercicio(Long idEmpresa, Long anio, String usuario, boolean simular) throws Throwable {
        System.out.println("CierreEjercicioService.cerrarEjercicio - empresa: " + idEmpresa + " - anio: " + anio + " - simular: " + simular);
        if (idEmpresa == null || anio == null || anio < 2000 || anio > 2200) {
            throw new IncomeException("Empresa y año del ejercicio (p. ej. 2026) son obligatorios.");
        }
        int ejercicio = anio.intValue();
        LocalDate fecha = ReglaCierreEjercicio.fechaAsientos(ejercicio);
        ResultadoCierreEjercicio r = new ResultadoCierreEjercicio();
        r.setIdEmpresa(idEmpresa);
        r.setAnio(anio);
        r.setSimulado(simular);
        r.setFecha(fecha.toString());

        // Plantilla: las cuatro cuentas (3.4.03, 3.4.04, 3.4.01, 3.4.02) son papeles, nunca numeros en el codigo.
        Long idPlantilla = plantillaService.codigoByAlterno(PlantillasContabilidad.CIERRE_EJERCICIO, idEmpresa);
        if (idPlantilla == null || idPlantilla.longValue() == 0L) {
            throw new IncomeException("No existe la plantilla contable con codigo alterno " + PlantillasContabilidad.CIERRE_EJERCICIO
                    + " (cierre del ejercicio) para la empresa " + idEmpresa + ". Correr docs/logica-negocio/cnt/sql/416_N1_PLANTILLA_CIERRE_EJERCICIO.sql.");
        }
        Map<Integer, PlanCuenta> cuentasPlantilla = new LinkedHashMap<Integer, PlanCuenta>();
        int[] papeles = { ReglaCierreEjercicio.PAPEL_EXCEDENTE_EJERCICIO, ReglaCierreEjercicio.PAPEL_PERDIDA_EJERCICIO,
            ReglaCierreEjercicio.PAPEL_EXCEDENTE_ACUMULADO, ReglaCierreEjercicio.PAPEL_PERDIDA_ACUMULADA };
        for (int papel : papeles) {
            DetallePlantilla d = detallePlantillaDaoService.selectByPlantillaYAuxiliares(idPlantilla, papel, 0);
            if (d == null || d.getPlanCuenta() == null || d.getPlanCuenta().getCuentaContable() == null) {
                throw new IncomeException("La plantilla " + PlantillasContabilidad.CIERRE_EJERCICIO + " no define la cuenta del papel " + papel
                        + " (1 excedente del ejercicio, 2 pérdida del ejercicio, 3 excedentes acumulados, 4 pérdidas acumuladas).");
            }
            cuentasPlantilla.put(Integer.valueOf(papel), d.getPlanCuenta());
        }

        // Diciembre: aviso (no bloqueo) si aun no esta cerrado: el resultado puede cambiar despues del cierre.
        try {
            if (!estadoCierreService.contableCerrado(idEmpresa, Long.valueOf(ejercicio), Long.valueOf(12))) {
                r.getAvisos().add("El período contable de diciembre " + ejercicio + " no está cerrado: si todavía recibe movimientos, el resultado del ejercicio puede cambiar después de este cierre.");
            }
        } catch (Throwable e) {
            r.getAvisos().add("No se pudo comprobar si diciembre " + ejercicio + " está cerrado: " + e.getMessage());
        }

        // ------------------------------------------------------------------------------------ 1. cierre del ejercicio
        Long idCierreExistente = asientoConObservacion(idEmpresa, ReglaCierreEjercicio.MARCA_CIERRE + ejercicio + "%");
        if (idCierreExistente == null) {
            idCierreExistente = asientoConObservacion(idEmpresa, "%" + ReglaCierreEjercicio.codigoCie(ejercicio, 1).replaceFirst("-001$", "-") + "%");
        }
        ReglaCierreEjercicio.Plan cierre = null;
        long resultadoCent;
        if (idCierreExistente != null) {
            r.setYaCerrado(true);
            r.setIdAsientoCierre(idCierreExistente);
            resultadoCent = 0; // ya esta en los saldos de 3.4.03 / 3.4.04
        } else {
            cierre = ReglaCierreEjercicio.cierre(saldosDeResultados(idEmpresa, ejercicio));
            resultadoCent = cierre.resultado;
            r.setCuentasCerradas(cierre.cuentasCerradas);
        }

        // ------------------------------------------------------------------------------------ 2. traslado del resultado
        String cuenta03 = cuentasPlantilla.get(Integer.valueOf(ReglaCierreEjercicio.PAPEL_EXCEDENTE_EJERCICIO)).getCuentaContable().trim();
        String cuenta04 = cuentasPlantilla.get(Integer.valueOf(ReglaCierreEjercicio.PAPEL_PERDIDA_EJERCICIO)).getCuentaContable().trim();
        Long idTrasladoExistente = asientoConObservacion(idEmpresa, ReglaCierreEjercicio.MARCA_TRASLADO + ejercicio + "%");
        ReglaCierreEjercicio.Plan traslado = null;
        if (idTrasladoExistente != null) {
            r.setYaTrasladado(true);
            r.setIdAsientoTraslado(idTrasladoExistente);
        } else {
            // Saldo vigente de 3.4.03 y 3.4.04 al 1 de enero (incluye todo lo anterior) mas lo que el cierre pendiente les dejaria.
            long[] saldos = saldosCuentasResultado(idEmpresa, cuenta03, cuenta04, fecha);
            long[] efecto = ReglaCierreEjercicio.efectoDelCierreEnLasCuentas(resultadoCent);
            traslado = ReglaCierreEjercicio.traslado(saldos[0] + efecto[0], saldos[1] + efecto[1]);
            if (traslado.vacio()) {
                traslado = null;
            }
        }

        // ------------------------------------------------------------------------------------ resumen
        long abs = Math.abs(resultadoCent);
        if (cierre != null) {
            r.setTipoResultado(resultadoCent > 0 ? "EXCEDENTE" : (resultadoCent < 0 ? "PERDIDA" : "NULO"));
            r.setResultado(ReglaCierreEjercicio.enUnidades(abs));
            r.getLineas().add("CIERRE " + fecha + ": " + cierre.cuentasCerradas + " cuenta(s) de los grupos 4 y 5 contra "
                    + (resultadoCent > 0 ? "H " + cuenta03 : resultadoCent < 0 ? "D " + cuenta04 : "(resultado nulo, sin cuenta de resultado)")
                    + " por " + formato(abs));
            if (cierre.vacio()) {
                r.getLineas().add("Ninguna cuenta de los grupos 4 y 5 tiene saldo en " + ejercicio + ": nada que cerrar.");
            }
        }
        if (traslado != null) {
            double total = 0.0;
            for (ReglaCierreEjercicio.Linea l : traslado.lineas) {
                String cta = cuentasPlantilla.get(Integer.valueOf(l.papel)).getCuentaContable().trim();
                r.getLineas().add("TRASLADO " + fecha + ": " + (l.debe > 0 ? "D " : "H ") + cta + " " + formato(l.debe > 0 ? l.debe : l.haber));
                total += l.debe > 0 ? ReglaCierreEjercicio.enUnidades(l.debe) : 0.0;
            }
            r.setTrasladado(Math.round(total * 100.0) / 100.0);
        }
        boolean haceCierre = cierre != null && !cierre.vacio();
        boolean haceTraslado = traslado != null;
        if (!haceCierre && !haceTraslado) {
            r.setMensaje("El ejercicio " + ejercicio + " no tiene nada pendiente: cierre " + (r.isYaCerrado() ? "ya asentado (asiento " + r.getIdAsientoCierre() + ")" : "sin cuentas con saldo")
                    + ", traslado " + (r.isYaTrasladado() ? "ya asentado (asiento " + r.getIdAsientoTraslado() + ")" : "sin saldo en 3.4.03 ni 3.4.04") + ". No se repite.");
            return r;
        }
        if (simular) {
            r.setMensaje("Simulación: se asentaría " + (haceCierre ? "el cierre del ejercicio" : "") + (haceCierre && haceTraslado ? " y " : "")
                    + (haceTraslado ? "el traslado del resultado" : "") + " con fecha " + fecha + ". No se grabó nada.");
            return r;
        }

        // ------------------------------------------------------------------------------------ grabacion
        estadoCierreService.validarContableAbierto(idEmpresa, fecha, "el cierre del ejercicio " + ejercicio + " (asientos del 1 de enero)");
        String usuarioValido = usuarioValidacionService.validar(usuario);
        TipoAsiento tipo = tipoDiario(idEmpresa);
        StringBuilder grabados = new StringBuilder();
        if (haceCierre) {
            List<DetalleAsiento> lineas = new ArrayList<DetalleAsiento>();
            for (ReglaCierreEjercicio.Linea l : cierre.lineas) {
                PlanCuenta pc = l.cuenta != null ? planPorCuenta(idEmpresa, l.cuenta) : cuentasPlantilla.get(Integer.valueOf(l.papel));
                lineas.add(linea(pc, l.debe, l.haber, "Cierre del ejercicio " + ejercicio));
            }
            String obs = ReglaCierreEjercicio.MARCA_CIERRE + ejercicio + " " + ReglaCierreEjercicio.codigoCie(ejercicio, 1)
                    + " | Cierre del ejercicio " + ejercicio + ": saldo de las cuentas de resultados (grupos 4 y 5) al resultado del ejercicio";
            com.saa.model.cnt.Asiento a = asientoContableService.generarAsientoManual(idEmpresa, tipo, fecha, obs, usuarioValido, lineas);
            r.setIdAsientoCierre(a.getCodigo());
            grabados.append("cierre ").append(a.getCodigo());
        }
        if (haceTraslado) {
            List<DetalleAsiento> lineas = new ArrayList<DetalleAsiento>();
            for (ReglaCierreEjercicio.Linea l : traslado.lineas) {
                lineas.add(linea(cuentasPlantilla.get(Integer.valueOf(l.papel)), l.debe, l.haber, "Traslado del resultado del ejercicio " + ejercicio + " a resultados acumulados"));
            }
            String obs = ReglaCierreEjercicio.MARCA_TRASLADO + ejercicio + " " + ReglaCierreEjercicio.codigoCie(ejercicio, 2)
                    + " | Traslado del resultado del ejercicio " + ejercicio + " a excedentes / pérdidas acumuladas";
            com.saa.model.cnt.Asiento a = asientoContableService.generarAsientoManual(idEmpresa, tipo, fecha, obs, usuarioValido, lineas);
            r.setIdAsientoTraslado(a.getCodigo());
            grabados.append(grabados.length() > 0 ? " y " : "").append("traslado ").append(a.getCodigo());
        }
        r.setMensaje("Asentado con fecha " + fecha + ": " + grabados + ".");
        return r;
    }

    // ------------------------------------------------------------------------------------------------ lectura

    /** debe - haber (centavos) de cada cuenta de movimiento de 4 y 5 en el ejercicio, sin asientos de cierre (los del cuadre «#CIE-» ni los del motor). */
    private Map<String, Long> saldosDeResultados(Long idEmpresa, int ejercicio) {
        Query q = em.createNativeQuery(
                " SELECT d.DTASCNTA, SUM(NVL(d.DTASDBEE,0)) - SUM(NVL(d.DTASHBRR,0))"
                + " FROM CNT.DTAS d JOIN CNT.ASNT a ON a.ASNTCDGO = d.ASNTCDGO"
                + " JOIN CNT.PLNN p ON p.PLNNCNTA = d.DTASCNTA AND p.PJRQCDGO = :empresa AND p.PLNNTPOO = 2"
                + " WHERE a.PJRQCDGO = :empresa AND a.ASNTESTD IN (1, 3) AND a.ASNTFCHA >= :inicio AND a.ASNTFCHA < :fin"
                + "   AND (d.DTASCNTA LIKE '4.%' OR d.DTASCNTA LIKE '5.%')"
                + "   AND NVL(a.ASNTOBSR, ' ') NOT LIKE '%" + ReglaSaldoContrario.MARCA_CIERRE_EJERCICIO + "%'"
                + "   AND NVL(a.ASNTOBSR, ' ') NOT LIKE '" + ReglaSaldoContrario.PREFIJO_CIERRE_MOTOR + "%'"
                + " GROUP BY d.DTASCNTA");
        q.setParameter("empresa", idEmpresa);
        q.setParameter("inicio", java.sql.Date.valueOf(LocalDate.of(ejercicio, 1, 1)));
        q.setParameter("fin", java.sql.Date.valueOf(LocalDate.of(ejercicio + 1, 1, 1)));
        Map<String, Long> m = new LinkedHashMap<String, Long>();
        for (Object[] f : (List<Object[]>) q.getResultList()) {
            m.put(f[0].toString().trim(), Long.valueOf(ReglaCierreEjercicio.centavos(((Number) f[1]).doubleValue())));
        }
        return m;
    }

    /** debe - haber (centavos) acumulado hasta {@code fecha} inclusive de 3.4.03 y 3.4.04 (las cuentas de la plantilla). */
    private long[] saldosCuentasResultado(Long idEmpresa, String cuenta03, String cuenta04, LocalDate fecha) {
        Query q = em.createNativeQuery(
                " SELECT d.DTASCNTA, SUM(NVL(d.DTASDBEE,0)) - SUM(NVL(d.DTASHBRR,0))"
                + " FROM CNT.DTAS d JOIN CNT.ASNT a ON a.ASNTCDGO = d.ASNTCDGO"
                + " WHERE a.PJRQCDGO = :empresa AND a.ASNTESTD IN (1, 3) AND a.ASNTFCHA < :fin AND d.DTASCNTA IN (:c3, :c4)"
                + " GROUP BY d.DTASCNTA");
        q.setParameter("empresa", idEmpresa);
        q.setParameter("fin", java.sql.Date.valueOf(fecha.plusDays(1)));
        q.setParameter("c3", cuenta03);
        q.setParameter("c4", cuenta04);
        long[] s = new long[2];
        for (Object[] f : (List<Object[]>) q.getResultList()) {
            long v = ReglaCierreEjercicio.centavos(((Number) f[1]).doubleValue());
            String cta = f[0].toString().trim();
            if (cta.equals(cuenta03)) {
                s[0] = v;
            } else if (cta.equals(cuenta04)) {
                s[1] = v;
            }
        }
        return s;
    }

    /** Codigo del primer asiento vigente (activo o mayorizado) de la empresa cuya observacion cumple el patron; nulo si no hay. */
    private Long asientoConObservacion(Long idEmpresa, String patron) {
        List<Object> l = em.createNativeQuery(
                " SELECT MIN(a.ASNTCDGO) FROM CNT.ASNT a WHERE a.PJRQCDGO = :empresa AND a.ASNTESTD IN (1, 3) AND a.ASNTOBSR LIKE :patron")
                .setParameter("empresa", idEmpresa).setParameter("patron", patron).getResultList();
        return l.isEmpty() || l.get(0) == null ? null : Long.valueOf(((Number) l.get(0)).longValue());
    }

    private PlanCuenta planPorCuenta(Long idEmpresa, String cuenta) throws IncomeException {
        List<PlanCuenta> l = em.createQuery("select p from PlanCuenta p where p.empresa.codigo = :empresa and p.cuentaContable = :cuenta", PlanCuenta.class)
                .setParameter("empresa", idEmpresa).setParameter("cuenta", cuenta).getResultList();
        if (l.isEmpty()) {
            throw new IncomeException("La cuenta " + cuenta + " tiene saldo en el ejercicio pero no está en el plan de cuentas de la empresa " + idEmpresa + ".");
        }
        return l.get(0);
    }

    private TipoAsiento tipoDiario(Long idEmpresa) throws IncomeException {
        List<TipoAsiento> l = em.createQuery("select t from TipoAsiento t where t.empresa.codigo = :empresa and t.estado = :activo and upper(t.nombre) = :nombre order by t.codigo",
                TipoAsiento.class)
                .setParameter("empresa", idEmpresa).setParameter("activo", Long.valueOf(Estado.ACTIVO)).setParameter("nombre", TIPO_ASIENTO).getResultList();
        if (l.size() != 1) {
            throw new IncomeException("La empresa " + idEmpresa + " debe tener un solo tipo de asiento activo '" + TIPO_ASIENTO + "' (CNT.PLNT); tiene " + l.size() + ".");
        }
        return l.get(0);
    }

    private static DetalleAsiento linea(PlanCuenta pc, long debeCent, long haberCent, String descripcion) {
        DetalleAsiento l = new DetalleAsiento();
        l.setPlanCuenta(pc);
        l.setNumeroCuenta(pc.getCuentaContable());
        l.setNombreCuenta(pc.getNombre());
        l.setDescripcion(descripcion);
        l.setValorDebe(ReglaCierreEjercicio.enUnidades(debeCent));
        l.setValorHaber(ReglaCierreEjercicio.enUnidades(haberCent));
        return l;
    }

    private static String formato(long centavos) {
        return String.format(Locale.US, "%.2f", ReglaCierreEjercicio.enUnidades(centavos));
    }
}
