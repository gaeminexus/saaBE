package com.saa.ejb.rhh.serviceImpl;

import java.time.LocalDate;
import java.util.LinkedHashMap;
import java.util.Map;

import com.saa.ejb.cnt.dao.DetallePlantillaDaoService;
import com.saa.ejb.cnt.service.PlantillaService;
import com.saa.ejb.rhh.dao.ConfiguracionNominaDaoService;
import com.saa.ejb.rhh.service.CuentaSugeridaLiquidacionExternaService;
import com.saa.ejb.rhh.service.dto.SugerenciasCuentaLiquidacionExterna;
import com.saa.ejb.rhh.service.dto.SugerenciasCuentaLiquidacionExterna.CuentaSugerida;
import com.saa.ejb.rhh.util.RepartoLiquidacionExterna;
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
 * P3-e2 H05 (2) y (3). Antes el FE sugeria cuentas escritas como numero (2514, 2.5.08, 2.5.09): justo las provisiones del personal ACTIVO, y con una sola
 * sugerencia la asignaba sola (origen del caso D-202). Ahora el BE resuelve la cuenta por la plantilla de liquidacion (CFNM.plantillaLiquidacion):
 * <ul>
 * <li>conceptos 2 a 6 (vacaciones, decimo tercero, decimo cuarto, fondos de reserva, desahucio): la parte ANTERIOR va a la linea 46 (2.5.02 en la
 * plantilla) y, si la salida es desde el corte del SAA, tambien la parte SAA a la linea de provision del concepto (42, 40, 41, 43, 45);</li>
 * <li>concepto 7 (despido): su linea de gasto, como antes;</li>
 * <li>los demas: sin sugerencia.</li>
 * </ul>
 * Una linea sin configurar (o con la cuenta marcadora) no rompe nada: no hay sugerencia para esa parte y va un aviso.
 */
@Stateless
public class CuentaSugeridaLiquidacionExternaServiceImpl implements CuentaSugeridaLiquidacionExternaService {

	/** Conceptos que no se reparten y tienen una linea unica. */
	static final Map<Integer, Integer> LINEA_UNICA;
	static {
		Map<Integer, Integer> m = new LinkedHashMap<>();
		m.put(RhhConceptoLiquidacionExterna.INDEMNIZACION_DESPIDO, RhhLineaAsiento.GASTO_DESPIDO_INTEMPESTIVO);
		LINEA_UNICA = java.util.Collections.unmodifiableMap(m);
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
		return sugerir(idEmpresa, null);
	}

	@Override
	@TransactionAttribute(TransactionAttributeType.SUPPORTS)
	public SugerenciasCuentaLiquidacionExterna sugerir(Long idEmpresa, LocalDate fechaSalida) throws Throwable {
		System.out.println("Ingresa al metodo sugerir de CuentaSugeridaLiquidacionExterna, empresa: " + idEmpresa + ", salida: " + fechaSalida);
		SugerenciasCuentaLiquidacionExterna r = new SugerenciasCuentaLiquidacionExterna();
		LocalDate corte = RepartoLiquidacionExterna.fechaArranqueSaa();
		boolean desde = RepartoLiquidacionExterna.salidaDesdeElCorte(fechaSalida, corte);
		r.setFechaArranqueSaa(corte.toString());
		r.setSalidaDesdeElCorte(desde);
		if (idEmpresa == null) {
			r.getAvisos().add("No se indicó la empresa: no hay cuentas sugeridas.");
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
			r.getAvisos().add("La empresa no tiene configurada la plantilla de liquidación de nómina (RHH.CFNM): no hay cuentas sugeridas. "
					+ "Elija la cuenta de cada concepto a mano.");
			return r;
		}
		Long marcadora = configuracion.getCuentaMarcadora();
		Map<Integer, PlanCuenta> cache = new java.util.HashMap<>();
		// Conceptos 2 a 6: la parte anterior (46) y, desde el corte, la del SAA.
		boolean faltaAnterior = false;
		for (int tipo = RhhConceptoLiquidacionExterna.VACACIONES_NO_GOZADAS; tipo <= RhhConceptoLiquidacionExterna.BONIFICACION_DESAHUCIO; tipo++) {
			PlanCuenta anterior = cuenta(idPlantilla, RepartoLiquidacionExterna.LINEA_ANTERIOR, marcadora, cache);
			if (anterior == null) {
				faltaAnterior = true;
			} else {
				r.getSugerencias().add(new CuentaSugerida(tipo, anterior.getCodigo(), anterior.getCuentaContable(), anterior.getNombre(),
						RepartoLiquidacionExterna.LINEA_ANTERIOR, SugerenciasCuentaLiquidacionExterna.PARTE_ANTERIOR));
			}
			if (desde) {
				Integer lineaSaa = RepartoLiquidacionExterna.lineaSaa(tipo);
				PlanCuenta saa = cuenta(idPlantilla, lineaSaa, marcadora, cache);
				if (saa == null) {
					r.getAvisos().add("La plantilla de liquidación no tiene la línea " + lineaSaa + " (provisión del SAA de «" + RhhConceptoLiquidacionExterna.nombre(tipo)
							+ "») con su cuenta real: la parte del SAA de ese concepto no tiene cuenta sugerida. Elija la cuenta a mano o pida que se configure la plantilla.");
				} else {
					r.getSugerencias().add(new CuentaSugerida(tipo, saa.getCodigo(), saa.getCuentaContable(), saa.getNombre(), lineaSaa,
							SugerenciasCuentaLiquidacionExterna.PARTE_SAA));
				}
			}
		}
		if (faltaAnterior) {
			r.getAvisos().add(0, "La plantilla de liquidación no tiene configurada la línea " + RepartoLiquidacionExterna.LINEA_ANTERIOR
					+ " (provisión de beneficios de la administración anterior) con su cuenta real: no hay cuenta sugerida para la parte anterior al corte de vacaciones, "
					+ "décimos, fondos de reserva ni desahucio. Elija la cuenta a mano o pida que se configure la plantilla.");
		}
		// Conceptos de linea unica (el 7).
		for (Map.Entry<Integer, Integer> e : LINEA_UNICA.entrySet()) {
			PlanCuenta c = cuenta(idPlantilla, e.getValue(), marcadora, cache);
			if (c != null) {
				r.getSugerencias().add(new CuentaSugerida(e.getKey(), c.getCodigo(), c.getCuentaContable(), c.getNombre(), e.getValue(),
						SugerenciasCuentaLiquidacionExterna.PARTE_UNICA));
			}
		}
		return r;
	}

	/** La cuenta de una linea de la plantilla; {@code null} si no existe, no se pudo leer o es la cuenta marcadora. */
	private PlanCuenta cuenta(Long idPlantilla, int linea, Long marcadora, Map<Integer, PlanCuenta> cache) {
		if (cache.containsKey(Integer.valueOf(linea))) {
			return cache.get(Integer.valueOf(linea));
		}
		PlanCuenta cuenta = null;
		try {
			DetallePlantilla detalle = detallePlantillaDaoService.selectByPlantillaYAuxiliar(idPlantilla, linea);
			cuenta = detalle != null ? detalle.getPlanCuenta() : null;
			if (cuenta != null && (cuenta.getCodigo() == null || (marcadora != null && marcadora.equals(cuenta.getCodigo())))) {
				cuenta = null;
			}
		} catch (Throwable ex) {
			System.out.println("CuentaSugeridaLiquidacionExterna: la linea " + linea + " no se pudo leer: " + ex.getMessage());
		}
		cache.put(Integer.valueOf(linea), cuenta);
		return cuenta;
	}
}
