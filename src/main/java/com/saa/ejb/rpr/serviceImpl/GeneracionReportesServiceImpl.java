package com.saa.ejb.rpr.serviceImpl;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;

import com.saa.ejb.rpr.service.DetalleEjecucionReporteService;
import com.saa.ejb.rpr.service.EjecucionReporteService;
import com.saa.ejb.rpr.service.GeneracionReportesService;
import com.saa.ejb.rpr.service.GeneracionUnReporteService;
import com.saa.model.rpr.DetalleEjecucionReporte;
import com.saa.model.rpr.EjecucionReporte;

import jakarta.ejb.EJB;
import jakarta.ejb.Stateless;

@Stateless
public class GeneracionReportesServiceImpl implements GeneracionReportesService {

    // Estados EJRC
    private static final Long EJRC_EN_PROCESO    = 1L;
    private static final Long EJRC_CON_NOVEDADES = 2L;
    private static final Long EJRC_COMPLETO      = 3L;
    /** L-3: todos los reportes se generaron, pero la validación previa dio algún ERROR o no se pudo correr. */
    private static final Long EJRC_CON_ERRORES_VALIDACION = 4L;

    // Estados EJRD
    private static final Long EJRD_OK            = 1L;
    private static final Long EJRD_CON_NOVEDADES = 2L;

    // Tipo ejecución EJRC
    private static final Long TIPO_CORRECCION    = 2L;

    @EJB private EjecucionReporteService        ejrcService;
    @EJB private DetalleEjecucionReporteService ejrdService;
    // 2026-09-08: ejecuta CADA reporte en su propia transacción (REQUIRES_NEW) — ver el
    // javadoc de la interfaz para por qué esto ya no puede ser un método privado de esta
    // misma clase. Reemplaza a los doce @EJB de GeneracionGxxService que vivían acá.
    @EJB private GeneracionUnReporteService     unReporteService;
    /** C17: solo se generan reportes de meses cerrados para cartera. */
    @EJB private com.saa.ejb.cnt.service.EstadoCierreService estadoCierreService;
    /** C39: validación previa de las G (lo que la Super rechazaría) al terminar la generación. */
    @EJB private com.saa.ejb.rpr.service.ValidacionEstructurasGService validacionService;
    /** L-6: datos del partícipe que faltan en las G generadas (se miran en su origen). */
    @EJB private com.saa.ejb.rpr.service.DatosFaltantesGService datosFaltantesService;

    /** C50: dice si la ultima ejecucion del mes sigue valiendo (corrida de cartera vigente, asientos posteriores). */
    @EJB private com.saa.ejb.rpr.service.ActualizacionEjecucionGService actualizacionService;

    @Override
    public EjecucionReporte ejecutarGeneracion(Long mes, Long anio, String usuario) throws Throwable {
        return ejecutarGeneracion(mes, anio, usuario, false);
    }

    @Override
    public EjecucionReporte ejecutarGeneracion(Long mes, Long anio, String usuario, boolean regenerar) throws Throwable {
        System.out.println("Ingresa al metodo ejecutarGeneracion con mes: " + mes + ", anio: " + anio + ", usuario: " + usuario
                + ", regenerar: " + regenerar);

        // C17 (CIERRES-BLOQUEANTES.md §6): las estructuras G40–G51 solo se generan para meses que ya pasaron
        // por el cierre–apertura de cartera. Sin empresa en la solicitud: basta con que cualquier empresa
        // tenga el mes cerrado (ASOPREP opera con una sola).
        estadoCierreService.validarReporteCartera(null, anio, mes, "Las estructuras G40–G51");

        EjecucionReporte ejrc     = null;
        List<DetalleEjecucionReporte> ejrdsAProcesar = new ArrayList<>();
        boolean esCorreccion = false;

        // -------------------------------------------------------
        // 1. Buscar si ya existe una ejecución para ese mes/año
        // -------------------------------------------------------
        List<EjecucionReporte> ejecucionesExistentes = null;
        try {
            ejecucionesExistentes = ejrcService.selectByMesAnio(mes, anio);
        } catch (Throwable e) {
            // No existe ejecución previa → se crea nueva
            ejecucionesExistentes = new ArrayList<>();
        }

        // C50: si la ultima ejecucion del mes esta DESACTUALIZADA (su corrida de cartera ya no es la vigente, o hay asientos posteriores), se regenera sin
        // pedir regenerar:true y la observacion de la ejecucion nueva lo dice. Una ejecucion sin corrida grabada (anterior al C50) no se toca.
        String avisoRegeneracionAutomatica = null;
        if (!ejecucionesExistentes.isEmpty() && !regenerar) {
            com.saa.ejb.rpr.service.ReglaActualizacionG.Resultado estadoUltima = actualizacionService.evaluar(ejecucionesExistentes.get(0));
            if (estadoUltima.estaDesactualizada()) {
                avisoRegeneracionAutomatica = "REGENERADA SIN PEDIRLO: la ejecucion " + ejecucionesExistentes.get(0).getCodigo()
                        + " estaba DESACTUALIZADA. " + estadoUltima.getMotivo() + " ";
                System.out.println("C50: " + avisoRegeneracionAutomatica);
                regenerar = true;
            }
        }

        // L-3: una ejecucion en 4 (CON ERRORES DE VALIDACION) se regenera entera sin pedirlo: corregir el dato del
        // participe no cambia las tablas CGxx ya grabadas, asi que volver a validar sin regenerar daria el mismo error.
        if (!ejecucionesExistentes.isEmpty() && !regenerar
                && EJRC_CON_ERRORES_VALIDACION.equals(ejecucionesExistentes.get(0).getEstado())) {
            avisoRegeneracionAutomatica = "REGENERADA SIN PEDIRLO: la ejecucion " + ejecucionesExistentes.get(0).getCodigo()
                    + " tenia errores de validacion. ";
            System.out.println("L-3: " + avisoRegeneracionAutomatica);
            regenerar = true;
        }

        if (!ejecucionesExistentes.isEmpty() && !regenerar) {
            ejrc = ejecucionesExistentes.get(0);
            System.out.println("Ejecucion existente encontrada con id: " + ejrc.getCodigo() + ", estado: " + ejrc.getEstado());

            // ---------------------------------------------------
            // 2. Si ya está completa → informar al frontend
            // ---------------------------------------------------
            if (EJRC_COMPLETO.equals(ejrc.getEstado())) {
                System.out.println("Todos los reportes ya fueron generados para mes: " + mes + " anio: " + anio);
                throw new Exception("Los reportes G40-G51 ya fueron generados correctamente para " + mes + "/" + anio
                        + ". Ejecucion id: " + ejrc.getCodigo());
            }

            // ---------------------------------------------------
            // 3. Obtener solo los EJRD pendientes o con novedades
            // ---------------------------------------------------
            ejrdsAProcesar = ejrdService.selectPendientesYNovedadesByEjecucion(ejrc.getCodigo());
            esCorreccion = true;

            // Marcar EJRC como en proceso nuevamente
            ejrc.setEstado(EJRC_EN_PROCESO);
            ejrcService.saveSingle(ejrc);

        } else {
            // ---------------------------------------------------
            // 4-5. Crear la cabecera EJRC y los 12 EJRD en PENDIENTE — EN SU PROPIA
            // transacción REQUIRES_NEW, CONFIRMADA antes de seguir (defecto real de
            // producción, 2026-10-05: acá vivía el bug — este bloque corría en la
            // transacción externa REQUIRED de este método, sin confirmar todavía cuando
            // marcarResultado (REQUIRES_NEW, línea ~137 de abajo) intentaba leer el primer
            // EJRD por id y no lo encontraba — NoResultException. Ver el javadoc de
            // GeneracionUnReporteService#crearEjecucion).
            // ---------------------------------------------------
            ejrc = unReporteService.crearEjecucion(mes, anio, usuario);
            // Misma consulta que ya usa la rama de corrección (línea ~82) — con esto las
            // dos ramas convergen al mismo código de acá en adelante, los 12 EJRD recién
            // creados y YA CONFIRMADOS en la base.
            ejrdsAProcesar = ejrdService.selectPendientesYNovedadesByEjecucion(ejrc.getCodigo());
        }

        // -------------------------------------------------------
        // 6. Ejecutar la lógica de generación por cada EJRD
        // -------------------------------------------------------
        // D-034 (29-oct-2026): en orden de dependencias (G46 antes que G45, G48 antes que G49), no
        // en el orden alfabético del DAO — ver GeneracionUnReporteServiceImpl#TIPOS_REPORTE.
        ejrdsAProcesar = new ArrayList<>(ejrdsAProcesar);
        ejrdsAProcesar.sort(java.util.Comparator.comparingInt(
                (DetalleEjecucionReporte d) -> GeneracionUnReporteServiceImpl.ordenGeneracion(d.getTipoReporte())));
        List<String> reportesConNovedades = new ArrayList<>();
        for (DetalleEjecucionReporte ejrd : ejrdsAProcesar) {
            System.out.println("Procesando reporte: " + ejrd.getTipoReporte());

            // Si es corrección, actualizar tipo ejecución del EJRC
            if (esCorreccion) {
                ejrc.setTipoEjecucion(TIPO_CORRECCION);
            }

            try {
                // 2026-09-08: generarUno y marcarResultado corren cada uno en su PROPIA
                // transacción (REQUIRES_NEW, ver GeneracionUnReporteService) — si este reporte
                // falla, su rollback no arrastra a los demás ni a lo que este orquestador ya
                // grabó. Este método NO vuelve a llamar ejrdService.saveSingle por su cuenta en
                // ningún caso: todo el grabado del EJRD pasa por marcarResultado.
                long cantidadRegistros = unReporteService.generarUno(ejrd);
                unReporteService.marcarResultado(ejrd.getCodigo(), EJRD_OK, cantidadRegistros, null);
                System.out.println("Reporte " + ejrd.getTipoReporte() + " generado OK con " + cantidadRegistros + " registros");

            } catch (Throwable e) {
                // El log va PRIMERO, antes de cualquier intento de grabar: si marcarResultado
                // también fallara, el log ya tiene el dato — antes el orden era al revés
                // (grabar, después loguear) y el error real se perdía si el grabado explotaba
                // (STATUS_MARKED_ROLLBACK tapando la causa real). e.printStackTrace() porque
                // getMessage() solo, en un STATUS_MARKED_ROLLBACK, no dice nada.
                String mensajeError = e.getMessage() != null ? e.getMessage() : e.getClass().getSimpleName();
                System.out.println("Reporte " + ejrd.getTipoReporte() + " fallo: " + mensajeError);
                e.printStackTrace();
                reportesConNovedades.add(ejrd.getTipoReporte() + ": " + mensajeError);

                unReporteService.marcarResultado(ejrd.getCodigo(), EJRD_CON_NOVEDADES, null, "ERROR: " + mensajeError);
            }
        }

        // -------------------------------------------------------
        // 7. Evaluar estado final del EJRC
        // -------------------------------------------------------
        // 2026-09-08: NO se re-consulta ejrdService.selectPendientesYNovedadesByEjecucion acá
        // a propósito. Este orquestador y ejrdService comparten el MISMO persistence context
        // transaction-scoped (los dos son @Stateless REQUIRED, misma transacción JTA) — los
        // EJRD de ejrdsAProcesar ya quedaron cacheados en ese contexto desde el paso 3/5, y
        // una consulta JPQL nueva sobre las MISMAS filas le devuelve al ORM las instancias YA
        // MANAGED (con su estado de ANTES del bucle), no lo que las transacciones REQUIRES_NEW
        // de arriba acaban de confirmar en la base — exactamente la trampa de "copias viejas
        // en el contexto de persistencia" que pisarían el resultado. reportesConNovedades ya
        // tiene, en memoria y sin ese riesgo, la lista completa y correcta de lo que falló en
        // ESTA corrida — es autoritativa: todo EJRD que no entró en ejrdsAProcesar ya estaba
        // OK antes de esta llamada y sigue igual.
        if (reportesConNovedades.isEmpty()) {
            // C39 (23-nov-2026): el resumen de la validación previa queda en las observaciones para que nadie descargue y
            // presente sin verlo. L-3: además, la validación decide el estado: algún ERROR, o que no se haya podido correr,
            // deja la ejecución en 4 (CON ERRORES DE VALIDACIÓN) y no en 3; la generación no se pierde en ningún caso.
            String validacion;
            boolean conErrores;
            try {
                List<com.saa.ejb.rpr.service.dto.ObservacionValidacionG> observacionesG = validacionService.validar(ejrc.getCodigo());
                validacion = validacionService.resumen(observacionesG);
                conErrores = observacionesG.stream()
                        .anyMatch(o -> com.saa.ejb.rpr.service.dto.ObservacionValidacionG.ERROR.equals(o.getNivel()));
            } catch (Throwable e) {
                validacion = "no se pudo correr la validación previa: " + (e.getMessage() != null ? e.getMessage() : e.getClass().getSimpleName());
                conErrores = true;
            }
            // L-6: ninguna G sale COMPLETA mientras falte un dato del partícipe. Con faltantes, o si no se pudo verificar (falla
            // cerrado), la ejecución queda en 4 aunque la validación dé 0 errores.
            String faltantes = "";
            boolean conFaltantes;
            try {
                com.saa.ejb.rpr.service.dto.ResultadoFaltantesG rf = datosFaltantesService.listar(ejrc.getCodigo());
                conFaltantes = rf.getTotalCampos() > 0;
                if (conFaltantes) {
                    faltantes = DatosFaltantesG.textoObservaciones(rf);
                }
            } catch (Throwable e) {
                conFaltantes = true;
                faltantes = DatosFaltantesG.textoNoVerificado(e);
            }
            ejrc.setEstado((conErrores || conFaltantes) ? EJRC_CON_ERRORES_VALIDACION : EJRC_COMPLETO);
            ejrc.setObservaciones(truncar((avisoRegeneracionAutomatica != null ? avisoRegeneracionAutomatica : "") + "Todos los reportes G40-G51 generados correctamente; " + faltantes + validacion, LIMITE_OBSERVACIONES_EJRC));
        } else {
            ejrc.setEstado(EJRC_CON_NOVEDADES);
            // Con nombre y mensaje — antes decía "N reporte(s) con novedades: ver detalle en
            // EJRD" y obligaba a ir a buscar a otra tabla para saber qué pasó. Truncado
            // defensivo (2026-09-08): con dos o tres reportes fallando el texto armado supera
            // fácil el límite de la columna y el saveSingle de más abajo revienta con
            // ORA-12899 — el mismo problema que este cambio vino a arreglar, un escalón más
            // allá. El prefijo con la cantidad va PRIMERO a propósito: es el dato que no se
            // puede perder, y al truncar desde el final siempre sobrevive.
            String observaciones = (avisoRegeneracionAutomatica != null ? avisoRegeneracionAutomatica : "") + reportesConNovedades.size() + " reporte(s) con novedades: "
                    + String.join("; ", reportesConNovedades);
            ejrc.setObservaciones(truncar(observaciones, LIMITE_OBSERVACIONES_EJRC));
        }

        ejrc = ejrcService.saveSingle(ejrc);
        System.out.println("Ejecucion finalizada con estado: " + ejrc.getEstado());

        return ejrc;
    }

    /**
     * Límite de {@code EjecucionReporte.observaciones} (columna {@code EJRCOBSR}), en BYTES UTF-8, no en caracteres: la columna mide 500
     * BYTES y un texto con tildes ocupa más bytes que caracteres (ORA-12899 en la regresión de prod-1130). 490 deja margen. Si esa columna se
     * agranda algún día, este número también hay que tocarlo.
     */
    private static final int LIMITE_OBSERVACIONES_EJRC = 490;

    /**
     * Trunca {@code texto} a {@code limite} caracteres dejando el corte VISIBLE (termina en
     * "...", nunca a la mitad de una palabra sin avisar) — 2026-09-08, defensivo contra
     * ORA-12899 cuando varios reportes fallan a la vez y el mensaje concatenado supera la
     * columna. {@code null} o ya corto se devuelve tal cual.
     */
    private String truncar(String texto, int limite) {
        // Por BYTES UTF-8, sin cortar un caracter multibyte por la mitad: ver TextoBytes.
        return com.saa.ejb.rpr.util.TextoBytes.truncarBytes(texto, limite);
    }
}
