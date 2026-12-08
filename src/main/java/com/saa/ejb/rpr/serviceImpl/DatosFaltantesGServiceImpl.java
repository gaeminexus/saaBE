package com.saa.ejb.rpr.serviceImpl;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import com.saa.ejb.crd.dao.AporteDaoService;
import com.saa.ejb.crd.service.EntidadService;
import com.saa.ejb.crd.service.ExterService;
import com.saa.ejb.crd.service.ParticipeService;
import com.saa.ejb.rpr.service.DatosFaltantesGService;
import com.saa.ejb.rpr.service.HistoricoG44Service;
import com.saa.ejb.rpr.service.dto.ResultadoFaltantesG;
import com.saa.model.crd.Entidad;
import com.saa.model.crd.Exter;
import com.saa.model.crd.Participe;
import com.saa.model.rpr.HistoricoG44;
import com.saa.rubros.EstadoParticipeEntidad;

import jakarta.ejb.EJB;
import jakarta.ejb.Stateless;
import jakarta.ejb.TransactionAttribute;
import jakarta.ejb.TransactionAttributeType;
import jakarta.persistence.EntityManager;
import jakarta.persistence.PersistenceContext;

/**
 * L-6 — ver {@link DatosFaltantesGService}. Los sujetos salen de las filas CG41, CG43, CG44 y CG45 del detalle de cada estructura de la
 * ejecución; cada dato se resuelve contra el ORIGEN con las mismas reglas que usan los generadores (DatosPersonalesG de L-5, PRTCFCSL,
 * el parser del histórico de la G44). Consultas por sujeto: G41 hasta 4 (entidad, EXTR, partícipe y, solo si falta PRTCFCIF, primer
 * aporte), G45 2, G43 2, G44 2; las lecturas repetidas de un mismo sujeto se guardan en memoria durante la llamada.
 */
@Stateless
public class DatosFaltantesGServiceImpl implements DatosFaltantesGService {

    @PersistenceContext
    EntityManager em;

    @EJB private EntidadService entidadService;
    @EJB private ExterService exterService;
    @EJB private ParticipeService participeService;
    @EJB private AporteDaoService aporteDaoService;
    @EJB private HistoricoG44Service historicoG44Service;

    /** L-6: consulta de lectura (se verifica su balance de parentesis en las pruebas). */
    static final String SQL_CABECERA = "select EJRCMESS, EJRCANOO from RPR.EJRC where EJRCCDGO = :e";
    /** L-6: consulta de lectura (se verifica su balance de parentesis en las pruebas). */
    static final String SQL_DETALLES = "select EJRDTPRP, EJRDCDGO from RPR.EJRD where EJRCCDGO = :e";
    /** L-6: consulta de lectura (se verifica su balance de parentesis en las pruebas). */
    static final String SQL_G41 = "select distinct CG41IDPR from RPR.CG41 where CG41EJRD = :d";
    /** L-6: consulta de lectura (se verifica su balance de parentesis en las pruebas). */
    static final String SQL_G45 = "select distinct CG45IDSJ from RPR.CG45 where CG45EJRD = :d";
    /** L-6: consulta de lectura (se verifica su balance de parentesis en las pruebas). */
    static final String SQL_G43 = "select CG43IDPR, CG43FCLQ from RPR.CG43 where CG43EJRD = :d";
    /** L-6: consulta de lectura (se verifica su balance de parentesis en las pruebas). */
    static final String SQL_G44 = "select distinct CG44IDJB from RPR.CG44 where CG44EJRD = :d";

    /** Fecha mínima aceptada: el SAA guarda 01/01/1800 y 01/01/1900 cuando falta el dato. */
    private static final LocalDate FECHA_MINIMA = LocalDate.of(1901, 1, 1);

    // Cachés de la llamada (un partícipe puede estar en G41, G45, G43...).
    private final Map<String, Entidad> cacheEntidad = new HashMap<>();
    private final Map<String, Exter> cacheExter = new HashMap<>();
    private final Map<Long, Participe> cacheParticipe = new HashMap<>();

    @Override
    @TransactionAttribute(TransactionAttributeType.REQUIRES_NEW)
    @SuppressWarnings("unchecked")
    public ResultadoFaltantesG listar(Long codigoEjecucion) throws Throwable {
        System.out.println("Ingresa al metodo listar de DatosFaltantesGService con ejecucion: " + codigoEjecucion);
        // Es un EJB stateless: las cachés no deben sobrevivir entre llamadas.
        cacheEntidad.clear();
        cacheExter.clear();
        cacheParticipe.clear();

        Object[] cab = (Object[]) em.createNativeQuery(SQL_CABECERA)
                .setParameter("e", codigoEjecucion).getSingleResult();
        Long mes = ((Number) cab[0]).longValue();
        Long anio = ((Number) cab[1]).longValue();
        Map<String, Long> detalles = new HashMap<>();
        for (Object[] f : (List<Object[]>) em.createNativeQuery(SQL_DETALLES)
                .setParameter("e", codigoEjecucion).getResultList()) {
            detalles.put(String.valueOf(f[0]).trim(), ((Number) f[1]).longValue());
        }

        List<DatosFaltantesG.Hallazgo> hallazgos = new ArrayList<>();

        // ---- G41: sujetos de la CG41 ----
        if (detalles.containsKey("G41")) {
            for (Object id : (List<Object>) em.createNativeQuery(SQL_G41)
                    .setParameter("d", detalles.get("G41")).getResultList()) {
                datosPersonales(hallazgos, "G41", id, true);
            }
        }
        // ---- G45: sujetos de la CG45 ----
        if (detalles.containsKey("G45")) {
            for (Object id : (List<Object>) em.createNativeQuery(SQL_G45)
                    .setParameter("d", detalles.get("G45")).getResultList()) {
                datosPersonales(hallazgos, "G45", id, false);
            }
        }
        // ---- G43: sujetos de la CG43 con su fecha de liquidación ----
        if (detalles.containsKey("G43")) {
            for (Object[] f : (List<Object[]>) em.createNativeQuery(SQL_G43)
                    .setParameter("d", detalles.get("G43")).getResultList()) {
                fechaSalida(hallazgos, f[0], aFecha(f[1]));
            }
        }
        // ---- G44: sujetos de la CG44 ----
        if (detalles.containsKey("G44")) {
            for (Object id : (List<Object>) em.createNativeQuery(SQL_G44)
                    .setParameter("d", detalles.get("G44")).getResultList()) {
                fechaJubilacion(hallazgos, id);
            }
        }
        ResultadoFaltantesG r = DatosFaltantesG.armar(codigoEjecucion, mes, anio, hallazgos);
        System.out.println("listar faltantes - ejecucion " + codigoEjecucion + ": " + r.getTotalCampos() + " dato(s) en "
                + r.getTotalParticipes() + " participe(s)");
        return r;
    }

    // ------------------------------------------------------------------------------------------------------------

    /** G41 y G45: género, estado civil, fecha de nacimiento (y, en la G41, fecha de ingreso al fondo) contra la ficha y EXTR. */
    private void datosPersonales(List<DatosFaltantesG.Hallazgo> h, String g, Object idObj, boolean conIngreso) throws Throwable {
        String id = idObj == null ? null : idObj.toString().trim();
        if (id == null || id.isEmpty()) return;
        Entidad ficha = entidad(id);
        Exter exter = exter(id);
        if (DatosPersonalesG.genero(ficha != null ? ficha.getSexo() : null, exter != null ? exter.getGenero() : null) == null) {
            agrega(h, g, id, ficha, DatosFaltantesG.GENERO);
        }
        if (DatosPersonalesG.estadoCivil(
                ficha != null && ficha.getEstadoCivil() != null ? ficha.getEstadoCivil().getNombre() : null,
                exter != null ? exter.getEstadoCivil() : null) == null) {
            agrega(h, g, id, ficha, DatosFaltantesG.ESTADO_CIVIL);
        }
        LocalDate nac = DatosPersonalesG.fechaNacimiento(ficha != null ? ficha.getFechaNacimiento() : null,
                exter != null ? exter.getFechaNacimiento() : null);
        // Nula, o una fecha de relleno / futura que viene de EXTR: la validación C39 la marca igual.
        if (nac == null || nac.isBefore(FECHA_MINIMA) || nac.isAfter(LocalDate.now())) {
            agrega(h, g, id, ficha, DatosFaltantesG.FECHA_NACIMIENTO);
        }
        if (conIngreso) {
            // Igual que GeneracionG41ServiceImpl.guardar: sin entidad la G41 no pone fecha de ingreso.
            LocalDate ingreso = null;
            if (ficha != null) {
                Participe p = participe(ficha.getCodigo());
                LocalDateTime prtcfcif = p != null ? p.getFechaIngresoFondo() : null;
                LocalDate primerAporte = prtcfcif == null ? aporteDaoService.selectFechaPrimerAporte(ficha.getCodigo()) : null;
                ingreso = DatosPersonalesG.fechaIngreso(prtcfcif, primerAporte);
            }
            if (ingreso == null) {
                agrega(h, g, id, ficha, DatosFaltantesG.FECHA_INGRESO_FONDO);
            }
        }
    }

    /**
     * G43: GeneracionG43ServiceImpl (~l.213-218) usa PRTCFCSL solo si existe y es anterior a la liquidación; si no, inventa la
     * liquidación menos un día. Esos dos casos son el faltante.
     */
    private void fechaSalida(List<DatosFaltantesG.Hallazgo> h, Object idObj, LocalDate liquidacion) throws Throwable {
        String id = idObj == null ? null : idObj.toString().trim();
        if (id == null || id.isEmpty()) return;
        Entidad ficha = entidad(id);
        LocalDate salida = null;
        if (ficha != null) {
            Participe p = participe(ficha.getCodigo());
            if (p != null && p.getFechaSalida() != null) {
                salida = p.getFechaSalida().toLocalDate();
            }
        }
        // Sin liquidación en la fila no se puede comparar: la G43 siempre la graba; se trata como faltante por prudencia.
        if (salida == null || liquidacion == null || !salida.isBefore(liquidacion)) {
            agrega(h, "G43", id, ficha, DatosFaltantesG.FECHA_SALIDA);
        }
    }

    /**
     * G44: la fecha viene de la entidad (ENTDFCJB) y, si no la tiene, del histórico por cédula. Jubilado vigente (estado JUBILADO_COMPLEMENTARIO en ENTD) usa la lista de 7
     * formatos; los demás (ex-jubilados, incluidos los que no tienen ENTD), la de 6, como hace la G44. Nula, vacía o no parseable es
     * el caso en que la G44 pone el relleno 01/01/2026. Limitación: la G44 de un mes anterior a 2026 omite al sujeto sin fecha en vez de
     * rellenarlo, así que no hay fila CG44 y no se ve aquí.
     */
    private void fechaJubilacion(List<DatosFaltantesG.Hallazgo> h, Object idObj) throws Throwable {
        String id = idObj == null ? null : idObj.toString().trim();
        if (id == null || id.isEmpty()) return;
        Entidad ficha = entidad(id);
        boolean jubilado = ficha != null && ficha.getIdEstado() != null
                && ficha.getIdEstado().longValue() == EstadoParticipeEntidad.JUBILADO_COMPLEMENTARIO;
        java.time.format.DateTimeFormatter[] formatos = jubilado
                ? GeneracionG44ServiceImpl.FORMATOS_JUBILADOS : GeneracionG44ServiceImpl.FORMATOS_EXJUBILADOS;
        // Misma prioridad que la G44: la fecha de la entidad primero; sin ella, el historico HM44.
        List<HistoricoG44> historico = historicoG44Service.selectByIdentificacion(id);
        String texto = (historico != null && !historico.isEmpty()) ? historico.get(0).getFechaJubilacion() : null;
        if (GeneracionG44ServiceImpl.fechaJubilacionDe(ficha != null ? ficha.getFechaJubilacion() : null, texto, formatos) == null) {
            agrega(h, "G44", id, ficha, DatosFaltantesG.FECHA_JUBILACION);
        }
    }

    private void agrega(List<DatosFaltantesG.Hallazgo> h, String estructura, String id, Entidad ficha, String campo) {
        // Clave del partícipe: su código de entidad si lo tiene; si no, la identificación (solo interna, no se expone).
        String clave = ficha != null ? "E" + ficha.getCodigo() : "I" + id;
        h.add(new DatosFaltantesG.Hallazgo(clave, ficha != null ? ficha.getCodigo() : null,
                ficha != null ? ficha.getRazonSocial() : null, estructura, campo));
    }

    private Entidad entidad(String id) {
        if (cacheEntidad.containsKey(id)) return cacheEntidad.get(id);
        Entidad e = null;
        try {
            e = entidadService.selectByNumeroIdentificacion(id);
        } catch (Throwable ex) {
            System.out.println("listar faltantes - sin entidad para un sujeto");
        }
        cacheEntidad.put(id, e);
        return e;
    }

    private Exter exter(String id) {
        if (cacheExter.containsKey(id)) return cacheExter.get(id);
        Exter x = null;
        try {
            List<Exter> l = exterService.selectByCedula(id);
            x = (l != null && !l.isEmpty()) ? l.get(0) : null;
        } catch (Throwable ex) {
            System.out.println("listar faltantes - sin EXTR para un sujeto");
        }
        cacheExter.put(id, x);
        return x;
    }

    private Participe participe(Long codigoEntidad) {
        if (codigoEntidad == null) return null;
        if (cacheParticipe.containsKey(codigoEntidad)) return cacheParticipe.get(codigoEntidad);
        Participe p = null;
        try {
            List<Participe> l = participeService.selectByEntidad(codigoEntidad);
            p = (l != null && !l.isEmpty()) ? l.get(0) : null;
        } catch (Throwable ex) {
            System.out.println("listar faltantes - sin partícipe para la entidad " + codigoEntidad);
        }
        cacheParticipe.put(codigoEntidad, p);
        return p;
    }

    private static LocalDate aFecha(Object o) {
        if (o instanceof java.sql.Timestamp) return ((java.sql.Timestamp) o).toLocalDateTime().toLocalDate();
        if (o instanceof java.sql.Date) return ((java.sql.Date) o).toLocalDate();
        if (o instanceof LocalDateTime) return ((LocalDateTime) o).toLocalDate();
        if (o instanceof LocalDate) return (LocalDate) o;
        if (o instanceof java.util.Date) return new java.sql.Date(((java.util.Date) o).getTime()).toLocalDate();
        return null;
    }
}
