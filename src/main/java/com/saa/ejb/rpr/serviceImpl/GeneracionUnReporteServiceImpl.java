package com.saa.ejb.rpr.serviceImpl;

import java.time.LocalDate;

import com.saa.ejb.rpr.service.DetalleEjecucionReporteService;
import com.saa.ejb.rpr.service.EjecucionReporteService;
import com.saa.ejb.rpr.service.GeneracionG40Service;
import com.saa.ejb.rpr.service.GeneracionG41Service;
import com.saa.ejb.rpr.service.GeneracionG42Service;
import com.saa.ejb.rpr.service.GeneracionG43Service;
import com.saa.ejb.rpr.service.GeneracionG44Service;
import com.saa.ejb.rpr.service.GeneracionG45Service;
import com.saa.ejb.rpr.service.GeneracionG46Service;
import com.saa.ejb.rpr.service.GeneracionG47Service;
import com.saa.ejb.rpr.service.GeneracionG48Service;
import com.saa.ejb.rpr.service.GeneracionG49Service;
import com.saa.ejb.rpr.service.GeneracionG50Service;
import com.saa.ejb.rpr.service.GeneracionG51Service;
import com.saa.ejb.rpr.service.GeneracionUnReporteService;
import com.saa.model.rpr.DetalleEjecucionReporte;
import com.saa.model.rpr.EjecucionReporte;

import jakarta.ejb.EJB;
import jakarta.ejb.Stateless;
import jakarta.ejb.TransactionAttribute;
import jakarta.ejb.TransactionAttributeType;

/**
 * @see GeneracionUnReporteService
 * @author Sistema SAA
 * @since 2026-09-08
 */
@Stateless
public class GeneracionUnReporteServiceImpl implements GeneracionUnReporteService {

    // Estados EJRC/EJRD y tipos de reporte — MISMOS valores que
    // GeneracionReportesServiceImpl, duplicados a propósito (igual criterio que
    // LIMITE_NOVEDADES_EJRD/truncar más abajo): son dos beans, cada uno con sus propias
    // constantes privadas, sin un rubro compartido para esto todavía.
    private static final Long EJRC_EN_PROCESO = 1L;
    private static final Long EJRD_PENDIENTE  = 3L;
    private static final Long TIPO_INICIAL    = 1L;
    /**
     * Orden de creación Y de generación de las estructuras. No es alfabético a propósito: la G45
     * copia los sujetos de la G46 de la misma ejecución, y la G49 lee (y depura) la G48. D-034
     * (29-oct-2026): el orquestador ordena por esta lista ({@link #ordenGeneracion}) — desde
     * 4184bb1c (5-oct-2026) procesaba en el {@code order by d.tipoReporte} del DAO, la G45 corría
     * antes que la G46, la encontraba vacía y salía con 0 registros sin error. D-035: la G50 (garantes y
     * codeudores, también sujetos de la G45) va antes que la G45; no depende de ninguna otra. D-038: la G41
     * (partícipes activos) sale de la G42 del mes sin los sujetos de la G43 y la G44: va después de las tres; y
     * la G43 excluye a los jubilados de la G44 del mes: la G44 va antes que la G43.
     */
    static final String[] TIPOS_REPORTE = {
        "G40", "G42", "G44", "G43", "G41", "G46", "G50", "G45",
        "G47", "G48", "G49", "G51"
    };

    /** Posición de un tipo de reporte en {@link #TIPOS_REPORTE}; uno desconocido va al final. */
    static int ordenGeneracion(String tipoReporte) {
        for (int i = 0; i < TIPOS_REPORTE.length; i++) {
            if (TIPOS_REPORTE[i].equals(tipoReporte)) {
                return i;
            }
        }
        return TIPOS_REPORTE.length;
    }

    /** Tildes: el contexto de persistencia de la transaccion del reporte, para la transliteracion ASCII de las G. */
    @jakarta.persistence.PersistenceContext
    private jakarta.persistence.EntityManager em;

    @EJB private DetalleEjecucionReporteService ejrdService;
    @EJB private EjecucionReporteService        ejrcService;
    /** C50: ata la ejecucion a la corrida de cartera vigente y al ultimo asiento de cartera y aportes. */
    @EJB private com.saa.ejb.rpr.service.ActualizacionEjecucionGService actualizacionService;
    @EJB private GeneracionG40Service           g40Service;
    @EJB private GeneracionG41Service           g41Service;
    @EJB private GeneracionG42Service           g42Service;
    @EJB private GeneracionG43Service           g43Service;
    @EJB private GeneracionG44Service           g44Service;
    @EJB private GeneracionG45Service           g45Service;
    @EJB private GeneracionG46Service           g46Service;
    @EJB private GeneracionG47Service           g47Service;
    @EJB private GeneracionG48Service           g48Service;
    @EJB private GeneracionG49Service           g49Service;
    @EJB private GeneracionG50Service           g50Service;
    @EJB private GeneracionG51Service           g51Service;
    @EJB private com.saa.ejb.rpr.service.SustitucionReporteGService sustitucionService;

    @Override
    @TransactionAttribute(TransactionAttributeType.REQUIRES_NEW)
    public long generarUno(DetalleEjecucionReporte ejrd) throws Throwable {
        System.out.println("GeneracionUnReporteService.generarUno - tipoReporte: " + ejrd.getTipoReporte()
                + " - EJRD: " + ejrd.getCodigo());
        // Mismo switch de los doce casos que antes vivía en
        // GeneracionReportesServiceImpl#ejecutarG — sin cambios de lógica, solo de ubicación
        // (para que corra en su propia transacción vía @TransactionAttribute REQUIRES_NEW).
        long registros;
        switch (ejrd.getTipoReporte()) {
            case "G40": registros = g40Service.generar(ejrd); break;
            case "G41": registros = g41Service.generar(ejrd); break;
            case "G42": registros = g42Service.generar(ejrd); break;
            case "G43": registros = g43Service.generar(ejrd); break;
            case "G44": registros = g44Service.generar(ejrd); break;
            case "G45": registros = g45Service.generar(ejrd); break;
            case "G46": registros = g46Service.generar(ejrd); break;
            case "G47": registros = g47Service.generar(ejrd); break;
            case "G48": registros = g48Service.generar(ejrd); break;
            case "G49": registros = g49Service.generar(ejrd); break;
            case "G50": registros = g50Service.generar(ejrd); break;
            case "G51": registros = g51Service.generar(ejrd); break;
            default:
                throw new Exception("Logica de generacion no implementada para: " + ejrd.getTipoReporte());
        }
        // C40 (23-nov-2026): lo presentado a la Super que difiere del SAA (RPR.SSTG), en la misma transacción. La G46 va
        // antes que la G45 y la G51, que se arman desde ella; la G48 antes que la G49.
        long total = registros + sustitucionService.aplicar(ejrd);
        // Tildes: las G salen en ASCII. Detras de saa.rpr.gTransliterarAscii (apagada por defecto); nunca tumba la generacion.
        transliterarAscii(ejrd);
        return total;
    }

    /**
     * Tildes (2026-11-28): despues de que el generador grabo su CGxx (y de la sustitucion C40), en la MISMA transaccion REQUIRES_NEW del reporte,
     * deja sin tilde los textos de las filas de ESTA ejecucion (MUNOZ en vez de MUÑOZ) con un {@code UPDATE ... TRANSLATE} por columna
     * VARCHAR2 o CHAR de la CGxx (de ALL_TAB_COLUMNS), limitado a {@code CGxxEJRD = :d} y a las filas con algun caracter fuera del ASCII
     * (ver {@link com.saa.ejb.rpr.util.TransliteracionAscii}). Los datos de origen no se tocan. Lo que la lista no cubre queda y lo marca la
     * regla ASCII de la validacion.
     *
     * <p>No tumba la generacion: va por JDBC sobre la misma conexion ({@code Session.doWork}), no por JPA. Un UPDATE nativo que falla marca la
     * transaccion de JPA para rollback y se llevaria el reporte entero; un error de JDBC aqui solo queda en el log y la regla ASCII lo marca.</p>
     */
    private void transliterarAscii(DetalleEjecucionReporte ejrd) {
        if (!com.saa.ejb.rpr.util.TransliteracionAscii.activa()
                || !com.saa.ejb.rpr.util.TransliteracionAscii.esTipoG(ejrd.getTipoReporte())) {
            return;
        }
        final String tabla = "C" + ejrd.getTipoReporte();
        final Long codigoEjrd = ejrd.getCodigo();
        try {
            em.flush(); // las filas del generador tienen que estar en la base para que el UPDATE las vea
            em.unwrap(org.hibernate.Session.class).doWork(conexion -> {
                java.util.List<String> columnas = new java.util.ArrayList<String>();
                try (java.sql.PreparedStatement ps = conexion.prepareStatement(
                        "SELECT COLUMN_NAME, DATA_TYPE FROM ALL_TAB_COLUMNS WHERE OWNER = 'RPR' AND TABLE_NAME = ? ORDER BY COLUMN_ID")) {
                    ps.setString(1, tabla);
                    try (java.sql.ResultSet rs = ps.executeQuery()) {
                        while (rs.next()) {
                            if (com.saa.ejb.rpr.util.TransliteracionAscii.esColumnaTexto(rs.getString(2))
                                    && com.saa.ejb.rpr.util.TransliteracionAscii.esIdentificadorSeguro(rs.getString(1))) {
                                columnas.add(rs.getString(1));
                            }
                        }
                    }
                }
                int filas = 0;
                for (String columna : columnas) {
                    try (java.sql.PreparedStatement up = conexion.prepareStatement(
                            com.saa.ejb.rpr.util.TransliteracionAscii.sqlActualizar(tabla, columna))) {
                        up.setLong(1, codigoEjrd);
                        filas += up.executeUpdate();
                    } catch (java.sql.SQLException e) {
                        System.out.println("transliterarAscii " + tabla + "." + columna + " no se pudo: " + e.getMessage());
                    }
                }
                System.out.println("transliterarAscii " + tabla + " EJRD " + codigoEjrd + ": " + columnas.size() + " columna(s) de texto, "
                        + filas + " valor(es) sin tilde");
            });
        } catch (Throwable e) {
            System.out.println("transliterarAscii " + tabla + " no se pudo (la regla ASCII lo marcara): " + e.getMessage());
        }
    }

    @Override
    @TransactionAttribute(TransactionAttributeType.REQUIRES_NEW)
    public EjecucionReporte crearEjecucion(Long mes, Long anio, String usuario) throws Throwable {
        System.out.println("GeneracionUnReporteService.crearEjecucion - mes: " + mes + " - anio: " + anio
                + " - usuario: " + usuario);
        EjecucionReporte ejrc = new EjecucionReporte();
        ejrc.setMes(mes);
        ejrc.setAnio(anio);
        ejrc.setUsuario(usuario);
        ejrc.setFechaGeneracion(LocalDate.now());
        ejrc.setTipoEjecucion(TIPO_INICIAL);
        ejrc.setEstado(EJRC_EN_PROCESO);
        ejrc.setObservaciones("Ejecucion inicial generada automaticamente");
        actualizacionService.atar(ejrc);
        ejrc = ejrcService.saveSingle(ejrc);
        System.out.println("  EJRC creado con id: " + ejrc.getCodigo());

        for (String tipoReporte : TIPOS_REPORTE) {
            DetalleEjecucionReporte ejrd = new DetalleEjecucionReporte();
            ejrd.setEjecucionReporte(ejrc);
            ejrd.setTipoReporte(tipoReporte);
            ejrd.setEstado(EJRD_PENDIENTE);
            ejrd = ejrdService.saveSingle(ejrd);
            System.out.println("  EJRD creado para " + tipoReporte + " con id: " + ejrd.getCodigo());
        }
        return ejrc;
    }

    @Override
    @TransactionAttribute(TransactionAttributeType.REQUIRES_NEW)
    public void marcarResultado(Long idEjrd, Long estado, Long cantidadRegistros, String novedades) throws Throwable {
        System.out.println("GeneracionUnReporteService.marcarResultado - EJRD: " + idEjrd
                + " - estado: " + estado + " - novedades: " + novedades);
        // Recupera el EJRD de nuevo por id, NUNCA la entidad que trae el llamador: esa puede
        // venir de una transacción que generarUno acaba de marcar rollback-only, y guardar esa
        // instancia intentaría escribir dentro de una transacción muerta — es exactamente el
        // STATUS_MARKED_ROLLBACK que este cambio existe para eliminar.
        DetalleEjecucionReporte ejrd = ejrdService.selectById(idEjrd);
        ejrd.setEstado(estado);
        ejrd.setFechaGeneracion(LocalDate.now());
        ejrd.setCantidadRegistros(cantidadRegistros);
        // Truncado defensivo (2026-09-08): el mensaje del G48 solo (fecha + lista de
        // productos) ya pasa fácil los 200 caracteres; sin esto, saveSingle revienta con
        // ORA-12899 y el usuario vuelve a ver un error que no es el error.
        ejrd.setNovedades(truncar(novedades, LIMITE_NOVEDADES_EJRD));
        ejrdService.saveSingle(ejrd);
    }

    /**
     * Límite de {@code DetalleEjecucionReporte.novedades} — sale de
     * {@code @Column(length = 1000)} en la entidad (columna {@code EJRDNVDD}). Si esa columna
     * se agranda algún día, este número también hay que tocarlo.
     */
    private static final int LIMITE_NOVEDADES_EJRD = 990; // BYTES UTF-8 (la columna mide 1000 bytes), con margen

    /**
     * Trunca {@code texto} a {@code limite} caracteres dejando el corte VISIBLE (termina en
     * "...", nunca a la mitad de una palabra sin avisar). {@code null} o ya corto se devuelve
     * tal cual.
     */
    private String truncar(String texto, int limite) {
        // Por BYTES UTF-8, sin cortar un caracter multibyte por la mitad: ver TextoBytes.
        return com.saa.ejb.rpr.util.TextoBytes.truncarBytes(texto, limite);
    }
}
