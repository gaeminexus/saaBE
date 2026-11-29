package com.saa.ejb.rhh.service.dto;

import java.io.Serializable;
import java.util.ArrayList;
import java.util.List;

/**
 * P3-e2 H05 (2): las cuentas que la plantilla de liquidacion de nomina sugiere para los conceptos de la liquidacion de ex trabajadores, y los avisos
 * de lo que no se pudo resolver. Nunca trae un numero de cuenta escrito en el codigo: todo sale de la plantilla.
 */
public class SugerenciasCuentaLiquidacionExterna implements Serializable {

	private static final long serialVersionUID = 1L;

	/** Una cuenta sugerida para un tipo de concepto (DLEXTPCN). */
	public static class CuentaSugerida implements Serializable {

		private static final long serialVersionUID = 1L;

		private Integer tipoConcepto;
		private Long idPlanCuenta;
		private String cuentaContable;
		private String nombreCuenta;
		/** Codigo alterno de la linea de la plantilla (rubro 214) de donde sale la cuenta. */
		private Integer lineaPlantilla;

		public CuentaSugerida() {
		}

		public CuentaSugerida(Integer tipoConcepto, Long idPlanCuenta, String cuentaContable, String nombreCuenta, Integer lineaPlantilla) {
			this.tipoConcepto = tipoConcepto;
			this.idPlanCuenta = idPlanCuenta;
			this.cuentaContable = cuentaContable;
			this.nombreCuenta = nombreCuenta;
			this.lineaPlantilla = lineaPlantilla;
		}

		public Integer getTipoConcepto() { return tipoConcepto; }
		public void setTipoConcepto(Integer tipoConcepto) { this.tipoConcepto = tipoConcepto; }
		public Long getIdPlanCuenta() { return idPlanCuenta; }
		public void setIdPlanCuenta(Long idPlanCuenta) { this.idPlanCuenta = idPlanCuenta; }
		public String getCuentaContable() { return cuentaContable; }
		public void setCuentaContable(String cuentaContable) { this.cuentaContable = cuentaContable; }
		public String getNombreCuenta() { return nombreCuenta; }
		public void setNombreCuenta(String nombreCuenta) { this.nombreCuenta = nombreCuenta; }
		public Integer getLineaPlantilla() { return lineaPlantilla; }
		public void setLineaPlantilla(Integer lineaPlantilla) { this.lineaPlantilla = lineaPlantilla; }
	}

	private List<CuentaSugerida> sugerencias = new ArrayList<>();
	private List<String> avisos = new ArrayList<>();

	public List<CuentaSugerida> getSugerencias() { return sugerencias; }
	public void setSugerencias(List<CuentaSugerida> sugerencias) { this.sugerencias = sugerencias; }
	public List<String> getAvisos() { return avisos; }
	public void setAvisos(List<String> avisos) { this.avisos = avisos; }
}
