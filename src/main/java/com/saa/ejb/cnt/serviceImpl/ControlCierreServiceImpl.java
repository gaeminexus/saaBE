package com.saa.ejb.cnt.serviceImpl;

import java.sql.Date;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.TreeMap;

import com.saa.basico.util.IncomeException;
import com.saa.ejb.cnt.dao.DetallePlantillaDaoService;
import com.saa.ejb.cnt.service.ControlCierreService;
import com.saa.ejb.cnt.service.ParametroContableService;
import com.saa.ejb.cnt.service.PlantillaService;
import com.saa.ejb.cnt.service.dto.GruposBandaCartera;
import com.saa.model.cnt.DetallePlantilla;
import com.saa.rubros.CntParametroEstadoFinanciero;
import com.saa.rubros.CrdLineaAsiento;
import com.saa.rubros.PlantillasCredito;
import com.saa.rubros.Rubros;
import com.saa.ejb.cnt.service.EstadoCierreService;
import com.saa.ejb.cnt.service.dto.ControlCierre;
import com.saa.ejb.cnt.service.dto.EstadoPeriodo;

import jakarta.ejb.EJB;
import jakarta.ejb.Stateless;
import jakarta.persistence.EntityManager;
import jakarta.persistence.PersistenceContext;
import jakarta.persistence.Query;

/**
 * Implementación de {@link ControlCierreService}. Consultas nativas de solo lectura con la misma regla de
 * saldo que la cuadratura C14 y el cierre de cartera: asientos activos (1) o reversados (3) con fecha
 * {@code <= fin de mes}; saldo DEUDOR (debe − haber). docs/logica-negocio/cnt/CONTROL-CIERRE-MES.md.
 */
@Stateless
public class ControlCierreServiceImpl implements ControlCierreService {

    /** Tolerancia de redondeo (medio centavo), la misma de los scripts del expediente. */
    private static final double TOLERANCIA = 0.005D;

    private static final Locale ES_EC = Locale.forLanguageTag("es-EC");

    @PersistenceContext
    private EntityManager em;

    /** C39: B17 preliminar para el control de saldos negativos (motor de balances, C19b / D-031). */
    @EJB private com.saa.ejb.cnt.service.TempReportesService tempReportesService;

    @EJB
    private EstadoCierreService estadoCierreService;

    /** P1: las cuentas puente salen de las líneas de la plantilla de apertura (no escritas en el código). */
    @EJB
    private PlantillaService plantillaService;

    @EJB
    private DetallePlantillaDaoService detallePlantillaDaoService;

    /** P2/P8/P4-A: parámetros contables del rubro 250 (grupos de nivel 1, aportes de los partícipes, cartera). */
    @EJB
    private ParametroContableService parametroContableService;

    @Override
    public List<ControlCierre> controlar(Long idEmpresa, Long anio, Long mes) throws Throwable {
        if (idEmpresa == null || anio == null || mes == null || mes < 1 || mes > 12) {
            throw new IncomeException("Empresa, año y mes (1 a 12) son obligatorios para los controles de cierre.");
        }
        LocalDate inicio = LocalDate.of(anio.intValue(), mes.intValue(), 1);
        LocalDate corte = inicio.withDayOfMonth(inicio.lengthOfMonth());
        LocalDate corteSig = corte.plusDays(1);

        List<ControlCierre> controles = new ArrayList<ControlCierre>();
        controlesPuentes(controles, idEmpresa, corte, corteSig);
        controlEcuacion(controles, idEmpresa, corte, corteSig);
        EstadoPeriodo estado = estadoCierreService.estadoPeriodo(idEmpresa, anio, mes);
        controlesCartera(controles, idEmpresa, anio, mes, corte, corteSig, estado);
        // D-206: 1.4.02 = 1.4.99.05 al corte, SIEMPRE visible (OK / ERROR), sin depender del devengo completo ni del libro MVIC.
        controles.add(controlProvision1402(idEmpresa, corte));
        // D-206: el asiento del ④ contra su libro MVIC 11, por corrida y cuenta. Solo lectura, sin propiedad.
        controlDevengoAsientoVsLibro(controles, idEmpresa, estado != null ? estado.getIdCorridaCartera() : null);
        controlesBancos(controles, idEmpresa, anio, mes, corte, corteSig);
        controlesAsientos(controles, idEmpresa, inicio, corteSig);
        controlesB17G(controles, idEmpresa, anio, mes, corte, corteSig);
        // C25: novedades en BORRADOR y asientos a cuentas por regularizar sin novedad (solo advertencias).
        controles.addAll(seguimientoNovedadService.controlesCierre(idEmpresa, anio, mes));
        // C48: cuotas en CANCELADA_ANTICIPADA (7) sin fecha de pago (ERROR; no bloquea el cierre salvo saa.cartera.bloqueoCuotas7SinFecha).
        controles.addAll(controlCuotasSinFechaService.controlesCierre(idEmpresa, anio, mes));
        // C52: saldo contrario a la naturaleza por cuenta (D-150 / D-222), sin el motor de balances; ERROR con la lista y el asiento sugerido.
        controles.addAll(saldoContrarioCuentaService.controlesCierre(idEmpresa, anio, mes));
        // C53: aportes del mes sin asiento ni cobro, y 2.1 contable contra los aportes vigentes del modulo (ERROR).
        controles.addAll(controlAportesService.controlesCierre(idEmpresa, anio, mes));
        // N-13: estados financieros (/esfo) = B17, flujo de efectivo (indirecto = directo = grupo 11) y CPRM/CCPM = B17 = G42/G48. Solo lectura, cada uno en su REQUIRES_NEW.
        controles.add(controlSemaforoCompletoService.controlEstadosVsB17(idEmpresa, corte));
        controles.add(controlSemaforoCompletoService.controlFlujoVsB17(idEmpresa, corte));
        controles.addAll(controlSemaforoCompletoService.controlesInformesVsB17YG(idEmpresa, corte));
        // N-13b: cuenta de jubilados (por plantilla 42) = CJBM = G44. ADVERTENCIA por defecto; ERROR con saa.semaforo.cjbmNivelError=true.
        controles.add(controlSemaforoCompletoService.controlJubiladosVsG44(idEmpresa, corte));
        // Lote 54: la cuenta de jubilados contra el modulo completo (aportes tipo 23 vigentes, sin filtrar por estado). ERROR si difieren; lo toma el candado.
        controles.add(controlSemaforoCompletoService.controlJubiladosCuentaVsModulo(idEmpresa, corte));
        // Lote #21: facturas del TXT del periodo sin registrar (informativo: ADVERTENCIA o OK, nunca ERROR; las «No aceptada» no entran).
        controles.add(controlSemaforoCompletoService.controlFacturasTxtNoRegistradas(idEmpresa, corte));
        // N-7 (equipo 2): PGPC devengados sin su debito de fondo (aporte tipo 23). ERROR si hay alguno; si no se puede medir, ADVERTENCIA.
        controles.add(controlPgpcSinDebitoFondo(idEmpresa, anio, mes));
        return controles;
    }

    /**
     * D-206 - «1.4.02 = 1.4.99.05 por tipo al corte»: por grupo de cuentas (los tipos que comparten cuenta; en ASOPREP la provisión es una sola cuenta para
     * Q, P y H) y al total, solo con la contabilidad. OK si cuadra al centavo; ERROR con el detalle por tipo y por grupo si no. ADVERTENCIA si faltan las
     * plantillas 17 y 36 o no se pudo medir. Cuentas siempre de las plantillas, nunca un número en el código.
     */
    private ControlCierre controlProvision1402(Long idEmpresa, LocalDate corte) {
        ControlCierre c = new ControlCierre("CARTERA", CODIGO_PROVISION_1402, "1.4.02 = 1.4.99.05 por tipo al corte " + corte + " (regla D-206)");
        try {
            com.saa.ejb.crd.service.dto.ResultadoControlProvision r = controlProvisionInteresService.controlContable(idEmpresa, corte);
            if (!r.isAplica()) {
                c.setEstado(ControlCierre.ADVERTENCIA);
                c.setDetalle("No se pudo medir: " + String.join(" ", r.getExcepciones()));
                return c;
            }
            Map<String, Double> saldoCuenta = new TreeMap<String, Double>();
            for (com.saa.ejb.crd.service.dto.ResultadoControlProvision.Cuenta cuenta : r.getPorCuenta()) {
                saldoCuenta.put(cuenta.getCuenta(), cuenta.getContable());
            }
            StringBuilder sb = new StringBuilder("Por tipo de préstamo, saldo de la 1.4.02:");
            for (com.saa.ejb.crd.service.dto.ResultadoControlProvision.Tipo t : r.getPorTipo()) {
                sb.append(" tipo ").append(t.getIdTipoPrestamo()).append(' ').append(t.getCuenta1402()).append(' ')
                        .append(fmt(valor(saldoCuenta, t.getCuenta1402()))).append(';');
            }
            for (com.saa.ejb.crd.service.dto.ResultadoControlProvision.Grupo g : r.getPorGrupo()) {
                sb.append(" Grupo de tipos ").append(g.getTipos()).append(": 1.4.02 ").append(g.getCuentas1402()).append(' ').append(fmt(g.getContable1402()))
                        .append(" contra 1.4.99.05 ").append(g.getCuentas149905()).append(' ').append(fmt(g.getContable149905()))
                        .append(" (diferencia ").append(fmt(g.getDiferencia())).append(g.isCuadra() ? ", cuadra);" : ", NO cuadra);");
            }
            compara(c, r.getTotalContable1402(), r.getTotalContable149905(), sb.toString());
            if (!r.isCuadra()) {
                c.setEstado(ControlCierre.ERROR);
                c.setDetalle(c.getDetalle() + " Falta el asiento D-206 (manual, o el paso ⑭ del cierre de cartera con saa.cartera.ajusteD206Automatico encendida).");
            }
        } catch (Throwable e) {
            c.setEstado(ControlCierre.ADVERTENCIA);
            c.setDetalle("No se pudo evaluar: " + e.getMessage());
        }
        return c;
    }

    /** Código estable del control D-206 (lo lee la pantalla y el candado de cierre). */
    public static final String CODIGO_PROVISION_1402 = "PROVISION_1402_VS_149905";

    /** N-13 - estados financieros, flujo y CPRM/CCPM contra el B17 y las G (controles ESFO_VS_B17, FLUJO_VS_B17, CPRM_VS_B17_G42, CCPM_VS_B17_G48). */
    @EJB
    private com.saa.ejb.cnt.service.ControlSemaforoCompletoService controlSemaforoCompletoService;

    /** N-7 (equipo 2) - pensiones: PGPC sin debito de fondo (control PGPC_SIN_DEBITO_FONDO). */
    @EJB
    private com.saa.ejb.crd.service.ControlPensionFondoService controlPensionFondoService;

    /** N-9 (equipo 2) - bancos contra la conciliacion cerrada del mes (detras de saa.bancos.semaforoContraConciliacion). */
    @EJB
    private com.saa.ejb.tsr.service.ControlBancosConciliacionService controlBancosConciliacionService;

    /** Propiedad (apagada por defecto): el control BANCO_<cuenta> compara contra la conciliacion cerrada en vez del saldo bruto del extracto. */
    static final String PROPIEDAD_BANCOS_CONTRA_CONCILIACION = "saa.bancos.semaforoContraConciliacion";

    /** C48 — cuotas 7 sin fecha de pago (grupo CARTERA del semáforo). */
    @EJB
    private com.saa.ejb.crd.service.ControlCuotasSinFechaService controlCuotasSinFechaService;

    /** C52 - saldo contrario por cuenta (control SALDO_CONTRARIO_CUENTA). */
    @EJB
    private com.saa.ejb.cnt.service.SaldoContrarioCuentaService saldoContrarioCuentaService;

    /** C53 - aportes sin asiento y 2.1 contra el modulo (controles APORTES_SIN_ASIENTO y APORTES_21_VS_MODULO). */
    @EJB
    private com.saa.ejb.crd.service.ControlAportesService controlAportesService;

    /** D-206 - la línea PROVISION_1402_VS_149905 (solo contabilidad, por plantillas 17 y 36). */
    @EJB
    private com.saa.ejb.crd.service.ControlProvisionInteresService controlProvisionInteresService;

    /** L-8 - provision por tipo contra la G48 (control B17_1399_VS_G48_TIPO). */
    @EJB
    private com.saa.ejb.crd.service.ControlProvisionCarteraService controlProvisionCarteraService;

    /** L-7 - integridad del archivo B17 (control B17_OFICIAL). */
    @EJB
    private com.saa.ejb.cnt.service.IntegridadB17Service integridadB17Service;

    /** C50 - las G40-G51 atadas a la corrida de cartera vigente (control G_DESACTUALIZADAS). */
    @EJB
    private com.saa.ejb.rpr.service.ActualizacionEjecucionGService actualizacionEjecucionGService;

    /** C25 — seguimiento de novedades (grupo NOVEDADES del semáforo). */
    @EJB
    private com.saa.ejb.cnt.service.SeguimientoNovedadService seguimientoNovedadService;

    // =====================================================================
    // (a) Cuentas puente (D-024)
    // =====================================================================

    private void controlesPuentes(List<ControlCierre> controles, Long idEmpresa, LocalDate corte, LocalDate corteSig)
            throws Throwable {
        // P1 (PLAN-CUENTAS-A-PLANTILLA-2026-11-01.md): las cuatro cuentas puente se LEEN de la plantilla de
        // apertura del mes (alterno 1, PlantillasCredito.APERTURA_PLANILLA_MENSUAL), que tiene las cuatro
        // líneas del catálogo CrdLineaAsiento (aux1 1-4). Ya no hay cuentas escritas en el código ni respaldo:
        // si falta la plantilla o una línea, el control lo dice y no se evalúa.
        String cobrarAportes = cuentaPuente(idEmpresa, CrdLineaAsiento.APORTES_POR_COBRAR);
        String aplicarAportes = cuentaPuente(idEmpresa, CrdLineaAsiento.APORTES_POR_APLICAR);
        String cobrarPrestamos = cuentaPuente(idEmpresa, CrdLineaAsiento.PRESTAMOS_POR_COBRAR);
        String aplicarPrestamos = cuentaPuente(idEmpresa, CrdLineaAsiento.PRESTAMOS_POR_APLICAR);
        if (cobrarAportes == null || aplicarAportes == null || cobrarPrestamos == null || aplicarPrestamos == null) {
            ControlCierre c = new ControlCierre("PUENTES", "PUENTES_SIN_PLANTILLA",
                    "Cuentas puente en cero al " + corte + " (D-024)");
            c.setEstado(ControlCierre.ADVERTENCIA);
            c.setDetalle("No se pudo medir: la plantilla contable alterno " + PlantillasCredito.APERTURA_PLANILLA_MENSUAL
                    + " (apertura de la planilla mensual) de la empresa " + idEmpresa + " no tiene todas las líneas de las"
                    + " cuentas puente. Faltan: " + faltantes(cobrarAportes, "aportes por cobrar (aux1 " + CrdLineaAsiento.APORTES_POR_COBRAR + ")",
                            aplicarAportes, "aportes por aplicar (aux1 " + CrdLineaAsiento.APORTES_POR_APLICAR + ")",
                            cobrarPrestamos, "préstamos por cobrar (aux1 " + CrdLineaAsiento.PRESTAMOS_POR_COBRAR + ")",
                            aplicarPrestamos, "préstamos por aplicar (aux1 " + CrdLineaAsiento.PRESTAMOS_POR_APLICAR + ")")
                    + ". Corrija la plantilla; no hay cuenta de respaldo.");
            controles.add(c);
            return;
        }
        for (String cuenta : new String[] { cobrarAportes, aplicarAportes }) {
            double saldo = saldoDeudor(idEmpresa, corteSig, cuenta, null);
            ControlCierre c = new ControlCierre("PUENTES", "PUENTE_" + cuenta,
                    "Cuenta puente " + cuenta + " en cero al " + corte + " (D-024)");
            compara(c, saldo, 0D, "Saldo deudor de " + cuenta + " y subcuentas: " + fmt(saldo)
                    + ". D-024: la cuenta puente de excedentes/compensaciones debe quedar en 0 cada mes.");
            controles.add(c);
        }
        double s14 = saldoDeudor(idEmpresa, corteSig, cobrarPrestamos, null);
        double s23 = saldoDeudor(idEmpresa, corteSig, aplicarPrestamos, null);
        ControlCierre c = new ControlCierre("PUENTES", "PUENTE_" + cobrarPrestamos + "_" + aplicarPrestamos,
                cobrarPrestamos + " igual y opuesta a " + aplicarPrestamos + " al " + corte + " (D-024)");
        // valor = por cobrar (deudor), esperado = −por aplicar (deudor), es decir el saldo acreedor de la por aplicar.
        compara(c, s14, -s23, "Saldo deudor " + cobrarPrestamos + ": " + fmt(s14) + "; saldo acreedor " + aplicarPrestamos + ": "
                + fmt(-s23) + ". Deben ser iguales (excedentes D-010 por " + aplicarPrestamos + ").");
        controles.add(c);
    }

    /** Cuenta contable de la línea {@code aux1} de la plantilla de apertura de la empresa, o {@code null} si no existe. */
    private String cuentaPuente(Long idEmpresa, int aux1) throws Throwable {
        Long idPlantilla = plantillaService.codigoByAlterno(PlantillasCredito.APERTURA_PLANILLA_MENSUAL, idEmpresa);
        if (idPlantilla == null) {
            return null;
        }
        DetallePlantilla linea = detallePlantillaDaoService.selectByPlantillaYAuxiliar(idPlantilla, aux1);
        if (linea == null || linea.getPlanCuenta() == null || linea.getPlanCuenta().getCuentaContable() == null
                || linea.getPlanCuenta().getCuentaContable().trim().isEmpty()) {
            return null;
        }
        return linea.getPlanCuenta().getCuentaContable().trim();
    }

    /** Lista, separada por comas, las descripciones cuyo valor leído es {@code null}. Pares (valor, descripción). */
    private static String faltantes(String... paresValorDescripcion) {
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i + 1 < paresValorDescripcion.length; i += 2) {
            if (paresValorDescripcion[i] == null) {
                if (sb.length() > 0) {
                    sb.append(", ");
                }
                sb.append(paresValorDescripcion[i + 1]);
            }
        }
        return sb.toString();
    }

    // =====================================================================
    // (b) Ecuación contable
    // =====================================================================

    private void controlEcuacion(List<ControlCierre> controles, Long idEmpresa, LocalDate corte, LocalDate corteSig) {
        // P2 (PLAN-CUENTAS-A-PLANTILLA-2026-11-01.md): los grupos de nivel 1 salen del rubro 250
        // (CntParametroEstadoFinanciero.GRUPO_*), el mismo que leen los estados financieros oficiales
        // (EstadoFinancieroOficialServiceImpl). Antes eran los dígitos 1-5 escritos aquí. Sin el rubro o con un
        // grupo vacío no hay respaldo: el control lo dice y no se evalúa.
        Map<Integer, String> p = parametrosEstadosFinancieros();
        String gActivo = p.get(CntParametroEstadoFinanciero.GRUPO_ACTIVO);
        String gPasivo = p.get(CntParametroEstadoFinanciero.GRUPO_PASIVO);
        String gPatrimonio = p.get(CntParametroEstadoFinanciero.GRUPO_PATRIMONIO);
        String gIngresos = p.get(CntParametroEstadoFinanciero.GRUPO_INGRESOS);
        String gGastos = p.get(CntParametroEstadoFinanciero.GRUPO_GASTOS);
        ControlCierre c = new ControlCierre("ECUACION", "ECUACION_CONTABLE",
                "Ecuación contable al " + corte + ": activo = pasivo + patrimonio + resultado");
        if (gActivo == null || gPasivo == null || gPatrimonio == null || gIngresos == null || gGastos == null) {
            c.setEstado(ControlCierre.ADVERTENCIA);
            c.setDetalle("No se pudo medir: el rubro " + Rubros.CNT_PARAMETROS_ESTADOS_FINANCIEROS
                    + " (parámetros de los estados financieros) no tiene todos los grupos de nivel 1. Faltan: "
                    + faltantes(gActivo, "activo (GRUPO_ACTIVO " + CntParametroEstadoFinanciero.GRUPO_ACTIVO + ")",
                            gPasivo, "pasivo (GRUPO_PASIVO " + CntParametroEstadoFinanciero.GRUPO_PASIVO + ")",
                            gPatrimonio, "patrimonio (GRUPO_PATRIMONIO " + CntParametroEstadoFinanciero.GRUPO_PATRIMONIO + ")",
                            gIngresos, "ingresos (GRUPO_INGRESOS " + CntParametroEstadoFinanciero.GRUPO_INGRESOS + ")",
                            gGastos, "gastos (GRUPO_GASTOS " + CntParametroEstadoFinanciero.GRUPO_GASTOS + ")")
                    + ". Corrija el rubro; no hay grupo de respaldo.");
            controles.add(c);
            return;
        }
        double activo = saldoDeudor(idEmpresa, corteSig, gActivo, null);
        double pasivo = -saldoDeudor(idEmpresa, corteSig, gPasivo, null);
        double patrimonio = -saldoDeudor(idEmpresa, corteSig, gPatrimonio, null);
        double resultado = -saldoDeudor(idEmpresa, corteSig, gIngresos, null) - saldoDeudor(idEmpresa, corteSig, gGastos, null);
        compara(c, activo, pasivo + patrimonio + resultado,
                "Activo (" + gActivo + ") " + fmt(activo) + "; pasivo (" + gPasivo + ") " + fmt(pasivo) + "; patrimonio ("
                        + gPatrimonio + ") " + fmt(patrimonio) + "; resultado (" + gIngresos + " − " + gGastos + ") "
                        + fmt(resultado) + ". Mismo cálculo que la línea \"activo − pasivo − patrimonio − resultado\" de"
                        + " la cuadratura B17 ↔ G.");
        controles.add(c);
    }

    /** Parámetros del rubro 250 (estados financieros) activos: PDTRALTR → PDTRVLRV, sin vacíos. */
    private Map<Integer, String> parametrosEstadosFinancieros() {
        return parametroContableService.parametrosEstadosFinancieros();
    }

    // =====================================================================
    // (c) Cartera del módulo al corte vs contabilidad, por grupo (⑨)
    // =====================================================================

    private void controlesCartera(List<ControlCierre> controles, Long idEmpresa, Long anio, Long mes, LocalDate corte,
            LocalDate corteSig, EstadoPeriodo estado) {
        // P4-A: la raíz de la cartera sale del rubro 250 (CUENTA_CARTERA_CREDITOS); sin ella no se mide.
        String raiz = parametroContableService.valor(CntParametroEstadoFinanciero.CUENTA_CARTERA_CREDITOS);
        if (raiz == null) {
            controles.add(sinRaizCartera("CARTERA", "CARTERA_SIN_RAIZ", "Cartera del módulo vs contabilidad por grupo al " + corte));
            return;
        }
        String prefijoRaiz = ParametroContableService.comoPrefijo(raiz);
        // P4-B: las cuentas de la provisión salen de la plantilla 37 (líneas aux1 83); sin ellas no se mide.
        List<String> cuentasProvision = cuentasProvisionODefecto(idEmpresa);
        if (cuentasProvision.isEmpty()) {
            controles.add(sinProvisionCartera("CARTERA", "CARTERA_SIN_PROVISION",
                    "Cartera del módulo vs contabilidad por grupo al " + corte, idEmpresa));
            return;
        }
        // P4-C: el grupo Q/P/H sale de la configuración de bandas (BNDP → CBPR → PRDC.TPPRCDGO), una vez por control.
        GruposBandaCartera gruposBanda = parametroContableService.gruposBandaCartera(idEmpresa, prefijoRaiz);
        Map<String, Double> contable = capitalContablePorGrupo(idEmpresa, corteSig, prefijoRaiz, cuentasProvision, gruposBanda);
        Double contableSinGrupo = contable.remove(GruposBandaCartera.SIN_GRUPO);
        if (contableSinGrupo != null) {
            ControlCierre sg = new ControlCierre("CARTERA", "CARTERA_SIN_GRUPO",
                    "Cuentas de cartera sin grupo derivable de las bandas, con saldo contable");
            sg.setValor(redondea(contableSinGrupo));
            sg.setEstado(ControlCierre.ADVERTENCIA);
            sg.setDetalle("Hay " + fmt(contableSinGrupo) + " de saldo contable en cuentas " + raiz + " que no están en una"
                    + " banda activa de un único tipo de préstamo (CRD.BNDP/CBPR/PRDC): no entran a ningún grupo Q/P/H."
                    + " Revise la configuración de bandas.");
            controles.add(sg);
        }
        Long idCorrida = estado != null ? estado.getIdCorridaCartera() : null;
        if (idCorrida == null) {
            ControlCierre c = new ControlCierre("CARTERA", "CARTERA_NO_CERRADA",
                    "Cartera del módulo vs contabilidad por grupo al " + corte);
            c.setEstado(ControlCierre.ADVERTENCIA);
            StringBuilder sb = new StringBuilder("Cartera no cerrada: el mes " + anio + "-" + dos(mes)
                    + " no tiene corrida de cierre de cartera EJECUTADA vigente (CRD.CRCT), así que no hay"
                    + " distribución del módulo al corte con la cual comparar. Cierre la cartera antes del período"
                    + " contable (C17). Capital contable " + raiz + " (sin la provisión " + cuentasProvision + ") por grupo:");
            for (Map.Entry<String, Double> e : contable.entrySet()) {
                sb.append(' ').append(e.getKey()).append(' ').append(fmt(e.getValue())).append(';');
            }
            c.setDetalle(sb.toString());
            controles.add(c);
            return;
        }
        // Distribución del módulo que la corrida vigente dejó al corte (CRD.BDCC = snapshot de distNueva).
        Query q = em.createNativeQuery(
                " SELECT p.PLNNCNTA, SUM(NVL(b.BDCCCPTL, 0)) FROM CRD.BDCC b "
                + " LEFT JOIN CNT.PLNN p ON p.PLNNCDGO = b.PLNNCDGO "
                + " WHERE b.CRCTCDGO = :corrida GROUP BY p.PLNNCNTA");
        q.setParameter("corrida", idCorrida);
        Map<String, Double> modulo = new TreeMap<String, Double>();
        double sinCuenta = 0D;
        for (Object fila : q.getResultList()) {
            Object[] f = (Object[]) fila;
            String grupo = grupoBanda(f[0] != null ? f[0].toString() : null, prefijoRaiz, cuentasProvision, gruposBanda);
            if (grupo == null) {
                sinCuenta += aDouble(f[1]);
                continue;
            }
            if (GruposBandaCartera.SIN_GRUPO.equals(grupo) && Math.abs(aDouble(f[1])) < TOLERANCIA) {
                continue; // sin grupo y sin capital: se ignora sin aviso (P4-C)
            }
            modulo.merge(grupo, aDouble(f[1]), Double::sum);
        }
        Double moduloSinGrupo = modulo.remove(GruposBandaCartera.SIN_GRUPO);
        if (moduloSinGrupo != null) {
            ControlCierre sg = new ControlCierre("CARTERA", "CARTERA_SIN_GRUPO_MODULO",
                    "Capital del módulo en bandas sin grupo derivable");
            sg.setValor(redondea(moduloSinGrupo));
            sg.setEstado(ControlCierre.ADVERTENCIA);
            sg.setDetalle("La corrida " + idCorrida + " tiene " + fmt(moduloSinGrupo) + " de capital en cuentas " + raiz
                    + " que no están en una banda activa de un único tipo de préstamo: no entran a ningún grupo Q/P/H.");
            controles.add(sg);
        }
        java.util.Set<String> grupos = new java.util.TreeSet<String>();
        grupos.addAll(modulo.keySet());
        grupos.addAll(contable.keySet());
        for (String grupo : grupos) {
            double cnt = valor(contable, grupo);
            double mod = valor(modulo, grupo);
            ControlCierre c = new ControlCierre("CARTERA", "CARTERA_GRUPO_" + grupo,
                    "Cartera grupo " + grupo + " (" + gruposBanda.nombreDe(grupo) + "): contabilidad vs módulo al " + corte);
            compara(c, cnt, mod, "Contabilidad " + raiz + " (sin la provisión) " + fmt(cnt) + "; módulo (corrida de cierre " + idCorrida
                    + ", CRD.BDCC) " + fmt(mod) + ". La diferencia es la que el ⑨ deja en la banda .25 del grupo hasta"
                    + " explicarla o decidirla (D-011).");
            controles.add(c);
        }
        if (Math.abs(sinCuenta) >= TOLERANCIA) {
            ControlCierre c = new ControlCierre("CARTERA", "CARTERA_SIN_CUENTA",
                    "Capital del módulo en bandas sin cuenta contable");
            c.setValor(redondea(sinCuenta));
            c.setEstado(ControlCierre.ADVERTENCIA);
            c.setDetalle("La corrida " + idCorrida + " tiene " + fmt(sinCuenta)
                    + " de capital en bandas sin cuenta " + raiz + " (CRD.BDCC.PLNNCDGO nulo o fuera de " + raiz
                    + "): parametrice las bandas.");
            controles.add(c);
        }
    }

    /**
     * El ④ (y el ④b) de la corrida vigente del mes: la línea de INTERÉS ORDINARIO del asiento contra la suma del libro MVIC 11
     * vigente de ese mismo asiento, por cuenta (la cuenta sale de la plantilla de devengo, por tipo de préstamo; una cuenta
     * puede servir a varios tipos). El asiento y el libro salen de una sola lista en el cierre; si difieren en más de 0,01,
     * algo se grabó mal o se tocó después: ERROR (el 1.4.02 devengó más o menos que el libro). Solo lectura, sin propiedad.
     * Nunca lanza: si no puede medir, deja una advertencia.
     */
    private void controlDevengoAsientoVsLibro(List<ControlCierre> controles, Long idEmpresa, Long idCorrida) {
        if (idCorrida == null) {
            return; // sin corrida vigente no hay asiento del ④ que medir (CARTERA_NO_CERRADA ya avisa)
        }
        String descripcion = "Devengo ④: línea de interés ordinario del asiento contra el libro MVIC 11 (corrida " + idCorrida + ")";
        try {
            Long plantilla = plantillaService.codigoByAlterno(PlantillasCredito.DEVENGO_INTERESES, idEmpresa);
            if (plantilla == null || plantilla.longValue() == 0L) {
                controles.add(noSePudoEvaluar("CARTERA_DEVENGO_LIBRO", descripcion,
                        new IncomeException("No existe la plantilla de devengo de intereses para la empresa " + idEmpresa + ".")));
                return;
            }
            // cuenta -> tipos de préstamo que la usan (la cuenta sale de la plantilla, nunca del código)
            Map<String, List<Long>> tiposPorCuenta = new TreeMap<String, List<Long>>();
            for (Object t : em.createNativeQuery(" SELECT DISTINCT TPPRCDGO FROM CRD.PRDC WHERE TPPRCDGO IS NOT NULL ORDER BY 1").getResultList()) {
                Long tipo = Long.valueOf(((Number) t).longValue());
                DetallePlantilla linea = detallePlantillaDaoService.selectByPlantillaYAuxiliares(plantilla,
                        CrdLineaAsiento.INTERES_ORDINARIO_POR_COBRAR, tipo.intValue());
                if (linea != null && linea.getPlanCuenta() != null && linea.getPlanCuenta().getCuentaContable() != null) {
                    tiposPorCuenta.computeIfAbsent(linea.getPlanCuenta().getCuentaContable(), k -> new ArrayList<Long>()).add(tipo);
                }
            }
            Query qa = em.createNativeQuery(" SELECT ANCCASNT, ANCCTPOO FROM CRD.ANCC WHERE CRCTCDGO = :corrida AND ANCCTPOO IN ("
                    + com.saa.rubros.SubProcesoCierreCartera.DEVENGO_INTERESES + ", "
                    + com.saa.rubros.SubProcesoCierreCartera.DEVENGO_PRIMERA_CUOTA + ") AND ANCCASNT IS NOT NULL ORDER BY ANCCTPOO, ANCCCDGO");
            qa.setParameter("corrida", idCorrida);
            for (Object fa : qa.getResultList()) {
                Object[] a = (Object[]) fa;
                long asiento = ((Number) a[0]).longValue();
                boolean primera = ((Number) a[1]).longValue() == com.saa.rubros.SubProcesoCierreCartera.DEVENGO_PRIMERA_CUOTA;
                String paso = primera ? "4B" : "4";
                // debe por cuenta de las líneas de interés ordinario del asiento
                Map<String, Double> debePorCuenta = new TreeMap<String, Double>();
                Query qd = em.createNativeQuery(" SELECT DTASCNTA, SUM(NVL(DTASDBEE, 0)) FROM CNT.DTAS WHERE ASNTCDGO = :asiento"
                        + " AND DTASDSCR LIKE 'INTERES ORDINARIO por cobrar%' GROUP BY DTASCNTA");
                qd.setParameter("asiento", asiento);
                for (Object fd : qd.getResultList()) {
                    Object[] d = (Object[]) fd;
                    debePorCuenta.put(String.valueOf(d[0]), aDouble(d[1]));
                }
                // libro vigente por tipo de préstamo (el del producto hoy)
                Map<Long, Double> libroPorTipo = new TreeMap<Long, Double>();
                Query ql = em.createNativeQuery(" SELECT pr.TPPRCDGO, SUM(m.MVICVLOR) FROM CRD.MVIC m JOIN CRD.PRST p ON p.PRSTCDGO = m.PRSTCDGO"
                        + " JOIN CRD.PRDC pr ON pr.PRDCCDGO = p.PRDCCDGO WHERE m.ASNTCDGO = :asiento AND m.MVICTPMV = 11"
                        + " AND NVL(m.MVICANUL, 0) = 0 GROUP BY pr.TPPRCDGO");
                ql.setParameter("asiento", asiento);
                for (Object fl : ql.getResultList()) {
                    Object[] l = (Object[]) fl;
                    libroPorTipo.put(Long.valueOf(((Number) l[0]).longValue()), aDouble(l[1]));
                }
                java.util.Set<String> cuentas = new java.util.TreeSet<String>(debePorCuenta.keySet());
                for (Map.Entry<String, List<Long>> e : tiposPorCuenta.entrySet()) {
                    for (Long tipo : e.getValue()) {
                        if (libroPorTipo.containsKey(tipo)) {
                            cuentas.add(e.getKey());
                        }
                    }
                }
                java.util.Set<Long> tiposCubiertos = new java.util.HashSet<Long>();
                for (String cuenta : cuentas) {
                    double debe = valor(debePorCuenta, cuenta);
                    double libro = 0D;
                    List<Long> tipos = tiposPorCuenta.getOrDefault(cuenta, new ArrayList<Long>());
                    for (Long tipo : tipos) {
                        libro += libroPorTipo.getOrDefault(tipo, 0D);
                        tiposCubiertos.add(tipo);
                    }
                    ControlCierre c = new ControlCierre("CARTERA", "CARTERA_DEVENGO_LIBRO_" + paso + "_" + asiento + "_" + cuenta,
                            "Devengo ④" + (primera ? "b" : "") + " asiento " + asiento + " cuenta " + cuenta + " (tipos " + tipos
                            + "): línea de interés ordinario contra el libro MVIC 11");
                    double dif = debe - libro;
                    boolean ok = Math.abs(dif) <= 0.01D;
                    c.setValor(redondea(debe));
                    c.setEsperado(redondea(libro));
                    c.setDiferencia(redondea(dif));
                    c.setEstado(ok ? ControlCierre.OK : ControlCierre.ERROR);
                    c.setDetalle("Corrida " + idCorrida + ", asiento " + asiento + ": la línea del asiento suma " + fmt(debe)
                            + " y el libro MVIC 11 vigente de ese asiento suma " + fmt(libro) + "."
                            + (ok ? "" : " Diferencia: " + fmt(dif) + ". El asiento y el libro salen de una sola lista en el cierre: si difieren,"
                            + " se grabaron mal o se tocaron después. Decide el cuadre si se corrige el 1.4.02 contra el ingreso o el libro."));
                    controles.add(c);
                }
                for (Map.Entry<Long, Double> e : libroPorTipo.entrySet()) {
                    if (!tiposCubiertos.contains(e.getKey()) && Math.abs(e.getValue()) > 0.01D) {
                        ControlCierre c = new ControlCierre("CARTERA", "CARTERA_DEVENGO_LIBRO_" + paso + "_" + asiento + "_T" + e.getKey(),
                                "Devengo ④ asiento " + asiento + ": libro MVIC 11 del tipo " + e.getKey() + " sin línea en la plantilla");
                        c.setValor(0D);
                        c.setEsperado(redondea(e.getValue()));
                        c.setDiferencia(redondea(-e.getValue()));
                        c.setEstado(ControlCierre.ERROR);
                        c.setDetalle("El libro MVIC 11 del asiento " + asiento + " trae " + fmt(e.getValue()) + " del tipo " + e.getKey()
                                + " y la plantilla de devengo no tiene línea de interés ordinario por cobrar para ese tipo.");
                        controles.add(c);
                    }
                }
            }
        } catch (Throwable e) {
            controles.add(noSePudoEvaluar("CARTERA_DEVENGO_LIBRO", descripcion, e));
        }
    }

    /**
     * Capital contable de cartera (raíz sin la provisión) por grupo Q/P/H, la misma agrupación del ⑨ mensual.
     * P4-A: la raíz ({@code prefijoRaiz}, hoy «1.3.») se lee del rubro 250. P4-B: la provisión se excluye por las
     * cuentas de la plantilla 37 ({@code cuentasProvision}). P4-C: el grupo sale de {@code gruposBanda}; las cuentas
     * sin grupo se acumulan bajo {@link GruposBandaCartera#SIN_GRUPO} solo si tienen saldo (con saldo 0 se ignoran).
     */
    private Map<String, Double> capitalContablePorGrupo(Long idEmpresa, LocalDate corteSig, String prefijoRaiz,
            List<String> cuentasProvision, GruposBandaCartera gruposBanda) {
        Query q = em.createNativeQuery(
                " SELECT d.DTASCNTA, SUM(NVL(d.DTASDBEE, 0)) - SUM(NVL(d.DTASHBRR, 0)) "
                + " FROM CNT.DTAS d JOIN CNT.ASNT a ON a.ASNTCDGO = d.ASNTCDGO "
                + " WHERE a.PJRQCDGO = :empresa AND a.ASNTESTD IN (1, 3) AND a.ASNTFCHA < :corteSig "
                + " AND d.DTASCNTA LIKE :raiz AND d.DTASCNTA NOT IN (:provision) GROUP BY d.DTASCNTA");
        q.setParameter("empresa", idEmpresa);
        q.setParameter("corteSig", Date.valueOf(corteSig));
        q.setParameter("raiz", prefijoRaiz + "%");
        q.setParameter("provision", cuentasProvision);
        Map<String, Double> grupos = new TreeMap<String, Double>();
        for (Object fila : q.getResultList()) {
            Object[] f = (Object[]) fila;
            String grupo = grupoBanda(f[0] != null ? f[0].toString() : null, prefijoRaiz, cuentasProvision, gruposBanda);
            if (grupo != null) {
                if (GruposBandaCartera.SIN_GRUPO.equals(grupo) && Math.abs(aDouble(f[1])) < TOLERANCIA) {
                    continue; // sin grupo y con saldo 0 (p. ej. 1.3.07): se ignora sin aviso
                }
                grupos.merge(grupo, aDouble(f[1]), Double::sum);
            }
        }
        return grupos;
    }

    /**
     * Grupo de la cuenta de banda, el mismo del ⑨ mensual ({@code CierreCarteraServiceImpl.grupoBanda}): la letra que
     * da {@code gruposBanda} (P4-C, BNDP → CBPR → PRDC.TPPRCDGO) o {@link GruposBandaCartera#SIN_GRUPO}; {@code null}
     * si la cuenta no es de la raíz de cartera o es de la provisión (P4-A, P4-B).
     */
    private static String grupoBanda(String cuenta, String prefijoRaiz, List<String> cuentasProvision,
            GruposBandaCartera gruposBanda) {
        if (cuenta == null || !cuenta.startsWith(prefijoRaiz) || cuentasProvision.contains(cuenta)) {
            return null;
        }
        return gruposBanda.grupoDe(cuenta);
    }

    // =====================================================================
    // (d) Bancos: saldo contable vs último saldo del extracto importado del mes
    // =====================================================================

    private void controlesBancos(List<ControlCierre> controles, Long idEmpresa, Long anio, Long mes, LocalDate corte,
            LocalDate corteSig) {
        // N-9 (equipo 2): con la propiedad encendida, el criterio es la conciliacion CERRADA del mes (un cheque en transito ya no da ERROR eterno). Apagada, como siempre.
        if (Boolean.getBoolean(PROPIEDAD_BANCOS_CONTRA_CONCILIACION) && controlesBancosConciliacion(controles, idEmpresa, anio, mes, corte)) {
            return;
        }
        // Cuentas bancarias reales (C12: TSR.BNCO.BNCOREAL = 1) activas, con su cuenta contable. El extracto
        // vigente (EXBCESTD = 1) del período del mes con la fecha "hasta" más reciente; a igualdad, el último cargado.
        Query q = em.createNativeQuery(
                " SELECT c.CNBCCDGO, p.PLNNCNTA, "
                + "  (SELECT SUM(NVL(d.DTASDBEE, 0)) - SUM(NVL(d.DTASHBRR, 0)) FROM CNT.DTAS d "
                + "     JOIN CNT.ASNT a ON a.ASNTCDGO = d.ASNTCDGO "
                + "    WHERE a.PJRQCDGO = :empresa AND a.ASNTESTD IN (1, 3) AND a.ASNTFCHA < :corteSig "
                + "      AND d.DTASCNTA = p.PLNNCNTA), "
                + "  (SELECT MAX(e.EXBCSLFN) KEEP (DENSE_RANK LAST ORDER BY e.EXBCFHST NULLS FIRST, e.EXBCCDGO) "
                + "     FROM TSR.EXBC e JOIN CNT.PRDO r ON r.PRDOCDGO = e.PRDOCDGO "
                + "    WHERE e.CNBCCDGO = c.CNBCCDGO AND e.EXBCESTD = 1 AND r.PRDOANNN = :anio AND r.PRDOMSSS = :mes), "
                + "  (SELECT MAX(e.EXBCCDGO) KEEP (DENSE_RANK LAST ORDER BY e.EXBCFHST NULLS FIRST, e.EXBCCDGO) "
                + "     FROM TSR.EXBC e JOIN CNT.PRDO r ON r.PRDOCDGO = e.PRDOCDGO "
                + "    WHERE e.CNBCCDGO = c.CNBCCDGO AND e.EXBCESTD = 1 AND r.PRDOANNN = :anio AND r.PRDOMSSS = :mes) "
                + " FROM TSR.CNBC c JOIN TSR.BNCO b ON b.BNCOCDGO = c.BNCOCDGO "
                + " JOIN CNT.PLNN p ON p.PLNNCDGO = c.PLNNCDGO "
                + " WHERE b.PJRQCDGO = :empresa AND NVL(b.BNCOREAL, 1) = 1 AND c.CNBCESTD = 1 "
                + " ORDER BY p.PLNNCNTA, c.CNBCCDGO");
        q.setParameter("empresa", idEmpresa);
        q.setParameter("corteSig", Date.valueOf(corteSig));
        q.setParameter("anio", anio);
        q.setParameter("mes", mes);
        List<?> filas = q.getResultList();
        if (filas.isEmpty()) {
            ControlCierre c = new ControlCierre("BANCOS", "BANCOS_SIN_CUENTAS", "Bancos contra extracto al " + corte);
            c.setEstado(ControlCierre.ADVERTENCIA);
            c.setDetalle("No hay cuentas bancarias reales activas con cuenta contable (TSR.CNBC / BNCOREAL = 1).");
            controles.add(c);
            return;
        }
        for (Object fila : filas) {
            Object[] f = (Object[]) fila;
            Long idCuenta = aLong(f[0]);
            String cuenta = f[1] != null ? f[1].toString() : "?";
            double saldo = aDouble(f[2]);
            ControlCierre c = new ControlCierre("BANCOS", "BANCO_" + cuenta,
                    "Banco " + cuenta + " (cuenta bancaria " + idCuenta + "): saldo contable vs extracto al " + corte);
            if (f[3] == null) {
                c.setValor(redondea(saldo));
                c.setEstado(ControlCierre.ADVERTENCIA);
                c.setDetalle("Sin extracto importado para " + anio + "-" + dos(mes) + " (TSR.EXBC vigente del período)."
                        + " Saldo contable " + fmt(saldo) + ". Importe el extracto en Tesorería > Extractos bancarios.");
            } else {
                double extracto = aDouble(f[3]);
                compara(c, saldo, extracto, "Saldo contable " + fmt(saldo) + "; saldo final del extracto " + aLong(f[4])
                        + ": " + fmt(extracto) + ". Una diferencia son partidas en tránsito o sin registrar:"
                        + " revisar la conciliación del mes.");
            }
            controles.add(c);
        }
    }

    /**
     * N-9: un control BANCO_<cuenta> por cuenta bancaria real, con el resultado de {@code ControlBancosConciliacionService}: ERROR_DIFERENCIA = ERROR; SIN_CONCILIACION_CERRADA = ADVERTENCIA (para
     * que el candado no bloquee un mes aun sin conciliar); OK = OK. Si el saldo mayorizado y el saldo por asientos difieren, el detalle lo dice (es un hallazgo). Devuelve {@code false} si
     * el servicio no pudo medir (se cae al criterio de siempre).
     */
    private boolean controlesBancosConciliacion(List<ControlCierre> controles, Long idEmpresa, Long anio, Long mes, LocalDate corte) {
        List<com.saa.model.tsr.ResultadoBancoConciliacion> filas;
        try {
            filas = controlBancosConciliacionService.evaluar(idEmpresa, anio, mes);
        } catch (Throwable e) {
            System.err.println("ControlCierre.controlesBancosConciliacion: " + e.getMessage());
            return false;
        }
        if (filas == null || filas.isEmpty()) {
            return false;
        }
        for (com.saa.model.tsr.ResultadoBancoConciliacion r : filas) {
            String cuenta = r.getCuentaContable() != null ? r.getCuentaContable() : "?";
            double contable = r.getSaldoContable() != null ? r.getSaldoContable() : 0D;
            ControlCierre c = new ControlCierre("BANCOS", "BANCO_" + cuenta,
                    "Banco " + cuenta + " (cuenta bancaria " + r.getIdCuentaBancaria() + "): saldo contable vs conciliación cerrada al " + corte);
            c.setValor(redondea(contable));
            String hallazgo = "";
            if (r.getSaldoContableControl() != null && Math.abs(r.getSaldoContableControl() - contable) > TOLERANCIA) {
                hallazgo = " Diferencia entre saldo mayorizado y saldo por asientos: " + fmt(contable - r.getSaldoContableControl())
                        + " (mayorizado " + fmt(contable) + ", por asientos " + fmt(r.getSaldoContableControl()) + ").";
            }
            if (com.saa.model.tsr.ResultadoBancoConciliacion.OK.equals(r.getResultado())) {
                c.setEsperado(redondea(r.getSaldoConciliado() != null ? r.getSaldoConciliado() : contable));
                c.setDiferencia(0D);
                c.setEstado(ControlCierre.OK);
                c.setDetalle("Saldo contable " + fmt(contable) + " = saldo en libros de la conciliación cerrada " + r.getConciliacion() + "." + hallazgo);
            } else if (com.saa.model.tsr.ResultadoBancoConciliacion.ERROR_DIFERENCIA.equals(r.getResultado())) {
                double conciliado = r.getSaldoConciliado() != null ? r.getSaldoConciliado() : 0D;
                c.setEsperado(redondea(conciliado));
                c.setDiferencia(redondea(r.getDiferencia() != null ? r.getDiferencia() : contable - conciliado));
                c.setEstado(ControlCierre.ERROR);
                c.setDetalle("Saldo contable " + fmt(contable) + " distinto del saldo en libros de la conciliación cerrada " + r.getConciliacion() + " (" + fmt(conciliado)
                        + "), diferencia " + fmt(r.getDiferencia() != null ? r.getDiferencia() : contable - conciliado) + "." + hallazgo);
            } else {
                c.setEstado(ControlCierre.ADVERTENCIA);
                c.setDetalle("Sin conciliación cerrada del mes " + anio + "-" + dos(mes) + (r.getEstadoConciliacion() != null ? " (la más reciente está en estado " + r.getEstadoConciliacion() + ")" : "")
                        + ". Saldo contable " + fmt(contable) + "." + hallazgo);
            }
            controles.add(c);
        }
        return true;
    }

    /** N-7: PGPC devengados sin su debito de fondo. ERROR si cantidad > 0; ADVERTENCIA «no se pudo medir» si el servicio falla. */
    private ControlCierre controlPgpcSinDebitoFondo(Long idEmpresa, Long anio, Long mes) {
        ControlCierre c = new ControlCierre("PENSIONES", "PGPC_SIN_DEBITO_FONDO", "Pensiones devengadas del mes sin su débito de fondo (aporte tipo 23)");
        try {
            com.saa.ejb.crd.service.dto.ResultadoControlPgpcFondo r = controlPensionFondoService.pgpcSinDebitoDeFondo(idEmpresa, anio, mes);
            c.setValor(Double.valueOf(r.getValorTotal()));
            c.setEsperado(0D);
            c.setDiferencia(Double.valueOf(r.getValorTotal()));
            if (r.getCantidad() > 0) {
                c.setEstado(ControlCierre.ERROR);
                c.setDetalle(r.getCantidad() + " PGPC devengado(s) en " + anio + "-" + dos(mes) + " sin débito de fondo, por " + fmt(r.getValorTotal()) + ". Ejemplos (PGPC): "
                        + r.getEjemplos() + ". Ver N7-PENSIONES-REVERSO-DEVENGO-Y-CONTROL.md.");
            } else {
                c.setEstado(ControlCierre.OK);
                c.setDetalle("Todo PGPC devengado de " + anio + "-" + dos(mes) + " tiene su débito de fondo.");
            }
        } catch (Throwable e) {
            c.setEstado(ControlCierre.ADVERTENCIA);
            c.setDetalle("No se pudo medir: " + (e.getMessage() != null ? e.getMessage() : e.getClass().getSimpleName()));
        }
        return c;
    }

    // =====================================================================
    // (e) Asientos del mes descuadrados, incompletos (borrador) o sin líneas
    // =====================================================================

    private void controlesAsientos(List<ControlCierre> controles, Long idEmpresa, LocalDate inicio, LocalDate corteSig) {
        Query q = em.createNativeQuery(
                " SELECT a.ASNTCDGO, a.ASNTNMRO, SUM(NVL(d.DTASDBEE, 0)) - SUM(NVL(d.DTASHBRR, 0)) "
                + " FROM CNT.ASNT a JOIN CNT.DTAS d ON d.ASNTCDGO = a.ASNTCDGO "
                + " WHERE a.PJRQCDGO = :empresa AND a.ASNTESTD IN (1, 3) "
                + "   AND a.ASNTFCHA >= :inicio AND a.ASNTFCHA < :corteSig "
                + " GROUP BY a.ASNTCDGO, a.ASNTNMRO "
                + " HAVING ABS(SUM(NVL(d.DTASDBEE, 0)) - SUM(NVL(d.DTASHBRR, 0))) >= 0.005 ORDER BY a.ASNTCDGO");
        q.setParameter("empresa", idEmpresa);
        q.setParameter("inicio", Date.valueOf(inicio));
        q.setParameter("corteSig", Date.valueOf(corteSig));
        List<?> descuadrados = q.getResultList();
        double total = 0D;
        StringBuilder ids = new StringBuilder();
        int n = 0;
        for (Object fila : descuadrados) {
            Object[] f = (Object[]) fila;
            total += Math.abs(aDouble(f[2]));
            if (n++ < 20) {
                ids.append(ids.length() > 0 ? ", " : "").append(aLong(f[0])).append(" (").append(fmt(aDouble(f[2]))).append(')');
            }
        }
        ControlCierre c = new ControlCierre("ASIENTOS", "ASIENTOS_DESCUADRADOS",
                "Asientos vigentes del mes con debe ≠ haber");
        c.setValor(Double.valueOf(descuadrados.size()));
        c.setEsperado(Double.valueOf(0D));
        c.setDiferencia(Double.valueOf(descuadrados.size()));
        c.setEstado(descuadrados.isEmpty() ? ControlCierre.OK : ControlCierre.ERROR);
        c.setDetalle(descuadrados.isEmpty() ? "Todos los asientos activos o reversados del mes cuadran."
                : descuadrados.size() + " asiento(s) descuadrado(s) por " + fmt(total) + " en total. Códigos: " + ids
                        + (descuadrados.size() > 20 ? ", …" : "") + ".");
        controles.add(c);

        long incompletos = contar(" SELECT COUNT(*) FROM CNT.ASNT a WHERE a.PJRQCDGO = :empresa AND a.ASNTESTD = 4 "
                + " AND a.ASNTFCHA >= :inicio AND a.ASNTFCHA < :corteSig", idEmpresa, inicio, corteSig);
        ControlCierre b = new ControlCierre("ASIENTOS", "ASIENTOS_BORRADOR", "Asientos del mes en borrador (incompletos)");
        b.setValor(Double.valueOf(incompletos));
        b.setEsperado(Double.valueOf(0D));
        b.setDiferencia(Double.valueOf(incompletos));
        b.setEstado(incompletos == 0 ? ControlCierre.OK : ControlCierre.ADVERTENCIA);
        b.setDetalle(incompletos == 0 ? "No hay asientos incompletos (estado 4) en el mes."
                : incompletos + " asiento(s) en estado INCOMPLETO (4) con fecha del mes: no suman en los saldos;"
                        + " completarlos o anularlos antes de cerrar.");
        controles.add(b);

        long vacios = contar(" SELECT COUNT(*) FROM CNT.ASNT a WHERE a.PJRQCDGO = :empresa AND a.ASNTESTD IN (1, 3) "
                + " AND a.ASNTFCHA >= :inicio AND a.ASNTFCHA < :corteSig "
                + " AND NOT EXISTS (SELECT 1 FROM CNT.DTAS d WHERE d.ASNTCDGO = a.ASNTCDGO)", idEmpresa, inicio, corteSig);
        ControlCierre v = new ControlCierre("ASIENTOS", "ASIENTOS_SIN_LINEAS", "Asientos vigentes del mes sin líneas");
        v.setValor(Double.valueOf(vacios));
        v.setEsperado(Double.valueOf(0D));
        v.setDiferencia(Double.valueOf(vacios));
        v.setEstado(vacios == 0 ? ControlCierre.OK : ControlCierre.ADVERTENCIA);
        v.setDetalle(vacios == 0 ? "Todos los asientos vigentes del mes tienen líneas."
                : vacios + " asiento(s) activo(s) sin ninguna línea: no afectan saldos, pero ocupan número;"
                        + " revisar si deben anularse.");
        controles.add(v);
    }

    private long contar(String sql, Long idEmpresa, LocalDate inicio, LocalDate corteSig) {
        Query q = em.createNativeQuery(sql);
        q.setParameter("empresa", idEmpresa);
        q.setParameter("inicio", Date.valueOf(inicio));
        q.setParameter("corteSig", Date.valueOf(corteSig));
        Object r = q.getSingleResult();
        return r instanceof Number ? ((Number) r).longValue() : 0L;
    }

    // =====================================================================
    // (f) Cuadratura B17 ↔ G (lógica de 10-cuadratura-b17-g.js)
    // =====================================================================

    /**
     * C39 (23-nov-2026, D-150): la Superintendencia rechaza el B17 si alguna cuenta tiene saldo negativo (salvo las
     * correctoras). Se arma el B17 preliminar del mes en el motor de balances (C19b) y se cuentan sus avisos
     * «SALDO NEGATIVO» (TempReportesServiceImpl.agregaAvisosSaldoNegativo). Solo calcula: no escribe en CNT.DTMT.
     */
    private ControlCierre controlSaldosNegativosB17(Long idEmpresa, LocalDate corte) {
        ControlCierre c = new ControlCierre("B17_G", "B17_SALDOS_NEGATIVOS",
                "B17: ninguna cuenta con saldo negativo (salvo provisiones y depreciaciones)");
        try {
            com.saa.model.cnt.ParametrosBalance s = new com.saa.model.cnt.ParametrosBalance();
            s.setEmpresa(idEmpresa);
            s.setCodigoEstructura("B17");
            s.setFechaFin(corte);
            s.setPreliminar(Boolean.TRUE);
            List<String> negativos = new java.util.ArrayList<>();
            String aviso = TempReportesServiceImpl.AVISO_SALDO_NEGATIVO;
            for (String a : tempReportesService.calculaRenglones(s).getAdvertencias()) {
                if (a != null && a.startsWith("SALDO NEGATIVO")) negativos.add(a.replace(aviso, ""));
            }
            c.setValor((double) negativos.size());
            c.setEsperado(0.0);
            c.setDiferencia((double) negativos.size());
            c.setEstado(negativos.isEmpty() ? ControlCierre.OK : ControlCierre.ERROR);
            c.setDetalle(negativos.isEmpty() ? "Sin cuentas negativas en el B17 al " + corte + "."
                    : "La Superintendencia rechaza el B17 con estas cuentas: " + String.join("; ", negativos)
                            + ". Reclasificar antes de cerrar (ver D-150).");
        } catch (Throwable e) {
            c.setEstado(ControlCierre.ADVERTENCIA);
            c.setDetalle("No se pudo armar el B17 para revisar saldos negativos: " + (e.getMessage() != null ? e.getMessage() : e.getClass().getSimpleName()));
        }
        return c;
    }

    private void controlesB17G(List<ControlCierre> controles, Long idEmpresa, Long anio, Long mes, LocalDate corte,
            LocalDate corteSig) {
        // El plan de cuentas del SAA sigue el catálogo de la Superintendencia: la cuenta 21 del B17 es la 2.1,
        // la 13 es la raíz de la cartera y la 1399 son las cuentas de provisión de la plantilla 37 (verificado contra
        // el B17 de mayo 2025; hoy 1.3 y 1.3.99.xx, leídas del rubro 250 y de la plantilla, no escritas en el código).
        // Hasta que el B17 se genere en el motor de balances (C19b), se compara con la contabilidad directa.
        // L-7: integridad del archivo B17 que se presenta (/esrp/archivo): lineas, suma de control, padre = hijas, ecuacion y renglones en cero. ERROR si falla o no se genera.
        controles.add(integridadB17Service.controlIntegridad(idEmpresa, corte));
        controles.add(controlSaldosNegativosB17(idEmpresa, corte));

        // C50: si la ultima ejecucion de las G esta desactualizada (corrida de cartera reversada o reemplazada, o asiento posterior),
        // no se compara contra ella: un solo control en ERROR con el motivo.
        com.saa.ejb.rpr.service.ReglaActualizacionG.Resultado estadoG;
        try {
            estadoG = actualizacionEjecucionGService.evaluarUltima(anio, mes);
        } catch (Throwable e) {
            estadoG = null;
        }
        if (estadoG != null && estadoG.estaDesactualizada()) {
            ControlCierre c = new ControlCierre("B17_G", "G_DESACTUALIZADAS", "Estructuras G40-G51 del mes ya no corresponden a la cartera");
            c.setEstado(ControlCierre.ERROR);
            c.setDetalle(estadoG.getMotivo() + " Regenere las G (POST /ejrc/ejecutar las regenera sola) antes de cerrar o presentar.");
            controles.add(c);
            return;
        }
        Long ejrdG42 = ultimaEstructura(anio, mes, "G42");
        Long ejrdG48 = ultimaEstructura(anio, mes, "G48");
        if (ejrdG42 == null && ejrdG48 == null) {
            ControlCierre c = new ControlCierre("B17_G", "G_NO_GENERADAS", "Estructuras G42 y G48 del mes");
            c.setEstado(ControlCierre.ADVERTENCIA);
            c.setDetalle("No hay G42 ni G48 generadas para " + anio + "-" + dos(mes)
                    + " (RPR.EJRC/EJRD). Generarlas desde Reportes > Superintendencia (exige la cartera cerrada).");
            controles.add(c);
            return;
        }

        if (ejrdG42 != null) {
            // P8 (PLAN-CUENTAS-A-PLANTILLA-2026-11-01.md): la cuenta 21 del B17 (cuentas individuales de los
            // partícipes) se LEE del rubro 250, detalle CUENTA_APORTES_PARTICIPES; antes era el literal "2.1.".
            // Sin el detalle no se mide: no hay cuenta de respaldo.
            String cuenta21 = parametrosEstadosFinancieros().get(CntParametroEstadoFinanciero.CUENTA_APORTES_PARTICIPES);
            if (cuenta21 == null) {
                ControlCierre c = new ControlCierre("B17_G", "B17_21_VS_G42",
                        "Cuenta 21 (cuentas individuales de los partícipes) = saldo total de la G42");
                c.setEstado(ControlCierre.ADVERTENCIA);
                c.setDetalle("No se pudo medir: el rubro " + Rubros.CNT_PARAMETROS_ESTADOS_FINANCIEROS
                        + " no tiene el detalle CUENTA_APORTES_PARTICIPES (" + CntParametroEstadoFinanciero.CUENTA_APORTES_PARTICIPES
                        + ") con la cuenta de nivel 2 de los aportes de los partícipes (B17 cuenta 21). Cárguelo; no hay"
                        + " cuenta de respaldo.");
                controles.add(c);
            } else {
                // mismo criterio de prefijo que el literal anterior ("2.1." con punto): la cuenta y sus subcuentas
                controles.add(controlCuenta21VsG42(idEmpresa, corte, corteSig, cuenta21, ejrdG42));
            }
        } else {
            controles.add(sinEstructura("B17_21_VS_G42", "G42", anio, mes));
        }

        // I15: operaciones de la G48 con saldo < 20 USD (ADVERTENCIA, nunca bloquea). Solo si hay G48 vigente; los return de arriba (G desactualizadas,
        // G no generadas) quedan como estan.
        if (ejrdG48 != null) {
            controles.add(controlG48SaldoMenor20(ejrdG48));
        }

        String raizCartera = ejrdG48 != null
                ? parametroContableService.valor(CntParametroEstadoFinanciero.CUENTA_CARTERA_CREDITOS) : null;
        if (ejrdG48 != null && raizCartera == null) {
            // P4-A: sin la raíz de la cartera en el rubro 250 no se mide (sin respaldo escrito).
            controles.add(sinRaizCartera("B17_G", "B17_13_VS_G48", "Cuadratura B17 ↔ G48 (cartera bruta y provisión)"));
        } else if (ejrdG48 != null) {
            // P4-A: la raíz se lee del rubro 250. P4-B: la provisión = las cuentas de las líneas aux1 83 de la
            // plantilla 37; la cartera bruta es la raíz sin ellas. Sin esas cuentas no se mide.
            List<String> cuentasProvision = cuentasProvisionODefecto(idEmpresa);
            if (cuentasProvision.isEmpty()) {
                controles.add(sinProvisionCartera("B17_G", "B17_13_VS_G48", "Cuadratura B17 ↔ G48 (cartera bruta y provisión)",
                        idEmpresa));
                return;
            }
            controles.addAll(controlesCarteraVsG48(idEmpresa, corte, corteSig, raizCartera, cuentasProvision, ejrdG48));
            // L-8: y por tipo (cada cuenta de provision de la plantilla 37 contra la G48 de su tipo Q/P/H), ERROR si difiere.
            controles.addAll(controlProvisionCarteraService.controlesCierre(idEmpresa, anio, mes, ejrdG48));
        } else {
            controles.add(sinEstructura("B17_13_VS_G48", "G48", anio, mes));
        }
    }

    /**
     * Robustez: un control del B17 cuya consulta falla sale en ADVERTENCIA «no se pudo evaluar: motivo» y {@code controlar()} sigue con los demas (antes un
     * fallo de cualquier consulta tumbaba el semaforo entero).
     */
    static ControlCierre noSePudoEvaluar(String codigo, String descripcion, Throwable e) {
        ControlCierre c = new ControlCierre("B17_G", codigo, descripcion);
        c.setEstado(ControlCierre.ADVERTENCIA);
        String motivo = e.getMessage() != null ? e.getMessage().replace('\n', ' ').replace('\r', ' ').trim() : e.getClass().getSimpleName();
        c.setDetalle("No se pudo evaluar: " + (motivo.length() > 300 ? motivo.substring(0, 300) : motivo));
        System.err.println("ControlCierre." + codigo + ": no se pudo evaluar: " + motivo);
        return c;
    }

    /** Control B17_21_VS_G42: cuenta 21 (aportes de los participes) contra el saldo total de la G42. Una consulta que falla deja ESTE control en ADVERTENCIA. */
    ControlCierre controlCuenta21VsG42(Long idEmpresa, LocalDate corte, LocalDate corteSig, String cuenta21, Long ejrdG42) {
        try {
            String prefijo21 = cuenta21.endsWith(".") ? cuenta21 : cuenta21 + ".";
            double c21 = -saldoDeudor(idEmpresa, corteSig, prefijo21, null);
            double g42 = suma(" SELECT SUM(NVL(CG42SAPP, 0) + NVL(CG42SAPE, 0) + NVL(CG42SAVL, 0) + NVL(CG42RNDM, 0)) "
                    + " FROM RPR.CG42 WHERE CG42EJRD = :ejrd", ejrdG42);
            ControlCierre c = new ControlCierre("B17_G", "B17_21_VS_G42",
                    "Cuenta 21 (" + cuenta21 + ", cuentas individuales) = saldo total de la G42");
            compara(c, c21, g42, "Saldo acreedor " + cuenta21 + " al " + corte + ": " + fmt(c21) + "; G42 (ejecución detalle "
                    + ejrdG42 + ", saldos patronal + personal + voluntario + rendimiento): " + fmt(g42) + ".");
            return c;
        } catch (Throwable e) {
            return noSePudoEvaluar("B17_21_VS_G42", "Cuenta 21 (" + cuenta21 + ", cuentas individuales) = saldo total de la G42", e);
        }
    }

    /**
     * Controles B17_13_VS_G48 (cartera bruta) y B17_1399_VS_G48 (provision) contra la G48. Cada uno en su propio try: si la consulta de uno falla, ese
     * sale en ADVERTENCIA y el otro se evalua igual.
     */
    List<ControlCierre> controlesCarteraVsG48(Long idEmpresa, LocalDate corte, LocalDate corteSig, String raizCartera,
            List<String> cuentasProvision, Long ejrdG48) {
        List<ControlCierre> r = new ArrayList<ControlCierre>();
        String descBruta = "Cartera bruta (13 − 1399 del B17 = " + raizCartera + " sin la provisión) = por vencer + vencido de la G48";
        try {
            double bruta = saldoDeudorExcluyendo(idEmpresa, corteSig, ParametroContableService.comoPrefijo(raizCartera), cuentasProvision);
            Object[] g48 = fila(" SELECT SUM(NVL(CG48VPVN, 0) + NVL(CG48VLVN, 0)), SUM(NVL(CG48PRCN, 0)), COUNT(*) "
                    + " FROM RPR.CG48 WHERE CG48EJRD = :ejrd", ejrdG48);
            double gBruta = aDouble(g48[0]);
            ControlCierre c = new ControlCierre("B17_G", "B17_13_VS_G48", descBruta);
            compara(c, bruta, gBruta, "Contabilidad " + raizCartera + " sin la provisión (" + cuentasProvision + ") al " + corte + ": " + fmt(bruta) + "; G48 (ejecución"
                    + " detalle " + ejrdG48 + ", " + aLong(g48[2]) + " operaciones): " + fmt(gBruta) + ".");
            r.add(c);
        } catch (Throwable e) {
            r.add(noSePudoEvaluar("B17_13_VS_G48", descBruta, e));
        }
        String descProv = "Provisión (−1399 del B17 = −" + cuentasProvision + ") = provisión constituida de la G48";
        try {
            double provision = -saldoDeudorCuentas(idEmpresa, corteSig, cuentasProvision);
            Object[] g48 = fila(" SELECT SUM(NVL(CG48VPVN, 0) + NVL(CG48VLVN, 0)), SUM(NVL(CG48PRCN, 0)), COUNT(*) "
                    + " FROM RPR.CG48 WHERE CG48EJRD = :ejrd", ejrdG48);
            double gProv = aDouble(g48[1]);
            ControlCierre p = new ControlCierre("B17_G", "B17_1399_VS_G48", descProv);
            compara(p, provision, gProv, "Saldo acreedor " + cuentasProvision + " al " + corte + ": " + fmt(provision)
                    + "; provisión constituida G48: " + fmt(gProv) + ". Con el ⑧ (modo al corte) deben coincidir (D-015).");
            r.add(p);
        } catch (Throwable e) {
            r.add(noSePudoEvaluar("B17_1399_VS_G48", descProv, e));
        }
        return r;
    }

    /**
     * I15: control G48_SALDO_MENOR_20 del grupo B17_G. Valor = operaciones de la G48 con saldo &lt; 20 USD (la condicion es la de la regla de la
     * validacion: {@link com.saa.ejb.rpr.util.CondicionesG48#SALDO_MENOR_20}), esperado = 0. ADVERTENCIA si hay alguna, OK si no. Se lee por JDBC puro
     * (como las reglas de la validacion): si la consulta falla sale ADVERTENCIA «no se pudo evaluar» y NO marca la transaccion como rollback-only.
     */
    private ControlCierre controlG48SaldoMenor20(Long ejrdG48) {
        try {
            final long[] total = new long[1];
            final List<Object[]> ejemplos = new ArrayList<Object[]>();
            em.unwrap(org.hibernate.Session.class).doWork(conexion -> {
                try (java.sql.PreparedStatement ps = conexion.prepareStatement(com.saa.ejb.rpr.util.CondicionesG48.sqlConteoSaldoMenor20())) {
                    ps.setLong(1, ejrdG48.longValue());
                    try (java.sql.ResultSet rs = ps.executeQuery()) {
                        if (rs.next()) total[0] = rs.getLong(1);
                    }
                }
                if (total[0] > 0) {
                    try (java.sql.PreparedStatement ps = conexion.prepareStatement(com.saa.ejb.rpr.util.CondicionesG48.sqlEjemplosSaldoMenor20())) {
                        ps.setLong(1, ejrdG48.longValue());
                        try (java.sql.ResultSet rs = ps.executeQuery()) {
                            while (rs.next()) ejemplos.add(new Object[] { rs.getString(1), rs.getBigDecimal(2) });
                        }
                    }
                }
            });
            return controlG48SaldoMenor20(total[0], ejemplos);
        } catch (Throwable e) {
            System.err.println("ControlCierre.controlG48SaldoMenor20: " + e.getMessage());
            ControlCierre c = new ControlCierre("B17_G", "G48_SALDO_MENOR_20", "Operaciones de la G48 con saldo menor a 20 USD");
            c.setEstado(ControlCierre.ADVERTENCIA);
            c.setDetalle("No se pudo evaluar: " + e.getMessage());
            return c;
        }
    }

    /** Arma el control a partir del conteo y los ejemplos (visible para la prueba). */
    static ControlCierre controlG48SaldoMenor20(long total, List<Object[]> ejemplos) {
        ControlCierre c = new ControlCierre("B17_G", "G48_SALDO_MENOR_20", "Operaciones de la G48 con saldo menor a 20 USD");
        c.setValor(Double.valueOf(total));
        c.setEsperado(Double.valueOf(0));
        c.setDiferencia(Double.valueOf(total));
        String texto = com.saa.ejb.rpr.util.CondicionesG48.armaTexto(total, ejemplos);
        if (texto == null) {
            c.setEstado(ControlCierre.OK);
            c.setDetalle("Ninguna operación de la G48 con saldo menor a 20 USD.");
        } else {
            c.setEstado(ControlCierre.ADVERTENCIA);
            c.setDetalle(texto);
        }
        return c;
    }

    /** Cuentas de la provisión de cartera (plantilla 37, aux1 83); lista vacía si no están. */
    private List<String> cuentasProvisionODefecto(Long idEmpresa) {
        try {
            return parametroContableService.cuentasProvisionCartera(idEmpresa);
        } catch (Throwable e) {
            System.err.println("ControlCierre.cuentasProvisionCartera: " + e.getMessage());
            return new ArrayList<String>();
        }
    }

    /** P4-B: control «No se pudo medir» porque la plantilla 37 no tiene la provisión de cartera (aux1 83). */
    private ControlCierre sinProvisionCartera(String grupo, String codigo, String descripcion, Long idEmpresa) {
        ControlCierre c = new ControlCierre(grupo, codigo, descripcion);
        c.setEstado(ControlCierre.ADVERTENCIA);
        c.setDetalle("No se pudo medir: la plantilla contable alterno " + PlantillasCredito.PROVISION_CARTERA
                + " (provisión de cartera) de la empresa " + idEmpresa + " no existe o no tiene la línea "
                + CrdLineaAsiento.PROVISION_CARTERA + " con la cuenta de la provisión. Cárguela; no hay cuenta de respaldo.");
        return c;
    }

    /** Valor del detalle del rubro 250 para un mensaje, o «(sin cargar)» si falta. */
    private String textoParametro(int alternoDetalle) {
        String v = parametroContableService.valor(alternoDetalle);
        return v != null ? v : "(sin cargar)";
    }

    /** P4-A: control «No se pudo medir» porque el rubro 250 no tiene la raíz de la cartera de créditos. */
    private ControlCierre sinRaizCartera(String grupo, String codigo, String descripcion) {
        ControlCierre c = new ControlCierre(grupo, codigo, descripcion);
        c.setEstado(ControlCierre.ADVERTENCIA);
        c.setDetalle("No se pudo medir: el rubro " + Rubros.CNT_PARAMETROS_ESTADOS_FINANCIEROS + " no tiene el detalle"
                + " CUENTA_CARTERA_CREDITOS (" + CntParametroEstadoFinanciero.CUENTA_CARTERA_CREDITOS + ") con la cuenta de la"
                + " cartera de créditos (B17 cuenta 13). Cárguelo; no hay cuenta de respaldo.");
        return c;
    }

    private ControlCierre sinEstructura(String codigo, String estructura, Long anio, Long mes) {
        ControlCierre c = new ControlCierre("B17_G", codigo, "Cuadratura B17 ↔ " + estructura);
        c.setEstado(ControlCierre.ADVERTENCIA);
        c.setDetalle("La " + estructura + " de " + anio + "-" + dos(mes) + " no está generada (o ninguna ejecución salió OK).");
        return c;
    }

    /** Detalle (RPR.EJRD) más reciente y OK de la estructura en el mes: la vigente tras regenerar o corregir. */
    private Long ultimaEstructura(Long anio, Long mes, String tipo) {
        Query q = em.createNativeQuery(
                " SELECT MAX(d.EJRDCDGO) FROM RPR.EJRD d JOIN RPR.EJRC c ON c.EJRCCDGO = d.EJRCCDGO "
                + " WHERE c.EJRCANOO = :anio AND c.EJRCMESS = :mes AND d.EJRDTPRP = :tipo AND d.EJRDESTD = 1");
        q.setParameter("anio", anio);
        q.setParameter("mes", mes);
        q.setParameter("tipo", tipo);
        Object r = q.getSingleResult();
        return r != null ? aLong(r) : null;
    }

    double suma(String sql, Long ejrd) {
        Object[] f = fila(sql, ejrd);
        return aDouble(f[0]);
    }

    /**
     * La primera fila de una consulta con el parametro {@code :ejrd}, por JDBC puro. Antes era una consulta nativa de JPA: un fallo suyo marcaba la transaccion
     * de {@code controlar()} como rollback-only aunque se atrapara. Por JDBC (como las reglas de la validacion de las G) un fallo no marca nada.
     */
    Object[] fila(String sql, Long ejrd) {
        List<Object> parametros = new ArrayList<Object>();
        parametros.add(ejrd);
        return consultaFila(sql.replace(":ejrd", "?"), parametros);
    }

    /** Lee la primera fila (todas las columnas) de una consulta con marcas {@code ?}, por JDBC puro. Sin fila lanza (como getSingleResult). */
    Object[] consultaFila(final String sql, final List<Object> parametros) {
        final Object[][] resultado = new Object[1][];
        em.unwrap(org.hibernate.Session.class).doWork(conexion -> {
            try (java.sql.PreparedStatement ps = conexion.prepareStatement(sql)) {
                int i = 1;
                for (Object parametro : parametros) {
                    ps.setObject(i++, parametro);
                }
                try (java.sql.ResultSet rs = ps.executeQuery()) {
                    if (rs.next()) {
                        int n = rs.getMetaData().getColumnCount();
                        Object[] f = new Object[n];
                        for (int k = 0; k < n; k++) {
                            f[k] = rs.getObject(k + 1);
                        }
                        resultado[0] = f;
                    }
                }
            }
        });
        if (resultado[0] == null) {
            throw new IllegalStateException("la consulta no devolvió ninguna fila");
        }
        return resultado[0];
    }

    private static String marcas(int n) {
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < n; i++) {
            sb.append(i == 0 ? "?" : ", ?");
        }
        return sb.toString();
    }

    // =====================================================================
    // Utilitarios
    // =====================================================================

    /** Saldo deudor de las cuentas que empiezan con {@code prefijo} (y no con {@code excluido}) al corte. */
    double saldoDeudor(Long idEmpresa, LocalDate corteSig, String prefijo, String excluido) {
        List<Object> parametros = new ArrayList<Object>();
        parametros.add(idEmpresa);
        parametros.add(Date.valueOf(corteSig));
        parametros.add(prefijo + "%");
        if (excluido != null) {
            parametros.add(excluido + "%");
        }
        return aDouble(consultaFila(
                " SELECT SUM(NVL(d.DTASDBEE, 0)) - SUM(NVL(d.DTASHBRR, 0)) "
                + " FROM CNT.DTAS d JOIN CNT.ASNT a ON a.ASNTCDGO = d.ASNTCDGO "
                + " WHERE a.PJRQCDGO = ? AND a.ASNTESTD IN (1, 3) AND a.ASNTFCHA < ? "
                + " AND d.DTASCNTA LIKE ? " + (excluido != null ? " AND d.DTASCNTA NOT LIKE ? " : ""), parametros)[0]);
    }

    /** Saldo deudor de las cuentas del prefijo, excluyendo una lista de cuentas exactas (P4-B). */
    double saldoDeudorExcluyendo(Long idEmpresa, LocalDate corteSig, String prefijo, List<String> excluidas) {
        List<Object> parametros = new ArrayList<Object>();
        parametros.add(idEmpresa);
        parametros.add(Date.valueOf(corteSig));
        parametros.add(prefijo + "%");
        parametros.addAll(excluidas);
        return aDouble(consultaFila(
                " SELECT SUM(NVL(d.DTASDBEE, 0)) - SUM(NVL(d.DTASHBRR, 0)) "
                + " FROM CNT.DTAS d JOIN CNT.ASNT a ON a.ASNTCDGO = d.ASNTCDGO "
                + " WHERE a.PJRQCDGO = ? AND a.ASNTESTD IN (1, 3) AND a.ASNTFCHA < ? "
                + " AND d.DTASCNTA LIKE ? AND d.DTASCNTA NOT IN (" + marcas(excluidas.size()) + ")", parametros)[0]);
    }

    /** Saldo deudor de una lista de cuentas exactas (P4-B: las de la provisión). */
    double saldoDeudorCuentas(Long idEmpresa, LocalDate corteSig, List<String> cuentas) {
        List<Object> parametros = new ArrayList<Object>();
        parametros.add(idEmpresa);
        parametros.add(Date.valueOf(corteSig));
        parametros.addAll(cuentas);
        return aDouble(consultaFila(
                " SELECT SUM(NVL(d.DTASDBEE, 0)) - SUM(NVL(d.DTASHBRR, 0)) "
                + " FROM CNT.DTAS d JOIN CNT.ASNT a ON a.ASNTCDGO = d.ASNTCDGO "
                + " WHERE a.PJRQCDGO = ? AND a.ASNTESTD IN (1, 3) AND a.ASNTFCHA < ? "
                + " AND d.DTASCNTA IN (" + marcas(cuentas.size()) + ")", parametros)[0]);
    }

    private static void compara(ControlCierre c, double valor, double esperado, String detalle) {
        double dif = valor - esperado;
        c.setValor(redondea(valor));
        c.setEsperado(redondea(esperado));
        c.setDiferencia(redondea(dif));
        c.setEstado(Math.abs(dif) < TOLERANCIA ? ControlCierre.OK : ControlCierre.ERROR);
        c.setDetalle(detalle + (Math.abs(dif) < TOLERANCIA ? "" : " Diferencia: " + fmt(dif) + "."));
    }

    private static double valor(Map<String, Double> mapa, String clave) {
        Double v = mapa.get(clave);
        return v != null ? v.doubleValue() : 0D;
    }

    private static Double redondea(double v) {
        double r = Math.round(v * 100D) / 100D;
        return Double.valueOf(r == 0D ? 0D : r); // sin "-0.0"
    }

    private static String fmt(double v) {
        return String.format(ES_EC, "%,.2f", redondea(v));
    }

    private static String dos(Long mes) {
        return mes != null && mes < 10 ? "0" + mes : String.valueOf(mes);
    }

    private static double aDouble(Object o) {
        return o instanceof Number ? ((Number) o).doubleValue() : 0D;
    }

    private static Long aLong(Object o) {
        return o instanceof Number ? Long.valueOf(((Number) o).longValue()) : null;
    }
}
