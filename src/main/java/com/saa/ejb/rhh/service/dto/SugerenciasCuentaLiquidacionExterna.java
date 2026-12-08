package com.saa.ejb.rhh.service.dto;

import java.io.Serializable;
import java.util.ArrayList;
import java.util.List;

/**
 * P3-e2 H05 (2) y (3): las cuentas que la plantilla de liquidacion de nomina sugiere para los conceptos de la liquidacion de ex trabajadores, y los
 * avisos de lo que no se pudo resolver. Nunca trae un numero de cuenta escrito en el codigo: todo sale de la plantilla.
 */
public class SugerenciasCuentaLiquidacionExterna implements Serializable {

	private static final long serialVersionUID = 1L;

	/** Parte del concepto anterior al corte del SAA (linea 46, provision de la administracion anterior). */
	public static final String PARTE_ANTERIOR = "ANTERIOR";
	/** Parte del concepto desde el corte del SAA (la linea de provision del SAA del concepto). */
	public static final String PARTE_SAA = "SAA";
	/** Concepto que no se reparte (el 7): una sola cuenta. */
	public static final String PARTE_UNICA = "UNICA";

	/** Una cuenta sugerida para un tipo de concepto (DLEXTPCN). Un concepto puede tener dos: la parte anterior y la del SAA. */
	public static class CuentaSugerida implements Serializable {

		private static final long serialVersionUID = 1L;

		private Integer tipoConcepto;
		private Long idPlanCuenta;
		private String cuentaContable;
		private String nombreCuenta;
		/** Codigo alterno de la linea de la plantilla (rubro 214) de donde sale la cuenta. */
		private Integer lineaPlantilla;
		/** ANTERIOR (linea 46), SAA (linea de provision del SAA) o UNICA (concepto que no se reparte). */
		private String parte;

		public CuentaSugerida() {
		}

		public CuentaSugerida(Integer tipoConcepto, Long idPlanCuenta, String cuentaContable, String nombreCuenta, Integer lineaPlantilla, String parte) {
			this.tipoConcepto = tipoConcepto;
			this.idPlanCuenta = idPlanCuenta;
			this.cuentaContable = cuentaContable;
			this.nombreCuenta = nombreCuenta;
			this.lineaPlantilla = lineaPlantilla;
			this.parte = parte;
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
		public String getParte() { return parte; }
		public void setParte(String parte) { this.parte = parte; }
	}

	private List<CuentaSugerida> sugerencias = new ArrayList<>();
	private List<String> avisos = new ArrayList<>();
	/** El corte del SAA (propiedad saa.rhh.fechaArranqueSaa), ISO yyyy-MM-dd: el FE lo usa para proponer el reparto por dias sin escribirlo. */
	private String fechaArranqueSaa;
	/** {@code true} si la fecha de salida recibida es desde el corte (hay parte del SAA); {@code false} si es anterior o no se indico. */
	private boolean salidaDesdeElCorte;

	public List<CuentaSugerida> getSugerencias() { return sugerencias; }
	public void setSugerencias(List<CuentaSugerida> sugerencias) { this.sugerencias = sugerencias; }
	public List<String> getAvisos() { return avisos; }
	public void setAvisos(List<String> avisos) { this.avisos = avisos; }
	public String getFechaArranqueSaa() { return fechaArranqueSaa; }
	public void setFechaArranqueSaa(String fechaArranqueSaa) { this.fechaArranqueSaa = fechaArranqueSaa; }
	public boolean isSalidaDesdeElCorte() { return salidaDesdeElCorte; }
	public void setSalidaDesdeElCorte(boolean salidaDesdeElCorte) { this.salidaDesdeElCorte = salidaDesdeElCorte; }
}
