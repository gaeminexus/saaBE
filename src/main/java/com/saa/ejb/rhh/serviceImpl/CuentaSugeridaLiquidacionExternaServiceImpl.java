package com.saa.ejb.rhh.serviceImpl;

import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;

import com.saa.ejb.cnt.dao.DetallePlantillaDaoService;
import com.saa.ejb.cnt.service.PlantillaService;
import com.saa.ejb.rhh.dao.ConfiguracionNominaDaoService;
import com.saa.ejb.rhh.service.CuentaSugeridaLiquidacionExternaService;
import com.saa.ejb.rhh.service.dto.SugerenciasCuentaLiquidacionExterna;
import com.saa.ejb.rhh.service.dto.SugerenciasCuentaLiquidacionExterna.CuentaSugerida;
import com.saa.model.cnt.DetallePlantilla;
import com.saa.model.cnt.PlanCuenta;
import com.saa.model.rhh.ConfiguracionNomina;
import com.saa.rubros.RhhConceptoLiquidacionExterna;
import com.saa.rubros.RhhLineaAsiento;

import jakarta.ejb.EJB;
import jakarta.ejb.Stateless;
import jakarta.ejb.TransactionAttribute;
import jakarta.ejb.TransactionAttributeType;

/**
 * P3-e2 H05 (2). Antes el FE sugeria cuentas escritas como numero (2514, 2.5.08, 2.5.09): justo las provisiones del personal ACTIVO, y con una sola
 * sugerencia la asignaba sola (origen del caso D-202). Ahora el BE resuelve la cuenta por la plantilla de liquidacion (CFNM.plantillaLiquidacion):
 * vacaciones, decimo tercero y decimo cuarto van a la linea PROVISION_BENEFICIOS_ADMINISTRACION_ANTERIOR (2.5.02 en la plantilla); los gastos de
 * desahucio y despido, a sus lineas. Sin la linea configurada (o con la cuenta marcadora) no hay sugerencia y se avisa.
 */
@Stateless
public class CuentaSugeridaLiquidacionExternaServiceImpl implements CuentaSugeridaLiquidacionExternaService {

	/** Concepto de la liquidacion de ex trabajadores (DLEXTPCN) -> linea de la plantilla (rubro 214). Lo que no esta aqui no tiene sugerencia. */
	static final Map<Integer, Integer> LINEA_POR_CONCEPTO;
	static {
		Map<Integer, Integer> m = new LinkedHashMap<>();
		m.put(RhhConceptoLiquidacionExterna.VACACIONES_NO_GOZADAS, RhhLineaAsiento.PROVISION_BENEFICIOS_ADMINISTRACION_ANTERIOR);
		m.put(RhhConceptoLiquidacionExterna.DECIMO_TERCER_SUELDO, RhhLineaAsiento.PROVISION_BENEFICIOS_ADMINISTRACION_ANTERIOR);
		m.put(RhhConceptoLiquidacionExterna.DECIMO_CUARTO_SUELDO, RhhLineaAsiento.PROVISION_BENEFICIOS_ADMINISTRACION_ANTERIOR);
		m.put(RhhConceptoLiquidacionExterna.BONIFICACION_DESAHUCIO, RhhLineaAsiento.GASTO_DESAHUCIO);
		m.put(RhhConceptoLiquidacionExterna.INDEMNIZACION_DESPIDO, RhhLineaAsiento.GASTO_DESPIDO_INTEMPESTIVO);
		LINEA_POR_CONCEPTO = Collections.unmodifiableMap(m);
	}

	@EJB
	private ConfiguracionNominaDaoService configuracionNominaDaoService;

	@EJB
	private PlantillaService plantillaService;

	@EJB
	private DetallePlantillaDaoService detallePlantillaDaoService;

	@Override
	@TransactionAttribute(TransactionAttributeType.SUPPORTS)
	public SugerenciasCuentaLiquidacionExterna sugerir(Long idEmpresa) throws Throwable {
		System.out.println("Ingresa al metodo sugerir de CuentaSugeridaLiquidacionExterna, empresa: " + idEmpresa);
		SugerenciasCuentaLiquidacionExterna r = new SugerenciasCuentaLiquidacionExterna();
		if (idEmpresa == null) {
			r.getAvisos().add("No se indico la empresa: no hay cuentas sugeridas.");
			return r;
		}
		ConfiguracionNomina configuracion = null;
		Long idPlantilla = null;
		try {
			configuracion = configuracionNominaDaoService.selectByEmpresa(idEmpresa);
			if (configuracion != null && configuracion.getPlantillaLiquidacion() != null) {
				idPlantilla = plantillaService.codigoByAlterno(configuracion.getPlantillaLiquidacion().intValue(), idEmpresa);
			}
		} catch (Throwable e) {
			System.out.println("CuentaSugeridaLiquidacionExterna: no se pudo leer la configuracion: " + e.getMessage());
		}
		if (idPlantilla == null || idPlantilla.longValue() == 0L) {
			r.getAvisos().add("La empresa no tiene configurada la plantilla de liquidacion de nomina (RHH.CFNM): no hay cuentas sugeridas. "
					+ "Elija la cuenta de cada concepto a mano.");
			return r;
		}
		Long marcadora = configuracion.getCuentaMarcadora();
		boolean faltaLineaAnterior = false;
		Map<Integer, DetallePlantilla> yaResueltas = new LinkedHashMap<>();
		for (Map.Entry<Integer, Integer> e : LINEA_POR_CONCEPTO.entrySet()) {
			int linea = e.getValue().intValue();
			DetallePlantilla detalle = yaResueltas.get(Integer.valueOf(linea));
			if (!yaResueltas.containsKey(Integer.valueOf(linea))) {
				try {
					detalle = detallePlantillaDaoService.selectByPlantillaYAuxiliar(idPlantilla, linea);
				} catch (Throwable ex) {
					detalle = null;
					System.out.println("CuentaSugeridaLiquidacionExterna: linea " + linea + " no se pudo leer: " + ex.getMessage());
				}
				yaResueltas.put(Integer.valueOf(linea), detalle);
			}
			PlanCuenta cuenta = detalle != null ? detalle.getPlanCuenta() : null;
			boolean usable = cuenta != null && cuenta.getCodigo() != null && (marcadora == null || !marcadora.equals(cuenta.getCodigo()));
			if (!usable) {
				if (linea == RhhLineaAsiento.PROVISION_BENEFICIOS_ADMINISTRACION_ANTERIOR) {
					faltaLineaAnterior = true;
				}
				continue;
			}
			r.getSugerencias().add(new CuentaSugerida(e.getKey(), cuenta.getCodigo(), cuenta.getCuentaContable(), cuenta.getNombre(), Integer.valueOf(linea)));
		}
		if (faltaLineaAnterior) {
			r.getAvisos().add("La plantilla de liquidacion no tiene configurada la linea " + RhhLineaAsiento.PROVISION_BENEFICIOS_ADMINISTRACION_ANTERIOR
					+ " (provision de beneficios de la administracion anterior) con su cuenta real: no hay cuenta sugerida para vacaciones, decimo tercero ni "
					+ "decimo cuarto. Elija la cuenta a mano o pida que se configure la plantilla.");
		}
		return r;
	}
}
